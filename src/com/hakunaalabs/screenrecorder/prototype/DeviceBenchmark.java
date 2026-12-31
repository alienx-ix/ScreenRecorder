package com.hakunaalabs.screenrecorder.prototype;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.*;
import android.widget.*;

/** A real MediaProjection benchmark with foreground rendering measured before
 * and during capture. Uses the normal encoder, acquisition and MP4 writer;
 * only the automatically deleted cache clip differs from a normal recording. */
public final class DeviceBenchmark extends Activity {
    static final int BASELINE=1, CONSENT=2, PREPARING=3, CAPTURE=4, FINISHING=5, DONE=6;
    static volatile Run active;
    static final class Run {
        final int mode,initialHz;
        final Policy.RenderStats baseline=new Policy.RenderStats(),capture=new Policy.RenderStats();
        volatile int phase;
        volatile long phaseAt;
        volatile boolean cancelled;
        volatile String report="";
        Run(int mode,int hz){this.mode=mode;initialHz=hz;}
        void phase(int next){phaseAt=System.nanoTime();phase=next;}
        void finish(String result){report=result;phase(DONE);}
        void metric(long stamp,long duration,long deadline,int dropped){
            int current=phase;
            long start=phaseAt;
            if(stamp<start+500000000L)return;  // discard warm-up and stale callbacks
            if(current==BASELINE)baseline.add(stamp,duration,deadline,dropped);
            else if(current==CAPTURE)capture.add(stamp,duration,deadline,dropped);
        }
    }
    private final Handler ui=new Handler(Looper.getMainLooper());
    private HandlerThread metricsThread;
    private Window.OnFrameMetricsAvailableListener metrics;
    private Run run;
    private TextView state,report;
    private Button start,copy,cancel;
    private PatternView pattern;
    private boolean serviceRequested,resumed;
    private Intent pendingConsent;
    private int shownPhase=-1;
    private final Runnable ticker=new Runnable(){public void run(){
        if(run==null)return;
        if(run.phase==BASELINE&&ReadyPlan.heat(DeviceBenchmark.this)>=3){complete("Test stopped due to heat.");return;}
        int phase=run.phase;if(phase==shownPhase){ui.postDelayed(this,300);return;}shownPhase=phase;
        switch(phase){
            case BASELINE:state.setText(Profiles.MODES[run.mode]+" · Measuring baseline animation…");break;
            case CONSENT:state.setText("Awaiting screen-sharing permission…");break;
            case PREPARING:state.setText(Profiles.MODES[run.mode]+" · Preparing actual screen capture…");break;
            case CAPTURE:state.setText(Profiles.MODES[run.mode]+" · Measuring capture and foreground frames…");break;
            case FINISHING:state.setText("Finalizing temporary test clip…");break;
            case DONE:
                state.setText("Device test finished");report.setText(run.report);
                pattern.animating=false;pattern.invalidate();start.setEnabled(true);copy.setEnabled(true);
                cancel.setEnabled(false);detachMetrics();return;
        }
        ui.postDelayed(this,300);
    }};
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(getResources().getDisplayMetrics().density*20);box.setPadding(pad,pad,pad,pad);box.setBackgroundColor(0xff0b0e14);
        TextView title=text("Device performance check",22,0xfff7f8fa);box.addView(title);
        TextView help=text("Same moving test view, with and without the real recording engine. Microphone off. Test file stays private and is deleted automatically. For Custom, test uses Auto without changing your settings. Keep this page visible.",14,0xffb2bccd);
        box.addView(help);
        pattern=new PatternView(this);box.addView(pattern,new LinearLayout.LayoutParams(-1,(int)(getResources().getDisplayMetrics().density*190)));
        state=text("Ready",15,0xff79e6c7);box.addView(state);
        start=new Button(this);start.setText("Run device test");box.addView(start);start.setOnClickListener(v->begin());
        cancel=new Button(this);cancel.setText("Cancel test");cancel.setEnabled(false);box.addView(cancel);cancel.setOnClickListener(v->cancelTest());
        copy=new Button(this);copy.setText("Copy report");copy.setEnabled(false);box.addView(copy);copy.setOnClickListener(v->getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Performance report",report.getText())));
        report=text("",13,0xfff7f8fa);report.setTextIsSelectable(true);box.addView(report);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);setContentView(scroll);
    }
    private TextView text(String value,int sp,int color){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(sp);v.setTextColor(color);
        v.setPadding(0,4,0,8);return v;
    }
    private void begin(){
        if(Recovery.busy){state.setText("Wait for recording recovery to finish.");return;}
        if(ReadyPlan.heat(this)>=3){state.setText("Let the phone cool before testing.");return;}
        if(RecorderService.current!=null||RecorderService.savingLate()){state.setText("Stop the current recording and wait for saving before testing.");return;}
        Profiles.Settings s=new Profiles.Settings(this);Profiles.Screen screen=new Profiles.Screen(this);
        run=new Run(s.mode==Profiles.CUSTOM?Profiles.AUTO:s.mode,screen.hz);active=run;serviceRequested=false;pendingConsent=null;shownPhase=-1;
        start.setEnabled(false);copy.setEnabled(false);cancel.setEnabled(true);report.setText("");
        metricsThread=new HandlerThread("Device frame metrics");metricsThread.start();
        Run measurement=run;
        metrics=(window,m,dropped)->{
            long stamp=Build.VERSION.SDK_INT>=26?m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP):System.nanoTime();
            if(stamp<=0)stamp=System.nanoTime();
            long duration=m.getMetric(FrameMetrics.TOTAL_DURATION);
            long deadline=Build.VERSION.SDK_INT>=31?m.getMetric(FrameMetrics.DEADLINE):0;
            if(deadline<=0)deadline=1000000000L/Math.max(24,measurement.initialHz);
            measurement.metric(stamp,duration,deadline,dropped);
        };
        try{getWindow().addOnFrameMetricsAvailableListener(metrics,new Handler(metricsThread.getLooper()));}
        catch(RuntimeException e){complete("Frame timing API unavailable on this device.");return;}
        pattern.animating=true;pattern.invalidate();run.phase(BASELINE);ui.post(ticker);
        ui.postDelayed(()->{
            if(run!=measurement||measurement.cancelled||measurement.phase!=BASELINE)return;
            measurement.phase(CONSENT);
            try{
                startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),41);
            }catch(RuntimeException e){complete("Screen-sharing permission unavailable.");}
        },4200);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=41||run==null||run.cancelled||run.phase!=CONSENT)return;
        if(result!=RESULT_OK||data==null){complete("Device test cancelled: screen sharing was not granted.");return;}
        pendingConsent=data;
        run.phase(PREPARING);
        startWhenVisible();
    }
    private void startWhenVisible(){
        if(!resumed||pendingConsent==null||run==null||run.cancelled||serviceRequested)return;
        Intent consent=pendingConsent;pendingConsent=null;serviceRequested=true;
        Intent i=new Intent(this,RecorderService.class).setAction(RecorderService.START)
                .putExtra("consent",consent).putExtra("benchmark",true);
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            Run started=run;
            ui.postDelayed(()->{
                if(run==started&&started.phase==PREPARING){
                    RecorderService service=RecorderService.current;
                    if(service!=null&&service.benchmark){started.cancelled=true;service.requestStop("Device test setup timed out");}
                    else complete("Device test did not start; no capture was saved.");
                }
            },22000);
        }catch(RuntimeException e){complete("Unable to start device test: "+e.getClass().getSimpleName());}
    }
    @Override protected void onResume(){super.onResume();resumed=true;startWhenVisible();}
    @Override protected void onPause(){
        resumed=false;
        if(serviceRequested&&run!=null&&run.phase!=DONE)cancelTest();
        super.onPause();
    }
    private void complete(String result){
        if(run!=null)run.finish(result);
        report.setText(result);pattern.animating=false;pattern.invalidate();start.setEnabled(true);copy.setEnabled(true);cancel.setEnabled(false);
        detachMetrics();
    }
    private void cancelTest(){
        if(run==null||run.phase==DONE)return;run.cancelled=true;pendingConsent=null;
        RecorderService recorder=RecorderService.current;
        if(serviceRequested&&recorder!=null&&recorder.benchmark)recorder.requestStop("Device test cancelled");
        else if(!serviceRequested)complete("Device test cancelled.");
        else state.setText("Cancelling device test…");
    }
    private void detachMetrics(){
        if(metrics!=null){try{getWindow().removeOnFrameMetricsAvailableListener(metrics);}catch(RuntimeException ignored){}metrics=null;}
        if(metricsThread!=null){metricsThread.quitSafely();metricsThread=null;}
    }
    @Override protected void onStop(){
        super.onStop();
        // Never continue a benchmark into another app or private screen.
        if(run!=null && run.phase!=DONE && (serviceRequested||run.phase==BASELINE))cancelTest();
    }
    @Override protected void onDestroy(){
        if(run!=null&&run.phase!=DONE)cancelTest();
        ui.removeCallbacksAndMessages(null);detachMetrics();super.onDestroy();
    }
    private final class PatternView extends View{
        final Paint paint=new Paint();boolean animating;
        PatternView(Context c){super(c);}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();c.drawColor(0xff121a24);
            float travel=w/8f,slide=(SystemClock.elapsedRealtime()%1600)/1600f*travel;
            float cellH=h/8f;
            for(int i=0;i<8;i++){
                for(int j=-1;j<9;j++){
                    int k=(i+j)&3;paint.setColor(k==0?0xffff655a:k==1?0xff79e6c7:k==2?0xff526ef2:0xffd4dce9);
                    float x=j*travel+(i%2==0?slide:-slide),y=i*cellH;
                    c.drawRect(x+2,y+2,x+travel-2,y+cellH-2,paint);
                }
            }
            if(animating)postInvalidateOnAnimation();
        }
    }
}
