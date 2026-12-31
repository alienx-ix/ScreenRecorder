package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.media.MediaCodecInfo;
import java.util.*;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;
class Smart240 {
 static int count;
 static void check(boolean condition,String reason){count++;if(!condition)throw new AssertionError(reason);}
 static String order(Plan p,Screen d){StringBuilder b=new StringBuilder();for(Choice c:p.candidates)b.append(c.id(d)).append('|');return b.toString();}
 public static void main(String[] args){
  Context ctx=AutoOptions947.context();MediaCodecInfo.maxWidth=2400;MediaCodecInfo.portraitLimit=2400;MediaCodecInfo.dual957=true;
  MediaCodecInfo.nativeRate=120;MediaCodecInfo.hdRate=120;MediaCodecInfo.smallRate=120;
  for(int hz:new int[]{60,90,120,144})for(int mode=0;mode<3;mode++)for(boolean nativeFirst:new boolean[]{false,true}){
   AutoOptions947.data.clear();System.setProperty("test.rate",String.valueOf(hz));
   Screen d=new Screen(ctx);Settings s=new Settings(ctx);s.preset(mode);s.autoOptimize=false;s.load=0;s.nativeFirst=nativeFirst;
   Plan before=Profiles.list(ctx,s,d);Choice first=before.candidates.get(0);String original=order(before,d);
   String r=realKey(d,s,first),key=r+".bench."+d.maxHz+"."+s.audio;long now=System.currentTimeMillis();
   AutoOptions947.data.put(key+".benchAt",now);AutoOptions947.data.put(key+".benchFps",30f);
   AutoOptions947.data.put(key+".uiRetain",.5f);AutoOptions947.data.put(key+".uiJank",.5f);
   AutoOptions947.data.put(r+".at",now);AutoOptions947.data.put(r+".fps",35f);AutoOptions947.data.put(r+".stability",.6f);
   AutoOptions947.data.put(r+".factorAt",now);AutoOptions947.data.put(r+".factor",.45f);
   AutoOptions947.data.put(first.memoryKey(d)+".measuredAt",now);AutoOptions947.data.put(first.memoryKey(d)+".measured",30f);
   AutoOptions947.data.put(smartKey(d,s)+".id",first.id(d));
   AutoOptions947.data.put(impactKey(d,s)+".until",now+900000);
   check(order(Profiles.list(ctx,s,d),d).equals(original),"OFF must ignore history "+mode+" "+hz);
   Map<String,Object> beforeWrite=new HashMap<>(AutoOptions947.data);
   Profiles.rememberLiveCadence(ctx,d,s,first,30);Profiles.rememberSmoothMotion(ctx,d,s,first,30,.5);
   Profiles.rememberShortMotion(ctx,d,s,first,30,.5);Profiles.rememberDetail931(ctx,d,s,first,30,30,.5,false);
   Profiles.saveHistory(ctx,d,s,first,0,30,25,40);
   check(AutoOptions947.data.equals(beforeWrite),"OFF does not write passive performance history");
   s.autoOptimize=true;
   first.loadMemory(ctx,d,s,false);
   check(first.benchImpact,"ON restores known benchmark");
   s.autoOptimize=false;
   first.configured(ctx,d,1);
   check(Profiles.list(ctx,s,d).all.stream().anyMatch(q->q.id(d).equals(first.id(d))&&q.configured==1),"OFF retains compatibility proof");
   first.rememberReorder(ctx,d,1,700000);
   check(first.reorderHint(ctx,d,1)==500000 && first.reorderHint(ctx,d,2)==0,"bounded hint only same variant");
   AutoOptions947.data.put(first.memoryKey(d)+".reorder241.1.at",now-2592000001L);
   check(first.reorderHint(ctx,d,1)==0,"expired timing compatibility evidence");
   for(int i=0;i<3;i++)first.fail(ctx,d,i,new java.io.IOException("test"));
   check(Profiles.list(ctx,s,d).all.stream().noneMatch(q->q.id(d).equals(first.id(d))),"OFF retains real setup failure cooldown");
  }
  Screen d=new Screen(ctx);Settings s=new Settings(ctx);s.mode=CUSTOM;s.side=1080;s.fps=120;s.codec=1;s.mbps=0;
  List<Settings> home=CustomScan958.homeQueue(d,s);
  check(home.size()==2&&CustomMatrix950.tuple(d,home.get(0)).same(CustomMatrix950.tuple(d,s)),"exact selected first");
  check(home.get(1).side==720&&home.get(1).fps==60&&home.get(1).codec==0,"one bounded fallback, never applied silently");
  check(s.side==1080&&s.fps==120&&s.codec==1,"settings unchanged");
  check(CustomScan958.queue(d,s).size()>home.size(),"full picker choices still available");
  s.side=720;s.fps=60;s.codec=0;
  check(CustomScan958.homeQueue(d,s).size()==1,"avoid duplicate fallback");
  System.out.println("PASS "+count+" Smart OFF/ON, hardware cooldown and selected-first lazy scan checks");
 }
}
