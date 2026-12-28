package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import android.media.*;
import android.os.SystemClock;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

/** One thread owns the muxer. Each packet owns only compressed data. */
final class Writer extends Thread {
    static final int COUNT=192, MAX_BYTES=8*1024*1024;
    static final class Packet {
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        ByteBuffer buffer;
        boolean audio;
        long queuedAt;
    }
    final ClipStore store;
    final ArrayBlockingQueue<Packet> queue=new ArrayBlockingQueue<>(COUNT);
    final ArrayDeque<Packet> pool=new ArrayDeque<>();
    final ArrayDeque<Packet> pending=new ArrayDeque<>();
    volatile MediaFormat videoFormat,audioFormat;
    volatile boolean wantAudio,videoOnly,ending,saved,started,overloaded;
    volatile String error="";
    volatile long lastVideo=-1,lastAudio=-1,videoCount,audioCount,endUs,peakWriteUs;
    int allocated,pooled,active,videoTrack=-1,audioTrack=-1;
    long waitStart,slowStart;
    MediaMuxer mux;
    Writer(Context c,boolean audio){super("MP4 writer");store=new ClipStore(c);wantAudio=audio;}

    private synchronized Packet borrow(int n) {
        if(active>=COUNT || n>MAX_BYTES || n<=0)return null;
        Packet chosen=null;
        for(Packet q:pool)if(q.buffer.capacity()>=n &&
                (chosen==null || q.buffer.capacity()<chosen.buffer.capacity()))chosen=q;
        if(chosen!=null) {
            pool.remove(chosen); pooled-=chosen.buffer.capacity();
        } else {
            int bytes=Math.min(MAX_BYTES,(n+4095)&~4095);
            while(allocated+bytes>MAX_BYTES && !pool.isEmpty()) {
                int size=pool.removeFirst().buffer.capacity(); allocated-=size; pooled-=size;
            }
            if(allocated+bytes>MAX_BYTES)return null;
            chosen=new Packet(); chosen.buffer=ByteBuffer.allocateDirect(bytes); allocated+=bytes;
        }
        active++;
        return chosen;
    }
    private synchronized void recycle(Packet p) {
        active--; pooled+=p.buffer.capacity(); pool.addLast(p);
    }
    private synchronized int inUse(){ return allocated-pooled; }
    private synchronized int count(){return active;}
    void put(boolean audio,ByteBuffer src,MediaCodec.BufferInfo info,long pts) throws IOException {
        if(audio&&videoOnly)return;
        if(!error.isEmpty() || ending)throw new IOException("Video writer closed.");
        Packet p=borrow(info.size);
        if(p==null) {
            overloaded=true;
            throw new IOException("Storage could not keep up. Use a lower resolution.");
        }
        p.audio=audio; p.queuedAt=SystemClock.elapsedRealtime();
        p.buffer.clear();
        src.limit(info.offset+info.size); src.position(info.offset);
        p.buffer.put(src); p.buffer.flip();
        p.info.set(0,info.size,pts,info.flags & ~MediaCodec.BUFFER_FLAG_END_OF_STREAM);
        if(!queue.offer(p))throw new IOException("Video queue full.");
    }
    private void maybeStart() throws IOException {
        if(started)return;
        if(waitStart==0 && !pending.isEmpty())waitStart=SystemClock.elapsedRealtime();
        long waited=waitStart==0?0:SystemClock.elapsedRealtime()-waitStart;
        if(videoFormat==null){
            if(waited>3000 || count()>165)throw new IOException("Video encoder did not start.");
            return;
        }
        boolean audio=wantAudio && audioFormat!=null;
        if(wantAudio && !audio && !ending && !Policy.startWithoutAudio(waited,count(),inUse()))return;
        videoOnly=!audio;
        videoTrack=mux.addTrack(videoFormat);
        if(audio)audioTrack=mux.addTrack(audioFormat);
        mux.start(); started=true;
        while(!pending.isEmpty())write(pending.removeFirst());
    }
    private void write(Packet p) {
        if((p.audio && audioTrack<0) || (!p.audio && videoCount==0 &&
                (p.info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0)) {
            recycle(p); return;
        }
        long t=System.nanoTime();
        mux.writeSampleData(p.audio?audioTrack:videoTrack,p.buffer,p.info);
        peakWriteUs=Math.max(peakWriteUs,(System.nanoTime()-t)/1000);
        if(p.audio){lastAudio=p.info.presentationTimeUs; audioCount++;}
        else {lastVideo=p.info.presentationTimeUs;videoCount++;}
        long now=SystemClock.elapsedRealtime();
        if(now-p.queuedAt<200)slowStart=0;
        else if(slowStart==0)slowStart=now;
        else if(now-slowStart>1200)overloaded=true;
        recycle(p);
    }
    @Override public void run(){
        boolean valid=false;
        try {
            mux=store.open();
            while(!ending || !queue.isEmpty()){
                Packet p=queue.poll(20,TimeUnit.MILLISECONDS);
                if(p!=null) {
                    if(started)write(p); else pending.add(p);
                }
                if(!started)maybeStart();
            }
            if(!started)maybeStart();
            if(started && videoCount>0) {
                if(endUs>lastVideo) {
                    MediaCodec.BufferInfo end=new MediaCodec.BufferInfo();
                    end.set(0,0,endUs,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    mux.writeSampleData(videoTrack,ByteBuffer.allocateDirect(1),end);
                }
                mux.stop(); valid=true;
            } else error="No video frames received. Try a longer recording.";
        } catch(Exception ex) {
            error="Could not save recording. Check free space and try again.";
            android.util.Log.w("Studio","Muxer",ex);
        } finally {
            if(mux!=null)try{mux.release();}catch(RuntimeException ignored){}
            if(valid)try{store.publish(); saved=true;}catch(Exception ex){
                store.close();
                error="Video could not be published to Movies.";
            }
            else store.discard();
            pool.clear(); pending.clear(); queue.clear();
        }
    }
}
