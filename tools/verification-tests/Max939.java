package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import static com.hakunaalabs.screenrecorder.prototype.Global934.*;
public class Max939 {
 static int n;
 static void ok(boolean b){if(!b)throw new AssertionError("Max939 "+n);n++;}
 public static void main(String[] args){
  C a=unknown(1080,120,false),b=new C(1080,60,false),c=unknown(1080,90,true);
  a.shapeListed939=c.shapeListed939=true;
  List<C> pool=Arrays.asList(b,a,c);
  ok(Policy.native939(pool,1080,2400,120).get(0)==a);
  a.blockedMask=2;ok(Policy.native939(pool,1080,2400,120).get(0)==c);
  ok(Policy.native939(Collections.singletonList(c),1080,2400,120).get(0)==c);
  c.benchImpact=true;ok(Policy.native939(pool,1080,2400,120).get(0)==b);
  C ref=new C(720,120,false),next=unknown(800,120,false),shape=new C(800,60,false);
  ref.liveMeasured=101;ref.liveStability=.94;shape.rotated=true;
  List<C> ranked=Arrays.asList(ref,shape);
  List<C> probes=Collections.singletonList(next);
  ok(Policy.nextDirect939(ref,ranked,probes,1080,120)==next);
  ok(Policy.nextDirect939(ref,Collections.singletonList(ref),probes,1080,120)==null);
  ref.liveStability=.71;ok(Policy.nextDirect939(ref,ranked,probes,1080,120)==null);
  ref.liveStability=.94;next.blockedMask=2;
  ok(Policy.nextDirect939(ref,ranked,probes,1080,120)==null);
  next.blockedMask=0;next.configured=1;next.liveMeasured=83;next.liveStability=.90;
  ok(Policy.bestDirect939(Arrays.asList(next,ref),1080,120)==ref);
  next.liveMeasured=104;next.liveStability=.96;
  ok(Policy.bestDirect939(Arrays.asList(ref,next),1080,120)==next);
  C slow=new C(720,60,false),fast=unknown(720,120,false),capacity=new C(640,120,false);
  slow.liveMeasured=59;capacity.rotated=true;
  ok(Policy.nextDirect939(slow,Arrays.asList(slow,capacity),Arrays.asList(fast),1080,120)==fast);
  ok(Policy.nextDirect939(slow,Arrays.asList(slow),Arrays.asList(fast),1080,120)==null);
  fast.configured=1;ok(Policy.bestDirect939(Arrays.asList(slow,fast),1080,120)==fast);
  for(int e:new int[]{480,720,864,1080,1440,2160})for(int hz:new int[]{60,90,120,144,165,240}){
   C nativeFast=unknown(e,hz,false);nativeFast.shapeListed939=true;
   C listed=new C(e,60,true);
   List<C> plan=Policy.native939(Arrays.asList(listed,nativeFast),e,listed.h,hz);
   ok(plan.get(0).rate==hz);ok(plan.contains(listed));ok(plan.size()<=4);
  }
  System.out.println("PASS "+n+" Max native rate, upgrade and regression checks");
 }
}
