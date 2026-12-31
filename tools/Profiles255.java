package com.hakunaalabs.screenrecorder.studio;
import android.content.*;import java.util.*;
public class Profiles255{
 static int checks;
 static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 public static void main(String[]a){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=2560;android.media.MediaCodecInfo.portraitLimit=1920;
  android.media.MediaCodecInfo.nativeRate=120;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  // Mock Android SDK advertises only AVC unless dual enabled.
  android.media.MediaCodecInfo.dual957=true;
  Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=864;s.fps=120;s.codec=0;s.mbps=0;
  Profiles.Plan plan=Profiles.list(c,s,d);
  for(Profiles.Choice q:plan.all)System.out.println(q.description()+" "+q.name);
  Profiles.Choice hevc=plan.all.stream().filter(p->p.hardware&&p.hevc()&&!p.rotated).findFirst().orElse(null);
  Profiles.Choice avc=plan.all.stream().filter(p->p.hardware&&!p.hevc()&&!p.rotated).findFirst().orElseThrow(AssertionError::new);
  if(hevc==null)hevc=plan.all.stream().filter(p->p.hardware&&p.rotated).findFirst().orElse(avc);
  int failedVariant=hevc.variant(0);
  hevc.configured(c,d,failedVariant);hevc.liveStarted255(c,d,failedVariant);
  CustomCheck947.liveResult255(c,d,s,false);hevc.runtimeFailure254(c,d,failedVariant);
  ck(CustomCheck947.liveFailed255(c,d,s),"UI marker remains until actual frame");
  Profiles.Choice prior=hevc;Profiles.Choice blocked=Profiles.list(c,s,d).all.stream().filter(q->q.memoryKey(d).equals(prior.memoryKey(d))).findFirst().orElseThrow(AssertionError::new);
  ck(blocked.liveStartVariant255<0&&(blocked.blockedMask&(1<<failedVariant))!=0,"only failed live proof revoked");
  // Exact alternative passes a real-start gate: future session prefers it.
  int good=avc.variant(0);
  if(avc.memoryKey(d).equals(hevc.memoryKey(d))&&good==failedVariant)good=avc.variant(1);
  avc.configured(c,d,good);avc.liveStarted255(c,d,good);CustomCheck947.liveResult255(c,d,s,true);
  Profiles.Choice selected=Profiles.list(c,s,d).candidates.get(0);
  ck(!CustomCheck947.liveFailed255(c,d,s)&&selected.memoryKey(d).equals(avc.memoryKey(d))&&selected.variant(0)==good,"actual successful variant wins");
  ck(selected.edge()==864&&selected.rate==120,"no settings downgrade");
  Profiles.Settings other=new Profiles.Settings(s);other.fps=60;
  ck(!CustomCheck947.liveFailed255(c,d,other)&&Profiles.list(c,other,d).all.stream().noneMatch(q->q.liveStartVariant255>=0),"different tuple unaffected");
  Profiles.prefs(c).edit().putLong(avc.liveKey255(d)+".at",System.currentTimeMillis()-86400001L).apply();
  ck(Profiles.list(c,s,d).all.stream().noneMatch(q->q.liveStartVariant255>=0),"old live proof expires");
  System.out.println("PASS "+checks+" exact live evidence cache and expired-route checks");
 }
}
