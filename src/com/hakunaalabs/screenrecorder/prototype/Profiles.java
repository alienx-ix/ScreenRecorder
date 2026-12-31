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
    static final int AUTO=0, QUALITY=1, MAX=2, CUSTOM=3;
    static final String[] MODES={"Auto","Quality","Max","Custom"};
    static final String[] SOUNDS={"Off","Microphone","Device audio","Device + mic"};
    static final String[] CODECS={"Auto","H.264","HEVC"};
    static final int[] SIZES={0,480,540,640,720,800,864,900,960,1080,1200,1440};
    static final int[] MBPS={0,2,3,4,6,8,10,12,16,24,32,40,50,64,80,96,120,160};
    static final int[] RATES={60,72,80,90,96,100,120,144,165,180,200,240,0};

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("prototype",Context.MODE_PRIVATE);
    }
    static final String[] ROUTES={"Adaptive HD","Direct only","Direct · up to 60 fps","480p Direct","720p Lock","Legacy","720p Direct","Legacy","Legacy","540p Direct","600p Direct","640p Direct"};
    static final class Settings {
        int route,smoothCodec,smoothLimit,load;
        boolean reducedSession,criticalOnce,maxWarmSafe261; // Session only. Never serialized.
        boolean baselineScope929;
        int effectiveCodec(){return mode==AUTO?smoothCodec:mode==CUSTOM?codec:0;}
        boolean small(){return mode==AUTO && route==Policy.DIRECT_480;}
        boolean direct(){return mode==AUTO&&Policy.strictDirect(route);}
        int lock(){return mode==AUTO?Policy.lockEdge(route):0;}
        String scope(){return mode==AUTO?".hd916."+route+(smoothLimit>0?".limit919."+smoothLimit:"")+(baselineScope929?".baseline929":""):mode==MAX?".max935":mode==QUALITY?".quality935":"";}
        int mode, side, fps, audio, codec, delay, mbps,color;
        boolean autoOptimize,nativeFirst;
        Settings(Context c) {
            baselineScope929=c.getPackageName().endsWith(".v0925");
            SharedPreferences p=prefs(c);
            route=readInt(p,"smooth.route99",-1);
            if(route<0||route>=ROUTES.length){
                String report;
                try{report=p.getString("savedReport","");}catch(ClassCastException e){report="";}
                route=Policy.migrateDirect(report)?1:0;
                prefs(c).edit().putInt("smooth.route99",route).apply();
            }
            if(!p.contains("routeMigrated916")){
                route=Policy.upgradeRoute(route,false);
                p.edit().putInt("smooth.route99",route).putBoolean("routeMigrated916",true).apply();
            }
            route=Policy.smoothRoute921(route);
            smoothCodec=Policy.enumValue(readInt(p,"smooth.codec910",0),CODECS.length,0);
            smoothLimit=Policy.rangeValue(readInt(p,"smooth.limit919",0),0,240,0);smoothLimit=Policy.migrateRate943(smoothLimit);
            int legacy=readInt(p,"mode",0);
            mode=Policy.enumValue(readInt(p,"mode935",Policy.mode935(legacy)),MODES.length,AUTO);
            if(!p.contains("mode935")&&legacy!=1){route=0;smoothCodec=0;smoothLimit=0;}
            audio=Policy.enumValue(readInt(p,"audio",0),SOUNDS.length,0);
            delay=Policy.rangeValue(readInt(p,"delay",3),0,10,3);
            codec=Policy.enumValue(readInt(p,"codec",0),CODECS.length,0);
            side=Policy.rangeValue(readInt(p,"side",0),0,2160,0);
            fps=Policy.migrateRate943(Policy.rangeValue(readInt(p,"fps",0),0,240,0));
            // v0.9.59 uses adaptive bitrate for every saved and restored setup.
            mbps=0;
            if(p.contains("mbps")||p.contains("manual.mbps"))
                p.edit().remove("mbps").remove("manual.mbps").apply();
            color=Policy.enumValue(readInt(p,"color",0),2,0);
            try{nativeFirst=p.getBoolean("native937",true);}catch(ClassCastException e){nativeFirst=true;}
            try{autoOptimize=p.getBoolean("autoOptimize",true);}catch(ClassCastException e){autoOptimize=true;}
            if(mode!=CUSTOM)preset(mode);
            if(Build.VERSION.SDK_INT<29)audio&=1;
        }
        private static int readInt(SharedPreferences p,String key,int fallback){try{return p.getInt(key,fallback);}catch(ClassCastException e){return fallback;}}
        Settings(Settings other){
            load=other.load;maxWarmSafe261=other.maxWarmSafe261;route=other.route;smoothCodec=other.smoothCodec;smoothLimit=other.smoothLimit;baselineScope929=other.baselineScope929;mode=other.mode;side=other.side;fps=other.fps;audio=other.audio;codec=other.codec;
            delay=other.delay;mbps=other.mbps;color=other.color;autoOptimize=other.autoOptimize;nativeFirst=other.nativeFirst;
        }
        void save(Context c) {
            mbps=0;
            if(mode==CUSTOM)prefs(c).edit().putInt("manual.side",side).putInt("manual.fps",fps)
                    .putInt("manual.codec",codec).apply();
            prefs(c).edit().putInt("smooth.route99",route).putInt("smooth.codec910",smoothCodec).putInt("smooth.limit919",smoothLimit).putInt("mode935",mode).putInt("audio",audio).putInt("delay",delay)
                    .putInt("codec",codec).putInt("side",side).putInt("fps",fps).putInt("color",color).putBoolean("native937",nativeFirst).putBoolean("autoOptimize",autoOptimize).apply();
        }
        void restoreCustom(Context c){
            SharedPreferences p=prefs(c);
            mode=CUSTOM;
            side=Policy.rangeValue(readInt(p,"manual.side",side),0,2160,0);
            fps=Policy.migrateRate943(Policy.rangeValue(readInt(p,"manual.fps",fps),0,240,0));
            codec=Policy.enumValue(readInt(p,"manual.codec",codec),CODECS.length,0);
            mbps=0;
        }
        void preset(int index) {
            mode=index;
            if (index!=CUSTOM) {
                side=0;
                fps=index==QUALITY?60:0;
                codec=0; mbps=0;
            }
        }
        boolean mic() {return (audio&1)!=0;}
    }

    static boolean legacyRateNotice944(Context c){
        SharedPreferences p=prefs(c);
        return Policy.oldRate944(Settings.readInt(p,"manual.fps",0))||
            Policy.oldRate944(Settings.readInt(p,"smooth.limit919",0))||
            Policy.oldRate944(Settings.readInt(p,"fps",0));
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
            return "pressure910.v935."+Build.FINGERPRINT+"."+width+"."+height+(s.mode==AUTO?".adaptive921":s.mode==MAX?".max941."+s.nativeFirst:s.mode==QUALITY?".quality941":"."+hz)+"."+maxHz+"."+Policy.pressureScope(s.mode,s.mode==AUTO?s.route:0,s.audio,s.color,s.effectiveCodec())+(s.mode==AUTO&&s.smoothLimit>0?".limit919."+s.smoothLimit:"")+(s.mode==AUTO&&s.baselineScope929?".baseline929":"");
        }
    }

    static Settings lightCopy227(Settings saved,Screen screen){
        return lightCopy232(saved,screen,false);
    }
    static Settings lightCopy232(Settings saved,Screen screen,boolean critical){
        Settings session=new Settings(saved);session.reducedSession=true;session.criticalOnce=critical;
        session.mode=CUSTOM;session.side=Policy.lightSide227(Math.min(screen.width,screen.height));
        session.fps=critical?30:60;session.codec=0;session.mbps=0;
        return session;
    }
    static int rateCeiling(Settings s,Screen screen) {
        // The current display can be at 60 Hz during countdown and switch
        // higher once a game is foreground. Explicit Custom rates may use the
        // physical ceiling. Never force a display rate or synthesize frames.
        return screen.maxHz;
    }
    static String smartKey(Screen screen,Settings settings){
        return "smart10."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+screen.maxHz+"."+settings.mode+"."+settings.audio+"."+settings.color+settings.scope()+(settings.mode==AUTO&&settings.effectiveCodec()!=0?".codec"+settings.effectiveCodec():"");
    }
    static boolean needsOptimize(Context c,Screen screen,Settings s){
        if(!s.autoOptimize||s.mode==CUSTOM)return false;
        // Smooth starts live, without heating the phone with a synthetic preflight.
        // On-demand Test & tune and Device performance check remain available.
        if(s.mode==AUTO||s.mode==MAX||s.load>0)return false;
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
        if(!s.autoOptimize||s.mode==CUSTOM||s.direct())return false;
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
            if(s.mode!=AUTO||screen.width>=screen.height||screen.maxHz<=60)return false;
            return !prefs(c).getBoolean(impactKey(screen,s)+".explored98",false);
        }
        long age=System.currentTimeMillis()-prefs(c).getLong(impactKey(screen,s)+".probeAt",0);
        return age<0||age>900000L;
    }
    static void recordDirectProbe(Context c,Screen screen,Settings s){
        SharedPreferences.Editor e=prefs(c).edit().putLong(impactKey(screen,s)+".probeAt",System.currentTimeMillis());
        if(s.mode==AUTO)e.putBoolean(impactKey(screen,s)+".explored98",true);
        e.apply();
    }
    static void learnImpact(Context c,Screen screen,Settings s,Choice choice,boolean clean,boolean heavy,
            double sourcePeak,double encodedPeak,double fps,long samples,long gaps,long activeUs){
        if(!s.autoOptimize||!clean||heavy||s.mode==CUSTOM||activeUs<12000000L)return;
        SharedPreferences p=prefs(c);String key=impactKey(screen,s);long now=System.currentTimeMillis();
        if(s.mode==AUTO&&!choice.rotated&&Policy.stableLower(choice.rate,encodedPeak,fps,samples,activeUs,gaps)){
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
                "."+p.name+"."+p.mime+"."+p.w+"x"+p.h+"."+p.rate+"."+p.bits+"."+p.rotated+s.scope()+(s.mode==AUTO?".motion912":"")+(p.neutral946?".neutral946":"");
    }
    static String historyKey(Screen screen,Settings s,Choice p,int variant){
        return realKey(screen,s,p)+".history237."+variant+"."+p.highProfile+"."+p.vbr+"."+p.cbr+"."+p.natural+"."+s.nativeFirst;
    }
    static void saveHistory(Context c,Screen d,Settings s,Choice p,int variant,double fps,double p95,double p99){
        if(!s.autoOptimize)return;
        try{
            long now=System.currentTimeMillis();
            SharedPreferences pref=prefs(c);
            String key=historyKey(d,s,p,variant);
            Policy.History history=Policy.History.read(pref.getString(key,""),now,p.rate);
            String value=history.prepend(now,fps,p95,p99,p.rate);
            if(!value.isEmpty())pref.edit().putString(key,value).apply();
        }catch(RuntimeException ignored){ /* Optional evidence must never affect clip finalization. */ }
    }
    static Choice repeatedRoute(Context c,Screen d,Settings s,Plan plan,Choice lead){
        if(s.load!=0||!Policy.repeatEligible(lead))return lead;
        try{
            long now=System.currentTimeMillis();
            if(pressureStamp(c,s,d,now)!=0)return lead;
            SharedPreferences pref=prefs(c);
            int option=lead.variant(0);
            Policy.History baseline=Policy.History.read(pref.getString(historyKey(d,s,lead,option),""),now,lead.rate);
            if(baseline.count!=3)return lead;
            for(Choice q:plan.candidates){
                if(q==plan.discovery||q==plan.detailTrial||!Policy.repeatPeer(q,lead)||
                   q.variant(0)!=option||q.highProfile!=lead.highProfile||q.vbr!=lead.vbr||
                   q.cbr!=lead.cbr||q.natural!=lead.natural||q.directOnly!=lead.directOnly||
                   q.neutral946!=lead.neutral946||!Objects.equals(q.mime,lead.mime))continue;
                Policy.History alt=Policy.History.read(pref.getString(historyKey(d,s,q,option),""),now,q.rate);
                if(Policy.History.improves(alt,baseline))return q;
            }
        }catch(RuntimeException ignored){ /* Retain the existing selection. */ }
        return lead;
    }
    static void rememberLiveCadence(Context c,Screen screen,Settings s,Choice p,double fps){
        if(!s.autoOptimize||s.mode==CUSTOM||fps<=0||!p.hardware)return;
        String key=realKey(screen,s,p);
        prefs(c).edit().putFloat(key+".fps",(float)fps).remove(key+".stability").putLong(key+".at",System.currentTimeMillis()).apply();
    }
    static void rememberSmoothMotion(Context c,Screen screen,Settings s,Choice p,double average,double stability){
        rememberSmoothMotion(c,screen,s,p,average,stability,0,0);
    }
    static void rememberSmoothMotion(Context c,Screen screen,Settings s,Choice p,double average,double stability,double p95,double p99){
        if(!s.autoOptimize||s.mode==CUSTOM||!p.hardware||average<=0)return;
        String key=realKey(screen,s,p);
        prefs(c).edit().putFloat(key+".fps",(float)average).putFloat(key+".stability",(float)stability)
                .putFloat(key+".motion95",(float)p95).putFloat(key+".motion99",(float)p99)
                .putLong(key+".at",System.currentTimeMillis()).putBoolean(key+".short919",false).apply();
    }
    static void rememberShortMotion(Context c,Screen screen,Settings s,Choice p,double fps,double stability){
        if(!s.autoOptimize||s.mode!=AUTO||!p.hardware||fps<=0)return;
        SharedPreferences pref=prefs(c);String key=realKey(screen,s,p);long now=System.currentTimeMillis(),age=now-pref.getLong(key+".at",0);
        if(age>=0&&age<1800000L&&!pref.getBoolean(key+".short919",false)&&pref.getFloat(key+".fps",0)>0)return;
        pref.edit().putFloat(key+".fps",(float)fps).putFloat(key+".stability",(float)stability).putLong(key+".at",now).putBoolean(key+".short919",true).apply();
    }
    static String autoKey934(Screen screen,Settings s,Choice p){
        Settings profile=new Settings(s);profile.route=0;profile.smoothLimit=0;
        return realKey(screen,profile,p)+".auto934";
    }
    static String autoTrialSession934(Screen screen,Settings s){
        Settings scope=new Settings(s);scope.route=0;scope.smoothLimit=0;
        return smartKey(screen,scope)+".trial934";
    }
    static String detailTrialKey931(Screen screen,Settings s,Choice p){
        return smartKey(screen,s)+".detailTrial931."+Policy.tier932(p)+"."+p.rate;
    }
    static void rememberDetail931(Context c,Screen screen,Settings s,Choice p,double motion,double full,double stability,boolean pass){
        rememberDetail931(c,screen,s,p,motion,full,stability,pass,true);
    }
    static void rememberDetail931(Context c,Screen screen,Settings s,Choice p,double motion,double full,double stability,boolean pass,boolean thermalProven){
        if(!s.autoOptimize)return;
        if(pass&&!thermalProven){
            // No Android thermal reading: retain previous exact ranking,
            // not permission to promote; if new, learn exact cadence for ranking only.
            String shared=autoKey934(screen,s,p);
            SharedPreferences pref=prefs(c);
            if(pref.getFloat(shared+".motion",0)<=0)
                pref.edit().putLong(shared+".at",System.currentTimeMillis())
                    .putFloat(shared+".motion",(float)motion).putFloat(shared+".full",(float)full)
                    .putFloat(shared+".stability",(float)stability).putBoolean(shared+".cadence254",false).apply();
            else pref.edit().putBoolean(shared+".cadence254",false).apply();
            deferDetailTrial252(c,screen,s,p);
            return;
        }
        String key=realKey(screen,s,p)+".detail931";
        SharedPreferences.Editor edit=prefs(c).edit();
        if(pass&&Policy.detailPass931(p.rate,motion,full,stability))
            edit.putFloat(key+".fps",(float)motion).putFloat(key+".stability",(float)stability)
                .putLong(key+".at",System.currentTimeMillis()).remove(key+".rejectedAt");
        else edit.remove(key+".fps").remove(key+".stability").remove(key+".at")
            .putLong(key+".rejectedAt",System.currentTimeMillis());
        // Separate near-maximum proof from the older strict (97% of
        // reference) detail decision; every new harmful/slow session revokes it.
        String near=realKey(screen,s,p)+".near933";
        edit.putLong(near+".at",System.currentTimeMillis());
        if(pass&&Policy.nearPass933(p.rate,motion,full,stability))
            edit.putFloat(near+".fps",(float)motion).putFloat(near+".full",(float)full)
                .putFloat(near+".stability",(float)stability);
        else edit.remove(near+".fps").remove(near+".full").remove(near+".stability");
        // Retain every clean exact direct measurement, including poor
        // cadence, as evidence for the next global decision.
        String shared=autoKey934(screen,s,p);
        edit.putLong(shared+".at",System.currentTimeMillis());
        if(pass){
            edit.putFloat(shared+".motion",(float)motion).putFloat(shared+".full",(float)full)
                .putFloat(shared+".stability",(float)stability).putBoolean(shared+".cadence254",true).remove(shared+".promotionHold252");
            String scoped=autoTrialSession934(screen,s)+".hold252";
            if(stability<.90)edit.putLong(scoped,System.currentTimeMillis());
            else if(stability>=.95)edit.remove(scoped);
        }else edit.remove(shared+".motion").remove(shared+".full").remove(shared+".stability").remove(shared+".cadence254").remove(shared+".cadence252");
        edit.apply();
    }
    static void deferDetailTrial252(Context c,Screen screen,Settings s,Choice p){
        if(s.mode==AUTO&&s.autoOptimize&&p.hardware){
            long now=System.currentTimeMillis();
            SharedPreferences.Editor edit=prefs(c).edit().putLong(autoTrialSession934(screen,s)+".hold252",now);
            if(!p.rotated)edit.putLong(autoKey934(screen,s,p)+".promotionHold252",now);
            edit.apply();
        }
    }
    static void markDetailTrial931(Context c,Screen screen,Settings s,Choice p){
        long now=System.currentTimeMillis();
        prefs(c).edit().putLong(detailTrialKey931(screen,s,p),now)
            .putLong(autoKey934(screen,s,p)+".trial",now).putLong(autoTrialSession934(screen,s),now).apply();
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
            advice="Foreground animation slowed during GPU capture. Auto will evaluate a lower-impact direct hardware path.";
        }else if(!p.rotated&&harmful){
            edit.remove(impact+".until").putLong(impact+".trialAt",now);
            advice="Direct capture also slowed foreground animation. Next preset selection uses this measured impact.";
        }else{
            advice="No substantial foreground slowdown measured in this test. This profile remains eligible.";
        }
        edit.apply();return advice;
    }
    // The same short-lived limit applies to the preview and actual capture.
    static long pressureStamp(Context c,Settings s,Screen screen,long now){
        if(!s.autoOptimize || s.mode==CUSTOM)return 0;
        return Policy.activePressure(s.autoOptimize,now,prefs(c).getLong(screen.key(s)+".pressureAt",0));
    }
    static int requested(Context c, Settings s, Screen screen) {
        int wanted=s.mode==CUSTOM&&s.fps!=0?s.fps:screen.maxHz;
        if(s.mode==CUSTOM)return wanted;
        if(s.mode==AUTO)wanted=Policy.smoothCeiling(wanted,s.route==2,0,Policy.migrateRate943(s.smoothLimit));
        SharedPreferences p=prefs(c);
        String key=screen.key(s);
        int learned=pressureStamp(c,s,screen,System.currentTimeMillis())!=0
                ?p.getInt(key+".limit943",0):0;
        return Policy.ceiling943(wanted,s.load,s.mode==QUALITY,learned);
    }
    static int requestedSide(Context c,Settings s,Screen screen){
        int edge=Math.min(screen.width,screen.height);
        if(s.small())return Policy.smallEdge(edge);
        if(s.lock()!=0)return s.lock();
        if(s.mode==AUTO){
            SharedPreferences p=prefs(c);String key=screen.key(s);
            int ceiling=pressureStamp(c,s,screen,System.currentTimeMillis())!=0?p.getInt(key+".smoothEdge921",0):0;
            return Policy.autoEdge941(edge,ceiling,s.load);
        }
        if(s.mode==MAX)return edge;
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
        String oldId946(Screen screen){return formatId(screen,bits,fixed,directOnly,smoothGpu)+(throughput?".rate917":"");}
        String id(Screen screen){return oldId946(screen)+(neutral946?".neutral946":"");}
        String geometryKey(Screen screen){
            return "geometry912."+Build.FINGERPRINT+"."+screen.width+"x"+screen.height+"."+name+"."+mime+"."+w+"x"+h+"."+rate+"."+rotated+"."+natural;
        }
        int liveStartVariant255=-1;
        int variant(int attempt){
            int first=liveStartVariant255>=0?liveStartVariant255:preferred>=0?preferred:configured>=0?configured:setupVariant947>=0?setupVariant947:probe?1:0;
            if(attempt==0)return first;
            if(liveStartVariant255<0 && preferred<0 && configured<0 && setupVariant947<0 && probe)return attempt==1?2:0;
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
        double number(MediaFormat f,String k){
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
        boolean fixed,directOnly,smoothGpu,throughput,nativeRejected,neutral946;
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
            if(pref.getInt(memoryKey(screen)+".setup947.variant",-1)==variant)
                edit.remove(memoryKey(screen)+".setup947.variant").remove(memoryKey(screen)+".setup947.at");
            edit.apply();blockedMask|=1<<variant;
        }
        // Compatibility evidence, not a performance preference. Never use it
        // to choose codec, size, fps or bitrate.
        long reorderHint(Context c,Screen screen,int variant){
            String key=memoryKey(screen)+".reorder241."+variant;
            SharedPreferences pref=prefs(c);long now=System.currentTimeMillis();
            return CustomCheck947.fresh(now,pref.getLong(key+".at",0),2592000000L)?
                Math.max(0,Math.min(500000,pref.getLong(key,0))):0;
        }
        void rememberReorder(Context c,Screen screen,int variant,long backward){
            String key=memoryKey(screen)+".reorder241."+variant;
            prefs(c).edit().putLong(key,Math.max(1,Math.min(500000,backward)))
                .putLong(key+".at",System.currentTimeMillis()).apply();
        }
        // Runtime loss before the first frame is temporary, not proof the
        // requested dimensions are impossible. Only avoid the exact variant.
        static final long RUNTIME_HOLD254_MS=120000L;
        String runtimeKey254(Screen screen,int v){return memoryKey(screen)+".runtime254."+v;}
        String liveKey255(Screen screen){return memoryKey(screen)+".liveStart255";}
        void liveStarted255(Context c,Screen screen,int v){
            if(v>=0&&v<=2)prefs(c).edit().putInt(liveKey255(screen)+".variant",v)
                .putLong(liveKey255(screen)+".at",System.currentTimeMillis()).apply();
        }
        void runtimeFailure254(Context c,Screen screen,int v){
            if(v<0||v>2)return;
            SharedPreferences pref=prefs(c);
            SharedPreferences.Editor edit=pref.edit().putLong(runtimeKey254(screen,v),System.currentTimeMillis()+RUNTIME_HOLD254_MS);
            if(pref.getInt(id(screen),-1)==v)edit.remove(id(screen));
            if(pref.getInt(memoryKey(screen)+".ok",-1)==v)edit.remove(memoryKey(screen)+".ok");
            if(pref.getInt(memoryKey(screen)+".setup947.variant",-1)==v)
                edit.remove(memoryKey(screen)+".setup947.variant").remove(memoryKey(screen)+".setup947.at");
            if(pref.getInt(liveKey255(screen)+".variant",-1)==v)
                edit.remove(liveKey255(screen)+".variant").remove(liveKey255(screen)+".at");
            edit.apply();
        }
        void configured(Context c,Screen screen,int variant){
            SharedPreferences.Editor edit=prefs(c).edit().putInt(memoryKey(screen)+".ok",variant).remove(memoryKey(screen)+".fail"+variant).remove(runtimeKey254(screen,variant));
            if(hardware)edit.putBoolean(geometryKey(screen),true);
            edit.apply();
        }
        void reuseCustomStart260(Context c,Screen screen,Settings s,boolean tuning){
            if(tuning||s.mode!=MAX||!s.nativeFirst||!s.autoOptimize||!hardware||unverifiedHardware||!probe||fixed||
                    !neutral946||!(s.load==0||s.load==3&&s.maxWarmSafe261&&!rotated))return;
            SharedPreferences pref=prefs(c);
            // Keep Max's own higher bitrate if its exact format already
            // configured. For an unlisted route, look for an actual Custom
            // first-frame proof at the same component, MIME, visible/coded
            // geometry, rate, color and bitrate. Never transfer FPS history.
            if(pref.getInt(memoryKey(screen)+".ok",-1)>=0||pref.getInt(id(screen),-1)>=0)return;
            int maxRequest=bits;
            int prior=Math.max(minBits,Math.min(maxBits,Policy.bitrate(w,h,rate,hevc(),true)));
            if(prior>maxRequest)return;
            bits=prior;
            long now=System.currentTimeMillis();
            int variant=pref.getInt(liveKey255(screen)+".variant",-1);
            if(variant<0||variant>2||
               !CustomCheck947.fresh(now,pref.getLong(liveKey255(screen)+".at",0),s.load==3?900000L:86400000L)||
               pref.getInt(memoryKey(screen)+".ok",-1)!=variant||
               Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+variant,0))||
               Policy.cooldown(now,pref.getLong(runtimeKey254(screen,variant),0))){
                bits=maxRequest;return;
            }
            reusedCustomStart260=true;liveStartVariant255=variant;
            qualityRatio*=prior/(double)Math.max(1,maxRequest);
        }
        void loadMemory(Context c,Screen screen,Settings s,boolean tuning){
            SharedPreferences pref=prefs(c);
            configured=pref.getInt(memoryKey(screen)+".ok",-1);
            if(neutral946){
                String migrated=memoryKey(screen)+".migrated946";
                if(!pref.getBoolean(migrated,false)){
                    int oldPreferred=pref.getInt(oldId946(screen),-1);
                    int oldConfigured=pref.getInt("learn10."+oldId946(screen)+".ok",-1);
                    if(oldPreferred>=0||oldConfigured>=0){
                        SharedPreferences.Editor migrate=pref.edit().putBoolean(migrated,true)
                            .putBoolean(memoryKey(screen)+".priorGeometry946",true);
                        // Compatible and basic variants did not request realtime
                        // hints. Their exact setup is unchanged; Enhanced is not.
                        if(preferred<0&&oldPreferred>0&&oldPreferred<=2){preferred=oldPreferred;migrate.putInt(id(screen),preferred);}
                        if(configured<0&&oldConfigured>0&&oldConfigured<=2){configured=oldConfigured;migrate.putInt(memoryKey(screen)+".ok",configured);}
                        migrate.apply();
                    }
                }
                compatibilityHint=pref.getBoolean(memoryKey(screen)+".priorGeometry946",false);
            }
            if(s.mode==CUSTOM){
                long now947=System.currentTimeMillis();
                setupVariant947=CustomCheck947.cachedVariant(pref,screen,this,now947);
                if(setupVariant947>=0)compatibilityHint=true;
                customCooling946=Policy.customCooldown946(now947,pref.getLong(memoryKey(screen)+".customTrial946",0));
            }
            if(s.mode==MAX&&s.nativeFirst&&!tuning&&probe&&configured<0&&preferred<0&&w==screen.width&&h==screen.height){
                long now=System.currentTimeMillis();
                nativeRejected=Policy.rejected938(now,pref.getLong(memoryKey(screen)+".reject938",0))||
                    neutral946&&Policy.rejected938(now,pref.getLong("learn10."+oldId946(screen)+".reject938",0));
            }
            // Prior Custom/Quality geometry success is a compatibility hint,
            // not a copied test result or live FPS. Retry the actual Smooth
            // low-impact format at its own bitrate. This also recovers exact
            // high-refresh sizes omitted from the vendor capability table.
            if(s.mode==AUTO&&hardware&&probe){
                int detailBits=Math.max(minBits,Math.min(maxBits,Policy.bitrate(w,h,rate,hevc(),true)));
                String old=formatId(screen,detailBits,false,false,false);
                int priorBits=Math.max(minBits,Math.min(maxBits,Policy.bitrate(w,h,rate,hevc(),false)));
                String oldSmooth=formatId(screen,priorBits,false,false,false);
                String priorFormat=formatId(screen,priorBits,false,directOnly,smoothGpu);
                compatibilityHint=pref.getBoolean(geometryKey(screen),false)||
                        pref.getInt(priorFormat,-1)>=0||pref.getInt("learn10."+priorFormat+".ok",-1)>=0||pref.getInt(old,-1)>=0||
                        pref.getInt("learn10."+old+".ok",-1)>=0||pref.getInt(oldSmooth,-1)>=0||
                        pref.getInt("learn10."+oldSmooth+".ok",-1)>=0;
            }
            // OFF retains codec compatibility and recent setup failures, not performance history.
            if(s.autoOptimize||s.mode==CUSTOM){
                if(Policy.recent(System.currentTimeMillis(),pref.getLong(realKey(screen,s,this)+".factorAt",0)))liveFactor=Math.max(.45,Math.min(1.08,pref.getFloat(realKey(screen,s,this)+".factor",1f)));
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
                if(s.mode!=CUSTOM&&realAge>=0&&realAge<=(s.mode==AUTO&&pref.getBoolean(real+".short919",false)?300000L:1800000L)){
                    liveMeasured=pref.getFloat(real+".fps",0);
                    if(s.mode!=CUSTOM){
                        liveStability=Math.max(.60,Math.min(1.,pref.getFloat(real+".stability",1f)));
                        liveLong931=!pref.getBoolean(real+".short919",false);
                        actualTail944=liveLong931&&pref.contains(real+".stability");
                        if(actualTail944){
                            motion95=pref.getFloat(real+".motion95",0);
                            motion99=pref.getFloat(real+".motion99",0);
                        }
                    }
                }
                if(s.mode==AUTO){
                    long now931=System.currentTimeMillis(),age931=now931-pref.getLong(real+".detail931.at",0);
                    if(age931>=0&&age931<=604800000L){
                        detailFps931=pref.getFloat(real+".detail931.fps",0);
                        detailStability931=pref.getFloat(real+".detail931.stability",0);
                    }
                    long rejected931=pref.getLong(real+".detail931.rejectedAt",0);
                    detailRejected931=rejected931>0&&now931>=rejected931&&now931-rejected931<1800000L;
                    long last931=Math.max(pref.getLong(detailTrialKey931(screen,s,this),0),
                        pref.getLong(smartKey(screen,s)+".detailTrial931."+edge()+"."+rate,0));
                    detailCooldown931=last931>0&&now931>=last931&&now931-last931<1800000L;
                    loadBracket932(pref,screen,s);
                    loadGlobal934(pref,screen,s);
                }
                long measuredAge=System.currentTimeMillis()-pref.getLong(memoryKey(screen)+".measuredAt",0);
                observedFps=measuredAge>=0&&measuredAge<=2592000000L?pref.getFloat(memoryKey(screen)+".measured",0f):0f;
                pinned=s.mode!=CUSTOM && id(screen).equals(pref.getString(smartKey(screen,s)+".id",""));
            }
            long now=System.currentTimeMillis();
            if(s.mode==CUSTOM){
                if(preferred>=0&&Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+preferred,0)))preferred=-1;
                if(configured>=0&&Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+configured,0)))configured=-1;
                for(int i=0;i<3;i++)if(Policy.cooldown(now,pref.getLong(runtimeKey254(screen,i),0)))blockedMask|=1<<i;
                if(preferred>=0&&(blockedMask&(1<<preferred))!=0)preferred=-1;
                if(configured>=0&&(blockedMask&(1<<configured))!=0)configured=-1;
                if(setupVariant947>=0&&(blockedMask&(1<<setupVariant947))!=0)setupVariant947=-1;
                int live=pref.getInt(liveKey255(screen)+".variant",-1);
                if(live>=0&&live<=2&&(blockedMask&(1<<live))==0&&
                        !Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+live,0))&&
                        CustomCheck947.fresh(now,pref.getLong(liveKey255(screen)+".at",0),86400000L))
                    liveStartVariant255=live;
            }
            if(!tuning && s.mode!=CUSTOM)for(int i=0;i<3;i++){
                if(Policy.cooldown(now,pref.getLong(memoryKey(screen)+".fail"+i,0))||
                    s.mode==MAX&&Policy.cooldown(now,pref.getLong(runtimeKey254(screen,i),0)))blockedMask|=1<<i;
            }
        }
        void loadBracket932(SharedPreferences pref,Screen screen,Settings s){
            if(s.mode!=AUTO||!hardware||rotated||(configured<0&&preferred<0))return;
            long now=System.currentTimeMillis(),latestMotion=0,latestProof=0,latestReject=0;
            double proofFps=0,proofStability=0;
            long latestNear=0;
            // All these Smooth direct routes use the same direct codec format
            // at identical geometry, name, MIME, rate, bitrate and color.
            // Route is a selection preference, not a new encoder profile.
            for(int route:new int[]{0,1,2,3,4,6,Policy.DIRECT_540,Policy.DIRECT_600,Policy.DIRECT_640}){
                for(int limit:s.smoothLimit==0||s.smoothLimit==rate?new int[]{0,rate}:new int[]{s.smoothLimit,0,rate}){
                    Settings copy=new Settings(s);copy.route=route;copy.smoothLimit=limit;
                    String k=realKey(screen,copy,this);
                    long at=pref.getLong(k+".at",0);
                    if(at>latestMotion&&now>=at&&now-at<=86400000L&&!pref.getBoolean(k+".short919",false)){
                        double fps=pref.getFloat(k+".fps",0),stability=pref.getFloat(k+".stability",0);
                        if(fps>0&&stability>0){latestMotion=at;bracketFps932=fps;bracketStability932=stability;}
                    }
                    long pass=pref.getLong(k+".detail931.at",0),reject=pref.getLong(k+".detail931.rejectedAt",0);
                    if(pass>latestProof&&now>=pass&&now-pass<=604800000L){
                        latestProof=pass;proofFps=pref.getFloat(k+".detail931.fps",0);proofStability=pref.getFloat(k+".detail931.stability",0);
                    }
                    if(reject>latestReject&&now>=reject&&now-reject<1800000L)latestReject=reject;
                    // Latest exact-profile decision wins across equivalent locks.
                    // A newer failed session invalidates older successful evidence.
                    long nearAt=pref.getLong(k+".near933.at",0);
                    long decision=Math.max(pass,reject);
                    long latest=Math.max(nearAt,Math.max(at,decision));
                    if(latest>latestNear&&latest<=now){
                        latestNear=latest;nearFps933=nearFull933=nearStability933=0;
                        if(nearAt==latest&&now-nearAt<=86400000L){
                            double m=pref.getFloat(k+".near933.fps",0),f=pref.getFloat(k+".near933.full",0),
                                v=pref.getFloat(k+".near933.stability",0);
                            if(Policy.nearPass933(rate,m,f,v)){nearFps933=m;nearFull933=f;nearStability933=v;}
                        }else if(decision==latest&&!pref.getBoolean(k+".short919",false)){
                            double m=pref.getFloat(k+".fps",0),v=pref.getFloat(k+".stability",0);
                            if(Policy.nearLegacy933(at,decision,now,m,v,rate)){nearFps933=m;nearStability933=v;}
                        }
                    }
                }
            }
            if(latestReject>latestProof){detailRejected931=true;detailFps931=detailStability931=0;}
            else if(latestProof>0){
                detailFps931=proofFps;detailStability931=proofStability;
                detailRejected931=false;
            }
        }
        void loadGlobal934(SharedPreferences pref,Screen screen,Settings s){
            if(s.mode!=AUTO||!hardware||rotated)return;
            long now=System.currentTimeMillis();String k=autoKey934(screen,s,this);
            long at=pref.getLong(k+".at",0),trial=pref.getLong(k+".trial",0);
            autoTried934=trial>0&&now>=trial&&now-trial<=86400000L;
            if(at>0&&now>=at&&now-at<=86400000L){
                autoKnown934=true;
                // Older scores remain usable for ranking, not new upward trials
                // until a current trustworthy measurement proves cadence.
                autoFresh934=Policy.currentPromotionProof252(pref.getBoolean(k+".cadence254",false),
                    pref.getLong(k+".promotionHold252",0),now);
                autoMotion934=pref.getFloat(k+".motion",0);
                autoFull934=pref.getFloat(k+".full",0);autoStability934=pref.getFloat(k+".stability",0);
            }else if(nearFps933>0){
                autoKnown934=true;autoMotion934=nearFps933;autoFull934=nearFull933;autoStability934=nearStability933;
            }else if(bracketFps932>0){
                // Old unqualified/slow profile is a stop signal, not positive proof.
                autoKnown934=true;
            }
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
            f.setInteger(KEY_I_FRAME_INTERVAL,2);
            if((variant<2||directOnly) && Build.VERSION.SDK_INT>=29 && !rotated && (displayHz>rate || !hardware || rate==30))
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
                // Request only the configured throughput, without boosting priority.
                // Variant 1 omits this hint if a vendor rejects it.
                // No explicit real-time or operating-rate boosts on any
                // recorder route. KEY_FRAME_RATE still carries exact intent.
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

    // A vendor performance point or conservative measured range is a codec
    // capacity estimate, not a guarantee about game/rendering performance.
    static boolean detailReserve931(MediaCodecInfo.VideoCapabilities v,int w,int h,int rate){
        int goal=(int)Math.ceil(rate*1.20);
        if(Build.VERSION.SDK_INT>=29)try{
            List<MediaCodecInfo.VideoCapabilities.PerformancePoint> points=v.getSupportedPerformancePoints();
            if(points!=null){
                MediaCodecInfo.VideoCapabilities.PerformancePoint needed=
                    new MediaCodecInfo.VideoCapabilities.PerformancePoint(w,h,goal);
                for(MediaCodecInfo.VideoCapabilities.PerformancePoint point:points)if(point.covers(needed))return true;
            }
        }catch(RuntimeException ignored){}
        try{
            android.util.Range<Double> r=v.getAchievableFrameRatesFor(w,h);
            return r!=null&&r.getLower()>=goal;
        }catch(RuntimeException ignored){return false;}
    }
    static boolean basicCustom(Settings s,Screen screen){
        return screen.maxHz>=Policy.MIN_CAPTURE&&(s.fps==0||s.fps>=Policy.MIN_CAPTURE)&&Policy.customWithinDisplay(s.side,s.fps,Math.min(screen.width,screen.height),screen.maxHz);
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
    static String targetReason(Context c,Settings s,Screen display,Plan plan){
        if(s.mode==CUSTOM)return "User-selected settings";
        if(s.mode==AUTO&&(s.small()||s.lock()>0||s.route==2))return "Saved capture restriction · "+ROUTES[s.route]+". Advanced → Capture method.";
        if(plan==null||plan.candidates.isEmpty())return "No matching profile";
        Choice first=plan.candidates.get(0);
        int wanted=requested(c,s,display);
        if(!first.hardware)return "Hardware capture unavailable";
        int top=s.mode==QUALITY?Math.min(display.maxHz,60):display.maxHz;
        if(s.mode==AUTO)top=Policy.smoothCeiling(top,s.route==2,0,s.smoothLimit);
        if(s.mode==AUTO && s.load!=2){
            int nativeEdge=Math.min(display.width,display.height);
            int edge=requestedSide(c,s,display);
            if(edge<Policy.autoEdge941(nativeEdge,0,s.load)){
                String fps=wanted>=top?"":s.load==1?" · Battery saver 60 fps":" · "+wanted+" fps";
                return "Recent recording overload · temporary "+edge+"p limit"+fps;
            }
            if(s.load==3 && edge<Policy.autoEdge941(nativeEdge,0,0) && wanted>=top)
                return "Heat or memory pressure · temporary "+edge+"p limit";
        }
        if(wanted<top){
            if(s.load==2)return "Severe heat · let the device cool";
            if(s.load==1&&wanted==60)return "Battery saver · 60 fps limit";
            return "Recent recording overload · temporary "+wanted+" fps limit";
        }
        if(first==plan.discovery||first==plan.detailTrial||!Policy.trusted(first))return "Encoder trial · actual output depends on setup";
        if(first.rate<wanted){
            if(s.mode==MAX&&s.load==3&&first.rate==display.hz)return "Moderate resources · higher detail at current display cadence.";
            if(s.mode==MAX&&s.nativeFirst)return "Max prefers native detail when cadence is competitive. Real output depends on motion and load.";
            if(s.mode==QUALITY)return "Best supported detail · lower encoder rate selected";
            return "Encoder support and prior performance favor a lower target";
        }
        if(s.mode==AUTO&&top<display.maxHz)return "Auto frame rate limit · "+top+" fps";
        if(s.mode==QUALITY&&wanted==60)return "Quality prioritizes detail up to 60 fps";
        return "Display and encoder target · actual FPS depends on motion";
    }
    static final class Plan {
        final List<Choice> candidates;
        final String diagnostics;
        final List<Choice> all;
        final Choice discovery,detailTrial;
        Plan(List<Choice> choices,List<Choice> all,String summary,Choice discovery){this(choices,all,summary,discovery,null);}
        Plan(List<Choice> choices,List<Choice> all,String summary,Choice discovery,Choice detailTrial){candidates=choices;this.all=all;diagnostics=summary;this.discovery=discovery;this.detailTrial=detailTrial;}
    }
    static Plan list(Context c, Settings s, Screen screen){return list(c,s,screen,false);}
    static Plan list(Context c, Settings s, Screen screen,boolean tuning) {
        Plan base=list(c,s,screen,tuning,s.mode==AUTO);
        if(tuning||s.mode==CUSTOM||!s.autoOptimize||base.candidates.isEmpty())return base;
        Choice lead=base.candidates.get(0);
        if(lead==base.discovery||lead==base.detailTrial)return base;
        Choice measured=Policy.measuredRoute(base.candidates,lead,s.effectiveCodec()==0);
        boolean repeat=measured==lead;
        if(repeat)measured=repeatedRoute(c,screen,s,base,lead);
        if(measured==lead)return base;
        List<Choice> order=new ArrayList<>(base.candidates);
        order.remove(measured);order.add(0,measured);
        return new Plan(order,base.all,base.diagnostics+(repeat?"\nThree-session comparison · ":"\n")+"Measured Direct · same dimensions and target, prior route retained. "+measured.description(),base.discovery,base.detailTrial);
    }
    static Plan list(Context c,Settings s,Screen screen,boolean tuning,boolean enforceSmooth) {
        boolean impact=lowImpact(c,screen,s);
        StringBuilder bounds938=new StringBuilder();
        List<Choice> all=new ArrayList<>(),discover=new ArrayList<>(),nativePool=new ArrayList<>(),warmStarts261=new ArrayList<>();
        Set<String> seenConfigurations=new HashSet<>();
        int maxSide=requestedSide(c,s,screen);
        int target=requested(c,s,screen);
        int nativeSide=Math.min(screen.width,screen.height);
        boolean reusePrior260=s.mode==MAX&&s.nativeFirst&&s.autoOptimize&&
            (s.load==0||s.load==3&&s.maxWarmSafe261)&&!tuning&&
            pressureStamp(c,s,screen,System.currentTimeMillis())==0;
        boolean detail=s.mode==QUALITY || s.mode==CUSTOM;
        boolean critical=s.criticalOnce&&s.mode==CUSTOM&&!tuning&&maxSide<=480&&target==30;
        if((target<Policy.MIN_CAPTURE&&!critical)||target>screen.maxHz)
            return new Plan(new ArrayList<>(),all,"Unavailable: minimum 60 fps, display or thermal constraint",null);
        int[] rates=s.mode==CUSTOM?new int[]{target}:Policy.captureRates943(rateCeiling(s,screen),target);
        for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if(!info.isEncoder() || (Build.VERSION.SDK_INT>=29 && info.isAlias()))continue;
            boolean hw=hardware(info);
            if(!hw)continue;
            if(s.direct()&&Build.VERSION.SDK_INT>=29&&!verifiedHardware(info))continue;
            if(!Policy.allowRoute(s.mode==AUTO,s.direct(),hw,false))continue;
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
                    if(s.mode==MAX&&hw&&bounds938.length()<600)try{
                        bounds938.append("\n").append(info.getName()).append(" reported width × height limits ")
                            .append(v.getSupportedWidths().getUpper()).append(" × ").append(v.getSupportedHeights().getUpper())
                            .append(" · native shape listed ").append(v.isSizeSupported(screen.width,screen.height));
                    }catch(RuntimeException ignored){}
                    int[] allowed=rates;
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
                    int[] sizes=s.mode==CUSTOM||s.lock()!=0||s.small()?new int[]{limit}:enforceSmooth?Policy.autoSizes941(nativeSide,limit):Policy.sizes(nativeSide,limit);
                    for(int side:sizes) {
                        double scale=Math.min(1.0,side/(double)nativeSide);
                        int rawW=(int)Math.round(screen.width*scale),rawH=(int)Math.round(screen.height*scale);
                        int paths=!critical&&hw && screen.width<screen.height?2:1;
                        for(int path=0;path<paths;path++){
                            boolean rotate=path==1;
                            if(!Policy.allowRoute(s.mode==AUTO,s.direct(),hw,rotate))continue;
                            // Try exact even dimensions for direct hardware when the vendor
                            // metadata is unreliable; retain an aligned alternative if different.
                            int variants=hw?2:1;
                            for(int dim=0;dim<variants;dim++){
                                int cw=Policy.aligned(rotate?rawH:rawW,dim==1?2:alignW);
                                int ch=Policy.aligned(rotate?rawW:rawH,dim==1?2:alignH);
                                if(dim==1 && cw==Policy.aligned(rotate?rawH:rawW,alignW)&&ch==Policy.aligned(rotate?rawW:rawH,alignH))continue;
                                int w=rotate?ch:cw,h=rotate?cw:ch;
                                if(w<=0 || h<=0)continue;
                                if(enforceSmooth&&!Policy.autoSize941(s.route,w,h,screen.width,screen.height,maxSide))continue;
                                for(int rate:allowed){
                                    boolean advertised=false,rotatedBaseline=false,shape=false;
                                    try{
                                        shape=v.isSizeSupported(cw,ch);
                                        advertised=shape&&v.areSizeAndRateSupported(cw,ch,rate);
                                        if(tuning&&rotate&&shape&&hw&&rate>60)
                                            rotatedBaseline=v.areSizeAndRateSupported(cw,ch,60)||v.areSizeAndRateSupported(cw,ch,30);
                                    }catch(RuntimeException ignored){}
                                    Choice p=new Choice();
                                    p.shapeListed939=shape;p.name=info.getName();p.mime=mime;p.w=w;p.h=h;p.rate=rate;p.nominalEdge=side;
                                    p.hardware=hw;p.verifiedHardware=verifiedHardware(info);
                                    p.unverifiedHardware=hw&&Build.VERSION.SDK_INT>=29&&!p.verifiedHardware;p.rotated=rotate;p.lowImpact=impact;p.probe=!advertised;p.level=advertised?confidence(v,cw,ch,rate):0;
                                    if(enforceSmooth&&!tuning&&Policy.adaptiveRoute921(s.route)&&advertised&&hw&&!rotate&&p.edge()>480&&rate==rates[0])
                                        p.detailReserve931=detailReserve931(v,cw,ch,rate);
                                    p.directOnly=(s.reducedSession||critical||s.mode==AUTO)&&hw&&!rotate;
                                    p.smoothGpu=s.mode==AUTO&&hw&&rotate;
                                    p.throughput=false; // No recorder route explicitly raises codec priority.
                                    p.neutral946=s.mode!=AUTO&&hw;
                                    p.vbr=vbr;p.cbr=cbr;p.highProfile=high;p.natural=s.color==0;
                                    int budgetRate=p.pathFps>0?Math.min(rate,Math.max(24,5*(int)Math.ceil(p.pathFps/5))):rate;
                                    int desired=s.mbps>0&&(hw||s.mode==CUSTOM)?s.mbps*1000000:Policy.bitrate(w,h,budgetRate,hevc,Policy.detailBudget(s.mode==AUTO,hw,detail));
                                    if(enforceSmooth)desired=Policy.smoothBudget921(w,h,budgetRate,hevc);
                                    else if(s.mode==QUALITY&&hw)desired=Policy.detailBits941(w,h,budgetRate,hevc);
                                    else if(s.mode==MAX)desired=Policy.maxBits935(w,h,budgetRate,hevc);
                                    p.listed=advertised&&Policy.bitrateListed(s.mbps==0,desired,minBits,maxBits);
                                    p.fixed=s.mode==CUSTOM&&s.mbps>0;p.minBits=minBits;p.maxBits=maxBits;p.bits=s.mode==CUSTOM&&s.mbps>0?desired:Math.max(minBits,Math.min(maxBits,desired));
                                    p.qualityRatio=Math.min(1.,p.bits/(double)desired);
                                    if(reusePrior260)p.reuseCustomStart260(c,screen,s,tuning);
                                    p.preferred=prefs(c).getInt(p.id(screen),-1);
                                    p.loadMemory(c,screen,s,tuning);
                                    if(!tuning && (s.mode!=CUSTOM&&p.blockedMask==7||p.nativeRejected))continue;
                                    // A recent proven Direct route under moderate thermal load is
                                    // not a generic permit to increase workload. Keep it separate
                                    // until a safe fallback and a joint-score comparison exist.
                                    if(reusePrior260&&s.load==3&&p.reusedCustomStart260){
                                        if(seenConfigurations.add(p.id(screen)))warmStarts261.add(p);
                                        continue;
                                    }
                                    if(s.mode==MAX&&s.nativeFirst&&hw&&w==screen.width&&h==screen.height)
                                        nativePool.add(p);
                                    if(s.mode==MAX&&!tuning&&hw&&!rotate&&!advertised&&rate==target&&
                                            !Policy.trusted(p)&&p.blockedMask==0)discover.add(p);
                                    boolean explicitProbe=Policy.explicitProbe(s.mode==CUSTOM,hw,side,maxSide,rate,screen.maxHz);
                                    if(!advertised && p.preferred<0 && p.configured<0 && !p.compatibilityHint && !rotatedBaseline && !explicitProbe && !Policy.permitProbe(hw,rotate,side,maxSide,rate,rates[0],tuning)&&!Policy.strictTuneProbe(s.direct(),tuning,hw,rotate,side,maxSide,rate,rates[0])&&!(enforceSmooth&&Policy.adaptiveProbe921(hw,rotate,side,maxSide,rate,rates[0],tuning))){
                                        if(!tuning&&enforceSmooth&&hw&&!rotate&&rate==rates[0]&&(rate>60||Policy.adaptiveRoute921(s.route))&&
                                                (Policy.adaptiveRoute921(s.route)||s.route==Policy.DIRECT_720||Policy.intermediateDirect932(s.route)||s.small())&&seenConfigurations.add(p.id(screen)))discover.add(p);
                                        continue;
                                    }
                                    if(seenConfigurations.add(p.id(screen)))all.add(p);
                                }
                            }
                        }
                    }
                }catch(RuntimeException ignored){}
            }
        }
        Collections.sort(all,(a,b)->s.mode==AUTO?
                Policy.compareSmooth(a,b,s.effectiveCodec(),maxSide,rates[0]):s.mode==MAX?Policy.compareMax935(a,b,maxSide,rates[0]):
                s.mode==QUALITY?Policy.qualityOrder941(a,b,rates[0]):Policy.compareResolution(a,b,s.codec,rates[0]));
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
            diagnostic.append("\nCustom: size, rate and codec selection locked. Automatic bitrate. ").append(all.size()).append(" exact candidates; setup retries remain available. A recent runtime failure temporarily skips only its exact variant.");
        }
        if(enforceSmooth)diagnostic.append("\n").append(s.small()?"480p requested":s.lock()>0?"Locked "+s.lock()+"p":"Adaptive HD; native if smaller");
        else if(s.mode!=CUSTOM)diagnostic.append("\nPreset: resolution may adjust.");
        if(!tuning && (s.mode==MAX||s.mode==QUALITY) && !all.isEmpty()) {
            Choice top=all.get(0);
            for(int j=1;j<all.size();j++)if(Policy.preferDirect(all.get(j),top)){
                Choice direct=all.remove(j);all.add(0,direct);
                diagnostic.append("\nComparable direct path first; preserves resolution and target FPS.");break;
            }
        }
        if(s.mode==MAX)diagnostic.append("\nMax ranks resolution and estimated cadence together. Bitrate is limited by encoder range and pressure.");
        if(s.small())diagnostic.append("\n480p Direct · hardware surface · enhanced small-frame bitrate");
        if(s.direct())diagnostic.append("\nAuto direct hardware candidates only; no app GPU rotation or known software. Ceiling ").append(target).append(" fps.");
        if(s.mode==AUTO)diagnostic.append("\nAuto codec preference: ").append(CODECS[s.effectiveCodec()]);
        long now942=System.currentTimeMillis();
        boolean fresh942=Policy.canTry942(now942,prefs(c).getLong(smartKey(screen,s)+".discovery921",0),
                !tuning&&s.autoOptimize,s.load,pressureStamp(c,s,screen,now942)!=0);
        if(enforceSmooth){
            Choice balanced=null;
            if(Policy.adaptiveRoute921(s.route))
                balanced=Policy.motion943(all,Policy.fastHD942(all,Policy.balanced941(all,target),target),target,true);
            if(balanced==null){
                diagnostic.append("\n").append(Policy.ultraSmoothOrder921(all,rates[0],s.route));
                balanced=all.isEmpty()?null:all.get(0);
            }
            boolean recentPressure=pressureStamp(c,s,screen,now942)!=0;
            boolean forecast=Policy.recentForecast(now942,Policy.forecastAt);
            if(forecast)diagnostic.append("\nRecent thermal forecast · Auto trials deferred.");
            boolean adaptive=!tuning&&s.autoOptimize&&Policy.adaptiveRoute921(s.route)&&s.load==0&&!recentPressure;
            Choice winner=adaptive?Policy.autoLeader944(all,balanced,target):balanced;
            if(!tuning&&s.autoOptimize&&Policy.adaptiveRoute921(s.route))
                winner=Policy.equivalentDirect(all,winner);
            List<Choice> attempts=Policy.adaptiveAttempts921(all,s.direct());
            if(winner!=null){
                attempts.remove(winner);attempts.add(0,winner);
                if(balanced!=null&&winner!=balanced){attempts.remove(balanced);attempts.add(1,balanced);}
                if(attempts.size()>12)attempts=new ArrayList<>(attempts.subList(0,12));
            }
            Choice discovery=null,detailTrial=null;
            int measured=0;for(Choice q:all)if(Policy.actual944(q,target)>0)measured++;
            diagnostic.append("\nAuto unified plan · ").append(measured).append(" qualifying local Direct measurements.");
            if(winner!=null)diagnostic.append("\nSelected ").append(winner.description()).append(Policy.actual944(winner,target)>0?" · measured cadence and detail":" · capability/fallback estimate");
            long lastTrial=prefs(c).getLong(autoTrialSession934(screen,s),0),now=System.currentTimeMillis();
            boolean timingHold=Policy.promotionHold252(prefs(c).getLong(autoTrialSession934(screen,s)+".hold252",0),now);
            if(timingHold)diagnostic.append("\nRecent uneven or inconclusive motion · higher-workload trials deferred.");
            if(!forecast&&adaptive&&winner!=null&&Policy.actual944(winner,target)>0){
                if(lastTrial>0&&now>=lastTrial&&now-lastTrial<180000L)
                    diagnostic.append("\nNext profile checks temporarily cooled down.");
                else{
                    detailTrial=Policy.autoNext944(winner,all,discover,target);
                    if(timingHold&&Policy.increasesWork252(winner,detailTrial))detailTrial=null;
                    if(detailTrial!=null){attempts.remove(detailTrial);attempts.add(0,detailTrial);
                        diagnostic.append("\nOne bounded automatic Direct trial: ").append(detailTrial.description()).append("; selected profile remains fallback.");}
                    else diagnostic.append("\nNo eligible improvement trial (fresh motion, exact codec, prior results or capability constraints).");
                }
            }else if(!forecast&&!timingHold&&fresh942&&winner!=null&&Policy.adaptiveRoute921(s.route)){
                discovery=Policy.retry942(discover,winner,target,false);
            }
            if(!forecast&&!timingHold&&discovery==null&&detailTrial==null&&Policy.actual944(winner,target)==0&&
               !tuning&&s.autoOptimize&&s.load==0&&!recentPressure&&
               (prefs(c).getLong(smartKey(screen,s)+".discovery921",0)<=0||
                now-prefs(c).getLong(smartKey(screen,s)+".discovery921",0)>=300000L))
                discovery=Policy.adaptiveDiscovery921(all,discover,rates[0],s.route);
            if(discovery!=null){attempts.remove(discovery);attempts.add(0,discovery);
                diagnostic.append("\nOne higher-rate hardware setup discovery: ").append(discovery.description()).append("; prior route retained.");}
            if(recentPressure||s.load!=0)diagnostic.append("\nResource pressure: no experimental profiles.");
            else if(!adaptive)diagnostic.append("\nAutomatic learning disabled or explicit capture method.");
            if(attempts.size()>12)attempts=new ArrayList<>(attempts.subList(0,12));
            return new Plan(attempts,all,diagnostic.toString(),discovery,detailTrial);
        }
        if(s.mode==MAX)diagnostic.append(bounds938);
        if(s.mode==MAX&&s.nativeFirst){
            List<Choice> nativeList=Policy.native939(nativePool,screen.width,screen.height,target);
            List<Choice> ranked=new ArrayList<>(all);
            ranked.removeIf(p->p.w==screen.width&&p.h==screen.height);
            List<Choice> backup=Policy.selectionAttempts(ranked);
            Choice known=Policy.bestDirect939(ranked,nativeSide,target);
            Choice trial=null;
            if(!tuning&&s.load==0&&s.autoOptimize&&(known==null||known.edge()<Math.min(nativeSide,720))){
                trial=Policy.maxDirect936(ranked,discover,target);
                if(trial!=null&&trial.edge()>=nativeSide)trial=null;
            }
            if(!tuning&&s.load==0&&s.autoOptimize&&trial==null&&known!=null){
                SharedPreferences cache=prefs(c);
                long now=System.currentTimeMillis(),last=cache.getLong(smartKey(screen,s)+".discovery921",0);
                if(pressureStamp(c,s,screen,now)==0&&
                   (last<=0||now<last||now-last>=1800000L))
                    trial=Policy.nextDirect939(known,ranked,discover,nativeSide,target);
            }
            Choice fast=Policy.fastHD942(ranked,known!=null?known:backup.isEmpty()?null:backup.get(0),target);
            fast=Policy.motion943(ranked,fast,target,false);
            if(fast!=null&&fast.hardware&&!fast.rotated)known=fast;
            if(known!=null){backup.remove(known);backup.add(0,known);
                final Choice measuredBackup=known;
                int nativeBefore=nativeList.size();
                nativeList.removeIf(q->Policy.nativeSlow944(q,measuredBackup));
                if(nativeBefore!=nativeList.size())diagnostic.append("\nMax · measured unsustainable native candidates skipped; stable native candidates retained.");
            }
            if(fresh942&&trial==null&&!backup.isEmpty())trial=Policy.retry942(discover,backup.get(0),target,false);
            int nativeBeforeLoad=nativeList.size();
            if(!tuning&&s.load>0)nativeList.removeIf(q->!Policy.trusted(q));
            if(nativeBeforeLoad!=nativeList.size())
                diagnostic.append("\nUnverified native setups deferred by current resource load (not a configuration failure).");
            if(!tuning&&nativeList.isEmpty()&&s.load==3&&!backup.isEmpty()){
                Choice old=backup.get(0);
                Choice warm=Policy.warmMaxBackup945(ranked,old,screen.hz,target,s.load,s.nativeFirst);
                if(warm!=old){
                    backup.remove(warm);backup.add(0,warm);
                    diagnostic.append("\nModerate-load fallback at current ").append(screen.hz).append(" Hz: ").append(warm.description())
                        .append("; higher detail without increasing configured pixel rate.");
                }
                SharedPreferences cache=prefs(c);long now=System.currentTimeMillis();
                if(trial==null)trial=Policy.warmDirect945(ranked,discover,backup.get(0),nativeSide,screen.hz,target,s.load,
                    s.autoOptimize,pressureStamp(c,s,screen,now)!=0,now,
                    cache.getLong(smartKey(screen,s)+".discovery921",0));
                if(trial!=null)diagnostic.append("\nModerate load · one bounded Direct setup with compatible landscape evidence; ranked fallback retained.");
                else diagnostic.append("\nModerate load · no eligible Direct trial (compatibility, previous failures, pressure or cooldown).");
            }
            Choice detail256=null;
            if(!tuning&&(!backup.isEmpty()||trial!=null)){
                // Compare against the actual planned fallback, including
                // a speculative Direct discovery which otherwise preempts
                // the advertised 864p/60-class resolution.
                Choice planned=trial!=null?trial:backup.get(0);
                Choice higherDetail256=Policy.maxDetailFallback260(ranked,planned,target,s.load,
                    pressureStamp(c,s,screen,System.currentTimeMillis())!=0);
                if(higherDetail256!=planned){
                    detail256=higherDetail256;backup.remove(higherDetail256);backup.add(0,higherDetail256);
                    diagnostic.append("\nMax Native-first: higher supported detail within workload budget · ").append(higherDetail256.description());
                }
            }
            if(trial!=null){
                backup.remove(trial);
                // A speculative smaller profile cannot preempt the selected
                // native-first detail fallback; keep it as an alternative.
                backup.add(detail256!=null&&trial.edge()<detail256.edge()?Math.min(1,backup.size()):0,trial);
            }
            if(!tuning&&!backup.isEmpty()){
                Choice base261=backup.get(0);
                List<Choice> motionCandidates261=new ArrayList<>(ranked);motionCandidates261.addAll(warmStarts261);
                boolean pressure261=pressureStamp(c,s,screen,System.currentTimeMillis())!=0;
                Choice motion261=Policy.maxMotionDetail261(motionCandidates261,base261,target,screen.hz,s.load,
                        s.maxWarmSafe261,pressure261,Policy.recentForecast(System.currentTimeMillis(),Policy.forecastAt));
                if(motion261!=base261){
                    backup.remove(motion261);backup.add(0,motion261);
                    diagnostic.append("\nMax · jointly ranked detail and cadence; prior setup retained. ").append(motion261.description())
                        .append(motion261.reusedCustomStart260?" · exact previous live-start format, FPS unverified":"");
                }
            }
            if(!nativeList.isEmpty()||!backup.isEmpty()){
                List<Choice> plan=new ArrayList<>();
                // Keep each competitive native setup, but do not let a
                // lower-FPS native fallback preempt a better proven
                // quality/cadence combination simply because it is native.
                for(Choice nativeOption261:nativeList){
                    if(!tuning&&!backup.isEmpty()){
                        Choice motionFirst261=Policy.maxMotionDetail261(backup,nativeOption261,target,screen.hz,s.load,
                            s.maxWarmSafe261,pressureStamp(c,s,screen,System.currentTimeMillis())!=0,
                            Policy.recentForecast(System.currentTimeMillis(),Policy.forecastAt));
                        if(motionFirst261!=nativeOption261){
                            plan.add(motionFirst261);backup.remove(motionFirst261);
                            diagnostic.append("\nMax · measured or live-start-evidenced faster setup wins joint score; native alternatives retained. ").append(motionFirst261.description())
                            .append(motionFirst261.reusedCustomStart260?" · compatible bitrate, current FPS unverified":"");
                        }
                    }
                    plan.add(nativeOption261);
                }
                plan.addAll(backup);
                diagnostic.append("\nMax · Native first.");
                if(nativeList.isEmpty())diagnostic.append(" No eligible native setup at this moment. Check capability, current load and cooldown reasons above.");
                for(Choice p:nativeList)diagnostic.append("\n").append(p.description())
                    .append(Policy.trusted(p)?" · listed or configured":" · unverified");
                if(!backup.isEmpty())diagnostic.append("\nSetup fallback: ").append(backup.get(0).description())
                    .append(backup.get(0).reusedCustomStart260?" · recent exact live-start format, compatible bitrate; current FPS unverified":backup.get(0)==trial?" · direct discovery":backup.get(0)==known?" · direct hardware":" · ranked");
                if(known!=null)diagnostic.append(String.format(Locale.US,
                    "\nDirect fallback %dp @ %d · recent output %.1f fps · stability %.2f (0 fps means unmeasured)",
                    known.edge(),known.rate,known.liveMeasured,known.liveStability));
                return new Plan(plan,tuning?plan:all,diagnostic.toString(),trial);
            }
        }
        if(s.mode==MAX&&!tuning&&!all.isEmpty()){
            List<Choice> attempts=Policy.selectionAttempts(all);
            Choice lead=Policy.motion943(all,Policy.fastHD942(all,all.get(0),target),target,false);
            attempts.remove(lead);attempts.add(0,lead);
            diagnostic.append(String.format(Locale.US,"\nMax leader %dp @ %d %s · estimate %.1f fps",
                lead.edge(),lead.rate,lead.rotated?"GPU":"direct",Policy.sustainableRate(lead)));
            SharedPreferences pref=prefs(c);
            long now=System.currentTimeMillis(),last=pref.getLong(smartKey(screen,s)+".discovery921",0);
            Choice probe=null;
            if(s.load==0&&s.autoOptimize&&pressureStamp(c,s,screen,now)==0&&
                    (last<=0||now<last||now-last>=1800000L))
                probe=Policy.maxDirect936(all,discover,target);
            if(probe==null&&fresh942)probe=Policy.retry942(discover,lead,target,false);
            if(probe!=null){
                attempts.remove(probe);attempts.add(0,probe);
                diagnostic.append("\nOne unverified direct setup attempt: ").append(probe.description())
                    .append(". Ranked fallback retained.");
            }
            return new Plan(attempts,all,diagnostic.toString(),probe);
        }
        if(s.mode==CUSTOM&&!tuning&&!all.isEmpty()){
            List<Choice> attempts=Policy.selectionAttempts(all);
            // A recently confirmed real-start route is stronger evidence
            // than a configuration-only Direct probe. Keep exact settings.
            Choice live=null;
            for(Choice p:all)if(p.hardware&&p.liveStartVariant255>=0&&
                    (live==null||live.rotated&&!p.rotated))live=p;
            if(live!=null){
                attempts.remove(live);attempts.add(0,live);
                diagnostic.append("\nCustom recent live start confirmed: ").append(live.description()).append(" · variant ").append(live.liveStartVariant255);
                return new Plan(attempts,all,diagnostic.toString(),null);
            }
            Choice old=attempts.isEmpty()?null:attempts.get(0),direct=Policy.customDirect946(all,old),trial=null;
            if(direct!=null&&direct!=old){
                attempts.remove(direct);attempts.add(0,direct);
                // A new unverified Direct setup gets only one attempt before
                // the original exact GPU profile. No added synthetic preflight.
                if(direct.configured<0&&direct.preferred<0)trial=direct;
                diagnostic.append("\nCustom exact Direct-first: ").append(direct.description())
                    .append("; exact prior GPU fallback retained.");
            }
            return new Plan(attempts,all,diagnostic.toString(),trial);
        }
        return new Plan(s.mode==AUTO?Policy.smoothAttempts(all,s.direct()):Policy.selectionAttempts(all),all,diagnostic.toString(),null);
    }
}
