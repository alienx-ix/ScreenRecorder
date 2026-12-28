package com.hakunaalabs.screenrecorder.prototype;

import java.util.Arrays;

/** Runs on a desktop JDK without an Android runtime or external dependencies. */
public final class PolicyTest {
    static int count;
    static void check(String label,boolean ok) {
        if(!ok)throw new AssertionError(label);
        count++;
    }
    public static void main(String[] args) {
        check("90 Hz auto",Policy.rates(90,60)[0]==60);
        check("90 Hz smooth",Arrays.equals(Policy.rates(90,0),new int[]{90,60,45,30}));
        check("120 Hz smooth",Policy.rates(120,0)[0]==120);
        check("144 Hz smooth",Policy.rates(144,0)[0]==144);
        check("60 Hz cap",Policy.rates(60,120)[0]==60);
        check("explicit 45",Policy.rates(90,45)[0]==45);
        check("16 pixel alignment",Policy.aligned(1080,16)==1072);
        check("even alignment",Policy.aligned(721,1)==720);
        check("AVC",Policy.bitrate(1600,720,60,false,false)==6566400);
        check("HEVC",Policy.bitrate(1600,720,60,true,false)<6566400);
        check("cap",Policy.bitrate(3840,2160,144,false,true)==50000000);
        check("floor",Policy.bitrate(640,320,24,true,false)==1000000);
        check("quality AVC up",Policy.bitrate(1080,2400,60,false,true)>Policy.bitrate(1080,2400,60,false,false));
        check("quality AVC value",Policy.bitrate(1080,2400,60,false,true)==22900320);
        check("quality HEVC value",Policy.bitrate(1080,2400,60,true,true)==16391808);
        check("smooth bitrate unchanged",Policy.bitrate(720,1600,120,false,false)==13132800);
        check("quality floor",Policy.bitrate(480,1066,30,false,true)>=1535040);
        check("AAC still waiting",!Policy.startWithoutAudio(999,143,4194303));
        check("AAC timed out",Policy.startWithoutAudio(1000,120,100));
        check("AAC count limit",Policy.startWithoutAudio(700,144,300000));
        check("AAC byte limit",Policy.startWithoutAudio(500,75,4194304));
        for(int fps:new int[]{30,60,90,120,144}){
            Policy.Pacing m=new Policy.Pacing(fps);
            for(int i=0;i<=fps*31;i++){
                long pts=Math.round(1000000.0*i/fps);
                m.add(pts,5000000000L+pts);
            }
            check("sustained "+fps,m.sustained() && m.gaps==0);
            check("clock offset "+fps,!m.overloaded && m.peakDelay==0);
            m.resetSegment();
            m.add(90000000,5500000000L);
            check("pause excluded "+fps,m.gaps==0);
            m.add(90100000,5500100000L);
            check("100ms gap "+fps,m.gaps==1 && m.worstUs==100000);
            if(fps>30)check("skip calibration "+fps,!m.sustained());
        }
        Policy.Pacing m=new Policy.Pacing(60);
        m.add(0,1000000);m.add(16667,1200000);m.add(33333,1050000);
        check("transient latency",!m.overloaded && m.peakDelay>160000);
        m.add(50000,1300000);m.add(2050000,3400000);
        check("sustained pressure",m.overloaded);
        System.out.println("PASS " + count + " policy checks");
    }
}
