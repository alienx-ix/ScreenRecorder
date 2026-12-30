package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Smooth920 {
    static int n;
    static void check(boolean b,String s){n++;if(!b)throw new AssertionError(s);}
    static Policy.Candidate p(int w,int h,int fps){
        Policy.Candidate p=new Policy.Candidate();p.w=w;p.h=h;p.rate=fps;p.level=2;p.hardware=true;return p;
    }
    static Policy.Candidate leader(int route,Policy.Candidate a,Policy.Candidate... rest){
        List<Policy.Candidate> l=new ArrayList<>();l.add(a);l.addAll(Arrays.asList(rest));
        Policy.smoothLoadOrder(l,route,a.rate);return l.get(0);
    }
    public static void main(String[] args){
        Policy.Candidate nativeHD=p(1080,2400,120),hd=p(720,1600,120);
        check(leader(0,nativeHD,hd)==hd,"same cadence lower pixel rate");
        for(int route=1;route<=8;route++)check(leader(route,nativeHD,hd)==nativeHD,"manual path is unchanged");
        hd.rate=90;check(leader(0,nativeHD,hd)==nativeHD,"do not sacrifice high rate");
        hd.rate=120;hd.qualityRatio=.8;check(leader(0,nativeHD,hd)==nativeHD,"reject quality-limited candidate");
        hd.qualityRatio=1;hd.rotated=true;check(leader(0,nativeHD,hd)==nativeHD,"no added GPU");
        hd.rotated=false;hd.benchImpact=true;check(leader(0,nativeHD,hd)==nativeHD,"avoid known impact");
        hd.benchImpact=false;nativeHD.liveMeasured=119;
        check(leader(0,nativeHD,hd)==nativeHD,"protect measured steady native");
        hd.liveMeasured=117;check(leader(0,nativeHD,hd)==hd,"matched proven cadence");
        nativeHD.benchKnown=true;nativeHD.benchRetention=.99;nativeHD.benchJank=.01;
        check(leader(0,nativeHD,hd)==nativeHD,"protect foreground tested anchor");
        hd.benchKnown=true;hd.benchRetention=.98;hd.benchJank=.02;
        check(leader(0,nativeHD,hd)==hd,"matched foreground evidence");
        Policy.Candidate tiny=p(480,1066,120);tiny.liveMeasured=120;tiny.benchKnown=true;tiny.benchRetention=1;
        check(leader(0,nativeHD,tiny)==nativeHD,"no silent 480p");
        for(int hz:new int[]{24,30,60,90,120,144,165,240}){
            for(int w:new int[]{720,864,1080,1440}){
                Policy.Candidate a=p(w,w*20/9,hz),b=p(720,1600,hz);
                long load=Policy.pixelRate(a);
                Policy.Candidate chosen=leader(0,a,b);
                check(chosen==a||Policy.pixelRate(chosen)*5<=load*4,"bounded load reduction");
                check(chosen.rate==hz&&chosen.edge()>=720,"keep HD and target");
            }
        }
        check(!Policy.missedSwapDeadline(10000,120),"normal 120Hz swap");
        check(Policy.missedSwapDeadline(13000,120),"relative missed deadline");
        check(!Policy.missedSwapDeadline(13000,60),"60Hz swap in deadline");
        check(Policy.missedSwapDeadline(26000,60),"60Hz late swap");
        check(!Policy.deadlineSwapCongested(120,15),"isolated relative misses");
        check(Policy.deadlineSwapCongested(120,24),"persistent relative misses");
        check(!Policy.deadlineSwapCongested(12,12),"idle sample insufficient");
        check(Policy.swapCongested(90,8),"original severe threshold retained");
        System.out.println("PASS "+n+" load-aware Smooth and deadline pressure assertions");
    }
}
