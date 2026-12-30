package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Global934 {
 static int n;
 static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 static class C extends Policy.Candidate{
   final boolean h265;C(int edge,int rate,boolean h){h265=h;w=edge;this.h=edge*20/9;this.rate=rate;name=h?"vendor.hevc":"vendor.avc";nominalEdge=edge;hardware=true;configured=1;level=2;}
   public boolean hevc(){return h265;}
 }
 static C observed(int e,int r,boolean h,double motion,double full,double stable){C p=new C(e,r,h);p.autoKnown934=true;p.autoFresh934=true;p.autoMotion934=motion;p.autoFull934=full;p.autoStability934=stable;return p;}
 static C unknown(int e,int r,boolean h){C p=new C(e,r,h);p.configured=-1;p.probe=true;p.level=0;return p;}
 static C winner(int t,C... c){return Policy.globalWinner934(Arrays.asList(c),t);}
 static C trial(C base,List<C> ranked,C...probes){return Policy.globalTrial934(base,ranked,Arrays.asList(probes),base.rate);}
 public static void main(String[] args){
  C lo=observed(480,120,true,110.5,99.7,.92),mid=observed(640,120,false,106,101.3,.92),hd=observed(720,120,false,93,79.6,.87);
  check(winner(120,lo,mid,hd)==mid,"latest 480 HEVC and 640 AVC: near-equal cadence, better detail");
  C fast=observed(480,120,false,114.9,110.7,1);
  check(winner(120,lo,mid,hd,fast)==fast,"stable faster 480 AVC wins over detail");
  check(winner(120,lo,fast)==fast,"codec chosen by actual cadence not preference");
  C worse=observed(480,120,true,62,58,.78),other=unknown(480,120,false);
  check(winner(120,worse)==worse,"weak real baseline is still known");
  check(trial(worse,Arrays.asList(worse),other)==other,"low FPS can evaluate alternate codec");
  worse.autoFresh934=false;check(trial(worse,Arrays.asList(worse),other)==null,"migrated result retained first, no speculative trial");worse.autoFresh934=true;
  other.autoTried934=true;check(trial(worse,Arrays.asList(worse),other)==null,"no repeated weak-profile trial");
  for(int rate:new int[]{24,30,60,90,120,144,165,240}){
   C base=observed(480,rate,false,rate*.99,rate*.97,.99);
   C step=unknown(540,rate,false),next=unknown(576,rate,false),big=unknown(720,rate,false),gpu=unknown(540,rate,false);gpu.rotated=true;
   check(winner(rate,step,big)==null,"fresh device cannot pretend measured");
   check(trial(base,Arrays.asList(base),big,next,step,gpu)==step,"fresh baseline enables smallest bounded step without upper bracket");
   step.autoTried934=true;check(trial(base,Arrays.asList(base),next,step,big)==null,"don't bypass attempted nearest tier");
   step.autoTried934=false;step.configured=1;step.autoKnown934=true;step.autoFresh934=true;step.autoMotion934=rate*.98;step.autoFull934=rate*.96;step.autoStability934=.98;
   check(winner(rate,base,step)==step,"strong detail retained");
   check(trial(step,Arrays.asList(base,step),next,big)==next,"gradual device-local progression");
   C higher=observed(720,rate,false,rate*.99,rate*.99,.99);
   check(winner(rate,base,step,higher)==higher,"high end device not artificially capped");
   higher.autoStability934=.82;check(winner(rate,base,step,higher)==step,"frame stability first");
   higher.autoStability934=.99;higher.benchImpact=true;check(winner(rate,base,step,higher)==step,"reject tested foreground impact");
   higher.benchImpact=false;higher.rotated=true;check(winner(rate,base,step,higher)==step,"direct path only");
   higher.rotated=false;higher.rate=rate-1;check(winner(rate,base,step,higher)==step,"target rate preserved");
   base.benchKnown=true;base.benchRetention=.99;base.benchJank=.01;check(trial(base,Arrays.asList(base),unknown(540,rate,false))==null,"matched foreground proof not replaced by unknown");
   base.benchKnown=false;step.autoMotion934=rate*.65;check(winner(rate,base,step)==base,"rejected slower step returns to champion");
  }
  System.out.println("PASS "+n+" global measured Smooth selection and progressive discovery checks");
 }
}
