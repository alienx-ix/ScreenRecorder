package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import static com.hakunaalabs.screenrecorder.prototype.Global934.*;
public class Backup938 {
 static int n;
 static void ok(boolean b){if(!b)throw new AssertionError("Backup938 "+n);n++;}
 public static void main(String[] args){
  C avc=unknown(1080,120,false),hevc=unknown(1080,120,true),a60=unknown(1080,60,false),h60=unknown(1080,60,true);
  C direct=unknown(720,120,false);direct.configured=1;
  C gpu=new C(640,120,true);gpu.rotated=true;
  List<C> ranked=Arrays.asList(gpu,direct);
  List<C> nativeList=Arrays.asList(avc,hevc,a60,h60);
  ok(Policy.native937(nativeList,1080,2400,120).size()==4);
  for(C p:nativeList)p.blockedMask=2;
  ok(Policy.native937(nativeList,1080,2400,120).isEmpty());
  ok(Policy.knownFallback937(ranked,1080)==null);
  ok(Policy.directBackup938(ranked,1080,120)==direct);
  direct.liveMeasured=93.1;ok(Policy.directBackup938(ranked,1080,120)==direct);
  direct.liveMeasured=35;ok(Policy.directBackup938(ranked,1080,120)==null);
  direct.liveMeasured=0;direct.blockedMask=2;ok(Policy.directBackup938(ranked,1080,120)==null);
  direct.blockedMask=0;direct.benchImpact=true;ok(Policy.directBackup938(ranked,1080,120)==null);
  direct.benchImpact=false;direct.configured=-1;ok(Policy.directBackup938(ranked,1080,120)==null);
  C fast=new C(480,120,false),shape=new C(720,90,false);shape.rotated=true;
  ok(Policy.maxDirect936(Arrays.asList(gpu,fast,shape),Arrays.asList(direct),120)==direct);
  ok(Policy.rejected938(100,1));ok(!Policy.rejected938(100,0));ok(!Policy.rejected938(100,101));
  ok(!Policy.rejected938(604800001L,1));
  ok(Policy.pressure(3,false,5,704*1024,18)==2);
  ok(Policy.pressure(2,false,5,704*1024,18)==0);
  System.out.println("PASS "+n+" Max direct fallback, expiry and thermal checks");
 }
}
