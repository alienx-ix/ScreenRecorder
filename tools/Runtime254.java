package com.hakunaalabs.screenrecorder.studio;
import android.content.*;import java.util.*;
public class Runtime254 {
 static int checks;
 static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static Profiles.Choice find(Profiles.Plan plan,Profiles.Choice old,Profiles.Screen d){
  return plan.all.stream().filter(p->p.memoryKey(d).equals(old.memoryKey(d))).findFirst().orElseThrow(AssertionError::new);
 }
 public static void main(String[]args){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=2560;android.media.MediaCodecInfo.portraitLimit=1920;
  android.media.MediaCodecInfo.nativeRate=120;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  for(int side:new int[]{480,640,720,864})for(int rate:new int[]{60,120})for(int codec:new int[]{0,1}){
   AutoOptions947.data.clear();Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=side;s.fps=rate;s.codec=codec;s.mbps=0;
   int[] probes={0};int initial=CustomCheck947.check(c,d,s,new CustomCheck947.Budget(60000,30),()->false,(p,screen,v)->{probes[0]++;return CustomCheck947.PASS;});
   ck(initial==CustomCheck947.SETUP,"setup "+side+" "+rate+" "+codec);
   CustomMatrix950.remember(c,d,s,initial);
   Profiles.Choice p=Profiles.list(c,s,d).candidates.get(0);int variant=p.variant(0);String k=p.memoryKey(d);
   // The same variant may have output format and historical preferred evidence,
   // despite not delivering a single frame in the new start.
   p.configured(c,d,variant);Profiles.prefs(c).edit().putInt(p.id(d),variant).apply();
   p.runtimeFailure254(c,d,variant);CustomMatrix950.remember(c,d,s,CustomCheck947.UNCHECKED);
   Profiles.Choice held=find(Profiles.list(c,s,d),p,d);
   ck((held.blockedMask&(1<<variant))!=0&&held.preferred!=variant&&held.configured!=variant&&held.setupVariant947!=variant,"revocation scoped");
   ck(CustomScan958.cached(CustomMatrix950.read(c,d,s).get(CustomMatrix950.tuple(d,s).id()),System.currentTimeMillis())==CustomCheck947.UNCHECKED,"matrix no stale setup");
   int before=probes[0];
   int again=CustomCheck947.check(c,d,s,new CustomCheck947.Budget(60000,30),()->false,(q,screen,v)->{
     ck(!q.memoryKey(d).equals(k)||v!=variant,"failed exact variant must not be retried");
     ck(q.edge()==side&&q.rate==rate&&(codec==0||!q.hevc()),"no silent downgrade");
     probes[0]++;return CustomCheck947.PASS;
   });
   ck(again==CustomCheck947.SETUP&&probes[0]>before,"fresh compatible setup");
   Profiles.Settings other=new Profiles.Settings(s);other.fps=rate==60?120:60;
   ck(Profiles.list(c,other,d).all.stream().noneMatch(q->q.blockedMask!=0),"different FPS unaffected");
   // Expiry never makes a failed variant permanently unsupported.
   Profiles.prefs(c).edit().putLong(p.runtimeKey254(d,variant),System.currentTimeMillis()-1).apply();
   ck((find(Profiles.list(c,s,d),p,d).blockedMask&(1<<variant))==0,"expires");
   for(Profiles.Choice q:Profiles.list(c,s,d).all)for(int v=0;v<3;v++)q.runtimeFailure254(c,d,v);
   int all=CustomCheck947.check(c,d,s,new CustomCheck947.Budget(60000,30),()->false,(q,screen,v)->{throw new AssertionError("held variant probed");});
   ck(all==CustomCheck947.UNCHECKED,"all held is temporary, not unsupported");
   CustomCheck947.Trace trace=new CustomCheck947.Trace();
   int observed=CustomCheck947.check(c,d,s,new CustomCheck947.Budget(60000,30),()->false,trace);
   ck(observed==CustomCheck947.UNCHECKED&&trace.runtimeDeferred254&&trace.temporary>0&&trace.attempts==0,"user-facing temporary runtime hold");
  }
  AutoOptions947.data.clear();Profiles.Settings auto=new Profiles.Settings(c);auto.preset(Profiles.AUTO);auto.autoOptimize=true;
  Profiles.Choice p=Profiles.list(c,auto,d).all.stream().filter(x->x.hardware&&!x.rotated).findFirst().orElseThrow(AssertionError::new);
  p.configured(c,d,p.variant(0));String k=Profiles.autoKey934(d,auto,p);SharedPreferences pref=Profiles.prefs(c);
  // v0.2.53 had strong but insufficient percentile-based proof.
  pref.edit().putFloat(k+".motion",p.rate).putFloat(k+".full",p.rate).putFloat(k+".stability",1).putBoolean(k+".cadence252",true).putLong(k+".at",System.currentTimeMillis()).apply();
  p.loadGlobal934(pref,d,auto);ck(p.autoKnown934&&!p.autoFresh934,"old proof ranking only");
  Profiles.rememberDetail931(c,d,auto,p,p.rate,p.rate,1,true,true);
  p.loadGlobal934(pref,d,auto);ck(p.autoFresh934,"new cool proof");
  Profiles.rememberDetail931(c,d,auto,p,p.rate*.85,p.rate*.85,.7,true,false);
  p.loadGlobal934(pref,d,auto);ck(p.autoKnown934&&!p.autoFresh934&&p.autoStability934==1,"unknown preserves prior ranking but invalidates proof");
  Profiles.rememberDetail931(c,d,auto,p,p.rate,p.rate,1,true,true);
  p.loadGlobal934(pref,d,auto);ck(p.autoFresh934,"cool exact sample restores promotion");
  AutoOptions947.data.clear();
  Profiles.Choice base=Profiles.list(c,auto,d).all.stream().filter(x->x.hardware&&!x.rotated&&x.rate==120&&x.edge()==480).findFirst().orElseThrow(AssertionError::new);
  base.configured(c,d,base.variant(0));
  Diagnostics253.Clip clip=Checks254.clip(120,5,1,24);double score=Policy.sessionStability(clip.m,clip.p,true);
  ck(Math.abs(clip.p.fps()-116)<.01&&score<.90,"exact original case now scores below promotion");
  Profiles.rememberSmoothMotion(c,d,auto,base,clip.m.fps(),score,clip.m.timing.percentile(95),clip.m.timing.percentile(99));
  Profiles.rememberDetail931(c,d,auto,base,clip.m.fps(),clip.p.fps(),score,true,true);
  Profiles.Plan blocked=Profiles.list(c,auto,d);ck(blocked.discovery==null&& (blocked.detailTrial==null||!Policy.increasesWork252(base,blocked.detailTrial)),"actual planner cannot increase from sparse stalls");
  Profiles.rememberDetail931(c,d,auto,base,120,120,1,true,true);Profiles.Plan cleared=Profiles.list(c,auto,d);
  ck(cleared.detailTrial!=null&&Policy.increasesWork252(base,cleared.detailTrial),"clean profile can still dynamically upgrade");
  System.out.println("PASS "+checks+" actual exact setup revocation, new variants, no downgrade, all-held expiry, old proof migration, unknown heat and sparse planner checks");
 }
}
