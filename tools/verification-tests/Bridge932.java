package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Bridge932{
    static int n;
    static void check(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
    static Policy.Candidate p(int edge,int rate,boolean probe,String name){
        Policy.Candidate p=new Policy.Candidate();
        p.w=edge;p.h=edge*20/9;p.nominalEdge=edge;p.rate=rate;p.hardware=true;p.probe=probe;p.level=probe?0:2;
        p.name=name;p.configured=probe?-1:1;
        return p;
    }
    static void recorded(Policy.Candidate p,double fps,double stability){
        p.bracketFps932=fps;p.bracketStability932=stability;
    }
    static Policy.Candidate pick(int rate, int route,boolean enable,boolean pressure,List<Policy.Candidate> known,Policy.Candidate...unknown){
        return Policy.bridgePick932(known,Arrays.asList(unknown),rate,route,enable,pressure);
    }
    public static void main(String[] args){
        for(int rate:new int[]{72,90,120,144,165,240}){
            Policy.Candidate low=p(480,rate,false,"vendor.a"),high=p(720,rate,false,"vendor.a");
            Policy.Candidate mid=p(540,rate,true,"vendor.a"),other=p(576,rate,true,"vendor.a"),large=p(640,rate,true,"vendor.a");
            recorded(low,rate*.96,.99);recorded(high,rate*.78,.87);
            List<Policy.Candidate> known=Arrays.asList(low,high);
            check(pick(rate,0,true,false,known,large,other,mid)==mid,"nearest intermediate, not unsafe full HD jump");
            check(known.get(0)==low,"baseline order stays intact");
            check(pick(rate,3,true,false,known,mid)==null,"explicit lock not probed");
            check(pick(rate,0,true,true,known,mid)==null,"pressure prohibits trial");
            check(pick(rate,0,false,false,known,mid)==null,"auto opt off");
            high.configured=-1;check(pick(rate,0,true,false,known,mid)==null,"listed untested big tuple is not bracket");
            high.configured=1;high.bracketFps932=0;check(pick(rate,0,true,false,known,mid)==null,"no real upper recording");
            recorded(high,rate*.78,.87);
            low.bracketStability932=.8;check(pick(rate,0,true,false,known,mid)==null,"need smooth lower capture");
            low.bracketStability932=.99;
            mid.detailCooldown931=true;check(pick(rate,0,true,false,known,mid,other)==null,"do not skip cooled nearest tier");
            mid.detailCooldown931=false;mid.blockedMask=1;check(pick(rate,0,true,false,known,mid,other)==null,"do not bypass failed nearest geometry");
            mid.blockedMask=0;mid.name="vendor.b";check(pick(rate,0,true,false,known,mid)==null,"never infer another encoder supports size");
            mid.name="vendor.a";mid.rate=rate-1;check(pick(rate,0,true,false,known,mid)==null,"preserve rate");
            mid.rate=rate;mid.rotated=true;check(pick(rate,0,true,false,known,mid)==null,"do not trial GPU in direct");
            mid.rotated=false;mid.unverifiedHardware=true;check(pick(rate,0,true,false,known,mid)==null,"hardware proof required");
            mid.unverifiedHardware=false;mid.probe=false;mid.configured=1;recorded(mid,rate*.80,.85);
            check(pick(rate,0,true,false,Arrays.asList(low,mid,high),other)==null,"poor intermediate stops larger exploration");
            recorded(mid,rate*.97,.99);
            check(pick(rate,0,true,false,Arrays.asList(mid,low,high),other)==other,"qualifying 540 permits next step");
            check(pick(rate,0,true,false,Arrays.asList(low,high),large)==null,"bounded increase from 480");
        }
        for(int route:new int[]{Policy.DIRECT_540,Policy.DIRECT_600,Policy.DIRECT_640}){
            int edge=Policy.lockEdge(route);
            check(Policy.strictDirect(route)&&Policy.smoothRoute921(route)==route,"manual intermediate is strict direct");
            check(Policy.smoothSize921(route,edge,edge*20/9,1080,2400,edge),"manual exact matching geometry");
            check(!Policy.smoothSize921(route,480,1066,1080,2400,edge),"no manual silent 480 downgrade");
            check(!Policy.smoothSize921(route,edge,edge*20/9,480,1066,edge),"no upscale of weak/small screen");
            Policy.Candidate test=p(edge,120,true,"vendor.x");
            check(Policy.adaptiveDiscovery921(Collections.emptyList(),Arrays.asList(test),120,route)==test,"allow bounded exact intermediate configure");
        }
        Policy.Candidate l=p(480,120,false,"c2.qti.avc.encoder"),h=p(720,120,false,"c2.qti.avc.encoder"),q=p(540,120,true,"c2.qti.avc.encoder");
        recorded(l,114.9,1.0);recorded(h,93,.87);h.detailRejected931=true;
        check(pick(120,0,true,false,Arrays.asList(l,h),q)==q,"reported 480/720 pair allows 540 unlisted trial, not 720 promotion");
        System.out.println("PASS "+n+" bounded intermediate bracket, global route and failure checks");
    }
}
