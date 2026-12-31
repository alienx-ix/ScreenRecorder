package com.hakunaalabs.screenrecorder.studio;
import android.content.Context;
import android.media.MediaCodecInfo;
import java.util.*;
public class MaxPlan260{
 static int n;
 static void ck(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
 static Profiles.Choice firstSub(Profiles.Plan p){return p.candidates.stream().filter(q->q.edge()<1080).findFirst().orElseThrow(AssertionError::new);}
 public static void main(String[] args){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);AutoOptions947.data.clear();
  MediaCodecInfo.maxWidth=1920;MediaCodecInfo.portraitLimit=1088;MediaCodecInfo.nativeRate=60;MediaCodecInfo.hdRate=120;MediaCodecInfo.smallRate=120;MediaCodecInfo.dual957=true;
  Profiles.Settings custom=new Profiles.Settings(c);custom.mode=Profiles.CUSTOM;custom.side=864;custom.fps=90;custom.codec=2;
  Profiles.Plan customPlan=Profiles.list(c,custom,d,false);
  Profiles.Choice prior=customPlan.candidates.stream().filter(p->!p.rotated&&p.hevc()&&p.edge()==864&&p.rate==90).findFirst().orElseThrow(AssertionError::new);
  ck(prior.probe,"portrait setup omitted in vendor registry");
  Profiles.Settings max=new Profiles.Settings(c);max.preset(Profiles.MAX);max.nativeFirst=true;max.autoOptimize=true;max.load=0;
  Profiles.Plan cold=Profiles.list(c,max,d,false);
  ck(firstSub(cold).edge()>=864,"cold Max retains advertised 864p fallback");
  prior.configured(c,d,1);prior.liveStarted255(c,d,1);
  Profiles.Plan learned=Profiles.list(c,max,d,false);
  Profiles.Choice chosen=firstSub(learned);
  System.out.println("Learned Native-first "+chosen.description()+" bits="+chosen.bits+" reuse="+chosen.reusedCustomStart260);
  ck(chosen.edge()==864&&chosen.rate==90&&!chosen.rotated&&chosen.hevc(),"actual prior 864p90 must not be preempted by small speculative route");
  ck(chosen.reusedCustomStart260&&chosen.bits==prior.bits&&chosen.variant(0)==1,"same proven exact format and neutral variant");
  ck(chosen.liveMeasured==0,"no transferred measured fps or false promise");
  ck(learned.diagnostics.contains("compatible bitrate"),"clear report");
  max.nativeFirst=false;
  ck(Profiles.list(c,max,d,false).candidates.stream().noneMatch(p->p.reusedCustomStart260),"Balanced unchanged");
  max.nativeFirst=true;max.autoOptimize=false;
  ck(Profiles.list(c,max,d,false).candidates.stream().noneMatch(p->p.reusedCustomStart260),"Smart optimize OFF respects prior profile choice");
  max.autoOptimize=true;
  max.load=3;
  Profiles.Choice warm=firstSub(Profiles.list(c,max,d,false));
  System.out.println("Moderate Native-first "+warm.description()+" bits="+warm.bits+" reuse="+warm.reusedCustomStart260);
  ck(warm.edge()==864&&warm.rate==60&&!warm.reusedCustomStart260,"moderate uses 864p60 supported fallback, no speculative previous proof");
  // This checks the exact observed problem when 640p/120 was the prospective leader.
  Policy.Candidate smaller=new Policy.Candidate(),higher=new Policy.Candidate();
  smaller.hardware=higher.hardware=true;smaller.w=640;smaller.h=1422;smaller.rate=120;higher.w=864;higher.h=1920;higher.rate=60;higher.rotated=true;
  ck(Policy.maxDetailFallback260(Arrays.asList(smaller,higher),smaller,120,3,false)==higher,"moderate 120Hz active can preserve 864/60 at lower pixel workload");
  ck(Policy.maxDetailFallback260(Arrays.asList(smaller,higher),smaller,120,3,true)==smaller,"measured pressure prevents promotion");
  higher.rate=90;higher.probe=true;higher.configured=1;higher.reusedCustomStart260=true;higher.qualityRatio=.8;
  ck(Policy.maxDetailFallback260(Arrays.asList(smaller,higher),smaller,120,0,false)==higher,"Normal exact-start improvement, bounded workload");
  ck(Policy.maxDetailFallback260(Arrays.asList(smaller,higher),smaller,120,3,false)==smaller,"Moderate no higher pixel workload");
  higher.blockedMask=1;
  ck(Policy.maxDetailFallback260(Arrays.asList(smaller,higher),smaller,120,0,false)==smaller,"exact failed route not promoted");
  max.load=0;prior.runtimeFailure254(c,d,1);
  ck(Profiles.list(c,max,d,false).candidates.stream().noneMatch(p->p.reusedCustomStart260),"failed exact format revoked");
  prior.configured(c,d,1);prior.liveStarted255(c,d,1);
  Profiles.prefs(c).edit().putLong(prior.liveKey255(d)+".at",System.currentTimeMillis()-86400001L).apply();
  ck(Profiles.list(c,max,d,false).candidates.stream().noneMatch(p->p.reusedCustomStart260),"expired proof not reused");
  prior.liveStarted255(c,d,1);max.color=1;
  ck(Profiles.list(c,max,d,false).candidates.stream().noneMatch(p->p.reusedCustomStart260),"color profile scopes exact format");
  System.out.println("PASS "+n+" production Max regressions");
 }
}
