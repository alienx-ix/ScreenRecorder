"""Execute actual same-projection retry orchestration against deterministic fake resources."""
from pathlib import Path
import tempfile,subprocess
root=Path(__file__).resolve().parents[1]; src=next((root/'app/src/main').rglob('RecorderService.java'));s=src.read_text()
i=s.index('    private String compatibleNote256(');j=s.index('    private void capture(){',i);method=s[i:j]
code=r'''package com.hakunaalabs.screenrecorder.studio;
import java.util.*;import java.io.*;
class Live255 {
 static int assertions;
 static void ck(boolean c,String m){assertions++;if(!c)throw new AssertionError(m);}
 static class SystemClock{static long now;static long elapsedRealtime(){return now;}static void sleep(long ms){now+=ms;}}
 static class DisplayManager{static final int VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR=16;}
 static class Profiles{
  static class Settings {int side=864,fps=120,audio=0;Settings(){}Settings(Settings prior){side=prior.side;fps=prior.fps;audio=prior.audio;}}
  static int requestedSide(Live255 c,Settings s,Screen d){return s.side;}
  static int requested(Live255 c,Settings s,Screen d){return s.fps;}
  static class Screen{int width=1080,height=2400,dpi=440,maxHz=120;}
  static class Choice extends Policy.Candidate{Choice(String n,boolean r){name=n;rotated=r;w=864;h=1920;rate=120;bits=22000000;} String memoryKey(Screen sc){return name+"|"+w+"|"+h+"|"+rate;} boolean hevc(){return name.contains("hevc");}String description(){return name;}long reorderHint(Live255 a,Screen b,int v){return 0;}}
 }
 Profiles.Settings settings=new Profiles.Settings();final Policy.StartRetry255 startRetry255=new Policy.StartRetry255();
 boolean customLiveStart255,stopping,runtimeStartFailure254,firstFrame255,videoEnded,eosSignalled,thermalTrip,liveReplan255,running;
 int thermal,formatVariant=1,requestedEdge=864,requestedRate=120;
 boolean compatibleOnce256,maxLiveRetry261;
 Set<String> failedMaxProfiles261=new HashSet<>();
 Profiles.Settings compatibleOriginal256;
 List<int[]> compatibleTargets256=Collections.emptyList();
 int compatibleIndex256,compatibleOriginalEdge256,compatibleOriginalRate256,compatibleLiveAttempts256;
 int displayWidth256,displayHeight256,displayDensity256,resizes;
 List<String> tuples=new ArrayList<>();
 long began,bridgeArrivals;boolean framingChanged;String startStage="",details="",actualFormat="",outputNotice="",warning="";
 final Set<String>failedComponents255=new HashSet<>(),failedRoutes255=new HashSet<>(),failedFamilies256=new HashSet<>();Boolean failedHevc255,lastRotated256;int basicFailures256;
 final List<String> events=new ArrayList<>();
 final String test;int drains,selects,remembered,writers,created,attached,detached,finishes,releases;
 int successAt=2;
 Profiles.Choice choice=new Profiles.Choice("q.hevc",false);
 Object captureSurface=new Object(),main=new Handler();RotateBridge bridge;Writer writer;Policy.Pacing pacing;Policy.LiveRate liveRate;Policy.Motion motion=new Policy.Motion();
 class Handler{void post(Runnable r){r.run();}}
 // actual method uses main as Handler
 void update(){}
 long activeUs(){return began;}
 static class RotateBridge{boolean alive;boolean isAlive(){return alive;}}
 class Writer{
  final Live255 owner;boolean saved,started;long videoCount;int frameRate,orientation;long reorderHintUs;String error="";
  java.util.function.LongSupplier clock;
  Writer(Live255 c,boolean audio,boolean temporary){owner=c;writers++;events.add("writer");}
  void start(){}
  boolean finishWithin(long duration,long timeout){finishes++;events.add("finish");if(test.equals("slow"))return false;if(test.equals("writerStorage")){error="Storage failed";return true;}error="No video frames received. Try a longer recording.";return true;}
 }
 class VirtualDisplay{void resize(int w,int h,int dpi){resizes++;events.add("resize");}void setSurface(Object surface){if(surface==null){detached++;events.add("detach");}else{attached++;events.add("attach");}}}
 final class Projection{VirtualDisplay createVirtualDisplay(String n,int w,int h,int dpi,int flags,Object surface,Object cb,Object handler){
   ck(w==requestedEdge&&h==Math.round(requestedEdge*2400f/1080),"selected exact dimensions");created++;events.add("create");return new VirtualDisplay();}}
 Projection projection=new Projection();VirtualDisplay display;
 void checkStartHeat()throws IOException{if(thermal>=3)throw new IOException("hot");}
 void observeVirtualRefresh(){}
 void releaseEncoder(){events.add("release");releases++;captureSurface=null;if(bridge!=null&&!test.equals("gpuStuck"))bridge.alive=false;bridge=null;}
 void select(Profiles.Screen screen)throws IOException{events.add("select");selects++;if(test.equals("retryTimeout"))SystemClock.now+=26000;ck(writer==null,"old writer retired");if(!compatibleOnce256)ck(display!=null,"same display");if(!compatibleOnce256)ck(liveReplan255,"live replan");
  if(test.equals("setupFloor")&&settings.side>480){requestedEdge=settings.side;requestedRate=settings.fps;throw new IOException("Unsupported configuration");}
  if(maxLiveRetry261&&selects==1){settings.side=720;settings.fps=60;}
  choice=new Profiles.Choice(selects%2==1?"q.avc":"q.hevc",selects>=2);choice.w=settings.side;choice.h=Math.round(settings.side*2400f/1080);choice.rate=settings.fps;requestedEdge=settings.side;requestedRate=settings.fps;captureSurface=new Object();formatVariant=2;}
 void markRuntimeFailure254(boolean frame){runtimeStartFailure254=!frame&&!stopping;}
 void rememberRuntime255(Profiles.Screen screen){remembered++;events.add("remember");}
 String startFailure256(Exception e){return e.getClass().getSimpleName()+": "+e.getMessage();}
 void traceLive255(String message){events.add("trace");}
 void drainVideo()throws IOException{drains++;events.add("drain");tuples.add(requestedEdge+"@"+requestedRate);
  if(test.equals("afterFrame")){firstFrame255=true;writer.started=true;writer.videoCount=1;throw new IOException("post-frame failure");}
  if(drains>=successAt||(test.equals("compatible")&&requestedEdge==720)||((test.equals("onlyFloor")||test.equals("timeFloor")||test.equals("setupFloor"))&&requestedEdge==480&&requestedRate==60)){firstFrame255=true;writer.videoCount=1;running=true;events.add("live");return;}
  if(test.equals("stop"))stopping=true;
  if(test.equals("revoked"))display=null;
  if(test.equals("heat"))thermal=3;
  if(test.equals("storage"))writer.error="Storage error";
  if(test.equals("deadline"))SystemClock.now+=32000;
  if(test.equals("timeFloor"))SystemClock.now+=26000;
  if(test.equals("gpuStuck")){bridge=new RotateBridge();bridge.alive=true;}
  runtimeStartFailure254=true;throw new IllegalStateException("Pending dequeue output buffer request cancelled");
 }
 Live255(String name){test=name;}
''' +method+r'''
 static Live255 run(String name,int success,boolean expectError){
  SystemClock.now=100;Live255 t=new Live255(name);t.successAt=success;
  boolean error=false;try{t.captureCustomLive255(new Profiles.Screen());}catch(IOException|RuntimeException ex){error=true;}
  ck(error==expectError,"expected result "+name);return t;
 }
 public static void main(String[]args){
  Live255 success=run("success",2,false);
  ck(success.created==1&&success.attached==1&&success.detached==1&&success.writers==2&&success.finishes==1&&success.releases==1&&success.selects==1&&success.firstFrame255&&success.remembered==1,"one projection, automatic alternate");
  ck(success.events.indexOf("detach")<success.events.indexOf("release")&&success.events.indexOf("release")<success.events.indexOf("finish")&&success.events.indexOf("finish")<success.events.indexOf("select")&&success.events.indexOf("select")<success.events.indexOf("attach"),"ordered retirement");
  Live255 all=run("all",99,true);ck(all.created==1&&all.drains==6&&all.selects==5&&all.remembered==6,"six attempts max");
  for(String reason:new String[]{"stop","revoked","heat","storage","deadline","afterFrame"}){
   Live255 t=run(reason,99,true);ck(t.created==1&&t.selects==0&&t.attached==0,"no retry "+reason);
  }
  for(String reason:new String[]{"slow","writerStorage","gpuStuck"}){
   Live255 t=run(reason,99,true);ck(t.selects==0&&t.writer!=null&&t.created==1,"do not abandon previous resources "+reason);
  }
  SystemClock.now=100;Live255 approved=new Live255("compatible");approved.successAt=99;approved.compatibleOnce256=true;
  approved.compatibleOriginal256=new Profiles.Settings(approved.settings);Profiles.Screen screen=new Profiles.Screen();
  try{approved.initializeCompatible256(screen);approved.nextCompatible256(screen);approved.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
  ck(approved.tuples.equals(Arrays.asList("864@120","864@120","864@90","864@90","864@60","864@60","720@120")),"resolution-first actual control flow "+approved.tuples);
  ck(approved.created==1&&approved.resizes==1&&approved.attached==6&&approved.detached==6&&approved.firstFrame255,"single projection resized once at lower tier");
  ck(approved.compatibleOriginal256.side==864&&approved.compatibleOriginal256.fps==120&&approved.settings.side==720&&approved.settings.fps==120,"original custom settings unchanged");
  SystemClock.now=100;Live255 exact=new Live255("success");exact.successAt=1;exact.compatibleOnce256=true;
  exact.compatibleOriginal256=new Profiles.Settings(exact.settings);
  try{exact.initializeCompatible256(screen);exact.nextCompatible256(screen);exact.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
  ck(exact.tuples.equals(Arrays.asList("864@120"))&&exact.created==1&&exact.attached==0,"exact works: no downgrade");
  SystemClock.now=100;Live255 lower=new Live255("success");lower.successAt=3;lower.compatibleOnce256=true;
  lower.compatibleOriginal256=new Profiles.Settings(lower.settings);
  try{lower.initializeCompatible256(screen);lower.nextCompatible256(screen);lower.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
  ck(lower.tuples.equals(Arrays.asList("864@120","864@120","864@90"))&&lower.resizes==0,"lower FPS before changing resolution");
  for(String reason:new String[]{"stop","revoked","heat","storage","deadline","afterFrame","slow","writerStorage","gpuStuck"}){
    SystemClock.now=100;Live255 blocked=new Live255(reason);blocked.successAt=99;blocked.compatibleOnce256=true;blocked.compatibleOriginal256=new Profiles.Settings(blocked.settings);
    boolean err=false;
    try{blocked.initializeCompatible256(screen);blocked.nextCompatible256(screen);blocked.captureCustomLive255(screen);}catch(IOException|RuntimeException e){err=true;}
    ck(err&&blocked.drains==1&&blocked.attached==0&&blocked.resizes==0,"approved fallback never overrides "+reason);
  }
  for(int size:new int[]{720,864,1080,1200,1440,1800})for(int fps:new int[]{60,90,120,144,165,240}){
    SystemClock.now=100;Live255 floor=new Live255("onlyFloor");floor.successAt=99;floor.compatibleOnce256=true;
    floor.settings.side=size;floor.settings.fps=fps;floor.compatibleOriginal256=new Profiles.Settings(floor.settings);
    screen.maxHz=fps;
    try{floor.initializeCompatible256(screen);floor.nextCompatible256(screen);floor.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
    ck(floor.tuples.get(0).equals(size+"@"+fps),"exact request first on global profile");
    ck(floor.tuples.get(floor.tuples.size()-1).equals("480@60")&&floor.drains<=8&&floor.created==1&&floor.firstFrame255,"floor remains reachable under live-attempt budget "+floor.tuples);
    ck(floor.compatibleOriginal256.side==size&&floor.compatibleOriginal256.fps==fps,"original unchanged under cross-device fallback");
  }
  screen.maxHz=120;SystemClock.now=100;Live255 timed=new Live255("timeFloor");timed.successAt=99;timed.compatibleOnce256=true;
  timed.compatibleOriginal256=new Profiles.Settings(timed.settings);
  try{timed.initializeCompatible256(screen);timed.nextCompatible256(screen);timed.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
  ck(timed.tuples.equals(Arrays.asList("864@120","480@60"))&&timed.created==1&&timed.firstFrame255,"floor time reserve");
  SystemClock.now=100;Live255 config=new Live255("setupFloor");config.successAt=99;config.compatibleOnce256=true;
  config.compatibleOriginal256=new Profiles.Settings(config.settings);
  try{config.initializeCompatible256(screen);config.nextCompatible256(screen);config.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
  ck(config.tuples.equals(Arrays.asList("480@60"))&&config.created==1&&config.firstFrame255,"unsupported configurations never create extra projections");
  SystemClock.now=100;Live255 allFailed=new Live255("all");allFailed.successAt=99;allFailed.compatibleOnce256=true;allFailed.compatibleOriginal256=new Profiles.Settings(allFailed.settings);
  boolean failed=false;try{allFailed.initializeCompatible256(screen);allFailed.nextCompatible256(screen);allFailed.captureCustomLive255(screen);}catch(IOException e){failed=true;}
  ck(failed&&allFailed.tuples.contains("480@60")&&allFailed.drains<=8&&allFailed.created==1,"all rejected bounded error, no fake recording");
  SystemClock.now=100;Live255 low=new Live255("success");low.successAt=4;low.compatibleOnce256=true;low.settings.side=480;low.settings.fps=60;low.compatibleOriginal256=new Profiles.Settings(low.settings);
  try{low.initializeCompatible256(screen);low.nextCompatible256(screen);low.captureCustomLive255(screen);}catch(IOException e){throw new AssertionError(e);}
  ck(low.tuples.equals(Arrays.asList("480@60","480@60","480@60","480@60"))&&low.created==1&&low.firstFrame255,"floor-only device gets full alternate route budget");
  SystemClock.now=100;Live255 max=new Live255("success");max.successAt=2;max.maxLiveRetry261=true;
  try{max.captureCustomLive255(new Profiles.Screen());}catch(IOException e){throw new AssertionError(e);}
  ck(max.created==1&&max.resizes==1&&max.attached==1&&max.detached==1&&max.firstFrame255,"Max automatically retries another resolution on same projection before first frame");
  ck(max.failedMaxProfiles261.size()==1&&max.tuples.equals(Arrays.asList("864@120","720@60")),"Max avoids failed profile");
  for(String reason:new String[]{"stop","revoked","heat","storage","deadline","afterFrame","slow","writerStorage","gpuStuck"}){
    SystemClock.now=100;Live255 blocked=new Live255(reason);blocked.successAt=99;blocked.maxLiveRetry261=true;
    boolean expired=false;try{blocked.captureCustomLive255(new Profiles.Screen());}catch(IOException|RuntimeException e){expired=true;}
    ck(expired&&blocked.drains==1&&blocked.attached==0,"Max never retries unsafe session "+reason);
  }
  // Exercise the three exceptional branches through the actual retry code.
  for(boolean maxMode:new boolean[]{false,true}){
   String mode=maxMode?"Max":"Custom";
   for(String reason:new String[]{"gpuStuck","slow","retryTimeout"}){
    SystemClock.now=100;Live255 wording=new Live255(reason);wording.maxLiveRetry261=maxMode;wording.successAt=99;
    String msg="";
    try{wording.captureCustomLive255(new Profiles.Screen());}catch(IOException|RuntimeException e){msg=e.getMessage();}
    String expected=reason.equals("gpuStuck")?"Previous GPU capture is still closing. "+mode+" settings unchanged.":
        reason.equals("slow")?"Previous empty capture is still closing. "+mode+" settings unchanged.":
        maxMode?"Max live startup check timed out. Max settings unchanged.":"Exact Custom live check timed out. Custom settings unchanged.";
    ck(expected.equals(msg),"mode-specific "+reason+": "+msg);
    ck(wording.created==1&&wording.drains==1&&wording.attached==0,"same bounded behavior "+reason);
   }
  }
  System.out.println("PASS "+assertions+" extracted production live-retry and one-time compatible orchestration assertions");
 }
}
'''
# Android Handler is typed in production.
code=code.replace('Object captureSurface=new Object(),main=new Handler();','Object captureSurface=new Object();Handler main=new Handler();')
# Validate real source wiring to the genuine first-sample gate and state.
assert 'first real video frame accepted' in s
assert s.index('writer.commitStaged();\n            if(confirmLive255)')<s.index('firstFrame255=true;runtimeStartFailure254=false;startStage="capture";running=true;')
assert 'if(stopping)return; // finally releases this codec buffer' in s
assert 'if(startRetry255.attempts!=1)throw new IOException' in method
assert 'display.setSurface(captureSurface)' in method
assert method.count('projection.createVirtualDisplay(')==1
assert 'if((compatibleOnce256||maxLiveRetry261)&&(displayWidth256!=choice.w' in method
ui=(src.parent/'MainActivity.java').read_text()
assert 'Try exact then compatible settings once' in ui
assert 'compatibleOnce256&&!lightOnce&&settings.mode==CUSTOM' in ui
assert 'io.execute(()->ui.post(()->{' in ui
assert 'new Profiles.Settings(compatibleOriginal256)' in method
assert 'CustomCheck947.liveResult255(this,screenForRate,settings,true)' in s
assert 'if(previousBridge255!=null&&previousBridge255.isAlive())' in method
print("PASS actual first-frame/one-projection/retirement source integration")
with tempfile.TemporaryDirectory() as t:
 f=Path(t)/'Live255.java';f.write_text(code)
 subprocess.run(['javac','-d',t,str(src.parent/'Policy.java'),str(f)],check=True)
 subprocess.run(['java','-cp',t,'com.hakunaalabs.screenrecorder.studio.Live255'],check=True)
