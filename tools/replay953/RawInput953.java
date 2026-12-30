package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.media.MediaCodec;
import java.util.*;
public class RawInput953 {
 static int n;
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);n++;}
 public static void main(String[] args){
  Context c=AutoOptions947.context();AutoOptions947.data.clear();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=480;s.fps=60;s.codec=1;s.mbps=0;
  Profiles.Choice p=Profiles.list(c,s,d,false).candidates.get(0);
  // This executes the production MediaCodec setup adapter, not an injected PASS.
  MediaCodec.mode=0;
  check(CustomCheck947.trySetup(p,d,0)==CustomCheck947.PASS,"raw input MIME is valid; encoded output AVC");
  check(MediaCodec.starts==1&&MediaCodec.releases==1,"actually starts and releases");
  for(int m:new int[]{1,2,3}){MediaCodec.mode=m;check(CustomCheck947.trySetup(p,d,0)==CustomCheck947.REJECT,"actual mismatch "+m);}
  MediaCodec.mode=4;check(CustomCheck947.trySetup(p,d,0)==CustomCheck947.PASS,"unavailable initial output metadata deferred to live output check");
  s.mbps=8;p=Profiles.list(c,s,d,false).candidates.get(0);
  MediaCodec.mode=5;check(CustomCheck947.trySetup(p,d,0)==CustomCheck947.REJECT,"fixed bitrate mismatch");
  MediaCodec.mode=0;int starts=MediaCodec.starts;
  check(CustomCheck947.trySetup(p,d,0,new CustomCheck947.Trace(),()->false)==CustomCheck947.RETRY&&MediaCodec.starts==starts,"cancel before codec start");
  s.mbps=0;s.side=0;s.fps=0;s.codec=0;
  CustomCheck947.Trace trace=new CustomCheck947.Trace();
  Map<String,CustomMatrix950.Entry> found=CustomMatrix950.run(c,d,s,new CustomCheck947.Budget(60000,45),()->false,(x,b,t)->CustomCheck947.check(c,d,x,b,t,trace),(x,a,b)->{});
  check(!CustomMatrix950.confirmed(found.values()).isEmpty(),"full matrix must not return empty for raw input codec");
  check(new CustomGate951().unlock(CustomMatrix950.key(d,s),found.values(),false),"gate unlocks with real adapter setup success");
  for(int f=0;f<4;f++)check(CustomGate951.options(found.values(),f).length>0,"options field "+f);
  check(trace.attempts>0,"trace records real setup attempts");
  System.out.println("PASS "+n+" raw-input encoder adapter regressions, including full test-to-settings flow (mock Android codec)");
 }
}
