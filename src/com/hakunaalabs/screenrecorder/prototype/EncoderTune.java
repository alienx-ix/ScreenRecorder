package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import android.media.*;
import android.opengl.*;
import android.os.SystemClock;
import android.view.Surface;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * On-demand hardware test without MediaProjection, microphone, or recorded
 * files. A textured moving synthetic pattern goes to the codec's surface;
 * a separate drain thread measures real encoded output and verifies crop size.
 * This is a short encoder throughput check, not a gaming benchmark.
 */
final class EncoderTune {
    volatile boolean cancelled;
    volatile String progress="Starting hardware test";
    int trials,passed;
    Profiles.Choice result;
    int variant,received;
    double measured;
    boolean resultFullyPassed;
    String lastFailure="";
    private long deadline;
    private int requestedEdge,requestedRate,objective;
    private boolean quick;
    private int trialLimit=8;
    private Context heatContext;
    volatile boolean hot;
    private long nextTemp;
    private boolean done(){
        long now=SystemClock.elapsedRealtime();
        if(!hot&&heatContext!=null&&now>=nextTemp){
            nextTemp=now+350;
            hot=ReadyPlan.heat(heatContext)>=3;
        }
        return hot||cancelled||Thread.currentThread().isInterrupted()||now>=deadline;
    }

    void run(Context context,Profiles.Screen screen,Profiles.Settings settings){run(context,screen,settings,false);}
    void run(Context context,Profiles.Screen screen,Profiles.Settings settings,boolean automatic){
        heatContext=context;quick=automatic;trialLimit=quick?3:8;objective=settings.mode;
        deadline=SystemClock.elapsedRealtime()+(quick?8500:24000);
        int maxSide=Profiles.requestedSide(context,settings,screen);
        int wanted=Profiles.requested(context,settings,screen);
        int target=Policy.rates(Profiles.rateCeiling(settings,screen),wanted)[0];
        requestedEdge=maxSide;requestedRate=target;
        settings.mbps=0;
        if(settings.mode==Profiles.AUTO){runSmooth(context,screen,settings);return;}
        if(objective==Profiles.MAX||objective==Profiles.QUALITY){
            Set<String> tried=new HashSet<>();
            for(Profiles.Choice q:Profiles.list(context,settings,screen,true).all){
                if(done()||trials>=trialLimit||passed>0)break;
                if(q.hardware)strictTrial(context,screen,q,tried);
            }
            return;
        }
        // Enumerate one candidate set for the entire target area, even when
        // the starting UI mode was Custom. Start with known HD hardware
        // instead of exhausting speculative native probes.
        if(!quick){
            if(objective!=Profiles.AUTO){settings.route=0;settings.smoothCodec=objective==Profiles.CUSTOM?settings.codec:0;}
            settings.mode=Profiles.AUTO;
        }
        settings.side=maxSide;settings.fps=target;
        Profiles.Plan plan=Profiles.list(context,settings,screen,true,false);
        List<Profiles.Choice> candidates=new ArrayList<>(plan.all);
        HashSet<String> tried=new HashSet<>();
        if(quick&&Profiles.needsDirectProbe(context,screen,settings)){
            Profiles.recordDirectProbe(context,screen,settings);
            // Smooth must examine the best high-refresh direct configuration
            // first; the previous HD@60-only probe skipped this alternative.
            // Preserve the bounded HD60 trial as fallback and Auto objective.
            List<Profiles.Choice> direct=new ArrayList<>();
            for(Profiles.Choice q:candidates)if(q.hardware&&!q.rotated&&q.preferred<0&&
                    ((objective==Profiles.AUTO&&q.rate>60&&(Policy.trusted(q)||q.edge()==Math.min(maxSide,720)||q.edge()==640))||
                     (q.edge()>=720&&q.rate==Math.min(60,target))))direct.add(q);
            direct.sort((a,b)->objective==Profiles.AUTO?
                    Policy.compareSmooth(a,b,settings.codec,maxSide,target):Integer.compare(b.edge(),a.edge()));
            // Prefer a realistic next tier to jumping from the smallest
            // listed portrait route straight to a speculative native size.
            if(objective==Profiles.AUTO&&target>60){
                int base=0;
                for(Profiles.Choice q:direct)if(q.rate==target&&Policy.trusted(q))base=Math.max(base,q.edge());
                final int next=base<640?640:720;
                for(int i=0;i<direct.size();i++){
                    Profiles.Choice q=direct.get(i);
                    if(q.rate==target&&q.edge()==next&&base<next&&!q.benchImpact){
                        direct.remove(i);direct.add(0,q);break;
                    }
                }
            }
            Set<String> shapes=new HashSet<>();
            for(Profiles.Choice q:direct){
                if(done()||trials>=2)break;
                if(!shapes.add(q.name+":"+q.edge())||!tried.add(q.id(screen)))continue;
                progress="Checking low-impact direct "+q.description();trials++;
                int option=q.variant(0);ProbeResult trial=measure(q,option,screen.maxHz);
                recordTrial(q,trial);observe(context,screen,q,option,trial);
                if(trial.pass){
                    passed++;
                    // Spend at most one additional test on sharper direct
                    // hardware at the same verified rate, even if the vendor
                    // omitted an exact portrait size from its capability table.
                    if(objective==Profiles.AUTO && q.rate>60 && !done() && trials<2){
                        List<Profiles.Choice> sharper=new ArrayList<>(candidates);
                        sharper.sort((a,b)->Integer.compare(a.edge(),b.edge()));
                        for(Profiles.Choice next:sharper){
                            if(!next.hardware||next.rotated||next.rate!=q.rate||next.edge()<=q.edge()||
                                    !next.name.equals(q.name)||!tried.add(next.id(screen)))continue;
                            int nextOpt=next.variant(0);progress="Testing sharper direct "+next.description();trials++;
                            ProbeResult better=measure(next,nextOpt,screen.maxHz);recordTrial(next,better);observe(context,screen,next,nextOpt,better);
                            if(better.pass)passed++;
                            break;
                        }
                    }
                    break;
                }
            }
        }
        final int floor=Math.min(maxSide,720);
        candidates.sort((a,b)->{
            int c=Boolean.compare(b.hardware,a.hardware);
            if(c==0 && objective!=Profiles.AUTO)c=Boolean.compare(b.edge()>=floor,a.edge()>=floor);
            if(c==0 && objective!=Profiles.QUALITY)c=Boolean.compare(!Policy.trusted(a),!Policy.trusted(b));
            if(c==0)c=objective==Profiles.AUTO?Policy.compareSmooth(a,b,settings.codec,maxSide,target):
                objective==Profiles.QUALITY?Policy.compareResolution(a,b,settings.codec,target):Policy.compareAuto(a,b,settings.codec,maxSide,target);
            return c;
        });
        HashSet<String> pathSizes=new HashSet<>();
        List<Profiles.Choice> initial=new ArrayList<>();
        for(Profiles.Choice p:candidates)if(p.hardware&&p.rate>=Policy.MIN_CAPTURE&&
                pathSizes.add(p.name+":"+p.rotated+":"+p.nominalEdge))initial.add(p);
        for(Profiles.Choice p:initial){
            if(done()||trials>=trialLimit)break;
            if(!tried.add(p.id(screen)))continue;
            // Apply uses Custom bitrate, so test the exact matching bitrate
            // rather than cache a lower preset-only bitrate.
            p=quick?p:customChoice(context,screen,settings,p);
            if(p==null)continue;
            int[] variants=p.preferred>=0?new int[]{p.preferred}:quick?new int[]{p.variant(0)}:p.probe?new int[]{1,2}:new int[]{0,2};
            for(int opt:variants){
                if(done()||trials>=trialLimit)break;
                progress="Testing "+p.description();trials++;
                ProbeResult trial=measure(p,opt,screen.maxHz);
                recordTrial(p,trial);
                observe(context,screen,p,opt,trial);
                if(!trial.pass)continue;
                passed++;
                if(objective==Profiles.AUTO && p.rate>=Math.min(60,target)){
                    List<Profiles.Choice> sharper=new ArrayList<>(candidates);
                    sharper.sort((a,b)->Integer.compare(a.edge(),b.edge()));
                    for(Profiles.Choice candidate:sharper){
                        if(done()||trials>=trialLimit)break;
                        if(!candidate.hardware||candidate.rate!=p.rate||candidate.edge()<=p.edge())continue;
                        Profiles.Choice q=quick?candidate:customChoice(context,screen,settings,candidate);
                        if(q==null||!tried.add(q.id(screen)))continue;
                        progress="Testing sharper at same FPS "+q.description();trials++;
                        int qOpt=q.variant(0);ProbeResult sharp=measure(q,qOpt,screen.maxHz);recordTrial(q,sharp);observe(context,screen,q,qOpt,sharp);
                        if(sharp.pass){passed++;break;}
                    }
                }
                // A higher unadvertised rate on the same *supported size*
                // may be tried only in this on-demand calibration.
                if(p.rate<target && p.rate>=Math.min(60,target)){
                    for(Profiles.Choice candidate:candidates){
                        if(done()||trials>=trialLimit)break;
                        if(!candidate.name.equals(p.name)||candidate.rotated!=p.rotated||
                                candidate.w!=p.w||candidate.h!=p.h||candidate.rate<=p.rate)continue;
                        Profiles.Choice faster=quick?candidate:customChoice(context,screen,settings,candidate);
                        if(faster==null||!tried.add(faster.id(screen)))continue;
                        progress="Testing higher FPS "+faster.description();trials++;
                        ProbeResult high=measure(faster,opt,screen.maxHz);recordTrial(faster,high);observe(context,screen,faster,opt,high);
                        if(high.pass){passed++;break;}
                    }
                }
                break;
            }
            if(result!=null && resultFullyPassed && (quick||result.rate>=Math.min(60,target)))return;
            // When 60 is not sustained, try a supported lower rate at the
            // exact same dimensions before sacrificing more resolution.
            if(!resultFullyPassed && !done() && trials<trialLimit){
                int suggested=Policy.suggestedRate(p.observedFps,p.rate,Policy.captureRates943(screen.maxHz,p.rate));
                List<Profiles.Choice> lowerCandidates=new ArrayList<>(candidates);
                lowerCandidates.sort((a,b)->Integer.compare(b.rate,a.rate));
                for(Profiles.Choice candidate:lowerCandidates){
                    if(!candidate.name.equals(p.name)||candidate.rotated!=p.rotated||
                            candidate.w!=p.w||candidate.h!=p.h||candidate.rate>=p.rate||candidate.rate<Policy.MIN_CAPTURE||
                            (suggested>0&&candidate.rate>suggested))continue;
                    Profiles.Choice lower=quick?candidate:customChoice(context,screen,settings,candidate);
                    if(lower==null||!tried.add(lower.id(screen)))continue;
                    progress="Testing steadier FPS "+lower.description();trials++;
                    ProbeResult low=measure(lower,2,screen.maxHz);recordTrial(lower,low);observe(context,screen,lower,2,low);
                    if(low.pass)passed++;
                    break;
                }
            }
            if(result!=null && resultFullyPassed && (quick||result.rate>=Math.min(60,target)))return;
        }
    }
    // Explicit user-triggered Smooth check of the exact low-impact format,
    // rather than converting to a different Custom bitrate/priority. Direct
    // first, with hardware GPU compatibility fallback only in adaptive mode.
    // Synthetic throughput is not matched foreground impact evidence.
    private void runSmooth(Context context,Profiles.Screen screen,Profiles.Settings settings){
        if(quick)return;
        trialLimit=3;deadline=SystemClock.elapsedRealtime()+20000;
        List<Profiles.Choice> candidates=new ArrayList<>(Profiles.list(context,settings,screen,true).all);
        Profiles.Choice baseline=null;
        for(Profiles.Choice candidate:candidates)if(candidate.hardware&&!candidate.rotated&&Policy.trusted(candidate)&&!candidate.benchImpact){baseline=candidate;break;}
        if(baseline==null)for(Profiles.Choice q:candidates)if(q.hardware&&!q.rotated&&!q.benchImpact){baseline=q;break;}
        if(baseline==null&&!settings.direct())for(Profiles.Choice q:candidates)if(q.hardware&&!q.benchImpact){baseline=q;break;}
        if(baseline==null){lastFailure="No suitable hardware profile for this capture route.";return;}
        Set<String> tried=new HashSet<>();
        strictTrial(context,screen,baseline,tried);
        if(done())return;
        if(settings.small()||(settings.lock()!=0&&!baseline.rotated)){
            // Where the driver only advertises 60, explicitly check peak rate
            // on manual request. Never promote an untested peak on live start.
            for(Profiles.Choice q:candidates){
                if(q.hardware&&!q.rotated&&!q.benchImpact&&q.rate==requestedRate&&
                        q.name.equals(baseline.name)&&q.rate>baseline.rate){
                    strictTrial(context,screen,q,tried);break;
                }
            }
            // A fixed size cannot try a sharper tier. When peak is already
            // selected, compare the next listed rate on the same direct encoder.
            if(settings.lock()!=0 && baseline.rate==requestedRate && !done()){
                Profiles.Choice lower=null;
                for(Profiles.Choice q:candidates){
                    if(q.rotated||!q.hardware||q.benchImpact||q.probe||q.rate<60||q.rate>=baseline.rate||
                       q.w!=baseline.w||q.h!=baseline.h||!q.name.equals(baseline.name)||q.hevc()!=baseline.hevc())continue;
                    if(lower==null||q.rate>lower.rate)lower=q;
                }
                if(lower!=null)strictTrial(context,screen,lower,tried);
            }
            if(settings.effectiveCodec()==0 && !done()){
                Profiles.Choice other=null;
                for(Profiles.Choice q:candidates){
                    if(!q.hardware||q.rotated||q.benchImpact||q.hevc()==baseline.hevc())continue;
                    if(other==null||q.rate==requestedRate)other=q;
                    if(q.rate==requestedRate)break;
                }
                if(other!=null)strictTrial(context,screen,other,tried);
            }
            return;
        }
        // Try the nearest sharper supported/undocumented tier, same codec/rate.
        Profiles.Choice sharper=null;
        for(Profiles.Choice q:candidates){
            if(q.rotated!=baseline.rotated||!q.hardware||q.benchImpact||!q.name.equals(baseline.name)||q.hevc()!=baseline.hevc()||q.rate!=baseline.rate||q.edge()<=baseline.edge())continue;
            if(sharper==null||q.edge()<sharper.edge())sharper=q;
        }
        if(sharper!=null)strictTrial(context,screen,sharper,tried);
        if(done()||settings.effectiveCodec()!=0)return;
        // Matched encoder-only comparison: same dimensions, FPS, color/route.
        // Configuration success and throughput do not prove which codec is
        // better for gaming; actual foreground measurements remain separate.
        for(Profiles.Choice q:candidates){
            if(q.rotated!=baseline.rotated||!q.hardware||q.benchImpact||q.hevc()==baseline.hevc()||q.w!=baseline.w||q.h!=baseline.h||q.rate!=baseline.rate)continue;
            strictTrial(context,screen,q,tried);break;
        }
    }
    private void strictTrial(Context context,Profiles.Screen screen,Profiles.Choice q,Set<String> tried){
        if(done()||trials>=trialLimit||!tried.add(q.id(screen)))return;
        progress=Profiles.MODES[objective]+" encoder check "+q.description();trials++;
        int opt=q.variant(0);ProbeResult trial=measure(q,opt,screen.maxHz);
        recordTrial(q,trial);
        if(trial.pass)passed++;
        observe(context,screen,q,opt,trial);
        if(!trial.valid&&q.compatibilityHint&&opt!=2&&!done()&&trials<trialLimit){
            trials++;ProbeResult basic=measure(q,2,screen.maxHz);recordTrial(q,basic);
            if(basic.pass)passed++;
            observe(context,screen,q,2,basic);
        }
    }
    // Exact settings validation BEFORE changing Custom preferences or asking
    // projection permission. No real screen/audio capture and no files saved.
    boolean validateCustom(Context context,Profiles.Screen screen,Profiles.Settings settings){
        settings.mode=Profiles.CUSTOM;
        if(!Profiles.basicCustom(settings,screen)){lastFailure="Outside native screen resolution or refresh range.";return false;}
        objective=Profiles.CUSTOM;deadline=SystemClock.elapsedRealtime()+14000;trialLimit=6;
        requestedEdge=Profiles.requestedSide(context,settings,screen);
        requestedRate=Profiles.requested(context,settings,screen);
        Profiles.Plan plan=Profiles.list(context,settings,screen,true);
        for(Profiles.Choice p:plan.candidates)if(p.preferred>=0){
            result=p;variant=p.preferred;measured=p.observedFps;resultFullyPassed=true;return true;
        }
        if(plan.candidates.isEmpty()){lastFailure="No exact encoder configuration exists for this combination.";return false;}
        List<Profiles.Choice> ranked=new ArrayList<>(plan.candidates);
        ranked.sort((a,b)->Boolean.compare(b.listed,a.listed));
        // On an unadvertised native tuple, quickly try the basic variant
        // on up to two hardware candidates before the entire budget is spent
        // on optional format hints. Keep all exact size/rate/codec contracts.
        Set<String> attempted=new HashSet<>();
        int basicRetries=0;
        for(int attempt=0;attempt<3&&!done()&&trials<trialLimit;attempt++){
            for(Profiles.Choice p:ranked){
                if(done()||trials>=trialLimit)break;
                int opt=p.variant(attempt);
                if(!attempted.add(p.id(screen)+":"+opt))continue;
                trials++;
                progress="Verifying "+p.description();
                ProbeResult trial=measure(p,opt,screen.maxHz);recordTrial(p,trial);observe(context,screen,p,opt,trial);
                if(trial.pass){result=p;variant=opt;measured=trial.fps;resultFullyPassed=true;return true;}
                if(!done()&&!trial.valid)p.fail(context,screen,opt,new IOException(trial.note));
                if(attempt==0&&!trial.valid&&p.hardware&&p.probe&&opt!=2&&basicRetries<2&&
                        !done()&&trials<trialLimit&&attempted.add(p.id(screen)+":2")){
                    basicRetries++;trials++;
                    progress="Basic format check "+p.description();
                    ProbeResult basic=measure(p,2,screen.maxHz);recordTrial(p,basic);observe(context,screen,p,2,basic);
                    if(basic.pass){result=p;variant=2;measured=basic.fps;resultFullyPassed=true;return true;}
                    if(!done()&&!basic.valid)p.fail(context,screen,2,new IOException(basic.note));
                }
            }
        }
        if(lastFailure.isEmpty())lastFailure="No exact target passed the bounded hardware test.";
        return false;
    }
    private Profiles.Choice customChoice(Context context,Profiles.Screen screen,Profiles.Settings settings,Profiles.Choice original){
        Profiles.Settings local=new Profiles.Settings(context);
        local.mode=Profiles.CUSTOM;local.side=original.nominalEdge;local.fps=original.rate;
        local.codec=original.hevc()?2:1;local.mbps=0;local.color=settings.color;
        for(Profiles.Choice p:Profiles.list(context,local,screen,true).all)
            if(p.name.equals(original.name)&&p.rotated==original.rotated&&p.w==original.w&&p.h==original.h&&p.rate==original.rate)return p;
        return null;
    }
    StringBuilder trialLog=new StringBuilder();
    private void recordTrial(Profiles.Choice p,ProbeResult result){
        if(trialLog.length()<1800)trialLog.append("\n").append(p.edge()).append("p@").append(p.rate)
                .append(p.rotated?" GPU ":" direct ").append(p.hevc()?"HEVC":"AVC")
                .append(String.format(java.util.Locale.US," → %.1f fps, %d samples, ",result.fps,result.received)).append(result.note);
        if(!result.pass)lastFailure=result.note;
    }
    private void observe(Context context,Profiles.Screen screen,Profiles.Choice p,int opt,ProbeResult measurement){
        if(!measurement.valid)return;
        // A geometry-validated clip with lower throughput is useful evidence,
        // not a full target pass. Store the measured estimate separately.
        p.configured=opt;p.observedFps=measurement.fps;
        p.configured(context,screen,opt);
        Profiles.prefs(context).edit().putFloat(p.memoryKey(screen)+".measured",(float)p.observedFps)
            .putLong(p.memoryKey(screen)+".measuredAt",System.currentTimeMillis()).apply();
        if(measurement.pass){
            Profiles.prefs(context).edit().putInt(p.id(screen),opt).apply();p.preferred=opt;
        }else{Profiles.prefs(context).edit().remove(p.id(screen)).apply();p.preferred=-1;}
        int better=result==null?-1:objective==Profiles.AUTO?
                Policy.compareSmooth(p,result,0,requestedEdge,requestedRate):
                objective==Profiles.QUALITY?Policy.qualityOrder941(p,result,requestedRate):
                objective==Profiles.MAX?Policy.compareMax935(p,result,requestedEdge,requestedRate):Policy.compareAuto(p,result,0,requestedEdge,requestedRate);
        if(better<0){

            result=p;variant=opt;received=measurement.received;measured=measurement.fps;resultFullyPassed=measurement.pass;
        }
    }
    static final class ProbeResult {
        boolean pass,valid;
        int received;
        double fps;
        String note="";
    }
    private ProbeResult measure(Profiles.Choice choice,int option,int hz){
        ProbeResult out=new ProbeResult();
        MediaCodec codec=null;
        Surface input=null;
        Producer producer=null;
        try{
            codec=MediaCodec.createByCodecName(choice.name);
            codec.configure(choice.format(hz,option),null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
            input=codec.createInputSurface();codec.start();
            int expected=Math.max(24,Math.min(72,choice.rate));
            long timeout=Math.min(deadline,SystemClock.elapsedRealtime()+4200);
            producer=new Producer(input,choice.codedWidth(),choice.codedHeight(),choice.rate,expected);
            producer.start();
            boolean shape=false,eos=false,signaled=false;
            long first=0,last=0;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(!done()&&SystemClock.elapsedRealtime()<timeout){
                if(!producer.isAlive()&&!signaled){
                    if(!producer.error.isEmpty())throw new IOException(producer.error);
                    codec.signalEndOfInputStream();signaled=true;
                }
                int index=codec.dequeueOutputBuffer(info,10000);
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat f=codec.getOutputFormat();
                    if(objective==Profiles.CUSTOM){
                        String why=choice.mismatch(f);
                        if(!why.isEmpty()){out.note=why;return out;}
                    }
                    shape=choice.matches(f);continue;}
                if(index<0)continue;
                try{
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                        long now=System.nanoTime();
                        if(out.received++==0)first=now;last=now;
                    }
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0){eos=true;break;}
                }finally{codec.releaseOutputBuffer(index,false);}
            }
            long span=last-first;
            out.fps=span>0?(out.received-1)*1e9/span:0;
            long total=last-producer.firstSubmitNs;
            boolean deliveredInTime=producer.firstSubmitNs>0&&total>0&&(out.received-1)*1e9/total>=choice.rate*.80;
            out.valid=Policy.usableProbe(expected,producer.sent,out.received,shape,eos)&&span>0;
            out.pass=out.valid&&deliveredInTime&&Policy.probePass(choice.rate,expected,out.received,span,shape,eos);
            out.note=!shape?"Output dimensions differ or unavailable":!eos?"Test did not finish":!out.valid?"Too few encoded frames":!out.pass?"Usable size, measured below target":"Passed";
        }catch(Exception e){out.note=e.getClass().getSimpleName()+": "+(e.getMessage()==null?"configuration failed":e.getMessage());}
        finally{
            if(producer!=null){producer.stop.set(true);try{producer.join(250);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
            if(codec!=null){try{codec.stop();}catch(Exception ignored){}try{codec.release();}catch(Exception ignored){}}
            if(input!=null)input.release();
            if(producer!=null)try{producer.join(300);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        }
        return out;
    }

    /** Submit a small unique moving synthetic pattern directly into codec EGL input. */
    private static final class Producer extends Thread {
        final Surface surface;
        final int w,h,rate,count;
        final AtomicBoolean stop=new AtomicBoolean();
        volatile int sent;
        volatile long firstSubmitNs;
        volatile String error="";
        Producer(Surface surface,int w,int h,int rate,int count){super("Encoder test pattern");this.surface=surface;this.w=w;this.h=h;this.rate=rate;this.count=count;}
        @Override public void run(){
            EGLDisplay d=EGL14.EGL_NO_DISPLAY;EGLContext c=EGL14.EGL_NO_CONTEXT;EGLSurface s=EGL14.EGL_NO_SURFACE;
            try{
                d=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
                if(d==EGL14.EGL_NO_DISPLAY||!EGL14.eglInitialize(d,new int[2],0,new int[2],0))throw new IOException("EGL initialize");
                EGLConfig[] config=new EGLConfig[1];int[] countConfig=new int[1];
                int[] attrs={EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,
                    EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT,EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,
                    EGLExt.EGL_RECORDABLE_ANDROID,1,EGL14.EGL_NONE};
                if(!EGL14.eglChooseConfig(d,attrs,0,config,0,1,countConfig,0)||countConfig[0]==0)throw new IOException("EGL config");
                c=EGL14.eglCreateContext(d,config[0],EGL14.EGL_NO_CONTEXT,new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE},0);
                s=EGL14.eglCreateWindowSurface(d,config[0],surface,new int[]{EGL14.EGL_NONE},0);
                if(c==EGL14.EGL_NO_CONTEXT||s==EGL14.EGL_NO_SURFACE||!EGL14.eglMakeCurrent(d,s,s,c))throw new IOException("EGL surface");
                EGL14.eglSwapInterval(d,0);
                GLES20.glViewport(0,0,w,h);
                long base=System.nanoTime();
                for(int frame=0;frame<count&&!stop.get();frame++){
                    long due=base+frame*1000000000L/rate;
                    while(!stop.get() && System.nanoTime()<due)
                        java.util.concurrent.locks.LockSupport.parkNanos(Math.min(2000000L,due-System.nanoTime()));
                    if(stop.get())break;
                    GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
                    GLES20.glClearColor(.04f,.07f,.10f,1);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                    GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
                    for(int band=0;band<16;band++){
                        int x=(frame*17+band*43)%w;
                        GLES20.glScissor(x,h*band/16,Math.max(1,w/3),Math.max(1,h/24));
                        GLES20.glClearColor(.2f+band*.035f,.7f,.95f,1);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                    }
                    GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
                    if(frame==0)firstSubmitNs=System.nanoTime();
                    if(!EGLExt.eglPresentationTimeANDROID(d,s,System.nanoTime())||!EGL14.eglSwapBuffers(d,s))throw new IOException("EGL encoder swap");
                    sent++;
                }
            }catch(Exception ex){if(!stop.get())error=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();}
            finally{
                if(d!=EGL14.EGL_NO_DISPLAY){
                    EGL14.eglMakeCurrent(d,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
                    if(s!=EGL14.EGL_NO_SURFACE)EGL14.eglDestroySurface(d,s);
                    if(c!=EGL14.EGL_NO_CONTEXT)EGL14.eglDestroyContext(d,c);
                    EGL14.eglReleaseThread();EGL14.eglTerminate(d);
                }
            }
        }
    }
}
