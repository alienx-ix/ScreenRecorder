package com.hakunaalabs.screenrecorder.prototype;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;

/** Metadata only. No projection, encoder, file creation or benchmark during launch. */
final class ReadyPlan {
    private static ReadyPlan slot;
    private static long generation;
    final String key;
    final long at;
    final Plan plan;
    private ReadyPlan(String key,Plan plan){
        this.key=key;this.plan=plan;at=SystemClock.elapsedRealtime();
    }
    static int heat(Context c){
        if(Build.VERSION.SDK_INT>=29)try{return c.getSystemService(PowerManager.class).getCurrentThermalStatus();}
        catch(RuntimeException ignored){}
        return -1;
    }
    static int load(Context c){
        int thermal=0;boolean saver=false,low=false;
        try{
            PowerManager pm=c.getSystemService(PowerManager.class);
            saver=pm.isPowerSaveMode();
            if(Build.VERSION.SDK_INT>=29)thermal=pm.getCurrentThermalStatus();
        }catch(RuntimeException ignored){}
        try{
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
            c.getSystemService(ActivityManager.class).getMemoryInfo(info);
            low=info.lowMemory;
        }catch(RuntimeException ignored){}
        return Policy.resource943(thermal,saver,low);
    }
    private static String key(Context c,Settings s,Screen d){
        return smartKey(d,s)+"."+d.hz+"."+d.dpi+"."+s.load+"."+s.autoOptimize+"."+s.nativeFirst+
            "."+requestedSide(c,s,d)+"."+requested(c,s,d)+"."+pressureStamp(c,s,d,System.currentTimeMillis())+"."+RecorderService.finished;
    }
    static synchronized long reset(){slot=null;return ++generation;}
    static String prepare(Context c,Settings s,Screen d,long token){
        s.load=load(c);
        try{
            if(!ClipStore.mounted())return "Movies storage unavailable";
            if(new android.os.StatFs(android.os.Environment.getExternalStorageDirectory().getPath()).getAvailableBytes()<128L*1024*1024)
                return "Low storage · Free space before recording";
        }catch(RuntimeException unavailable){ /* Writer checks the actual destination. */ }
        if(s.load==2)return heat(c)>=5?"Too hot · Cooling required":"Phone hot · Tap Record to check options";
        if(d.maxHz<Policy.MIN_CAPTURE)return "Display below 60 Hz";
        String id=key(c,s,d);
        Plan p=Profiles.list(c,s,d);
        synchronized(ReadyPlan.class){
            if(generation!=token||RecorderService.current!=null)return null;
            if(p.candidates.isEmpty())return "No 60 fps hardware profile";
            slot=new ReadyPlan(id,p);
        }
        Choice q=p.candidates.get(0);
        return (q.hardware?"":"Compatibility · ")+q.edge()+"p  ·  up to "+q.rate+" fps  ·  "+(q.hevc()?"HEVC":"H.264");
    }
    static synchronized Plan peek(long token){return token==generation&&slot!=null?slot.plan:null;}
    static Plan take(Context c,Settings s,Screen d){
        ReadyPlan cached;
        synchronized(ReadyPlan.class){cached=slot;reset();}
        return cached!=null&&Policy.fresh941(SystemClock.elapsedRealtime()-cached.at,cached.key,key(c,s,d))?cached.plan:null;
    }
}
