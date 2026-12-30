package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Recovery942 {
    static int n;
    static void check(boolean ok){if(!ok)throw new AssertionError("case "+n);n++;}
    static Policy.Candidate make(int e,int rate,boolean probe){
        Policy.Candidate p=new Policy.Candidate();p.name="vendor";p.rate=rate;p.hardware=true;
        p.w=p.nominalEdge=e;p.h=e*20/9;p.probe=probe;p.shapeListed939=true;return p;
    }
    public static void main(String[] args){
        Policy.Candidate slow=make(1080,30,false),fast=make(720,120,false),same=make(1080,60,true),test=make(720,120,true);
        check(Policy.fastHD942(Arrays.asList(slow,fast),slow,120)==fast);
        check(Policy.retry942(Arrays.asList(same,test),slow,60,true)==same);
        check(Policy.retry942(Arrays.asList(test),slow,120,false)==test);
        check(Policy.retry942(Arrays.asList(test),slow,60,false)==null);
        check(Policy.retry942(Arrays.asList(make(720,60,true)),slow,60,true)==null);
        test.blockedMask=1;check(Policy.retry942(Arrays.asList(test),slow,120,false)==null);
        test.blockedMask=0;test.benchImpact=true;check(Policy.retry942(Arrays.asList(test),slow,120,false)==null);
        fast.liveMeasured=23;check(Policy.fastHD942(Arrays.asList(fast),slow,120)==slow);
        check(Policy.recent942(120000,1));check(!Policy.recent942(120001,1));
        check(!Policy.recent942(10,11));check(!Policy.recent942(10,0));
        check(Policy.canTry942(200000,1,true,0,false));
        check(!Policy.canTry942(200000,1,true,0,true));
        check(!Policy.canTry942(200000,1,false,0,false));
        check(!Policy.canTry942(200000,1,true,2,false));
        check(!Policy.canTry942(200000,120000,true,0,false));
        for(int hz=24;hz<=240;hz++){
            check(Policy.cap942(hz,0,false,0)==hz);
            check(Policy.cap942(hz,0,true,0)==Math.min(60,hz));
            check(Policy.cap942(hz,2,false,0)==Math.min(30,hz));
            check(Policy.cap942(hz,1,false,0)==Math.min(60,hz));
            check(Policy.cap942(hz,0,false,40)==Math.min(40,hz));
            for(int rate:Policy.rates(hz,hz)){
                Policy.Candidate proposed=make(720,rate,true);
                check(Policy.retry942(Arrays.asList(proposed),slow,hz,false)==(rate==hz&&hz>60?proposed:null));
            }
        }
        System.out.println("PASS "+n+" FPS recovery, same-size retry, cooldown and load checks");
    }
}
