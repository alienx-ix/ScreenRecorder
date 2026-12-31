package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.media.MediaCodecInfo;
class Landscape235{
 public static void main(String[] args){
  Context ctx=AutoOptions947.context();
  MediaCodecInfo.maxWidth=2400;MediaCodecInfo.portraitLimit=1088;
  MediaCodecInfo.hdRate=144;MediaCodecInfo.smallRate=144;MediaCodecInfo.nativeRate=60;
  MediaCodecInfo.dual957=true;
  for(int hz:new int[]{60,90,120,144}){
   System.setProperty("test.rate",String.valueOf(hz));
   Profiles.Screen display=new Profiles.Screen(ctx);
   for(int mode=0;mode<4;mode++){
    Profiles.Settings s=new Profiles.Settings(ctx);s.preset(mode);
    if(mode==Profiles.CUSTOM){s.side=720;s.fps=hz;s.codec=1;s.mbps=0;}
    Profiles.Plan plan=Profiles.list(ctx,s,display);
    if(plan.candidates.isEmpty())throw new AssertionError("No choice "+mode+" "+hz);
    for(Profiles.Choice p:plan.candidates){
     if(p.rotated||p.w<=p.h||p.rate>hz)throw new AssertionError("wrong orientation or rate");
     if(mode==Profiles.CUSTOM&&(p.edge()!=720||p.rate!=hz||p.hevc()))throw new AssertionError("Custom changed");
    }
   }
   System.out.println("PASS landscape "+hz+" Hz, four modes, direct candidates only, Custom shape/rate/AVC unchanged");
  }
 }
}
