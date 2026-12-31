"""Execute production post-stop factor, history and overload branches against a preference spy."""
from pathlib import Path
import tempfile,subprocess,sys
d=next((Path(__file__).resolve().parents[1]/'app/src/main').rglob('RecorderService.java')).parent
src=(d/'RecorderService.java').read_text()
i=src.index('double factor=hotAuto')

branch=src[i:src.index('} else if(autoEvidence',i)]+'}'
code="""package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
class Hot252 {
 static class SharedPreferences {
  Set<String> writes=new HashSet<>();
  Editor edit(){return new Editor();}
  class Editor {
   Editor putFloat(String k,float v){writes.add(k);return this;}
   Editor putLong(String k,long v){writes.add(k);return this;}
   Editor putInt(String k,int v){writes.add(k);return this;}
   Editor putBoolean(String k,boolean v){writes.add(k);return this;}
   Editor remove(String k){writes.add(k);return this;}
   void apply(){}
  }
 }
 static class Profiles {
  static int AUTO=0,CUSTOM=3;
  static String smartKey(Object...args){return "pin";}
  static String realKey(Object...args){return "real";}
  static void rememberDetail931(Hot252 s,Object...args){s.erased=true;}
 }
 boolean erased,auto=true,heavy=true,autoEvidence=false,clean=true,autoOptimize=true,lightOnce,pinned=true,hardware=true,rotated,adequateInput=true,cadencePoor=false,sustainedPressure=true;
 int heatPeak,mode,formatVariant,swapPressureWindows,maxHz=120,rate=120,route;
 String key="pressure",error="";
 double liveFactor=1;
 Object videoFormat=new Object();
 long activeUs(){return 30000000;}
 boolean matches(Object f){return true;}
 String id(Object x){return "id";}
 int edge(){return 1080;}
 Hot252 choice=this,settings=this,screen=this,writer=this;
 Policy.Pacing pacing=new Policy.Pacing(120);
 SharedPreferences prefs=new SharedPreferences();
 void stop(){
 boolean hotAuto=Policy.protectCoolHistory252(auto,heatPeak)||auto&&lightOnce;
 """+branch+"""
 }
 public static void main(String[] a){
  int n=0;
  for(int heat=0;heat<=6;heat++)for(boolean light:new boolean[]{false,true})
  for(double factor:new double[]{.8,1.0})for(int fps:new int[]{60,120}){
   Hot252 s=new Hot252();s.heatPeak=heat;s.lightOnce=light;s.liveFactor=factor;s.rate=fps;s.stop();
   Set<String> w=s.prefs.writes;
   boolean touched=s.erased||w.contains("real.factor")||w.contains("pin.id");
   boolean capped=w.contains("pressure.pressureAt")&&w.contains("pressure.limit943");
   if(heat==3&&!light&&fps==120&&factor==1)System.out.println("Severe overload, erased detail="+s.erased+", factor or history touched="+touched+", safety caps="+capped);
   if(a.length==0 && (!capped || touched!=(heat<2&&!light)))throw new AssertionError(w.toString());
   n++;
  }
  if(a.length==0)System.out.println("PASS "+n+" overload combinations");
 }
}"""
with tempfile.TemporaryDirectory() as tmp:
    f=Path(tmp)/'Hot252.java';f.write_text(code)
    subprocess.run(['javac','-d',tmp,str(d/'Policy.java'),str(f)],check=True)
    subprocess.run(['java','-cp',tmp,'com.hakunaalabs.screenrecorder.studio.Hot252',*sys.argv[1:]],check=True)
