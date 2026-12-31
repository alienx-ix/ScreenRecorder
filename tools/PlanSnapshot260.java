package com.hakunaalabs.screenrecorder.studio;
import android.content.Context;
import android.media.MediaCodecInfo;
import android.os.Build;
import java.util.*;
public class PlanSnapshot260 {
 static int n;
 static void emit(String id,Profiles.Plan p){
  StringBuilder b=new StringBuilder(id);
  for(Profiles.Choice q:p.candidates)b.append('|').append(q.name).append('/').append(q.mime).append('/').append(q.w).append('x').append(q.h).append('@').append(q.rate).append('/').append(q.bits).append('/').append(q.rotated).append('/').append(q.probe).append('/').append(q.configured).append('/').append(q.variant(0));
  System.out.println(b);n++;
 }
 public static void main(String[]args){
  int[][] models={
    {480,960,60,24,1920,1088,30,60,60,0},{720,1280,60,26,1920,1088,60,60,60,0},
    {720,1600,90,29,1920,1088,60,60,90,1},{1080,2400,120,34,1920,1088,60,120,120,1},
    {1080,2400,120,35,2400,2400,60,120,120,1},{1080,2520,144,36,4096,4096,120,144,144,1},
    {1440,3200,165,36,4096,4096,120,165,165,1},{1440,3200,240,36,4096,4096,144,240,240,1},
    {1600,2560,120,35,4096,2160,60,120,120,1},{2560,1600,120,35,4096,2160,60,120,120,1},
    {1080,2340,60,36,1280,720,30,30,60,0},{360,800,60,28,1280,720,30,30,60,0},
    {1000,2030,90,31,1920,1088,60,90,90,1},{1440,2880,120,33,1920,1088,60,90,120,0}
  };
  for(int[] d:models){
   GlobalProfiles259.width=d[0];GlobalProfiles259.height=d[1];GlobalProfiles259.hz=d[2];Build.VERSION.SDK_INT=d[3];Build.FINGERPRINT="same-model-"+Arrays.toString(d);
   MediaCodecInfo.maxWidth=d[4];MediaCodecInfo.portraitLimit=d[5];MediaCodecInfo.nativeRate=d[6];MediaCodecInfo.hdRate=d[7];MediaCodecInfo.smallRate=d[8];MediaCodecInfo.dual957=d[9]!=0;
   for(int active:new int[]{60,d[2]})for(boolean seed:new boolean[]{false,true}){
    GlobalProfiles259.active=active;Context c=AutoOptions947.context();AutoOptions947.data.clear();
    Profiles.Screen display=new Profiles.Screen(c);
    if(seed){
     Profiles.Settings custom=new Profiles.Settings(c);custom.mode=Profiles.CUSTOM;custom.side=Math.min(Math.min(d[0],d[1]),864);custom.fps=Math.min(d[2],90);custom.codec=d[9]!=0?2:1;
     for(Profiles.Choice p:Profiles.list(c,custom,display,false).candidates){
      if(!p.rotated){p.configured(c,display,1);p.liveStarted255(c,display,1);break;}
     }
    }
    for(int mode:new int[]{Profiles.AUTO,Profiles.QUALITY,Profiles.MAX,Profiles.CUSTOM})for(int load:new int[]{0,1,2,3})for(boolean optimize:new boolean[]{false,true}){
     Profiles.Settings s=new Profiles.Settings(c);s.preset(mode);s.nativeFirst=false;s.load=load;s.autoOptimize=optimize;
     for(int spec:mode==Profiles.AUTO?new int[]{0,1,2,3,6,11}:mode==Profiles.CUSTOM?new int[]{0,1,2}:new int[]{0}){
      if(mode==Profiles.AUTO)s.route=spec;
      if(mode==Profiles.CUSTOM){s.side=Math.min(Math.min(d[0],d[1]),864);s.fps=Math.min(d[2],90);s.codec=spec;}
      emit(Arrays.toString(d)+"/"+active+"/"+seed+"/"+mode+"/"+load+"/"+optimize+"/"+spec,Profiles.list(c,s,display,false));
     }
    }
   }
  }
  System.out.println("TOTAL "+n);
 }
}
