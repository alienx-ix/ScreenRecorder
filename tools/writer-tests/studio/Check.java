package com.hakunaalabs.screenrecorder.prototype;
import android.media.*;
import java.nio.*;
class Check {
    static void put(Writer w,boolean audio,int i,int size) throws Exception {
        ByteBuffer b=ByteBuffer.allocate(size+5);
        b.put(5,(byte)55);
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        info.set(5,size,0,i==0?1:0);
        w.put(audio,b,info,10000L*i);
        b.put(5,(byte)0);
    }
    static void end(Writer w,int video,int audio) throws Exception{
        w.endUs=10000L*video;w.ending=true;w.join(3000);
        if(w.isAlive()||!w.saved||w.mux.frames[0]!=video||w.mux.frames[1]!=audio||
                !w.mux.finished||!w.error.isEmpty())throw new AssertionError(w.error);
    }
    static Writer ready(boolean audio) throws Exception {
        Writer w=new Writer(null,audio);w.videoFormat=new MediaFormat();
        put(w,false,0,1024);
        return w;
    }
    static void finish(Writer w) throws Exception {
        w.ending=true;w.start();w.join(2500);
        if(w.isAlive())throw new AssertionError("writer timeout");
    }
    static void failed(Writer w) throws Exception {
        finish(w);
        if(w.saved || w.error.isEmpty() || !w.store.discarded || !w.store.closed)
            throw new AssertionError("cleanup");
    }
    public static void main(String[] args) throws Exception {
        Writer singles=new Writer(null,false);
        singles.videoFormat=new MediaFormat();singles.start();
        for(int i=0;i<125;i++)put(singles,false,i,170);
        end(singles,125,0);
        Writer mix=new Writer(null,true);
        mix.start();
        for(int i=0;i<40;i++){put(mix,false,i,230);put(mix,true,i,124);}
        mix.videoFormat=new MediaFormat();Thread.sleep(20);
        mix.audioFormat=new MediaFormat();
        end(mix,40,40);
        Writer late=new Writer(null,true);
        late.videoFormat=new MediaFormat();late.start();
        for(int i=0;i<160;i++)put(late,false,i,2000);
        Thread.sleep(120);
        if(!late.videoOnly)throw new AssertionError("late audio");
        put(late,true,0,100);
        end(late,160,0);
        Writer empty=new Writer(null,false);empty.start();empty.ending=true;empty.join();
        if(empty.saved||empty.error.isEmpty())throw new AssertionError("empty");
        Writer slow=new Writer(null,true);
        slow.videoFormat=new MediaFormat();
        put(slow,false,0,12000);slow.start();Thread.sleep(1300);
        if(!slow.videoOnly)throw new AssertionError("deadline");
        end(slow,1,0);
        Writer pressure=new Writer(null,true);pressure.videoFormat=new MediaFormat();pressure.start();
        for(int i=0;i<90;i++)put(pressure,false,i,100000);
        Thread.sleep(100);
        if(!pressure.videoOnly)throw new AssertionError("memory");
        end(pressure,90,0);
        Writer closed=ready(false);closed.store.failOpen=true;failed(closed);
        Writer full=ready(false);full.store.full=true;failed(full);
        Writer noStop=ready(false);noStop.store.mux.failStop=true;failed(noStop);
        Writer noWrite=ready(false);noWrite.store.mux.failAfter=0;failed(noWrite);
        Writer partial=ready(false);partial.store.mux.failAfter=1;put(partial,false,1,200);
        finish(partial);
        if(!partial.saved || partial.videoCount!=1 || partial.error.isEmpty() ||
                !partial.store.published)throw new AssertionError("recover partial");
        Writer hidden=ready(false);hidden.store.failPublish=true;finish(hidden);
        if(hidden.saved || !hidden.store.closed || !hidden.store.recovery ||
                hidden.store.discarded || hidden.error.isEmpty())throw new AssertionError("retain finalized");
        Writer silent=ready(true);silent.audioFormat=new MediaFormat();finish(silent);
        if(!silent.saved || silent.mux.tracks!=1 || !silent.videoOnly)throw new AssertionError("empty audio track");
        Writer stalled=ready(false);stalled.store.mux.delay=250;stalled.start();
        if(stalled.finishWithin(10000,10))throw new AssertionError("stall timeout");
        stalled.join(1500);
        if(!stalled.saved || stalled.writes.max<200000)throw new AssertionError("late save");
        Writer noKey=new Writer(null,false);noKey.videoFormat=new MediaFormat();
        put(noKey,false,1,100);failed(noKey);
        Writer order=ready(true);order.audioFormat=new MediaFormat();put(order,true,0,512);
        finish(order);
        if(!order.saved || order.audioCount!=1 || order.videoCount!=1 ||
                order.videoBytes!=1024 || order.highWater!=2)throw new AssertionError("immediate stop");
        Writer budget=new Writer(null,false);
        put(budget,false,0,Writer.MAX_BYTES);
        try{put(budget,false,1,512);throw new AssertionError("byte limit");}
        catch(java.io.IOException expected){if(!budget.overloaded)throw new AssertionError();}
        Writer count=new Writer(null,false);
        for(int i=0;i<Writer.COUNT;i++)put(count,false,i,256);
        try{put(count,false,Writer.COUNT,256);throw new AssertionError("count limit");}
        catch(java.io.IOException expected){if(!count.overloaded)throw new AssertionError();}
        Writer truncated=ready(false);truncated.frameRate=60;
        put(truncated,false,1,140);finish(truncated);
        if(!truncated.saved || truncated.mux.previous[0]!=26666)
            throw new AssertionError("do not stretch a stalled encoder tail");
        Writer idle=ready(false);idle.endUs=42000000;finish(idle);
        if(!idle.saved || idle.mux.previous[0]!=42000000)
            throw new AssertionError("preserve full static duration at clean EOS");
        Writer burst=new Writer(null,false);burst.videoFormat=new MediaFormat();burst.start();
        put(burst,false,0,3*1024*1024);
        for(int i=1;i<80;i++)put(burst,false,i,90000);
        end(burst,80,0);
        if(burst.peakBytes>Writer.MAX_BYTES || burst.highWater>Writer.COUNT)
            throw new AssertionError("bounded high bitrate burst");
        Writer reuse=new Writer(null,false);reuse.videoFormat=new MediaFormat();reuse.start();
        put(reuse,false,0,59000);
        for(int i=0;i<100 && reuse.active>0;i++)Thread.sleep(10);
        int allocated=reuse.allocated;
        put(reuse,false,1,48000);end(reuse,2,0);
        if(reuse.allocated!=allocated)throw new AssertionError("reuse nearby packet capacity");
        Writer portrait=ready(false);portrait.orientation=90;finish(portrait);
        if(!portrait.saved || portrait.mux.orientation!=90)throw new AssertionError("portrait rotation metadata");
        Writer temporary=new Writer(null,false);temporary.videoFormat=new MediaFormat();
        // Fill the bounded pool, then let a slow muxer recycle space. Producer
        // must wait instead of terminating prematurely.
        put(temporary,false,0,Writer.MAX_BYTES);
        temporary.store.mux.delay=180;temporary.start();
        put(temporary,false,1,512);end(temporary,2,0);
        if(!temporary.overloaded||temporary.peakBytes>Writer.MAX_BYTES)throw new AssertionError("retry full pool");
        Writer initialAudio=new Writer(null,true);initialAudio.audioFormat=new MediaFormat();
        initialAudio.start();
        for(int i=0;i<90;i++){put(initialAudio,true,i,180);Thread.sleep(2);}
        Thread.sleep(30);
        if(!initialAudio.error.isEmpty())throw new AssertionError("pre-keyframe audio");
        initialAudio.videoFormat=new MediaFormat();put(initialAudio,false,0,900);
        initialAudio.endUs=10000;initialAudio.ending=true;initialAudio.join(2500);
        if(!initialAudio.saved||initialAudio.videoCount!=1||initialAudio.audioCount>90)throw new AssertionError("delayed initial video");
        Writer reordered=ready(false);reordered.frameRate=60;reordered.store.mux.allowVideoReorder=true;
        put(reordered,false,2,150);put(reordered,false,1,150);finish(reordered);
        if(!reordered.saved||reordered.videoCount!=3||reordered.lastVideo!=20000||reordered.mux.previous[0]!=36666)
            throw new AssertionError("preserve encoder-order PTS and max presentation end");
        Writer drop=new Writer(null,false);drop.dropNonKey=true;
        for(int i=0;i<Writer.COUNT;i++)put(drop,false,i,256);
        put(drop,false,Writer.COUNT,256); // non-key, pool full: drop, no throw/block
        if(drop.droppedNonKey!=1)throw new AssertionError("smooth drop non-key");
        System.out.println("PASS 27 writer simulations");
    }
}
