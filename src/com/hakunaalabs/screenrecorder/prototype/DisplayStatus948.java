package com.hakunaalabs.screenrecorder.prototype;

/** Display status only, deliberately separate from encoder FPS and policy. */
final class DisplayStatus948 {
    static String active(float hz) {
        return Float.isNaN(hz)||Float.isInfinite(hz)||hz<24||hz>240
                ?"Unavailable":Math.round(hz)+" Hz";
    }
    static String label(float hz,int supportedMax) {
        String current=active(hz);
        if(!current.equals("Unavailable"))supportedMax=Math.max(supportedMax,Math.round(hz));
        return "Display · "+(current.equals("Unavailable")?"active unavailable":current+" active")+
                " / "+supportedMax+" Hz max";
    }
}
