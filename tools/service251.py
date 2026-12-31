"""Run production Auto gate and warning priority logic with deterministic service inputs."""
from pathlib import Path
import tempfile, subprocess
d=next((Path(__file__).resolve().parents[1]/'app/src/main').rglob('RecorderService.java')).parent
src=(d/'RecorderService.java').read_text()
gate=src[src.index('boolean auto=settings.mode==Profiles.AUTO;'):src.index('double realCadence=')]
warning=src[src.index('boolean uneven=settings.mode==Profiles.AUTO'):src.index('String key=screen.key(settings);',src.index('boolean uneven=settings.mode==Profiles.AUTO'))]
code="""package com.hakunaalabs.screenrecorder.studio;
class Service251 {
  static class Profiles {static final int AUTO=0;static String[] MODES={"Auto","Quality","Max","Custom"};}
  int mode,audioMode,rate=60,changes,min, audioCount=1;
  boolean hardware=true,rotated,autoOptimize=true,match=true,overloaded;
  int swapPressureWindows;
  Object videoFormat=new Object();
  String warning="";
  boolean matches(Object f){return match;}
  static class Settings {int mode,audio=1;boolean autoOptimize=true;}
  Settings settings=new Settings();
  Service251 writer=this,choice=this,liveRate=this,audio=this;
  Policy.Motion motion=new Policy.Motion();
  Policy.Pacing pacing=new Policy.Pacing(60);
  int minRefresh=60,segment,heatPeak=1;
  long duplicatePtsNudges;
  boolean clean=true,lightOnce,framingChanged,uncertain,heavy;
  String error="",stopReason="";
  int evaluate(){
  """+gate+warning+"""
  return (autoEvidence?1:0)+(note.startsWith("Uneven timing")?2:0);
  }
  public static void main(String[] arg){
    int n=0;
    for(int mask=0;mask<16384;mask++){
        Service251 s=new Service251();
        s.clean=(mask&1)==0;s.heavy=(mask&2)!=0;s.lightOnce=(mask&4)!=0;s.framingChanged=(mask&8)!=0;
        s.duplicatePtsNudges=mask&16;s.audioCount=(mask&32)==0?1:0;s.heatPeak=(mask&64)==0?1:2;
        s.uncertain=(mask&128)!=0;s.segment=mask&256;s.pacing.outOfOrder=mask&512;
        s.changes=mask&1024;s.hardware=(mask&2048)==0;s.match=(mask&4096)==0;
        if((mask&8192)!=0)s.error="error";
        if(s.evaluate()!=(mask==0?1:0))throw new AssertionError(mask);
        n++;
    }
    for(int mode=0;mode<4;mode++){
        Service251 s=new Service251();s.settings.mode=mode;
        s.audio=null;s.settings.audio=0;s.audioCount=0;s.liveRate=null;
        if(s.evaluate()!=1)throw new AssertionError("silent");
        for(int i=0;i<12;i++){
            s.motion.gap(66667);
            for(int j=0;j<56;j++)s.motion.gap(16667);
            s.motion.sample(60,60);
        }
        if(s.evaluate()!=3)throw new AssertionError("motion");
        s.warning="important";
        if(s.evaluate()!=1)throw new AssertionError("prior warning");
        s.warning="";s.error="error";
        if(s.evaluate()>1)throw new AssertionError("priority");
        s.error="";s.heavy=true;
        if(s.evaluate()>1)throw new AssertionError("heat priority");
        n+=5;
    }
    System.out.println("PASS "+n+" service gate combinations and notification priority checks");
  }
}
"""
with tempfile.TemporaryDirectory() as t:
    f=Path(t)/'Service251.java'
    f.write_text(code)
    subprocess.run(['javac','-d',t,str(d/'Policy.java'),str(f)],check=True)
    subprocess.run(['java','-Xmx128m','-cp',t,'com.hakunaalabs.screenrecorder.studio.Service251'],check=True)
