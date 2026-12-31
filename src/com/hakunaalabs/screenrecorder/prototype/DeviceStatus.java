package com.hakunaalabs.screenrecorder.prototype;

import android.app.ActivityManager;
import android.content.*;
import android.os.*;
import java.util.Locale;

/** One idle-only snapshot. Battery temperature never substitutes for SoC or thermal status. */
final class DeviceStatus {
    int thermal=-1,charge=-1,temp=Integer.MIN_VALUE;
    long available=-1,total=-1,free=-1;
    boolean saver,low,powerKnown;
    static DeviceStatus read(Context c){
        DeviceStatus s=new DeviceStatus();
        try{
            Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(b!=null){
                int t=b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
                if(t>=-400&&t<=1000)s.temp=t;
                int level=b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=b.getIntExtra(BatteryManager.EXTRA_SCALE,0);
                if(level>=0&&scale>0&&level<=scale)s.charge=Math.round(100f*level/scale);
            }
        }catch(RuntimeException ignored){}
        try{
            PowerManager pm=c.getSystemService(PowerManager.class);
            s.saver=pm.isPowerSaveMode();s.powerKnown=true;
            if(Build.VERSION.SDK_INT>=29)s.thermal=pm.getCurrentThermalStatus();
        }catch(RuntimeException ignored){}
        try{
            ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
            c.getSystemService(ActivityManager.class).getMemoryInfo(m);
            s.low=m.lowMemory;s.available=m.availMem;s.total=m.totalMem;
        }catch(RuntimeException ignored){}
        try{s.free=new StatFs(Environment.getExternalStorageDirectory().getPath()).getAvailableBytes();}
        catch(RuntimeException ignored){}
        return s;
    }
    int load(){return Policy.resource943(thermal,saver,low);}
    boolean storage(){return free>=0&&free<128L*1024*1024;}
    String heat(){
        if(thermal<0)return "Unavailable";
        String[] levels={"Normal","Light","Moderate","Severe","Critical","Emergency","Shutdown"};
        return levels[Math.min(thermal,levels.length-1)];
    }
    String battery(){return temp==Integer.MIN_VALUE?"Unavailable":String.format(Locale.getDefault(),"%.1f °C",temp/10.);}
    static String size(long bytes){
        if(bytes<0)return "Unavailable";
        if(bytes<1073741824L)return bytes/1048576+" MiB";
        return String.format(Locale.getDefault(),"%.1f GiB",bytes/1073741824.);
    }
    String warning(){
        if(storage())return "Low storage. Free space before recording.";
        if(thermal>=5)return "Emergency heat. Recording is blocked until the phone cools.";
        if(thermal==4)return "Critical heat. Cooling is recommended. Tap Record to review 480p at 30 fps.";
        if(thermal==3)return "High heat. Tap Record to review a lighter one-time setup.";
        if(saver)return "Battery saver may limit refresh rate and recording FPS.";
        if(thermal==2)return "Thermal pressure may reduce FPS during recording.";
        if(low)return "Low available memory may cause stutter.";
        return "";
    }
}
