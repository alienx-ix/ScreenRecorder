package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;

/** Presentation only: a metadata plan is not a successfully configured encoder. */
final class PresetPreview249 {
    private PresetPreview249(){}
    static String estimate(int edge,int rate,boolean hevc,boolean hardware){
        return (hardware?"Estimated setup: ":"Compatibility estimate: ")+edge+"p · "+rate+" fps target · "+(hevc?"HEVC":"H.264");
    }
    static String key(Profiles.Screen screen,Profiles.Settings settings){
        return Profiles.smartKey(screen,settings)+".savedPreview249."+settings.autoOptimize+"."+settings.nativeFirst;
    }
    static String saved(int width,int height,int rate,boolean hevc){
        if(width<=0||height<=0||rate<=0)return "";
        return "Last saved: "+Math.min(width,height)+"p · "+rate+" fps target · "+(hevc?"HEVC":"H.264");
    }
    static String last(Context c,Profiles.Screen screen,Profiles.Settings settings){
        try{
            String saved=Profiles.prefs(c).getString(key(screen,settings),"");
            if(saved!=null&&!saved.isEmpty())return saved;
            // Upgrading prior builds can show the historical configured target,
            // but it was not necessarily a completed recording.
            String previous=Profiles.prefs(c).getString(Profiles.smartKey(screen,settings)+".desc","");
            return previous!=null&&previous.matches("[0-9]{2,4}p · [0-9]{2,3} fps")?"Previous setup: "+previous+" target":"";
        }catch(RuntimeException unavailable){return "";}
    }
    static String summary(String planned,String previous){
        if(planned==null||planned.isEmpty())return "Checking device…";
        if(!planned.startsWith("Estimated setup:")&&!planned.startsWith("Compatibility estimate:"))return planned;
        return planned+(previous==null||previous.isEmpty()?"":"\n"+previous)+"\nFinal setup checked at Record";
    }
}
