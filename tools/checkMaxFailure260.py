from pathlib import Path
import tempfile,subprocess
root=Path(__file__).resolve().parents[1]
p=next((root/'app/src/main').rglob('RecorderService.java'));s=p.read_text()
a=s.index('    private void markRuntimeFailure254(');b=s.index('    private void drainVideo()',a)
method=s[a:b]
code='''package com.hakunaalabs.screenrecorder.studio;
class MaxFailure260{
 static class Profiles{static final int AUTO=0,QUALITY=1,MAX=2,CUSTOM=3;}
 static class Choice{boolean reusedCustomStart260;}
 static class Writer{String error="";}
 static class Settings{int mode;}
 Choice choice=new Choice();Writer writer=new Writer();Settings settings=new Settings();
 boolean runtimeStartFailure254,maxLiveRetry261,benchmark,lightOnce,stopping;
 '''+method+'''
 public static void main(String[]args){int n=0;
 for(int mode=0;mode<4;mode++)for(int mask=0;mask<64;mask++){
  MaxFailure260 t=new MaxFailure260();t.settings.mode=mode;
  t.maxLiveRetry261=mode==2&&(mask&1)!=0;
  t.benchmark=(mask&2)!=0;t.lightOnce=(mask&4)!=0;t.stopping=(mask&8)!=0;
  boolean frame=(mask&16)!=0;t.writer.error=(mask&32)!=0?"storage error":"";
  t.markRuntimeFailure254(frame);
  boolean safe=(mask&62)==0;
  if(t.runtimeStartFailure254!=((mode==3||t.maxLiveRetry261)&&safe))throw new AssertionError("Custom/Max guard scope");
  n++;
 }
 System.out.println("PASS "+n+" compiled Max-before-first-frame exact-proof revocation and original Custom guard assertions");
 }
}'''
assert 'if(maxLiveRetry261)failedMaxProfiles261.add(choice.memoryKey(screen))' in s
assert 'choice.runtimeFailure254(this,screen,formatVariant)' in s
with tempfile.TemporaryDirectory() as tmp:
 f=Path(tmp)/'MaxFailure260.java';f.write_text(code)
 subprocess.run(['javac','-d',tmp,p.parent/'Policy.java',f],check=True)
 subprocess.run(['java','-cp',tmp,'com.hakunaalabs.screenrecorder.studio.MaxFailure260'],check=True)
