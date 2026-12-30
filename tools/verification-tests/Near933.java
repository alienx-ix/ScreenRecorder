package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Near933 {
 static int n;
 static void check(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
 static Policy.Candidate p(int edge,int rate,double motion,double full,double stability){
   Policy.Candidate p=new Policy.Candidate();p.w=edge;p.h=edge*20/9;p.rate=rate;
   p.hardware=true;p.name="vendor.codec";p.probe=true;p.configured=1;
   p.nearFps933=motion;p.nearFull933=full;p.nearStability933=stability;return p;
 }
 static Policy.Candidate pick(int r,int route,boolean enabled,boolean pressure,Policy.Candidate...p){
   Policy.DetailPick931<Policy.Candidate> got=Policy.nearPick933(Arrays.asList(p),r,route,enabled,pressure);
   if(got==null)return null;check(!got.trial,"recorded profiles only");return got.candidate;
 }
 public static void main(String[] args){
   Policy.Candidate lo=p(480,120,114.9,111.1,1),mid=p(640,120,106,101.7,.92),hi=p(720,120,93,79.7,.87);
   mid.detailRejected931=true;hi.detailRejected931=true;
   check(pick(120,0,true,false,lo,mid,hi)==mid,"reported 640p retained, slow 720 rejected despite old strict result");
   mid.nearFull933=0;check(pick(120,0,true,false,lo,mid,hi)==mid,"migration: previous validated clean clip has no stored full fps");
   mid.nearFull933=101.7;
   check(pick(120,0,true,true,lo,mid,hi)==null,"pressure prevents promotion");
   check(pick(120,6,true,false,lo,mid,hi)==null,"manual geometry not changed");
   check(pick(120,0,false,false,lo,mid,hi)==null,"auto off");
   check(Policy.nearLegacy933(1000,1001,2000,106,.92,120),"same-session clean legacy evidence");
   check(!Policy.nearLegacy933(1000,15000,16000,106,.92,120),"later rejection is not earlier session");
   check(!Policy.nearLegacy933(1000,999,2000,106,.92,120),"out of order evidence");
   check(!Policy.nearLegacy933(1000,1001,86401001,106,.92,120),"expired evidence");
   check(!Policy.nearLegacy933(1000,1001,2000,93,.87,120),"bad legacy cadence");
   for(int r:new int[]{24,30,60,90,120,144,165,240}){
     lo=p(480,r,r*.99,r*.98,.99);mid=p(640,r,r*.98,r*.96,.96);hi=p(720,r,r*.97,r*.95,.95);
     check(pick(r,0,true,false,lo,mid,hi)==hi,"globally capable phones retain 720");
     hi.nearStability933=.85;
     check(pick(r,0,true,false,lo,mid,hi)==mid,"tail stability guards large");
     hi.nearStability933=.95;hi.nearFull933=r*.65;
     check(pick(r,0,true,false,lo,mid,hi)==mid,"weak full capture cannot promote");
     hi.nearFull933=r*.95;hi.benchImpact=true;
     check(pick(r,0,true,false,lo,mid,hi)==mid,"foreground benchmark impact prevents promotion");
     hi.benchImpact=false;hi.configured=-1;
     check(pick(r,0,true,false,lo,mid,hi)==mid,"unconfigured codec cannot promote");
     hi.configured=1;hi.rotated=true;
     check(pick(r,0,true,false,lo,mid,hi)==mid,"direct only");
     hi.rotated=false;hi.nearFps933=r*.8;
     check(pick(r,0,true,false,lo,mid,hi)==mid,"slow profile excluded");
     mid.nearFps933=0;
     check(pick(r,0,true,false,lo,mid,hi)==null,"missing/revoked proof falls back");
     mid.nearFps933=r*.98;mid.rate=r-1;
     check(pick(r,0,true,false,lo,mid,hi)==null,"do not silently lower fps target");
   }
   System.out.println("PASS "+n+" measured cross-device near-maximum cadence checks");
 }
}
