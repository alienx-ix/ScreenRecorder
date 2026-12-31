package com.hakunaalabs.screenrecorder.studio;
import android.content.*;
import java.util.*;
public class History253 {
 static int checks;
 static void ck(boolean v,String why){if(!v)throw new AssertionError(why);checks++;}
 static void reload(Profiles.Choice p,SharedPreferences pref,Profiles.Screen d,Profiles.Settings s){
    p.autoFresh934=false;p.autoKnown934=false;p.loadGlobal934(pref,d,s);
 }
 public static void main(String[]args){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);Profiles.Settings s=new Profiles.Settings(c);
  s.preset(Profiles.AUTO);s.autoOptimize=true;
  android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  Profiles.Choice p=Profiles.list(c,s,d,false).candidates.stream().filter(x->x.hardware&&!x.rotated).findFirst().orElseThrow(AssertionError::new);
  p.configured(c,d,p.variant(0));String k=Profiles.autoKey934(d,s,p);
  SharedPreferences pref=Profiles.prefs(c);
  // v0.2.51/52 history predates all-rate cadence validation.
  pref.edit().putFloat(k+".motion",p.rate).putFloat(k+".full",p.rate).putFloat(k+".stability",.96f).putLong(k+".at",System.currentTimeMillis()).apply();
  reload(p,pref,d,s);
  ck(p.autoKnown934&&!p.autoFresh934&&p.autoMotion934==p.rate,"legacy retains rank, not permission to promote");
  Profiles.rememberDetail931(c,d,s,p,p.rate,p.rate,1.0,true);
  reload(p,pref,d,s);ck(p.autoFresh934&&p.autoStability934==1,"fresh exact clean evidence");
  // A hot-only controlled recording must not write these persistent metrics.
  for(int heat:new int[]{2,3,4}){
    boolean heavy=Policy.pressure(heat,false,0,0,0)>=2;
    boolean protect=Policy.protectCoolHistory252(true,heat);
    if(!protect&&heavy)Profiles.rememberDetail931(c,d,s,p,0,0,0,false);
    ck(protect&&pref.contains(k+".motion"),"hot history retained");
    reload(p,pref,d,s);ck(p.autoFresh934&&p.autoMotion934==p.rate&&p.autoStability934==1,"next cool exact evidence unchanged");
  }
  // Isolated or mixed-scene sample temporarily blocks promotion, not rank.
  Profiles.deferDetailTrial252(c,d,s,p);reload(p,pref,d,s);
  ck(p.autoKnown934&&!p.autoFresh934&&p.autoStability934==1,"hold preserves exact good data");
  Profiles.Plan held=Profiles.list(c,s,d);
  ck(held.discovery==null,"hold blocks speculative hardware discovery");
  ck(held.detailTrial==null||!Policy.increasesWork252(held.candidates.get(0),held.detailTrial),"hold blocks workload increase");
  // Repeated trustworthy jitter carries a truthful low score, not a good detail proof.
  Profiles.rememberDetail931(c,d,s,p,p.rate,p.rate,.875,true);reload(p,pref,d,s);
  ck(p.autoKnown934&&p.autoStability934<.90,"jitter score persisted");
  ck(Policy.promotionHold252(pref.getLong(Profiles.autoTrialSession934(d,s)+".hold252",0),System.currentTimeMillis()),"jitter scope hold");
  held=Profiles.list(c,s,d);ck(held.discovery==null,"no speculative discovery after jitter");
  Profiles.rememberDetail931(c,d,s,p,p.rate,p.rate,1,true);reload(p,pref,d,s);
  ck(p.autoFresh934&&p.autoStability934==1,"good clean sample requalifies");
  ck(!pref.contains(Profiles.autoTrialSession934(d,s)+".hold252"),"fresh verified cadence clears scoped hold");
  System.out.println("PASS "+checks+" actual Profiles migration, cool-hot-cool, hold, jitter and requalification checks");
 }
}
