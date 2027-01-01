package com.hakunaalabs.screenrecorder.prototype;

import java.util.*;
import java.util.regex.*;

final class Policy {
    static final int MIN_CAPTURE=60;
    // Missing metadata is common. Treat 59.94 as the normal 60 Hz family.
    static boolean belowFloor943(double fps){return fps>0&&fps<MIN_CAPTURE-.5;}
    static int migrateRate943(int value){return value>0&&value<MIN_CAPTURE?MIN_CAPTURE:value;}
    // A hot session needs explicit consent. An emergency report disables the
    // action until fresh readings have remained below critical for three seconds.
    // One gate per app process, shared across activities, sheets and service.
    static final HeatGate231 emergencyGate=new HeatGate231(false);
    static final class HeatGate231 {
        private boolean hold;
        private long since=-1,last=-1;
        HeatGate231(boolean blocked){hold=blocked;}
        synchronized boolean pending(){return hold;}
        synchronized boolean ready(int status,long now){
            if(status<0||status>=5){hold=true;since=-1;last=now;return false;}
            if(!hold)return true;
            if(since<0||now<last||now-last>1600)since=now;
            last=now;
            if(now-since<3000)return false;
            hold=false;return true;
        }
    }
    static String heatName231(int heat){
        switch(heat){
            case 0:return "Normal";
            case 1:return "Light";
            case 2:return "Moderate";
            case 3:return "Severe";
            case 4:return "Critical";
            case 5:return "Emergency";
            case 6:return "Shutdown";
            default:return "Unavailable";
        }
    }
    static int lightVariant231(int known,int attempt){
        int first=known>=0&&known<=2?known:1;
        return attempt==0?first:first==2?1:2;
    }
    static int lightSide227(int edge){return Math.min(480,edge)&~1;}
    static boolean startAllowed227(int status,boolean confirmed,boolean benchmark){
        return status<3||status==3&&confirmed&&!benchmark;
    }
    static boolean startAllowed232(int status,boolean light,boolean critical,boolean benchmark){
        if(status>=5||critical&&(!light||benchmark)||light&&status<0)return false;
        if(status==4)return critical;
        return startAllowed227(status,light,benchmark);
    }
    static boolean stop232(int status,boolean critical){
        return status>=5||status==4&&!critical;
    }
    static boolean lightRoute227(Candidate p){return lightRoute232(p,false);}
    static boolean lightRoute232(Candidate p,boolean critical){
        return p.hardware&&!p.rotated&&p.rate==(critical?30:60)&&p.edge()<=480&&
            (!p.probe||p.preferred>=0||p.configured>=0||p.setupVariant947>=0);
    }
    static int resource943(int heat,boolean saver,boolean memory){
        return heat>=3?2:saver?1:heat==2||memory?3:0;
    }
    static int ceiling943(int wanted,int load,boolean quality,int learned){
        if(wanted<MIN_CAPTURE||load==2)return 0;
        int cap=quality||load==1?MIN_CAPTURE:wanted;
        return learned>=MIN_CAPTURE?Math.min(cap,learned):cap;
    }
    static int[] captureRates943(int hz,int target){
        if(hz<MIN_CAPTURE||target<MIN_CAPTURE)return new int[0];
        int[] ladder=rates(hz,target);int n=0;
        while(n<ladder.length&&ladder[n]>=MIN_CAPTURE)n++;
        return Arrays.copyOf(ladder,n);
    }
    // Compare delivery before the old HD early return. Keep HD whenever
    // similar motion is available. A faster 640p route must earn its place.
    static <T extends Candidate> T motion943(List<T> all,T base,int ceiling,boolean allow640){
        if(base==null)return null;
        double baseline=sustainableRate(base),best=baseline;
        T pick=base;
        for(T p:all){
            if(!p.hardware||p.rotated||p.unverifiedHardware||p.benchImpact||!trusted(p)||
               p.rate>ceiling||p.rate<MIN_CAPTURE||p.edge()<(allow640?640:720)||p.blockedMask!=0||
               p.qualityRatio<.9||p.liveFactor<.85||p.liveStability<.85)continue;
            double speed=sustainableRate(p);
            if(speed<baseline*(p.edge()<720?1.40:1.12))continue;
            if(speed>best){best=speed;pick=p;}
        }
        return pick;
    }
    // v0.9.44: one Auto planner. Compare exact local motion evidence
    // over the entire allowed geometry range, not only the old HD band.
    static boolean safeDirect944(Candidate p,int target){
        return p!=null&&p.hardware&&!p.unverifiedHardware&&!p.rotated&&!p.benchImpact&&
            p.rate>=MIN_CAPTURE&&p.rate<=target&&p.blockedMask!=7&&p.qualityRatio>=.85&&
            p.liveFactor>=.80&&(!p.benchKnown||p.benchRetention>=.95&&p.benchJank<=.04);
    }
    static double actual944(Candidate p,int target){
        if(!safeDirect944(p,target)||!p.autoKnown934||p.configured<0&&p.preferred<0||
           !Double.isFinite(p.autoMotion934)||!Double.isFinite(p.autoFull934)||!Double.isFinite(p.autoStability934)||
           p.autoMotion934<p.rate*.45||p.autoMotion934>p.rate*1.15||
           p.autoStability934<.65||p.autoStability934>1.)return 0;
        double motion=Math.min(p.rate,p.autoMotion934);
        if(p.autoFull934>=p.autoMotion934*.75)motion=Math.min(motion,p.autoFull934/.90);
        return motion*p.autoStability934*Math.min(1.,p.liveFactor);
    }
    static double autoUtility944(Candidate p,int target){
        double speed=actual944(p,target);
        if(speed<=0)return 0;
        // Cadence first, with diminishing spatial gain and a modest
        // workload penalty only when a measured profile is under pressure.
        double detail=Math.pow(Math.max(1.,p.edge()/480.),.65);
        return speed*detail*Math.sqrt(p.qualityRatio);
    }
    static <T extends Candidate> T autoLeader944(List<T> all,T fallback,int target){
        T fastest=null;double top=0;
        for(T p:all){double speed=actual944(p,target);
            if(speed>top){fastest=p;top=speed;}}
        if(fastest==null)return fallback;
        // Poor evidence is not proof that an unmeasured, capable fallback
        // is slower. Keep its metadata-ranked option available.
        if(top<target*.55&&fallback!=null&&actual944(fallback,target)==0)return fallback;
        T best=fastest;double utility=autoUtility944(fastest,target);
        for(T p:all){
            double speed=actual944(p,target);
            if(speed<top*.82||p.autoStability934<Math.max(.87,fastest.autoStability934-.10)||
               fastest.benchKnown&&(!p.benchKnown||p.benchRetention<fastest.benchRetention-.025||p.benchJank>fastest.benchJank+.02))continue;
            if(autoUtility944(p,target)>utility){best=p;utility=autoUtility944(p,target);}
        }
        return best;
    }
    static boolean untried944(Candidate p,int target){
        return safeDirect944(p,target)&&!p.autoKnown934&&!p.autoTried934&&!p.detailCooldown931&&
            p.blockedMask==0&&!p.benchKnown&&p.liveFactor>=.95;
    }
    static <T extends Candidate> T autoNext944(T base,List<T> all,List<T> probes,int target){
        if(base==null||!base.autoFresh934||actual944(base,target)<=0||base.benchKnown)return null;
        List<T> candidates=new ArrayList<>(all);candidates.addAll(probes);
        boolean weak=base.autoMotion934<base.rate*.94||base.autoStability934<.94;
        // Improve cadence at same size before asking a slower route to
        // process more pixels. Compare at most one family at each size/rate.
        if(weak){
            boolean compared=false;
            for(T q:candidates)if(safeDirect944(q,target)&&q.w==base.w&&q.h==base.h&&q.rate==base.rate&&
                q.hevc()!=base.hevc()&&(q.autoKnown934||q.autoTried934))compared=true;
            if(!compared)for(T q:candidates)if(untried944(q,target)&&q.w==base.w&&q.h==base.h&&q.rate==base.rate&&q.hevc()!=base.hevc())return q;
        }
        if(base.autoMotion934<base.rate*.90||base.autoStability934<.90)return null;
        if(base.rate<target){
            for(T q:candidates)if(untried944(q,target)&&q.rate==target&&q.w==base.w&&q.h==base.h&&
                q.hevc()==base.hevc()&&Objects.equals(q.name,base.name))return q;
            return null;
        }
        int tier=Integer.MAX_VALUE;
        for(T q:candidates)if(safeDirect944(q,target)&&q.rate==base.rate&&q.hevc()==base.hevc()&&
            Objects.equals(q.name,base.name)&&tier932(q)>tier932(base)&&q.edge()<=base.edge()*1.25)
            tier=Math.min(tier,tier932(q));
        if(tier==Integer.MAX_VALUE)return null;
        T step=null;
        for(T q:candidates){
            if(!safeDirect944(q,target)||q.rate!=base.rate||q.hevc()!=base.hevc()||!Objects.equals(q.name,base.name)||
               tier932(q)!=tier||q.edge()<=base.edge()||q.edge()>base.edge()*1.25)continue;
            if(q.autoKnown934||q.autoTried934||q.detailCooldown931)return null;
            if(untried944(q,target)&&(step==null||trusted(q)&&!trusted(step)||trusted(q)==trusted(step)&&
                Math.abs(q.edge()-tier)<Math.abs(step.edge()-tier)))step=q;
        }
        return step;
    }
    // Native-first remains a user preference. Only skip a native profile
    // with recent measured severe shortfall AND a demonstrably good Direct
    // fallback. A stable native 60 fps stays eligible.
    static boolean nativeSlow944(Candidate p,Candidate backup){
        return backup!=null&&!backup.rotated&&backup.liveLong931&&backup.actualTail944&&backup.liveMeasured>0&&backup.liveStability>=.90&&
            p.liveLong931&&p.actualTail944&&p.liveMeasured>0&&(p.liveMeasured<p.rate*.78||p.liveStability<.80)&&
            sustainableRate(backup)>sustainableRate(p)*1.15;
    }
    static boolean negotiatedMismatch944(int requested,double reported){
        return Double.isFinite(reported)&&reported>0&&Math.abs(reported-requested)>.5;
    }
    static boolean oldRate944(int rate){return rate>0&&rate<MIN_CAPTURE;}
    static final class ThermalGuard944 {
        long criticalSince=-1;
        boolean stop(long now,int status){
            if(status>=5)return true;
            if(status<4){criticalSince=-1;return false;}
            if(criticalSince<0||now<criticalSince)criticalSince=now;
            return now-criticalSince>=5000;
        }
    }
    // v0.9.45: when moderate resources and the active display is slower
    // than its advertised maximum, Max Native-first must not select a
    // smaller high-rate GPU route just for a nominal target. Use at least
    // the active cadence, and never increase the configured pixel workload.
    // Native-first must remain detail-first when native configuration is
    // unavailable. Higher spatial tier at a lower reliable frame rate is
    // eligible only if configured pixel workload does not increase. Balanced
    // mode, hot/pressure cases and measured unstable routes remain unchanged.
    static <T extends Candidate> T maxDetailFallback256(List<T> all,T base,int target,int load,boolean pressure){
        if(base==null||!base.hardware||load!=0||pressure)return base;
        T best=base;
        for(T p:all){
            if(!p.hardware||p.unverifiedHardware||p.benchImpact||!trusted(p)||p.blockedMask!=0||
                p.rate<MIN_CAPTURE||p.rate>target||p.edge()<=base.edge()||
                p.qualityRatio<.90||p.liveFactor<.85||p.liveStability<.85||
                sustainableRate(p)<MIN_CAPTURE*.80||pixelRate(p)>pixelRate(base))continue;
            // Avoid promoting an unverified geometry hint over a working
            // fallback; configuration or advertised support must exist.
            if(p.probe&&p.configured<0&&p.preferred<0)continue;
            if(p.edge()>best.edge()||p.edge()==best.edge()&&
                    (sustainableRate(p)>sustainableRate(best)||sustainableRate(p)==sustainableRate(best)&&best.rotated&&!p.rotated))best=p;
        }
        return best;
    }
    // Max Native-first: detail should not be permanently lost because
    // metadata omits a portrait setup or because a 120 Hz panel is active
    // at its full rate. A real prior exact live start is compatibility
    // evidence, not a guarantee of sustained FPS or game performance.
    static <T extends Candidate> T maxDetailFallback260(List<T> all,T base,int target,int load,boolean pressure){
        if(base==null||!base.hardware||pressure||(load!=0&&load!=3))return base;
        T best=base;
        double basePixels=pixelRate(base);
        for(T p:all){
            if(!p.hardware||p.unverifiedHardware||p.benchImpact||!trusted(p)||p.blockedMask!=0||
                p.rate<MIN_CAPTURE||p.rate>target||p.edge()<=base.edge()||
                p.qualityRatio<(p.reusedCustomStart260?.78:.90)||p.liveFactor<.85||p.liveStability<.85||
                sustainableRate(p)<MIN_CAPTURE*.80)continue;
            if(p.probe&&p.configured<0&&p.preferred<0&&!p.reusedCustomStart260)continue;
            // Moderate load never increases raw pixel throughput. In normal
            // conditions a *real exact start* may justify a bounded increase;
            // advertised-only paths keep the previous equal/lower workload
            // rule. Do not broaden the cold planner's speculative workload.
            double cap=load==3?basePixels:p.reusedCustomStart260?basePixels*1.50:basePixels;
            if(pixelRate(p)>cap||pixelRate(p)>basePixels&&p.rate>base.rate)continue;
            if(p.edge()>best.edge()||p.edge()==best.edge()&&
                (sustainableRate(p)>sustainableRate(best)||
                sustainableRate(p)==sustainableRate(best)&&best.rotated&&!p.rotated))best=p;
        }
        return best;
    }
    // Max compares spatial quality with sustainable cadence, rather than
    // preferring a fixed size or the highest encoder metadata number.
    // Only a fresh real Direct startup proof can justify a larger warm
    // workload when replacing a rotated route. Such proof is compatibility
    // evidence; it is never counted as measured FPS.
    static <T extends Candidate> T maxMotionDetail261(List<T> all,T base,int target,int active,int load,
            boolean warmSafe,boolean pressure,boolean forecast){
        if(base==null||!base.hardware||pressure||forecast||(load!=0&&load!=3))return base;
        T best=base;
        double basePixels=pixelRate(base),baseFps=sustainableRate(base);
        double baselineScore=maxJoint261(base,target),bestScore=baselineScore;
        for(T p:all){
            if(p==base||!p.hardware||p.unverifiedHardware||p.benchImpact||!trusted(p)||p.blockedMask!=0||
               p.rate<MIN_CAPTURE||p.rate>target||load==3&&p.rate>active||p.edge()<base.edge()*.72||
               p.qualityRatio<(p.reusedCustomStart260?.78:.90)||p.liveFactor<.85||
               p.liveMeasured>0&&p.liveStability<.82||
               p.probe&&p.configured<0&&p.preferred<0&&!p.reusedCustomStart260)continue;
            // Do not lower visible detail merely because a vendor lists a
            // larger FPS number. A real startup or measured capture on a
            // smaller profile can earn the trade-off through the joint score.
            if(p.edge()<base.edge()&&!p.reusedCustomStart260&&
                (p.liveMeasured<=0||p.liveStability<.85))continue;
            if(p.rate<=base.rate&&p.liveMeasured<=0)continue;
            double fps=sustainableRate(p);
            if(fps<MIN_CAPTURE*.80||fps<baseFps*1.12)continue;
            boolean warmDirect=load==3&&warmSafe&&base.rotated&&!p.rotated&&p.reusedCustomStart260;
            // No extra throughput for a warm speculative profile, and no
            // expansion on memory/battery or thermal-forecast restrictions.
            double cap=warmDirect?basePixels*1.50:load==0&&p.reusedCustomStart260?basePixels*1.50:basePixels;
            if(pixelRate(p)>cap)continue;
            double score=maxJoint261(p,target);
            if(score>baselineScore*1.02&&score>bestScore){
                best=p;bestScore=score;
            }
        }
        return best;
    }
    static double maxJoint261(Candidate p,int target){
        double motion=Math.min(target,sustainableRate(p));
        // A lower spatial tier must earn its place with substantially better
        // motion. Direct route gets a modest tie advantage, not fake FPS.
        return Math.pow(p.edge(),1.10)*motion*Math.sqrt(Math.max(.01,p.qualityRatio))*(p.rotated?.94:1.);
    }
    static <T extends Candidate> T warmMaxBackup945(List<T> all,T base,int active,int target,int load,boolean nativeFirst){
        if(base==null||load!=3||!nativeFirst||active<MIN_CAPTURE||active>=target)return base;
        T best=base;
        for(T p:all){
            if(!p.hardware||p.unverifiedHardware||p.benchImpact||!trusted(p)||p.blockedMask!=0||
               p.rate<active||p.rate>active||p.edge()<base.edge()||p.qualityRatio<.90||p.liveFactor<.85||
               sustainableRate(p)<active*.80||pixelRate(p)>pixelRate(base))continue;
            // An established good Direct profile is preferable to a
            // comparable rotated route. Resolution still wins otherwise.
            if(p.edge()>best.edge()||p.edge()==best.edge()&&best.rotated&&!p.rotated||
               p.edge()==best.edge()&&p.rotated==best.rotated&&p.rate==active&&best.rate!=active)best=p;
        }
        return best;
    }
    // One low-workload Direct setup with independent landscape evidence is
    // reasonable at moderate load; do NOT try an unlisted native shape or
    // increase pixel throughput, or retry a previously failed option.
    static <T extends Candidate> T warmDirect945(List<T> ranked,List<T> probes,T fallback,
                  int nativeEdge,int active,int target,int load,boolean enabled,boolean pressure,long now,long last){
        if(load!=3||!enabled||pressure||fallback==null||!fallback.rotated||!fallback.hardware||
            fallback.benchKnown||fallback.benchImpact||active<MIN_CAPTURE||
            last>0&&now>=last&&now-last<180000L)return null;
        int cadence=Math.min(target,active);
        List<T> choices=new ArrayList<>(ranked);choices.addAll(probes);
        T best=null;
        for(T p:choices){
            if(!p.hardware||p.unverifiedHardware||p.rotated||p.benchImpact||p.benchKnown||
               !p.probe||trusted(p)||p.blockedMask!=0||p.rate!=cadence||p.edge()>=nativeEdge||
               p.edge()<Math.min(720,fallback.edge())||p.edge()>fallback.edge()||
               p.qualityRatio<.90||p.liveFactor<.95||p.liveMeasured>0||p.observedFps>0||
               pixelRate(p)>pixelRate(fallback))continue;
            // Evidence is exact geometry in landscape on this same component.
            // It is not proof portrait will configure, hence one attempt only.
            boolean landscape=false;
            for(T q:ranked)if(q.hardware&&q.rotated&&!q.probe&&!q.benchImpact&&q.blockedMask==0&&
                q.w==p.w&&q.h==p.h&&q.rate>=cadence&&q.hevc()==p.hevc()&&Objects.equals(q.name,p.name)){
                landscape=true;break;}
            if(!landscape)continue;
            if(best==null||p.edge()>best.edge()||p.edge()==best.edge()&&p.hevc()==fallback.hevc()&&best.hevc()!=fallback.hevc())best=p;
        }
        return best;
    }
    // Custom preserves exact settings. Prefer a proven direct route, or
    // one bounded same-tuple Direct setup ahead of an established GPU route.
    static <T extends Candidate> T customDirect946(List<T> ranked,T base){
        if(base==null||!base.rotated||!base.hardware)return base;
        T best=null;
        for(T p:ranked){
            if(!p.hardware||p.unverifiedHardware||p.rotated||p.benchImpact||p.blockedMask!=0||
               p.w!=base.w||p.h!=base.h||p.rate!=base.rate||p.qualityRatio<.85||
               p.customCooling946&&p.configured<0&&p.preferred<0||
               p.observedFps>0&&p.observedFps<p.rate*.80)continue;
            boolean proven=p.configured>=0||p.preferred>=0||p.setupVariant947>=0||!p.probe;
            // Unlisted portrait geometry needs evidence from the same encoder,
            // not an inference from a different codec/component.
            boolean matching=trusted(base)&&Objects.equals(p.name,base.name)&&p.hevc()==base.hevc()&&p.bits==base.bits;
            if(!proven&&!matching)continue;
            if(best==null||proven&&best.probe&&best.configured<0&&best.preferred<0||
               p.preferred>=0&&best.preferred<0||p.configured>=0&&best.configured<0&&best.preferred<0)best=p;
        }
        return best!=null?best:base;
    }
    static boolean customCooldown946(long now,long at){return at>0&&now>=at&&now-at<1800000L;}
    // A recent overload should protect the immediate retry, not govern
    // an entire play session after the device has recovered.
    static long activePressure(boolean enabled,long now,long at){
        return enabled && recent942(now,at) ? at : 0;
    }
    static boolean recent942(long now,long at){return at>0&&now>=at&&now-at<120000L;}
    static int cap942(int hz,int load,boolean quality,int learned){
        int top=quality?Math.min(hz,60):hz;
        if(load==2)top=Math.min(top,30);
        if(load==1)top=Math.min(top,60);
        if(learned>=24)top=Math.min(top,learned);
        return top;
    }
    static boolean canTry942(long now,long last,boolean enabled,int load,boolean pressure){
        return enabled&&load==0&&!pressure&&(last<=0||now<last||now-last>=180000);
    }
    static boolean directTrial942(Candidate p,int rate){
        return p.hardware&&!p.rotated&&!p.unverifiedHardware&&p.probe&&!trusted(p)
            &&p.rate==rate&&!p.benchImpact&&!p.benchKnown&&p.blockedMask==0&&
            p.qualityRatio>=.90&&p.liveFactor>=.98&&p.liveMeasured<=0&&p.observedFps<=0;
    }
    // Allow one configure attempt where portrait rate metadata is incomplete.
    // Keep the selected hardware leader immediately behind it, even on failure.
    static <T extends Candidate> T retry942(List<T> choices,T lead,int target,boolean quality){
        if(lead==null||!lead.hardware||lead.rate>=target||lead.benchImpact||
            lead.benchKnown&&lead.benchRetention<.95)return null;
        T best=null;
        for(T p:choices){
            if(!directTrial942(p,target))continue;
            if(quality){
                if(p.w!=lead.w||p.h!=lead.h||!p.shapeListed939&&
                   !(p.name.equals(lead.name)&&p.hevc()==lead.hevc()&&!lead.rotated&&trusted(lead)))continue;
            }else{
                if(target<=60||p.edge()<720||p.edge()>864||p.edge()>lead.edge()&&lead.edge()>=720)continue;
                if(p.edge()>720&&!p.shapeListed939)continue;
            }
            if(best==null||p.edge()<best.edge()||p.edge()==best.edge()&&
                (p.shapeListed939&&!best.shapeListed939||p.shapeListed939==best.shapeListed939&&!p.hevc()&&best.hevc()))best=p;
        }
        return best;
    }
    static <T extends Candidate> T fastHD942(List<T> choices,T current,int target){
        if(current!=null&&current.rate>=target*.80&&sustainableRate(current)>=target*.72)return current;
        T best=current;
        for(T p:choices){
            if(!p.hardware||p.unverifiedHardware||p.rotated||!trusted(p)||p.benchImpact||
                p.blockedMask!=0||p.liveFactor<.85||p.qualityRatio<.90||p.edge()<720||p.rate>target||
                sustainableRate(p)<Math.min(target,60)*.80)continue;
            if(best==null||sustainableRate(p)>sustainableRate(best)*1.18||
               p.rate>best.rate&&sustainableRate(p)>=sustainableRate(best)*1.08)best=p;
        }
        return best;
    }
    // Live constraints are sampled outside the codec loop. No model-specific tables.
    static int load941(int thermal,boolean saver,boolean memory){
        if(thermal>=3)return 2;
        return thermal>=2||saver||memory?1:0;
    }
    static int ceiling941(int wanted,int load,boolean quality,int learned){
        int limit=load==2?30:load==1?60:240;
        if(quality)limit=Math.min(60,limit);
        if(learned>=24)limit=Math.min(limit,learned);
        return Math.min(wanted,limit);
    }
    static int autoEdge941(int nativeEdge,int prior,int load){
        return Math.min(nativeEdge,Math.min(prior>0?Math.max(480,prior):1080,load==0?1080:720));
    }
    static boolean autoSize941(int route,int w,int h,int sw,int sh,int cap){
        if(!adaptiveRoute921(route)||cap<=720)return smoothSize921(route,w,h,sw,sh,cap);
        return w>0&&h>0&&w<=sw&&h<=sh&&Math.min(w,h)>=480&&Math.min(w,h)<=Math.min(1080,cap)
            &&Math.abs(w*(double)sh/h/sw-1.)<=.015;
    }
    static int[] autoSizes941(int nativeEdge,int cap){
        if(cap<=720)return smoothSizes921(nativeEdge,cap);
        TreeSet<Integer> sizes=new TreeSet<>(Collections.reverseOrder());
        for(int v:smoothSizes921(nativeEdge,720))sizes.add(v);
        for(int v:new int[]{864,1080,cap})if(v<=cap&&v<=nativeEdge)sizes.add(aligned(v,2));
        int[] out=new int[sizes.size()];int i=0;for(int v:sizes)out[i++]=v;return out;
    }
    static int detailBits941(int w,int h,int fps,boolean hevc){
        return (int)Math.min(160000000L,bitrate(w,h,fps,hevc,true)*6L/5);
    }
    static int qualityOrder941(Candidate a,Candidate b,int target){
        int c=Boolean.compare(b.hardware,a.hardware);
        if(c==0)c=Integer.compare(b.edge(),a.edge());
        if(c==0)c=Boolean.compare(a.benchImpact,b.benchImpact);
        if(c==0)c=Boolean.compare(trusted(b),trusted(a));
        if(c==0)c=Boolean.compare(b.qualityRatio>=.90,a.qualityRatio>=.90);
        if(c==0)c=Integer.compare(fpsBand(sustainableRate(b)),fpsBand(sustainableRate(a)));
        if(c==0)c=Boolean.compare(a.rotated,b.rotated);
        return c!=0?c:compareResolution(a,b,0,target);
    }
    // Prefer an HD profile with useful delivery. Beyond 60 fps, extra
    // motion has diminishing value. Penalize speculative pixel throughput.
    static double balance941(Candidate p,int target){
        if(!p.hardware||p.unverifiedHardware||!trusted(p)||p.benchImpact||p.qualityRatio<.80||
           p.liveFactor<.75||p.edge()<720||p.rate>target||p.blockedMask==7)return 0;
        double speed=Math.min(target,sustainableRate(p));
        if(speed<Math.min(40,target)*.78)return 0;
        double motion=Math.min(speed,60)+.36*Math.max(0,speed-60);
        double cost=(double)p.w*p.h*p.rate/1000000.;
        double detail=Math.pow(Math.min(1080,p.edge())/720.,.68);
        double confidence=p.liveMeasured>0?1.14:p.benchKnown?1.07:1.;
        double budget=p.liveMeasured>0&&p.liveStability>=.92?185:108;
        return motion*detail*confidence*Math.sqrt(p.qualityRatio)*(p.rotated?.82:1.)/
                (1+Math.max(0,cost-budget)/360.);
    }
    static <T extends Candidate> T balanced941(List<T> all,int target){
        T best=null;double top=0;
        for(T p:all){
            double score=balance941(p,target);
            if(score>top){top=score;best=p;}
        }
        return best;
    }
    static <T extends Candidate> List<T> retries941(List<T> all,T best){
        ArrayList<T> out=new ArrayList<>();out.add(best);
        T alternate=null,lower=null,light=null;
        for(T p:all){
            if(p==best||!trusted(p)||p.benchImpact||!p.hardware||p.edge()<720||p.blockedMask==7)continue;
            if(p.w==best.w&&p.h==best.h&&p.rate==best.rate&&p.hevc()!=best.hevc()&&alternate==null)alternate=p;
            if(p.w==best.w&&p.h==best.h&&p.rate<best.rate&&(lower==null||p.rate>lower.rate))lower=p;
            if(!p.rotated&&p.edge()==720&&p.rate<=60&&(light==null||p.rate>light.rate))light=p;
        }
        for(T p:Arrays.asList(alternate,lower,light))if(p!=null&&!out.contains(p))out.add(p);
        for(T p:selectionAttempts(all))if(out.size()<12&&!out.contains(p))out.add(p);
        return out;
    }
    static boolean fresh941(long age,String prior,String now){
        return age>=0&&age<45000&&now.equals(prior);
    }
    static int[] rates(int hz, int target) {
        int cap = Math.min(hz, target == 0 ? hz : target);
        TreeSet<Integer> choices = new TreeSet<>(Collections.reverseOrder());
        choices.add(cap);
        for (int f : new int[]{144,120,100,96,90,80,72,60,48,45,40,30,24}) {
            if (f <= cap && (f == 60 || f == 30 || hz % f == 0 || (hz >= 120 && (f == 90 || f == 120 || f == 144)))) choices.add(f);
        }
        int[] rates = new int[choices.size()];
        int i = 0;
        for (int rate : choices) rates[i++] = rate;
        return rates;
    }

    static int aligned(int raw, int alignment) {
        return raw / Math.max(2, alignment) * Math.max(2, alignment);
    }

    // Bits per pixel at 60 Hz. Motion prediction benefits from closer frames above 60.
    static int bitrate(int w, int h, int fps, boolean hevc, boolean quality) {
        // Screen text and fast games need more bits than ordinary camera video.
        // Budget real delivered cadence where known. HEVC uses fewer bits for
        // comparable detail. Hardware Smooth and Quality share the detail budget.
        double effective = Math.min(fps, 60) + .70 * Math.max(0, fps - 60);
        double bpp = quality ? (hevc ? .13 : .18) : (hevc ? .09 : .13);
        return (int)Math.round(Math.max(2000000, Math.min(w * (double)h * effective * bpp, 160000000)));
    }

    static final int DIRECT_480=3, LOCK_720=4, LOCK_1080=5, DIRECT_720=6, DIRECT_1080=7, DIRECT_864=8, DIRECT_540=9, DIRECT_600=10, DIRECT_640=11;
    static boolean hdDirect(int route){return route==DIRECT_720||route==DIRECT_1080||route==DIRECT_864;}
    static boolean intermediateDirect932(int route){return route==DIRECT_540||route==DIRECT_600||route==DIRECT_640;}
    static boolean strictDirect(int route){return (route>=1 && route<=DIRECT_480)||hdDirect(route)||intermediateDirect932(route);}
    static boolean requestThroughput(int route,Candidate p){
        return hdDirect(route)&&p.hardware&&!p.unverifiedHardware&&!p.rotated&&!p.probe&&p.rate>60;
    }
    static int upgradeRoute(int old,boolean migrated){
        return !migrated && old==DIRECT_480?0:old;
    }
    static int lockEdge(int route){
        return route==DIRECT_540?540:route==DIRECT_600?600:route==DIRECT_640?640:route==LOCK_720||route==DIRECT_720?720:route==LOCK_1080||route==DIRECT_1080?1080:route==DIRECT_864?864:0;
    }
    static boolean smoothSize(int route,int w,int h,int sw,int sh){
        if(w<=0||h<=0||sw<=0||sh<=0||w>sw||h>sh)return false;
        if(route==DIRECT_480)return smallShape(w,h,sw,sh);
        int edge=Math.min(w,h),lock=lockEdge(route);
        if(lock!=0 && edge!=lock)return false;
        if(edge<aligned(Math.min(720,Math.min(sw,sh)),2))return false;
        return Math.abs(w*(double)sh/h/sw-1.)<=.015;
    }

    // Protect one low-load direct retry and one alternative orientation.
    // Preserve the chosen leader and never manufacture a driver configuration.
    static <T extends Candidate> List<T> hdAttempts(List<T> ranked,boolean strict){
        List<T> out=smoothAttempts(ranked,strict);
        if(out.isEmpty())return out;
        T leader=out.get(0);
        List<T> plan=new ArrayList<>();
        plan.add(leader);
        for(boolean rotate:new boolean[]{false,true}){
            if(strict&&rotate)continue;
            T safe=null;
            for(T p:ranked){
                if(!p.hardware||p.rotated!=rotate||p.benchImpact||p.rate>60||p.rate<24)continue;
                if(safe==null||retryRank(p)<retryRank(safe))safe=p;
            }
            if(safe!=null&&!plan.contains(safe))plan.add(safe);
        }
        // Preserve two fast alternatives before conservative attempts.
        int at=1;
        for(T p:out)if(p.rate>60 && trusted(p) && !p.benchImpact && !plan.contains(p) && at<3)
            plan.add(at++,p);
        for(T p:out)if(plan.size()<12&&!plan.contains(p))plan.add(p);
        return plan;
    }
    static int retryRank(Candidate p){
        return (trusted(p)?0:100000)+(p.level<0?20000:0)+(p.rate==60?0:p.rate==30?5000:10000)+p.edge();
    }
    static int smallEdge(int nativeEdge){return Math.min(nativeEdge,480);}
    static int smallBudget(int w,int h,int rate,boolean hevc){
        // Keep fine text legible after scaling. Even this higher per-pixel
        // budget stays below the normal 720p budget for the same aspect ratio.
        return (int)Math.round(bitrate(w,h,rate,hevc,true)*(hevc?1.30:4./3.));
    }
    static boolean mayRecover(boolean smooth,int edge,boolean clean,boolean heavy){
        return clean && !heavy && (smooth || edge>=700);
    }
    static boolean smallShape(int w,int h,int nativeW,int nativeH){
        int edge=smallEdge(Math.min(nativeW,nativeH));
        return Math.min(w,h)==aligned(edge,2) && Math.abs(w*(double)nativeH/h/nativeW-1.)<=.015;
    }

    // A short edge of zero means the actual screen, including nonstandard sizes.
    static int[] sizes(int nativeSide, int limit) {
        int cap = limit == 0 ? nativeSide : Math.min(nativeSide, limit);
        TreeSet<Integer> options = new TreeSet<>(Collections.reverseOrder());
        options.add(cap);
        for (int side : new int[]{1440, 1200, 1080, 960, 900, 864, 800, 720, 640, 540, 480})
            if (side < cap) options.add(side);
        int[] result = new int[options.size()];
        int i=0;
        for (int size : options) result[i++]=size;
        return result;
    }

    // A forecast can defer exploratory work, never rate-limit or deny capture.
    static volatile long forecastAt;
    static final class Forecast {
        int near;
        boolean watch;
        float peak=-1;
        boolean sample(float value){
            if(!Float.isFinite(value)||value<0){near=0;return watch=false;}
            peak=Math.max(value,peak);
            near=value>=.85f?Math.min(2,near+1):0;
            if(value>=1||near>=2)watch=true;
            else if(value<.75f)watch=false;
            return watch;
        }
    }
    static boolean recentForecast(long now,long then){
        return then>0&&then<=now&&now-then<120000;
    }
    static class Candidate {
        double motion95,motion99;
        boolean tailMeasured(){
            return actualTail944&&liveLong931&&liveMeasured>0&&liveMeasured<=rate*1.15&&
                motion95>0&&motion99>=motion95&&Double.isFinite(motion99);
        }
        int w,h,rate,level,bits,minBits,nominalEdge;
        double qualityRatio=1.;
        boolean hardware,rotated,probe,shapeListed939,reusedCustomStart260;
        int preferred=-1,configured=-1,blockedMask;
        boolean pinned,lowImpact,benchImpact,benchKnown,compatibilityHint,unverifiedHardware;
        double benchFps,benchFactor=1.,benchRetention,benchJank;
        double liveFactor=1.,observedFps,pathFps,liveMeasured,liveStability=1.;
        boolean detailReserve931,detailCooldown931,detailRejected931,liveLong931;
        double detailFps931,detailStability931,bracketFps932,bracketStability932;
        double nearFps933,nearFull933,nearStability933;
        double autoMotion934,autoFull934,autoStability934;
        boolean autoKnown934,autoTried934,autoFresh934,actualTail944,customCooling946;
        int setupVariant947=-1;
        String name;
        boolean hevc(){return false;}
        int edge(){return Math.min(w,h);}
    }
    private static int tie(Candidate a,Candidate b,int codec) {
        int c=Boolean.compare(trusted(b),trusted(a));
        if(c==0&&codec!=0)c=Boolean.compare(a.hevc()!=(codec==2),b.hevc()!=(codec==2));
        if(c==0)c=Integer.compare(b.rate,a.rate);
        if(c==0)c=Long.compare((long)b.w*b.h,(long)a.w*a.h);
        if(c==0)c=Double.compare(b.qualityRatio,a.qualityRatio);
        if(c==0)c=Integer.compare(b.level,a.level);
        if(c==0)c=Boolean.compare(a.rotated,b.rotated);
        if(c==0)c=Boolean.compare(b.hevc(),a.hevc());
        return c;
    }

    // Auto scoring balances detail and motion. A native 60 FPS recording
    // beats an over-aggressively downscaled 120 FPS one; measured HD 90/120
    // may still beat native 30/45. Unknown is not proof of performance.
    static double smoothScore(Candidate p,int targetEdge,int targetRate) {
        double spatial=Math.min(1.,p.edge()/(double)Math.max(1,targetEdge));
        double temporal=Math.sqrt(Math.min(1.,sustainableRate(p)/Math.max(1,targetRate)));
        double evidence=p.level<0?.65:p.level>0?1.05:1.;
        return spatial*temporal*evidence*Math.sqrt(Math.min(1.,Math.max(.1,p.qualityRatio)))*(p.rotated?.94:1.)*(p.preferred>=0?1.12:p.probe?.97:1.)*Math.max(.5,Math.min(1.08,p.liveFactor));
    }
    static int mediumEdge(int nativeEdge,boolean pressure){
        if(nativeEdge<=720)return nativeEdge;
        double scale=pressure?.68:.80;
        return Math.min(nativeEdge,Math.max(pressure?640:720,aligned((int)Math.floor(nativeEdge*scale),8)));
    }
    static boolean trusted(Candidate p){return !p.probe||p.preferred>=0||p.configured>=0||p.compatibilityHint;}
    static double sustainableRate(Candidate p){
        double evidence=p.preferred>=0?1:p.level>=2?1:p.level==1?.94:p.level<0?.62:p.configured>=0||p.compatibilityHint?.90:p.probe?.72:.85;
        double rate=p.liveMeasured>0?Math.min(p.rate,p.liveMeasured):p.benchFps>0?Math.min(p.rate,p.benchFps):p.observedFps>0?Math.min(p.rate,p.observedFps):p.rate*evidence;
        return Math.min(p.pathFps>0?p.pathFps:Double.MAX_VALUE,rate*Math.min(1.,Math.max(.45,p.liveFactor))*p.benchFactor*(p.liveMeasured>0?p.liveStability:1.));
    }
    static boolean directPreferred(Candidate c,int target){
        return c.lowImpact&&c.hardware&&!c.rotated&&trusted(c)&&sustainableRate(c)>=Math.min(target,60)*.80;
    }
    static boolean observedGpuJank(int target,double sourcePeak,double encodedPeak,double actualFps,long samples,long gaps){
        // The source cannot be expected to exceed a 120/144-Hz target by 15%.
        // A burst near target followed by many long gaps is enough to try the
        // direct path, not to assert GPU causation or impose a hard FPS cap.
        return target>=45&&samples>=450&&sourcePeak>=target*.80&&encodedPeak>=target*.80&&
                actualFps>=target*.45&&actualFps<target*.90&&sourcePeak>=actualFps*1.15&&gaps*100>=samples*5;
    }
    static double liveCadence(int target,double peak,double average,long intervals,long durationUs,boolean clean,boolean heavy) {
        // Temporary evidence about the actual screen capture path, independent
        // of the synthetic encoder test. Require sustained moving windows.
        // Low-motion clips cannot establish a maximum and must not demote it.
        if(!clean||heavy||durationUs<12000000||intervals<300||peak<target*.80||
                average<target*.45||!Double.isFinite(peak)||!Double.isFinite(average))return 0;
        return Math.min(target,average);
    }
    static boolean legacyGpuJank(String report){
        if(!report.contains("GPU rotate")||!report.contains("Peak pressure level 0/3"))return false;
        try{
            Matcher enc=Pattern.compile("ENCODER\n[^\n]*·\\s+(\\d+) fps").matcher(report);
            Matcher peak=Pattern.compile("source ([0-9.]+) fps · encoded ([0-9.]+) fps").matcher(report);
            Matcher fps=Pattern.compile("([0-9.]+) encoded fps").matcher(report);
            Matcher samples=Pattern.compile("(\\d+) video samples\\s*·\\s*(\\d+) (?:long gaps|target interval misses)").matcher(report);
            if(enc.find()&&peak.find()&&fps.find()&&samples.find())return observedGpuJank(
                    Integer.parseInt(enc.group(1)),Double.parseDouble(peak.group(1)),Double.parseDouble(peak.group(2)),
                    Double.parseDouble(fps.group(1)),Long.parseLong(samples.group(1)),Long.parseLong(samples.group(2)));
        }catch(RuntimeException ignored){}
        return false;
    }
    // One bounded real-path experiment after evidence of GPU jitter. Keep
    // this separate from the comparator so sort order remains transitive.
    static <T extends Candidate> String trial(List<T> ranked,int target,boolean pending){
        if(!pending||ranked.isEmpty())return "";
        T top=ranked.get(0);
        if(!top.rotated)return "Direct already leads";
        double floor=Math.max(target*.70,sustainableRate(top)*.85);
        for(int i=1;i<ranked.size();i++){
            T q=ranked.get(i);
            if(!q.hardware||q.rotated||q.benchImpact||q.liveMeasured>0||q.benchFps>0||
                !trusted(q)||q.rate<top.rate||sustainableRate(q)<floor||
                q.edge()<Math.min(top.edge(),Math.max(480,top.edge()*3/4)))continue;
            ranked.remove(i);ranked.add(0,q);
            return "One direct trial at "+q.edge()+"p / "+q.rate+" fps before GPU fallback";
        }
        return "GPU retained. No comparable unmeasured direct path qualified";
    }
    // Explore the lower-overhead route before a synthetic-only win costs a
    // full recording. This is a post-sort decision, not a pairwise exception.
    static <T extends Candidate> String firstDirect(List<T> order,int ceiling,boolean pending){
        if(order.isEmpty()||ceiling<=60||!pending)return "";
        T best=order.get(0);
        if(!best.rotated||best.rate<=60||best.liveMeasured>0||best.benchFps>0)return "";
        for(int i=1;i<order.size();i++){
            T q=order.get(i);
            if(q.rotated||!q.hardware||!trusted(q)||q.benchImpact||q.rate<best.rate||
                q.edge()*4<best.edge()*3||fpsBand(sustainableRate(q))<fpsBand(sustainableRate(best)))continue;
            order.remove(i);order.add(0,q);
            return "Direct surface first at "+q.edge()+"p. Comparable high-rate estimate, avoids GPU rotation.";
        }
        return "";
    }
    static boolean stableLower(int target,double peak,double fps,long samples,long us,long gaps){
        // A steady, lower actual rate is useful temporary evidence, even
        // if the device never reaches 80% of the configured target.
        return target>60&&us>=12000000&&samples>=480&&fps>=45&&peak>=fps*.95&&
                peak<target*.80&&fps>=peak*.90&&gaps*100>=samples*10;
    }
    static boolean migrateDirect(String report){
        return report.contains("REQUEST\nSmooth") && report.contains("Stop reason: User stopped")
                && report.contains("Encoder EOS: after stop request") && legacyGpuJank(report);
    }
    static boolean allowRoute(boolean smooth,boolean directOnly,boolean hardware,boolean rotated){
        return !smooth||!directOnly||(hardware&&!rotated);
    }
    static int directCeiling(int hz,boolean light){
        return light?Math.min(60,hz):hz;
    }
    static int scopedCeiling(int hz,boolean light,int recentCap){
        int ceiling=directCeiling(hz,light);
        return recentCap>0?Math.min(ceiling,recentCap):ceiling;
    }
    static int smoothCeiling(int hz,boolean light,int pressure,int userLimit){
        int cap=scopedCeiling(hz,light,pressure);
        return userLimit>=24?Math.min(cap,userLimit):cap;
    }
    static String pressureScope(int mode,int route,int audio,int color,int codec){
        return mode+"."+route+"."+audio+"."+color+"."+codec;
    }
    static boolean codecAllowed(int requested,boolean hevc){return requested==0 || hevc==(requested==2);}
    // An exact, already measured Auto route can avoid an extra EGL pass.
    static <T extends Candidate> T equivalentDirect(List<T> all,T current){
        if(current==null||!current.rotated)return current;
        for(T p:all){
            if(!safeDirect944(p,current.rate)||p.rate!=current.rate||p.w!=current.w||p.h!=current.h||
                p.hevc()!=current.hevc()||p.bits<current.bits||p.qualityRatio<current.qualityRatio||
                p.blockedMask!=0||p.detailCooldown931||p.liveFactor<current.liveFactor||
                (current.benchKnown&&(!p.benchKnown||p.benchRetention<current.benchRetention||p.benchJank>current.benchJank)))continue;
            if(actual944(p,current.rate)>=Math.min(current.rate,sustainableRate(current))&&
                actual944(p,current.rate)>=current.rate*.98&&p.autoStability934>=.98)return p;
        }
        return current;
    }
    // Preserve the previous leader unless comparable moving clips show
    // equal or faster cadence with less jitter, or an equivalent direct path.
    static <T extends Candidate> T measuredRoute(List<T> routes,T prior,boolean codecAuto){
        if(prior==null||!prior.tailMeasured()||!prior.hardware)return prior;
        T best=prior;
        for(T q:routes){
            if(q==prior||!q.tailMeasured()||!safeDirect944(q,prior.rate)||
               q.rate!=prior.rate||q.w!=prior.w||q.h!=prior.h||
               q.blockedMask!=0||q.detailCooldown931||q.configured<0&&q.preferred<0||
               q.bits<prior.bits||q.qualityRatio<prior.qualityRatio||
               !codecAuto&&q.hevc()!=prior.hevc()||
               q.liveMeasured<best.liveMeasured||q.liveStability<best.liveStability||
               q.motion95>best.motion95||q.motion99>best.motion99||
               best.benchKnown&&(!q.benchKnown||q.benchRetention<best.benchRetention||q.benchJank>best.benchJank))continue;
            if(best.rotated||q.motion99<=best.motion99*.92||q.liveMeasured>=best.liveMeasured*1.03||
               lowerImpact(q,best))best=q;
        }
        return best;
    }
    // Only score after stop. A screen pause and a capture stall can look identical.
    static boolean uncertainMotion(Motion motion,Pacing pacing){
        // Short observations can reach the temporary Auto cache before ready().
        // With two long gaps, leave prior evidence intact even in that path.
        if(pacing.over100>=2&&(!motion.ready()||pacing.fps()<motion.fps()*.85||
                pacing.over100*1000>=pacing.intervals*3))return true;
        // Compare raw microseconds before histogram truncation (60 Hz boundary 66667 us).
        if(pacing.gaps<2||pacing.fps()<pacing.fps*.50)return false;
        long stalls=pacing.stalls;
        // Skip ambiguous evidence rather than treating still content as overload.
        return stalls>=2 && stalls*5000000L>=pacing.totalUs;
    }

    // Newest first, scoped to one exact encoder setup. No frame-path allocations.
    static final class History {
        final long[] at=new long[3];
        final double[] fps=new double[3],p95=new double[3],p99=new double[3];
        int count;
        boolean add(long now,long stamp,double f,double a,double b,int target){
            if(count==3||stamp<=0||stamp>now||now-stamp>=1800000L||
                    (count>0 && stamp>=at[count-1])||!(f>=target*.65&&f<=target*1.15)||
                    !(a>0&&b>=a&&b<=100))return false;
            at[count]=stamp;fps[count]=Math.min(f,target);p95[count]=a;p99[count]=b;count++;
            return true;
        }
        static History read(String raw,long now,int target){
            History h=new History();
            if(raw==null||raw.isEmpty()||raw.length()>512)return h;
            try{
                String[] rows=raw.split(";",-1);
                if(rows.length>3)return h;
                for(String row:rows){
                    String[] v=row.split(",",-1);
                    if(v.length!=4||!h.add(now,Long.parseLong(v[0]),Double.parseDouble(v[1]),
                        Double.parseDouble(v[2]),Double.parseDouble(v[3]),target))break;
                }
            }catch(NumberFormatException ignored){return new History();}
            return h;
        }
        String prepend(long now,double f,double a,double b,int target){
            History next=new History();
            if(!next.add(now,now,f,a,b,target))return "";
            for(int i=0;i<count;i++)if(!next.add(now,at[i],fps[i],p95[i],p99[i],target))break;
            StringBuilder out=new StringBuilder();
            for(int i=0;i<next.count;i++){
                if(i!=0)out.append(';');
                out.append(next.at[i]).append(',').append(next.fps[i]).append(',').append(next.p95[i]).append(',').append(next.p99[i]);
            }
            return out.toString();
        }
        static double median(double[] v){
            return Math.max(Math.min(v[0],v[1]),Math.min(Math.max(v[0],v[1]),v[2]));
        }
        static boolean improves(History q,History base){
            if(q.count!=3||base.count!=3)return false;
            double f=median(q.fps),a=median(q.p95),b=median(q.p99);
            double old=median(base.fps),oa=median(base.p95),ob=median(base.p99);
            return f>=old&&a<=oa&&b<=ob && q.fps[0]>=base.fps[0] &&
                q.p95[0]<=base.p95[0]&&q.p99[0]<=base.p99[0] &&
                (f>=old*1.03 || a<=oa*.90 || b<=ob*.90);
        }
    }
    static boolean repeatEligible(Candidate p){
        return safeDirect944(p,p.rate)&&p.tailMeasured()&&p.blockedMask==0&&
            !p.detailCooldown931&&!p.detailRejected931&&!p.probe&&p.configured>=0&&
            p.liveStability>=.90&&p.liveFactor>=.95&&p.bits>0;
    }
    static boolean repeatPeer(Candidate q,Candidate base){
        return repeatEligible(base)&&repeatEligible(q)&&!Objects.equals(q.name,base.name)&&
            q.rate==base.rate&&q.w==base.w&&q.h==base.h&&q.hevc()==base.hevc()&&
            q.bits==base.bits&&q.qualityRatio>=base.qualityRatio&&
            q.liveFactor>=base.liveFactor&&q.liveStability>=base.liveStability&&
            q.liveMeasured>=base.liveMeasured&&q.motion95<=base.motion95&&q.motion99<=base.motion99&&
            sustainableRate(q)>=sustainableRate(base)&&
            (!base.benchKnown||q.benchKnown&&q.benchRetention>=base.benchRetention&&
            q.benchJank<=base.benchJank&&q.benchFps>=base.benchFps);
    }
    static boolean orientationChanged(int w,int h,int newW,int newH){
        return w>0&&h>0&&newW>0&&newH>0&&w!=h&&newW!=newH&&(w>h)!=(newW>newH);
    }
    // Only compare foreground benchmark evidence at the SAME capture target.
    // Do not infer energy use from codec type or a capability declaration.
    static boolean lowerImpact(Candidate p,Candidate base){
        return p.benchKnown&&base.benchKnown&&p.benchFps>=base.benchFps&&
            p.benchRetention>=base.benchRetention&&p.benchJank<=base.benchJank&&
            (p.benchJank+.015<=base.benchJank||p.benchRetention>=base.benchRetention+.03);
    }
    static boolean preferDirect(Candidate proposed,Candidate top){
        return top.rotated&&proposed.hardware&&!proposed.rotated&&!proposed.benchImpact&&trusted(proposed)&&
            proposed.w==top.w&&proposed.h==top.h&&proposed.rate==top.rate&&
            sustainableRate(proposed)>=sustainableRate(top)*.95&&proposed.qualityRatio>=top.qualityRatio*.95;
    }
    static boolean recent(long now,long at){
        return at>0&&now>=at&&now-at<900000L;
    }
    static String outputSizeNotice(boolean enabled,int w,int h,int actualW,int actualH){
        if(!enabled)return "";
        if(actualW<=0||actualH<=0)return "Encoder output size unavailable";
        if(actualW==w&&actualH==h)return "";
        return "Encoder output "+actualW+" × "+actualH+" · planned "+w+" × "+h;
    }
    static String mismatch(int rate,int fixed,double actual,double bits){
        if(actual>0&&Math.abs(actual-rate)>.5)return "Encoder reports "+actual+" fps instead of "+rate;
        if(fixed>0&&bits>0&&Math.abs(bits-fixed)>.5)return "Encoder reports "+(long)bits+" bps instead of "+fixed;
        return "";
    }
    static int compareSmooth(Candidate a,Candidate b,int codec,int targetEdge,int targetRate) {
        int cmp=Boolean.compare(b.hardware,a.hardware);
        // Measured substantial foreground slowdown is a constraint, not merely an FPS penalty.
        if(cmp==0)cmp=Boolean.compare(a.benchImpact,b.benchImpact);
        // A synthetic test pin must not override real capture evidence.
        // Smooth: prioritize estimated/measured sustainable motion FIRST.
        // Round into small FPS bands so comparable rates favor sharpness.
        if(cmp==0)cmp=Integer.compare(fpsBand(sustainableRate(b)),fpsBand(sustainableRate(a)));
        if(cmp==0)cmp=Boolean.compare(directPreferred(b,targetRate),directPreferred(a,targetRate));
        if(cmp==0)cmp=Integer.compare(b.edge(),a.edge());
        if(cmp==0)cmp=Boolean.compare(b.benchKnown,a.benchKnown);
        if(cmp==0 && a.benchKnown && b.benchKnown){
            cmp=Double.compare(b.benchRetention,a.benchRetention);
            if(cmp==0)cmp=Double.compare(a.benchJank,b.benchJank);
        }
        if(cmp==0)cmp=Boolean.compare(b.pathFps>0&&b.rate<=b.pathFps+3,a.pathFps>0&&a.rate<=a.pathFps+3);
        if(cmp==0)cmp=Boolean.compare(b.preferred>=0,a.preferred>=0);
        if(cmp==0)cmp=Boolean.compare(trusted(b),trusted(a));
        if(cmp==0)cmp=Double.compare(b.qualityRatio,a.qualityRatio);
        if(cmp==0)cmp=Boolean.compare(a.rotated,b.rotated);
        if(cmp==0)cmp=tie(a,b,codec);
        return cmp;
    }
    // Smooth's default is a live, low-overhead direct path, not a speculative
    // GPU win based on a larger picture or a synthetic FPS number. Keep the
    // base comparator total/transitive; this is a deterministic plan-level
    // decision. A tested harmful direct path never gets promoted. A GPU path
    // may lead only when the genuinely faster, steady capture AND a matched
    // foreground test justify its additional work.
    static boolean smoothDirectEligible(Candidate p,int target){
        return p.hardware&&!p.unverifiedHardware&&!p.rotated&&!p.benchImpact&&trusted(p)
                && sustainableRate(p)>=Math.min(target,60)*.80;
    }
    static boolean smoothGpuWin(Candidate gpu,Candidate direct){
        return gpu.hardware&&gpu.rotated&&!gpu.benchImpact&&gpu.benchKnown
                &&gpu.benchRetention>=.90&&gpu.benchJank<=.08&&gpu.liveMeasured>0
                &&gpu.liveStability>=.90
                &&sustainableRate(gpu)>=Math.max(sustainableRate(direct)*1.20,sustainableRate(direct)+12.);
    }
    // A 120 Hz display alone cannot establish sustainable encoder throughput.
    // Use a fixed anchor to avoid non-transitive pairwise "near ties".
    static <T extends Candidate> T chooseDirect(List<T> ranked,int target){
        T anchor=null;
        for(T p:ranked)if(smoothDirectEligible(p,target)){anchor=p;break;}
        if(anchor==null || target<=60 || anchor.rate<=60)return anchor;
        double top=sustainableRate(anchor);
        T best=anchor;
        for(T p:ranked){
            if(!smoothDirectEligible(p,target) || p.rate<=60 || p.liveStability<.90)continue;
            double speed=sustainableRate(p);
            // Do not trade a proven steady route for speculative geometry.
            if(anchor.liveMeasured>0 && anchor.liveStability>=.94 && p.liveMeasured<=0)continue;
            if(anchor.benchKnown && !p.benchKnown && p.liveMeasured<=0)continue;
            if(p.rate!=anchor.rate || speed<top*.96 || p.qualityRatio<anchor.qualityRatio*.95)continue;
            if(p.edge()>best.edge())best=p;
        }
        return best;
    }
    // Use a fixed, ranked anchor so comparisons stay transitive. Only prefer
    // measured motion when it is close to an unmeasured estimate at this size.
    static <T extends Candidate> void steadyHdFirst(List<T> ranked,int route){
        if(!hdDirect(route)||ranked.size()<2)return;
        T first=ranked.get(0);
        if(first.liveMeasured>0 || first.benchKnown || first.benchImpact)return;
        double minimum=sustainableRate(first)*.96;
        T best=null;
        for(T p:ranked){
            if(p.w!=first.w||p.h!=first.h||p.liveMeasured<=0||p.liveStability<.95||
               p.qualityRatio<first.qualityRatio||!smoothDirectEligible(p,first.rate)||
               sustainableRate(p)<minimum)continue;
            if(best==null||sustainableRate(p)>sustainableRate(best))best=p;
        }
        if(best!=null){ranked.remove(best);ranked.add(0,best);}
    }
    static boolean detailBudget(boolean smooth,boolean hardware,boolean detail){
        return hardware && (smooth || detail);
    }
    // No per-window encoder retuning for ordinary scene changes in Smooth.
    // A real pressure transition still bypasses this fast path.
    static boolean holdSmooth(int applied,int lastApplied,boolean hardware){
        return hardware && applied==lastApplied;
    }
    static <T extends Candidate> String smoothOrder(List<T> ranked,int target){
        if(ranked.isEmpty())return "";
        T direct=chooseDirect(ranked,target);
        if(direct==null)return "No sufficient known direct hardware path; ranked compatibility fallback.";
        T leader=ranked.get(0);
        if(smoothGpuWin(leader,direct))return "Measured GPU advantage: steady real capture and matched foreground test.";
        List<T> first=new ArrayList<>(),rest=new ArrayList<>();
        for(T p:ranked)(smoothDirectEligible(p,target)?first:rest).add(p);
        first.remove(direct);first.add(0,direct);
        ranked.clear();ranked.addAll(first);ranked.addAll(rest);
        return "Direct hardware first: "+direct.edge()+"p / "+direct.rate+
                " fps. No route cooldown; GPU only as evidence-based or setup fallback.";
    }
    // At practically equivalent motion rates, prefer fewer pixels submitted
    // per second: truly lower composition/memory/encoder work, not a FPS trick.
    // Only Smart HD is allowed to change geometry; explicit locks stay exact.
    // A fixed anchor avoids cumulative near-tie drift and preserves explicitly
    // measured foreground or cadence advantages.
    static long pixelRate(Candidate p){return (long)p.w*p.h*p.rate;}
    static <T extends Candidate> String smoothLoadOrder(List<T> ranked,int route,int target){
        if(route!=0||ranked.size()<2)return "";
        T anchor=ranked.get(0);
        if(!anchor.hardware||anchor.rotated||anchor.benchImpact||!trusted(anchor))return "";
        double floor=sustainableRate(anchor)*.96;
        T best=anchor;
        for(T p:ranked){
            if(!smoothDirectEligible(p,target)||p.qualityRatio<Math.max(.90,anchor.qualityRatio*.95)||
                sustainableRate(p)<floor||p.edge()<Math.min(720,anchor.edge()))continue;
            if(anchor.liveMeasured>0&&anchor.liveStability>=.94&&
                (p.liveMeasured<=0||p.liveStability<.90))continue;
            if(anchor.benchKnown&&( !p.benchKnown||p.benchRetention<anchor.benchRetention-.03||
                p.benchJank>anchor.benchJank+.02))continue;
            if(pixelRate(p)*5>pixelRate(anchor)*4)continue;
            if(pixelRate(p)<pixelRate(best))best=p;
        }
        if(best==anchor)return "";
        ranked.remove(best);ranked.add(0,best);
        return "Auto load-aware HD: "+best.edge()+"p / "+best.rate+
            " fps; comparable estimated cadence, "+Math.round(100.*(1.-pixelRate(best)/(double)pixelRate(anchor)))+
            "% lower configured pixel rate than "+anchor.edge()+"p / "+anchor.rate+" fps.";
    }
    // A 13ms blocked swap already misses a 120Hz input deadline. Retain
    // absolute >20ms statistics but also detect sustained relative overload.
    static boolean missedSwapDeadline(long us,int rate){
        return us>Math.max(12000L,1500000L/Math.max(1,rate));
    }
    static boolean deadlineSwapCongested(long submitted,long missed){
        return submitted>=24&&missed>=5&&missed*5>=submitted;
    }
    // Smooth 0.9.21 contract. Historical HD helpers above are retained for
    // regression tests; live selection uses this workload-first policy.
    static final int[] SMOOTH_TIERS={720,672,640,600,576,540,480};
    static int smoothRoute921(int route){
        return route==LOCK_1080||route==DIRECT_1080||route==DIRECT_864?0:route;
    }
    static boolean adaptiveRoute921(int route){return route>=0&&route<=2;}
    static int smoothMax921(int nativeEdge,int ceiling){
        return Math.min(nativeEdge,Math.max(480,Math.min(720,ceiling>0?ceiling:720)));
    }
    static int[] smoothSizes921(int nativeEdge,int ceiling){
        int cap=smoothMax921(nativeEdge,ceiling),floor=Math.min(nativeEdge,480);
        TreeSet<Integer> sizes=new TreeSet<>(Collections.reverseOrder());
        sizes.add(aligned(cap,2));
        for(int s:SMOOTH_TIERS)if(s<=cap&&s>=floor)sizes.add(s);
        int[] out=new int[sizes.size()];int n=0;for(int s:sizes)out[n++]=s;return out;
    }
    static boolean smoothSize921(int route,int w,int h,int sw,int sh,int ceiling){
        if(w<=0||h<=0||sw<=0||sh<=0||w>sw||h>sh||smoothRoute921(route)!=route)return false;
        int nativeEdge=Math.min(sw,sh),edge=Math.min(w,h);
        if(route==DIRECT_480)return smallShape(w,h,sw,sh);
        if(lockEdge(route)>0&&edge!=lockEdge(route))return false;
        return edge>=aligned(Math.min(480,nativeEdge),2)&&edge<=smoothMax921(nativeEdge,ceiling)
            &&Math.abs(w*(double)sh/h/sw-1.)<=.015;
    }
    static int lowerSmoothEdge921(int edge,int nativeEdge){
        int floor=Math.min(480,nativeEdge);
        for(int tier:SMOOTH_TIERS)if(tier<edge&&tier>=floor)return tier;
        return floor;
    }
    // Keep original capture timestamps and rate intent. Reduce configured pixel
    // rate before frame rate; resolution is fixed for the entire MP4.
    static boolean resolvePressureWithPixels921(int route,int edge,int nativeEdge){
        return adaptiveRoute921(route)&&edge>Math.min(480,nativeEdge);
    }
    static int smoothBudget921(int w,int h,int fps,boolean hevc){
        double effective=Math.min(fps,60)+.70*Math.max(0,fps-60);
        double small=Math.max(0.,Math.min(1.,(720-Math.min(w,h))/240.));
        double bpp=hevc?.105+.025*small:.145+.035*small;
        return (int)Math.round(Math.max(2000000,Math.min(160000000,w*(double)h*effective*bpp)));
    }
    // Pareto choice: avoid a measured harmful path, protect genuine cadence,
    // then minimize configured work. At most a 28% pixel-rate quality cushion
    // over the least-loaded equivalent at <=60; above 60 use only 13%.
    // This is a cost proxy, not measured GPU utilization. A proven stable
    // foreground-tested route remains eligible even if its estimate is lower.
    static <T extends Candidate> String ultraSmoothOrder921(List<T> ranked,int target,int route){
        if(ranked.isEmpty())return "";
        String previous=smoothOrder(ranked,target);
        if(!adaptiveRoute921(route))return previous;
        T anchor=ranked.get(0);
        if(!anchor.hardware||anchor.rotated||anchor.benchImpact)return previous;
        double top=0;
        for(T p:ranked)if(smoothDirectEligible(p,target))top=Math.max(top,sustainableRate(p));
        if(top<=0)return previous;
        List<T> comparable=new ArrayList<>();
        long min=Long.MAX_VALUE;
        for(T p:ranked){
            if(!smoothDirectEligible(p,target)||p.qualityRatio<.85||sustainableRate(p)<top*.97)continue;
            comparable.add(p);min=Math.min(min,pixelRate(p));
        }
        if(comparable.isEmpty())return previous;
        T best=null;
        for(T p:comparable){
            if(pixelRate(p)>min*(target>60?1.13:1.28))continue;
            if(best==null||betterSmooth921(p,best))best=p;
        }
        if(best==null)return previous;
        ranked.remove(best);ranked.add(0,best);
        return "Adaptive 480–720: "+best.edge()+"p / "+best.rate+" fps direct; "+
            "cadence-first, bounded pixel workload; estimated "+Math.round(sustainableRate(best))+" fps, not measured.";
    }
    // Keep the v0.9.29 workload-first leader as fallback. A larger direct
    // route must demonstrate comparable cadence or earn one bounded trial.
    static final class DetailPick931<T extends Candidate>{
        final T candidate;final boolean trial;final String reason;
        DetailPick931(T p,boolean t,String r){candidate=p;trial=t;reason=r;}
    }
    static double detailKnown931(Candidate p){
        if(p.detailRejected931)return 0;
        if(p.liveLong931&&p.liveMeasured>0)
            return p.liveStability>=.94?p.liveMeasured:0;
        return p.detailStability931>=.94?p.detailFps931:0;
    }
    static boolean detailEligible931(Candidate p,int target){
        return smoothDirectEligible(p,target)&&p.rate==target&&p.blockedMask!=7&&
            p.edge()<=720&&p.qualityRatio>=.90&&p.liveFactor>=.95&&
            (!p.benchKnown||p.benchRetention>=.95&&p.benchJank<=.04);
    }
    static boolean detailPass931(int target,double motion,double full,double stability){
        return motion>=target*.92&&motion<=target*1.15&&full>=target*.75&&stability>=.95;
    }
    static <T extends Candidate> DetailPick931<T> detailPick931(List<T> ranked,int target,int route,
                    boolean enabled,boolean pressure){
        if(!enabled||pressure||!adaptiveRoute921(route)||ranked.isEmpty())return null;
        T base=ranked.get(0);
        if(!detailEligible931(base,target)||base.edge()>=720)return null;
        double reference=0;
        for(T p:ranked)if(detailEligible931(p,target)&&p.edge()<=base.edge())
            reference=Math.max(reference,Math.max(detailKnown931(p),
                p.liveMeasured>=target*.95&&p.liveStability>=.96?p.liveMeasured:0));
        double floor=Math.max(reference>0?target*.92:target*.95,reference*.97);
        T proven=null,trial=null;
        for(T p:ranked){
            if(p==base||p.edge()<=base.edge()||p.detailRejected931||!detailEligible931(p,target))continue;
            if(detailKnown931(p)>=floor&&(!base.benchKnown||p.benchKnown&&p.benchRetention>=base.benchRetention-.025&&p.benchJank<=base.benchJank+.02)){
                if(proven==null||p.edge()>proven.edge()||p.edge()==proven.edge()&&detailKnown931(p)>detailKnown931(proven))proven=p;
                continue;
            }
            // No unlisted or GPU trial, no live geometry switching.
            if(p.probe||p.blockedMask!=0||p.detailCooldown931||p.liveMeasured>0||
               p.detailFps931>0||p.level<0||base.benchKnown&&!p.benchKnown)continue;
            boolean reserve=p.detailReserve931;
            boolean stepped=reference>=target*.95&&p.level>=1&&p.edge()<=base.edge()*1.25;
            if(!reserve&&!stepped)continue;
            if((reserve?p.rate:sustainableRate(p))<Math.max(target*.90,sustainableRate(base)*.97))continue;
            if(trial==null||p.detailReserve931&&!trial.detailReserve931||
                p.detailReserve931==trial.detailReserve931&&(p.edge()>trial.edge()||
                    p.edge()==trial.edge()&&p.hevc()==base.hevc()&&trial.hevc()!=base.hevc()))trial=p;
        }
        if(proven!=null)return new DetailPick931<>(proven,false,"matched genuine encoded cadence evidence");
        if(trial!=null)return new DetailPick931<>(trial,true,trial.detailReserve931?
            "advertised geometry/rate with extra codec capability margin":"strong smaller-profile capture; bounded advertised step");
        return null;
    }
    // Measured intermediate quality, not a speculative size upgrade. A
    // high-refresh recording may preserve most real motion while gaining
    // substantial clarity (e.g. 640p). Prefer strict cadence matches first.
    static boolean nearPass933(int target,double motion,double full,double stability){
        double minimum=target*(target>60?.88:.95);
        return target>0&&Double.isFinite(motion)&&Double.isFinite(full)&&Double.isFinite(stability)&&
            motion>=minimum&&motion<=target*1.15&&full>=target*.80&&full<=target*1.15&&stability>=.90;
    }
    static boolean nearLegacy933(long motionAt,long decisionAt,long now,double motion,double stability,int rate){
        // Old versions recorded actual motion and stability but did not
        // persist full FPS with the strict detail decision. Only migrate
        // evidence from the same clean validated session, never later harm.
        return motionAt>0&&now>=motionAt&&now-motionAt<=86400000L&&
            decisionAt>=motionAt&&decisionAt-motionAt<=2000L&&
            nearPass933(rate,motion,rate*.80,stability);
    }
    static boolean nearCandidate933(Candidate p,int target){
        return detailEligible931(p,target)&&(p.configured>=0||p.preferred>=0)&&
            nearPass933(target,p.nearFps933,p.nearFull933>0?p.nearFull933:target*.80,p.nearStability933);
    }
    static <T extends Candidate> DetailPick931<T> nearPick933(List<T> ranked,int target,int route,
                        boolean enabled,boolean pressure){
        if(!enabled||pressure||!adaptiveRoute921(route)||ranked.isEmpty())return null;
        T base=ranked.get(0);
        if(!detailEligible931(base,target)||base.edge()>=720)return null;
        double reference=0;
        for(T p:ranked)if(nearCandidate933(p,target))
            reference=Math.max(reference,p.nearFps933);
        if(reference<=0)return null; // no measured reference
        T best=null;
        for(T p:ranked){
            if(p.edge()<=base.edge()||!nearCandidate933(p,target)||
               p.nearFps933<reference*(target>60?.90:.97)||
               (base.benchKnown&&(!p.benchKnown||p.benchRetention<base.benchRetention-.025||p.benchJank>base.benchJank+.02)))continue;
            if(best==null||p.edge()>best.edge()||p.edge()==best.edge()&&
                   p.nearFps933*p.nearStability933>best.nearFps933*best.nearStability933)best=p;
        }
        return best==null?null:new DetailPick931<>(best,false,"recorded near-maximum cadence; verified intermediate detail");
    }
    // v0.9.34: compare actual cadence across ALL direct configurations,
    // including both codecs at the same resolution. Evidence is persisted
    // independently of UI locks. No estimated FPS is treated as a measurement.
    static boolean globalDirect934(Candidate p,int target){
        return p.hardware&&!p.unverifiedHardware&&!p.rotated&&!p.benchImpact&&
            p.edge()<=720&&p.rate==target&&p.blockedMask!=7&&p.qualityRatio>=.85&&
            (!p.benchKnown||p.benchRetention>=.95&&p.benchJank<=.04);
    }
    static double globalScore934(Candidate p,int target){
        if(!globalDirect934(p,target)||!p.autoKnown934||p.configured<0&&p.preferred<0||
           !Double.isFinite(p.autoMotion934)||!Double.isFinite(p.autoFull934)||!Double.isFinite(p.autoStability934)||
           p.autoMotion934<target*.40||p.autoMotion934>target*1.15||
           p.autoStability934<.60||p.autoStability934>1.)return 0;
        double real=Math.min(target,p.autoMotion934);
        // Idle tails can be legitimate. If full FPS is representative of
        // moving time, let actual full-frame cadence constrain the score.
        if(p.autoFull934>=p.autoMotion934*.75)real=Math.min(real,p.autoFull934/.90);
        return real*p.autoStability934;
    }
    static <T extends Candidate> T globalWinner934(List<T> ranked,int target){
        double best=0;T fastest=null;
        for(T p:ranked){double score=globalScore934(p,target);
            if(score>best){best=score;fastest=p;}}
        if(fastest==null||best<target*.24)return null;
        T winner=fastest;
        for(T p:ranked){
            double score=globalScore934(p,target);
            if(score<best*.95||p.autoStability934<Math.max(.90,fastest.autoStability934-.035)||
               p.autoMotion934<fastest.autoMotion934*.95||
               fastest.benchKnown&&(!p.benchKnown||p.benchRetention<fastest.benchRetention-.025||p.benchJank>fastest.benchJank+.02))continue;
            if(p.edge()>winner.edge()||p.edge()==winner.edge()&&score>globalScore934(winner,target))winner=p;
        }
        return winner;
    }
    static <T extends Candidate> T globalTrial934(T base,List<T> ranked,List<T> probes,int target){
        if(base==null||!base.autoFresh934||!globalDirect934(base,target)||globalScore934(base,target)<target*.24)return null;
        // First compare codecs/components when the current direct route is
        // substantially below its target or has uneven pacing. Same workload.
        boolean weak=base.autoMotion934<target*.94||base.autoStability934<.94;
        T alternate=null;
        ArrayList<T> candidates=new ArrayList<>(ranked);candidates.addAll(probes);
        boolean comparedCodec=false;
        for(T p:candidates)if(globalDirect934(p,target)&&p.hevc()!=base.hevc()&&
            p.w==base.w&&p.h==base.h&&(p.autoKnown934||p.autoTried934))comparedCodec=true;
        if(weak&&!comparedCodec&&!base.benchKnown)for(T p:candidates){
            if(!globalDirect934(p,target)||p.autoKnown934||p.autoTried934||p.blockedMask!=0||
               p.w!=base.w||p.h!=base.h||p.hevc()==base.hevc())continue;
            if(alternate==null||trusted(p)&&!trusted(alternate))alternate=p;
        }
        if(alternate!=null)return alternate;
        // A clean measured baseline is enough to discover one nearby
        // geometry; a second already-measured upper bracket is NOT required.
        if(base.benchKnown||base.autoMotion934<target*.90||base.autoStability934<.90||base.edge()>=720||
           base.edge()>480&&(base.autoMotion934<target*.94||base.autoStability934<.94))return null;
        int nextTier=Integer.MAX_VALUE;
        for(T p:candidates)if(globalDirect934(p,target)&&Objects.equals(p.name,base.name)&&p.hevc()==base.hevc()&&
            tier932(p)>tier932(base)&&p.edge()<=base.edge()*1.25)
            nextTier=Math.min(nextTier,tier932(p));
        if(nextTier==Integer.MAX_VALUE)return null;
        T next=null;
        for(T p:candidates){
            if(!globalDirect934(p,target)||!Objects.equals(p.name,base.name)||p.hevc()!=base.hevc()||
               tier932(p)!=nextTier||p.edge()<=base.edge()||p.edge()>base.edge()*1.25)continue;
            // If the nearest tier already ran, don't skip past it and keep
            // worsening recordings in the pursuit of more pixels.
            if(p.autoKnown934||p.autoTried934)return null;
            if(p.blockedMask!=0)continue;
            if(next==null||trusted(p)&&!trusted(next)||trusted(p)==trusted(next)&&
               Math.abs(p.edge()-nextTier)<Math.abs(next.edge()-nextTier))next=p;
        }
        return next;
    }
    static boolean bridgeHardware932(Candidate p,int target){
        return p.hardware&&!p.unverifiedHardware&&!p.rotated&&!p.benchImpact&&p.rate==target&&
            p.edge()<=720&&p.qualityRatio>=.90&&p.liveFactor>=.95&&
            (!p.benchKnown||p.benchRetention>=.95&&p.benchJank<=.04);
    }
    static int tier932(Candidate p){return p.nominalEdge>0?p.nominalEdge:p.edge();}
    // Exact independently successful points on the same codec component let
    // us try a single intervening configuration despite incomplete metadata.
    // Do not assume support or predict FPS between the two points.
    static <T extends Candidate> T bridgePick932(List<T> ranked,List<T> probes,int target,int route,
                           boolean enabled,boolean pressure){
        if(!enabled||pressure||!adaptiveRoute921(route)||ranked.isEmpty())return null;
        T base=ranked.get(0);
        if(!bridgeHardware932(base,target)||!trusted(base)||base.edge()>=720)return null;
        T best=null;
        for(T lo:ranked){
            if(!bridgeHardware932(lo,target)||!trusted(lo)||lo.configured<0&&lo.preferred<0||
                lo.bracketFps932<target*.94||lo.bracketStability932<.94||lo.detailRejected931||
                lo.edge()<base.edge()||lo.blockedMask==7)continue;
            for(T hi:ranked){
                if(!bridgeHardware932(hi,target)||hi.configured<0&&hi.preferred<0||
                   hi.bracketFps932<=0||!Objects.equals(hi.name,lo.name)||hi.hevc()!=lo.hevc()||
                   hi.edge()<=lo.edge()||hi.blockedMask==7)continue;
                T step=null;
                for(T p:probes){
                    if(!bridgeHardware932(p,target)||!p.probe||trusted(p)||p.edge()<=lo.edge()||
                       p.edge()>=hi.edge()||p.edge()>lo.edge()*1.25||
                       !Objects.equals(p.name,lo.name)||p.hevc()!=lo.hevc())continue;
                    // Take nearest previously unlisted tier; align close to nominal edge.
                    if(step==null||tier932(p)<tier932(step)||tier932(p)==tier932(step)&&
                        Math.abs(p.edge()-tier932(p))<Math.abs(step.edge()-tier932(step)))step=p;
                }
                if(step==null||step.detailCooldown931||step.detailRejected931||step.blockedMask!=0)continue;
                boolean blocked=false;
                for(T p:ranked)if(Objects.equals(p.name,lo.name)&&p.hevc()==lo.hevc()&&p.rate==target&&
                    !p.rotated&&p.edge()>lo.edge()&&tier932(p)<=tier932(step)&&
                    (p.detailRejected931||p.detailCooldown931||
                     p.bracketFps932>0&&(p.bracketFps932<lo.bracketFps932*.97||p.bracketStability932<.94)))blocked=true;
                if(blocked)continue;
                if(best==null||tier932(step)<tier932(best)||tier932(step)==tier932(best)&&
                   step.hevc()==base.hevc()&&best.hevc()!=base.hevc())best=step;
            }
        }
        return best;
    }
    static boolean betterSmooth921(Candidate a,Candidate b){
        boolean aProven=a.liveMeasured>0&&a.liveStability>=.94,bProven=b.liveMeasured>0&&b.liveStability>=.94;
        if(aProven!=bProven)return aProven;
        if(a.benchKnown&&b.benchKnown&&Math.abs(a.benchRetention-b.benchRetention)>.03)return a.benchRetention>b.benchRetention;
        if(a.benchKnown!=b.benchKnown)return a.benchKnown;
        if(Math.abs(sustainableRate(a)-sustainableRate(b))>1.)return sustainableRate(a)>sustainableRate(b);
        if(a.edge()!=b.edge())return a.edge()>b.edge();
        return pixelRate(a)<pixelRate(b);
    }
    // Fast fallback diversity: reserve a same-rate smaller or alternate
    // codec direct route before the conservative 60 FPS fallback. This
    // prevents several nearly identical driver attempts consuming startup.
    static <T extends Candidate> List<T> adaptiveAttempts921(List<T> ranked,boolean strict){
        List<T> old=hdAttempts(ranked,strict);
        if(old.isEmpty())return old;
        T leader=old.get(0);
        if(leader.rotated)return old;
        List<T> result=new ArrayList<>();result.add(leader);
        T differentCodec=null,small=null,near=null;
        for(T p:ranked){
            if(p==leader||!p.hardware||p.rotated||p.benchImpact||!trusted(p))continue;
            if(p.rate==leader.rate&&p.hevc()!=leader.hevc()){
                if(differentCodec==null||pixelRate(p)<pixelRate(differentCodec))differentCodec=p;
            }
            if(p.rate==leader.rate&&p.edge()<leader.edge()){
                if(small==null||pixelRate(p)<pixelRate(small))small=p;
            }
            if(p.rate<leader.rate&&p.rate>=leader.rate*.75&&p.edge()<=leader.edge()){
                if(near==null||sustainableRate(p)>sustainableRate(near))near=p;
            }
        }
        for(T p:Arrays.asList(small,differentCodec,near))if(p!=null&&!result.contains(p))result.add(p);
        for(T p:old)if(result.size()<12&&!result.contains(p))result.add(p);
        return result;
    }
    static boolean adaptiveProbe921(boolean hardware,boolean rotate,int side,int maxSide,int rate,int target,boolean tuning){
        if(!hardware||rotate||side!=Math.min(480,maxSide))return false;
        return tuning?rate>=24&&rate<=target:rate==Math.min(60,target)||rate==30||rate==24;
    }
    // One bounded undocumented high-rate direct configure, never a synthetic
    // preflight and never ahead of a sufficient listed or tested fast route.
    static <T extends Candidate> T adaptiveDiscovery921(List<T> ranked,List<T> probes,int target,int route){
        if(target<=60||(!adaptiveRoute921(route)&&route!=DIRECT_720&&route!=DIRECT_480&&!intermediateDirect932(route)))return null;
        for(T p:ranked)if(smoothDirectEligible(p,target)&&p.rate>=target*.85&&sustainableRate(p)>=target*.80)return null;
        if(!ranked.isEmpty()&&ranked.get(0).rotated&&ranked.get(0).benchKnown&&ranked.get(0).liveMeasured>0&&
            ranked.get(0).benchRetention>=.90&&ranked.get(0).liveStability>=.90)return null;
        T best=null;
        for(T p:probes){
            if(!p.hardware||p.unverifiedHardware||p.rotated||p.benchImpact||p.blockedMask!=0||
               !p.probe||trusted(p)||p.rate!=target||p.qualityRatio<.85||p.liveFactor<.80)continue;
            if(best==null||pixelRate(p)<pixelRate(best))best=p;
        }
        return best;
    }
    // One genuine HD hardware-surface setup discovery before the existing
    // known route. Vendor tables often omit portrait high-rate tuples. Do not
    // replace a suitable advertised/configured direct path or GPU path with
    // proven foreground advantage. Only one candidate per bounded attempt.
    static <T extends Candidate> T hdDiscovery(List<T> ranked,List<T> probes,int target,int route){
        if(route!=0&&!hdDirect(route)||target<=60)return null;
        T direct=chooseDirect(ranked,target);
        if(direct!=null&&direct.rate>=target*.85&&sustainableRate(direct)>=target*.80)return null;
        if(direct!=null&&!ranked.isEmpty()&&smoothGpuWin(ranked.get(0),direct))return null;
        T best=null;
        for(T p:probes){
            if(!p.hardware||p.unverifiedHardware||p.rotated||p.benchImpact||p.blockedMask!=0||
               !p.probe||trusted(p)||p.rate!=target||p.qualityRatio<.9||p.liveFactor<.80)continue;
            if(route==0&&(p.edge()<720||p.edge()>864)||route!=0&&p.edge()!=lockEdge(route))continue;
            // Prefer the lowest-load native-aspect HD candidate, HEVC on
            // exact ties to reduce output rate; never claim a probe as tested.
            if(best==null||(long)p.w*p.h<(long)best.w*best.h||
                    p.w==best.w&&p.h==best.h&&p.hevc()&&!best.hevc())best=p;
        }
        return best;
    }
    // Actual source-timestamp gate. Instead of delaying SurfaceTexture
    // acquisition on a Handler timer, drain each available buffer promptly
    // and submit the newest unique frame when its target clock is due. No
    // duplicated or fabricated timestamps; a long gap reanchors without
    // generating a catch-up burst.
    static final class SourceAdmission {
        long next=-1,previous=-1,period,tolerance;
        SourceAdmission(int rate){setRate(rate);}
        void setRate(int rate){period=1000000000L/Math.max(1,rate);tolerance=Math.min(800000L,period/10);reset();}
        void reset(){next=previous=-1;}
        boolean accept(long stamp){
            if(stamp<=0||stamp<=previous)return false;
            previous=stamp;
            if(next<0||stamp-next>period*4){next=stamp+period;return true;}
            if(stamp<next-tolerance)return false;
            do{next+=period;}while(next<=stamp);
            return true;
        }
    }
    // Only actual sustained codec-surface swap congestion is a GPU rate
    // pressure signal. Source callback gaps or static scenes alone are not
    // evidence of GPU overload. Three or more >20ms swaps in a window and
    // >=8% of rendered frames is a conservative trigger with hysteresis.
    static boolean swapCongested(long submitted,long slow){
        return submitted>=24&&slow>=3&&slow*100>=submitted*8;
    }
    // Use full-sample tails when the same clip is substantially moving. Do
    // not let discarded >100ms windows make a visibly stuttery clip look
    // perfect; keep idle-heavy scenes out of this additional penalty.
    static double tailAwareStability(double motionFps,double motionP95,double motionP99,
                                     double fullFps,double fullP95,double fullP99,long intervals,long over100){
        double steady=smoothStability(motionFps,motionP95,motionP99);
        if(intervals<120||fullFps<motionFps*.75||fullFps>motionFps*1.15)return steady;
        return Math.max(.60,Math.min(steady,smoothStability(fullFps,fullP95,fullP99)-
                Math.min(.12,over100/(double)intervals*2.)));
    }
    // Score actual recurring timing misses, not just average fps or two percentiles.
    // Only accepted moving windows participate; an idle/isolated stall is inconclusive.
    static double cadenceStability252(double base,Motion motion){
        if(!motion.repeatedIrregular252()&&!motion.uneven60())return base;
        double missed=Math.max(motion.relativeMisses252,motion.misses60)/(double)Math.max(1,motion.count);
        return Math.max(.60,Math.min(base,Math.min(.89,1.-1.25*missed)));
    }
    static boolean ambiguousLongGap252(Motion motion,Pacing pacing){
        return motion.windows>=3&&motion.count>=96&&pacing.worstUs>=100000;
    }
    static boolean promotionHold252(long holdAt,long now){
        return holdAt>0&&(now<holdAt||now-holdAt<300000L);
    }
    static boolean currentPromotionProof252(boolean newSchema,long holdAt,long now){
        return newSchema&&!promotionHold252(holdAt,now);
    }
    static boolean increasesWork252(Candidate base,Candidate trial){
        return base!=null&&trial!=null&&(trial.rate>base.rate||
            (long)trial.w*trial.h>(long)base.w*base.h);
    }
    static boolean protectCoolHistory252(boolean auto,int heat){
        return auto&&(heat<0||heat>=2);
    }
    // Previous build's tests call this named helper; the correction now
    // applies to every target rate, not only 60 fps.
    static double sessionStability(Motion motion,Pacing pacing,boolean auto){
        double score=tailAwareStability(motion.fps(),motion.timing.percentile(95),motion.timing.percentile(99),
                pacing.fps(),pacing.distribution.percentile(95),pacing.distribution.percentile(99),
                pacing.intervals,pacing.over100);
        return auto?cadenceStability252(score,motion):score;
    }
    static boolean shortMovingEvidence(int target,int maxHz,double peak,double fps,long intervals,long spanUs){
        return target>=24&&maxHz>=target*.80&&spanUs>=4000000&&
            intervals>=Math.max(96,target*2)&&Double.isFinite(peak)&&Double.isFinite(fps)&&
            peak>=Math.max(24,target*.50)&&fps>=Math.max(24,target*.45)&&fps>=peak*.75&&fps<=target*1.15;
    }
    // Reserve actual fallback attempts for both paths without allowing many
    // nearly identical native/codec probes to exhaust the startup budget.
    static <T extends Candidate> List<T> smoothAttempts(List<T> ranked,boolean strict){
        if(strict||ranked.isEmpty())return selectionAttempts(ranked);
        List<T> direct=new ArrayList<>(),gpu=new ArrayList<>(),other=new ArrayList<>();
        for(T p:ranked){
            if(!p.hardware)other.add(p);
            else if(p.rotated)gpu.add(p);
            else direct.add(p);
        }
        if(direct.isEmpty()||gpu.isEmpty())return selectionAttempts(ranked);
        boolean directFirst=!ranked.get(0).rotated&&ranked.get(0).hardware;
        List<T> lead=selectionAttempts(directFirst?direct:gpu);
        List<T> backup=selectionAttempts(directFirst?gpu:direct);
        List<T> out=new ArrayList<>();
        for(T p:lead)if(out.size()<5)out.add(p);
        // Guaranteed lower-load fallback on the primary path, only from a
        // compatible known configuration. No new speculative high-rate probe.
        for(T p:lead)if(p.rate<=60&&trusted(p)&&!p.benchImpact&&!out.contains(p)){out.add(p);break;}
        int before=out.size();
        for(T p:backup)if(out.size()<Math.min(9,before+3))out.add(p);
        for(T p:ranked)if(p.hardware&&out.size()<9&&!out.contains(p))out.add(p);
        for(T p:ranked)if(p.hardware&&p.rate<=60&&trusted(p)&&!out.contains(p)){out.add(p);break;}
        Set<String> names=new HashSet<>();
        for(T p:other)if(names.add(p.name)&&names.size()<=2)out.add(p);
        return out;
    }
    // Continuous moving evidence only. Static/brief clips, a 60Hz panel
    // during 120fps capture, partial sessions, pauses/reordering and pressure
    // must not establish a reduced maximum. Timing is NOT game FPS.
    static boolean smoothMotionEvidence(int target,int minHz,double peak,double average,long intervals,long durationUs,
            boolean clean,boolean heavy){
        return clean&&!heavy&&durationUs>=8000000L&&intervals>=240&&minHz>=target*.80
                &&Double.isFinite(peak)&&Double.isFinite(average)&&peak>=target*.60
                &&average>=target*.45&&average>=peak*.70&&average<=target*1.15;
    }
    static double smoothStability(double average,double p95Ms,double p99Ms){
        if(!(average>0)||!Double.isFinite(average)||!Double.isFinite(p95Ms)||!Double.isFinite(p99Ms))return 1.;
        double interval=1000./average;
        // Compare against actual cadence, not nominal target: a genuinely
        // steady 60fps stream is not inherently jittery at a 120fps setting.
        double loss=Math.max(0,p95Ms/interval-1.4)*.10+Math.max(0,p99Ms/interval-2.5)*.06;
        return Math.max(.60,1.-Math.min(.40,loss));
    }
    // Evidence from three consecutive non-idle one-second capture windows.
    // Use sustained peak rather than full-clip average so menus/idle do not
    // create a false hard cap. A lower configured rate is not evidence of a cap.
    static final class CaptureCadence {
        int windows,streak;
        double prior,older,peak,recent,recentHigh,recentMean,last;
        void add(double fps){
            last=fps;
            if(!Double.isFinite(fps)||fps<24){streak=0;prior=older=recent=recentHigh=recentMean=0;return;}
            windows++;streak++;
            if(streak>=3){recent=Math.min(fps,Math.min(prior,older));recentHigh=Math.max(fps,Math.max(prior,older));recentMean=(fps+prior+older)/3.;peak=Math.max(peak,recent);}
            older=prior;prior=fps;
        }
        double constrained(int target){
            return target>60&&windows>=8&&peak>=45&&peak<target*.83?Math.round(peak):0;
        }
    }
    // Observe written video bytes over multi-second windows. A single
    // keyframe spike or brief stall cannot permanently lower the budget.
    static final class Budget {
        long start,bytes;
        int excess,normal,discount;
        int adjust(long us,long total,int base,boolean eligible){
            if(!eligible||us<start||total<bytes){
                start=us;bytes=total;excess=normal=discount=0;return base;
            }
            if(us-start>=4000000L){
                double ratio=(total-bytes)*8000000.0/((us-start)*(double)base);
                start=us;bytes=total;
                excess=ratio>1.18?excess+1:0;
                normal=ratio<.95?normal+1:0;
                if(excess>=2){discount=Math.min(18,discount+9);excess=0;}
                if(normal>=2){discount=Math.max(0,discount-9);normal=0;}
            }
            return (int)((long)base*(100-discount)/100);
        }
    }
    static int bitrateCadence(int requested,int prior,CaptureCadence evidence){
        // Raise promptly when motion speeds up; lower only after three
        // non-idle windows. Idle scenes rely on VBR, not destructive cuts.
        if(evidence.last>prior*1.13)return Math.min(requested,Math.max(prior,(int)Math.ceil(evidence.last)));
        if(evidence.streak>=3 && evidence.recent>=24 && evidence.recentHigh<prior*.85){
            // Round up to a common 5-fps band; retain a margin for bursts.
            return Math.min(requested,Math.max(24,5*(int)Math.ceil(evidence.recentHigh/5)));
        }
        return prior;
    }
    // Quality budget follows delivered motion, not nominal frame-rate metadata.
    // Preserve detail BPP, keep 5% mean headroom and 92% of the recent peak,
    // and never react to idle, isolated gaps, reordered output or queue pressure.
    static int qualityBitrateCadence(int requested,int prior,CaptureCadence evidence,boolean trustworthy){
        if(!trustworthy)return requested;
        if(evidence.last>prior&&Double.isFinite(evidence.last))
            return Math.min(requested,Math.max(prior,(int)Math.ceil(evidence.last*1.05)));
        if(evidence.streak<4||evidence.recent<24||evidence.recentMean>=prior*.94)return prior;
        int proposed=Math.min(requested,Math.max(Math.min(30,requested),
            (int)Math.ceil(Math.max(evidence.recentMean*1.05,evidence.recentHigh*.92))));
        return proposed<=prior-3?proposed:prior;
    }
    // At most two extra basic retries during Quality setup, only native
    // direct hardware probes; do not expand strict Smooth startup.
    static boolean nativeBasicRetry(boolean quality,Candidate p,int nativeEdge,int already,long elapsedMs){
        return quality&&p.hardware&&!p.rotated&&p.probe&&p.preferred<0&&p.configured<0&&
            p.nominalEdge==nativeEdge&&already<2&&elapsedMs<8500;
    }
    // 0 no exact candidate, 1 listed/configured, 2 proven, 3 unlisted test,
    // 4 previous verification failed (manual retry still possible).
    static int pickerStatus(boolean withinDisplay,boolean anyExact,int status,boolean recentlyFailed){
        if(!withinDisplay||!anyExact)return 0;
        if(recentlyFailed)return 4;
        return status>0?status:3;
    }
    static double provisionalSourceCap(int target,long durationMs,long arrivals,long submitted,long samples){
        if(target<=60||durationMs<12000||arrivals<=0||submitted<.94*arrivals||samples<.94*submitted)return 0;
        double fps=arrivals*1000./durationMs;
        return fps>=45&&fps<target*.80?Math.round(fps):0;
    }
    static double legacySourceCap(String report){
        try{
            Matcher enc=Pattern.compile("ENCODER\n[^\n]*·\\s+(\\d+) fps[^\n]*GPU rotate").matcher(report);
            Matcher gpu=Pattern.compile("GPU input callbacks (\\d+) · submitted (\\d+)").matcher(report);
            Matcher end=Pattern.compile("Final MP4 [^\n]*·\\s+(\\d+) ms").matcher(report);
            Matcher output=Pattern.compile("(\\d+) video samples").matcher(report);
            if(enc.find()&&gpu.find()&&end.find()&&output.find())
                return provisionalSourceCap(Integer.parseInt(enc.group(1)),Long.parseLong(end.group(1)),
                    Long.parseLong(gpu.group(1)),Long.parseLong(gpu.group(2)),Long.parseLong(output.group(1)));
        }catch(RuntimeException ignored){}
        return 0;
    }
    static int fpsBand(double fps){return (int)Math.round(fps/5);}
    static int compareAuto(Candidate a,Candidate b,int codec,int targetEdge,int targetRate) {
        int cmp=Boolean.compare(b.hardware,a.hardware);
        if(cmp==0)cmp=Boolean.compare(a.benchImpact,b.benchImpact);
        if(cmp==0)cmp=Boolean.compare(directPreferred(b,targetRate),directPreferred(a,targetRate));
        // Don't sacrifice HD for nominal FPS while an HD hardware candidate exists.
        int floor=Math.min(targetEdge,Math.max(480,(int)Math.ceil(targetEdge*2./3)));
        if(cmp==0)cmp=Boolean.compare(b.edge()>=floor,a.edge()>=floor);
        // On the reported device, unverified native probes consumed the
        // retry budget and skipped the advertised 864p path. Within the
        // usable-quality floor, prefer a real tested/advertised fit.
        if(cmp==0)cmp=Boolean.compare(b.pinned&&b.liveFactor>=.85,a.pinned&&a.liveFactor>=.85);
        if(cmp==0)cmp=Boolean.compare(trusted(b),trusted(a));
        // A pairwise near-FPS exception here made ordering cyclic. Use one total score.
        if(cmp==0)cmp=Double.compare(smoothScore(b,targetEdge,targetRate),smoothScore(a,targetEdge,targetRate));
        if(cmp==0)cmp=tie(a,b,codec);
        return cmp;
    }
    // A manual size is a contract, not a suggestion. Alignment can round
    // the coded dimensions down a few pixels; nominalEdge is the requested tier.
    static boolean exactResolution(Candidate p,int requested) {
        return p.nominalEdge==requested && p.edge()>=requested-Math.max(8,(int)(requested*.03))
                && (p.hardware || requested<=480);
    }
    static boolean exactShape(Candidate p,int width,int height,int side){
        double scale=Math.min(1.,side/(double)Math.min(width,height));
        return p.w==aligned((int)Math.round(width*scale),2) && p.h==aligned((int)Math.round(height*scale),2);
    }
    static boolean explicitProbe(boolean custom,boolean hardware,int side,int target,int rate,int maxHz){
        return custom && hardware && side==target && rate>=24 && rate<=maxHz;
    }
    // A clean EOS must follow a stop request. Android revocation and codec
    // interruption never masquerade as an intentional user stop.
    static boolean controlledEnd(boolean clean,boolean thermal,boolean eos,boolean requested,String error){
        return clean || (thermal && eos && requested && error.isEmpty());
    }
    // Whether a monotonic capture boundary is known is independent of
    // whether encoder drain, audio cleanup, or publication succeeded.
    static final String STATIC_LIMIT_STOP="Long unchanged screen reached the safe MP4 duration limit";
    static boolean explicitEnd(String reason,boolean thermal){
        return thermal || "User stopped".equals(reason) || "Benchmark complete".equals(reason)
            || "Android ended screen sharing".equals(reason)
            || "Android stopped the recording service".equals(reason)||STATIC_LIMIT_STOP.equals(reason);
    }
    static boolean cleanUserStop(String reason,boolean eos,boolean signalled,String error){
        return eos && signalled && ("User stopped".equals(reason)||"Benchmark complete".equals(reason)) && error.isEmpty();
    }
    // No output after resume can be a legitimate static screen. Only time out
    // when the codec produces unusable samples after a fresh sync request.
    static boolean resumeExpired(long waited,int rejected){
        return waited>=8000 && rejected>=3;
    }
    static boolean syncExpired(boolean firstFrame,long waitedMs){
        // Static screens after resume can legitimately produce no fresh frame.
        return firstFrame && waitedMs>=15000;
    }
    static boolean customWithinDisplay(int side,int fps,int nativeSide,int maxHz){
        return side>=0&&side<=nativeSide&&fps>=0&&fps<=maxHz;
    }
    // 0: hidden/unavailable, 1: listed or previously configured but requires
    // validation, 2: exact configuration already passed a real encoder check.
    static boolean bitrateListed(boolean adaptive,int requested,int min,int max){
        return adaptive || requested>=min&&requested<=max;
    }
    static int optionStatus(boolean advertised,boolean tested,boolean configured,boolean recentlyFailed){
        if(recentlyFailed)return 0;
        return tested?2:advertised||configured?1:0;
    }
    static boolean exactCustom(Candidate p,int size,int rate,int codec,int bits){
        return exactResolution(p,size) && p.edge()==aligned(size,2) && p.rate==rate && (codec==0||p.hevc()==(codec==2))
                && (bits==0||p.bits==bits);
    }
    // On a cold start allow one small spatial gain at equal estimated cadence.
    // Never displace tested foreground performance or measured motion.
    static <T extends Candidate> boolean balanceAuto935(List<T> attempts,int target){
        if(attempts.isEmpty())return false;
        T first=attempts.get(0),best=first;
        if(!smoothDirectEligible(first,target)||first.benchKnown||first.liveMeasured>0||
                first.lowImpact||first.liveFactor<1||first.preferred>=0)return false;
        for(T q:attempts){
            if(q.edge()<=best.edge()||q.edge()>720||q.rate!=first.rate||
                    !smoothDirectEligible(q,target)||q.level<1||q.probe||q.blockedMask!=0||
                    q.detailRejected931||q.detailCooldown931||q.liveFactor<1||q.qualityRatio<.95||
                    q.autoTried934||q.liveMeasured>0||q.benchKnown||q.hevc()!=first.hevc()||
                    pixelRate(q)>pixelRate(first)*1.28||sustainableRate(q)<sustainableRate(first))continue;
            best=q;
        }
        if(best==first)return false;
        attempts.remove(best);attempts.add(0,best);return true;
    }
    // Legacy IDs were Auto, Smooth, Quality, Custom. Never opt into Max on upgrade.
    static int mode935(int old){return old==3?3:old==2?1:0;}
    static int maxBits935(int w,int h,int rate,boolean hevc){
        return (int)Math.min(160000000L,5L*bitrate(w,h,rate,hevc,true)/4);
    }
    // Independent scores keep ordering transitive. Equal delivered cadence rewards
    // detail. A large measured shortfall can outweigh a modest resolution gain.
    // Start from the tested native plan. A known lower rate is a safety
    // net, not an upper bound for the same hardware geometry.
    static <T extends Candidate> List<T> native939(List<T> pool,int width,int height,int target){
        List<T> out=native937(pool,width,height,target);
        if(!out.isEmpty()&&out.get(0).rate>=target&&trusted(out.get(0)))return out;
        T lead=out.isEmpty()?null:out.get(0),trial=null;
        double floor=lead!=null&&trusted(lead)?Math.max(lead.rate,sustainableRate(lead)):Math.min(60,target);
        for(T p:pool){
            if(!p.hardware||p.unverifiedHardware||p.rotated||p.benchImpact||!p.shapeListed939||
               p.w!=width||p.h!=height||p.rate<=floor||p.rate>target||trusted(p)||
               p.liveMeasured>0||p.blockedMask!=0||p.liveFactor<.98||p.qualityRatio<.90||
               p.observedFps>0&&p.observedFps<p.rate*.85)continue;
            if(trial==null||p.rate>trial.rate||p.rate==trial.rate&&compareMax935(p,trial,Math.min(width,height),target)<0)trial=p;
        }
        if(trial!=null){
            out.remove(trial);out.add(0,trial);
            if(out.size()>4)out.remove(out.size()-1);
        }
        return out;
    }
    // Compare exact profiles with timing evidence. Keep a proven direct path
    // unless the next option delivers comparable motion at higher detail.
    static <T extends Candidate> T bestDirect939(List<T> ranked,int edge,int target){
        T base=directBackup938(ranked,edge,target);
        if(base==null)return null;
        // If the spatial score promoted a new trial, compare it with the
        // faster measured reference before accepting a cadence regression.
        for(T p:ranked)if(p.hardware&&!p.rotated&&p.configured>=0&&p.blockedMask==0&&
            !p.benchImpact&&p.liveFactor>=.8&&p.edge()<edge&&p.edge()>=Math.min(720,base.edge())&&
            p.liveMeasured>0&&base.liveMeasured>0&&sustainableRate(p)>sustainableRate(base)*1.08)base=p;
        T best=base;
        double floor=sustainableRate(base);
        for(T p:ranked){
            if(!p.hardware||p.rotated||!trusted(p)||p.benchImpact||p.blockedMask!=0||
                p.edge()>=edge||p.edge()<Math.min(base.edge(),720)||p.qualityRatio<.85||
                p.liveFactor<.8||p.unverifiedHardware)continue;
            double rate=sustainableRate(p);
            boolean upgrade=(p.edge()>base.edge()&&p.rate>=base.rate&&rate>=floor*.97)||
                (p.edge()==base.edge()&&p.rate>base.rate&&rate>floor);
            boolean recovery=base.liveMeasured>0&&p.liveMeasured>0&&rate>floor*1.10;
            if((upgrade||recovery)&&compareMax935(p,best,edge,target)<0)best=p;
        }
        return best;
    }
    static <T extends Candidate> T nextDirect939(T base,List<T> ranked,List<T> probes,int edge,int target){
        if(base==null||base.rotated||base.benchImpact||base.liveFactor<.98||
            base.liveMeasured<base.rate*.80||base.liveStability<.82||base.rate>target)return null;
        boolean faster=base.rate<target;
        T next=null;
        for(T p:probes){
            if(!p.hardware||p.unverifiedHardware||p.rotated||trusted(p)||p.blockedMask!=0||
                p.rate!=target||p.edge()>=edge||p.qualityRatio<.95||
                p.benchImpact||p.liveFactor<.98||p.liveMeasured>0||p.observedFps>0||
                !base.name.equals(p.name)||p.hevc()!=base.hevc())continue;
            if(faster){
                if(p.w!=base.w||p.h!=base.h)continue;
                boolean capacity=false;
                for(T q:ranked)if(q.hardware&&!q.probe&&!q.benchImpact&&q.name.equals(p.name)&&
                    q.hevc()==p.hevc()&&q.rate==target&&q.level>=1&&pixelRate(q)*1.34>=pixelRate(p)){
                    capacity=true;break;
                }
                if(capacity)return p;
                continue;
            }
            if(p.edge()<=base.edge()||pixelRate(p)>pixelRate(base)*1.25)continue;
            boolean geometry=p.shapeListed939;
            if(!geometry)for(T q:ranked)if(q.hardware&&!q.probe&&q.rotated&&q.name.equals(p.name)&&
                q.hevc()==p.hevc()&&q.w==p.w&&q.h==p.h&&q.rate>=Math.min(60,target)){
                geometry=true;break;
            }
            if(geometry&&(next==null||p.edge()<next.edge()))next=p;
        }
        return next;
    }
    // Only exact visible dimensions count as native. Try up to two codec
    // families per unlisted rate and preserve a previously working fallback.
    static <T extends Candidate> List<T> native937(List<T> pool,int width,int height,int target){
        List<T> valid=new ArrayList<>(),out=new ArrayList<>();
        int edge=Math.min(width,height);
        for(T p:pool){
            if(!p.hardware||p.w!=width||p.h!=height||p.benchImpact||p.rate>target||
                    p.blockedMask!=0||p.liveFactor<.8||p.qualityRatio<.60)continue;
            if(!trusted(p)&&(p.unverifiedHardware||p.rotated||
                    (p.rate!=target&&p.rate!=Math.min(target,60))))continue;
            valid.add(p);
        }
        valid.sort((a,b)->{
            int c=Boolean.compare(trusted(b),trusted(a));
            if(c==0&&!trusted(a))c=Integer.compare(b.rate,a.rate);
            if(c==0&&!trusted(a))c=Boolean.compare(a.name.endsWith(".cq"),b.name.endsWith(".cq"));
            if(c==0)c=compareMax935(a,b,edge,target);
            return c;
        });
        Set<String> seen=new HashSet<>();
        for(T p:valid){
            if(out.size()==4)break;
            if(seen.add(p.hevc()+"."+p.rate+"."+p.rotated))out.add(p);
        }
        return out;
    }
    static <T extends Candidate> T knownFallback937(List<T> ranked,int edge){
        for(T p:ranked)if(p.hardware&&!p.rotated&&p.edge()<edge&&!p.benchImpact&&
            p.blockedMask==0&&p.configured>=0&&p.liveMeasured>=Math.min(60,p.rate)*.90&&
            p.liveFactor>=.8)return p;
        return null;
    }
    // A successful format setup remains useful after short-lived FPS samples
    // expire. Never treat that setup as a measurement of frame delivery.
    static <T extends Candidate> T directBackup938(List<T> ranked,int edge,int target){
        T known=knownFallback937(ranked,edge);
        if(known!=null&&known.edge()>=Math.min(edge,720)&&known.rate>=Math.min(60,target))return known;
        T best=null;
        for(T p:ranked){
            if(!p.hardware||p.rotated||p.benchImpact||p.blockedMask!=0||
                p.edge()>=edge||p.edge()<Math.min(720,edge)||p.rate<Math.min(target,60)||
                p.liveFactor<.8||p.qualityRatio<.8||p.configured<0&&p.preferred<0||
                p.liveMeasured>0&&p.liveMeasured<Math.min(target,60)*.9)continue;
            if(best==null||compareMax935(p,best,edge,target)<0)best=p;
        }
        return best!=null?best:known;
    }
    static boolean rejected938(long now,long at){
        return at>0&&now>=at&&now-at<604800000L;
    }
    // Try one matching direct hardware configuration. Landscape support is
    // evidence of throughput only, never proof of portrait compatibility.
    static <T extends Candidate> T maxDirect936(List<T> ranked,List<T> probes,int target){
        if(ranked.isEmpty()||target<=60)return null;
        T lead=ranked.get(0);
        if(!lead.hardware||!lead.rotated||lead.benchImpact||lead.benchKnown||
                lead.liveMeasured>=target*.92||!trusted(lead))return null;
        T best=null;
        for(T p:probes){
            if(!p.hardware||p.unverifiedHardware||p.rotated||!p.probe||trusted(p)||
                    p.blockedMask!=0||p.benchImpact||p.liveMeasured>0||p.liveFactor<.98||
                    p.rate!=target||p.edge()<lead.edge()||p.qualityRatio<.95||
                    pixelRate(p)>pixelRate(lead)*1.34)continue;
            boolean geometry=false,fast=false;
            for(T q:ranked){
                if(!q.hardware||q.probe||q.benchImpact||q.blockedMask!=0||
                        !p.name.equals(q.name)||p.hevc()!=q.hevc())continue;
                if(q.rate==target&&q.level>=1)fast=true;
                if(q.rotated&&q.w==p.w&&q.h==p.h&&q.rate>=.75*target)geometry=true;
            }
            if(geometry&&fast&&(best==null||p.edge()>best.edge()))best=p;
        }
        return best;
    }
    static double maxScore935(Candidate p,int edge,int target){
        double detail=Math.min(1.,p.edge()/(double)Math.max(1,edge));
        // Above 90 fps, speculative rate gains have diminishing value.
        // Full motion weight is restored when actual stable delivery is known.
        double rate=Math.min(target,sustainableRate(p));
        if(rate>90&&p.liveMeasured<.94*p.rate)rate=90*Math.pow(rate/90,.40);
        double motion=rate/Math.max(1,target);
        return Math.pow(detail,1.25)*motion*Math.sqrt(p.qualityRatio)*(p.rotated?.97:1.);
    }
    static int compareMax935(Candidate a,Candidate b,int edge,int target){
        int c=Boolean.compare(b.hardware,a.hardware);
        if(c==0)c=Boolean.compare(a.benchImpact,b.benchImpact);
        if(c==0)c=Boolean.compare(trusted(b),trusted(a));
        if(c==0)c=Double.compare(maxScore935(b,edge,target),maxScore935(a,edge,target));
        return c!=0?c:compareResolution(a,b,0,target);
    }
    static int compareResolution(Candidate a,Candidate b,int codec,int target) {
        int cmp=Boolean.compare(b.hardware,a.hardware);
        if(cmp==0)cmp=Integer.compare(b.nominalEdge,a.nominalEdge);
        if(cmp==0)cmp=Boolean.compare(directPreferred(b,target),directPreferred(a,target));
        if(cmp==0)cmp=Boolean.compare(b.pinned&&b.liveFactor>=.85,a.pinned&&a.liveFactor>=.85);
        if(cmp==0)cmp=Boolean.compare(b.preferred>=0,a.preferred>=0);
        if(cmp==0)cmp=Boolean.compare(a.probe,b.probe);
        // Estimates are imperfect, but a known throughput shortfall should
        // select a viable lower frame rate at the SAME resolution first.
        if(cmp==0)cmp=Boolean.compare(b.level>=0,a.level>=0);
        if(cmp==0 && a.level<0 && b.level<0) {
            // Estimates are not hardware limits. If all estimates are pessimistic,
            // try the fastest advertised rate at or below 60 first (then retry
            // lower rates); don't force 24 FPS solely on an estimate.
            cmp=Boolean.compare(b.rate<=60,a.rate<=60);
            if(cmp==0)cmp=a.rate<=60?Integer.compare(b.rate,a.rate):Integer.compare(a.rate,b.rate);
        }
        if(cmp==0)cmp=Integer.compare(b.rate,a.rate);
        if(cmp==0)cmp=Boolean.compare(a.rotated,b.rotated);
        if(cmp==0 && codec!=0)cmp=Boolean.compare(a.hevc()!=(codec==2),b.hevc()!=(codec==2));
        if(cmp==0)cmp=Double.compare(b.qualityRatio,a.qualityRatio);
        if(cmp==0)cmp=Integer.compare(b.level,a.level);
        if(cmp==0)cmp=Long.compare((long)b.w*b.h,(long)a.w*a.h);
        if(cmp==0)cmp=Boolean.compare(b.hevc(),a.hevc());
        return cmp;
    }
    static <T extends Candidate> List<T> selectionAttempts(List<T> ranked) {
        List<T> out=new ArrayList<>();
        Set<String> exact=new HashSet<>();
        Map<String,Integer> perShape=new HashMap<>();
        for(T p:ranked){
            if(!p.hardware||out.size()>=9)continue;
            String shape=p.name+":"+p.hevc()+":"+p.rotated+":"+p.w+"x"+p.h;
            if(perShape.getOrDefault(shape,0)>=2||!exact.add(shape+"@"+p.rate))continue;
            perShape.put(shape,perShape.getOrDefault(shape,0)+1);
            out.add(p);
        }
        // Never compact away the last reliable lower-load hardware fallback.
        for(T p:ranked)if(p.hardware&&trusted(p)&&!out.contains(p)&&p.rate<=60){
            out.add(p);break;
        }
        Set<String> software=new HashSet<>();
        for(T p:ranked)if(!p.hardware&&software.add(p.name)&&software.size()<=2)out.add(p);
        return out;
    }
    static boolean usableProbe(int expected,int sent,int received,boolean shape,boolean eos){
        return expected>=12&&sent==expected&&shape&&eos&&received>=Math.max(12,expected*60/100)&&received<=expected+2;
    }
    static int suggestedRate(double observed,int target,int[] available){
        if(observed<=0)return 0;
        double budget=Math.min(target,observed*.97);
        int best=0;
        for(int rate:available)if(rate<=budget+.5 && rate<target)best=Math.max(best,rate);
        return best;
    }
    // Device capability metadata is advisory. A limited set of direct hardware
    // configurations can be tried via MediaCodec.configure, never on software.
    static boolean permitProbe(boolean hardware,boolean rotate,int side,int requested,int rate,int target,boolean tuning) {
        if(!hardware || rotate || side<480)return false;
        if(side!=requested && side!=Math.min(864,requested) && side!=Math.min(720,requested)
                && !(tuning&&side==640&&requested>=640&&rate>60))return false;
        if(tuning)return rate>=24 && rate<=target;
        return rate<=60 && (rate==Math.min(60,target)||rate==30||rate==24);
    }
    static boolean strictTuneProbe(boolean strict,boolean tuning,boolean hardware,boolean rotate,int side,int maxSide,int rate,int target){
        return strict&&tuning&&hardware&&!rotate&&side>=480&&side<=maxSide&&rate>=24&&rate<=target;
    }
    static boolean cooldown(long now,long until){return until>now&&until-now<=3600000L;}
    static double updateLearning(double old,boolean good,boolean pressure,boolean adequateInput,boolean cadencePoor){
        if(pressure)return Math.max(.55,old*.80);
        if(good)return Math.min(1.08,old*.85+.18);
        if(adequateInput&&cadencePoor)return Math.max(.65,old*.90);
        return old; // static content or short test is not proof of a bottleneck
    }
    static final class LiveRate {
        final int max,hz;
        int current,min,changes;
        long highSince,clearSince,lastChange;
        LiveRate(int max,int hz){this.max=max;this.hz=Math.max(max,hz);current=min=max;}
        int update(long now,int level){
            if(level>=2){
                clearSince=0;
                if(highSince==0)highSince=now;
                if(now-highSince>=1800 && (lastChange==0||now-lastChange>=4000)){
                    int lower=lowerRate(hz,current);
                    if(lower<current&&current>MIN_CAPTURE){current=Math.max(MIN_CAPTURE,lower);min=Math.min(min,current);changes++;lastChange=now;}
                }
            }else{
                highSince=0;
                if(level==0){
                    if(clearSince==0)clearSince=now;
                    if(current<max&&now-clearSince>=12000&&(lastChange==0||now-lastChange>=12000)){
                        int up=max;
                        for(int r:rates(hz,max))if(r>current)up=Math.min(up,r);
                        current=up;changes++;lastChange=now;clearSince=now;
                    }
                }else clearSince=0;
            }
            return current;
        }
    }

    static boolean probePass(int target,int expected,int received,long wallNs,boolean shape,boolean eos){
        return expected>=12 && shape && eos && received*100>=expected*95 && received<=expected+2 && wallNs>0
            && (received-1)*1e9/wallNs>=target*.92;
    }
    // UV vertices for landscape image rotated counterclockwise from portrait.
    // MP4 clockwise 90-degree orientation hint restores original viewing orientation.
    static final float[] ROTATED_UV={0,1, 0,0, 1,1, 1,0};
    // Deadline-driven latest-frame acquisition. A callback schedules one
    // acquire at the next slot; all other callbacks before it coalesce.
    // The presentation timestamp is always the actual acquired source frame.
    static final class FrameClock {
        final long period,tolerance;
        long next=-1;
        FrameClock(int rate){period=1000000000L/Math.max(1,rate);tolerance=Math.min(1000000L,period/10);}
        void reset(){next=-1;}
        long delay(long now){return next<0?0:Math.max(0,next-now-tolerance);}
        void acquired(long now){
            if(next<0||now-next>period*4){next=now+period;return;}
            next+=period;
            while(next<=now)next+=period;
        }
        static boolean unique(long stamp,long previous){return stamp>0&&stamp>previous;}
    }
    static int lowerRate(int hz,int fps) {
        for(int r:rates(hz,fps)) if(r<fps)return r;
        return fps;
    }
    // Do not trade away picture quality merely because a device is warm.
    // React to severe heat or measured drain/storage pressure, with recovery
    // hysteresis in RecorderService.
    static int pressure(int thermal,boolean delayed,int packets,int bytes,long oldestMs) {
        if(thermal>=4 || packets>=160 || bytes>=14*1024*1024 || oldestMs>=800)return 3;
        if(thermal>=3 || packets>=104 || bytes>=9*1024*1024 || oldestMs>=400)return 2;
        if(delayed || packets>=64 || bytes>=5*1024*1024 || oldestMs>=180)return 1;
        return 0;
    }
    static int modePressureBitrate(int initial,int min,int level,boolean quality,boolean fixed){
        if(fixed || quality && level<3)return initial;
        return pressureBitrate(initial,min,level);
    }
    static int pressureBitrate(int initial,int min,int level) {
        return Math.max(min,(int)(initial*(level==3?.58:level==2?.75:level==1?.90:1.)));
    }

    // Fine bins through 200 ms, then 10 ms bins for stalls up to 10 s.
    static final class Times {
        final int[] bins=new int[2981];
        long count, max;
        void add(long us) {
            int bucket=us<200000?(int)(Math.max(0,us)/100):2000+(int)Math.min(980,(us-200000)/10000);
            bins[bucket]++;
            max=Math.max(max,us);
            count++;
        }
        double percentile(int p) {
            if(count==0)return 0;
            long need=(count*p+99)/100;
            for(int i=0;i<bins.length;i++) if((need-=bins[i])<=0)return i<2000?i/10.0:200+(i-2000)*10.0;
            return 0;
        }
    }

    static final class Timeline {
        private long origin,base;
        // Surface encoders generally use the elapsed monotonic clock, but
        // some vendors start a relative timeline. Infer only from accepted
        // segment anchors; do not use a stale packet's age to infer its domain.
        private boolean monotonic,clockKnown;
        private long firstMono=Long.MAX_VALUE,resetResume=-1,resetSource=-1,resetAt;
        private int resetEvidence;
        long last=-1,previousSource=Long.MIN_VALUE,duplicateNudges;
        boolean nudged;
        // Reanchor exactly once per accepted sync frame after a pause. Use capture
        // timestamps where they share the monotonic clock, not encoder output time.
        long map(long source, long active, long now, boolean first) {
            if(first) {
                origin=source;
                long age=now-source;
                boolean near=age>=0&&age<2000000;
                if(!clockKnown){clockKnown=true;monotonic=near;}
                else if(near)monotonic=true;
                else if(source-now>2000000L){monotonic=false;firstMono=Long.MAX_VALUE;}
                if(monotonic&&near)firstMono=Math.min(firstMono,source);
                resetResume=-1;resetEvidence=0;resetSource=-1;
                long start=near ? Math.max(0,active-age) : active;
                base=last<0 ? (age>=0 && age<2000000?start:0) : Math.max(last+100,start);
            }
            return last=Math.max(last<0?0:last+100,base+(source-origin));
        }
        // MP4 supports encoder-order B-frame samples from API 25. Keep real
        // presentation order; do not compress a later-presented frame into 100 us.
        // Negative/stale segment timestamps and pre-25 reordering fail visibly.
        long mapOutput(long source,long active,long now,boolean first,boolean reorderSupported){
            if(first){previousSource=source;nudged=false;return map(source,active,now,true);}
            long pts=base+(source-origin);
            if(source<origin || pts<base || (!reorderSupported && source<previousSource))return -1;
            // A slow first output may not have established its clock. Recheck
            // accepted motion until the absolute domain becomes evident.
            if(!monotonic&&now>=source&&now-source<2000000L){
                monotonic=true;firstMono=Math.min(firstMono,origin);
            }
            // Keep the old duplicate-PTS compatibility nudge only for a
            // genuine codec sample with an identical timestamp; do not create
            // samples or flatten real backwards presentation order.
            if(source==previousSource || nudged&&source>previousSource&&pts<=last){
                pts=last+100;duplicateNudges++;nudged=true;
            }else nudged=false;
            previousSource=source;last=Math.max(last,pts);return pts;
        }
        boolean staleForResume(long source,long resume,long now,boolean key){
            if(resume<=0||source>=resume||now<source){resetEvidence=0;resetResume=-1;return false;}
            // Relative clocks cannot be compared with the pause's monotonic
            // instant. Accepted prior anchors determine this, not packet age.
            if(clockKnown&&!monotonic)return false;
            if(!clockKnown)return stale(source,resume,now);
            // A proven monotonic pre-resume timestamp remains stale regardless
            // of how long it sat in an encoder queue. Allow a clear clock
            // reset only with corroborating advancing, low relative timestamps
            // that predate the entire capture by a wide margin, then a sync frame.
            if(resetResume!=resume){resetResume=resume;resetEvidence=0;resetSource=-1;}
            boolean far=source>=0&&firstMono!=Long.MAX_VALUE&&source<firstMono-2000000L;
            if(!far){resetEvidence=0;resetSource=-1;return true;}
            if(resetEvidence==0){
                if(source<=2000000L){resetSource=source;resetAt=now;resetEvidence=1;}
                return true;
            }
            if(source>resetSource&&source-resetSource<=Math.max(0,now-resetAt)+2000000L){
                resetSource=source;resetAt=now;resetEvidence++;
                if(key&&resetEvidence>=2){monotonic=false;firstMono=Long.MAX_VALUE;resetEvidence=0;return false;}
            }else if(source<resetSource){resetEvidence=0;resetSource=-1;}
            return true;
        }
        static boolean stale(long source,long resume,long now) {
            return resume>0 && source<resume && now>=source && now-source<5000000;
        }
    }

    // MP4 converts microseconds to track ticks. A 1 us increment can round
    // to zero at 48 kHz. Retain at least one AAC block less the maximum slew.
    static long audioPts(long last,long proposed) {
        return Math.max(last<0?0:last+19333L,proposed);
    }

    // At 48 kHz a 1024-frame AAC block spans 21.33 ms. Wake early for
    // partially filled buffers, and never extend the mixed-source timeout.
    static int pcmWait(int mic,int stereo,boolean hasMic,boolean hasDevice,long elapsed){
        int missing=Math.max(hasMic?1024-mic:0,hasDevice?1024-stereo/2:0);
        if(elapsed<0||elapsed>=21||missing<=0)return 7;
        int wait=Math.min(14,Math.max(3,missing/48-2));
        return (int)Math.min(wait,Math.max(3,21-elapsed));
    }
    static final class AudioClock {
        long anchor=-1, samples, last=-1;
        int corrections;
        void reset() { anchor=-1; samples=0; }
        long next(long activeUs, int frames) {
            long clock=Math.max(0,activeUs-frames*1000000L/48000);
            if(anchor<0)anchor=clock;
            long pts=anchor+samples*1000000L/48000;
            long drift=clock-pts;
            if(Math.abs(drift)>60000) {
                long adjust=drift>0 ? drift : Math.max(drift,-2000);
                anchor+=adjust; pts+=adjust; corrections++;
            }
            samples+=frames;
            return last=audioPts(last,pts);
        }
    }

    static boolean startWithoutAudio(long waitedMs, int samples, long bytes) {
        return waitedMs >= 1000 || samples >= 144 || bytes >= 8388608;
    }

    // FrameMetrics from the same on-device moving test view, before and
    // during actual MediaProjection. No estimate from synthetic codec alone.
    static final class RenderStats {
        long frames,slow,dropped,first=-1,last=-1;
        final Times times=new Times();
        synchronized void add(long timestamp,long duration,long deadline,int missing){
            if(timestamp<=0||timestamp<=last||duration<=0)return;
            if(first<0)first=timestamp;
            last=timestamp;frames++;dropped+=Math.max(0,missing);
            times.add(duration/1000);
            if(deadline>0&&duration>deadline)slow++;
        }
        synchronized double fps(){return frames>1&&last>first?(frames-1)*1e9/(last-first):0;}
        synchronized double jank(){return frames==0?0:slow/(double)frames;}
        synchronized boolean valid(){return frames>=60&&last-first>=2000000000L&&dropped<=frames/9;}
        synchronized double p95(){return times.percentile(95);}
        synchronized long count(){return frames;}
        synchronized long missing(){return dropped;}
    }
    static double renderRetention(double baseline,double during){
        return baseline>0&&during>0?Math.min(1.,during/baseline):0;
    }
    static boolean renderImpact(double retention,double extraJank){
        return retention>0&&(retention<.85||extraJank>.12);
    }
    static double renderFactor(double retention,double extraJank){
        if(retention<=0)return 1.;
        return renderImpact(retention,extraJank)?Math.max(.50,Math.min(.90,retention-extraJank*.5)):1.;
    }
    static int enumValue(int value,int length,int fallback){return value>=0&&value<length?value:fallback;}
    static int rangeValue(int value,int min,int max,int fallback){return value>=min&&value<=max?value:fallback;}
    // Build a cadence sample from uninterrupted motion only. Keep all gaps in
    // the normal report. No per-frame allocations or sorting on the drain path.
    // Auto performance evidence only. Storage and overload protection remain independent.
    // No reported temperature is not a cool reading. On older Android
    // still allow exact motion ranking, never use it as cool promotion proof.
    static boolean rankAuto254(boolean complete,boolean heavy,boolean changed,long nudges,
                               boolean audioOK,int heat,boolean interrupted,boolean matched){
        return cleanAuto(complete,heavy,changed,nudges,audioOK,Math.max(0,heat),interrupted,matched);
    }
    // A live retry only before a genuine video sample, in the existing
    // authorized virtual display. Budget is shared across all routes.
    static final class StartRetry255 {
        static final long LIMIT_MS=26000L;
        static final int MAX_ATTEMPTS=6;
        long began=-1;
        int attempts;
        int limitAttempts=MAX_ATTEMPTS;
        long limitMs=LIMIT_MS;
        void allowCompatibility(){if(began<0){limitAttempts=8;limitMs=32000L;}}
        void startClock(long now){if(began<0)began=now;}
        boolean begin(long now){
            if(began<0)began=now;
            if(!available(now))return false;
            attempts++;return true;
        }
        long remaining(long now){return began<0?limitMs:Math.max(0,limitMs-(now-began));}
        boolean available(long now){return attempts<limitAttempts&&remaining(now)>0;}
        boolean retry(long now,boolean liveFailure,boolean stopping,boolean accepted,
                      boolean writerSafe,boolean activeDisplay,boolean heatSafe){
            return available(now)&&liveFailure&&!stopping&&!accepted&&writerSafe&&activeDisplay&&heatSafe;
        }
    }
    // Prefer a different codec family/component first when Auto was selected.
    // A user's explicit codec continues to be filtered by exactCustom.
    static String liveRoute255(Candidate p){return p.name+"|"+p.hevc()+"|"+p.rotated;}
    static int liveRetryRank255(Candidate p,Set<String> components,Set<String> routes,Boolean failedHevc,boolean codecAuto){
        String route=liveRoute255(p);
        boolean sameComponent=components.contains(p.name),sameRoute=routes.contains(route);
        return (sameRoute?12:sameComponent?6:0)+(codecAuto&&failedHevc!=null&&p.hevc()==failedHevc?2:0)+(p.rotated?1:0);
    }
    // Both codec family and physical capture path matter. Merely changing
    // component while repeating the same failing optional format is not a
    // genuine compatibility fallback. Prefer combinations not tried live.
    static String liveFamily256(Candidate p){return p.hevc()+"|"+p.rotated;}
    static int liveRetryRank256(Candidate p,Set<String> routes,Set<String> families,
                                Boolean lastRotated,Boolean failedHevc,boolean codecAuto,boolean enhanced){
        boolean seen=routes.contains(liveRoute255(p));
        return (enhanced?(seen?0:20):(seen?20:0))+
            (!enhanced&&families.contains(liveFamily256(p))?8:0)+
            (lastRotated!=null&&p.rotated==lastRotated?3:0)+
            (codecAuto&&failedHevc!=null&&p.hevc()==failedHevc?1:0)+(lastRotated==null&&p.rotated?1:0);
    }
    // Sweep basic format across paths before another enhanced format.
    // Four live basic failures are enough to diversify format even if an
    // advertised list contains many variants of the same hardware family.
    static int[] livePhases256(boolean recovery,int basicFailures){
        return !recovery?new int[]{-2}:basicFailures>=4?new int[]{-1,0,2,1}:new int[]{-1,2,0,1};
    }
    // One explicitly approved recording only. Same resolution, lower
    // standard cadence first, then lower detail; never raise either limit.
    static List<int[]> compatibleStart259(int side,int target,int hz){
        List<int[]> out=new ArrayList<>();
        if(side<=0||target<MIN_CAPTURE||target>hz)return out;
        out.add(new int[]{side,target});
        // The normal resolution-first ladder is capped to bound setup work.
        // Keep its preferred targets, but reserve a real minimum-workload
        // fallback that cannot be truncated away on large/high-refresh displays.
        int floorSide=Math.min(side,480);
        for(int[] t:compatibleTargets256(side,target,hz))
            if(t[0]!=floorSide||t[1]!=MIN_CAPTURE)out.add(t);
        if(side!=floorSide||target!=MIN_CAPTURE)out.add(new int[]{floorSide,MIN_CAPTURE});
        return out;
    }
    static boolean reserveCompatible259(StartRetry255 budget,int nextIndex,int total,long now){
        // The first exact setup is always considered. Never jump after the
        // floor has already been selected. Leave one live attempt and a
        // cooperative setup opportunity for the minimum supported workload.
        return nextIndex>0&&nextIndex<total&&
            (budget.limitAttempts-budget.attempts<=1||budget.remaining(now)<=7000);
    }
    static int compatibleEvidence259(Candidate p){
        return p.liveMeasured>0&&p.liveMeasured>=p.rate*.75?0:p.preferred>=0||p.configured>=0?1:trusted(p)?2:3;
    }
    static List<int[]> compatibleTargets256(int side,int target,int hz){
        List<int[]> out=new ArrayList<>();int limit=Math.min(target,hz);
        if(side<=0||limit<MIN_CAPTURE)return out;
        List<Integer> lower=new ArrayList<>();
        for(int f:rates(hz,limit))if(f>=MIN_CAPTURE&&f<limit)lower.add(f);
        // Avoid tiny decrement chains: use closest practical alternative
        // then 60, before sacrificing spatial detail.
        if(!lower.isEmpty()){
            int first=lower.get(0);out.add(new int[]{side,first});
            if(first>MIN_CAPTURE)out.add(new int[]{side,MIN_CAPTURE});
        }
        for(int edge:new int[]{1440,1080,864,720,640,480}){
            if(edge>=side)continue;
            out.add(new int[]{edge,limit});
            if(!lower.isEmpty()&&lower.get(0)>MIN_CAPTURE)out.add(new int[]{edge,lower.get(0)});
            if(limit>MIN_CAPTURE)out.add(new int[]{edge,MIN_CAPTURE});
            if(out.size()>=8)break;
        }
        return out.size()>8?new ArrayList<>(out.subList(0,8)):out;
    }
    // Only called from already-scheduled empty output polls. No wakeups.
    static final class Idle265 {
        long quiet=-1,last=-1;
        int requests;
        boolean disabled;
        boolean due(long now,boolean eligible){
            if(disabled)return false;
            if(!eligible){quiet=-1;return false;}
            if(quiet<0){quiet=now;return false;}
            // One request per quiet stretch. Stop requesting on an unresponsive path.
            if(quiet==Long.MAX_VALUE){
                if(now-last>=1500)disabled=true;
                return false;
            }
            if(now-quiet<1800||last>=0&&now-last<5000)return false;
            quiet=Long.MAX_VALUE;last=now;requests++;return true;
        }
        void reset(){quiet=-1;}
    }
    static boolean naturalSync256(boolean liveStart,boolean accepted,long elapsed){
        return !liveStart||accepted||elapsed>=2200;
    }
    static boolean customRuntimeFailure254(boolean custom,boolean benchmark,boolean lighter,boolean stopping,
                                           boolean acceptedFrame,boolean writerOK){
        return custom&&!benchmark&&!lighter&&!stopping&&!acceptedFrame&&writerOK;
    }
    static boolean cleanAuto(boolean complete,boolean heavy,boolean changed,long nudges,
                             boolean audioOK,int heat,boolean interrupted,boolean matched){
        return complete&&!heavy&&!changed&&nudges==0&&audioOK&&heat>=0&&heat<=1&&!interrupted&&matched;
    }
    static final class Motion {
        long misses60,holds60,relativeMisses252,severeMisses254;
        int affected60,relativeWindows252,severeWindows254;
        boolean repeatedIrregular252(){
            // Frequency per moving second also catches sparse multi-frame
            // stalls hidden below the 99th percentile on high-refresh panels.
            return windows>=3 && count>=96 && (relativeWindows252>=3 &&
                relativeMisses252*100>=count*3 || severeWindows254>=3 &&
                severeMisses254*4000000L>=total);
        }
        boolean uneven60(){
            return ready() && affected60>=2 &&
                (misses60*100>count*8 || holds60>=2 && holds60*5000000L>=total);
        }
        final Times timing=new Times();
        final int[] gaps=new int[320];
        int n,windows,streak,longest;
        int observed,highRefresh,startupLow;
        // Ignore at most two low startup seconds. Count later low or missing
        // refresh samples even if the motion window itself will be rejected.
        void observeRefresh(int target,int hz){
            observed++;
            if(hz>=target*.95)highRefresh++;
            else if(observed<=2 && highRefresh==0)startupLow++;
        }
        boolean sustainedRefresh(){
            return highRefresh>=8 && (long)highRefresh*10>=Math.max(1,observed-startupLow)*9L;
        }
        long us,total,count;
        void gap(long delta){
            if(delta<=0 || delta>=100000 || n==gaps.length){reset();return;}
            gaps[n++]=(int)delta;us+=delta;
        }
        void reset(){streak=n=0;us=0;}
        void sample(int target,int hz){
            if(hz<target*.8 || us<800000 || us>1300000 || n*1000000.0/us<Math.max(35,target*.50)){
                reset();return;
            }
            // Only accepted moving windows can produce a 60 fps advisory.
            boolean affected=false,relative=false,severe=false;
            for(int i=0;i<n;i++){
                int gap=gaps[i];
                timing.add(gap);
                // Compare actual window cadence, not the configured refresh:
                // a steady 60 fps source at a 120 fps target is not jitter.
                if(2L*gap*n>3L*us){
                    relativeMisses252++;relative=true;
                    if(5L*us<=2L*gap*n || gap>=33000){severeMisses254++;severe=true;}
                }
                if(target==60 && gap>25000){
                    misses60++;affected=true;
                    if(gap>=66667)holds60++;
                }
            }
            if(affected)affected60++;
            if(relative)relativeWindows252++;
            if(severe)severeWindows254++;
            count+=n;total+=us;windows++;longest=Math.max(longest,++streak);us=0;n=0;
        }
        double fps(){return total==0?0:count*1000000.0/total;}
        boolean ready(){return longest>=3 && windows>=8 && total>=8000000L && count>=240;}
    }
    static final class Pacing {
        long frames, totalUs, intervals, gaps, stalls, worstUs, outOfOrder, over50,over100, prev = -1;
        long base = Long.MAX_VALUE, highSince, peakDelay;
        boolean overloaded;
        final Times distribution=new Times();
        final int fps;
        Pacing(int target) { fps = target; }
        void resetSegment() { prev = -1; base = Long.MAX_VALUE; highSince = 0; }
        void add(long pts, long nowUs) {
            frames++;
            if (prev >= 0 && pts > prev) {
                long gap = pts - prev;
                distribution.add(gap);
                totalUs += gap;
                intervals++;
                worstUs = Math.max(gap, worstUs);
                if(gap>=50000 && gap*fps>=4000000L)stalls++;
                if(gap>50000)over50++;if(gap>100000)over100++;
                if (gap * fps > 1500000L) gaps++;
            }
            if(prev>=0 && pts<=prev)outOfOrder++;
            prev = pts;
            long offset = nowUs - pts;
            base = Math.min(offset, base);
            long delay = offset - base;
            peakDelay = Math.max(peakDelay, delay);
            if (delay < 160000) highSince = 0;
            else if (highSince == 0) highSince = nowUs;
            else if (nowUs - highSince >= 2000000) overloaded = true;
        }
        boolean uneven(){
            // Avoid blaming static scenes. Require a useful moving-window sample,
            // and repeated gaps at a high target rather than one isolated stall.
            return fps>60 && totalUs>=8000000L && intervals>=120 &&
                    fps()>=fps*.5 && gaps*100>intervals*8;
        }
        boolean sustained(){
            return totalUs>=30000000L && !overloaded && outOfOrder==0 && fps()>=(fps*.98) && fps()<=(fps*1.02)
                    && gaps*100<=intervals && worstUs*fps<=3000000L+fps;
        }
        double fps() { return totalUs <= 0 ? 0 : intervals * 1000000.0 / totalUs; }
    }
}
