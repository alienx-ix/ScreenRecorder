package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.media.*;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.*;
import java.util.*;
import static android.media.MediaFormat.*;

final class Profiles {
    static final int AUTO=0, SMOOTH=1, QUALITY=2, CUSTOM=3;
    static final String[] MODES={"Auto","Smooth","Quality","Custom"};
    static final String[] SOUNDS={"Off","Microphone","Device audio","Device + mic"};
    static final String[] CODECS={"Auto","H.264","HEVC"};
    static final int[] SIZES={0,480,540,640,720,800,864,900,960,1080,1200,1440};
    static final int[] MBPS={0,2,3,4,6,8,10,12,16,24,32,40,50,64,80,96,120,160};
    static final int[] RATES={24,30,40,45,48,50,60,72,80,90,96,100,120,144,165,180,200,240,0};

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("prototype",Context.MODE_PRIVATE);
    }
    static final String[] ROUTES={"Smart direct-first","Direct only","Direct · up to 60 fps"};
    static final class Settings {
        int route,smoothCodec;
        int effectiveCodec(){return mode==SMOOTH?smoothCodec:mode==CUSTOM?codec:0;}
        boolean direct(){return mode==SMOOTH&&route!=0;}
        String scope(){return direct()?".direct99."+route:"";}
        int mode, side, fps, audio, codec, delay, mbps,color;
        boolean autoOptimize;
        Settings(Context c) {
            SharedPreferences p=prefs(c);
            route=readInt(p,"smooth.route99",-1);
            if(route<0||route>=ROUTES.length){
                String report;
                try{report=p.getString("savedReport","");}catch(ClassCastException e){report="";}
                route=Policy.migrateDirect(report)?1:0;
                prefs(c).edit().putInt("smooth.route99",route).apply();
            }
            smoothCodec=Policy.enumValue(readInt(p,"smooth.codec910",0),CODECS.length,0);
            mode=Policy.enumValue(readInt(p,"mode",SMOOTH),MODES.length,SMOOTH);
            audio=Policy.enumValue(readInt(p,"audio",0),SOUNDS.length,0);
            delay=Policy.rangeValue(readInt(p,"delay",3),0,10,3);
            codec=Policy.enumValue(readInt(p,"codec",0),CODECS.length,0);
            side=Policy.rangeValue(readInt(p,"side",0),0,2160,0);
            fps=Policy.rangeValue(readInt(p,"fps",0),0,240,0);
            mbps=Policy.rangeValue(readInt(p,"mbps",0),0,160,0);
            color=Policy.enumValue(readInt(p,"color",0),2,0);
            try{autoOptimize=p.getBoolean("autoOptimize",true);}catch(ClassCastException e){autoOptimize=true;}
            if(mode!=CUSTOM)preset(mode);
            if(Build.VERSION.SDK_INT<29)audio&=1;
        }
        private static int readInt(SharedPreferences p,String key,int fallback){try{return p.getInt(key,fallback);}catch(ClassCastException e){return fallback;}}
        Settings(Settings other){
            route=other.route;smoothCodec=other.smoothCodec;mode=other.mode;side=other.side;fps=other.fps;audio=other.audio;codec=other.codec;
            delay=other.delay;mbps=other.mbps;color=other.color;autoOptimize=other.autoOptimize;
        }
        void save(Context c) {
            if(mode==CUSTOM)prefs(c).edit().putInt("manual.side",side).putInt("manual.fps",fps)
                    .putInt("manual.codec",codec).putInt("manual.mbps",mbps).apply();
            prefs(c).edit().putInt("smooth.route99",route).putInt("smooth.codec910",smoothCodec).putInt("mode",mode).putInt("audio",audio).putInt("delay",delay)
                    .putInt("codec",codec).putInt("side",side).putInt("fps",fps).putInt("mbps",mbps).putInt("color",color).putBoolean("autoOptimize",autoOptimize).apply();
        }
        void restoreCustom(Context c){
            SharedPreferences p=prefs(c);
            mode=CUSTOM;
            side=Policy.rangeValue(readInt(p,"manual.side",side),0,2160,0);
            fps=Policy.rangeValue(readInt(p,"manual.fps",fps),0,240,0);
            codec=Policy.enumValue(readInt(p,"manual.codec",codec),CODECS.length,0);
            mbps=Policy.rangeValue(readInt(p,"manual.mbps",mbps),0,160,0);
        }
        void preset(int index) {
            mode=index;
            if (index!=CUSTOM) {
                side=0;
                fps=index==SMOOTH?0:60;
                codec=0; mbps=0;
            }
        }
        boolean mic() {return (audio&1)!=0;}
    }

    static final class Screen {
        final int width,height,dpi,hz,maxHz;
        final Display panel;
        Screen(Context c) {
            Display d=((DisplayManager)c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(0);panel=d;
            DisplayMetrics m=new DisplayMetrics();
            d.getRealMetrics(m);
            int w=m.widthPixels, h=m.heightPixels;
            if (Build.VERSION.SDK_INT>=30 && c instanceof android.app.Activity) {
                Rect b=((WindowManager)c.getSystemService(Context.WINDOW_SERVICE)).getMaximumWindowMetrics().getBounds();
                w=b.width(); h=b.height();
            }
            width=w; height=h; dpi=m.densityDpi;
            int refresh=Math.round(d.getRefreshRate());
            hz=refresh>=24 && refresh<=240 ? refresh:60;
            int max=hz;
            Display.Mode active=d.getMode();
            for(Display.Mode mode:d.getSupportedModes()) {
                if(mode.getPhysicalWidth()==active.getPhysicalWidth() && mode.getPhysicalHeight()==active.getPhysicalHeight())
                    max=Math.max(max,Math.min(240,Math.round(mode.getRefreshRate())));
            }
            maxHz=max;
        }
        String key(Settings s) {
            return "pressure910."+Build.FINGERPRINT+"."+width+"."+height+"."+hz+"."+maxHz+"."+Policy.pressureScope(s.mode,s.mode==SMOOTH?s.route:0,s.audio,s.color,s.effectiveCodec());
        }
    }

    static int rateCeiling(Settings s,Screen screen) {
        // The current display can be at 60 Hz during countdown and switch
        // higher once a game is foreground. Explicit Custom rates may use the
        // physical ceiling. Never force a display rate or synthesize frames.
        return screen.maxHz;
    }
    static String smartKey(Screen screen,Settings settings){
        return "smart10."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+screen.maxHz+"."+settings.mode+"."+settings.audio+"."+settings.color+settings.scope()+(settings.mode==SMOOTH&&settings.effectiveCodec()!=0?".codec"+settings.effectiveCodec():"");
    }
    static boolean needsOptimize(Context c,Screen screen,Settings s){
        if(!s.autoOptimize||s.mode==CUSTOM)return false;
        // Smooth starts live, without heating the phone with a synthetic preflight.
        // On-demand Test & tune and Device performance check remain available.
        if(s.mode==SMOOTH)return false;
        if(needsDirectProbe(c,screen,s))return true;
        long last=prefs(c).getLong(smartKey(screen,s)+".time",0);
        long age=System.currentTimeMillis()-last;
        boolean cached=!prefs(c).getString(smartKey(screen,s)+".id","").isEmpty();
        return last<=0||age<0||age>(cached?2592000000L:86400000L);
    }
    static String impactKey(Screen screen,Settings s){
        return "impact910."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+screen.maxHz+"."+s.audio+"."+s.color+"."+s.mode+s.scope();
    }
    static boolean lowImpact(Context c,Screen screen,Settings s){
        if(s.mode==CUSTOM||s.direct())return false;
        SharedPreferences p=prefs(c);String key=impactKey(screen,s);
        if(!p.getBoolean(key+".seeded98",false)){
            String report=p.getString("savedReport","");
            SharedPreferences.Editor edit=p.edit().putBoolean(key+".seeded98",true);
            if(report.contains("REQUEST\n"+MODES[s.mode])&&report.contains("Screen "+screen.width+" × "+screen.height)&&
                    report.contains("AUDIO\n"+SOUNDS[s.audio])&&Policy.legacyGpuJank(report))
                edit.putLong(key+".until",System.currentTimeMillis()+900000L).remove(key+".probeAt");
            edit.apply();
        }
        long remaining=p.getLong(key+".until",0)-System.currentTimeMillis();
        return remaining>0&&remaining<=1800000L;
    }
    static boolean needsDirectProbe(Context c,Screen screen,Settings s){
        if(s.mode==QUALITY||s.mode==CUSTOM)return false;
        if(!lowImpact(c,screen,s)){
            if(s.mode!=SMOOTH||screen.width>=screen.height||screen.maxHz<=60)return false;
            return !prefs(c).getBoolean(impactKey(screen,s)+".explored98",false);
        }
        long age=System.currentTimeMillis()-prefs(c).getLong(impactKey(screen,s)+".probeAt",0);
        return age<0||age>900000L;
    }
    static void recordDirectProbe(Context c,Screen screen,Settings s){
        SharedPreferences.Editor e=prefs(c).edit().putLong(impactKey(screen,s)+".probeAt",System.currentTimeMillis());
        if(s.mode==SMOOTH)e.putBoolean(impactKey(screen,s)+".explored98",true);
        e.apply();
    }
    static void learnImpact(Context c,Screen screen,Settings s,Choice choice,boolean clean,boolean heavy,
            double sourcePeak,double encodedPeak,double fps,long samples,long gaps,long activeUs){
        if(!clean||heavy||s.mode==CUSTOM||activeUs<12000000L)return;
        SharedPreferences p=prefs(c);String key=impactKey(screen,s);long now=System.currentTimeMillis();
        if(s.mode==SMOOTH&&!choice.rotated&&Policy.stableLower(choice.rate,encodedPeak,fps,samples,activeUs,gaps)){
            rememberLiveCadence(c,screen,s,choice,fps);
            p.edit().remove(key+".until").putLong(key+".trialAt",now).apply();
            return;
        }
        if(choice.rotated){
            long last=p.getLong(key+".trialAt",0);
            if(now-last>900000L&&Policy.observedGpuJank(choice.rate,sourcePeak,encodedPeak,fps,samples,gaps))
                p.edit().putLong(key+".until",now+900000L).apply();
        }else if(lowImpact(c,screen,s)&&samples>=450&&encodedPeak>=choice.rate*.75){
            boolean steadier=fps>=choice.rate*.85&&gaps*100<samples*5;
            SharedPreferences.Editor edit=p.edit().putLong(key+".trialAt",now);
            if(steadier)edit.putLong(key+".until",now+1800000L);
            else edit.remove(key+".until");
            edit.apply();
        }
    }
    static String realKey(Screen screen,Settings s,Choice p){
        return "real910."+s.mode+"."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+screen.maxHz+"."+s.audio+"."+s.color+
                "."+p.name+"."+p.mime+"."+p.w+"x"+p.h+"."+p.rate+"."+p.bits+"."+p.rotated+s.scope()+(s.mode==SMOOTH?".motion912":"");
    }
    static void rememberLiveCadence(Context c,Screen screen,Settings s,Choice p,double fps){
        if(s.mode==CUSTOM||fps<=0||!p.hardware)return;
        String key=realKey(screen,s,p);
        prefs(c).edit().putFloat(key+".fps",(float)fps).putLong(key+".at",System.currentTimeMillis()).apply();
    }
    static void rememberSmoothMotion(Context c,Screen screen,Settings s,Choice p,double average,double stability){
        if(s.mode!=SMOOTH||!p.hardware||average<=0)return;
        String key=realKey(screen,s,p);
        prefs(c).edit().putFloat(key+".fps",(float)average).putFloat(key+".stability",(float)stability)
                .putLong(key+".at",System.currentTimeMillis()).apply();
    }
    static String rememberBenchmark(Context c,Screen screen,Settings s,Choice p,double captured,double uiRetention,double extraJank){
        if(p==null||captured<=0||uiRetention<=0)return "No usable measurement; settings unchanged.";
        long now=System.currentTimeMillis();
        String key=realKey(screen,s,p)+".bench."+screen.maxHz+"."+s.audio,impact=impactKey(screen,s);
        SharedPreferences.Editor edit=prefs(c).edit().putLong(key+".benchAt",now)
                .putFloat(key+".benchFps",(float)captured).putFloat(key+".uiRetain",(float)uiRetention)
                .putFloat(key+".uiJank",(float)extraJank);
        boolean harmful=Policy.renderImpact(uiRetention,extraJank);
        String advice;
        if(p.rotated&&harmful){
            edit.putLong(impact+".until",now+900000L).putBoolean(impact+".seeded98",true).remove(impact+".probeAt");
            advice="Foreground animation slowed during GPU capture. Auto/Smooth will evaluate a lower-impact direct hardware path.";
        }else if(!p.rotated&&harmful){
            edit.remove(impact+".until").putLong(impact+".trialAt",now);
            advice="Direct capture also slowed foreground animation. Next preset selection uses this measured impact.";
        }else{
            advice="No substantial foreground slowdown measured in this test. This profile remains eligible.";
        }
        edit.apply();return advice;
    }
    static int requested(Context c, Settings s, Screen screen) {
        if(s.mode==CUSTOM)return s.fps==0?screen.maxHz:s.fps;
        if(s.mode==SMOOTH) {
            SharedPreferences p=prefs(c);
            int cap=Policy.recent(System.currentTimeMillis(),p.getLong(screen.key(s)+".pressureAt",0))?p.getInt(screen.key(s)+".smoothCap",0):0;
            return Policy.scopedCeiling(screen.maxHz,s.direct()&&s.route==2,cap);
        }
        // Auto is intentionally moderate; Quality devotes its budget to pixels.
        return Math.min(60,screen.maxHz);
    }
    static int requestedSide(Context c,Settings s,Screen screen){
        int edge=Math.min(screen.width,screen.height);
        if(s.mode==AUTO)return Policy.mediumEdge(edge,prefs(c).getBoolean(screen.key(s),false)&&Policy.recent(System.currentTimeMillis(),prefs(c).getLong(screen.key(s)+".pressureAt",0)));
        return s.side==0 ? edge : Math.min(s.side,edge);
    }
    static final class Choice extends Policy.Candidate {
        String mime;
        int codedWidth(){return rotated?h:w;}
        int codedHeight(){return rotated?w:h;}
        boolean vbr,cbr,highProfile,natural,listed,verifiedHardware;
        int maxBits=160000000;
        String formatId(Screen screen,int bitrate,boolean fixedRate,boolean directFormat,boolean gpuFormat){
            return "tested10."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+name+"."+mime+"."+w+"x"+h+"."+rate+"."+bitrate+"."+rotated+"."+natural+
                    (fixedRate?".fixed":"")+(directFormat?".direct99":"")+(gpuFormat?".smooth912":"");
        }
        String id(Screen screen){return formatId(screen,bits,fixed,directOnly,smoothGpu);}
        String geometryKey(Screen screen){
            return "geometry912."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+name+"."+mime+"."+w+"x"+h+"."+rate+"."+rotated+"."+natural;
        }
        int variant(int attempt){
            int first=preferred>=0?preferred:configured>=0?configured:probe?1:0;
            if(attempt==0)return first;
            if(preferred<0 && configured<0 && probe)return attempt==1?2:0;
            int i=0;
            for(int v=0;v<3;v++)if(v!=first && ++i==attempt)return v;
            return 2;
        }
        int[] visibleSize(MediaFormat f){
            int cw=f.getInteger(KEY_WIDTH),ch=f.getInteger(KEY_HEIGHT);
            if(f.containsKey("crop-left")&&f.containsKey("crop-right"))cw=f.getInteger("crop-right")-f.getInteger("crop-left")+1;
            if(f.containsKey("crop-top")&&f.containsKey("crop-bottom"))ch=f.getInteger("crop-bottom")-f.getInteger("crop-top")+1;
            return rotated?new int[]{ch,cw}:new int[]{cw,ch};
        }
        private double number(MediaFormat f,String k){
            if(!f.containsKey(k))return 0;
            try{return f.getInteger(k);}catch(RuntimeException ignored){}
            try{return f.getFloat(k);}catch(RuntimeException ignored){}
            try{return f.getLong(k);}catch(RuntimeException ignored){return 0;}
        }
        String mismatch(MediaFormat f){
            if(!matches(f))return "Encoder changed requested "+w+" × "+h+" dimensions";
            if(f.containsKey(KEY_MIME)&&!mime.equalsIgnoreCase(f.getString(KEY_MIME)))return "Changed video codec";
            return Policy.mismatch(rate,fixed?bits:0,number(f,KEY_FRAME_RATE),number(f,KEY_BIT_RATE));
        }
        boolean fixed,directOnly,smoothGpu;
        boolean matches(MediaFormat f){try{int[] size=visibleSize(f);return size[0]==w&&size[1]==h;}catch(RuntimeException ex){return false;}}
        boolean hevc(){return MIMETYPE_VIDEO_HEVC.equals(mime);}
        String memoryKey(Screen screen){return "learn10."+id(screen);}
        void fail(Context c,Screen screen,int variant,Exception e){
            long ttl=e instanceof MediaCodec.CodecException&&((MediaCodec.CodecException)e).isTransient()?120000L:1800000L;
            SharedPreferences pref=prefs(c);
            SharedPreferences.Editor edit=pref.edit().putLong(memoryKey(screen)+".fail"+variant,System.currentTimeMillis()+ttl);
            if(!(e instanceof MediaCodec.CodecException&&((MediaCodec.CodecException)e).isTransient())){
                if(pref.getInt(id(screen),-1)==variant){edit.remove(id(screen));preferred=-1;}
                if(pref.getInt(memoryKey(screen)+".ok",-1)==variant){edit.remove(memoryKey(screen)+".ok");configured=-1;}
            }
            edit.apply();blockedMask|=1<<variant;
        }
        void configured(Context c,Screen screen,int variant){
            SharedPreferences.Editor edit=prefs(c).edit().putInt(memoryKey(screen)+".ok",variant).remove(memoryKey(screen)+".fail"+variant);
            if(hardware)edit.putBoolean(geometryKey(screen),true);
            edit.apply();
        }
        void loadMemory(Context c,Screen screen,Settings s,boolean tuning){
            SharedPreferences pref=prefs(c);
            configured=pref.getInt(memoryKey(screen)+".ok",-1);
            // Prior Custom/Quality geometry success is a compatibility hint,
            // not a copied test result or live FPS. Retry the actual Smooth
            // low-impact format at its own bitrate. This also recovers exact
            // high-refresh sizes omitted from the vendor capability table.
            if(s.mode==SMOOTH&&hardware&&probe){
                int detailBits=Math.max(minBits,Math.min(maxBits,Policy.bitrate(w,h,rate,hevc(),true)));
                String old=formatId(screen,detailBits,false,false,false);
                String oldSmooth=formatId(screen,bits,false,false,false);
                compatibilityHint=pref.getBoolean(geometryKey(screen),false)||pref.getInt(old,-1)>=0||
                        pref.getInt("learn10."+old+".ok",-1)>=0||pref.getInt(oldSmooth,-1)>=0||
                        pref.getInt("learn10."+oldSmooth+".ok",-1)>=0;
            }
            long factorAge=System.currentTimeMillis()-pref.getLong(realKey(screen,s,this)+".factorAt",0);
            if(factorAge>=0&&factorAge<=1800000L)liveFactor=Math.max(.45,Math.min(1.08,Policy.decayedFactor(factorAge,pref.getFloat(realKey(screen,s,this)+".factor",1f))));
            String benchKey=realKey(screen,s,this)+".bench."+screen.maxHz+"."+s.audio;
            long benchmarkAge=System.currentTimeMillis()-pref.getLong(benchKey+".benchAt",0);
            if(s.mode!=CUSTOM&&benchmarkAge>=0&&benchmarkAge<=1800000L){
                benchFps=pref.getFloat(benchKey+".benchFps",0);
                double retain=pref.getFloat(benchKey+".uiRetain",0),jank=pref.getFloat(benchKey+".uiJank",0);
                benchKnown=benchFps>0&&retain>0;benchRetention=retain;benchJank=jank;
                benchImpact=Policy.renderImpact(retain,jank);benchFactor=Policy.renderFactor(retain,jank);
            }
            String real=realKey(screen,s,this);
            long realAge=System.currentTimeMillis()-pref.getLong(real+".at",0);
            if(s.mode!=CUSTOM&&realAge>=0&&realAge<=1800000L){
                liveMeasured=Policy.decayedLive(realAge,pref.getFloat(real+".fps",0),rate);
                if(s.mode==SMOOTH)liveStability=Math.max(.60,Math.min(1.,pref.getFloat(real+".stability",1f)));
            }
            long measuredAge=System.currentTimeMillis()-pref.getLong(memoryKey(screen)+".measuredAt",0);
            observedFps=measuredAge>=0&&measuredAge<=2592000000L?pref.getFloat(memoryKey(screen)+".measured",0f):0f;
            pinned=s.mode!=CUSTOM && id(screen).equals(pref.getString(smartKey(screen,s)+".id",""));
            long now=System.currentTimeMillis();
            if(s.mode==CUSTOM){
                if(preferred>=0&&Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+preferred,0)))preferred=-1;
                if(configured>=0&&Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+configured,0)))configured=-1;
            }
            if(!tuning && s.mode!=CUSTOM)for(int i=0;i<3;i++)if(Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+i,0)))blockedMask|=1<<i;
        }
        String description() {
            return w+" × "+h+"  ·  "+rate+" fps  ·  "+(hevc()?"HEVC":"H.264")+
                    (hardware?"":"  ·  Software/unknown")+(rotated?"  ·  GPU rotate":hardware?"  ·  Direct surface":"")+(hardware&&!verifiedHardware?"  ·  Hardware inferred":"");
        }
        MediaFormat format(int displayHz,int variant) {
            MediaFormat f=createVideoFormat(mime,codedWidth(),codedHeight());
            f.setInteger(KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(KEY_BIT_RATE,bits);
            f.setInteger(KEY_FRAME_RATE,rate);
            f.setInteger(KEY_I_FRAME_INTERVAL,(directOnly||smoothGpu)?4:2); // Smooth: fewer keyframe spikes
            if((variant<2||directOnly) && Build.VERSION.SDK_INT>=29 && !rotated && (displayHz>rate || !hardware))
                f.setFloat(KEY_MAX_FPS_TO_ENCODER,rate);
            if(variant<2 && natural){
                f.setInteger(KEY_COLOR_STANDARD,COLOR_STANDARD_BT709);
                f.setInteger(KEY_COLOR_TRANSFER,COLOR_TRANSFER_SDR_VIDEO);
                f.setInteger(KEY_COLOR_RANGE,COLOR_RANGE_LIMITED);
            }
            // Reference-compatible fallback: base + SDR metadata, without
            // vendor-sensitive profile, operating-rate or priority options.
            if(variant==0) {
                if(vbr) f.setInteger(KEY_BITRATE_MODE,MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
                else if(cbr)f.setInteger(KEY_BITRATE_MODE,MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR);
                if(highProfile && (hevc()||Build.VERSION.SDK_INT>=29))f.setInteger(KEY_PROFILE,
                    hevc()?MediaCodecInfo.CodecProfileLevel.HEVCProfileMain:MediaCodecInfo.CodecProfileLevel.AVCProfileHigh);
                if(hardware&&!directOnly&&!smoothGpu) {
                    f.setInteger(KEY_PRIORITY,0);
                    f.setFloat(KEY_OPERATING_RATE,rate);
                }
                if(Build.VERSION.SDK_INT>=29) f.setInteger(KEY_MAX_B_FRAMES,0);

            }
            // Try no reordering on compatibility variant too; the truly basic
            // fallback omits optional keys for vendors that reject them.
            if(variant==1 && Build.VERSION.SDK_INT>=29)f.setInteger(KEY_MAX_B_FRAMES,0);
            return f;
        }
    }
    static boolean verifiedHardware(MediaCodecInfo i){return Build.VERSION.SDK_INT>=29 && i.isHardwareAccelerated()&&!i.isSoftwareOnly();}
    static boolean hardware(MediaCodecInfo i) {
        if(Build.VERSION.SDK_INT>=29){
            if(i.isSoftwareOnly())return false;
            if(i.isHardwareAccelerated())return true;
            if(!i.isVendor())return false; // compatibility inference outside strict route.
        }
        String n=i.getName().toLowerCase(Locale.ROOT);
        return !n.startsWith("omx.google.") && !n.startsWith("c2.android.") &&
                !n.startsWith("c2.google.") && !n.contains(".sw.") && !n.contains("ffmpeg");
    }
    static int confidence(MediaCodecInfo.VideoCapabilities v,int w,int h,int fps) {
        if (Build.VERSION.SDK_INT>=29) try {
            List<MediaCodecInfo.VideoCapabilities.PerformancePoint> pts=v.getSupportedPerformancePoints();
            if(pts!=null) {
                MediaCodecInfo.VideoCapabilities.PerformancePoint goal=
                        new MediaCodecInfo.VideoCapabilities.PerformancePoint(w,h,fps);
                for(MediaCodecInfo.VideoCapabilities.PerformancePoint point:pts)
                    if(point.covers(goal))return 2;
            }
        } catch(RuntimeException ignored){}
        try {
            android.util.Range<Double> r=v.getAchievableFrameRatesFor(w,h);
            if(r!=null)return r.getUpper()+.5>=fps?1:-1;
        }catch(RuntimeException ignored){}
        return 0;
    }

    static boolean basicCustom(Settings s,Screen screen){
        return Policy.customWithinDisplay(s.side,s.fps,Math.min(screen.width,screen.height),screen.maxHz);
    }
    static String validationKey(Screen display,Settings s){
        return "custom93."+Build.FINGERPRINT+"."+display.width+"x"+display.height+"."+display.maxHz+
            "."+requestedSide(null,s,display)+"."+(s.fps==0?display.maxHz:s.fps)+"."+s.codec+"."+s.mbps+"."+s.color;
    }
    static void markInvalid(Context c,Screen display,Settings s,boolean failed){
        SharedPreferences.Editor edit=prefs(c).edit();
        if(failed)edit.putLong(validationKey(display,s),System.currentTimeMillis()+120000L);
        else edit.remove(validationKey(display,s));
        edit.apply();
    }
    static int customStatus(Context c,Screen display,Settings s){
        if(!basicCustom(s,display))return 0;
        boolean recentlyFailed=Policy.cooldown(System.currentTimeMillis(),prefs(c).getLong(validationKey(display,s),0));
        int result=0;
        List<Choice> exact=list(c,s,display,true).all;
        for(Choice p:exact){
            result=Math.max(result,Policy.optionStatus(p.listed,p.preferred>=0,p.configured>=0,false));
            if(result==2)break;
        }
        return Policy.pickerStatus(true,!exact.isEmpty(),result,recentlyFailed);
    }
    static final class Plan {
        final List<Choice> candidates;
        final String diagnostics;
        final List<Choice> all;
        Plan(List<Choice> choices,List<Choice> all,String summary){candidates=choices;this.all=all;diagnostics=summary;}
    }
    static Plan list(Context c, Settings s, Screen screen){return list(c,s,screen,false);}
    static Plan list(Context c, Settings s, Screen screen,boolean tuning) {
        boolean impact=lowImpact(c,screen,s);
        List<Choice> all=new ArrayList<>();
        Set<String> seenConfigurations=new HashSet<>();
        int maxSide=requestedSide(c,s,screen);
        int target=requested(c,s,screen);
        int nativeSide=Math.min(screen.width,screen.height);
        boolean detail=s.mode==QUALITY || s.mode==CUSTOM;
        int[] rates=s.mode==CUSTOM?new int[]{target}:Policy.rates(rateCeiling(s,screen),target);
        for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if(!info.isEncoder() || (Build.VERSION.SDK_INT>=29 && info.isAlias()))continue;
            boolean hw=hardware(info);
            if(s.direct()&&Build.VERSION.SDK_INT>=29&&!verifiedHardware(info))continue;
            if(!Policy.allowRoute(s.mode==SMOOTH,s.route!=0,hw,false))continue;
            for(String mime:info.getSupportedTypes()) {
                boolean hevc=mime.equals(MIMETYPE_VIDEO_HEVC);
                if(!hevc && !mime.equals(MIMETYPE_VIDEO_AVC))continue;
                if(!hw && hevc) continue;
                if(!Policy.codecAllowed(s.effectiveCodec(),hevc))continue;
                try {
                    MediaCodecInfo.CodecCapabilities caps=info.getCapabilitiesForType(mime);
                    boolean surface=false;
                    for(int format:caps.colorFormats)
                        if(format==MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)surface=true;
                    if(!surface)continue;
                    MediaCodecInfo.VideoCapabilities v=caps.getVideoCapabilities();
                    if(v==null)continue;
                    int[] allowed=hw?rates:s.mode==CUSTOM?(target<=30?rates:new int[0]):Policy.rates(screen.hz,30);
                    int limit=hw?maxSide:Math.min(maxSide,480);
                    int minBits=1,maxBits=160000000;
                    try{minBits=v.getBitrateRange().getLower();maxBits=v.getBitrateRange().getUpper();}catch(RuntimeException ignored){}
                    boolean vbr=false,cbr=false,high=false;
                    try{
                        vbr=caps.getEncoderCapabilities().isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
                        cbr=caps.getEncoderCapabilities().isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR);
                        if(hw)for(MediaCodecInfo.CodecProfileLevel profile:caps.profileLevels)
                            if(profile.profile==(hevc?MediaCodecInfo.CodecProfileLevel.HEVCProfileMain:MediaCodecInfo.CodecProfileLevel.AVCProfileHigh))high=true;
                    }catch(RuntimeException ignored){}
                    int alignW=Math.max(2,v.getWidthAlignment()),alignH=Math.max(2,v.getHeightAlignment());
                    int[] sizes=s.mode==CUSTOM?new int[]{limit}:Policy.sizes(nativeSide,limit);
                    for(int side:sizes) {
                        double scale=Math.min(1.0,side/(double)nativeSide);
                        int rawW=(int)Math.round(screen.width*scale),rawH=(int)Math.round(screen.height*scale);
                        int paths=hw && screen.width<screen.height?2:1;
                        for(int path=0;path<paths;path++){
                            boolean rotate=path==1;
                            if(!Policy.allowRoute(s.mode==SMOOTH,s.route!=0,hw,rotate))continue;
                            // Try exact even dimensions for direct hardware when the vendor
                            // metadata is unreliable; retain an aligned alternative if different.
                            int variants=hw?2:1;
                            for(int dim=0;dim<variants;dim++){
                                int cw=Policy.aligned(rotate?rawH:rawW,dim==1?2:alignW);
                                int ch=Policy.aligned(rotate?rawW:rawH,dim==1?2:alignH);
                                if(dim==1 && cw==Policy.aligned(rotate?rawH:rawW,alignW)&&ch==Policy.aligned(rotate?rawW:rawH,alignH))continue;
                                int w=rotate?ch:cw,h=rotate?cw:ch;
                                if(w<=0 || h<=0)continue;
                                for(int rate:allowed){
                                    boolean advertised=false,rotatedBaseline=false;
                                    try{
                                        boolean shape=v.isSizeSupported(cw,ch);
                                        advertised=shape&&v.areSizeAndRateSupported(cw,ch,rate);
                                        if(tuning&&rotate&&shape&&hw&&rate>60)
                                            rotatedBaseline=v.areSizeAndRateSupported(cw,ch,60)||v.areSizeAndRateSupported(cw,ch,30);
                                    }catch(RuntimeException ignored){}
                                    Choice p=new Choice();
                                    p.name=info.getName();p.mime=mime;p.w=w;p.h=h;p.rate=rate;p.nominalEdge=side;
                                    p.hardware=hw;p.verifiedHardware=verifiedHardware(info);
                                    p.unverifiedHardware=hw&&Build.VERSION.SDK_INT>=29&&!p.verifiedHardware;p.rotated=rotate;p.lowImpact=impact;p.probe=!advertised;p.level=advertised?confidence(v,cw,ch,rate):0;
                                    p.directOnly=s.mode==SMOOTH&&hw&&!rotate;
                                    p.smoothGpu=s.mode==SMOOTH&&hw&&rotate;
                                    p.vbr=vbr;p.cbr=cbr;p.highProfile=high;p.natural=s.color==0;
                                    int budgetRate=p.pathFps>0?Math.min(rate,Math.max(24,5*(int)Math.ceil(p.pathFps/5))):rate;
                                    int desired=s.mbps>0&&(hw||s.mode==CUSTOM)?s.mbps*1000000:Policy.bitrate(w,h,budgetRate,hevc,detail&&hw,s.mode==SMOOTH);
                                    p.listed=advertised&&Policy.bitrateListed(s.mbps==0,desired,minBits,maxBits);
                                    p.fixed=s.mode==CUSTOM&&s.mbps>0;p.minBits=minBits;p.maxBits=maxBits;p.bits=s.mode==CUSTOM&&s.mbps>0?desired:Math.max(minBits,Math.min(maxBits,desired));
                                    p.qualityRatio=Math.min(1.,p.bits/(double)desired);
                                    p.preferred=prefs(c).getInt(p.id(screen),-1);
                                    p.loadMemory(c,screen,s,tuning);
                                    if(!tuning && p.blockedMask==7)continue;
                                    boolean explicitProbe=Policy.explicitProbe(s.mode==CUSTOM,hw,side,maxSide,rate,screen.maxHz);
                                    if(!advertised && p.preferred<0 && p.configured<0 && !p.compatibilityHint && !rotatedBaseline && !explicitProbe && !Policy.permitProbe(hw,rotate,side,maxSide,rate,rates[0],tuning)&&!Policy.strictTuneProbe(s.direct(),tuning,hw,rotate,side,maxSide,rate,rates[0]))continue;
                                    if(seenConfigurations.add(p.id(screen)))all.add(p);
                                }
                            }
                        }
                    }
                }catch(RuntimeException ignored){}
            }
        }
        Collections.sort(all,(a,b)->s.mode==SMOOTH?
                Policy.compareSmooth(a,b,s.effectiveCodec(),maxSide,rates[0]):s.mode==AUTO?Policy.compareAuto(a,b,s.effectiveCodec(),maxSide,rates[0]):
                Policy.compareResolution(a,b,s.codec,rates[0]));
        // Keep a compact per-component capability summary before filtering.
        // Values are Android's advertised capabilities, not measured FPS.
        Map<String,Choice> best=new LinkedHashMap<>();
        int exact=0,verified=0,probes=0;
        for(Choice p:all)if(p.hardware){
            if(Policy.exactResolution(p,maxSide)){if(p.probe)probes++;else exact++;if(p.preferred>=0)verified++;}
            String pathKey=p.name+(p.rotated?" [rotated]":" [direct]")+(p.probe?" [probe]":" [advertised]");
            Choice prev=best.get(pathKey);
            if(prev==null || p.nominalEdge>prev.nominalEdge ||
                    (p.nominalEdge==prev.nominalEdge && p.rate>prev.rate))
                best.put(pathKey,p);
        }
        StringBuilder diagnostic=new StringBuilder("Requested tier: ").append(maxSide)
                .append("p; ").append(exact).append(" advertised, ").append(probes).append(" configuration probes, ").append(verified).append(" tested profiles");
        for(Choice p:best.values())diagnostic.append("\n").append(p.name).append(p.rotated?" [GPU rotate]":" [direct]").append(": ")
                .append(p.w).append("×").append(p.h).append(" @ ").append(p.rate)
                .append(p.rotated?" (coded "+p.codedWidth()+"×"+p.codedHeight()+")":"")
                .append(p.liveMeasured>0?String.format(Locale.US," (live capture %.1f fps, stability %.2f)",p.liveMeasured,p.liveStability):p.preferred>=0?" (tested)":p.observedFps>0?String.format(Locale.US," (measured %.1f fps)",p.observedFps):p.compatibilityHint?" (prior exact geometry; retest format)":p.probe?" (unverified configuration probe)":" (advertised; evidence "+p.level+")");
        if(s.mode==CUSTOM) {
            // A requested size is never silently replaced with 480p.
            int fixedBits=s.mbps==0?0:s.mbps*1000000;
            all.removeIf(p->!Policy.exactCustom(p,maxSide,target,s.codec,fixedBits)
                    || !Policy.exactShape(p,screen.width,screen.height,maxSide));
            diagnostic.append("\nCustom: size, rate, chosen codec and fixed bitrate locked. ").append(all.size()).append(" exact candidates; retries ignore previous failure cooldowns.");
        }
        if(s.mode!=CUSTOM)diagnostic.append("\nPreset: resolution may adjust.");
        if(!tuning && (s.mode==AUTO||s.mode==QUALITY) && !all.isEmpty()) {
            Choice top=all.get(0);
            for(int j=1;j<all.size();j++)if(Policy.preferDirect(all.get(j),top)){
                Choice direct=all.remove(j);all.add(0,direct);
                diagnostic.append("\nComparable direct path first; preserves resolution and target FPS.");break;
            }
        }
        if(s.direct())diagnostic.append("\nSmooth direct hardware candidates only; no app GPU rotation or known software. Ceiling ").append(target).append(" fps.");
        if(s.mode==SMOOTH)diagnostic.append("\nSmooth codec preference: ").append(CODECS[s.effectiveCodec()]);
        if(s.mode==SMOOTH&&!s.direct())diagnostic.append("\n").append(Policy.smoothOrder(all,rates[0]));
        if(s.mode==SMOOTH)diagnostic.append("\nSmooth encoder: no explicit real-time priority or operating-rate boost; live start.");
        if(s.mode==SMOOTH){
            for(Choice q:all)if(q.hardware&&!q.rotated){
                diagnostic.append(String.format(Locale.US,"\nBest direct candidate %dp @ %d · estimate %.1f · %s",
                    q.edge(),q.rate,Policy.sustainableRate(q),q.compatibilityHint?"prior exact geometry; not tested with current format":Policy.trusted(q)?"listed or configured":"probe"));
                break;
            }
        }
        if(s.mode==SMOOTH)diagnostic.append("\nReal cadence evidence is exact-profile only. Display/source observations do not set a cross-profile FPS cap.");
        return new Plan(s.mode==SMOOTH?Policy.smoothAttempts(all,s.direct()):Policy.selectionAttempts(all),all,diagnostic.toString());
    }
}
