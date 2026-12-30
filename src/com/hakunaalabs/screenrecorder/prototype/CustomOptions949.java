package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import java.util.*;
import java.util.function.BooleanSupplier;

final class CustomOptions949 {
    static int[] values(int[] input,int maximum,boolean dedupeMaximum){
        TreeSet<Integer> out=new TreeSet<>();
        for(int value:input)if(value<=maximum)out.add(value);
        if(dedupeMaximum&&out.contains(0))out.remove(maximum);
        int[] result=new int[out.size()];int i=0;
        for(int value:out)result[i++]=value;
        return result;
    }
    static boolean confirmed(int state){return state==CustomCheck947.SETUP||state==CustomCheck947.VERIFIED;}
    static String label(int state){
        return state==CustomCheck947.VERIFIED?"Verified":state==CustomCheck947.SETUP?"Setup checked":
            state==CustomCheck947.UNAVAILABLE?"Not confirmed with other settings":"Not yet checked";
    }
    static String summary(int state){
        if(confirmed(state))return "Exact setup checked · Actual FPS may vary";
        return "Combination not confirmed. Change any setting or find a compatible setup.";
    }
    static List<Profiles.Settings> candidates(Profiles.Screen d,Profiles.Settings base){
        int edge=Math.min(d.width,d.height),max=d.maxHz;
        List<Profiles.Settings> out=new ArrayList<>();
        if(max<Policy.MIN_CAPTURE)return out;
        // Candidate combinations change multiple fields explicitly, never
        // mutate the draft. First test cache of all suggestions. Use adaptive
        // bitrate and Auto codec on recovery; user must approve the tuple.
        LinkedHashSet<Integer> sizes=new LinkedHashSet<>();
        if(base.side>0&&base.side<=edge)sizes.add(base.side);
        sizes.add(Math.min(edge,720));sizes.add(Math.min(edge,640));sizes.add(Math.min(edge,480));
        LinkedHashSet<Integer> rates=new LinkedHashSet<>();
        if(base.fps>=60&&base.fps<=max)rates.add(base.fps);
        rates.add(max);rates.add(60);
        for(int size:sizes)for(int rate:rates){
            Profiles.Settings s=new Profiles.Settings(base);s.mode=Profiles.CUSTOM;
            s.side=size;s.fps=rate;s.codec=0;s.mbps=0;out.add(s);
        }
        // Interleave pixel loads. A native/maximum combination should not
        // consume all checks before a feasible lower-load combination.
        out.sort((a,b)->{
            double pa=(double)a.side*a.side*a.fps,pb=(double)b.side*b.side*b.fps;
            return Double.compare(Math.abs(Math.log(pa/(640.*640*max))),Math.abs(Math.log(pb/(640.*640*max))));
        });
        return out;
    }
    static Profiles.Settings find(Context c,Profiles.Screen d,Profiles.Settings base,CustomCheck947.Budget budget,BooleanSupplier cancelled){
        List<Profiles.Settings> options=candidates(d,base);
        long end=budget.endNs;
        for(Profiles.Settings candidate:options){
            if(cancelled.getAsBoolean())return null;
            if(confirmed(CustomCheck947.check(c,d,candidate,new CustomCheck947.Budget(0,0),cancelled)))return candidate;
        }
        for(Profiles.Settings candidate:options){
            if(cancelled.getAsBoolean()||budget.done())break;
            long remainingMs=Math.max(0,(end-System.nanoTime())/1000000L);
            int count=Math.min(3,budget.remaining);
            CustomCheck947.Budget local=new CustomCheck947.Budget(remainingMs,count);
            int result=CustomCheck947.check(c,d,candidate,local,cancelled);
            budget.remaining-=count-local.remaining;
            if(confirmed(result))return candidate;
        }
        return null;
    }
}
