package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.view.Surface;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Setup-only availability checking. No projection, synthetic rendering, audio, or file. */
final class CustomCheck947 {
    static final int UNAVAILABLE=0, SETUP=1, VERIFIED=2, UNCHECKED=3;
    static final int PASS=1, REJECT=0, RETRY=-1;
    static final class Trace {
        int attempts, rejected, temporary, empty, cached;
        boolean runtimeDeferred254;
        String last="";
        void note(String message){last=message;}
        String summary(){return attempts+" encoder attempts · "+rejected+" rejected · "+temporary+" temporary errors · "+empty+" without exact candidate"+(last.isEmpty()?"":"\nLast: "+last);}
    }
    static final long POSITIVE_MS=86400000L, NEGATIVE_MS=120000L;
    static final class Budget {
        final long endNs;
        int remaining;
        Budget(long durationMs,int attempts){endNs=System.nanoTime()+durationMs*1000000L;remaining=attempts;}
        boolean done(){return remaining<=0||System.nanoTime()>=endNs||Thread.currentThread().isInterrupted();}
        boolean take(){if(done())return false;remaining--;return true;}
    }
    interface Probe {int trySetup(Profiles.Choice p,Profiles.Screen d,int variant);}
    static boolean fresh(long now,long at,long ttl){return at>0&&now>=at&&now-at<ttl;}
    static String resultKey(Profiles.Screen d,Profiles.Settings s){return Profiles.validationKey(d,s)+".setup953";}
    static String liveFailureKey255(Profiles.Screen d,Profiles.Settings s){return resultKey(d,s)+".liveFailed255";}
    static boolean liveFailed255(Context c,Profiles.Screen d,Profiles.Settings s){
        try{return fresh(System.currentTimeMillis(),Profiles.prefs(c).getLong(liveFailureKey255(d,s),0),POSITIVE_MS);}
        catch(RuntimeException unavailable){return false;}
    }
    static void liveResult255(Context c,Profiles.Screen d,Profiles.Settings s,boolean success){
        SharedPreferences.Editor e=Profiles.prefs(c).edit();
        if(success)e.remove(liveFailureKey255(d,s));
        else e.putLong(liveFailureKey255(d,s),System.currentTimeMillis());
        e.apply();
    }
    static int cachedVariant(SharedPreferences pref,Profiles.Screen d,Profiles.Choice p,long now){
        String k=p.memoryKey(d)+".setup947";
        int v=pref.getInt(k+".variant",-1);
        return v>=0&&v<=2&&fresh(now,pref.getLong(k+".at",0),POSITIVE_MS)&&
                !Policy.cooldown(now,pref.getLong(p.memoryKey(d)+".fail"+v,0))&&
                !Policy.cooldown(now,pref.getLong(p.runtimeKey254(d,v),0))?v:-1;
    }
    // An injectable setup call permits host replay of the actual checker
    // without pretending an Android codec runs in a simulator.
    static int check(Context c,Profiles.Screen d,Profiles.Settings s,Budget budget,BooleanSupplier cancel,Probe probe){
        return check(c,d,s,budget,cancel,probe,null);
    }
    private static int check(Context c,Profiles.Screen d,Profiles.Settings s,Budget budget,BooleanSupplier cancel,Probe probe,Trace trace){
        if(cancel.getAsBoolean())return UNCHECKED;
        if(!Profiles.basicCustom(s,d))return UNAVAILABLE;
        Profiles.Plan plan=Profiles.list(c,s,d,false);
        SharedPreferences pref=Profiles.prefs(c);
        long now=System.currentTimeMillis();
        for(Profiles.Choice p:plan.candidates){
            if(p.preferred>=0&&(p.blockedMask&(1<<p.preferred))==0||p.configured>=0&&(p.blockedMask&(1<<p.configured))==0)return VERIFIED;
            if(p.setupVariant947>=0&&(p.blockedMask&(1<<p.setupVariant947))==0)return SETUP;
        }
        if(plan.candidates.isEmpty())return UNAVAILABLE;
        String key=resultKey(d,s);
        // Prior failed tuple is a temporary negative hint, never a permanent ban.
        if(fresh(now,pref.getLong(key+".rejectedAt",0),NEGATIVE_MS)||
           Policy.cooldown(now,pref.getLong(Profiles.validationKey(d,s),0)))return UNAVAILABLE;
        if(budget.done())return UNCHECKED;
        boolean retry=false;int attempts=0;
        // First try the preferred exact profiles, preserving the proven
        // unlisted Direct compatible/basic pair ahead of fallback routes.
        // Then test remaining variants instead of calling the tuple rejected
        // after only one variant. Global picker budget and six/tuple cap stay.
        List<Profiles.Choice> routes=new ArrayList<>();
        List<Integer> variants=new ArrayList<>();
        Profiles.Choice first=plan.candidates.get(0);
        boolean directProbe=first.probe&&!first.rotated;
        for(int round=0;round<3;round++){
            for(Profiles.Choice p:plan.candidates){
                if(directProbe&&p==first&&round==1)continue;
                routes.add(p);variants.add(p.variant(round));
                if(directProbe&&p==first&&round==0){routes.add(p);variants.add(p.variant(1));}
            }
        }
        // Continue beyond the first batch. Only explicit rejections can skip
        // a variant. Temporary failures move to the end of the next pass.
        int cursor=pref.getInt(key+".cursor957",0);
        if(cursor<0||cursor>=routes.size())cursor=0;
        for(int step=0;step<routes.size();step++){
                int i=(cursor+step)%routes.size();
                // A recent live start failure is neither a permanent
                // rejection nor a reason to silently downgrade this tuple.
                if((routes.get(i).blockedMask&(1<<variants.get(i)))!=0){
                    retry=true;
                    if(trace!=null&&!trace.runtimeDeferred254){
                        trace.runtimeDeferred254=true;trace.temporary++;
                        trace.note("Recent live encoder failure; exact variant on a short retry hold");
                    }
                    continue;
                }
                String rejected=key+".route957."+routes.get(i).memoryKey(d)+"."+variants.get(i);
                if(fresh(now,pref.getLong(rejected,0),NEGATIVE_MS))continue;
                if(cancel.getAsBoolean())return UNCHECKED;
                if(attempts>=6||!budget.take()){
                    pref.edit().putInt(key+".cursor957",i).apply();
                    return UNCHECKED;
                }
                Profiles.Choice p=routes.get(i);
                int variant=variants.get(i);attempts++;
                int result;
                try{result=probe.trySetup(p,d,variant);}catch(RuntimeException e){result=RETRY;}
                if(cancel.getAsBoolean())return UNCHECKED;
                if(result==REJECT)pref.edit().putLong(rejected,now).apply();
                if(result==PASS){
                    String format=p.memoryKey(d)+".setup947";
                    pref.edit().putInt(format+".variant",variant).putLong(format+".at",System.currentTimeMillis())
                        .remove(key+".cursor957").remove(key+".rejectedAt").remove(Profiles.validationKey(d,s)).apply();
                    return SETUP;
                }
                if(result==RETRY)retry=true;
        }
        if(cancel.getAsBoolean()||retry)return UNCHECKED;
        // Only completely attempted exact plan gets a short negative cache.
        pref.edit().putLong(key+".rejectedAt",System.currentTimeMillis()).apply();
        return UNAVAILABLE;
    }
    static int check(Context c,Profiles.Screen d,Profiles.Settings s,Budget b,BooleanSupplier cancel){
        return check(c,d,s,b,cancel,new Trace());
    }
    static int check(Context c,Profiles.Screen d,Profiles.Settings s,Budget b,BooleanSupplier cancel,Trace trace){
        final int[] calls={0};
        int result=check(c,d,s,b,cancel,(p,screen,v)->{
            calls[0]++;trace.attempts++;
            int outcome=trySetup(p,screen,v,trace,()->!cancel.getAsBoolean());
            if(outcome==REJECT)trace.rejected++;
            if(outcome==RETRY)trace.temporary++;
            return outcome;
        },trace);
        if(calls[0]==0){
            if(result==UNAVAILABLE)trace.empty++;
            else if(result==SETUP||result==VERIFIED)trace.cached++;
        }
        return result;
    }
    static int complete(Context c,Profiles.Screen d,Profiles.Settings s,Budget b,BooleanSupplier cancel,Trace trace){
        int result;
        do{
            int before=b.remaining;
            result=check(c,d,s,b,cancel,trace);
            if(before-b.remaining<6||trace.temporary>0)break;
        }while(result==UNCHECKED&&!b.done()&&!cancel.getAsBoolean());
        return result;
    }
    static int trySetup(Profiles.Choice p,Profiles.Screen d,int variant){return trySetup(p,d,variant,new Trace(),()->true);}
    static int trySetup(Profiles.Choice p,Profiles.Screen d,int variant,Trace trace,BooleanSupplier stillSafe){
        MediaCodec codec=null;Surface surface=null;boolean started=false;
        try{
            codec=MediaCodec.createByCodecName(p.name);
            codec.configure(p.format(d.maxHz,variant),null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
            MediaFormat input=null;
            try{input=codec.getInputFormat();}catch(RuntimeException ignored){}
            // Encoder input is raw video; its MIME is NOT the encoded MIME.
            // Match the live recorder's input-rate guard, then inspect the
            // initial *output* format (if present). The live output format
            // is checked again before muxing; setup is not throughput proof.
            if(input!=null&&Policy.negotiatedMismatch944(p.rate,p.number(input,MediaFormat.KEY_FRAME_RATE))){
                trace.note("Encoder input rate differs from "+p.rate+" fps");return REJECT;
            }
            MediaFormat output=null;
            try{output=codec.getOutputFormat();}catch(RuntimeException ignored){}
            if(output!=null){
                if(output.containsKey(MediaFormat.KEY_WIDTH)&&output.containsKey(MediaFormat.KEY_HEIGHT)&&!p.matches(output)){
                    trace.note("Encoder reports different output dimensions");return REJECT;
                }
                if(output.containsKey(MediaFormat.KEY_MIME)&&!p.mime.equalsIgnoreCase(output.getString(MediaFormat.KEY_MIME))){
                    trace.note("Encoder reports different output codec");return REJECT;
                }
                String mismatch=Policy.mismatch(p.rate,p.fixed?p.bits:0,p.number(output,MediaFormat.KEY_FRAME_RATE),p.number(output,MediaFormat.KEY_BIT_RATE));
                if(!mismatch.isEmpty()){trace.note(mismatch);return REJECT;}
            }
            if(!stillSafe.getAsBoolean())return RETRY;
            surface=codec.createInputSurface();codec.start();started=true;
            return PASS;
        }catch(IllegalArgumentException rejected){trace.note(p.name+" rejected setup");return REJECT;}
        catch(Exception unavailable){trace.note(p.name+": "+unavailable.getClass().getSimpleName());return RETRY;}
        finally{
            if(codec!=null){if(started)try{codec.stop();}catch(RuntimeException ignored){}try{codec.release();}catch(RuntimeException ignored){}}
            if(surface!=null)try{surface.release();}catch(RuntimeException ignored){}
        }
    }
}
