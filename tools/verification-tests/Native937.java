package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import static com.hakunaalabs.screenrecorder.prototype.Global934.*;
public class Native937 {
 static int n;
 static void ok(boolean b){if(!b)throw new AssertionError("Native937 "+n);n++;}
 public static void main(String[] args){
  C avc=unknown(1080,120,false),hevc=unknown(1080,120,true),a60=unknown(1080,60,false),h60=unknown(1080,60,true);
  C working=new C(720,120,false);working.liveMeasured=93.1;
  C gpu=new C(640,120,true);gpu.rotated=true;
  List<C> pool=Arrays.asList(gpu,working,a60,h60,avc,hevc,avc);
  List<C> pick=Policy.native937(pool,1080,2400,120);
  ok(pick.size()==4);ok(pick.get(0).rate==120&&pick.get(1).rate==120);
  ok(pick.get(0).hevc()!=pick.get(1).hevc());
  ok(pick.get(2).rate==60&&pick.get(3).rate==60);
  ok(Policy.knownFallback937(pool,1080)==working);
  ok(Policy.native937(pool,1080,2400,60).size()==2);
  ok(Policy.native937(pool,1080,2402,120).isEmpty());
  avc.blockedMask=2;hevc.benchImpact=true;
  ok(Policy.native937(pool,1080,2400,120).size()==2);
  h60.configured=1;ok(Policy.native937(pool,1080,2400,120).get(0)==h60);
  a60.hardware=false;ok(Policy.native937(pool,1080,2400,120).size()==1);
  working.liveMeasured=0;ok(Policy.knownFallback937(pool,1080)==null);
  for(int edge:new int[]{480,720,864,1080,1440,2160})for(int hz:new int[]{60,90,120,144,165}){
   C p=unknown(edge,hz,true);p.h=edge;p.w=edge*2;
   ok(Policy.native937(Collections.singletonList(p),edge*2,edge,hz).size()==1);
  }
  System.out.println("PASS "+n+" native priority checks");
 }
}
