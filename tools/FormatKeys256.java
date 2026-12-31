package com.hakunaalabs.screenrecorder.studio;
import android.content.Context;
import android.media.MediaFormat;
import java.util.*;
import static android.media.MediaFormat.*;
public class FormatKeys256{
 static int checks;
 static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 public static void main(String[]args){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=2560;android.media.MediaCodecInfo.portraitLimit=1920;
  android.media.MediaCodecInfo.nativeRate=120;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;android.media.MediaCodecInfo.dual957=true;
  Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=864;s.fps=120;s.codec=0;s.mbps=0;
  Profiles.Plan plan=Profiles.list(c,s,d);int tested=0;
  for(Profiles.Choice p:plan.all){
   if(!p.hardware)continue;tested++;
   MediaFormat basic=p.format(d.maxHz,2),compatible=p.format(d.maxHz,1),enhanced=p.format(d.maxHz,0);
   for(MediaFormat f:Arrays.asList(basic,compatible,enhanced)){
    ck(f.getInteger(KEY_WIDTH)==p.codedWidth()&&f.getInteger(KEY_HEIGHT)==p.codedHeight(),"exact coded geometry");
    ck(f.getInteger(KEY_FRAME_RATE)==120&&f.getInteger(KEY_BIT_RATE)==p.bits,"exact target and automatic bitrate");
    ck(f.getString(KEY_MIME).equals(p.mime),"same codec when specified");
   }
   for(String optional:Arrays.asList(KEY_MAX_B_FRAMES,KEY_COLOR_STANDARD,KEY_COLOR_TRANSFER,KEY_COLOR_RANGE,KEY_BITRATE_MODE,KEY_PROFILE,KEY_MAX_FPS_TO_ENCODER))
    ck(!basic.containsKey(optional),"basic omits "+optional);
   ck(compatible.containsKey(KEY_MAX_B_FRAMES),"variant 1 does use max B frame request");
  }
  ck(tested>=4,"multiple codec/paths");
  // New process sees same tuple failure marker from v0.2.55; the
  // full sweep must choose variant 2, not cached configuration variant 1.
  CustomCheck947.liveResult255(c,d,s,false);
  Profiles.Choice first=plan.candidates.get(0);first.configured(c,d,1);
  ck(CustomCheck947.liveFailed255(c,d,s),"failure marker migration");
  ck(Policy.livePhases256(true,0)[1]==2,"basic before configuration-only variant 1");
  ck(Policy.livePhases256(false,0)[0]==-2,"normal startup retained");
  System.out.println("PASS "+checks+" actual production MediaFormat key, exact target, and prior failure marker checks ("+tested+" profiles)");
 }
}
