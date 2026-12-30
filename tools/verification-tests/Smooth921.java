package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Smooth921 {
    static int n;
    static void check(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
    static Policy.Candidate p(int w,int h,int rate,boolean gpu,boolean hevc){
        Policy.Candidate p=new Policy.Candidate(){@Override boolean hevc(){return hevc;}};
        p.w=w;p.h=h;p.rate=rate;p.hardware=true;p.level=2;p.rotated=gpu;p.name=hevc?"hw.hevc":"hw.avc";return p;
    }
    static Policy.Candidate pick(int route,int hz,Policy.Candidate...ps){
        List<Policy.Candidate> pool=new ArrayList<>(Arrays.asList(ps));
        pool.sort((a,b)->Policy.compareSmooth(a,b,0,720,hz));Policy.ultraSmoothOrder921(pool,hz,route);return pool.get(0);
    }
    public static void main(String[] args){
        check(Policy.smoothRoute921(5)==0&&Policy.smoothRoute921(7)==0&&Policy.smoothRoute921(8)==0,"legacy oversized routes migrate");
        for(int r:new int[]{0,1,2,3,4,6})check(Policy.smoothRoute921(r)==r,"valid route stays");
        for(int nativeEdge:new int[]{360,479,480,540,720,864,1080,1440})
            for(int cap:new int[]{0,480,540,576,600,640,672,720,2160}){
                int max=Policy.smoothMax921(nativeEdge,cap);
                check(max<=720&&max<=nativeEdge,"upper ceiling");
                int[] sizes=Policy.smoothSizes921(nativeEdge,cap);
                for(int s:sizes)check(s<=max&&s>=Policy.aligned(Math.min(480,nativeEdge),2),"adaptive tier bounded");
            }
        for(int hz:new int[]{24,30,60,90,120,144,165,240})for(int[] display:new int[][]{{720,1600},{1080,2400},{1440,3200},{1080,1920},{480,854},{360,800}}){
            for(boolean landscape:new boolean[]{false,true}){
                int sw=display[landscape?1:0],sh=display[landscape?0:1],edge=Math.min(sw,sh);
                List<Policy.Candidate> pool=new ArrayList<>();
                for(int size:Policy.smoothSizes921(edge,720)){
                    int w=landscape?Policy.aligned((int)Math.round(size*(double)sw/sh),2):size;
                    int h=landscape?size:Policy.aligned((int)Math.round(size*(double)sh/sw),2);
                    check(Policy.smoothSize921(0,w,h,sw,sh,720),"native aspect adaptive candidate");
                    for(int rate:Policy.rates(hz,hz))for(boolean gpu:new boolean[]{false,true})pool.add(p(w,h,rate,gpu,true));
                }
                pool.sort((a,b)->Policy.compareSmooth(a,b,0,720,hz));Policy.ultraSmoothOrder921(pool,hz,0);
                List<Policy.Candidate> tries=Policy.adaptiveAttempts921(pool,false);
                check(!tries.isEmpty()&&!tries.get(0).rotated,"direct first");
                check(tries.get(0).rate==hz,"full refresh intent available");
                for(Policy.Candidate c:tries)check(Policy.smoothSize921(0,c.w,c.h,sw,sh,720),"no out-of-range fallback");
            }
        }
        Policy.Candidate hi=p(720,1600,120,false,true),lo=p(480,1066,120,false,true),mid=p(540,1200,120,false,true),alt=p(480,1066,120,false,false);
        check(pick(0,120,hi,lo,mid)==lo,"prefer lowest cost at equal high cadence");
        check(pick(1,120,hi,lo,mid)==lo,"adaptive Direct also workload first");
        lo.rate=60;mid.rate=90;check(pick(0,120,hi,lo,mid)==hi,"preserve higher genuine rate when supported");
        lo.rate=120;lo.benchImpact=true;check(pick(0,120,hi,lo)==hi,"known foreground impact excluded");
        lo.benchImpact=false;lo.liveMeasured=75;lo.liveStability=.75;check(pick(0,120,hi,lo)==hi,"unstable live evidence beats speculation");
        check(!Policy.smoothSize921(0,864,1920,1080,2400,720),"no 864");
        check(!Policy.smoothSize921(0,440,978,1080,2400,720),"no below 480");
        check(!Policy.smoothSize921(0,720,1500,1080,2400,720),"wrong aspect rejected");
        check(!Policy.smoothSize921(0,720,1600,1080,2400,540),"learned ceiling enforced");
        check(Policy.smoothSize921(4,720,1600,1080,2400,720),"720 locked");
        check(!Policy.smoothSize921(4,640,1422,1080,2400,720),"720 lock not silently downgraded");
        check(Policy.smoothSize921(3,480,1066,1080,2400,480),"480 direct valid");
        check(Policy.resolvePressureWithPixels921(0,720,1080)&&Policy.lowerSmoothEdge921(720,1080)==672,"pressure removes pixels before FPS");
        check(Policy.lowerSmoothEdge921(540,1080)==480&&!Policy.resolvePressureWithPixels921(0,480,1080),"min tier reached");
        check(!Policy.resolvePressureWithPixels921(4,720,1080),"manual resolution remains locked");
        check(Policy.smoothBudget921(720,1600,120,true)<Policy.bitrate(720,1600,120,true,true),"performance bitrate");
        check(Policy.smoothBudget921(480,1066,120,true)>Policy.bitrate(480,1066,120,true,false),"maintain small text clarity");
        lo.liveMeasured=0;lo.liveStability=1;lo.probe=true;lo.level=0;
        check(Policy.adaptiveDiscovery921(Arrays.asList(hi),Arrays.asList(lo),120,0)==null,"no speculative discovery over fast direct");
        hi.rate=60;
        check(Policy.adaptiveDiscovery921(Arrays.asList(hi),Arrays.asList(lo),120,0)==lo,"bounded lowest-cost direct discovery");
        lo.blockedMask=1;check(Policy.adaptiveDiscovery921(Arrays.asList(hi),Arrays.asList(lo),120,0)==null,"cooldown respected");
        check(Policy.adaptiveProbe921(true,false,480,720,60,120,false),"reserve low cost direct setup fallback");
        check(!Policy.adaptiveProbe921(true,false,480,720,120,120,false),"high rate uses bounded discovery only");
        check(!Policy.adaptiveProbe921(true,true,480,720,60,120,false),"no speculative GPU");
        System.out.println("PASS "+n+" adaptive Smooth resolution, cadence, pressure and direct discovery assertions");
    }
}
