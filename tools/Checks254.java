package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class Checks254 {
 static int checks;
 static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static Diagnostics253.Clip clip(int rate,int multiple,int spacing,int seconds){
  Diagnostics253.Clip a=new Diagnostics253.Clip(rate);long t=0;a.p.add(t,t);
  for(int sec=0;sec<seconds;sec++){
   long base=t;
   for(int i=1;i<=rate;i++){
    if(sec%spacing==0&&i>=rate/2&&i<rate/2+multiple-1)continue;
    long pts=base+Math.round(i*1000000./rate);long g=pts-t;t=pts;a.p.add(t,t);a.m.gap(g);
   }
   a.m.sample(rate,rate);a.m.observeRefresh(rate,rate);
  }
  return a;
 }
 public static void main(String[] args){
  for(int rate:new int[]{60,72,90,96,100,120,144,165,180,200,240}){
   for(int frames:new int[]{3,4,5,6})for(int seconds:new int[]{12,24,120})for(int spacing:new int[]{1,2,3,4}){
    Diagnostics253.Clip a=clip(rate,frames,spacing,seconds);
    double score=Policy.sessionStability(a.m,a.p,true);
    boolean ambiguous=Policy.uncertainMotion(a.m,a.p)||Policy.ambiguousLongGap252(a.m,a.p);
    if(!ambiguous){
      ck(a.m.repeatedIrregular252()&&score<.90,"severe recurring gap "+rate+" "+frames+" "+seconds+" "+spacing);
      ck(!Diagnostics253.promote(a,score,true),"no larger profile "+rate);
    }else ck(ambiguous,"inconclusive source");
   }
   Diagnostics253.Clip good=clip(rate,1,1,24);double score=Policy.sessionStability(good.m,good.p,true);
   ck(score>=.99&&Diagnostics253.promote(good,score,true),"steady "+rate);
   Diagnostics253.Clip isolated=clip(rate,3,99,24);ck(!isolated.m.repeatedIrregular252(),"isolated "+rate);
  }
  for(int mask=0;mask<64;mask++){
   boolean b=Policy.customRuntimeFailure254((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0,(mask&32)!=0);
   ck(b==(mask==33),"only genuine Custom pre-frame runtime failure "+mask);
  }
  for(int heat=-1;heat<=6;heat++){
   ck(Policy.cleanAuto(true,false,false,0,true,heat,false,true)==(heat>=0&&heat<=1),"known cool "+heat);
   ck(Policy.rankAuto254(true,false,false,0,true,heat,false,true)==(heat<=1),"unknown ranking "+heat);
   ck(Policy.protectCoolHistory252(true,heat)==(heat<0||heat>=2),"preserve history "+heat);
  }
  System.out.println("PASS "+checks+" sparse cadence, no false isolated warning, typed runtime gate and thermal/ranking checks");
 }
}
