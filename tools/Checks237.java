package com.hakunaalabs.screenrecorder.prototype;

import java.util.*;
import android.content.Context;

import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;
class Checks237 {
    static int checks;
    static void check(boolean b,String name){
        if(!b)throw new AssertionError(name);
        checks++;
    }
    static void motion(boolean stalls){
        Policy.Motion m=new Policy.Motion();
        Policy.Pacing p=new Policy.Pacing(120);
        long us=0;p.add(0,0);
        for(int i=0;i<20;i++){
            int n=stalls&&i%5>=3?36:120;
            for(int j=0;j<n;j++){
                int gap=n==36&&j==18?708333:8333;
                m.gap(gap);us+=gap;p.add(us,us);
            }
            m.sample(120,120);
        }
        check(m.ready(),"motion eligible");
        check(Policy.uncertainMotion(m,p)==stalls,"confidence");
        System.out.printf(Locale.ROOT,"motion %.1f full %.1f gaps %d uncertain %b%n",m.fps(),p.fps(),p.over100,Policy.uncertainMotion(m,p));
    }
    static Choice candidate(String name){
        Choice p=new Choice();
        p.name=name;p.mime="video/avc";p.w=1080;p.h=2400;p.rate=120;p.bits=32000000;
        p.configured=0;p.hardware=p.liveLong931=p.actualTail944=true;
        p.liveMeasured=111;p.motion95=12;p.motion99=18;p.liveStability=.98;
        return p;
    }
    static void fill(Screen d,Settings s,Choice p,int n,double fps){
        long now=System.currentTimeMillis()-600000;
        String value="";
        for(int i=0;i<n;i++){
            now+=20000;
            value=Policy.History.read(value,now,p.rate).prepend(now,i==2?111:fps,12,18,p.rate);
        }
        AutoOptions947.data.put(historyKey(d,s,p,0),value);
    }
    static void routes(){
        Context c=AutoOptions947.context();Screen d=new Screen(c);
        Settings s=new Settings(c);s.preset(AUTO);s.autoOptimize=true;
        Choice a=candidate("a"),b=candidate("b");
        List<Choice> pair=Arrays.asList(a,b);
        Plan plan=new Plan(pair,pair,"",null);
        check(Policy.measuredRoute(pair,a,true)==a,"baseline tie");
        fill(d,s,a,3,102);fill(d,s,b,2,114);
        check(repeatedRoute(c,d,s,plan,a)==a,"insufficient history");
        saveHistory(c,d,s,b,0,111,12,18);
        check(repeatedRoute(c,d,s,plan,a)==b,"three clean observations");
        check(pair.get(0)==a,"order preserved");
        s.load=1;check(repeatedRoute(c,d,s,plan,a)==a,"live load");s.load=0;
        s.audio=1;check(repeatedRoute(c,d,s,plan,a)==a,"audio isolation");s.audio=0;
        b.highProfile=true;check(repeatedRoute(c,d,s,plan,a)==a,"profile");b.highProfile=false;
        b.preferred=1;check(repeatedRoute(c,d,s,plan,a)==a,"variant");b.preferred=-1;
        check(repeatedRoute(c,d,s,new Plan(pair,pair,"",b),a)==a,"trial");
        AutoOptions947.data.put(d.key(s)+".pressureAt",System.currentTimeMillis());
        check(repeatedRoute(c,d,s,plan,a)==a,"pressure");
        AutoOptions947.data.clear();
        Random r=new Random(237);
        for(int i=0;i<50000;i++){
            Choice q=candidate("b");
            int reason=r.nextInt(20);
            switch(reason){
                case 0:q.w--;break;case 1:q.h++;break;case 2:q.rate=90;break;
                case 3:q.bits--;break;case 4:q.rotated=true;break;case 5:q.hardware=false;break;
                case 6:q.motion99++;break;case 7:q.motion95++;break;case 8:q.qualityRatio=.9;break;
                case 9:q.benchImpact=true;break;case 10:q.liveStability=.95;break;
                case 11:q.unverifiedHardware=true;break;case 12:q.probe=true;break;
                case 13:q.blockedMask=1;break;case 14:q.detailCooldown931=true;break;
                case 15:q.liveFactor=.99;break;case 16:q.liveMeasured--;break;
                case 17:q.mime="video/hevc";break;case 18:q.name="a";break;
                case 19:q.configured=-1;break;
            }
            check(!Policy.repeatPeer(q,a),"unsafe change "+reason);
        }
    }
    static void history(){
        long now=9000000;
        for(String row:new String[]{"","bad","8999999,NaN,1,2","8999999,104,1,Infinity",
                "9000001,110,10,15","7200000,105,10,15","8999999,110,12,8"})
            check(Policy.History.read(row,now,120).count==0,"bad history");
        String value="";
        for(int i=0;i<8;i++){
            now+=10000;
            value=Policy.History.read(value,now,120).prepend(now,110+i,10,16,120);
        }
        Policy.History h=Policy.History.read(value,now,120);
        check(h.count==3&&Policy.History.median(h.fps)==116,"rolling median");
        check(Policy.History.read(value,now+1800000,120).count==0,"expiry");
        check(!Policy.History.improves(h,h),"tie");
        Policy.History alt=Policy.History.read(value,now,120);
        Arrays.fill(alt.p95,8);check(Policy.History.improves(alt,h),"p95");
        alt.p99[0]=20;check(!Policy.History.improves(alt,h),"latest regression");
        alt.p99[0]=16;Arrays.fill(alt.p95,10);alt.fps[0]=120;
        check(!Policy.History.improves(alt,h),"one spike");
    }
    public static void main(String[] args){
        System.setProperty("test.rate","120");motion(true);motion(false);history();routes();
        System.out.println("PASS "+checks+" history and route assertions");
    }
}
