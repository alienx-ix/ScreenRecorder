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
    private static final LateSave241 lateSave=new LateSave241();
    static boolean savingLate(){return lateSave.active();}
    private boolean lateSavePending;
    final Handler main=new Handler(Looper.getMainLooper());
    volatile boolean stopping, paused, running;
    volatile int countdown,segment,thermal;
    volatile boolean lightOnce;
    private int heatAtGrant=-1,heatAtCheck=-1;
    private String startStage="Service start";
    private String heatDetails(){
        return "\n\nSTART CHECK\nLevel 4 approval "+(criticalOnce?"yes · 30 fps":"no")+"\nStage "+startStage+" · Lighter setup "+(lightOnce?"approved":"off")+
            "\nAndroid thermal status at permission "+Policy.heatName231(heatAtGrant)+
            " · Last check "+Policy.heatName231(heatAtCheck)+" · Peak "+Policy.heatName231(heatPeak)+
            "\nMonitoring "+(listener!=null?"listener + polling":"polling")
            +(peakForecast>=0?String.format(Locale.US," · Peak 10 s thermal forecast %.2f",peakForecast):"");
    }
    private final Policy.Forecast forecast=new Policy.Forecast();
    private volatile boolean warming;
    private volatile float peakForecast=-1;
    private final Runnable sampleForecast=new Runnable(){
        public void run(){
            if(Build.VERSION.SDK_INT<30||stopping||!running||current!=RecorderService.this)return;
            if(!paused)try{
                float value=getSystemService(PowerManager.class).getThermalHeadroom(10);
                warming=forecast.sample(value);peakForecast=forecast.peak;
                if(warming)Policy.forecastAt=System.currentTimeMillis();
                if(peakForecast<0)return;
            }catch(RuntimeException unavailable){warming=false;return;}
            main.postDelayed(this,12000);
        }
    };
    private boolean orientationRetry;
    private int savedMode;
    private long nextHeatRead;
    private volatile boolean thermalTrip;
    private volatile boolean controlledHeatStop;
    private boolean criticalOnce;
    private String heatStopReason(){
        return heatPeak>=5?"Emergency heat. Recording stopped.":"Critical heat. Recording stopped. Tap Record to review 30 fps.";
    }
    volatile long began,pausedAt,pausedTotal,ended;
    volatile String outputNotice="";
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
    long swapWindowDrawn,swapWindowSlow,swapWindowMissed,swapWindowAt;
    boolean swapPressure;
    int swapPressureWindows;
    Policy.LiveRate liveRate;
    long bridgeArrivals;
    final Policy.Motion motion=new Policy.Motion();
    final Policy.CaptureCadence sourceCadence=new Policy.CaptureCadence(),encodedCadence=new Policy.CaptureCadence();
    int virtualMin=999,virtualMax;
    String captureAssessment="";
    int cooldownSkipped;
    Writer writer;
    volatile AudioWorker audio;
    Object listener;
    Profiles.Choice choice;
    Policy.Pacing pacing;
    int resumeSkips;
    long duplicatePtsNudges;
    int lastThermalStep,attemptCount,requestedRate,requestedEdge,bitrateRequest,bitrateRate,bitrateChanges;
    double negotiatedRate944;

    long bitrateLastChange;
    int lastSmoothPressure;
    int bitrateFailures;
    final Policy.Budget budget=new Policy.Budget();
    volatile int heatPeak,heatChanges;
    volatile long resumedUs;
    volatile boolean framingChanged;
    boolean videoEnded,eosSignalled,cleanEnd;
    long captureBoundaryUs;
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
            controlledHeatStop=reason.startsWith("Emergency heat.")||reason.startsWith("Critical heat.")||reason.equals("Temperature monitoring unavailable");
            ended=paused?pausedAt:System.nanoTime();stopReason=reason;stopping=true;notifyAll();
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
        paused=value;liveFps=0;notifyAll();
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
                .setContentText(paused?time(activeUs()/1000000):warning.isEmpty()?(outputNotice.isEmpty()?details:outputNotice):warning)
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
        savedMode=settings.mode;heatAtGrant=intent.getIntExtra("heatAtGrant231",-1);
        lightOnce=!benchmark&&intent.getBooleanExtra("lightOnce227",false);
        criticalOnce=lightOnce&&intent.getBooleanExtra("critical232",false);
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
            if(savingLate())throw new IOException("Previous video is still saving. Wait for it to finish.");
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
        Writer late=lateSavePending?writer:null;
        boolean watch=late!=null&&lateSave.hold(late);
        if(!savingLate())Profiles.prefs(this).edit().putBoolean("captureInProgress",false).apply();
        message=benchmark?"":result;current=null;Recovery.resumeScan();finished++;
        if(watch)watchLateSave(late);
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
    // A slow writer owns its destination until it actually exits. Do not
    // interrupt it, close its descriptor, or start another recording/codec
    // test while finalization is still pending.
    private void watchLateSave(Writer late){
        Context app=getApplicationContext();
        final boolean test=benchmark;
        new Thread(()->{
            try{late.join();}
            catch(InterruptedException interrupted){
                // Preserve ownership and wait until the writer exits.
                boolean done=false;
                while(!done)try{late.join();done=true;}catch(InterruptedException again){}
                Thread.currentThread().interrupt();
            }
            String saved=late.saved&&!test?
                ((late.error.isEmpty()&&videoEnded&&eosSignalled&&"User stopped".equals(stopReason))?"Saved  ·  ":"Saved partial clip  ·  ")+
                late.store.name+"\nStorage finished saving after recording stopped."+
                (late.error.isEmpty()?"":"\n"+late.error):null;
            main.post(()->{
                if(!lateSave.release(late))return;
                Profiles.prefs(app).edit().putBoolean("captureInProgress",false).apply();
                if(!test&&saved!=null){
                    message=saved;
                    Profiles.prefs(app).edit().putString("report",saved)
                        .putString("savedReport",saved).putString("savedName",late.store.name)
                        .putString("lastName",late.store.name).apply();
                    try{getSystemService(NotificationManager.class).cancel(ISSUE_ID);}catch(RuntimeException ignored){}
                }else if(!test)message=late.error.isEmpty()?"Previous video could not be finalized. Check Recordings.":late.error;
                finished++;Recovery.resumeScan();
            });
        },"Recording finalization monitor").start();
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
                if(status>=5)Policy.emergencyGate.ready(status,SystemClock.elapsedRealtime());
                if(status!=thermal)heatChanges++;
                thermal=status;heatPeak=Math.max(heatPeak,status);
                if(Policy.stop232(status,criticalOnce)){
                    thermalTrip=true;
                    if(running)requestStop(heatStopReason());
                }
            };
            thermal=heatPeak=pm.getCurrentThermalStatus();
            pm.addThermalStatusListener(l);listener=l;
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
                ((settings.mode==Profiles.AUTO||settings.mode==Profiles.MAX)?"\nSource-paced GPU admission: "+retiring.admissionSkipped+" excess frames not submitted.":"")+
                "\nGPU swaps >20 ms "+retiring.slowSwap+" · relative deadline misses "+retiring.deadlineMisses+" · max "+retiring.maxSwapUs/1000+" ms"+
                String.format(Locale.US,"\nGPU callback gap p95/p99 %.1f/%.1f ms · swap p95/p99 %.1f/%.1f ms",
                retiring.callbackGaps.percentile(95),retiring.callbackGaps.percentile(99),
                retiring.swaps.percentile(95),retiring.swaps.percentile(99));
            bridge=null;
        }
    }
    private void checkStartHeat() throws IOException {
        int live=ReadyPlan.heat(this);
        heatAtCheck=live;
        if(live>=0)heatPeak=Math.max(heatPeak,live);
        int status=Math.max(thermal,live);
        if(status>=5)Policy.emergencyGate.ready(status,SystemClock.elapsedRealtime());
        if(status<5&&Policy.emergencyGate.pending())throw new IOException("Cooling check required. Tap Record again.");
        if(thermalTrip||Policy.stop232(status,criticalOnce))
            throw new IOException((Math.max(status,heatPeak)>=5?"Emergency heat during ":"Critical heat during ")+startStage+". Tap to recheck.");
        if(lightOnce&&live<0)throw new IOException("Android temperature reading unavailable. Tap Record to retry.");
        if(!Policy.startAllowed232(status,lightOnce,criticalOnce,benchmark))
            throw new IOException("Phone heated up. Tap Record again to review the lighter setup.");
    }
    private void select(Profiles.Screen screen) throws IOException {
        settings.load=ReadyPlan.load(this);
        checkStartHeat();
        if(settings.load==2&&!lightOnce)throw new IOException("Phone heated up. Review recording settings.");
        if(lightOnce){
            // Local copy only. Exact Custom selection enforces size and frame rate.
            settings=Profiles.lightCopy232(settings,screen,criticalOnce);
        }
        requestedRate=Profiles.requested(this,settings,screen);
        if(screen.maxHz<Policy.MIN_CAPTURE||(criticalOnce?requestedRate!=30:requestedRate<Policy.MIN_CAPTURE))
            throw new IOException("Recording requires a 60 fps target and at least a 60 Hz display.");
        if(settings.mode==Profiles.CUSTOM && settings.side>Math.min(screen.width,screen.height))
            throw new IOException("Custom "+settings.side+"p exceeds native screen dimensions.");
        if(settings.mode==Profiles.CUSTOM && requestedRate>screen.maxHz)
            throw new IOException("Custom "+requestedRate+" FPS exceeds the display maximum "+screen.maxHz+" Hz.");
        requestedEdge=Profiles.requestedSide(this,settings,screen);
        long start=SystemClock.elapsedRealtime();
        minRefresh=maxRefresh=screen.hz;
        Profiles.Plan plan=benchmark||settings.mode==Profiles.CUSTOM?null:ReadyPlan.take(this,settings,screen);
        boolean prepared=plan!=null;
        if(!prepared)plan=Profiles.list(this,settings,screen);
        capabilityReport=(prepared?"Background plan revalidated":"Fresh selection")+" · load tier "+settings.load+" · "+(lightOnce?"Reduced load approved for this session":Profiles.targetReason(this,settings,screen,plan))+"\n"+plan.diagnostics;
        
        if(lightOnce&&plan.candidates.isEmpty())throw new IOException("No compatible hardware setup for lighter recording. Tap for details.");
        if(plan.candidates.isEmpty() && settings.mode==Profiles.CUSTOM)
            throw new IOException("Custom settings unsupported ("+requestedEdge+"p / "+requestedRate+" FPS, selected encoder). Nothing changed.");
        if(settings.direct()&&settings.lock()>0&&plan.candidates.isEmpty())throw new IOException(settings.lock()+"p Direct unavailable. In Advanced, set the capture method to Automatic and codec to Auto.");
        if(settings.small()&&plan.candidates.isEmpty())throw new IOException("No 480p hardware route. In Advanced, set the capture method to Automatic and codec to Auto.");
        if(settings.mode==Profiles.AUTO && !settings.small() && plan.candidates.isEmpty())
            throw new IOException(settings.lock()>0?settings.lock()+"p unavailable. In Advanced, set the capture method to Automatic and codec to Auto.":"No compatible Auto hardware encoder available. In Advanced, set the capture method to Automatic and codec to Auto.");
        if(settings.direct()&&plan.candidates.isEmpty())
            throw new IOException("No compatible direct hardware encoder for "+Profiles.CODECS[settings.effectiveCodec()]+". In Advanced, set the capture method to Automatic and codec to Auto.");
        int nativeBasicRetries=0;
        String lightFailure="The hardware encoder could not start the lighter setup. Tap for details.";
        int directCount=0;
        if(lightOnce)for(Profiles.Choice q:plan.candidates)if(Policy.lightRoute232(q,criticalOnce))directCount++;
        if(lightOnce&&directCount==0)throw new IOException("No verified direct hardware encoder for the lighter setup. Tap for details.");
        for(Profiles.Choice p:plan.candidates){
            if(lightOnce&&!Policy.lightRoute232(p,criticalOnce))continue;
            if(!p.hardware||(!criticalOnce&&p.rate<Policy.MIN_CAPTURE))continue;
            if(!Policy.allowRoute(settings.mode==Profiles.AUTO,settings.direct(),p.hardware,p.rotated))continue;
            if(settings.mode==Profiles.AUTO && !Policy.autoSize941(settings.route,p.w,p.h,screen.width,screen.height,requestedEdge))continue;
            boolean nativeMax=settings.mode==Profiles.MAX&&settings.nativeFirst&&p.w==screen.width&&p.h==screen.height;
            if(nativeMax&&!Policy.trusted(p)&&SystemClock.elapsedRealtime()-start>4500)continue;
            if(settings.mode==Profiles.MAX&&thermal>=3&&!Policy.trusted(p)&&(nativeMax||p==plan.discovery)){
                if(setupTrace.length()<1000)setupTrace.append("\nSkipped unverified ").append(p.description()).append(" due to temperature.");
                continue;
            }
            boolean nativeBasic=Policy.nativeBasicRetry(settings.mode==Profiles.QUALITY,p,Math.min(screen.width,screen.height),nativeBasicRetries,SystemClock.elapsedRealtime()-start);
            int maxVariants=nativeMax&&!Policy.trusted(p)?1:p==plan.discovery||p==plan.detailTrial?1:settings.mode==Profiles.CUSTOM?3:p.probe&&p.preferred<0&&p.configured<0?(nativeBasic||p.compatibilityHint?2:1):2;
            if(lightOnce)maxVariants=directCount==1?2:1;
            int triedVariants=0;
            for(int attempt=0;attempt<3 && triedVariants<maxVariants;attempt++){
                if(lightOnce&&(attemptCount>=2||SystemClock.elapsedRealtime()-start>=3000))throw new IOException(lightFailure);
                checkStartHeat();
                int i=lightOnce?Policy.lightVariant231(p.preferred>=0?p.preferred:p.configured>=0?p.configured:p.setupVariant947,attempt):p.variant(attempt);
                if((p.blockedMask&(1<<i))!=0){cooldownSkipped++;continue;}
                if(nativeBasic&&triedVariants>0){
                    if(i!=2||!Policy.nativeBasicRetry(true,p,Math.min(screen.width,screen.height),nativeBasicRetries,SystemClock.elapsedRealtime()-start))break;
                    nativeBasicRetries++;
                }
                triedVariants++;
                if(stopping||(benchmark&&benchmarkRun!=null&&benchmarkRun.cancelled)){requestStop("Device test cancelled");return;}
                long elapsed=SystemClock.elapsedRealtime()-start;
                if(elapsed>14000)throw new IOException("Encoder setup timed out. Open Diagnostics and test the encoder.");
                if(settings.mode!=Profiles.CUSTOM && p.hardware && elapsed>11500 && p.probe)break;
                attemptCount++;
                if(!lightOnce&&p==plan.discovery){
                    String key=settings.mode==Profiles.CUSTOM?p.memoryKey(screen)+".customTrial946":Profiles.smartKey(screen,settings)+".discovery921";
                    Profiles.prefs(this).edit().putLong(key,System.currentTimeMillis()).apply();
                }
                if(!lightOnce&&p==plan.detailTrial)Profiles.markDetailTrial931(this,screen,settings,p);
                try {
                    codec=MediaCodec.createByCodecName(p.name);
                    MediaFormat format=p.format(screen.maxHz,i);
                    try{codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);}
                    catch(IllegalArgumentException rejected){
                        if(nativeMax&&p.probe&&!Policy.trusted(p))
                            Profiles.prefs(this).edit().putLong(p.memoryKey(screen)+".reject938",System.currentTimeMillis()).apply();
                        throw rejected;
                    }
                    // Check a vendor-declared downgrade before starting projection.
                    // Failure here can still retry the next encoder/size safely.
                    double negotiated=0;
                    try{negotiated=p.number(codec.getInputFormat(),MediaFormat.KEY_FRAME_RATE);}
                    catch(RuntimeException unavailable){ /* Optional vendor metadata. */ }
                    if(!criticalOnce&&Policy.belowFloor943(negotiated))
                        throw new IOException("Encoder negotiated "+negotiated+" fps below the 60 fps minimum.");
                    if(settings.mode==Profiles.CUSTOM&&Policy.negotiatedMismatch944(p.rate,negotiated))
                        throw new IOException("Encoder reports "+negotiated+" fps for requested "+p.rate+" fps. Custom settings unchanged.");
                    surface=codec.createInputSurface();codec.start();
                    if(p.rotated){
                        bridge=new RotateBridge(this,surface,p.w,p.h,p.rate);
                        captureSurface=bridge.open();
                    }else captureSurface=surface;
                    bridgeReport="";
                    negotiatedRate944=Double.isFinite(negotiated)&&negotiated>0?negotiated:0;
                    formatVariant=i;choice=p;bitrateRequest=p.bits;bitrateRate=p.pathFps>0?Math.min(p.rate,Math.max(24,5*(int)Math.ceil(p.pathFps/5))):p.rate;
                    if(settings.mode!=Profiles.CUSTOM)Profiles.prefs(this).edit().putString(Profiles.smartKey(screen,settings)+".desc",p.edge()+"p · "+p.rate+" fps").apply();
                    outputWidth=p.w;outputHeight=p.h;actualWidth=p.w;actualHeight=p.h;return;
                }catch(Exception e){
                    if(setupTrace.length()<1200)setupTrace.append("\n").append(p.name)
                        .append(" ").append(p.w).append("×").append(p.h).append("@").append(p.rate)
                        .append(p.rotated?" GPU":p.probe?" direct probe":" direct").append(" option ").append(i).append(": ").append(e.getClass().getSimpleName())
                        .append(e.getMessage()==null?"":" "+e.getMessage());
                    if(!lightOnce&&thermal<3&&ReadyPlan.heat(this)<3)p.fail(this,screen,i,e);
                    releaseEncoder();
                }
            }
        }
        if(lightOnce)throw new IOException(lightFailure);
        if(settings.lock()!=0)throw new IOException(settings.lock()+"p could not start. In Advanced, set the capture method to Automatic and codec to Auto.");
        if(settings.mode==Profiles.AUTO&&!settings.direct())throw new IOException("Auto hardware setup failed. In Advanced, set the capture method to Automatic and codec to Auto.");
        if(settings.direct())throw new IOException("Direct encoder setup failed for "+Profiles.CODECS[settings.effectiveCodec()]+". In Advanced, set the capture method to Automatic and codec to Auto.");
        throw new IOException(settings.mode==Profiles.CUSTOM?
                "Custom "+requestedEdge+"p / "+requestedRate+" FPS cannot configure. Choose another setting.":
                "No hardware setup accepted at least 60 fps. Try Auto or another codec.");
    }
    private void capture(){
        String error="";
        Profiles.Screen screen=null;
        try {
            watchHeat();checkStartHeat();
            if(!benchmark&&!Recovery.space(this,0))throw new IOException("Free at least 128 MiB of space before recording.");
            startStage="countdown";
            long go=SystemClock.elapsedRealtime()+1000L*settings.delay;
            while(!stopping && SystemClock.elapsedRealtime()<go) {
                int n=(int)((go-SystemClock.elapsedRealtime()+999)/1000);
                if(n!=countdown){checkStartHeat();countdown=n;main.post(this::update);}
                SystemClock.sleep(Math.min(150,Math.max(1,go-SystemClock.elapsedRealtime())));
            }
            countdown=0;
            if(benchmark&&benchmarkRun!=null&&benchmarkRun.cancelled)requestStop("Device test cancelled");
            if(!stopping){
                screen=new Profiles.Screen(this);screenForRate=screen;
                startStage="encoder setup";
                // Projection has not been attached yet. Rotation can finish while
                // configuring the encoder, particularly when a game is launching.
                for(int pass=0;pass<2&&!stopping;pass++){
                    IOException failure=null;
                    try{select(screen);}catch(IOException e){failure=e;}
                    if(stopping)break;
                    checkStartHeat();
                    if(lightOnce||benchmark){
                        if(failure!=null)throw failure;
                        break;
                    }
                    Profiles.Screen latest=new Profiles.Screen(this);
                    if(!Policy.orientationChanged(screen.width,screen.height,latest.width,latest.height)){
                        if(failure!=null)throw failure;
                        break;
                    }
                    if(pass!=0)throw new IOException("Screen rotated again. Hold the phone steady and tap Record.");
                    orientationRetry=true;
                    releaseEncoder();choice=null;bridgeArrivals=0;
                    outputWidth=outputHeight=actualWidth=actualHeight=0;
                    screen=latest;screenForRate=latest;startStage="orientation recheck";
                }
            }
            if(benchmark&&benchmarkRun!=null&&benchmarkRun.cancelled)requestStop("Device test cancelled");
            if(!stopping){
                startStage="screen attachment";
                writer=new Writer(this,settings.audio!=0,benchmark);writer.clock=this::activeUs;writer.frameRate=choice.rate;writer.orientation=choice.rotated?90:0;
                writer.reorderHintUs=choice.reorderHint(this,screen,formatVariant);
                writer.start();
                pacing=new Policy.Pacing(choice.rate);liveRate=new Policy.LiveRate(choice.rate,screen.maxHz);
                details=(lightOnce?"Reduced load · ":"")+choice.description()+(choice.preferred>=0?" · Tested":choice.configured>=0?" · Learned setup":choice.probe?" · Direct probe":"");
                if(choice.edge()<requestedEdge*.98 || choice.rate<requestedRate)details+=" · Adjusted target";
                if(Policy.negotiatedMismatch944(choice.rate,negotiatedRate944))details+=" · reported input "+String.format(Locale.US,"%.1f",negotiatedRate944)+" fps";
                
                if(!choice.hardware)warning="Software encoding. Performance may be limited.";
                int density=Math.max(72,(int)Math.round(screen.dpi*Math.min(choice.w/(double)screen.width,choice.h/(double)screen.height)));
                if(benchmark&&(benchmarkRun==null||benchmarkRun.cancelled))throw new IOException("Device test cancelled.");
                checkStartHeat();
                display=projection.createVirtualDisplay("1MB Recorder",choice.w,choice.h,density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,captureSurface,null,main);
                if(display==null)throw new IOException("Could not attach the screen.");
                observeVirtualRefresh();checkStartHeat();
                startStage="capture";
                began=System.nanoTime();running=true;
                if(Build.VERSION.SDK_INT>=30&&!benchmark&&!lightOnce)main.post(sampleForecast);
                if(thermalTrip)requestStop(heatStopReason());
                if(benchmark&&benchmarkRun!=null)benchmarkRun.phase(DeviceBenchmark.CAPTURE);main.post(this::update);
                if(!stopping&&settings.audio!=0) {
                    audio=new AudioWorker(this,projection,writer,settings.audio);audio.start();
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
            main.removeCallbacks(sampleForecast);stopHeat();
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
            cleanEnd=Policy.controlledEnd(clean,controlledHeatStop,videoEnded,eosSignalled,error)
                    || (Policy.explicitEnd(stopReason,false)&&videoEnded&&eosSignalled&&error.isEmpty());
            if(writer!=null){
                captureBoundaryUs=Policy.explicitEnd(stopReason,controlledHeatStop)?activeUs():0;
                if(!writer.finishWithin(captureBoundaryUs,8000)){
                    lateSavePending=true;
                    error=benchmark?"Test writer did not finish in time.":"Storage is slow. Previous video is still saving.";
                }
                else if(!writer.error.isEmpty()&&!error.contains(writer.error))
                    error=error.isEmpty()?writer.error:error+" · "+writer.error;
                if(!error.isEmpty())cleanEnd=false;
            }
            if(!cleanEnd && error.isEmpty() && !clean && !"User stopped".equals(stopReason))error=stopReason;
            if(benchmark){completeBenchmark(screen,clean&&error.isEmpty(),error);main.post(()->finish("Device performance test finished"));return;}
            String summary=error.isEmpty()?"Recording cancelled":error;
            if(writer!=null && !writer.isAlive() && writer.saved){
                lateSavePending=false;
                boolean heavy=pacing.overloaded || writer.overloaded || sustainedPressure ||
                    (settings.mode==Profiles.AUTO&&choice.rotated&&swapPressureWindows>=3&&liveRate!=null&&liveRate.changes>0);
                boolean uncertain=settings.autoOptimize&&!lightOnce&&settings.mode!=Profiles.CUSTOM&&
                    Policy.uncertainMotion(motion,pacing);
                double realCadence=Policy.liveCadence(choice.rate,encodedCadence.peak,pacing.fps(),pacing.intervals,
                        activeUs(),clean&&error.isEmpty()&&writer.videoFormat!=null&&choice.matches(writer.videoFormat)&&pacing.outOfOrder==0,heavy);
                if(!uncertain&&!lightOnce&&settings.mode!=Profiles.AUTO)Profiles.rememberLiveCadence(this,screen,settings,choice,realCadence);
                if(!lightOnce&&settings.mode==Profiles.CUSTOM&&clean&&error.isEmpty()&&!heavy&&heatPeak<=2&&motion.ready()
                        &&motion.fps()>=choice.rate*.90&&motion.fps()<=choice.rate*1.15&&!framingChanged
                        &&writer.videoFormat!=null&&choice.matches(writer.videoFormat)&&pacing.outOfOrder==0
                        &&duplicatePtsNudges==0&&(settings.audio==0||writer.audioCount>0)){
                    try{CustomEditor955.remember(this,screen,settings);}catch(RuntimeException ignored){}
                }
                describeCapture(clean&&error.isEmpty(),heavy);
                if(!uncertain&&!lightOnce&&settings.mode!=Profiles.AUTO)
                    Profiles.learnImpact(this,screen,settings,choice,clean&&error.isEmpty(),heavy,sourceCadence.peak,encodedCadence.peak,pacing.fps(),writer.videoCount,pacing.gaps,activeUs());
                if(uncertain){
                    captureAssessment="Motion learning skipped · repeated gaps may include still scenes.";
                }else if((settings.mode==Profiles.AUTO||settings.mode!=Profiles.CUSTOM&&heatPeak<=2&&!framingChanged&&duplicatePtsNudges==0) && choice.hardware && motion.ready() &&
                        clean && error.isEmpty() && !heavy && writer.videoFormat!=null && choice.matches(writer.videoFormat)
                        && pacing.outOfOrder==0 && segment==0 && (liveRate==null||liveRate.changes==0)
                        && motion.fps()<=choice.rate*1.15){
                    double stability=Policy.tailAwareStability(motion.fps(),motion.timing.percentile(95),motion.timing.percentile(99),
                            pacing.fps(),pacing.distribution.percentile(95),pacing.distribution.percentile(99),pacing.intervals,pacing.over100);
                    if(settings.autoOptimize&&!choice.rotated&&!choice.probe&&!framingChanged&&
                            duplicatePtsNudges==0&&heatPeak<=1&&lastThermalStep==0&&bitrateChanges==0&&
                            motion.sustainedRefresh()&&pacing.over100==0&&stability>=.90&&
                            actualWidth==choice.w&&actualHeight==choice.h&&
                            (settings.audio==0||writer.audioCount>0)&&!Policy.negotiatedMismatch944(choice.rate,negotiatedRate944))
                        Profiles.saveHistory(this,screen,settings,choice,formatVariant,Math.min(motion.fps(),pacing.fps()),
                            motion.timing.percentile(95),motion.timing.percentile(99));
                    Profiles.rememberSmoothMotion(this,screen,settings,choice,motion.fps(),stability,
                        !framingChanged&&duplicatePtsNudges==0&&heatPeak<=2&&(settings.audio==0||writer.audioCount>0)?motion.timing.percentile(95):0,
                        motion.timing.percentile(99));
                    if(settings.mode==Profiles.AUTO&&!choice.rotated&&!framingChanged&&duplicatePtsNudges==0&&heatPeak<=2&&
                        (settings.audio==0||writer.audioCount>0))
                        Profiles.rememberDetail931(this,screen,settings,choice,motion.fps(),pacing.fps(),stability,true);
                    captureAssessment=String.format(Locale.US,"%s motion: %.1f encoded fps, %.2f tail-aware stability. Exact profile only.",Profiles.MODES[settings.mode],motion.fps(),stability);
                }else if(settings.mode==Profiles.AUTO&&choice.hardware&&clean&&error.isEmpty()&&!heavy&&heatPeak<=1&&
                        writer.videoFormat!=null&&choice.matches(writer.videoFormat)&&pacing.outOfOrder==0&&segment==0&&
                        !framingChanged&&(liveRate==null||liveRate.changes==0)&&duplicatePtsNudges==0&&
                        (settings.audio==0||writer.audioCount>0)&&Policy.shortMovingEvidence(choice.rate,maxRefresh,encodedCadence.peak,
                            pacing.fps(),pacing.intervals,pacing.totalUs)){
                    double stability=Policy.smoothStability(pacing.fps(),pacing.distribution.percentile(95),pacing.distribution.percentile(99));
                    Profiles.rememberShortMotion(this,screen,settings,choice,pacing.fps(),stability);
                    captureAssessment=String.format(Locale.US,"Short moving sample: %.1f encoded fps, %.2f timing stability. Temporary exact-profile evidence.",pacing.fps(),stability);
                }
                boolean uneven=settings.mode==Profiles.AUTO && minRefresh>=choice.rate*.90 && (liveRate==null||liveRate.changes==0) && pacing.uneven();
                String note=warning;
                if(!error.isEmpty())note=error;
                else if(audio!=null && !audio.warning.isEmpty())note=audio.warning;
                else if(heavy && choice.hardware)note=Profiles.MODES[settings.mode]+
                    (heatPeak>=3?" · High device temperature.":" · High recording load.")+
                    (choice.rotated&&liveRate!=null&&liveRate.changes>0?" GPU target reached "+liveRate.min+" fps.":"");
                else if(uneven)note=settings.autoOptimize?"Uneven high-refresh cadence; actual capture timing recorded for adaptive selection.":"Uneven high-refresh cadence. Smart optimize is off.";
                String key=screen.key(settings);
                SharedPreferences prefs=Profiles.prefs(this);
                boolean adequateInput=activeUs()>=8000000L && bridgeArrivals>0 &&
                    bridgeArrivals*1000000.0/Math.max(1,activeUs())>=choice.rate*.85;
                boolean cadencePoor=pacing.intervals>=120 && pacing.totalUs>=8000000L &&
                    pacing.fps()<choice.rate*.90;
                double factor=Policy.updateLearning(choice.liveFactor,error.isEmpty()&&pacing.sustained(),heavy,adequateInput,cadencePoor);
                if(settings.autoOptimize&&clean&&error.isEmpty()&&activeUs()>=10000000L&&settings.mode!=Profiles.CUSTOM&&factor!=choice.liveFactor){
                    String real=Profiles.realKey(screen,settings,choice);
                    prefs.edit().putFloat(real+".factor",(float)factor).putLong(real+".factorAt",System.currentTimeMillis()).apply();
                }
                if(settings.autoOptimize&&factor<.85 && choice.pinned)prefs.edit().remove(Profiles.smartKey(screen,settings)+".id")
                    .remove(Profiles.smartKey(screen,settings)+".desc").apply();
                if(!lightOnce&&heatPeak<3&&error.isEmpty() && choice.hardware && pacing.sustained() && writer.videoFormat!=null && choice.matches(writer.videoFormat))
                    prefs.edit().putInt(choice.id(screen),formatVariant).apply();
                if(settings.mode==Profiles.AUTO&&choice.hardware&&!choice.rotated&&heavy&&activeUs()>=10000000L)
                    Profiles.rememberDetail931(this,screen,settings,choice,0,0,0,false);
                if(settings.autoOptimize&&heavy && (sustainedPressure||swapPressureWindows>=3||pacing.overloaded) && clean && error.isEmpty() && activeUs()>=10000000L && settings.mode!=Profiles.CUSTOM) {
                    SharedPreferences.Editor edit=prefs.edit().putBoolean(key,true).putLong(key+".pressureAt",System.currentTimeMillis()).remove(key+".fps").remove(key+".trial");
                    // A slow fallback must not trap all future sessions at the
                    // fallback rate. Reduce one step only after sustained overload.
                    if(choice.rate>Policy.MIN_CAPTURE){
                        int lower=Math.max(Policy.MIN_CAPTURE,Policy.lowerRate(screen.maxHz,choice.rate));
                        edit.putInt(key+".limit943",lower);
                    }else edit.remove(key+".limit943");
                    if(settings.mode==Profiles.AUTO&&Policy.adaptiveRoute921(settings.route)){
                        int next=choice.edge()>720?720:choice.edge()>=720?640:choice.edge();
                        edit.putInt(key+".smoothEdge921",next);
                    }
                    edit.apply();
                } else if(settings.autoOptimize&&!lightOnce&&error.isEmpty() && pacing.sustained() && choice.hardware &&
                        (settings.audio==0 || writer.audioCount>0) &&
                        Policy.mayRecover(settings.mode==Profiles.AUTO,choice.edge(),clean,heavy)) {
                    SharedPreferences.Editor edit=prefs.edit().putBoolean(key,false);
                    edit.remove(key+".limit943").remove(key+".smoothCap").remove(key+".smoothEdge921").remove(key+".pressureAt");
                    if(choice.rate>60 && settings.mode==Profiles.AUTO) {
                        String trial=choice.name+"."+choice.w+"."+choice.h+"."+choice.rate;
                        if(trial.equals(prefs.getString(key+".trial","")))edit.putInt(key+".fps",choice.rate);
                        edit.putString(key+".trial",trial);
                    }
                    edit.apply();
                } else if(settings.autoOptimize&&error.isEmpty() && settings.mode==Profiles.AUTO &&
                        pacing.sustained() && choice.hardware && choice.rate<=60) {
                    prefs.edit().putBoolean(key,false).apply();
                }
                String fps=String.format(Locale.US,"%.1f",writer.videoCount*1000000.0/Math.max(1,clipUs()));
                summary=(cleanEnd?"Saved  ·  ":"Saved partial clip  ·  ")+time(clipUs()/1000000)+"  ·  "+Math.min(actualWidth,actualHeight)+"p  ·  "+fps+" encoded fps"+"\n"+(lightOnce?"Reduced load":Profiles.MODES[settings.mode])+" · "+(choice.rotated?"GPU rotation":choice.hardware?"Direct surface":"Software")+"  ·  "+(choice.hevc()?"HEVC":"H.264")+"  ·  "+choice.rate+" fps target";
                if(!note.isEmpty())summary+="\n"+note;
                if(!outputNotice.isEmpty())summary+="\n"+outputNotice;
                // Report-only: don't rewrite timestamps or switch the user's recovery preference.
                if(writer.mux.movie!=null&&writer.mux.movie.negativeVideoOffsets>0){
                    if(!lightOnce&&writer.videoFormat!=null&&choice.matches(writer.videoFormat))
                        choice.rememberReorder(this,screen,formatVariant,writer.mux.movie.video.backward);
                    summary+="\nThe encoder reordered beyond the compatible decode schedule. Check A/V sync; Standard MP4 (Crash Recovery off) may improve compatibility with some players.";
                }
                if(!captureAssessment.isEmpty())summary+="\n"+captureAssessment;
                if(settings.audio!=0 && writer.audioCount==0 && !note.contains("Video only"))
                    summary+="\nAudio unavailable. Video only.";
                String report=buildReport(screen,summary);
                SharedPreferences.Editor reportEdit=Profiles.prefs(this).edit().putString("report",report).putString("lastName",writer.store.name)
                    .putString("savedReport",report).putString("savedName",writer.store.name);
                // A history label describes the actual saved shape and selected rate,
                // never a trial, partial clip, lighter session or measured game FPS.
                if(cleanEnd&&!lightOnce&&settings.mode!=Profiles.CUSTOM&&actualWidth>0&&actualHeight>0)
                    reportEdit.putString(PresetPreview249.key(screen,settings),PresetPreview249.saved(actualWidth,actualHeight,choice.rate,choice.hevc()));
                reportEdit.apply();
            }
            if(!error.isEmpty() && (writer==null || !writer.saved)) {
                String failed=error+"\nStop reason: "+stopReason+heatDetails()+"\n\nREQUEST\n"+Profiles.MODES[settings.mode]+" · "+requestedEdge+"p · "+requestedRate+
                    " fps\nScreen "+(screen==null?"unknown":screen.width+" × "+screen.height)+
                    "\n\nENCODER CAPABILITIES\n"+capabilityReport+
                    (setupTrace.length()==0?"":"\n\nSETUP DETAILS"+setupTrace);
                Profiles.prefs(this).edit().putString("report",failed).apply();
                if(!lightOnce&&settings.mode==Profiles.CUSTOM&&screen!=null&&(error.contains("cannot configure")||
                        error.contains("Custom settings unsupported")||error.contains("Custom settings unchanged"))){
                    summary="Custom recording couldn’t start. Tap to review settings.";
                    try{CustomMatrix950.remember(this,screen,settings,CustomCheck947.UNCHECKED);}catch(RuntimeException ignored){}
                }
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
        if(captureBoundaryUs>0)return captureBoundaryUs;
        if(writer.finalizedUs>0)return writer.finalizedUs;
        return Math.max(writer.lastVideo+1000000L/choice.rate,writer.lastAudio+21333);
    }
    private String buildReport(Profiles.Screen screen,String summary){
        double measured=writer.videoBytes*8.0/Math.max(1,clipUs());
        return summary+heatDetails()+(orientationRetry?"\nOrientation changed during setup · display rechecked before capture":"")+(lightOnce?"\nHeat warning accepted · "+Profiles.MODES[savedMode]+" temporarily replaced with direct "+requestedRate+" fps target. Saved preferences unchanged.":"")+"\nBuild 0.2.50 / 54 · "+(writer.mux.standard==null?"Fragmented MP4 · Crash Recovery on":"Standard MP4 · Crash Recovery off")+"\nEncoded FPS counts video samples. Game FPS is not measured.\nEngine · Hardware capture · staged congestion packets "+writer.stagedCount+" · deferred diagnostics\nStop reason: "+stopReason+"\nEncoder EOS: "+(videoEnded?(eosSignalled?"after stop request":"unexpected"):"not received")+"\n\nREQUEST\n"+Profiles.MODES[settings.mode]+"  ·  "+requestedEdge+"p  ·  "+requestedRate+" fps"+
            (settings.mode==Profiles.AUTO?"\nCapture path · "+Profiles.ROUTES[settings.route]:"")+
            "\nScreen "+screen.width+" × "+screen.height+"  ·  "+screen.hz+" Hz active / "+screen.maxHz+" Hz maximum"+
            "\nObserved display "+minRefresh+"–"+maxRefresh+" Hz"+
            (virtualMax>0?"\nReported virtual display mode (nominal) "+virtualMin+"–"+virtualMax+" Hz":"\nVirtual display rate unavailable")+
            "\n\nENCODER\n"+details+"\n"+choice.name+
            "\n"+attemptCount+" setup attempt(s) · "+cooldownSkipped+" failed choices skipped"+(formatVariant==2?"  ·  Basic options":formatVariant==1?"  ·  Compatible options":"  ·  Enhanced options")+(choice.throughput&&formatVariant==0?"  ·  Operating rate requested":"")+
            "\nEncoder input rate metadata: "+(negotiatedRate944>0?String.format(Locale.US,"%.2f fps (not measured)",negotiatedRate944):"unavailable")+
            (actualFormat.isEmpty()?"":"\n"+actualFormat)+
            String.format(Locale.US,"\n%.1f Mbps initial  ·  %.1f last request · approx %.0f MB/min at initial bitrate (VBR varies)\n",
                    choice.bits/1e6,bitrateRequest/1e6,choice.bits*60./8000000.)+
            "Bitrate cadence budget "+bitrateRate+" fps · "+bitrateChanges+" bitrate changes · overshoot trim "+budget.discount+"%\n"+
            (measured<1 ? String.format(Locale.US,"%.0f kbps measured video",measured*1000) :
                    String.format(Locale.US,"%.1f Mbps measured video",measured))+
            (motion.windows>0?String.format(Locale.US,"\nMotion windows %d · %.1f encoded fps · p95 %.1f ms · p99 %.1f ms",motion.windows,motion.fps(),motion.timing.percentile(95),motion.timing.percentile(99)):
                "\nMotion cadence unavailable (insufficient eligible moving windows at target refresh).")+
            "\nEncoder resource hints: no explicit realtime priority or operating-rate boost."+

            bridgeReport+String.format(Locale.US,"\nSustained peak (3-second windows): source %s · encoded %.1f fps",choice.rotated?String.format(Locale.US,"%.1f fps",sourceCadence.peak):"not independently measured",encodedCadence.peak)+"\n"+writer.store.inspectSaved()+"\n\nENCODER CAPABILITIES\n"+capabilityReport+(setupTrace.length()==0?"":"\nSetup details:"+setupTrace)+
            "\n\nFRAME TIMING\n"+writer.videoCount+" video samples  ·  "+pacing.gaps+" target interval misses"+
            String.format(Locale.US,"\nSample interval FPS %.1f (accepted timestamp intervals) · %.2f / %.2f s span",pacing.fps(),pacing.totalUs/1000000.,activeUs()/1000000.)+
            String.format(Locale.US,"\nGap p95 / p99   %.1f / %.1f ms",pacing.distribution.percentile(95),
                    pacing.distribution.percentile(99))+
            "\n"+pacing.worstUs/1000+" ms longest gap  ·  "+pacing.peakDelay/1000+" ms peak extra delay"+
            "\nAbsolute gaps >50 ms: "+pacing.over50+" · >100 ms: "+pacing.over100+
            "\n"+resumeSkips+" skipped while waiting for sync"+(duplicatePtsNudges>0?"\n"+duplicatePtsNudges+" genuine codec samples needed duplicate-PTS compatibility nudge":"")+
            "\n"+pacing.outOfOrder+" non-increasing source timestamps"+(pacing.outOfOrder>0?" · encoder-order timing; gaps are not presentation-order metrics":"")+
            "\n\nAUDIO\n"+Profiles.SOUNDS[settings.audio]+"  ·  "+writer.audioCount+" AAC samples"+
            (audio==null?"":"\n"+audio.missed+" missed blocks  ·  "+audio.inputWaits+" input waits  ·  "+audio.clock.corrections+" timing corrections"+
                (audio.signal?"":"\nNo non-zero audio detected")+
                (audio.warning.isEmpty()?"":"\n"+audio.warning))+
            "\n\nSTORAGE & HEAT\n"+writer.highWater+" packets peak  ·  "+writer.peakBytes/1024+" KiB peak"+
            (writer.mux.movie==null?"":"\nGathered writes "+writer.mux.movie.batches+" / "+writer.mux.movie.sequence+" fragments"+
                    (writer.mux.movie.video.streamReorder?"\nDecode-order compatibility schedule: genuine presentation timestamps retained · signed composition offsets "+writer.mux.movie.negativeVideoOffsets:""))+
            String.format(Locale.US,"\nWrite p95 / p99   %.1f / %.1f ms\n%.1f ms slowest write",
                    writer.writes.percentile(95),writer.writes.percentile(99),writer.writes.max/1000.0)+
            (listener==null?"\nThermal status unavailable":"\nPeak thermal status "+heatPeak+"  ·  "+heatChanges+" changes")+
            String.format(Locale.US,"\nWriter congestion waits %d · longest %d ms",writer.congestionWaits944,writer.congestionMaxMs944)+
            "\nPeak pressure level "+lastThermalStep+"/3"+(sustainedPressure?" · sustained":"")+
            (liveRate==null||!choice.rotated?"":"\nLive GPU target min "+liveRate.min+" fps · "+liveRate.changes+" rate changes · "+swapPressureWindows+" congested swap windows")+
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
        if(settings.mode!=Profiles.AUTO||!choice.hardware||!clean||heavy||pacing.outOfOrder>0)return;
        Policy.CaptureCadence evidence=choice.rotated?sourceCadence:encodedCadence;
        double cap=evidence.constrained(choice.rate);
        if(choice.rotated&&encodedCadence.peak<sourceCadence.peak*.90)cap=0;
        if(cap>0)captureAssessment="Observed "+(choice.rotated?"GPU source":"direct output")+
            " sustained ≈ "+Math.round(cap)+" fps in this clip; this is not a device-wide FPS ceiling.";
    }
    private void heatAndPressure(long now) {
        boolean delayed=pacing.highSince!=0 && System.nanoTime()/1000-pacing.highSince>=2000000;
        int level=Policy.pressure(thermal,delayed,writer.active,writer.bytesInUse,writer.oldestMs());
        lastThermalStep=Math.max(lastThermalStep,level);
        if(level>=2) {
            if(pressureSince==0)pressureSince=now;
            if(now-pressureSince>=2000)sustainedPressure=true;
        }else pressureSince=0;
        if(bridge!=null && settings.mode!=Profiles.CUSTOM && liveRate!=null){
            int prior=liveRate.current;
            int pacingPressure=level;
            if(settings.mode==Profiles.AUTO){
                long drawn=bridge.drawn,slow=bridge.slowSwap,missed=bridge.deadlineMisses;
                if(swapWindowAt==0){swapWindowAt=now;swapWindowDrawn=drawn;swapWindowSlow=slow;swapWindowMissed=missed;}
                else if(now-swapWindowAt>=1000){
                    swapPressure=now-swapWindowAt<=2500&&(Policy.swapCongested(drawn-swapWindowDrawn,slow-swapWindowSlow)||
                        Policy.deadlineSwapCongested(drawn-swapWindowDrawn,missed-swapWindowMissed));
                    if(swapPressure)swapPressureWindows++;
                    swapWindowAt=now;swapWindowDrawn=drawn;swapWindowSlow=slow;swapWindowMissed=missed;
                }
                if(swapPressure||delayed)pacingPressure=Math.max(2,level);
            }
            int limit=liveRate.update(now,pacingPressure);
            if(limit!=prior){
                bridge.setTargetRate(limit);
                if(settings.mode==Profiles.AUTO){swapWindowAt=0;swapPressure=false;}
                warning="Dynamic GPU pacing: "+limit+" fps target"+(swapPressure?" · codec-surface contention":"");
                main.post(this::update);
            }
        }
        if(level>appliedStep){appliedStep=level;coolSince=0;}
        else if(level<appliedStep){
            if(coolSince==0)coolSince=now;
            if(now-coolSince>=12000){appliedStep=level;coolSince=0;}
        }else coolSince=0;
        boolean steady=settings.mode!=Profiles.CUSTOM && choice.hardware;
        int base;
        if(steady){
            // Keep the configured budget for sudden motion. Only sustained
            // overshoot in a healthy real moving Auto recording can trim.
            base=choice.bits;
            if(settings.mode==Profiles.AUTO)
                base=Math.max(choice.minBits,budget.adjust(activeUs(),writer.videoBytes,base,
                    appliedStep==0&&writer.oldestMs()<150&&!writer.overloaded&&!pacing.overloaded&&
                    encodedCadence.streak>=3&&choice.qualityRatio>=.95&&pacing.outOfOrder==0));
        }else{
            bitrateRate=Policy.bitrateCadence(choice.rate,bitrateRate,encodedCadence);
            base=Policy.bitrate(choice.w,choice.h,bitrateRate,choice.hevc(),
                    settings.mode==Profiles.QUALITY||settings.mode==Profiles.CUSTOM);
            base=Math.max(choice.minBits,Math.min(choice.maxBits,base));
        }
        int bits=Policy.modePressureBitrate(base,choice.minBits,appliedStep,settings.mode==Profiles.QUALITY,false);
        if(steady && bits==bitrateRequest){lastSmoothPressure=appliedStep;return;}
        if(!steady && Math.abs((long)bits-bitrateRequest)<Math.max(100000,bitrateRequest/(settings.mode==Profiles.QUALITY?20:12)))return;
        if(bitrateFailures>=3||bitrateLastChange!=0&&now-bitrateLastChange<1200)return;
        bitrateLastChange=now;
        Bundle params=new Bundle();
        params.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE,bits);
        try{
            codec.setParameters(params);if(steady)lastSmoothPressure=appliedStep;bitrateRequest=bits;bitrateChanges++;bitrateFailures=0;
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
        long lastRejected=0,rejectedSince=0,nextVirtualRead=0,waitSince=window,bridgeStopSince=0,transientSince=0,sourceAtWindow=0;
        int seen=0,frames=0,unsynced=0,idlePolls=0;
        String previous="";
        while(true) {
            long now=SystemClock.elapsedRealtime();
            if(benchmark&&!stopping){
                if(benchmarkRun==null||benchmarkRun.cancelled)requestStop("Device test cancelled");
                else if(activeUs()>=8000000L)requestStop("Benchmark complete");
            }
            if(!stopping&&now>=nextHeatRead){
                nextHeatRead=now+(criticalOnce?250:lightOnce&&listener==null?500:lightOnce||listener==null||thermal>=2?1000:5000);
                int live=ReadyPlan.heat(this);
                if(live>=5)Policy.emergencyGate.ready(live,now);
                if(live>=0){thermal=live;heatPeak=Math.max(heatPeak,live);}
                else if(lightOnce)requestStop("Temperature monitoring unavailable");
            }
            if(benchmark&&thermal>=3&&!stopping)requestStop("Device test stopped due to heat");
            if(!stopping&&(thermalTrip||Policy.stop232(thermal,criticalOnce)))requestStop(heatStopReason());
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
                seen=segment;waiting=true;unsynced=0;rejectedSince=0;lastKeyRequest=0;waitSince=now;pressureSince=0;
                motion.reset();pacing.resetSegment();swapWindowAt=0;swapPressure=false;frames=0;window=now;sourceAtWindow=bridge==null?0:bridge.arrivals;sourceCadence.add(0);encodedCadence.add(0);
            }
            if(waiting && !paused && !eos && !stopping) {
                // A short burst of buffered pictures followed by silence
                // is not ongoing rejection of sync requests.
                if(acceptedFrame&&unsynced>0&&now-lastRejected>2000){
                    unsynced=0;rejectedSince=0;
                }
                if(acceptedFrame&&now-waitSince>=2500&&warning.isEmpty()){
                    warning="Waiting for video update. Recording time continues.";
                    main.post(this::update);
                }
                if(Policy.syncExpired(!acceptedFrame,now-waitSince))throw new IOException("Encoder produced no initial sync frame after 15 seconds.");
                if(lastKeyRequest==0 || now-lastKeyRequest>=(acceptedFrame&&unsynced==0&&now-waitSince>4000?3000:600)){
                    Bundle b=new Bundle();b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME,0);
                    try{codec.setParameters(b);}catch(RuntimeException ignored){}
                    lastKeyRequest=now;
                }
            }
            if(!paused && detached && !eos && !stopping){display.setSurface(captureSurface);detached=false;}
            if(now-tick>=(settings.mode==Profiles.AUTO?300:150) && !eos && !paused && !stopping){
                tick=now;heatAndPressure(now);
                if(audio!=null && warning.isEmpty()) {
                    if(!audio.warning.isEmpty())warning=audio.warning;
                    else if(writer.videoOnly)warning="Audio did not start. Video only.";
                }
                if(!previous.equals(warning)){previous=warning;main.post(this::update);}
            }
            if(now-window>=1000){
                int sampledHz=0;
                try{if(!paused && screenForRate!=null){int hz=Math.round(screenForRate.panel.getRefreshRate());
                    if(hz>0){sampledHz=hz;minRefresh=Math.min(minRefresh,hz);maxRefresh=Math.max(maxRefresh,hz);}}}catch(RuntimeException ignored){}
                if(!paused&&!stopping)motion.observeRefresh(choice.rate,sampledHz);
                motion.sample(choice.rate,stopping?0:sampledHz);
                long span=now-window;
                long arrived=bridge==null?0:bridge.arrivals;
                if(!paused&&!stopping&&span<=2500){encodedCadence.add(frames*1000.0/span);if(bridge!=null)sourceCadence.add((arrived-sourceAtWindow)*1000.0/span);}
                else{encodedCadence.add(0);sourceCadence.add(0);}
                sourceAtWindow=arrived;
                // Nominal virtual Hz is report-only. Keep the real panel and
                // motion samples above at 1 Hz and avoid redundant display queries.
                if(!paused&&now>=nextVirtualRead){
                    observeVirtualRefresh();nextVirtualRead=now+5000;
                }
                liveFps=paused?0:(int)Math.round(frames*1000.0/span);frames=0;window=now;
            }
            int index;
            try{
                // A pending output wakes dequeue immediately. Back off only after
                // sustained idle, never while awaiting sync or draining EOS.
                boolean idle=!stopping&&(!waiting||acceptedFrame&&unsynced==0)&&!eos;
                index=codec.dequeueOutputBuffer(info,!stopping&&paused?80000:idle&&idlePolls>=12?60000:20000);
                idlePolls=idle&&index==MediaCodec.INFO_TRY_AGAIN_LATER?Math.min(12,idlePolls+1):0;
                transientSince=0;
            }catch(MediaCodec.CodecException e){
                if(!e.isTransient())throw e;
                if(transientSince==0)transientSince=now;
                if(now-transientSince>=1500)throw e;
                SystemClock.sleep(25);continue;
            }
            if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                MediaFormat output=codec.getOutputFormat();
                boolean remember=!lightOnce&&thermal<3&&ReadyPlan.heat(this)<3;
                String mismatch=settings.mode==Profiles.CUSTOM?choice.mismatch(output):"";
                if(!mismatch.isEmpty()){
                    if(remember)choice.fail(this,screenForRate,formatVariant,new IOException("Output size mismatch"));
                    throw new IOException(mismatch+". Custom settings unchanged.");
                }
                if(settings.mode==Profiles.AUTO && !choice.matches(output)){
                    if(remember)choice.fail(this,screenForRate,formatVariant,new IOException("Output size mismatch"));
                    throw new IOException("Encoder changed the chosen Auto dimensions. Try another codec.");
                }
                if(remember&&choice.matches(output))choice.configured(this,screenForRate,formatVariant);
                else if(remember)choice.fail(this,screenForRate,formatVariant,new IOException("Encoder changed chosen output size"));
                int visibleW=0,visibleH=0;
                try{int[] visible=choice.visibleSize(output);visibleW=visible[0];visibleH=visible[1];}
                catch(RuntimeException ignored){}
                if(visibleW>0&&visibleH>0){actualWidth=visibleW;actualHeight=visibleH;}
                // Independent from thermal/audio warnings. Never fail or reconfigure
                // Quality or Max merely because the encoder reports another size.
                String notice=Policy.outputSizeNotice(settings.mode==Profiles.QUALITY||settings.mode==Profiles.MAX,
                        choice.w,choice.h,visibleW,visibleH);
                if(!outputNotice.equals(notice)){outputNotice=notice;main.post(this::update);}
                writer.videoFormat=output;
                StringBuilder actual=new StringBuilder("Output");
                try{if(output.containsKey(MediaFormat.KEY_WIDTH) && output.containsKey(MediaFormat.KEY_HEIGHT))
                    actual.append(" ").append(output.getInteger(MediaFormat.KEY_WIDTH)).append(" × ").append(output.getInteger(MediaFormat.KEY_HEIGHT));
                    if(output.containsKey(MediaFormat.KEY_FRAME_RATE))actual.append(" · encoder metadata ").append(choice.number(output,MediaFormat.KEY_FRAME_RATE)).append(" fps");
                    if(output.containsKey(MediaFormat.KEY_PROFILE))actual.append(" · profile ").append(output.getInteger(MediaFormat.KEY_PROFILE));
                    if(settings.mode==Profiles.CUSTOM){
                        actual.append(output.containsKey(MediaFormat.KEY_FRAME_RATE)?" · target rate reported":" · target rate metadata unavailable");
                        actual.append(" · automatic bitrate");
                    }
                }catch(RuntimeException ignored){}
                if(!outputNotice.isEmpty()&&(visibleW<=0||visibleH<=0))actual.append(" · visible size unknown");
                else if(choice.rotated)actual.append(" coded · portrait playback ").append(actualWidth).append(" × ").append(actualHeight).append(" (90°)");
                else actual.append(" · visible ").append(actualWidth).append(" × ").append(actualHeight);
                actualFormat=actual.toString();continue;
            }
            if(index<0)continue;
            boolean end=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
            boolean deferredStats=false;
            long sourcePts=0,arrivalUs=0;
            try {
                if(info.size>0 && (info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0 && !paused && seen==segment){
                    boolean key=(info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0;
                    long dequeued=System.nanoTime()/1000;
                    boolean stale=waiting&&timeline.staleForResume(info.presentationTimeUs,resumedUs,dequeued,key);
                    if(waiting && (!key || stale))
                    {
                        resumeSkips++;
                        if(acceptedFrame&&!stale){
                            if(unsynced==0)rejectedSince=now;
                            lastRejected=now;unsynced++;
                        }
                        if(acceptedFrame&&!stale&&Policy.resumeExpired(now-rejectedSince,unsynced))
                            throw new IOException("Encoder did not return a sync frame after resume. Saved footage may be partial.");
                    }
                    else {
                        long pts=timeline.mapOutput(info.presentationTimeUs,waiting?activeUs():0,dequeued,waiting,Build.VERSION.SDK_INT>=25);
                        if(pts<0)throw new IOException("Encoder returned unsupported or stale presentation timestamps. Saved footage may be partial.");
                        duplicatePtsNudges=timeline.duplicateNudges;
                        if(waiting&&warning.startsWith("Waiting for video")){warning="";main.post(this::update);}
                        waiting=false;acceptedFrame=true;
                        writer.stageVideo(codec.getOutputBuffer(index),info,pts);
                        // Keep every path, including Auto GPU, outside the codec slot for metrics.
                        deferredStats=true;sourcePts=info.presentationTimeUs;arrivalUs=dequeued;
                    }
                }
            } finally {codec.releaseOutputBuffer(index,false);}
            writer.commitStaged();
            if(deferredStats){
                if(pacing.prev>=0)motion.gap(sourcePts-pacing.prev);
                pacing.add(sourcePts,arrivalUs);frames++;
            }
            if(end){videoEnded=true;if(!eos)throw new IOException("Encoder ended unexpectedly before a stop request.");break;}
            // A slow encoder may still be delivering real frames after stop.
            if(eos && info.size>0)until=Math.min(hardStop,SystemClock.elapsedRealtime()+2000);
        }
    }
}
