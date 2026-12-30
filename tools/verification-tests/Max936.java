package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Max936 {
 static int n;
 static void check(boolean b){if(!b)throw new AssertionError("Max936 "+n);n++;}
 static Policy.Candidate gpu(int size,int rate){Policy.Candidate p=Modes935.make(size,rate);p.rotated=true;return p;}
 public static void main(String[] args){
  Policy.Candidate low=gpu(640,120),hd=gpu(720,90),big=gpu(864,60),direct=Modes935.make(720,120);
  direct.probe=true;direct.configured=-1;direct.level=0;
  List<Policy.Candidate> a=new ArrayList<>(Arrays.asList(low,big,hd,Modes935.make(480,120)));
  a.sort(Modes935::rank);
  check(a.get(0)==hd);
  List<Policy.Candidate> probes=Collections.singletonList(direct);
  check(Policy.maxDirect936(a,probes,120)==direct);
  check(Policy.maxDirect936(a,probes,60)==null);
  check(Policy.maxDirect936(Collections.singletonList(hd),probes,120)==null);
  direct.blockedMask=1;check(Policy.maxDirect936(a,probes,120)==null);direct.blockedMask=0;
  direct.benchImpact=true;check(Policy.maxDirect936(a,probes,120)==null);direct.benchImpact=false;
  direct.configured=1;check(Policy.maxDirect936(a,probes,120)==null);
  check(Modes935.rank(direct,hd)<0);
  direct.liveMeasured=48;check(Modes935.rank(direct,hd)>0);
  low.liveMeasured=Policy.liveCadence(120,115.3,86.8,1537,17736000,true,false);
  check(low.liveMeasured==86.8&&Modes935.rank(low,hd)>0);
  low.liveMeasured=118;check(Modes935.rank(low,hd)<0);
  check(Policy.maxDirect936(Collections.singletonList(low),probes,120)==null);
  System.out.println("PASS "+n+" Max936 simulated profile and fallback checks");
 }
}
