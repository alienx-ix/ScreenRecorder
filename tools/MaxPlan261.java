package com.hakunaalabs.screenrecorder.studio;
import android.content.Context;
import android.media.MediaCodecInfo;
import java.util.*;
public class MaxPlan261{
 static int n;
 static void ck(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
 static Profiles.Choice firstSub(Profiles.Plan p){return p.candidates.stream().filter(q->q.edge()<1080).findFirst().orElseThrow(AssertionError::new);}
 static Policy.Candidate candidate(int edge,int rate,boolean rotated){
  Policy.Candidate p=new Policy.Candidate();p.hardware=true;p.w=edge;p.h=Math.round(edge*2400f/1080);p.rate=rate;p.rotated=rotated;p.level=2;return p;
 }
 public static void main(String[] args){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);AutoOptions947.data.clear();
  MediaCodecInfo.maxWidth=1920;MediaCodecInfo.portraitLimit=1088;MediaCodecInfo.nativeRate=60;MediaCodecInfo.hdRate=120;MediaCodecInfo.smallRate=120;MediaCodecInfo.dual957=true;
  Profiles.Settings custom=new Profiles.Settings(c);custom.mode=Profiles.CUSTOM;custom.side=864;custom.fps=90;custom.codec=2;
  Profiles.Choice prior=Profiles.list(c,custom,d,false).candidates.stream().filter(p->!p.rotated&&p.hevc()&&p.edge()==864&&p.rate==90).findFirst().orElseThrow(AssertionError::new);
  prior.configured(c,d,1);prior.liveStarted255(c,d,1);
  Profiles.Settings max=new Profiles.Settings(c);max.preset(Profiles.MAX);max.nativeFirst=true;max.autoOptimize=true;max.load=3;max.maxWarmSafe261=true;
  Profiles.Plan warm=Profiles.list(c,max,d,false);Profiles.Choice chosen=firstSub(warm);
  System.out.println("Moderate real-compatibility model: "+chosen.description()+" bits="+chosen.bits);
  ck(chosen.edge()==864&&chosen.rate==90&&!chosen.rotated&&chosen.hevc(),"same-temperature Custom proof must enter Max plan");
  ck(chosen.bits==prior.bits&&chosen.variant(0)==1&&chosen.liveMeasured==0,"reuse only exact format, never actual cadence");
  ck(warm.candidates.stream().anyMatch(p->p.edge()==864&&p.rate==60&&p.rotated),"safe previous setup remains available");
  max.maxWarmSafe261=false;
  ck(!firstSub(Profiles.list(c,max,d,false)).reusedCustomStart260,"unknown or memory pressure blocks increase");
  max.maxWarmSafe261=true;Policy.forecastAt=System.currentTimeMillis();
  ck(!firstSub(Profiles.list(c,max,d,false)).reusedCustomStart260,"recent warming defers higher workload");
  Policy.forecastAt=0;Profiles.prefs(c).edit().putLong(prior.liveKey255(d)+".at",System.currentTimeMillis()-900001L).apply();
  ck(!firstSub(Profiles.list(c,max,d,false)).reusedCustomStart260,"older warm proof not promoted");
  prior.liveStarted255(c,d,1);prior.runtimeFailure254(c,d,1);
  ck(!firstSub(Profiles.list(c,max,d,false)).reusedCustomStart260,"previously failed exact variant not repeated");
  // Global best combined resolution and cadence, not fixed 864 or 60.
  for(int edge:new int[]{480,540,640,720,864,960,1080,1440})for(int target:new int[]{90,120,144,180,240}){
   Policy.Candidate current=candidate(edge,60,true);
   Policy.Candidate faster=candidate(edge,90,false);faster.reusedCustomStart260=true;faster.probe=true;faster.configured=1;faster.qualityRatio=.8;
   ck(Policy.maxMotionDetail261(Arrays.asList(current,faster),current,target,target,3,true,false,false)==faster,"same-resolution recent Direct proof can improve motion");
   ck(Policy.maxMotionDetail261(Arrays.asList(current,faster),current,target,target,3,false,false,false)==current,"warm safety required");
   ck(Policy.maxMotionDetail261(Arrays.asList(current,faster),current,target,target,3,true,true,false)==current,"pressure guard");
   ck(Policy.maxMotionDetail261(Arrays.asList(current,faster),current,target,target,3,true,false,true)==current,"forecast guard");
   faster.blockedMask=7;ck(Policy.maxMotionDetail261(Arrays.asList(current,faster),current,target,target,3,true,false,false)==current,"failed candidate not tried");
  }
  Policy.Candidate detail=candidate(1080,60,true),smooth=candidate(864,90,false);smooth.liveMeasured=88;smooth.liveStability=.98;detail.liveMeasured=48;detail.liveStability=.9;
  ck(Policy.maxMotionDetail261(Arrays.asList(detail,smooth),detail,120,120,0,false,false,false)==smooth,"materially faster real delivery can earn a slightly lower spatial tier");
  smooth.liveMeasured=0;ck(Policy.maxMotionDetail261(Arrays.asList(detail,smooth),detail,120,120,0,false,false,false)==detail,"advertised-only numbers cannot reduce resolution");
  // Full native support at a lower rate should not blindly preempt a
  // recent exact Direct start at a slightly smaller and much faster tier.
  AutoOptions947.data.clear();MediaCodecInfo.maxWidth=2400;MediaCodecInfo.portraitLimit=2400;
  prior=Profiles.list(c,custom,d,false).candidates.stream().filter(p->!p.rotated&&p.hevc()&&p.edge()==864&&p.rate==90).findFirst().orElseThrow(AssertionError::new);
  prior.configured(c,d,1);prior.liveStarted255(c,d,1);max.load=0;max.maxWarmSafe261=false;
  Profiles.Plan nativeTrade=Profiles.list(c,max,d,false);
  Profiles.Choice lead=nativeTrade.candidates.get(0);
  System.out.println("Native trade candidates:");
  for(Profiles.Choice q:nativeTrade.candidates)System.out.println(q.description()+" proof="+q.reusedCustomStart260+" listed="+!q.probe);
  ck(nativeTrade.candidates.stream().anyMatch(p->p.edge()==864&&p.rate==90&&p.reusedCustomStart260),"real high-rate profile retained alongside native trials");
  int provenAt=-1,slowNativeAt=-1;
  for(int i=0;i<nativeTrade.candidates.size();i++){Profiles.Choice q=nativeTrade.candidates.get(i);
   if(q.reusedCustomStart260&&provenAt<0)provenAt=i;
   if(q.edge()==1080&&q.rate==60&&slowNativeAt<0)slowNativeAt=i;
  }
  ck(provenAt>=0&&slowNativeAt>=0&&provenAt<slowNativeAt,"slower native fallback does not preempt better proven cadence");
  ck(nativeTrade.candidates.stream().anyMatch(p->p.edge()==1080),"native retained as backup");
  System.out.println("PASS "+n+" Max joint ranking, warm-proof, global scope and safety checks");
 }
}
