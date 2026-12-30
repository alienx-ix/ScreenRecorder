package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Modes935 {
 static int n;
 static void check(boolean b){if(!b)throw new AssertionError("case "+n);n++;}
 static Policy.Candidate make(int e,int fps){return new Global934.C(e,fps,true);}
 static int rank(Policy.Candidate a,Policy.Candidate b){return Policy.compareMax935(a,b,1080,120);}
 public static void main(String[] args){
  int[] expected={0,0,1,3};
  for(int i=0;i<4;i++)check(Policy.mode935(i)==expected[i]);
  check(Policy.mode935(999)==0);
  Policy.Candidate a=make(1080,120), b=make(720,120), c=make(1080,30);
  check(rank(a,b)<0);check(rank(b,c)<0);check(Policy.compareResolution(c,b,0,60)<0);
  a.liveMeasured=39;check(rank(b,a)<0);
  b.benchImpact=true;check(rank(a,b)<0);
  b.benchImpact=false;b.hardware=false;check(rank(a,b)<0);
  b.hardware=true;b.probe=true;b.configured=-1;check(rank(a,b)<0);
  for(boolean hevc:new boolean[]{false,true}){
   check(Policy.maxBits935(1080,2400,120,hevc)>Policy.bitrate(1080,2400,120,hevc,true));
   check(Policy.maxBits935(4320,7680,240,hevc)==160000000);
  }
  List<Policy.Candidate> start=new ArrayList<>(Arrays.asList(make(480,120),make(540,120),make(720,120)));
  check(Policy.balanceAuto935(start,120)&&start.get(0).edge()==540);
  Collections.swap(start,0,1);start.get(1).benchImpact=true;check(!Policy.balanceAuto935(start,120));
  start.get(1).benchImpact=false;start.get(0).liveMeasured=118;check(!Policy.balanceAuto935(start,120));
  List<Policy.Candidate> set=new ArrayList<>();
  for(int e:new int[]{480,600,720,864,1080,1440})for(int r:new int[]{24,30,60,90,120,144})set.add(make(e,r));
  set.sort(Modes935::rank);
  for(int i=0;i<set.size();i++)for(int j=i;j<set.size();j++){
   check(rank(set.get(i),set.get(j))<=0);check(rank(set.get(j),set.get(i))>=0);
  }
  System.out.println("Modes935 passed "+n+" assertions");
 }
}
