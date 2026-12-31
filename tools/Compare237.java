package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.media.MediaCodecInfo;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;
class Compare237 {
 public static void main(String[] args){
  Context ctx=AutoOptions947.context();
  MediaCodecInfo.maxWidth=2400; MediaCodecInfo.portraitLimit=1088;
  for(int hz:new int[]{60,90,120,144})for(int nativeFps:new int[]{30,60,120})
   for(boolean dual:new boolean[]{false,true})for(int load:new int[]{0,1,2,3})
   for(boolean smart:new boolean[]{false,true})for(int mode=0;mode<4;mode++){
    AutoOptions947.data.clear();
    MediaCodecInfo.dual957=dual;MediaCodecInfo.nativeRate=nativeFps;
    MediaCodecInfo.hdRate=120;MediaCodecInfo.smallRate=144;
    System.setProperty("test.rate",String.valueOf(hz));
    Screen d=new Screen(ctx);Settings s=new Settings(ctx);s.preset(mode);
    s.load=load;s.autoOptimize=smart;
    if(mode==CUSTOM){s.side=720;s.fps=hz;s.codec=1;s.mbps=0;}
    Plan plan=Profiles.list(ctx,s,d);
    StringBuilder row=new StringBuilder(hz+" "+nativeFps+" "+dual+" "+load+" "+smart+" "+mode);
    for(Choice q:plan.candidates)row.append(" ").append(q.name).append("/").append(q.mime).append("/").append(q.w).append("x").append(q.h).append("@").append(q.rate).append("/").append(q.bits).append("/").append(q.rotated).append("/").append(q.variant(0));
    System.out.println(row);
   }
 }
}
