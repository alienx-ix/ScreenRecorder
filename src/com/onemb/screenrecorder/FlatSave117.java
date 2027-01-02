package com.onemb.screenrecorder;

import android.app.ActivityManager;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import java.io.*;
import java.nio.channels.FileChannel;

/** Post-stop only. A verified playback-ready copy replaces an unpublished original
 * through the existing durable transaction. Manual repair never replaces a saved clip. */
final class FlatSave117 {
    private static void guard(ClipStore source,long deadline,boolean manual)throws IOException{
        if(SystemClock.elapsedRealtime()>=deadline||Thread.currentThread().isInterrupted())throw new IOException("Playback conversion timed out");
        if(ReadyPlan.heat(source.context)>=3)throw new IOException("Phone is hot. Try playback repair after cooling.");
        if(manual&&(RecorderService.current!=null||RecorderService.savingLate()))throw new IOException("Recording started");
    }
    private static ClipStore create(ClipStore source,int video,int audio,boolean manual,long deadline)throws IOException{
        guard(source,deadline,manual);
        if(source.temporary)throw new IOException("Temporary recording");
        ActivityManager am=source.context.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();am.getMemoryInfo(memory);
        if(memory.lowMemory)throw new IOException("Not enough available memory for playback repair");
        ClipStore candidate=null;boolean committed=false;
        try(IdleTail264.ReadFile file=new IdleTail264.ReadFile(source);FileInputStream in=file.stream()){
            long size=in.getChannel().size();
            if(size<=0||size>Long.MAX_VALUE-(16L<<20)||!Recovery.space(source.context,size+(16L<<20)))throw new IOException("Not enough free space for a playback copy");
            if(!manual&&!source.journalFinished266())throw new IOException("Could not journal original recording");
            candidate=new ClipStore(source.context);candidate.candidate266=true;candidate.begin();
            FlatPlayback117.Result result;
            // Rate-limit thermal checks to one poll per 250 ms; no hot capture-loop work.
            final long[] next={0};
            FlatPlayback117.Guard check=()->{
                long now=SystemClock.elapsedRealtime();
                if(now>=deadline||Thread.currentThread().isInterrupted())throw new IOException("Playback conversion timed out");
                if(now>=next[0]){guard(source,deadline,manual);next[0]=now+250;}
            };
            if(candidate.fd!=null){
                try(FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(candidate.fd.getFileDescriptor()))){
                    result=FlatPlayback117.convert(in.getChannel(),out.getChannel(),check,video,audio);
                }
            }else try(RandomAccessFile out=new RandomAccessFile(candidate.old,"rw")){
                result=FlatPlayback117.convert(in.getChannel(),out.getChannel(),check,video,audio);
            }
            FileSeal269 seal=candidate.prepareSeal270(deadline-SystemClock.elapsedRealtime());
            try(IdleTail264.ReadFile trial=new IdleTail264.ReadFile(candidate);FileInputStream back=trial.stream()){
                result.verify(back.getChannel(),check);
            }
            guard(source,deadline,manual);
            if(manual){
                if(!seal.same(candidate.prepareSeal270(deadline-SystemClock.elapsedRealtime())))throw new IOException("Playback copy changed");
                candidate.publish();committed=true;return candidate;
            }
            ClipStore saved=candidate.commitReplacement270(source,seal,deadline-SystemClock.elapsedRealtime());committed=true;return saved;
        }finally{
            if(candidate!=null&&!committed){
                if(source.replacementPending269){candidate.close();candidate.endSession();}
                else candidate.discard();
            }
        }
    }
    static ClipStore automatic(ClipStore source,MovieSink mux,long video,long audio)throws IOException{
        if(mux.movie==null||video<=0||video>FlatPlayback117.MAX_SAMPLES||audio>FlatPlayback117.MAX_SAMPLES)return null;
        return create(source,(int)video,(int)audio,false,SystemClock.elapsedRealtime()+6000);
    }
    static String manual(android.content.Context app,ClipStore.Clip clip)throws IOException{
        ClipStore source=new ClipStore(app);source.uri=clip.uri;
        // For already-flat files preserve the existing verified still-tail tool.
        boolean fragments;
        try(IdleTail264.ReadFile file=new IdleTail264.ReadFile(source);FileInputStream in=file.stream()){
            FileChannel channel=in.getChannel();fragments=channel.size()>=72&&FlatPlayback117.read(channel,0,72).getLong(40)==Fragments.MAGIC;
        }
        if(!fragments)return IdleTail264.seekCopy285(app,clip);
        create(source,-1,-1,true,SystemClock.elapsedRealtime()+120000);
        return "Playback-ready MP4 copy saved. Original unchanged.";
    }
}
