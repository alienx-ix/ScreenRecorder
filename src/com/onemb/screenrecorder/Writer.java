package com.onemb.screenrecorder;

import android.content.Context;
import android.media.*;
import android.os.SystemClock;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

/** Only this thread writes fragments. Producers return codec buffers immediately. */
final class Writer extends Thread {
    static final int COUNT=192, MAX_BYTES=16*1024*1024;
    static final class Packet {
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        ByteBuffer buffer;
        Packet next;
        boolean audio;
        long queuedAt;
    }
    // Private marker wakes an idle poll without interrupting a live muxer write.
    // Never enters the packet pool, track selection, sample counts or timestamps.
    private final Packet wake=new Packet();
    ClipStore store;
    interface IdleTail { ClipStore publishCandidate(ClipStore original,MovieSink mux,long last,long end,long samples) throws IOException; }
    IdleTail idleTail264;
    interface PlaybackFinish117 { ClipStore convert(ClipStore original,MovieSink mux,long video,long audio)throws IOException; }
    PlaybackFinish117 playbackFinish117;
    boolean flatSaved117,flatSkipped117;
    volatile boolean idleAnchor264,idleTailSkipped264;
    final ArrayBlockingQueue<Packet> queue=new ArrayBlockingQueue<>(COUNT);
    final ArrayDeque<Packet> pending=new ArrayDeque<>();
    // Fixed buckets prevent a small audio sample from tying up a multi-MB keyframe buffer.
    // 4 KiB, 8 KiB, 12 KiB, 16 KiB, then four classes per octave.
    // Intrusive free lists avoid TreeMap nodes, boxed keys and bin arrays
    // being allocated and discarded for a single packet on every frame.
    final Packet[] pool=new Packet[49];
    static int bucket(int n){
        if(n<=16384)return (n-1)/4096;
        int shift=29-Integer.numberOfLeadingZeros(n-1);
        return 4*(shift-12)+((n-1)>>shift);
    }
    Packet pop(int index){
        Packet p=pool[index];pool[index]=p.next;p.next=null;return p;
    }
    final Policy.Times writes=new Policy.Times();
    volatile MediaFormat videoFormat,audioFormat;
    volatile boolean wantAudio,videoOnly,ending,saved,started,overloaded;
    volatile String error="";
    volatile long lastVideo=-1,lastAudio=-1,videoCount,audioCount,endUs;
    volatile int active,highWater,bytesInUse,peakBytes;
    volatile long writingSince;
    volatile long congestionWaits944,congestionMaxMs944;
    long oldestMs(){
        long now=SystemClock.elapsedRealtime();
        Packet head=queue.peek();
        long queued=head==null?0:Math.max(0,now-head.queuedAt);
        long start=writingSince;
        return Math.max(queued,start==0?0:Math.max(0,now-start));
    }
    int waitingProducers;
    int allocated,videoTrack=-1,audioTrack=-1;
    long waitStart,slowStart,spaceCheck;
    volatile long videoBytes,finalizedUs;
    boolean hasVideo,hasAudio;
    interface Clock { long activeUs(); }
    Clock clock;
    int frameRate=30,orientation;
    long reorderHintUs;
    MovieSink mux;
    Writer(Context c,boolean audio){this(c,audio,false);}
    Writer(Context c,boolean audio,boolean temporary){super("MP4 writer");store=new ClipStore(c,temporary);wantAudio=audio;}

    private synchronized Packet borrow(int n) {
        if(active>=COUNT || n>MAX_BYTES || n<=0)return null;
        int step=Math.max(4096,Integer.highestOneBit(n)/4);
        int bytes=(n+step-1)&-step;
        int index=bucket(bytes);
        while(index<pool.length&&pool[index]==null)index++;
        Packet p;
        if(index<pool.length&&pool[index].buffer.capacity()<=bytes+(bytes>>1)){
            p=pop(index);bytes=p.buffer.capacity();
        }else{
            for(int i=pool.length-1;allocated+bytes>MAX_BYTES&&i>=0;i--){
                while(pool[i]!=null&&allocated+bytes>MAX_BYTES)allocated-=pop(i).buffer.capacity();
            }
            if(allocated+bytes>MAX_BYTES)return null;
            try{p=new Packet();p.buffer=ByteBuffer.allocateDirect(bytes);allocated+=bytes;}catch(OutOfMemoryError exhausted){overloaded=true;return null;}
        }
        bytesInUse+=bytes;
        peakBytes=Math.max(peakBytes,bytesInUse);
        highWater=Math.max(highWater,++active);
        return p;
    }
    private synchronized void recycle(Packet p) {
        active--;
        int bytes=p.buffer.capacity();
        bytesInUse-=bytes;
        int i=bucket(bytes);p.next=pool[i];pool[i]=p;
        if(waitingProducers>0)notifyAll();
    }
    // Only the video drain thread uses this slot. On congestion copy out
    // once, release the codec slot, then wait for normal FIFO capacity.
    private Packet staged;
    private boolean stagedReady;
    int stagedCount;
    void stageVideo(ByteBuffer src,MediaCodec.BufferInfo info,long pts)throws IOException{
        if(stagedReady||ending||!error.isEmpty())throw new IOException("Video queue closed.");
        Packet p=borrow(info.size);
        if(p!=null){enqueue(p,false,src,info,pts);return;}
        overloaded=true;
        if(info.size<=0||info.size>MAX_BYTES)throw new IOException("Invalid video packet size");
        if(staged==null)staged=new Packet();
        if(staged.buffer==null||staged.buffer.capacity()<info.size){
            try{staged.buffer=ByteBuffer.allocateDirect(Math.max(65536,info.size));}
            catch(OutOfMemoryError e){throw new IOException("Insufficient buffer memory. Saving available footage.");}
        }
        src.limit(info.offset+info.size);src.position(info.offset);
        staged.buffer.clear();staged.buffer.put(src);staged.buffer.flip();
        staged.info.set(0,info.size,pts,info.flags);
        stagedCount++;stagedReady=true;
    }
    void commitStaged()throws IOException{
        if(!stagedReady)return;
        stagedReady=false;
        put(false,staged.buffer,staged.info,staged.info.presentationTimeUs);
        if(staged.buffer.capacity()>1048576)staged=null;
    }
    void put(boolean audio,ByteBuffer src,MediaCodec.BufferInfo info,long pts) throws IOException {
        if(audio && videoOnly)return;
        if(!error.isEmpty() || ending)throw new IOException("Video writer closed.");
        Packet p=borrow(info.size);
        if(p==null) {
            overloaded=true;
            // A transient full pool is not a terminal storage failure. Wait
            // briefly for the muxer to return a buffer, only on congestion.
            // Keep the same byte/count bounds; never silently drop a frame.
            long waitBegan944=SystemClock.elapsedRealtime();
            long deadline=waitBegan944+1200;
            synchronized(this){
                // The writer could have recycled a packet between the first
                // failed borrow and acquiring this monitor. Recheck before waiting.
                waitingProducers++;
                try{
                    while(isAlive() && !ending && error.isEmpty() && info.size<=MAX_BYTES){
                        p=borrow(info.size);
                        if(p!=null)break;
                        long remaining=deadline-SystemClock.elapsedRealtime();
                        if(remaining<=0)break;
                        try{wait(Math.min(remaining,100));}
                        catch(InterruptedException e){Thread.currentThread().interrupt();break;}
                    }
                }finally{waitingProducers--;
                    congestionWaits944++;congestionMaxMs944=Math.max(congestionMaxMs944,SystemClock.elapsedRealtime()-waitBegan944);}
            }
            if(p==null)throw new IOException("Storage queue remained full. Saved footage may be partial.");
        }
        enqueue(p,audio,src,info,pts);
    }
    private void enqueue(Packet p,boolean audio,ByteBuffer src,MediaCodec.BufferInfo info,long pts)throws IOException{
        boolean queued=false;
        try{
            p.audio=audio; p.queuedAt=SystemClock.elapsedRealtime();
            p.buffer.clear();
            src.limit(info.offset+info.size);src.position(info.offset);
            p.buffer.put(src);p.buffer.flip();
            p.info.set(0,info.size,pts,info.flags & ~MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            if(ending || !error.isEmpty() || !queue.offer(p))throw new IOException("Video queue closed or full.");
            queued=true;
        }finally{if(!queued)recycle(p);}
    }
    private void maybeStart() throws IOException {
        if(started)return;
        if(waitStart==0 && !pending.isEmpty())waitStart=SystemClock.elapsedRealtime();
        long waited=waitStart==0?0:SystemClock.elapsedRealtime()-waitStart;
        if(videoFormat==null || !hasVideo){
            // Audio may start before the first displayed frame. Do not
            // turn a delayed initial video keyframe into a premature stop.
            // Bound pre-keyframe audio retention so the video can start.
            while(pending.size()>48 && pending.peekFirst().audio)recycle(pending.removeFirst());
            if(waited>15000 || pending.size()>175)throw new IOException("Video encoder did not start.");
            return;
        }
        boolean audio=wantAudio && audioFormat!=null && hasAudio;
        // At shutdown let already queued audio reach pending before choosing tracks.
        if(wantAudio && !audio && (!ending || !queue.isEmpty()) &&
                !Policy.startWithoutAudio(waited,active,bytesInUse))return;
        videoOnly=!audio;
        videoTrack=mux.addTrack(videoFormat);
        if(audio)audioTrack=mux.addTrack(audioFormat);
        if(orientation!=0)mux.setOrientationHint(orientation);
        mux.start(); started=true;
        while(!pending.isEmpty())write(pending.removeFirst());
    }
    private void write(Packet p) throws IOException {
        try {
            if((p.audio && audioTrack<0) || (!p.audio && videoCount==0 &&
                    (p.info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0))return;
            long t=System.nanoTime();
            writingSince=SystemClock.elapsedRealtime();
            mux.writeSampleData(p.audio?audioTrack:videoTrack,p.buffer,p.info);
            writes.add((System.nanoTime()-t)/1000);
            if(p.audio){lastAudio=p.info.presentationTimeUs;audioCount++;}
            else {
                lastVideo=Math.max(lastVideo,p.info.presentationTimeUs);videoCount++;videoBytes+=p.info.size;
            }
            long now=SystemClock.elapsedRealtime();
            if(now-p.queuedAt<200)slowStart=0;
            else if(slowStart==0)slowStart=now;
            else if(now-slowStart>1200)overloaded=true;
        }finally{writingSince=0;recycle(p);}
    }
    private void checkStorage() throws IOException {
        long now=SystemClock.elapsedRealtime();
        if(now<spaceCheck)return;
        spaceCheck=now+1500;
        if(store.lowSpace()||(!store.temporary&&!Recovery.space(store.context,0)))throw new IOException("Storage nearly full. Free some space before recording again.");
    }
    // The service can stop waiting without closing a descriptor still in use by a slow muxer.
    boolean finishWithin(long durationUs,long timeoutMs){
        endUs=durationUs;ending=true;
        if(isAlive())queue.offer(wake); // A full queue already has work to drain.
        try{join(timeoutMs);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        return !isAlive();
    }
    @Override public void run(){
        boolean valid=false;
        try {
            mux=store.output(frameRate);
            mux.reorderHintUs=reorderHintUs;
            checkStorage();
            boolean idleFlushed=false;
            while(!ending || !queue.isEmpty()){
                Packet p=queue.poll(started?(idleFlushed?750:115):20,TimeUnit.MILLISECONDS);
                if(p==wake)continue;
                if(p!=null)idleFlushed=false;
                if(p!=null) {
                    if(started)write(p);
                    else {
                        pending.add(p);
                        if(p.audio)hasAudio=true;
                        else if((p.info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0)hasVideo=true;
                    }
                }
                if(!started)maybeStart();
                else if(p==null&&!ending){mux.idle(SystemClock.elapsedRealtime());
                    if(clock!=null)mux.checkpoint(clock.activeUs());
                    idleFlushed=true;}
                if(!ending)checkStorage();
            }
            if(!started)maybeStart();
            if(started && videoCount>0) {
                // Only an explicit capture boundary justifies holding a static frame
                // to the requested stop time. On interruption use a frame interval.
                if(endUs>lastVideo || endUs==0) {
                    MediaCodec.BufferInfo end=new MediaCodec.BufferInfo();
                    long endPts=endUs>0?endUs:lastVideo+1000000L/Math.max(1,frameRate);
                    end.set(0,0,endPts,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    mux.writeSampleData(videoTrack,ByteBuffer.allocateDirect(1),end);
                }
            } else error="No video frames received. Try a longer recording.";
        } catch(Exception ex) {
            error=ex instanceof IOException && ex.getMessage()!=null ? ex.getMessage() :
                    "Write failed. Check free space and try again.";
            android.util.Log.w("Studio","Muxer",ex);
        } finally {
            ending=true;
            if(started && videoCount>0)try {
                mux.stop(endUs);finalizedUs=mux.finalizedUs();valid=true;
            } catch(Exception e) {
                error="Could not finalize the video. Check available storage.";
            }
            if(mux!=null)try{mux.release();}catch(RuntimeException ignored){}
            if(valid)try{
                // Only after the ordinary file is fully finalized and encoder released.
                // The candidate is independently published and verified before replacing our own pending file.
                // Keep the prior verified still-anchor path for long idle endings.
                // A normal moving clip cannot use that path (the reported 26s case).
                if(playbackFinish117!=null&&error.isEmpty()&&(idleTail264==null||endUs-lastVideo<1500000L)){
                    ClipStore old=store;
                    try{
                        ClipStore compatible=playbackFinish117.convert(old,mux,videoCount,audioCount);
                        if(compatible!=null){store=compatible;flatSaved117=true;if(compatible!=old){saved=true;if(!old.replacementPending269)old.discard();else old.close();}}
                        else flatSkipped117=true;
                    }catch(Exception|OutOfMemoryError failed){flatSkipped117=true;}
                }
                if(!flatSaved117&&!store.replacementPending269&&idleTail264!=null&&error.isEmpty()&&lastVideo>=0&&endUs-lastVideo>=1500000L){
                    ClipStore old=store;
                    try{
                        // Register the normal finalized original before ANY optional codec, copy or candidate work.
                        ClipStore improved=old.journalFinished266()?idleTail264.publishCandidate(old,mux,lastVideo,endUs,videoCount):null;
                        if(improved!=null){store=improved;idleAnchor264=true;if(improved!=old){saved=true;if(!old.replacementPending269)old.discard();else old.close();}}
                        else idleTailSkipped264=true;
                    }catch(Exception|OutOfMemoryError failure){idleTailSkipped264=true;}
                }
                if(!saved){
                    if(store.replacementPending269){
                        store.close();error="Finalized recording retained. Reopen the recorder to complete safe saving.";
                    }else{store.publish();saved=true;}
                }
            }catch(Exception ex){
                store.close();
                error=store.recoverLater();
            }
            else if(mux!=null&&mux.keep()){
                store.close();error="Recording interrupted. Reopen the recorder to recover complete fragments.";
            }else store.discard();
            if(mux!=null)mux.completed(saved||!mux.keep());
            synchronized(this){Arrays.fill(pool,null);}
            pending.clear(); queue.clear();
        }
    }
}
