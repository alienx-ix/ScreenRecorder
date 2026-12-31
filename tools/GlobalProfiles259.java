package com.hakunaalabs.screenrecorder.studio;
import android.content.Context;
import android.media.MediaCodecInfo;
import android.os.Build;
import java.util.*;
public class GlobalProfiles259{
 static int checks,plans;
 static void ck(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
 static int width,height,hz,active;
 public static void main(String[]args){
  // Fictional hardware registry models, never claim these are device measurements.
  // width,height,max Hz, SDK, max coded width,height, native,720,small advertised fps,HEVC.
  int[][] devices={
   {480,960,60,24,1920,1088,30,60,60,0},
   {720,1280,60,26,1920,1088,60,60,60,0},
   {720,1600,90,29,1920,1088,60,60,90,1},
   {1080,2400,120,34,1920,1088,60,120,120,1},
   {1080,2400,120,35,2400,2400,60,120,120,1},
   {1080,2520,144,36,4096,4096,120,144,144,1},
   {1440,3200,165,36,4096,4096,120,165,165,1},
   {1440,3200,240,36,4096,4096,144,240,240,1},
   {1600,2560,120,35,4096,2160,60,120,120,1},
   {2560,1600,120,35,4096,2160,60,120,120,1},
   {1080,2340,60,36,1280,720,30,30,60,0},
   {360,800,60,28,1280,720,30,30,60,0},
   {1000,2030,90,31,1920,1088,60,90,90,1},
   {1440,2880,120,33,1920,1088,60,90,120,0}
  };
  for(int[] d:devices){
   width=d[0];height=d[1];hz=d[2];Build.VERSION.SDK_INT=d[3];Build.FINGERPRINT="global-model-"+Arrays.toString(d);
   MediaCodecInfo.maxWidth=d[4];MediaCodecInfo.portraitLimit=d[5];MediaCodecInfo.nativeRate=d[6];MediaCodecInfo.hdRate=d[7];MediaCodecInfo.smallRate=d[8];MediaCodecInfo.dual957=d[9]!=0;
   for(int current:new int[]{60,hz}){active=current;
    Context c=AutoOptions947.context();AutoOptions947.data.clear();Profiles.Screen display=new Profiles.Screen(c);
    for(int mode:new int[]{Profiles.AUTO,Profiles.QUALITY,Profiles.MAX})for(int load:new int[]{0,1,2,3}){
     Profiles.Settings s=new Profiles.Settings(c);s.preset(mode);s.load=load;s.autoOptimize=true;Profiles.Plan p=Profiles.list(c,s,display,false);plans++;
     for(Profiles.Choice choice:p.candidates){
      ck(choice.hardware&&choice.rate>=60&&choice.rate<=hz,"preset bounds "+choice.description());
      ck(choice.w<=width&&choice.h<=height,"no upscale "+choice.description());
     }
    }
    for(int codec:new int[]{0,1,2})for(int initial:new int[]{Math.min(width,height),Math.min(Math.min(width,height),864),Math.min(Math.min(width,height),720)}){
     List<int[]> ladder=Policy.compatibleStart259(initial,hz,hz);
     for(int[] t:ladder){
      Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=t[0];s.fps=t[1];s.codec=codec;s.audio=0;s.mbps=0;
      Profiles.Plan p=Profiles.list(c,s,display,false);plans++;
      for(Profiles.Choice choice:p.candidates){
       ck(choice.hardware&&choice.rate==t[1],"Custom precise frame target");
       ck(Policy.exactShape(choice,width,height,t[0]),"Custom precise visible geometry");
       ck(codec==0||codec==1&&!choice.hevc()||codec==2&&choice.hevc(),"user-selected codec preserved");
       ck(!choice.hevc()||d[9]!=0,"actual registry lacks HEVC; never fabricate");
      }
      if(codec==2&&d[9]==0)ck(p.candidates.isEmpty(),"unavailable explicit codec fails honestly");
     }
    }
   }
  }
  // A software-only registry cannot satisfy the hardware-only
  // constraint; all modes must report unavailable rather than fake success.
  for(int sdk:new int[]{24,28,29,36}){
   Build.VERSION.SDK_INT=sdk;Build.FINGERPRINT="no-hardware-"+sdk;
   MediaCodecInfo.softwareOnly259=true;width=720;height=1600;active=hz=60;
   Context c=AutoOptions947.context();AutoOptions947.data.clear();
   Profiles.Screen display=new Profiles.Screen(c);
   for(int mode:new int[]{Profiles.AUTO,Profiles.QUALITY,Profiles.MAX,Profiles.CUSTOM}){
    Profiles.Settings s=new Profiles.Settings(c);s.preset(mode);
    ck(Profiles.list(c,s,display,false).candidates.isEmpty(),"software-only registry fails closed");plans++;
   }
  }
  MediaCodecInfo.softwareOnly259=false;
  System.out.println("PASS "+plans+" actual production planner invocations, "+checks+" cross-device assertions (simulated encoder registries, not hardware measurements)");
 }
}
