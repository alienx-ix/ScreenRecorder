#!/bin/bash
# Exercise production ReadyPlan against simulated Android lifecycle/environment.
set -eu
cd "$(dirname "$0")/.."
o=$(mktemp -d)
trap 'rm -rf "$o"' EXIT
d=app/src/main/java/com/hakunaalabs/screenrecorder/studio
cat >"$o/Context.java" <<'JAVA'
package android.content;
public class Context { public <T> T getSystemService(Class<T> c){try{return c.getDeclaredConstructor().newInstance();}catch(Exception e){throw new RuntimeException(e);}} }
JAVA
cat >"$o/ActivityManager.java" <<'JAVA'
package android.app;
public class ActivityManager{ public static boolean low;public static class MemoryInfo{public boolean lowMemory;}public void getMemoryInfo(MemoryInfo m){m.lowMemory=low;} }
JAVA
cat >"$o/PowerManager.java" <<'JAVA'
package android.os;
public class PowerManager{public static int heat;public static boolean saver; public boolean isPowerSaveMode(){return saver;}public int getCurrentThermalStatus(){return heat;}}
JAVA
echo 'package android.os; public class Build{public static class VERSION{public static int SDK_INT=35;}}' >"$o/Build.java"
echo 'package android.os; public class Environment{public static java.io.File getExternalStorageDirectory(){return new java.io.File(".");}}' >"$o/Environment.java"
echo 'package android.os; public class StatFs{public StatFs(String s){} public long getAvailableBytes(){return Long.MAX_VALUE;}}' >"$o/StatFs.java"
echo 'package android.os; public class SystemClock{public static long t;public static long elapsedRealtime(){return t;}}' >"$o/SystemClock.java"
cat >"$o/LaunchTest.java" <<'JAVA'
package com.hakunaalabs.screenrecorder.studio;
import android.content.Context;
import java.util.*;
class ClipStore{static boolean mounted(){return true;}}
class RecorderService{static Object current;static int finished;}
class Profiles{
 static final int MAX=2; static class Settings{boolean autoOptimize,nativeFirst,maxWarmSafe261;int load,mode;}
 static class Screen{int hz=120,maxHz=120,dpi=400;}
 static class Choice{boolean hardware=true;int rate=60;int edge(){return 864;}boolean hevc(){return false;}}
 static class Plan{List<Choice> candidates=Collections.singletonList(new Choice());}
 static String smartKey(Screen d,Settings s){return "a";}
 static class Pref{String getString(String k,String v){return v;}}
 static Pref prefs(Context c){return new Pref();}
 static long stamp; static long pressureStamp(Context c,Settings s,Screen d,long now){return stamp;}
 static int requestedSide(Context c,Settings s,Screen d){return 1080;}
 static int requested(Context c,Settings s,Screen d){return 120;}
 static Plan list(Context c,Settings s,Screen d){return new Plan();}
}
class LaunchTest extends Profiles{
 static int n;
 static void test(boolean ok){if(!ok)throw new AssertionError(n);n++;}
 public static void main(String[] a){
    Context c=new Context();Screen d=new Screen();Settings s=new Settings();
    long old=ReadyPlan.reset(),fresh=ReadyPlan.reset();
    test(ReadyPlan.prepare(c,s,d,old)==null);
    test(ReadyPlan.prepare(c,s,d,fresh).contains("864p"));
    test(ReadyPlan.take(c,s,d)!=null);
    test(ReadyPlan.take(c,s,d)==null);
    ReadyPlan.prepare(c,s,d,ReadyPlan.reset());d.hz=60;test(ReadyPlan.take(c,s,d)==null);
    ReadyPlan.prepare(c,s,d,ReadyPlan.reset());s.nativeFirst=true;test(ReadyPlan.take(c,s,d)==null);
    ReadyPlan.prepare(c,s,d,ReadyPlan.reset());android.os.PowerManager.heat=3;s.load=ReadyPlan.load(c);
    test(s.load==2&&ReadyPlan.take(c,s,d)==null);
    test(ReadyPlan.prepare(c,s,d,ReadyPlan.reset()).contains("Tap Record"));android.os.PowerManager.heat=4;
    test(ReadyPlan.prepare(c,s,d,ReadyPlan.reset()).contains("Tap Record"));android.os.PowerManager.heat=5;
    test(ReadyPlan.prepare(c,s,d,ReadyPlan.reset()).contains("Too hot"));android.os.PowerManager.heat=0;
    ReadyPlan.prepare(c,s,d,ReadyPlan.reset());RecorderService.finished++;test(ReadyPlan.take(c,s,d)==null);
    ReadyPlan.prepare(c,s,d,ReadyPlan.reset());android.os.SystemClock.t+=45000;test(ReadyPlan.take(c,s,d)==null);
    stamp=101;ReadyPlan.prepare(c,s,d,ReadyPlan.reset());stamp=0;test(ReadyPlan.take(c,s,d)==null);
    ReadyPlan.prepare(c,s,d,ReadyPlan.reset());s.autoOptimize=true;test(ReadyPlan.take(c,s,d)==null);
    RecorderService.current=new Object();test(ReadyPlan.prepare(c,s,d,ReadyPlan.reset())==null);
    RecorderService.current=null;
    android.os.PowerManager.heat=2;s.mode=MAX;
    test(ReadyPlan.warmMaxAllowed261(c));ReadyPlan.prepare(c,s,d,ReadyPlan.reset());test(s.maxWarmSafe261);
    android.app.ActivityManager.low=true;test(!ReadyPlan.warmMaxAllowed261(c));s.maxWarmSafe261=false;test(ReadyPlan.take(c,s,d)==null);
    android.app.ActivityManager.low=false;android.os.PowerManager.saver=true;test(!ReadyPlan.warmMaxAllowed261(c));
    android.os.PowerManager.saver=false;Policy.forecastAt=System.currentTimeMillis();test(!ReadyPlan.warmMaxAllowed261(c));Policy.forecastAt=0;
    android.os.PowerManager.heat=3;test(!ReadyPlan.warmMaxAllowed261(c));android.os.PowerManager.heat=0;
    String est=PresetPreview249.estimate(720,60,false,true);
    String previous=PresetPreview249.saved(864,1920,120,true);
    test(est.equals("Estimated setup: 720p · 60 fps target · H.264"));
    test(previous.equals("Last saved: 864p · 120 fps target · HEVC"));
    test(PresetPreview249.summary(est,previous).equals(est+"\n"+previous+"\nFinal setup checked at Record"));
    test(PresetPreview249.summary("Phone hot · Tap Record to check options",previous).equals("Phone hot · Tap Record to check options"));
    test(PresetPreview249.summary(null,previous).equals("Checking device…"));
    test(PresetPreview249.saved(0,1920,120,true).isEmpty());
    String akey=PresetPreview249.key(d,s);s.nativeFirst=!s.nativeFirst;
    test(!akey.equals(PresetPreview249.key(d,s)));
    akey=PresetPreview249.key(d,s);s.autoOptimize=!s.autoOptimize;
    test(!akey.equals(PresetPreview249.key(d,s)));
    System.out.println("PASS "+n+" background preparation and estimate/history lifecycle simulations");
 }
}
JAVA
javac -d "$o" "$o"/*.java "$d"/{ReadyPlan,Policy,PresetPreview249}.java
java -cp "$o" com.hakunaalabs.screenrecorder.studio.LaunchTest
