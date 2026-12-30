package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import java.util.*;
public class Recovery949 {
 static int n;
 static void check(boolean yes,String msg){if(!yes)throw new AssertionError(msg);n++;}
 public static void main(String[] args){
  Context c=AutoOptions947.context();AutoOptions947.data.clear();
  Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=0;s.fps=0;s.codec=1;s.mbps=160;
  // User screenshot: exact Native/120 tuple may have no verified options.
  int[] resolution=CustomOptions949.values(Profiles.SIZES,1080,true);
  int[] fps=CustomOptions949.values(Profiles.RATES,120,true);
  int[] bits=CustomOptions949.values(Profiles.MBPS,Integer.MAX_VALUE,false);
  check(resolution.length>0&&Arrays.stream(resolution).anyMatch(x->x==720),"720 editable even with no setup proof");
  check(Arrays.stream(resolution).anyMatch(x->x==480),"lower resolution editable");
  check(Arrays.stream(resolution).noneMatch(x->x>1080||x==1080),"native distinct, no beyond-screen rows");
  check(Arrays.stream(fps).anyMatch(x->x==60)&&Arrays.stream(fps).noneMatch(x->x>=120),"60 editable; max choice not repeated");
  check(Arrays.stream(bits).anyMatch(x->x==0)&&Arrays.stream(bits).anyMatch(x->x==160),"bitrate changes remain editable");
  check(!CustomOptions949.confirmed(CustomCheck947.UNAVAILABLE)&&!CustomOptions949.confirmed(CustomCheck947.UNCHECKED),"unknown/rejected never called confirmed");
  check(CustomOptions949.confirmed(CustomCheck947.SETUP),"positive setup result");
  List<Profiles.Settings> alternatives=CustomOptions949.candidates(d,s);
  check(alternatives.stream().anyMatch(q->q.side==640&&q.fps==120&&q.codec==0&&q.mbps==0),"joint editable fallback tuple");
  check(alternatives.stream().anyMatch(q->q.side==480&&q.fps==60),"low-load option exists");
  Profiles.Settings compatible=alternatives.get(0);
  check(CustomCheck947.check(c,d,compatible,new CustomCheck947.Budget(10000,8),()->false,(p,w,v)->CustomCheck947.PASS)==CustomCheck947.SETUP,"known exact recovery tuple");
  Profiles.Settings found=CustomOptions949.find(c,d,s,new CustomCheck947.Budget(0,0),()->false);
  check(found!=null&&found.side==compatible.side&&found.fps==compatible.fps,"cache recovery works even with no setup budget");
  check(s.side==0&&s.fps==0&&s.codec==1&&s.mbps==160,"recovery must not modify user draft");
  check(CustomOptions949.find(c,d,s,new CustomCheck947.Budget(10000,12),()->true)==null,"cancelled recovery produces no suggestion");
  System.out.println("PASS "+n+" empty-picker recovery, exact cache, nonmutation and cancellation checks");
 }
}
