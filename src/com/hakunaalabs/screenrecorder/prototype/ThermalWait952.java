package com.hakunaalabs.screenrecorder.prototype;

/** User-started setup waits without running encoders while Android reports severe heat. */
final class ThermalWait952 {
    static final int RUN=0, WAIT=1, STOP=2;
    static final long POLL_MS=3000, MAX_WAIT_MS=300000;
    private long waitingSince=-1;
    private int safe;
    boolean cooling(){return waitingSince>=0;}
    int next(long now,int load,boolean cancelled){
        if(cancelled)return STOP;
        if(load==2){
            if(waitingSince<0)waitingSince=now;
            safe=0;
            return now-waitingSince>=MAX_WAIT_MS?STOP:WAIT;
        }
        if(waitingSince>=0){
            if(now-waitingSince>=MAX_WAIT_MS)return STOP;
            if(++safe<2)return WAIT;
            waitingSince=-1;safe=0;
        }
        return RUN;
    }
}
