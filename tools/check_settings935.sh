#!/bin/bash
# Desktop test of compiled Android settings with in-memory preferences.
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
cp="${RECORDER_CLASSES:-app/build/intermediates/javac/workContinuity/compileWorkContinuityJavaWithJavac/classes}:${ANDROID_PLATFORM_JAR:-$ANDROID_HOME/platforms/android-36/android.jar}"
cat > "$out/Context.java" <<'JAVA'
package android.content;
public class Context {
 public SharedPreferences store;
 public SharedPreferences getSharedPreferences(String n,int m){return store;}
 public String getPackageName(){return "test.v0920";}
}
JAVA
cat > "$out/SettingsTest.java" <<'JAVA'
package com.hakunaalabs.screenrecorder.prototype;
import android.content.*;
import java.lang.reflect.Proxy;
import java.util.*;
public class SettingsTest{
 static void check(boolean pass){if(!pass)throw new AssertionError();}
 public static void main(String[] args){
  Context ctx=new Context();
  Map<String,Object> data=new HashMap<>();
  ctx.store=(SharedPreferences)Proxy.newProxyInstance(SettingsTest.class.getClassLoader(),
   new Class[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,m,a)->{
    String method=m.getName();
    if(method.equals("contains"))return data.containsKey(a[0]);
    if(method.equals("remove"))data.remove(a[0]);
    if(method.startsWith("get"))return data.getOrDefault(a[0].toString(),a[1]);
    if(method.startsWith("put"))data.put(a[0].toString(),a[1]);
    return proxy;
   });
  for(int old=0;old<=3;old++){
   data.clear();data.put("mode",old);data.put("smooth.limit919",90);
   Profiles.Settings s=new Profiles.Settings(ctx);
   check(s.nativeFirst);s.nativeFirst=false;
   check(s.mode==new int[]{0,0,1,3}[old]);check(s.smoothLimit==(old==1?90:0));
   s.mode=Profiles.CUSTOM;s.side=864;s.fps=120;s.mbps=32;s.codec=2;s.save(ctx);
   for(int mode:new int[]{Profiles.AUTO,Profiles.QUALITY,Profiles.MAX}){
    s.preset(mode);s.save(ctx);s=new Profiles.Settings(ctx);
    check(!s.nativeFirst&&s.mode==mode&&s.fps==(mode==Profiles.QUALITY?60:0)&&s.mbps==0&&s.codec==0);
    s.restoreCustom(ctx);check(s.side==864&&s.fps==120&&s.mbps==0&&s.codec==2&&s.mode==Profiles.CUSTOM);
   }
  }
  for(int old:new int[]{1,2,8,16,160}){
   data.clear();data.put("mode935",3);
   for(String key:new String[]{"","manual."}){
    data.put(key+"side",720);data.put(key+"fps",120);data.put(key+"codec",2);data.put(key+"mbps",old);
   }
   Profiles.Settings s=new Profiles.Settings(ctx);
   check(s.mode==3&&s.side==720&&s.fps==120&&s.codec==2&&s.mbps==0);
   check(!data.containsKey("mbps")&&!data.containsKey("manual.mbps"));
   s.preset(0);s.save(ctx);s.restoreCustom(ctx);
   check(s.side==720&&s.fps==120&&s.codec==2&&s.mbps==0);
   s.save(ctx);check(!data.containsKey("mbps")&&!data.containsKey("manual.mbps"));
  }
  System.out.println("PASS settings and legacy automatic bitrate migration");
 }
}
JAVA
javac -cp "$cp" -d "$out" "$out/"*.java
java -cp "$out:$cp" com.hakunaalabs.screenrecorder.prototype.SettingsTest
