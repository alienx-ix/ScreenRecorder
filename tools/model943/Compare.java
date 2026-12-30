package com.hakunaalabs.screenrecorder.prototype;
import android.content.*;
import java.lang.reflect.Proxy;
import java.util.*;
public class Compare{
 static void check(boolean pass){if(!pass)throw new AssertionError();}
 public static void main(String[] args){
  Context ctx=new Context();
  Map<String,Object> data=new HashMap<>();
  ctx.store=(SharedPreferences)Proxy.newProxyInstance(Compare.class.getClassLoader(),
   new Class[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,m,a)->{
    String method=m.getName();
    if(method.equals("contains"))return data.containsKey(a[0]);
    if(method.startsWith("get"))return data.getOrDefault(a[0].toString(),a[1]);
    if(method.startsWith("put"))data.put(a[0].toString(),a[1]);
    return proxy;
   });
  Profiles.Screen screen=new Profiles.Screen(ctx);
  long now=System.currentTimeMillis();
  for(int[] row:new int[][]{
   // native rate, HD, sub-HD, portrait height limit, resource load, measured ceiling, recent cap
   {120,120,120,2400,0,0,0},{60,120,120,2400,0,0,0},
   {30,60,120,2400,0,0,0},{30,30,120,2400,0,0,0},
   {60,60,120,1920,0,0,0},{60,120,120,1920,0,0,0},
   {120,120,120,2400,0,30,0},{120,120,120,2400,1,0,0},
   {120,120,120,2400,2,0,0},{120,120,120,2400,0,0,30},
   {30,120,120,2400,0,0,0},{30,60,120,1920,0,0,0}}){
   android.media.MediaCodecInfo.nativeRate=row[0];android.media.MediaCodecInfo.hdRate=row[1];
   android.media.MediaCodecInfo.smallRate=row[2];android.media.MediaCodecInfo.portraitLimit=row[3];
   android.media.MediaCodecInfo.measured=row[5];
   System.out.print(Arrays.toString(row));
   for(int mode:new int[]{0,1,2}){
    data.clear();
    Profiles.Settings s=new Profiles.Settings(ctx);s.preset(mode);
    try{Profiles.Settings.class.getDeclaredField("load").set(s,row[4]);}catch(Exception ignored){}
    if(row[6]!=0){
     data.put(screen.key(s)+".pressureAt",now-60000L);
     data.put(screen.key(s)+".cap941",row[6]);data.put(screen.key(s)+".smoothCap",row[6]);
    }
    data.put(Profiles.smartKey(screen,s)+".discovery921",now-5000L);
    Profiles.Plan plan=Profiles.list(ctx,s,screen);
    if(plan.candidates.isEmpty()){System.out.print(" blocked");continue;}
    if(Boolean.getBoolean("floor")){for(Profiles.Choice option:plan.candidates)check(option.rate>=60&&option.hardware);for(Profiles.Choice option:plan.all)check(option.rate>=60&&option.hardware);}
    Profiles.Choice q=plan.candidates.get(0);
    String path=q.rotated?"G":"D";
    System.out.print(" "+q.edge()+"@"+q.rate+path+(q.probe?"?":""));
    check(q.rate<=screen.maxHz&&q.edge()<=1080&&(mode!=1||q.rate<=60));
   }
   System.out.println();
  }
 }
}
