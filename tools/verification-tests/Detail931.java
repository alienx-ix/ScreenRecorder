package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Detail931 {
    static int n;
    static void check(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
    static Policy.Candidate p(int edge,int rate){
        Policy.Candidate p=new Policy.Candidate();p.w=edge;p.h=edge*20/9;p.rate=rate;p.hardware=true;p.level=2;p.name="generic.encoder";return p;
    }
    static Policy.DetailPick931<Policy.Candidate> pick(int target,int route,boolean enabled,boolean pressure,Policy.Candidate...p){
        return Policy.detailPick931(Arrays.asList(p),target,route,enabled,pressure);
    }
    static void strong(Policy.Candidate p,double fps){
        p.liveMeasured=fps;p.liveLong931=true;p.liveStability=.99;
    }
    public static void main(String[] args){
        for(int hz:new int[]{24,30,60,90,120,144,165,240}){
            Policy.Candidate lo=p(480,hz),mid=p(600,hz),hi=p(720,hz);
            check(pick(hz,0,true,false,lo,mid,hi)==null,"display or listed rate alone cannot justify detail");
            hi.detailReserve931=true;
            Policy.DetailPick931<Policy.Candidate> pp=pick(hz,0,true,false,lo,mid,hi);
            check(pp!=null&&pp.candidate==hi&&pp.trial,"strong device can try 720 at native target");
            check(pick(hz,3,true,false,lo,hi)==null,"manual 480 lock unchanged");
            check(pick(hz,4,true,false,lo,hi)==null,"manual 720 lock unchanged");
            check(pick(hz,0,false,false,lo,hi)==null,"optimization disabled");
            check(pick(hz,0,true,true,lo,hi)==null,"recent real pressure suppresses detail rise");
            hi.detailCooldown931=true;
            check(pick(hz,0,true,false,lo,hi)==null,"unproven repeated trial suppressed");
            hi.detailCooldown931=false;hi.probe=true;hi.configured=0;
            check(pick(hz,0,true,false,lo,hi)==null,"unlisted probe not promoted on capability alone");
            hi.probe=false;hi.configured=-1;hi.detailReserve931=false;
            strong(lo,hz*.98);
            pp=pick(hz,0,true,false,lo,mid,hi);
            check(pp!=null&&pp.candidate==mid&&pp.trial,"bounded 480->600 progressive trial");
            strong(mid,hz*.98);
            pp=pick(hz,0,true,false,lo,mid,hi);
            check(pp!=null&&pp.candidate==mid&&!pp.trial,"actual comparable detail retained beyond workload cushion");
            pp=pick(hz,0,true,false,mid,hi);
            check(pp!=null&&pp.candidate==hi&&pp.trial,"bounded 600->720 trial");
            strong(hi,hz*.97);
            hi.detailRejected931=true;
            check(pick(hz,0,true,false,lo,hi)==null,"recent failed full clip cannot promote even with high motion");
            hi.detailRejected931=false;
            pp=pick(hz,0,true,false,lo,mid,hi);
            check(pp!=null&&pp.candidate==hi&&!pp.trial,"720 retained with comparable actual fps");
            hi.liveMeasured=hz*.76;
            pp=pick(hz,0,true,false,lo,mid,hi);
            check(pp!=null&&pp.candidate==mid,"slower high-res never retained");
            hi.liveMeasured=0;hi.liveLong931=false;hi.detailFps931=hz*.97;hi.detailStability931=.98;
            pp=pick(hz,0,true,false,lo,mid,hi);
            check(pp!=null&&pp.candidate==hi&&!pp.trial,"persisted successful exact profile");
            hi.benchImpact=true;
            check(pick(hz,0,true,false,lo,hi)==null,"foreground harmed profile refused");
            hi.benchImpact=false;hi.rotated=true;
            check(pick(hz,0,true,false,lo,hi)==null,"no speculative GPU");
            hi.rotated=false;hi.rate=Math.max(1,hz-1);
            check(pick(hz,0,true,false,lo,hi)==null,"do not trade requested high FPS for pixels");
            hi.rate=hz;hi.unverifiedHardware=true;
            check(pick(hz,0,true,false,lo,hi)==null,"exclude unverified hardware");
            hi.unverifiedHardware=false;hi.blockedMask=7;
            check(pick(hz,0,true,false,lo,hi)==null,"failed setup cooldown");
            check(Policy.detailPass931(hz,hz*.95,hz*.85,.98),"qualified recorded motion");
            check(!Policy.detailPass931(hz,hz*.80,hz*.75,.98),"low cadence cannot certify detail");
            check(!Policy.detailPass931(hz,hz*.95,hz*.60,.98),"idle dominated clip not proof");
            check(!Policy.detailPass931(hz,hz*.95,hz*.90,.80),"unsteady timing not proof");
        }
        Policy.Candidate old=p(480,120),hd=p(720,120);
        strong(old,116);hd.level=1;hd.detailReserve931=true;
        check(pick(120,0,true,false,old,hd).candidate==hd,"manufacturer achievable lower-bound headroom");
        old.benchKnown=true;old.benchRetention=.99;old.benchJank=.01;
        check(pick(120,0,true,false,old,hd)==null,"do not replace foreground-tested anchor with untested");
        System.out.println("PASS "+n+" cross-device adaptive detail selection and fallback checks");
    }
}
