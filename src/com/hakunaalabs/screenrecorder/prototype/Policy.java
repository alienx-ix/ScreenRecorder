package com.hakunaalabs.screenrecorder.prototype;

import java.util.*;
import java.util.regex.*;

final class Policy {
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
        return bitrate(w,h,fps,hevc,quality,false);
    }
    // Ultra-smooth lean budget: only Smooth above 60 fps. Lower encoder /
    // memory-bandwidth / storage load protects cadence; Quality unchanged.
    static int bitrate(int w, int h, int fps, boolean hevc, boolean quality, boolean smooth) {
        double effective = Math.min(fps, 60) + .70 * Math.max(0, fps - 60);
        double bpp = quality ? (hevc ? .13 : .18)
                : smooth && fps>60 ? (hevc ? .08 : .115)
                : (hevc ? .09 : .13);
        return (int)Math.round(Math.max(2000000, Math.min(w * (double)h * effective * bpp, 160000000)));
    }
    // Proven direct 640 HEVC high-rate path: geometry/configure or live
    // evidence exists (trusted), not a speculative probe.
    static boolean provenDirect640Hevc(Candidate c){
        return c.hardware&&!c.unverifiedHardware&&!c.rotated&&!c.benchImpact&&c.hevc()
                &&c.edge()==640&&c.rate>60&&trusted(c)&&sustainableRate(c)>=60;
    }
    // Size floor: sub-640 Smooth candidates carry an FPS-band penalty so a
    // small estimated-rate edge cannot beat a usable 640/720 picture.
    // Only strong live proof (>=85fps, stable) waives it; 480 remains a
    // configure-failure / strong-proof fallback, never the easy winner.
    static int smoothBand(Candidate c){
        int band=fpsBand(sustainableRate(c));
        boolean strong=c.liveMeasured>=85&&c.liveStability>=.90;
        if(strong||c.rate<=60)return band;
        if(c.edge()<540)return band-4;
        if(c.edge()<640)return band-2;
        return band;
    }
    // Stale live evidence decays toward the advertised-evidence estimate
    // instead of hard-expiring / permanently blocking a larger size.
    static double decayedLive(long ageMs,double measured,int rate){
        if(measured<=0||ageMs<0||ageMs>1800000L)return 0;
        if(ageMs<=600000L)return measured;
        double w=(ageMs-600000L)/1200000L; // 10..30 min
        double advertised=rate*.85;
        return measured*(1-w)+Math.max(measured,advertised)*w;
    }
    static double decayedFactor(long ageMs,double factor){
        if(ageMs<0||ageMs>1800000L)return 1.;
        if(ageMs<=600000L)return factor;
        double w=(ageMs-600000L)/1200000L;
        return factor*(1-w)+1.*w;
    }
    // Steady divisor fallback: largest clean divisor of panel Hz that the
    // observed cadence can sustain, below the jittery target. 0 = none.
    static int steadyDivisorRate(int hz,double observed,int target){
        if(hz<=0||observed<=0||target<=60)return 0;
        int best=0;
        for(int r:rates(hz,target))if(r<target&&hz%r==0&&r<=observed*.97)best=Math.max(best,r);
        return best;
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

    static class Candidate {
        int w,h,rate,level,bits,minBits,nominalEdge;
        double qualityRatio=1.;
        boolean hardware,rotated,probe;
        int preferred=-1,configured=-1,blockedMask;
        boolean pinned,lowImpact,benchImpact,benchKnown,compatibilityHint,unverifiedHardware;
        double benchFps,benchFactor=1.,benchRetention,benchJank;
        double liveFactor=1.,observedFps,pathFps,liveMeasured,liveStability=1.;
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
            Matcher samples=Pattern.compile("(\\d+) video samples\\s*·\\s*(\\d+) long gaps").matcher(report);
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
    static String pressureScope(int mode,int route,int audio,int color,int codec){
        return mode+"."+route+"."+audio+"."+color+"."+codec;
    }
    static boolean codecAllowed(int requested,boolean hevc){return requested==0 || hevc==(requested==2);}
    static boolean preferDirect(Candidate proposed,Candidate top){
        return top.rotated&&proposed.hardware&&!proposed.rotated&&!proposed.benchImpact&&trusted(proposed)&&
            proposed.w==top.w&&proposed.h==top.h&&proposed.rate==top.rate&&
            sustainableRate(proposed)>=sustainableRate(top)*.95&&proposed.qualityRatio>=top.qualityRatio*.95;
    }
    static boolean recent(long now,long at){
        return at>0&&now>=at&&now-at<900000L;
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
        // Direct route wins only at comparable motion; a proven much
        // faster path is not sacrificed merely for route.
        if(cmp==0&&Math.abs(smoothBand(a)-smoothBand(b))<=2)
            cmp=Boolean.compare(directPreferred(b,targetRate),directPreferred(a,targetRate));
        // Steady capped target (<=60): larger picture first when both can
        // sustain it -- steady 720p60 beats jittery 480p120 leftovers.
        if(cmp==0&&targetRate<=60&&sustainableRate(a)>=48&&sustainableRate(b)>=48)
            cmp=Integer.compare(b.edge(),a.edge());
        if(cmp==0)cmp=Integer.compare(smoothBand(b),smoothBand(a));
        if(cmp==0)cmp=Boolean.compare(provenDirect640Hevc(b),provenDirect640Hevc(a));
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
    static <T extends Candidate> String smoothOrder(List<T> ranked,int target){
        if(ranked.isEmpty())return "";
        T direct=null;
        for(T p:ranked)if(smoothDirectEligible(p,target)){direct=p;break;}
        if(direct==null)return "No sufficient known direct hardware path; ranked compatibility fallback.";
        T leader=ranked.get(0);
        if(smoothGpuWin(leader,direct))return "Measured GPU advantage: steady real capture and matched foreground test.";
        List<T> first=new ArrayList<>(),rest=new ArrayList<>();
        for(T p:ranked)(smoothDirectEligible(p,target)?first:rest).add(p);
        ranked.clear();ranked.addAll(first);ranked.addAll(rest);
        return "Direct hardware first: "+direct.edge()+"p / "+direct.rate+
                " fps. No route cooldown; GPU only as evidence-based or setup fallback.";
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
        // Direct route wins only at comparable motion; a proven much
        // faster path is not sacrificed merely for route.
        if(cmp==0&&Math.abs(smoothBand(a)-smoothBand(b))<=2)
            cmp=Boolean.compare(directPreferred(b,targetRate),directPreferred(a,targetRate));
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
    static boolean cleanUserStop(String reason,boolean eos,boolean signalled,String error){
        return eos && signalled && ("User stopped".equals(reason)||"Benchmark complete".equals(reason)) && error.isEmpty();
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
                    if(lower<current&&current>30){current=Math.max(30,lower);min=Math.min(min,current);changes++;lastChange=now;}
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
        return pressure(thermal,delayed,packets,bytes,oldestMs,false);
    }
    // Smooth reacts gently at moderate heat (level 1 = 90% bitrate) so a
    // long session steps down early instead of hitting severe heat first.
    static int pressure(int thermal,boolean delayed,int packets,int bytes,long oldestMs,boolean smooth) {
        if(thermal>=4 || packets>=160 || bytes>=14*1024*1024 || oldestMs>=800)return 3;
        if(thermal>=3 || packets>=104 || bytes>=9*1024*1024 || oldestMs>=400)return 2;
        if((smooth&&thermal>=2) || delayed || packets>=64 || bytes>=5*1024*1024 || oldestMs>=180)return 1;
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
        long last=-1,previousSource=Long.MIN_VALUE,duplicateNudges;
        boolean nudged;
        // Reanchor exactly once per accepted sync frame after a pause. Use capture
        // timestamps where they share the monotonic clock, not encoder output time.
        long map(long source, long active, long now, boolean first) {
            if(first) {
                origin=source;
                long age=now-source;
                long start=age>=0 && age<2000000 ? Math.max(0,active-age) : active;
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
            // Keep the old duplicate-PTS compatibility nudge only for a
            // genuine codec sample with an identical timestamp; do not create
            // samples or flatten real backwards presentation order.
            if(source==previousSource || nudged&&source>previousSource&&pts<=last){
                pts=last+100;duplicateNudges++;nudged=true;
            }else nudged=false;
            previousSource=source;last=Math.max(last,pts);return pts;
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
    static final class Pacing {
        long frames, totalUs, intervals, gaps, worstUs, outOfOrder, prev = -1;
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
