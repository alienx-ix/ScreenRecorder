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
    static final int ID=701;
    static final String CHANNEL="capture";
    static volatile RecorderService current;
    static volatile String message="";
    static volatile int finished;
    final Handler main=new Handler(Looper.getMainLooper());
    volatile boolean stopping, paused, running, saving;
    volatile int countdown,segment,thermal;
    volatile long began,pausedAt,pausedTotal,ended;
    volatile String details="Preparing capture",warning="";
    volatile int liveFps;
    private boolean destroyed;
    Profiles.Settings settings;
    MediaProjection projection;
    VirtualDisplay display;
    MediaCodec codec;
    Surface surface;
    Writer writer;
    AudioWorker audio;
    Object listener;
    Profiles.Choice choice;
    Policy.Pacing pacing;
    int resumeSkips;
    int lastThermalStep;
    final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){requestStop();}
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
    void requestStop() {
        synchronized(this){
            if(stopping)return;
            ended=paused?pausedAt:System.nanoTime();stopping=true;
        }
        main.post(this::update);
    }
    synchronized void pause(boolean value){
        if(!running || stopping || paused==value)return;
        if(value)pausedAt=System.nanoTime();
        else {pausedTotal+=System.nanoTime()-pausedAt;segment++;}
        paused=value;liveFps=0;
        update();
    }
    private PendingIntent action(String a) {
        return PendingIntent.getService(this,0,new Intent(this,RecorderService.class).setAction(a),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder n=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        String title=stopping?(began==0?"Cancelling":"Saving video"):running?
                (paused?"Recording paused":"Recording screen"):countdown>0?"Recording in "+countdown+"s":"Preparing capture";
        n.setSmallIcon(R.drawable.record).setColor(0xffff655a).setContentTitle(title)
                .setContentText(paused?time(activeUs()/1000000):warning.isEmpty()?details:warning)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setContentIntent(open).setCategory(Notification.CATEGORY_SERVICE);
        if(running && !paused && !stopping)n.setWhen(System.currentTimeMillis()-activeUs()/1000)
                .setUsesChronometer(true).setShowWhen(true);
        if(!stopping){
            if(running)n.addAction(new Notification.Action.Builder(null,paused?"Resume":"Pause",action(paused?RESUME:PAUSE)).build());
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
        current=this;message="";
        settings=new Profiles.Settings(this);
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
            projection=manager.getMediaProjection(Activity.RESULT_OK,data);
            if(projection==null)throw new SecurityException();
            projection.registerCallback(callback,main);
            new Thread(this::capture,"Screen encoder").start();
        }catch(Exception e){
            android.util.Log.e("Studio","Projection start",e);
            closeProjection();
            finish("Could not start capture. Allow screen sharing and try again.");
        }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        destroyed=true;requestStop();super.onDestroy();
    }
    void finish(String result){
        if(current!=this)return;
        message=result;current=null;finished++;
        stopForeground(STOP_FOREGROUND_REMOVE);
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
            PowerManager.OnThermalStatusChangedListener l=status->thermal=status;
            thermal=pm.getCurrentThermalStatus();listener=l;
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
        if(codec!=null) {
            try{codec.stop();}catch(Exception ignored){}
            try{codec.release();}catch(Exception ignored){}
            codec=null;
        }
        if(surface!=null){surface.release();surface=null;}
    }
    private void select(Profiles.Screen screen) throws IOException {
        long deadline=SystemClock.elapsedRealtime()+9000;
        for(Profiles.Choice p:Profiles.list(this,settings,screen)){
            for(int i=0;i<2;i++){
                if(stopping)return;
                if(SystemClock.elapsedRealtime()>deadline)throw new IOException("Encoder setup timed out. Try 720p at 60 fps.");
                try {
                    codec=MediaCodec.createByCodecName(p.name);
                    codec.configure(p.format(screen.hz,i==0),null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
                    surface=codec.createInputSurface();codec.start();
                    choice=p;return;
                }catch(Exception e){releaseEncoder();}
            }
        }
        throw new IOException("No compatible video encoder. Try 480p at 30 fps.");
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
            if(!stopping){
                screen=new Profiles.Screen(this);
                watchHeat();
                select(screen);
            }
            if(!stopping){
                writer=new Writer(this,settings.audio!=0);writer.start();
                pacing=new Policy.Pacing(choice.rate);
                details=choice.description();
                int density=Math.max(72,screen.dpi*choice.w/screen.width);
                display=projection.createVirtualDisplay("1MB Recorder",choice.w,choice.h,density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,surface,null,main);
                if(display==null)throw new IOException("Could not attach the screen.");
                began=System.nanoTime();running=true;main.post(this::update);
                if(settings.audio!=0) {
                    audio=new AudioWorker(this,projection,writer,settings.audio);audio.start();
                }
                drainVideo();
            }
        }catch(Exception e) {
            android.util.Log.e("Studio","Capture",e);
            error=e instanceof IOException && e.getMessage()!=null?e.getMessage():"Capture interrupted. Try a lower resolution.";
        } finally {
            requestStop();saving=true;running=false;
            stopHeat();
            if(audio!=null)audio.done=true;
            if(display!=null)try{display.release();}catch(Exception ignored){}
            releaseEncoder();
            if(audio!=null)try{audio.join(2000);}catch(InterruptedException ignored){}
            closeProjection();
            if(writer!=null){
                writer.endUs=activeUs();writer.ending=true;
                try{writer.join();}catch(InterruptedException ignored){}
                if(!writer.error.isEmpty())error=writer.error;
            }
            String summary=error.isEmpty()?"Recording cancelled":error;
            if(writer!=null && writer.saved){
                boolean heavy=pacing.overloaded || writer.overloaded || lastThermalStep>=2;
                String note=warning;
                if(!error.isEmpty())note=error;
                else if(heavy)note="Auto will try a lighter setting next time.";
                String key=screen.key(settings);
                SharedPreferences prefs=Profiles.prefs(this);
                if(heavy) {
                    prefs.edit().putBoolean(key,true).remove(key+".fps").remove(key+".trial").apply();
                } else if(error.isEmpty() && pacing.sustained() && choice.hardware &&
                        (settings.audio==0 || writer.audioCount>0) && Math.min(choice.w,choice.h)>=700) {
                    SharedPreferences.Editor edit=prefs.edit().putBoolean(key,false);
                    if(choice.rate>60 && settings.mode==Profiles.SMOOTH) {
                        String trial=choice.name+"."+choice.w+"."+choice.h+"."+choice.rate;
                        if(trial.equals(prefs.getString(key+".trial","")))edit.putInt(key+".fps",choice.rate);
                        edit.putString(key+".trial",trial);
                    }
                    edit.apply();
                } else if(settings.mode==Profiles.AUTO && activeUs()>30000000 && choice.rate<=60) {
                    prefs.edit().putBoolean(key,false).apply();
                }
                String fps=String.format(Locale.US,"%.1f",pacing.fps());
                summary="Saved  ·  "+time(activeUs()/1000000)+"  ·  "+fps+" fps";
                if(!note.isEmpty())summary+="\n"+note;
                if(settings.audio!=0 && writer.audioCount==0 && !note.contains("Video only"))
                    summary+="\nAudio unavailable. Video only.";
                String report=details+"\n"+choice.name+"\n"+String.format(Locale.US,
                        "%.1f Mbps initial target",choice.bits/1e6)+"\n"+fps+" encoded fps"+
                        "\n"+writer.videoCount+" video samples  ·  "+writer.audioCount+" audio samples"+
                        "\n"+pacing.gaps+" long intervals  ·  "+(pacing.worstUs/1000)+" ms largest gap"+
                        "\n"+(pacing.peakDelay/1000)+" ms peak extra delay  ·  "+(writer.peakWriteUs/1000)+" ms slowest write"+
                        "\n"+resumeSkips+" resume skips  ·  "+(audio==null?0:audio.missed)+" missed audio blocks"+
                        "\n\nStill screens can have few frames. These numbers measure encoded timing, not game FPS.";
                Profiles.prefs(this).edit().putString("report",report).putString("lastName",writer.store.name).apply();
            }
            final String result=summary;
            main.post(()->finish(result));
        }
    }
    private void heatAndPressure() {
        int level=thermal>=4?3:thermal>=3?2:thermal>=2 || writer.overloaded || pacing.overloaded?1:0;
        if(level<=lastThermalStep)return;
        lastThermalStep=level;
        Bundle params=new Bundle();
        params.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE,(int)(choice.bits*(level==3?.65:level==2?.80:.90))); // heat: bitrate steps down, FPS protected
        try{codec.setParameters(params);}catch(RuntimeException ignored){}
        warning=thermal>=2?"Device warm. Lower bitrate requested.":"High load. Lower bitrate requested.";
        main.post(this::update);
    }
    private void drainVideo() throws IOException {
        android.os.Process.setThreadPriority(-2);
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        boolean eos=false,waiting=true;
        long until=0,origin=0,base=0,last=-1,lastKeyRequest=0,window=SystemClock.elapsedRealtime();
        long tick=window;
        int seen=0,frames=0;
        String previous="";
        while(true) {
            long now=SystemClock.elapsedRealtime();
            if(!writer.error.isEmpty())throw new IOException(writer.error);
            if(stopping && !eos){
                if(audio!=null)audio.done=true;
                if(display!=null){display.release();display=null;}
                codec.signalEndOfInputStream();eos=true;until=now+2000;
            }
            if(eos && now>=until)break;
            if(!eos && !paused && seen!=segment) {
                seen=segment;waiting=true;lastKeyRequest=0;pacing.resetSegment();frames=0;window=now;
            }
            if(waiting && !paused && now-lastKeyRequest>=600 && !eos) {
                Bundle b=new Bundle();b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME,0);
                try{codec.setParameters(b);}catch(RuntimeException ignored){}
                lastKeyRequest=now;
            }
            if(now-tick>=250 && !eos){
                tick=now;heatAndPressure();
                if(audio!=null && warning.isEmpty()) {
                    if(!audio.warning.isEmpty())warning=audio.warning;
                    else if(writer.videoOnly)warning="Audio did not start. Video only.";
                }
                if(!previous.equals(warning)){previous=warning;main.post(this::update);}
            }
            if(now-window>=1000){liveFps=(int)Math.round(frames*1000.0/(now-window));frames=0;window=now;}
            int index=codec.dequeueOutputBuffer(info,25000);
            if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){writer.videoFormat=codec.getOutputFormat();continue;}
            if(index<0)continue;
            boolean end=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
            try {
                if(info.size>0 && (info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0 && !paused && seen==segment){
                    boolean key=(info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0;
                    if(waiting && !key)resumeSkips++;
                    else {
                        if(waiting) {
                            origin=info.presentationTimeUs;
                            base=last<0?0:Math.max(last+1,activeUs());
                            waiting=false;
                        }
                        long pts=Math.max(last+1,base+info.presentationTimeUs-origin);
                        long dequeued=System.nanoTime()/1000;
                        writer.put(false,codec.getOutputBuffer(index),info,pts);
                        pacing.add(info.presentationTimeUs,dequeued);frames++;last=pts;
                    }
                }
            } finally {codec.releaseOutputBuffer(index,false);}
            if(end)break;
        }
    }
}
