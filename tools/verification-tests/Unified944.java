package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Unified944 {
 static int n;
 static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 static class C extends Policy.Candidate {
  boolean h265;
  C(int edge,int fps,boolean h){w=edge;this.h=edge*20/9;rate=fps;h265=h;hardware=true;level=2;nominalEdge=edge;name=h?"vendor.hevc":"vendor.avc";}
  public boolean hevc(){return h265;}
 }
 static C proof(int edge,int fps,boolean h,double v,double full,double stab){
  C p=new C(edge,fps,h);p.configured=1;p.autoKnown934=p.autoFresh934=true;p.autoMotion934=v;p.autoFull934=full;p.autoStability934=stab;
  p.liveMeasured=v;p.liveStability=stab;p.liveLong931=p.actualTail944=true;return p;
 }
 static C unknown(int edge,int fps,boolean h){return new C(edge,fps,h);}
 public static void main(String[] args){
  C a=proof(480,120,false,114.9,111.1,1),b=proof(640,120,false,106,101.7,.92),c=proof(720,90,false,89,89,.98);
  check(Policy.autoLeader944(Arrays.asList(a,b,c),c,120)==b,"unified balanced fixture: 640 measured");
  C slow=proof(720,120,false,93,79.7,.87);
  check(Policy.autoLeader944(Arrays.asList(a,b,slow),slow,120)==b,"slow 720 not chosen");
  b.benchImpact=true;check(Policy.autoLeader944(Arrays.asList(a,b,slow),slow,120)==a,"reject harmed 640");b.benchImpact=false;
  for(int rate:new int[]{60,90,120,144,165,240}){
   C base=proof(480,rate,false,rate*.99,rate*.98,.99);
   C step=unknown(540,rate,false),next=unknown(576,rate,false),large=unknown(640,rate,false);
   check(Policy.autoLeader944(Arrays.asList(base,step),step,rate)==base,"measured baseline retained");
   check(Policy.autoNext944(base,Arrays.asList(base),Arrays.asList(large,next,step),rate)==step,"bounded step without upper bracket");
   step.autoTried934=true;
   check(Policy.autoNext944(base,Arrays.asList(base),Arrays.asList(large,next,step),rate)==null,"no repeated or skipped failed tier");
   step.autoTried934=false;step.detailCooldown931=true;
   check(Policy.autoNext944(base,Arrays.asList(base),Arrays.asList(large,next,step),rate)==null,"cooldown respected");
   step.detailCooldown931=false;base.autoFresh934=false;
   check(Policy.autoNext944(base,Arrays.asList(base),Arrays.asList(step),rate)==null,"migrated evidence retained before fresh clip");
   base.autoFresh934=true;
   C fast=proof(1080,rate,true,rate*.98,rate*.97,.98);
   check(Policy.autoLeader944(Arrays.asList(base,fast),base,rate)==fast,"powerful device verified 1080p");
   fast.autoStability934=.72;check(Policy.autoLeader944(Arrays.asList(base,fast),fast,rate)==base,"cadence stability first");
   C verified=proof(720,rate,false,rate*.98,rate*.97,.98);
   C hd=unknown(864,rate,false);check(Policy.autoNext944(verified,Arrays.asList(verified),Arrays.asList(hd),rate)==hd,"above720 discovery supported");
   C weak=proof(480,rate,false,rate*.60,rate*.59,.84),alt=unknown(480,rate,true);
   check(Policy.autoNext944(weak,Arrays.asList(weak),Arrays.asList(alt,step),rate)==alt,"alternate codec before larger pixels");
   alt.autoTried934=true;check(Policy.autoNext944(weak,Arrays.asList(weak),Arrays.asList(alt,step),rate)==null,"weak profile no bigger jump");
  }
  C nativeSlow=proof(1080,120,false,58,58,.82),native60=proof(1080,60,false,59,58,.99),backup=proof(720,120,false,105,103,.96);
  check(Policy.nativeSlow944(nativeSlow,backup),"recent poor native rejected when proven fallback");
  check(!Policy.nativeSlow944(native60,backup),"native first retains genuine stable 60");
  nativeSlow.actualTail944=false;check(!Policy.nativeSlow944(nativeSlow,backup),"no assumption from incomplete evidence");
  check(Policy.negotiatedMismatch944(120,60)&&!Policy.negotiatedMismatch944(60,59.94)&&!Policy.negotiatedMismatch944(120,0),"exact reported negotiation guards");
  check(Policy.oldRate944(30)&&!Policy.oldRate944(0)&&!Policy.oldRate944(60),"migration warning only explicit low rate");
  Policy.ThermalGuard944 g=new Policy.ThermalGuard944();check(!g.stop(1000,3)&&!g.stop(2000,4)&&!g.stop(6999,4)&&g.stop(7000,4),"critical heat sustained grace");
  check(!g.stop(7100,2)&&!g.stop(7200,4)&&g.stop(7250,5),"recovery resets; emergency stops");
  Policy.Budget budget=new Policy.Budget();
  int bits=10000000;
  check(budget.adjust(0,0,bits,true)==bits,"initial budget unchanged");
  check(budget.adjust(4000000,7000000,bits,true)==bits,"single overshoot no trim");
  check(budget.adjust(8000000,14000000,bits,true)==9100000,"sustained overshoot bounded trim");
  check(budget.adjust(8100000,14000000,bits,false)==bits,"unstable/idle pressure restores target");
  System.out.println("PASS "+n+" unified planner, progression, native safety, negotiation, thermal and bitrate checks");
 }
}
