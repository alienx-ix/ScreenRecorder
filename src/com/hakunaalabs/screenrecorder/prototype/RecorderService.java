package com.hakunaalabs.screenrecorder.prototype;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.Surface;
import java.io.*;
import java.util.*;

public final class RecorderService extends Service {
    static final String START="prototype.start", STOP="prototype.stop", PAUSE="prototype.pause", RESUME="prototype.resume";
    static final int ID=701, ISSUE_ID=702;
    static final String CHANNEL="capture";
    static volatile RecorderService current;
    static volatile String message="";
    static volatile int finished;
    final Handler main=new Handler(Looper.getMainLooper());
    volatile boolean stopping, paused, running;
    volatile int countdown,segment,thermal;
    volatile long began,pausedAt,pausedTotal,ended;
    volatile String details="Preparing capture",warning="",stopReason="";
    volatile int liveFps;
    private boolean destroyed;
    boolean benchmark;
    DeviceBenchmark.Run benchmarkRun;
    Profiles.Settings settings;
    Profiles.Screen screenForRate;
    MediaProjection projection;
    VirtualDisplay display;
    MediaCodec codec;
    Surface surface,captureSurface;
    RotateBridge bridge;
    String bridgeReport="";
    Policy.LiveRate liveRate;
    long bridgeArrivals;
    final Policy.CaptureCadence sourceCadence=new Policy.CaptureCadence(),encodedCadence=new Policy.CaptureCadence();
    int virtualMin=999,virtualMax;
    String captureAssessment="";
    int cooldownSkipped;
    Writer writer;
    AudioWorker audio;
    Object listener;
    Profiles.Choice choice;
    Policy.Pacing pacing;
    int resumeSkips;
    long duplicatePtsNudges;
    int lastThermalStep,attemptCount,requestedRate,requestedEdge,bitrateRequest,bitrateRate,bitrateChanges;
    long bitrateLastChange;
    int bitrateFailures;
    final Policy.Budget budget=new Policy.Budget();
    volatile int heatPeak,heatChanges;
    volatile long resumedUs;
    volatile boolean framingChanged;
    boolean videoEnded,eosSignalled,cleanEnd;
    int formatVariant;
    String actualFormat="",capabilityReport="";
    final StringBuilder setupTrace=new StringBuilder();
    int appliedStep;
    long coolSince,pressureSince;
    boolean sustainedPressure;
    volatile int outputWidth,outputHeight;
    int actualWidth,actualHeight,minRefresh,maxRefresh;
    final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){requestStop("Android ended screen sharing");}
        @Override public void onCapturedContentResize(int w,int h){
            if(outputWidth>0 && h>0 && Math.abs(w*(double)outputHeight/h/outputWidth-1)>.035){
                framingChanged=true;
                if(warning.isEmpty())warning="Screen shape changed. Black bars may appear.";
                update();
            }
        }
    };
    public IBinder onBind(Intent i){return null;}

    static String time(long seconds){
        return String.format(Locale.US,seconds>=3600?"%d:%02d:%02d":"%02d:%02d",
                seconds>=3600?new Object[]{seconds/3600,(seconds/60)%60,seconds%60}:
                        new Object[]{seconds/60,seconds%60});
    }
    synchronized long activeUs(){
        if(began==0)return 0;
        long end=ended!=0?ended:(paused?pausedAt:System.nanoTime());
        return Math.max(0,(end-began-pausedTotal)/1000L);
    }
    void requestStop(){requestStop("User stopped");}
    void requestStop(String reason) {
        synchronized(this){
            if(stopping)return;
            ended=paused?pausedAt:System.nanoTime();stopReason=reason;stopping=true;
            if(benchmark&&benchmarkRun!=null&&benchmarkRun.phase==DeviceBenchmark.CAPTURE)benchmarkRun.phase(DeviceBenchmark.FINISHING);
        }
        main.post(this::update);
    }
    synchronized void pause(boolean value){
        if(benchmark || !running || stopping || paused==value)return;
        if(value)pausedAt=System.nanoTime();
        else {
            long now=System.nanoTime();
            pausedTotal+=now-pausedAt;resumedUs=now/1000;segment++;
        }
        paused=value;liveFps=0;
        update();
    }
    private PendingIntent action(String a) {
        return PendingIntent.getService(this,0,new Intent(this,RecorderService.class).setAction(a),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,benchmark?DeviceBenchmark.class:MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder n=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        String title=stopping?(began==0?"Cancelling":"Saving video"):running?
                (paused?"Recording paused":"Recording screen"):countdown>0?"Recording in "+countdown+"s":"Preparing capture";
        n.setSmallIcon(R.drawable.record).setColor(0xffff655a).setContentTitle(benchmark?"Device performance test":title)
                .setContentText(paused?time(activeUs()/1000000):warning.isEmpty()?details:warning)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setContentIntent(open).setCategory(Notification.CATEGORY_SERVICE);
        if(running && !paused && !stopping)n.setWhen(System.currentTimeMillis()-activeUs()/1000)
                .setUsesChronometer(true).setShowWhen(true);
        if(!stopping){
            if(running&&!benchmark)n.addAction(new Notification.Action.Builder(null,paused?"Resume":"Pause",action(paused?RESUME:PAUSE)).build());
            n.addAction(new Notification.Action.Builder(null,running?"Stop":"Cancel",action(STOP)).build());
        }
        if(Build.VERSION.SDK_INT>=31)n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return n.build();
    }
    void update(){
        if(current==this && !destroyed)try{
            getSystemService(NotificationManager.class).notify(ID,notification());
        }catch(RuntimeException ignored){}
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        String cmd=intent.getAction();
        if(!START.equals(cmd)){
            if(current!=this)stopSelf();
            else if(STOP.equals(cmd))requestStop();
            else if(PAUSE.equals(cmd)||RESUME.equals(cmd))pause(PAUSE.equals(cmd));
            return START_NOT_STICKY;
        }
        if(current!=null)return START_NOT_STICKY;
        // A stopped service can briefly be reused before onDestroy on some systems.
        if(stopping || destroyed){stopSelf();return START_NOT_STICKY;}
        current=this;message="";
        try{getSystemService(NotificationManager.class).cancel(ISSUE_ID);}catch(RuntimeException ignored){}
        Profiles.prefs(this).edit().putBoolean("captureInProgress",true).apply();
        settings=new Profiles.Settings(this);
        benchmark=intent.getBooleanExtra("benchmark",false);
        if(benchmark){
            benchmarkRun=DeviceBenchmark.active;
            if(benchmarkRun!=null)settings.mode=benchmarkRun.mode;
            if(settings.mode!=Profiles.CUSTOM)settings.preset(settings.mode);
            settings.audio=0;settings.delay=0;
        }
        countdown=settings.delay;
        try{
            if(Build.VERSION.SDK_INT>=26) {
                NotificationChannel channel=new NotificationChannel(CHANNEL,"Recording controls",
                        NotificationManager.IMPORTANCE_LOW);
                channel.setSound(null,null);channel.setShowBadge(false);
                getSystemService(NotificationManager.class).createNotificationChannel(channel);
            }
            if(Build.VERSION.SDK_INT>=29) {
                int types=ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
                if(settings.mic() && Build.VERSION.SDK_INT>=30)types|=ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                startForeground(ID,notification(),types);
            }else startForeground(ID,notification());
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            Intent data=intent.getParcelableExtra("consent");
            if(benchmark&&(benchmarkRun==null||benchmarkRun.cancelled))throw new IOException("Device test cancelled.");
            projection=manager.getMediaProjection(Activity.RESULT_OK,data);
            if(projection==null)throw new SecurityException();
            projection.registerCallback(callback,main);
            new Thread(this::capture,"Screen encoder").start();
        }catch(Exception e){
            android.util.Log.e("Studio","Projection start",e);
            closeProjection();
            String failure="Could not start capture: "+e.getClass().getSimpleName()+(e.getMessage()==null?"":" · "+e.getMessage());
            if(benchmark&&benchmarkRun!=null)benchmarkRun.finish(failure);
            else Profiles.prefs(this).edit().putString("report",failure).apply();
            finish(failure);
        }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        destroyed=true;requestStop("Android stopped the recording service");super.onDestroy();
    }
    void finish(String result){
        if(current!=this)return;
        Profiles.prefs(this).edit().putBoolean("captureInProgress",false).apply();
        message=benchmark?"":result;current=null;finished++;
        stopForeground(STOP_FOREGROUND_REMOVE);
        if(!benchmark&&!result.startsWith("Saved  ") && !"Recording cancelled".equals(result)){
            try{
                PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                Notification.Builder notice=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
                notice.setSmallIcon(R.drawable.record).setColor(0xffff655a)
                        .setContentTitle("Recording interrupted").setContentText(result)
                        .setStyle(new Notification.BigTextStyle().bigText(result))
                        .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true);
                getSystemService(NotificationManager.class).notify(ISSUE_ID,notice.build());
            }catch(RuntimeException ignored){}
        }
        stopSelf();
    }
    private void closeProjection(){
        if(projection!=null){
            try{projection.unregisterCallback(callback);}catch(Exception ignored){}
            try{projection.stop();}catch(Exception ignored){}
        }
    }
    private void watchHeat(){
        if(Build.VERSION.SDK_INT<29)return;
        try{
            PowerManager pm=getSystemService(PowerManager.class);
            PowerManager.OnThermalStatusChangedListener l=status->{
                if(status!=thermal)heatChanges++;
                thermal=status;heatPeak=Math.max(heatPeak,status);
            };
            thermal=heatPeak=pm.getCurrentThermalStatus();listener=l;
            pm.addThermalStatusListener(l);
        }catch(RuntimeException ignored){}
    }
    private void stopHeat(){
        if(Build.VERSION.SDK_INT>=29 && listener!=null)try {
            getSystemService(PowerManager.class).removeThermalStatusListener(
                    (PowerManager.OnThermalStatusChangedListener)listener);
        }catch(RuntimeException ignored){}
    }
    private void releaseEncoder(){
        RotateBridge retiring=bridge;
        if(retiring!=null){
            retiring.requestFinish();
            try{retiring.join(300);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        }
        captureSurface=null;
        if(codec!=null) {
            try{codec.stop();}catch(Exception ignored){}
            try{codec.release();}catch(Exception ignored){}
            codec=null;
        }
        if(surface!=null){try{surface.release();}catch(RuntimeException ignored){}surface=null;}
        if(retiring!=null){
            try{retiring.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}
            bridgeArrivals=retiring.arrivals;
            bridgeReport="\nGPU input callbacks "+retiring.arrivals+" · submitted "+retiring.drawn+
                " · acquired "+retiring.acquired+" · skipped "+retiring.skipped+" · coalesced before acquire "+retiring.coalesced+
                "\nGPU swaps >20 ms "+retiring.slowSwap+" · max "+retiring.maxSwapUs/1000+" ms"+
                String.format(Locale.US,"\nGPU callback gap p95/p99 %.1f/%.1f ms · swap p95/p99 %.1f/%.1f ms",
                retiring.callbackGaps.percentile(95),retiring.callbackGaps.percentile(99),
                retiring.swaps.percentile(95),retiring.swaps.percentile(99));
            bridge=null;
        }
    }
    private void select(Profiles.Screen screen) throws IOException {
        requestedRate=settings.mode==Profiles.CUSTOM?Profiles.requested(this,settings,screen):
                Policy.rates(Profiles.rateCeiling(settings,screen),Profiles.requested(this,settings,screen))[0];
        if(settings.mode==Profiles.CUSTOM && settings.side>Math.min(screen.width,screen.height))
            throw new IOException("Custom "+settings.side+"p exceeds native screen dimensions.");
        if(settings.mode==Profiles.CUSTOM && requestedRate>screen.maxHz)
            throw new IOException("Custom "+requestedRate+" FPS exceeds the display maximum "+screen.maxHz+" Hz.");
        requestedEdge=Profiles.requestedSide(this,settings,screen);
        long start=SystemClock.elapsedRealtime();
        minRefresh=maxRefresh=screen.hz;
        Profiles.Plan plan=Profiles.list(this,settings,screen);
        capabilityReport=plan.diagnostics;
        if(plan.candidates.isEmpty() && settings.mode==Profiles.CUSTOM)
            throw new IOException("Custom settings unsupported ("+requestedEdge+"p / "+requestedRate+" FPS, selected codec/bitrate). Nothing changed.");
        if(settings.direct()&&plan.candidates.isEmpty())
            throw new IOException("No compatible direct hardware encoder for "+Profiles.CODECS[settings.effectiveCodec()]+". Try Auto codec or Smooth capture → Smart direct-first.");
        int nativeBasicRetries=0;
        for(Profiles.Choice p:plan.candidates){
            if(!Policy.allowRoute(settings.mode==Profiles.SMOOTH,settings.route!=0,p.hardware,p.rotated))continue;
            boolean nativeBasic=Policy.nativeBasicRetry(settings.mode==Profiles.QUALITY,p,Math.min(screen.width,screen.height),nativeBasicRetries,SystemClock.elapsedRealtime()-start);
            int maxVariants=settings.mode==Profiles.CUSTOM?3:p.probe&&p.preferred<0&&p.configured<0?(nativeBasic||p.compatibilityHint?2:1):2;
            int triedVariants=0;
            for(int attempt=0;attempt<3 && triedVariants<maxVariants;attempt++){
                int i=p.variant(attempt);
                if((p.blockedMask&(1<<i))!=0){cooldownSkipped++;continue;}
                if(nativeBasic&&triedVariants>0){
                    if(i!=2||!Policy.nativeBasicRetry(true,p,Math.min(screen.width,screen.height),nativeBasicRetries,SystemClock.elapsedRealtime()-start))break;
                    nativeBasicRetries++;
                }
                triedVariants++;
                if(stopping||(benchmark&&benchmarkRun!=null&&benchmarkRun.cancelled)){requestStop("Device test cancelled");return;}
                long elapsed=SystemClock.elapsedRealtime()-start;
                if(elapsed>14000)throw new IOException("Encoder setup timed out. Try Test & tune or a lower target.");
                if(settings.mode!=Profiles.CUSTOM && p.hardware && elapsed>11500 && p.probe)break;
                attemptCount++;
                try {
                    codec=MediaCodec.createByCodecName(p.name);
                    codec.configure(p.format(screen.maxHz,i),null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
                    surface=codec.createInputSurface();codec.start();
                    if(p.rotated){
                        bridge=new RotateBridge(this,surface,p.w,p.h,p.rate);
                        captureSurface=bridge.open();
                    }else captureSurface=surface;
                    bridgeReport="";
                    formatVariant=i;choice=p;bitrateRequest=p.bits;bitrateRate=p.pathFps>0?Math.min(p.rate,Math.max(24,5*(int)Math.ceil(p.pathFps/5))):p.rate;
                    if(settings.mode!=Profiles.CUSTOM)Profiles.prefs(this).edit().putString(Profiles.smartKey(screen,settings)+".desc",p.edge()+"p · "+p.rate+" fps").apply();
                    outputWidth=p.w;outputHeight=p.h;actualWidth=p.w;actualHeight=p.h;return;
                }catch(Exception e){
                    if(setupTrace.length()<1200)setupTrace.append("\n").append(p.name)
                        .append(" ").append(p.w).append("×").append(p.h).append("@").append(p.rate)
                        .append(p.rotated?" GPU":p.probe?" direct probe":" direct").append(" option ").append(i).append(": ").append(e.getClass().getSimpleName())
                        .append(e.getMessage()==null?"":" "+e.getMessage());
                    p.fail(this,screen,i,e);releaseEncoder();
                }
            }
        }
        if(settings.direct())throw new IOException("Direct encoder setup failed for "+Profiles.CODECS[settings.effectiveCodec()]+". Try Auto codec or Smooth capture → Smart direct-first.");
        throw new IOException(settings.mode==Profiles.CUSTOM?
                "Custom "+requestedEdge+"p / "+requestedRate+" FPS cannot configure. Choose another setting.":
                "No compatible video encoder. Try Auto or 480p at 30 fps.");
    }
    private void capture(){
        String error="";
        Profiles.Screen screen=null;
        try {
            long go=SystemClock.elapsedRealtime()+1000L*settings.delay;
            while(!stopping && SystemClock.elapsedRealtime()<go) {
                int n=(int)((go-SystemClock.elapsedRealtime()+999)/1000);
                if(n!=countdown){countdown=n;main.post(this::update);}
                SystemClock.sleep(40);
            }
            countdown=0;
            if(benchmark&&benchmarkRun!=null&&benchmarkRun.cancelled)requestStop("Device test cancelled");
            if(!stopping){
                screen=new Profiles.Screen(this);screenForRate=screen;
                watchHeat();
                select(screen);
            }
            if(benchmark&&benchmarkRun!=null&&benchmarkRun.cancelled)requestStop("Device test cancelled");
            if(!stopping){
                writer=new Writer(this,settings.audio!=0,benchmark);writer.dropNonKey=settings.mode==Profiles.SMOOTH;writer.frameRate=choice.rate;writer.orientation=choice.rotated?90:0;writer.start();
                pacing=new Policy.Pacing(choice.rate);liveRate=new Policy.LiveRate(choice.rate,screen.maxHz);
                details=choice.description()+(choice.preferred>=0?" · Tested":choice.configured>=0?" · Learned setup":choice.probe?" · Direct probe":"");
                if(choice.edge()<requestedEdge*.98 || choice.rate<requestedRate)details+=" · Adjusted target";
                
                if(!choice.hardware)warning="Software encoding. Performance may be limited.";
                int density=Math.max(72,(int)Math.round(screen.dpi*Math.min(choice.w/(double)screen.width,choice.h/(double)screen.height)));
                if(benchmark&&(benchmarkRun==null||benchmarkRun.cancelled))throw new IOException("Device test cancelled.");
                display=projection.createVirtualDisplay("1MB Recorder",choice.w,choice.h,density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,captureSurface,null,main);
                if(display==null)throw new IOException("Could not attach the screen.");
                observeVirtualRefresh();
                began=System.nanoTime();running=true;if(benchmark&&benchmarkRun!=null)benchmarkRun.phase(DeviceBenchmark.CAPTURE);main.post(this::update);
                if(settings.audio!=0) {
                    audio=new AudioWorker(this,projection,writer,settings.audio,settings.mode==Profiles.SMOOTH);audio.start();
                }
                drainVideo();
            }
        }catch(Exception e) {
            android.util.Log.e("Studio","Capture",e);
            error=e instanceof IOException && e.getMessage()!=null?e.getMessage():
                e instanceof MediaCodec.CodecException?"Encoder error: "+((MediaCodec.CodecException)e).getDiagnosticInfo():
                "Capture interrupted: "+e.getClass().getSimpleName()+(e.getMessage()==null?"":" · "+e.getMessage());
        } finally {
            requestStop(error.isEmpty()?"Capture ended":error);running=false;
            stopHeat();
            if(audio!=null)audio.done=true;
            if(display!=null)try{display.release();}catch(Exception ignored){}
            releaseEncoder();
            if(audio!=null){
                try{audio.join(2000);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
                if(audio.isAlive()){
                    audio.interrupt();
                    if(error.isEmpty())error="Audio did not finish in time. Check the end of the clip.";
                }
            }
            closeProjection();
            boolean clean=Policy.cleanUserStop(stopReason,videoEnded,eosSignalled,error);
            cleanEnd=clean;
            if(writer!=null){
                if(!writer.finishWithin(clean?activeUs():0,8000))
                    error=benchmark?"Test writer did not finish in time.":"Storage is slow. Check Movies later for the finished video.";
                else if(!writer.error.isEmpty()&&!error.contains(writer.error))
                    error=error.isEmpty()?writer.error:error+" · "+writer.error;
                if(!error.isEmpty())cleanEnd=false;
            }
            if(error.isEmpty() && !clean && !"User stopped".equals(stopReason))error=stopReason;
            if(benchmark){completeBenchmark(screen,clean&&error.isEmpty(),error);main.post(()->finish("Device performance test finished"));return;}
            String summary=error.isEmpty()?"Recording cancelled":error;
            if(writer!=null && !writer.isAlive() && writer.saved){
                boolean heavy=pacing.overloaded || writer.overloaded || sustainedPressure;
                double realCadence=Policy.liveCadence(choice.rate,encodedCadence.peak,pacing.fps(),pacing.intervals,
                        activeUs(),clean&&error.isEmpty()&&writer.videoFormat!=null&&choice.matches(writer.videoFormat)&&pacing.outOfOrder==0,heavy);
                if(settings.mode!=Profiles.SMOOTH)Profiles.rememberLiveCadence(this,screen,settings,choice,realCadence);
                describeCapture(clean&&error.isEmpty(),heavy);
                if(settings.mode!=Profiles.SMOOTH)
                    Profiles.learnImpact(this,screen,settings,choice,clean&&error.isEmpty(),heavy,sourceCadence.peak,encodedCadence.peak,pacing.fps(),writer.videoCount,pacing.gaps,activeUs());
                if(settings.mode==Profiles.SMOOTH&&choice.hardware&&Policy.smoothMotionEvidence(choice.rate,minRefresh,
                        encodedCadence.peak,pacing.fps(),pacing.intervals,pacing.totalUs,
                        clean&&error.isEmpty()&&writer.videoFormat!=null&&choice.matches(writer.videoFormat)&&
                        pacing.outOfOrder==0&&segment==0,heavy)){
                    double stability=Policy.smoothStability(pacing.fps(),pacing.distribution.percentile(95),pacing.distribution.percentile(99));
                    Profiles.rememberSmoothMotion(this,screen,settings,choice,pacing.fps(),stability);
                    captureAssessment=String.format(Locale.US,"Smooth profile evidence: %.1f actual interval fps, %.2f cadence stability. Temporary exact-profile ranking only; not game FPS.",pacing.fps(),stability);
                }
                boolean uneven=settings.mode==Profiles.SMOOTH && minRefresh>=choice.rate*.90 && (liveRate==null||liveRate.changes==0) && pacing.uneven();
                if(uneven && clean && error.isEmpty()){
                    int steady=Policy.steadyDivisorRate(screen.maxHz,pacing.fps(),choice.rate);
                    if(steady>=30)Profiles.prefs(this).edit()
                        .putInt(screen.key(settings)+".smoothCap",steady)
                        .putLong(screen.key(settings)+".pressureAt",System.currentTimeMillis()).apply();
                }
                String note=warning;
                if(!error.isEmpty())note=error;
                else if(audio!=null && !audio.warning.isEmpty())note=audio.warning;
                else if(heavy && choice.hardware)note="High load detected. Auto or Smooth may use a lighter target next time.";
                else if(uneven)note="Uneven high-refresh cadence; actual capture timing recorded for adaptive selection.";
                String key=screen.key(settings);
                SharedPreferences prefs=Profiles.prefs(this);
                boolean adequateInput=activeUs()>=8000000L && bridgeArrivals>0 &&
                    bridgeArrivals*1000000.0/Math.max(1,activeUs())>=choice.rate*.85;
                boolean cadencePoor=pacing.intervals>=120 && pacing.totalUs>=8000000L &&
                    pacing.fps()<choice.rate*.90;
                double factor=Policy.updateLearning(choice.liveFactor,error.isEmpty()&&pacing.sustained(),heavy,adequateInput,cadencePoor);
                if(clean&&error.isEmpty()&&activeUs()>=10000000L&&settings.mode!=Profiles.CUSTOM&&factor!=choice.liveFactor){
                    String real=Profiles.realKey(screen,settings,choice);
                    prefs.edit().putFloat(real+".factor",(float)factor).putLong(real+".factorAt",System.currentTimeMillis()).apply();
                }
                if(factor<.85 && choice.pinned)prefs.edit().remove(Profiles.smartKey(screen,settings)+".id")
                    .remove(Profiles.smartKey(screen,settings)+".desc").apply();
                if(error.isEmpty() && choice.hardware && pacing.sustained() && writer.videoFormat!=null && choice.matches(writer.videoFormat))
                    prefs.edit().putInt(choice.id(screen),formatVariant).apply();
                if(heavy && clean && error.isEmpty() && activeUs()>=10000000L && settings.mode!=Profiles.CUSTOM) {
                    SharedPreferences.Editor edit=prefs.edit().putBoolean(key,true).putLong(key+".pressureAt",System.currentTimeMillis()).remove(key+".fps").remove(key+".trial");
                    if(settings.mode==Profiles.SMOOTH && choice.hardware && activeUs()>=10000000L) {
                        int lower=Policy.lowerRate(screen.maxHz,choice.rate);
                        edit.putInt(key+".smoothCap",Math.max(Math.min(30,screen.maxHz),lower)).remove(key+".smoothStable");
                    }
                    edit.apply();
                } else if(error.isEmpty() && pacing.sustained() && choice.hardware &&
                        (settings.audio==0 || writer.audioCount>0) && Math.min(choice.w,choice.h)>=700) {
                    SharedPreferences.Editor edit=prefs.edit().putBoolean(key,false);
                    if(settings.mode==Profiles.SMOOTH && prefs.getInt(key+".smoothCap",0)>0) {
                        int stable=prefs.getInt(key+".smoothStable",0)+1;
                        if(stable>=2)edit.remove(key+".smoothCap").remove(key+".smoothStable");
                        else edit.putInt(key+".smoothStable",stable);
                    }
                    if(choice.rate>60 && settings.mode==Profiles.SMOOTH) {
                        String trial=choice.name+"."+choice.w+"."+choice.h+"."+choice.rate;
                        if(trial.equals(prefs.getString(key+".trial","")))edit.putInt(key+".fps",choice.rate);
                        edit.putString(key+".trial",trial);
                    }
                    edit.apply();
                } else if(error.isEmpty() && settings.mode==Profiles.AUTO &&
                        pacing.sustained() && choice.hardware && choice.rate<=60) {
                    prefs.edit().putBoolean(key,false).apply();
                }
                String fps=String.format(Locale.US,"%.1f",writer.videoCount*1000000.0/Math.max(1,clipUs()));
                summary=(clean&&error.isEmpty()?"Saved  ·  ":"Saved partial clip  ·  ")+time(clipUs()/1000000)+"  ·  "+Math.min(actualWidth,actualHeight)+"p  ·  "+fps+" encoded fps"+"\n"+(choice.rotated?"GPU rotation":choice.hardware?"Direct surface":"Software")+"  ·  "+(choice.hevc()?"HEVC":"H.264")+"  ·  "+choice.rate+" fps target";
                if(!note.isEmpty())summary+="\n"+note;
                if(!captureAssessment.isEmpty())summary+="\n"+captureAssessment;
                if(writer.droppedNonKey>0)summary+="\n"+writer.droppedNonKey+" non-key frame(s) dropped under writer pressure (counted, not hidden).";
                if(settings.audio!=0 && writer.audioCount==0 && !note.contains("Video only"))
                    summary+="\nAudio unavailable. Video only.";
                String report=buildReport(screen,summary);
                Profiles.prefs(this).edit().putString("report",report).putString("lastName",writer.store.name)
                    .putString("savedReport",report).putString("savedName",writer.store.name).apply();
            }
            if(!error.isEmpty() && (writer==null || !writer.saved)) {
                String failed=error+"\nStop reason: "+stopReason+"\n\nREQUEST\n"+Profiles.MODES[settings.mode]+" · "+requestedEdge+"p · "+requestedRate+
                    " fps\nScreen "+(screen==null?"unknown":screen.width+" × "+screen.height)+
                    "\n\nENCODER CAPABILITIES\n"+capabilityReport+
                    (setupTrace.length()==0?"":"\n\nFAILED CONFIGURATION ATTEMPTS"+setupTrace);
                Profiles.prefs(this).edit().putString("report",failed).apply();
            }
            final String result=summary;
            main.post(()->finish(result));
        }
    }
    private void completeBenchmark(Profiles.Screen screen,boolean clean,String error){
        DeviceBenchmark.Run run=benchmarkRun;
        if(run==null)return;
        Policy.RenderStats baseline=run.baseline,captured=run.capture;
        double baseFps=baseline.fps(),uiFps=captured.fps(),retention=Policy.renderRetention(baseFps,uiFps);
        double jankDelta=Math.max(0,captured.jank()-baseline.jank());
        boolean file=writer!=null&&!writer.isAlive()&&writer.saved&&choice!=null;
        double encoded=file?writer.videoCount*1000000./Math.max(1,clipUs()):0;
        boolean valid=clean&&!run.cancelled&&file&&baseline.valid()&&captured.valid()&&
                writer.videoFormat!=null&&choice.matches(writer.videoFormat)&&activeUs()>=7500000L;
        String out=String.format(Locale.US,"DEVICE PERFORMANCE CHECK · %s\n\nBaseline UI %.1f fps | capture UI %.1f fps\nUI retention %.0f%%\nBaseline / capture slow frames %.1f%% / %.1f%%\nFrame time p95 %.1f / %.1f ms\nFrame metrics reports missed %d / %d",
                Profiles.MODES[run.mode],baseFps,uiFps,retention*100,baseline.jank()*100,captured.jank()*100,
                baseline.p95(),captured.p95(),baseline.missing(),captured.missing());
        if(file)out+="\n\nCAPTURE\n"+choice.description()+String.format(Locale.US,"\n%.1f measured encoded fps · %.2f MB test clip\n%s",
                encoded,writer.store.testBytes/1000000.,writer.store.testMetadata)+bridgeReport;
        if(valid)out+="\n\n"+Profiles.rememberBenchmark(this,screen,settings,choice,encoded,retention,jankDelta);
        else out+="\n\nTest not sufficiently verified; no adaptation saved."+(!error.isEmpty()?"\n"+error:"");
        out+="\n\nTemporary test clip is not published. This is the app's foreground animation workload, not a guarantee for a particular game.";
        Profiles.prefs(this).edit().putString("performanceReport",out).apply();run.finish(out);
    }
    private long clipUs(){
        if(cleanEnd)return activeUs();
        return Math.max(writer.lastVideo+1000000L/choice.rate,writer.lastAudio+21333);
    }
    private String buildReport(Profiles.Screen screen,String summary){
        double measured=writer.videoBytes*8.0/Math.max(1,clipUs());
        return summary+"\nStop reason: "+stopReason+"\nEncoder EOS: "+(videoEnded?(eosSignalled?"after stop request":"unexpected"):"not received")+"\n\nREQUEST\n"+Profiles.MODES[settings.mode]+"  ·  "+requestedEdge+"p  ·  "+requestedRate+" fps"+
            "\nScreen "+screen.width+" × "+screen.height+"  ·  "+screen.hz+" Hz active / "+screen.maxHz+" Hz maximum"+
            "\nObserved display "+minRefresh+"–"+maxRefresh+" Hz"+
            (virtualMax>0?"\nReported virtual display mode (nominal) "+virtualMin+"–"+virtualMax+" Hz":"\nVirtual display rate unavailable")+
            "\n\nENCODER\n"+details+"\n"+choice.name+
            "\n"+attemptCount+" setup attempt(s) · "+cooldownSkipped+" failed choices skipped"+(formatVariant==2?"  ·  Basic options":formatVariant==1?"  ·  Compatible options":"  ·  Enhanced options")+
            (actualFormat.isEmpty()?"":"\n"+actualFormat)+
            String.format(Locale.US,"\n%.1f Mbps initial  ·  %.1f last request\n",
                    choice.bits/1e6,bitrateRequest/1e6)+
            "Bitrate cadence budget "+bitrateRate+" fps · "+bitrateChanges+" bitrate changes · overshoot trim "+budget.discount+"%\n"+
            (measured<1 ? String.format(Locale.US,"%.0f kbps measured video",measured*1000) :
                    String.format(Locale.US,"%.1f Mbps measured video",measured))+
            bridgeReport+String.format(Locale.US,"\nBest 3-second window: source %s · encoded %.1f fps · full-clip average %.1f encoded fps",choice.rotated?String.format(Locale.US,"%.1f fps",sourceCadence.peak):"not independently measured",encodedCadence.peak,writer.videoCount*1000000.0/Math.max(1,clipUs()))+"\n"+writer.store.inspectSaved()+"\n\nENCODER CAPABILITIES\n"+capabilityReport+(setupTrace.length()==0?"":"\nFailed attempts:"+setupTrace)+
            "\n\nFRAME TIMING\n"+writer.videoCount+" video samples  ·  "+pacing.gaps+" long gaps  ·  "+writer.droppedNonKey+" dropped non-key frames"+
            String.format(Locale.US,"\nSample interval FPS %.1f (excludes idle tails)",pacing.fps())+
            String.format(Locale.US,"\nGap p95 / p99   %.1f / %.1f ms",pacing.distribution.percentile(95),
                    pacing.distribution.percentile(99))+
            "\n"+pacing.worstUs/1000+" ms longest gap  ·  "+pacing.peakDelay/1000+" ms peak extra delay"+
            "\n"+resumeSkips+" skipped while waiting for sync"+(duplicatePtsNudges>0?"\n"+duplicatePtsNudges+" genuine codec samples needed duplicate-PTS compatibility nudge":"")+
            "\n"+pacing.outOfOrder+" non-increasing source timestamps"+(pacing.outOfOrder>0?" · encoder-order timing; gaps are not presentation-order metrics":"")+
            "\n\nAUDIO\n"+Profiles.SOUNDS[settings.audio]+"  ·  "+writer.audioCount+" AAC samples"+
            (audio==null?"":"\n"+audio.missed+" missed blocks  ·  "+audio.clock.corrections+" timing corrections"+
                (audio.signal?"":"\nNo non-zero audio detected")+
                (audio.warning.isEmpty()?"":"\n"+audio.warning))+
            "\n\nSTORAGE & HEAT\n"+writer.highWater+" packets peak  ·  "+writer.peakBytes/1024+" KiB peak"+
            String.format(Locale.US,"\nWrite p95 / p99   %.1f / %.1f ms\n%.1f ms slowest write",
                    writer.writes.percentile(95),writer.writes.percentile(99),writer.writes.max/1000.0)+
            (listener==null?"\nThermal status unavailable":"\nPeak thermal status "+heatPeak+"  ·  "+heatChanges+" changes")+
            "\nPeak pressure level "+lastThermalStep+"/3"+(sustainedPressure?" · sustained":"")+
            (liveRate==null||!choice.rotated?"":"\nLive GPU target min "+liveRate.min+" fps · "+liveRate.changes+" rate changes")+
            (framingChanged?"\nScreen shape changed during capture.":"")+
            "\n\nGaps over 1.5 frame intervals count as long. Percentiles are estimates capped at 10 seconds. "+
            "Static scenes may produce very few frames. Encoded timing cannot measure unique motion or game FPS.";
    }
    private void observeVirtualRefresh(){
        try{
            if(display!=null){
                int hz=Math.round(display.getDisplay().getRefreshRate());
                if(hz>0){virtualMin=Math.min(virtualMin,hz);virtualMax=Math.max(virtualMax,hz);}
            }
        }catch(RuntimeException ignored){}
    }
    private void describeCapture(boolean clean,boolean heavy){
        if(settings.mode!=Profiles.SMOOTH||!choice.hardware||!clean||heavy||pacing.outOfOrder>0)return;
        Policy.CaptureCadence evidence=choice.rotated?sourceCadence:encodedCadence;
        double cap=evidence.constrained(choice.rate);
        if(choice.rotated&&encodedCadence.peak<sourceCadence.peak*.90)cap=0;
        if(cap>0){double fullAvg=writer.videoCount*1000000.0/Math.max(1,clipUs());
            captureAssessment="Best 3-second window approx "+Math.round(cap)+" fps; full-clip average "+
            String.format(Locale.US,"%.1f",fullAvg)+" encoded fps. Best window is not full-clip sustained FPS or a device-wide ceiling.";}
    }
    private void heatAndPressure(long now) {
        boolean delayed=pacing.highSince!=0 && System.nanoTime()/1000-pacing.highSince>=2000000;
        int level=Policy.pressure(thermal,delayed,writer.active,writer.bytesInUse,writer.oldestMs(),settings.mode==Profiles.SMOOTH);
        lastThermalStep=Math.max(lastThermalStep,level);
        if(level>=2) {
            if(pressureSince==0)pressureSince=now;
            if(now-pressureSince>=2000)sustainedPressure=true;
        }else pressureSince=0;
        if(bridge!=null && settings.mode!=Profiles.CUSTOM && liveRate!=null){
            int prior=liveRate.current;
            int limit=liveRate.update(now,level);
            if(limit!=prior){
                bridge.setTargetRate(limit);
                warning="Dynamic GPU pacing: "+limit+" fps target";
                main.post(this::update);
            }
        }
        if(level>appliedStep){appliedStep=level;coolSince=0;}
        else if(level<appliedStep){
            if(coolSince==0)coolSince=now;
            if(now-coolSince>=12000){appliedStep=level;coolSince=0;}
        }else coolSince=0;
        if(settings.mode==Profiles.CUSTOM && settings.mbps>0){
            if(level!=0)warning="High load; Custom bitrate locked.";
            else if(warning.startsWith("High load"))warning="";
            return;
        }
        if(settings.mode==Profiles.QUALITY){
            bitrateRate=Policy.qualityBitrateCadence(choice.rate,bitrateRate,encodedCadence,
                level==0&&!writer.overloaded&&!pacing.overloaded&&pacing.outOfOrder==0&&choice.qualityRatio>=.95);
        }else bitrateRate=Policy.bitrateCadence(choice.rate,bitrateRate,encodedCadence);
        int base=Policy.bitrate(choice.w,choice.h,bitrateRate,choice.hevc(),
                settings.mode==Profiles.QUALITY||settings.mode==Profiles.CUSTOM,
                settings.mode==Profiles.SMOOTH);
        base=Math.max(choice.minBits,Math.min(choice.maxBits,base));
        if(settings.mode==Profiles.AUTO||settings.mode==Profiles.SMOOTH)
            base=Math.max(choice.minBits,budget.adjust(activeUs(),writer.videoBytes,base,
                    appliedStep==0&&writer.oldestMs()<150&&encodedCadence.streak>=3&&choice.qualityRatio>=.95&&pacing.outOfOrder==0));
        int bits=Policy.modePressureBitrate(base,choice.minBits,appliedStep,settings.mode==Profiles.QUALITY,false);
        if(Math.abs((long)bits-bitrateRequest)<Math.max(100000,bitrateRequest/(settings.mode==Profiles.QUALITY?20:12)))return;
        if(bitrateFailures>=3||bitrateLastChange!=0&&now-bitrateLastChange<1200)return;
        bitrateLastChange=now;
        Bundle params=new Bundle();
        params.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE,bits);
        try{
            codec.setParameters(params);bitrateRequest=bits;bitrateChanges++;bitrateFailures=0;
            if(appliedStep>0 && bits<base)warning=thermal>=3?"Device hot. Lower bitrate requested.":"High load. Lower bitrate requested.";
            else if(warning.startsWith("High load")||warning.startsWith("Device hot")||warning.startsWith("Encoder could not"))warning="";
        }catch(RuntimeException ignored){bitrateFailures++;warning="Encoder could not change bitrate.";}
    }
    private void drainVideo() throws IOException {
        // Avoid competing with foreground rendering via a boosted drain thread.
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        Policy.Timeline timeline=new Policy.Timeline();
        boolean eos=false,waiting=true,detached=false,acceptedFrame=false;
        long until=0,hardStop=0,lastKeyRequest=0,window=SystemClock.elapsedRealtime(),tick=window;
        long waitSince=window,bridgeStopSince=0,transientSince=0,sourceAtWindow=0;
        int seen=0,frames=0,unsynced=0;
        String previous="";
        while(true) {
            long now=SystemClock.elapsedRealtime();
            if(benchmark&&!stopping){
                if(benchmarkRun==null||benchmarkRun.cancelled)requestStop("Device test cancelled");
                else if(activeUs()>=8000000L)requestStop("Benchmark complete");
            }
            if(!writer.error.isEmpty())throw new IOException(writer.error);
            if(bridge!=null && !bridge.error.isEmpty())throw new IOException(bridge.error);
            if(bridge!=null && !bridge.isAlive() && !stopping)throw new IOException("GPU adapter stopped unexpectedly.");
            if(stopping && !eos){
                if(audio!=null)audio.done=true;
                if(display!=null){display.release();display=null;}
                // Drain codec while a final GPU swap returns; don't join a
                // blocked producer before consuming its encoded output.
                if(bridge!=null && bridge.isAlive()){
                    if(bridgeStopSince==0){bridgeStopSince=now;bridge.requestFinish();}
                    if(now-bridgeStopSince>2500)throw new IOException("GPU adapter stop timed out. Saved footage may be partial.");
                }else{
                    codec.signalEndOfInputStream();eos=true;eosSignalled=true;
                    now=SystemClock.elapsedRealtime();until=now+2000;hardStop=now+6000;
                }
            }
            if(eos && now>=until)
                throw new IOException("Encoder stalled. Some footage at the end may be missing.");
            // Stop compositing into the encoder while paused. Keep the same projection and display.
            if(!stopping && !eos && paused && !detached){
                try{display.setSurface(null);detached=true;}catch(RuntimeException ignored){}
            }
            if(!stopping && !eos && !paused && seen!=segment) {
                seen=segment;waiting=true;unsynced=0;lastKeyRequest=0;waitSince=now;pressureSince=0;
                pacing.resetSegment();frames=0;window=now;sourceAtWindow=bridge==null?0:bridge.arrivals;sourceCadence.add(0);encodedCadence.add(0);
            }
            if(waiting && !paused && !eos && !stopping) {
                if(Policy.syncExpired(!acceptedFrame,now-waitSince))throw new IOException("Encoder produced no initial sync frame after 15 seconds.");
                if(lastKeyRequest==0 || now-lastKeyRequest>=600){
                    Bundle b=new Bundle();b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME,0);
                    try{codec.setParameters(b);}catch(RuntimeException ignored){}
                    lastKeyRequest=now;
                }
            }
            if(!paused && detached && !eos && !stopping){display.setSurface(captureSurface);detached=false;}
            if(now-tick>=(settings.mode==Profiles.SMOOTH?300:150) && !eos && !paused && !stopping){
                tick=now;heatAndPressure(now);
                if(audio!=null && warning.isEmpty()) {
                    if(!audio.warning.isEmpty())warning=audio.warning;
                    else if(writer.videoOnly)warning="Audio did not start. Video only.";
                }
                if(!previous.equals(warning)){previous=warning;main.post(this::update);}
            }
            if(now-window>=1000){
                try{if(!paused && screenForRate!=null){int hz=Math.round(screenForRate.panel.getRefreshRate());
                    if(hz>0){minRefresh=Math.min(minRefresh,hz);maxRefresh=Math.max(maxRefresh,hz);}}}catch(RuntimeException ignored){}
                long span=now-window;
                long arrived=bridge==null?0:bridge.arrivals;
                if(!paused&&!stopping&&span<=2500){encodedCadence.add(frames*1000.0/span);if(bridge!=null)sourceCadence.add((arrived-sourceAtWindow)*1000.0/span);}
                else{encodedCadence.add(0);sourceCadence.add(0);}
                sourceAtWindow=arrived;observeVirtualRefresh();
                liveFps=paused?0:(int)Math.round(frames*1000.0/span);frames=0;window=now;
            }
            int index;
            try{
                index=codec.dequeueOutputBuffer(info,paused?50000:20000);
                transientSince=0;
            }catch(MediaCodec.CodecException e){
                if(!e.isTransient())throw e;
                if(transientSince==0)transientSince=now;
                if(now-transientSince>=1500)throw e;
                SystemClock.sleep(25);continue;
            }
            if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                MediaFormat output=codec.getOutputFormat();
                String mismatch=settings.mode==Profiles.CUSTOM?choice.mismatch(output):"";
                if(!mismatch.isEmpty()){
                    choice.fail(this,screenForRate,formatVariant,new IOException("Output size mismatch"));
                    throw new IOException(mismatch+". Custom settings unchanged.");
                }
                if(choice.matches(output))choice.configured(this,screenForRate,formatVariant);
                else choice.fail(this,screenForRate,formatVariant,new IOException("Encoder changed chosen output size"));
                try{int[] visible=choice.visibleSize(output);actualWidth=visible[0];actualHeight=visible[1];}
                catch(RuntimeException ignored){}
                writer.videoFormat=output;
                StringBuilder actual=new StringBuilder("Output");
                try{if(output.containsKey(MediaFormat.KEY_WIDTH) && output.containsKey(MediaFormat.KEY_HEIGHT))
                    actual.append(" ").append(output.getInteger(MediaFormat.KEY_WIDTH)).append(" × ").append(output.getInteger(MediaFormat.KEY_HEIGHT));
                if(output.containsKey(MediaFormat.KEY_PROFILE))actual.append(" · profile ").append(output.getInteger(MediaFormat.KEY_PROFILE));
                    if(settings.mode==Profiles.CUSTOM){
                        actual.append(output.containsKey(MediaFormat.KEY_FRAME_RATE)?" · target rate reported":" · target rate metadata unavailable");
                        if(settings.mbps>0)actual.append(output.containsKey(MediaFormat.KEY_BIT_RATE)?" · target bitrate reported":" · target bitrate metadata unavailable");
                    }
                }catch(RuntimeException ignored){}
                if(choice.rotated)actual.append(" coded · portrait playback ").append(actualWidth).append(" × ").append(actualHeight).append(" (90°)");
                else actual.append(" · visible ").append(actualWidth).append(" × ").append(actualHeight);
                actualFormat=actual.toString();continue;
            }
            if(index<0)continue;
            boolean end=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
            try {
                if(info.size>0 && (info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0 && !paused && seen==segment){
                    boolean key=(info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0;
                    long dequeued=System.nanoTime()/1000;
                    if(waiting && (!key || Policy.Timeline.stale(info.presentationTimeUs,resumedUs,dequeued)))
                    {
                        resumeSkips++;
                        if(acceptedFrame&&++unsynced>=choice.rate*4&&now-waitSince>=8000)
                            throw new IOException("Encoder did not return a sync frame after resume. Saved footage may be partial.");
                    }
                    else {
                        long pts=timeline.mapOutput(info.presentationTimeUs,waiting?activeUs():0,dequeued,waiting,Build.VERSION.SDK_INT>=25);
                        if(pts<0)throw new IOException("Encoder returned unsupported or stale presentation timestamps. Saved footage may be partial.");
                        duplicatePtsNudges=timeline.duplicateNudges;
                        waiting=false;acceptedFrame=true;
                        writer.put(false,codec.getOutputBuffer(index),info,pts);
                        pacing.add(info.presentationTimeUs,dequeued);frames++;
                    }
                }
            } finally {codec.releaseOutputBuffer(index,false);}
            if(end){videoEnded=true;if(!eos)throw new IOException("Encoder ended unexpectedly before a stop request.");break;}
            // A slow encoder may still be delivering real frames after stop.
            if(eos && info.size>0)until=Math.min(hardStop,SystemClock.elapsedRealtime()+2000);
        }
    }
}
