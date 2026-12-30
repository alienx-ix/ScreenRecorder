package com.hakunaalabs.screenrecorder.prototype;

import java.util.*;

public class HdMatrix {
    static int checks;
    static void check(boolean b,String msg){
        if(!b)throw new AssertionError(msg);
        checks++;
    }
    static Policy.Candidate profile(int w,int h,int rate,boolean rotate){
        Policy.Candidate p=new Policy.Candidate();
        p.w=w;p.h=h;p.rate=rate;p.rotated=rotate;p.hardware=true;p.level=2;
        p.name="vendor.avc";p.nominalEdge=p.edge();return p;
    }
    static List<Policy.Candidate> plan(List<Policy.Candidate> raw,int route,int sw,int sh,int hz){
        List<Policy.Candidate> valid=new ArrayList<>();
        boolean direct=Policy.strictDirect(route);
        for(Policy.Candidate p:raw)
            if(p.rate<=hz && Policy.allowRoute(true,direct,p.hardware,p.rotated)
                && Policy.smoothSize(route,p.w,p.h,sw,sh))valid.add(p);
        valid.sort((a,b)->Policy.compareSmooth(a,b,0,Math.min(sw,sh),hz));
        Policy.steadyHdFirst(valid,route);
        Policy.smoothOrder(valid,hz);
        return route==3?Policy.smoothAttempts(valid,true):Policy.hdAttempts(valid,direct);
    }
    public static void main(String[] args){
        check(Policy.upgradeRoute(3,false)==0,"old 480 opt-in cleared on migration");
        check(Policy.upgradeRoute(3,true)==3,"new 480 opt-in retained");
        for(int r:new int[]{0,1,2,4,5})check(Policy.upgradeRoute(r,false)==r,"other routes unchanged");
        Policy.Candidate tiny=profile(480,1066,120,false),native60=profile(1080,2400,60,false);
        Policy.Candidate hd=profile(720,1600,90,false),gpu=profile(720,1600,120,true);
        List<Policy.Candidate> all=Arrays.asList(tiny,native60,hd,gpu);
        check(plan(Arrays.asList(tiny,native60),0,1080,2400,120).get(0)==native60,"480p120 must not displace 1080p60");
        check(plan(all,0,1080,2400,120).get(0)==hd,"fast direct HD");
        check(plan(all,3,1080,2400,120).get(0)==tiny,"explicit opt-in");
        check(plan(all,5,1080,2400,120).get(0)==native60,"1080 lock");
        check(plan(Arrays.asList(tiny,gpu),0,1080,2400,120).get(0)==gpu,"HD GPU before tiny direct");
        check(plan(Arrays.asList(tiny),0,1080,2400,120).isEmpty(),"unsupported HD fails visibly");
        check(plan(Arrays.asList(tiny,gpu),1,1080,2400,120).isEmpty(),"strict route");
        for(int r:new int[]{6,7,8}){
            int w=r==6?720:r==7?1080:864,h=w*20/9;
            Policy.Candidate peak=profile(w,h,120,false),steady=profile(w,h,120,false);
            steady.name="other";steady.liveMeasured=117;
            check(Policy.requestThroughput(r,peak),"HD rate hint");
            check(!Policy.requestThroughput(r,profile(w,h,60,false)),"no hint at 60");
            check(!Policy.requestThroughput(r,profile(w,h,120,true)),"no rotated hint");
            check(plan(Arrays.asList(peak,steady,tiny),r,1080,2400,120).get(0)==steady,"steady evidence wins near tie");
            steady.qualityRatio=.7;
            check(plan(Arrays.asList(peak,steady),r,1080,2400,120).get(0)==peak,"protect detail");
            steady.qualityRatio=1;steady.liveMeasured=88;
            check(plan(Arrays.asList(peak,steady),r,1080,2400,120).get(0)==peak,"keep faster option");
            check(plan(Arrays.asList(tiny,profile(w,h,120,true)),r,1080,2400,120).isEmpty(),"no fallback to GPU or 480");
        }
        for(int[] d:new int[][]{{720,1600},{1080,2400},{1080,1920},{1440,3200},{1200,1920}}){
            for(boolean landscape:new boolean[]{false,true})for(int hz:new int[]{60,90,120,144,165}){
                int sw=d[landscape?1:0],sh=d[landscape?0:1];
                List<Policy.Candidate> pool=new ArrayList<>();
                for(int side:Policy.sizes(d[0],0))for(int fps:Policy.rates(hz,0)){
                    int longSide=Policy.aligned((int)Math.round(side*(double)d[1]/d[0]),2);
                    for(boolean rot:new boolean[]{true,false})
                        pool.add(profile(landscape?longSide:side,landscape?side:longSide,fps,rot));
                }
                for(int route=0;route<9;route++){
                    List<Policy.Candidate> tries=plan(pool,route,sw,sh,route==2?60:hz);
                    check(tries.isEmpty()==(Policy.lockEdge(route)>d[0]),"availability");
                    check(tries.size()<=12&&new HashSet<>(tries).size()==tries.size(),"bounded distinct retries");
                    for(Policy.Candidate p:tries){
                        check(route==3?p.edge()==480:p.edge()>=720,"no unrequested tiny output");
                        check(route<4||p.edge()==(route==4||route==6?720:route==8?864:1080),"exact lock");
                        check(!Policy.strictDirect(route)||!p.rotated,"strict direct");
                    }
                }
            }
        }
        System.out.println("PASS "+checks+" HD selection assertions across simulated devices");
    }
}
