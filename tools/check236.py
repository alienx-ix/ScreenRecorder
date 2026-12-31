"""Run the actual preset request methods with a memory preference fixture."""
from pathlib import Path
import tempfile, subprocess
src = next(Path('app/src/main').rglob('Profiles.java'))
p = src.read_text()
logic = p[p.index('    static long pressureStamp('):p.index('    static final class Choice extends')]
test = """package com.hakunaalabs.screenrecorder.studio;
class Probe236 {
 static final int AUTO=0, QUALITY=1, MAX=2, CUSTOM=3;
 static class Settings {
  int mode,load,route,smoothLimit,side,fps; boolean autoOptimize;
  boolean small(){return mode==AUTO && route==Policy.DIRECT_480;}
  int lock(){return mode==AUTO?Policy.lockEdge(route):0;}
 }
 static class Screen {int width=1080,height=2400,maxHz=120;String key(Settings s){return "case";}}
 static class SharedPreferences {
  long at;
  long getLong(String key,long d){return key.equals("case.pressureAt")?at:d;}
  int getInt(String key,int d){return key.equals("case.limit943")?60:key.equals("case.smoothEdge921")?640:d;}
 }
 static class Context extends SharedPreferences {}
 static SharedPreferences prefs(Context c){return c;}
 """+logic+"""
 static int count;
 static void check(boolean b){if(!b)throw new AssertionError("case "+count);count++;}
 public static void main(String[] args){
  Context c=new Context();Settings s=new Settings();Screen d=new Screen();
  c.at=System.currentTimeMillis()-1000;
  check(requested(c,s,d)==120 && requestedSide(c,s,d)==1080);
  s.autoOptimize=true;
  check(requested(c,s,d)==60 && requestedSide(c,s,d)==640);
  check(pressureStamp(c,s,d,c.at+119999)==c.at);
  check(pressureStamp(c,s,d,c.at+120000)==0);
  check(pressureStamp(c,s,d,c.at-1)==0);
  s.route=Policy.LOCK_1080;check(requestedSide(c,s,d)==1080);s.route=0;
  s.autoOptimize=false;s.load=1;check(requested(c,s,d)==60 && requestedSide(c,s,d)==720);
  s.load=3;check(requestedSide(c,s,d)==720);
  s.load=2;check(requested(c,s,d)==0);
  s.load=0;s.mode=QUALITY;check(requested(c,s,d)==60 && requestedSide(c,s,d)==1080);
  s.mode=MAX;check(requested(c,s,d)==120);
  s.mode=CUSTOM;s.autoOptimize=true;s.fps=90;s.side=864;
  check(requested(c,s,d)==90 && requestedSide(c,s,d)==864);
  s.mode=AUTO;c.at-=120000;check(requested(c,s,d)==120 && requestedSide(c,s,d)==1080);
  for(int hz=1;hz<=240;hz++)for(int rate=1;rate<=hz;rate++){
   int[] options=Policy.captureRates943(hz,rate);
   if(rate>=60)check(options.length>0);
   for(int r:options)check(r>=60 && r<=rate);
  }
  System.out.println("PASS "+count+" assertions incl. 28920 display/rate pairs, settings, load and expiry");
 }
}
"""
with tempfile.TemporaryDirectory() as tmp:
    unit=Path(tmp)/'Probe236.java'
    unit.write_text(test)
    subprocess.run(['javac','-d',tmp,src.with_name('Policy.java'),unit],check=True)
    subprocess.run(['java','-cp',tmp,'com.hakunaalabs.screenrecorder.studio.Probe236'],check=True)
