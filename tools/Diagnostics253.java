package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class Diagnostics253{
 static int checks;
 static void ck(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
 static class Clip {Policy.Pacing p;Policy.Motion m;Clip(int rate){p=new Policy.Pacing(rate);m=new Policy.Motion();}}
 static Clip clip(int rate,int seconds,int mode){
  Clip a=new Clip(rate);long t=0;a.p.add(t,t);
  for(int sec=0;sec<seconds;sec++){
   double sum=0;long emitted=0;
   for(int i=0;i<rate;i++){
    double step=1000000.0/rate;
    if(mode==1){step*=i%10==0?1.8:i%10==1?.2:1.;}
    if(mode==2){step*=i%10==0?2.:8./9.;}
    if(mode==3&&sec==4&&i==30)step=180000;
    if(mode==4)step=1000000;
    if(mode==5)step*=2.; // steady lower cadence: check separately, not jitter
    sum+=step;long next=Math.round(sum),g=next-emitted;emitted=next;t+=g;
    a.p.add(t,t);a.m.gap(g);
   }
   a.m.sample(rate,rate);a.m.observeRefresh(rate,rate);
  }
  return a;
 }
 static boolean promote(Clip a,double score,boolean fresh){
  int r=a.p.fps;Policy.Candidate x=new Policy.Candidate(),y=new Policy.Candidate();
  for(Policy.Candidate c:Arrays.asList(x,y)){c.hardware=true;c.name="test";c.rate=r;c.level=3;c.configured=0;}
  x.w=720;x.h=1600;y.w=864;y.h=1920;x.autoKnown934=true;x.autoFresh934=fresh;
  x.autoMotion934=a.m.fps();x.autoFull934=a.p.fps();x.autoStability934=score;
  return Policy.autoNext944(x,Arrays.asList(x,y),Collections.emptyList(),r)==y;
 }
 public static void main(String[]args){
  for(int rate:new int[]{60,72,90,96,100,120,144,165,180,200,240}){
   Clip clean=clip(rate,12,0);double good=Policy.sessionStability(clean.m,clean.p,true);
   ck(!clean.m.repeatedIrregular252()&&good>=.99&&promote(clean,good,true),"uniform "+rate);
   // Both irregular cases have the same mean as uniform, on all targets
   // whose frame count is divisible by 10, and almost identical otherwise.
   for(int kind=1;kind<=2;kind++){
    Clip bad=clip(rate,12,kind);double score=Policy.sessionStability(bad.m,bad.p,true);
    ck(bad.m.repeatedIrregular252()&&score<.90&&!promote(bad,score,true),"warning cannot promote "+rate+" kind "+kind);
    ck(!promote(clean,good,false),"unvalidated old evidence cannot promote");
    System.out.printf(Locale.US,"%d target: %.2f avg, %d/%d misses, score %.3f, higherTrial=false%n",rate,bad.p.fps(),bad.p.gaps,bad.p.intervals,score);
   }
   Clip shortBad=clip(rate,6,2);double raw=Policy.smoothStability(shortBad.p.fps(),shortBad.p.distribution.percentile(95),shortBad.p.distribution.percentile(99));
   ck(shortBad.m.repeatedIrregular252()&&Policy.cadenceStability252(raw,shortBad.m)<.90,"short motion "+rate);
  }
  Clip stall=clip(60,12,3);ck(Policy.ambiguousLongGap252(stall.m,stall.p),"single severe gap inconclusive");
  Clip idle=clip(60,12,4);ck(!idle.m.ready()&&!idle.m.repeatedIrregular252()&&!idle.m.uneven60(),"idle no false warning");
  Clip mixed=new Clip(60);long mixedTime=0;mixed.p.add(0,0);
  for(int second=0;second<16;second++){
    if(second<3||second>=13){mixedTime+=1000000;mixed.p.add(mixedTime,mixedTime);mixed.m.gap(1000000);}
    else for(int i=0;i<60;i++){long d=Math.round((i+1)*1000000./60)-Math.round(i*1000000./60);mixedTime+=d;mixed.p.add(mixedTime,mixedTime);mixed.m.gap(d);}
    mixed.m.observeRefresh(60,60);mixed.m.sample(60,60);
  }
  ck(mixed.m.ready()&&!mixed.m.repeatedIrregular252()&&!mixed.m.uneven60()&&Policy.ambiguousLongGap252(mixed.m,mixed.p),"mixed idle and motion is inconclusive, not false lag");
  for(int recurrence:new int[]{1,2}){
    Clip few=new Clip(60);long ft=0;few.p.add(0,0);
    for(int sec=0;sec<12;sec++){for(int i=0;i<60;i++){
      boolean miss=recurrence==2?(i==0||i==30):sec==3&&i==0;
      boolean compensate=recurrence==2?(i==1||i==31):sec==3&&i==1;
      long d=miss?30000:compensate?3334:16667;ft+=d;few.p.add(ft,ft);few.m.gap(d);
    }few.m.observeRefresh(60,60);few.m.sample(60,60);}
    ck(few.m.repeatedIrregular252()==(recurrence==2),"single vs recurring moderate gap");
  }
  Policy.Candidate base=new Policy.Candidate(),same=new Policy.Candidate(),large=new Policy.Candidate();
  base.w=same.w=720;base.h=same.h=1600;base.rate=same.rate=60;large.w=864;large.h=1920;large.rate=60;
  ck(!Policy.increasesWork252(base,same)&&Policy.increasesWork252(base,large),"hold permits same-workload improvement, not larger trial");

  // Continuous 60 fps at a 120 target is lower cadence, not irregular timing.
  Clip low= new Clip(120);long t=0;low.p.add(0,0);
  for(int sec=0;sec<12;sec++){for(int i=0;i<60;i++){long g=Math.round((i+1)*1000000./60)-Math.round(i*1000000./60);t+=g;low.p.add(t,t);low.m.gap(g);}low.m.observeRefresh(120,120);low.m.sample(120,120);}
  ck(low.m.ready()&&!low.m.repeatedIrregular252()&&Policy.sessionStability(low.m,low.p,true)>=.99&&!promote(low,1,true),"steady lower cadence not fake jitter");
  long now=1000000L;
  ck(!Policy.currentPromotionProof252(false,0,now),"legacy proof cannot promote");
  ck(Policy.currentPromotionProof252(true,0,now),"fresh validated proof");
  ck(!Policy.currentPromotionProof252(true,now-299999,now)&&Policy.currentPromotionProof252(true,now-300000,now),"temporary hold expires");
  ck(!Policy.currentPromotionProof252(true,now+1,now),"clock rollback retains veto");
  for(int heat=-1;heat<=6;heat++){ck(Policy.protectCoolHistory252(true,heat)==(heat<0||heat>=2),"hot or unavailable history");ck(!Policy.protectCoolHistory252(false,heat),"other modes unchanged");}
  System.out.println("PASS "+checks+" multi-rate same-mean, short, isolated stall, idle, lower cadence, proof expiry and heat checks");
 }
}
