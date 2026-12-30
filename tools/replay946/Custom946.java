package com.hakunaalabs.screenrecorder.prototype;
import android.content.*;
import android.media.MediaFormat;
import java.lang.reflect.Proxy;
import java.util.*;
public class Custom946{
 static int n;
 static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 static final Map<String,Object> data=new HashMap<>();
 static Context context(){
  Context c=new Context();
  c.store=(SharedPreferences)Proxy.newProxyInstance(Custom946.class.getClassLoader(),new Class[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,m,a)->{
   String s=m.getName();if(s.equals("contains"))return data.containsKey(a[0]);if(s.equals("getAll"))return new HashMap<>(data);
   if(s.startsWith("get"))return data.getOrDefault(a[0].toString(),a[1]);if(s.startsWith("put"))data.put(a[0].toString(),a[1]);if(s.equals("remove"))data.remove(a[0].toString());if(s.equals("commit"))return true;return proxy;});
  return c;
 }
 static void format(Profiles.Screen d,Profiles.Choice p){
  for(int variant=0;variant<3;variant++){
   MediaFormat f=p.format(d.maxHz,variant);
   check(!f.containsKey(MediaFormat.KEY_PRIORITY)&&!f.containsKey(MediaFormat.KEY_OPERATING_RATE),"no explicit resource boost");
   check(f.getInteger(MediaFormat.KEY_FRAME_RATE)==p.rate&&f.getInteger(MediaFormat.KEY_BIT_RATE)==p.bits,"exact target unchanged");
  }
 }
 public static void main(String[] args){
  Context c=context();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=720;s.fps=120;s.codec=0;s.mbps=0;
  Profiles.Plan validated=Profiles.list(c,s,d,true);
  Profiles.Choice gpu=validated.candidates.get(0);
  check(gpu.rotated&&gpu.listed,"listed exact GPU validation retained");
  // Simulate legacy cached GPU with old Enhanced variant, which is a geometry hint only now.
  data.put(gpu.oldId946(d),0);data.put("learn10."+gpu.oldId946(d)+".ok",0);
  Profiles.Plan newPlan=Profiles.list(c,s,d,false);
  Profiles.Choice direct=newPlan.candidates.get(0);
  check(!direct.rotated&&newPlan.discovery==direct,"exact direct setup trial first");
  check(newPlan.candidates.get(1).rotated,"verified exact GPU fallback immediately follows");
  for(Profiles.Choice q:newPlan.candidates)check(q.edge()==720&&q.rate==120,"all custom attempts preserve exact resolution and target");
  check(direct.neutral946&&direct.preferred<0,"changed Enhanced option not claimed as verified");
  format(d,direct);format(d,newPlan.candidates.get(1));
  data.put(direct.memoryKey(d)+".customTrial946",System.currentTimeMillis());
  Profiles.Plan failed=Profiles.list(c,s,d,false);
  check(failed.candidates.get(0).rotated&&failed.discovery==null,"failed/unproven direct attempt cooldown");
  direct.configured(c,d,1);
  Profiles.Plan success=Profiles.list(c,s,d,false);
  check(!success.candidates.get(0).rotated&&success.discovery==null,"successful direct exact profile retained despite prior trial timestamp");
  // Unchanged compatible variant migration remains valid across upgrade.
  data.clear();data.put(gpu.oldId946(d),1);data.put("learn10."+gpu.oldId946(d)+".ok",1);
  Profiles.Plan p=Profiles.list(c,s,d,true);
  Profiles.Choice found=p.candidates.stream().filter(q->q.rotated).findFirst().get();
  check(found.preferred==1&&found.configured==1,"compatible format proof migrated");
  for(int mode:new int[]{Profiles.AUTO,Profiles.QUALITY,Profiles.MAX}){
   data.clear();s.preset(mode);Profiles.Plan pl=Profiles.list(c,s,d);format(d,pl.candidates.get(0));
  }
  Policy.Pacing timing=new Policy.Pacing(120);
  for(int i=0;i<121;i++){long pts=Math.round(i*1000000./60);timing.add(pts,pts+1000);}
  check(timing.gaps==120&&timing.over50==0&&Math.abs(timing.fps()-60)<.1,"nominal target misses distinguished from actual long stalls");
  System.out.println("PASS "+n+" exact Custom route, cached fallback, neutral format, migration and timing checks through production planner");
 }
}
