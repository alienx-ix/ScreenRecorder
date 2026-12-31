package com.hakunaalabs.screenrecorder.prototype;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/** Read-only, user-invoked battery guidance. Never changes the OS configuration. */
final class BatteryReliability {
    static final int UNKNOWN=-1,NO=0,YES=1;
    private BatteryReliability(){}
    static int state(boolean value){return value?YES:NO;}

    static final class Status {
        final int exempt,restricted,saver;
        Status(int exempt,int restricted,int saver){
            this.exempt=exempt;this.restricted=restricted;this.saver=saver;
        }
        boolean attention(){return restricted==YES||saver==YES;}
        String summary(){
            if(restricted==YES)return "Restricted";
            if(saver==YES)return "Saver on";
            if(exempt==YES)return "Exempt";
            if(exempt==NO)return "Optimized";
            return "Check settings";
        }
        String details(){
            return "Battery optimization: "+(exempt==YES?"Exempt":exempt==NO?"Standard":"Unavailable")
                +"\nBackground restriction: "+(restricted==YES?"Restricted":restricted==NO?"None reported":"Unavailable")
                +"\nBattery Saver: "+(saver==YES?"On":saver==NO?"Off":"Unavailable");
        }
        String guidance(){
            if(restricted==YES)return "Android reports a background restriction. If recording stops when switching apps, review this app's battery settings.";
            if(saver==YES)return "Battery Saver is on. Your phone may limit background activity or performance.";
            if(exempt==YES)return "This app is exempt from Android battery optimization. Device-specific restrictions may still apply.";
            return "Only change battery settings if your phone interrupts background recording. Standard optimization is supported.";
        }
    }
    static Status read(Context context){
        int exempt=UNKNOWN,restricted=UNKNOWN,saver=UNKNOWN;
        try{
            PowerManager pm=context.getSystemService(PowerManager.class);
            if(pm!=null)exempt=state(pm.isIgnoringBatteryOptimizations(context.getPackageName()));
        }catch(RuntimeException unavailable){}
        try{
            PowerManager pm=context.getSystemService(PowerManager.class);
            if(pm!=null)saver=state(pm.isPowerSaveMode());
        }catch(RuntimeException unavailable){}
        // Background restriction is a distinct API from the Doze allowlist.
        if(Build.VERSION.SDK_INT>=28)try{
            ActivityManager am=context.getSystemService(ActivityManager.class);
            if(am!=null)restricted=state(am.isBackgroundRestricted());
        }catch(RuntimeException unavailable){}
        return new Status(exempt,restricted,saver);
    }
    private static Intent appDetails(Activity activity){
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",activity.getPackageName(),null));
    }
    private static boolean launch(Activity activity,Intent intent){
        try{activity.startActivity(intent);return true;}catch(RuntimeException unavailable){return false;}
    }
    // No REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission or exemption dialog.
    // Some Android vendors do not provide the standard screen; app details
    // and general settings are safe fallback destinations.
    static boolean open(Activity activity,boolean list){
        Intent optimization=new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
        if(list){
            if(launch(activity,optimization)||launch(activity,appDetails(activity)))return true;
        }else{
            if(launch(activity,appDetails(activity))||launch(activity,optimization))return true;
        }
        return launch(activity,new Intent(Settings.ACTION_SETTINGS));
    }
}
