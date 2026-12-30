package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class WarmMax945{
 static int n;
 static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 static Policy.Candidate p(int edge,int rate,boolean gpu,boolean probe){
  Policy.Candidate p=new Policy.Candidate();p.name="vendor.avc";p.w=edge;p.h=edge*20/9;p.nominalEdge=edge;
  p.rate=rate;p.hardware=true;p.rotated=gpu;p.probe=probe;p.level=probe?0:2;return p;
 }
 public static void main(String[] args){
  Policy.Candidate a=p(640,120,true,false),b=p(864,60,true,false),c=p(864,60,false,true),nativ=p(1080,60,false,true),h=p(720,60,true,false);
  List<Policy.Candidate> all=Arrays.asList(a,b,h,c,nativ);
  check(Policy.warmMaxBackup945(all,a,60,120,3,true)==b,"864p60 beats 640p120 at active60, lower pixel workload");
  check(Policy.warmMaxBackup945(all,a,120,120,3,true)==a,"active high refresh not capped");
  check(Policy.warmMaxBackup945(all,a,60,120,0,true)==a,"cool plan preserved");
  check(Policy.warmMaxBackup945(all,a,60,120,3,false)==a,"balanced mode untouched");
  check(Policy.warmMaxBackup945(all,a,60,120,1,true)==a,"battery saver plan preserved");
  check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,3,true,false,1000000,0)==c,"exact same-codec rotation evidence permits one lower-workload direct attempt");
  check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,3,true,true,1000000,0)==null,"recent real overload");
  check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,3,true,false,1000000,900000)==null,"trial cooldown");
  c.blockedMask=1;check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,3,true,false,1000000,0)==null,"previous failure excluded");
  c.blockedMask=0;c.name="other.avc";
  check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,3,true,false,1000000,0)==null,"no cross-component inference");
  c.name=b.name;check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,2,true,false,1000000,0)==null,"severe heat never relaxed");
  check(Policy.warmDirect945(all,Collections.emptyList(),b,1080,60,120,3,false,false,1000000,0)==null,"opt out");
  System.out.println("PASS "+n+" moderate Max fallback and safety guard checks");
 }
}
