package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.util.*;
import java.util.function.BooleanSupplier;

import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;

/** Explicit, resumable device-local encoder setup catalogue. Never runs during capture. */
final class CustomMatrix950 {
    static final long TTL=86400000L;
    static final class Entry {
        final int side,rate,codec,bits,state;
        final long at;
        Entry(int side,int rate,int codec,int bits,int state,long at){
            this.side=side;this.rate=rate;this.codec=codec;this.bits=bits;this.state=state;this.at=at;
        }
        String id(){return side+","+rate+","+codec+","+bits;}
        String encode(){return id()+","+state+","+at;}
        boolean confirmed(){return CustomOptions949.confirmed(state);}
        Settings settings(Settings base){
            Settings s=new Settings(base);s.mode=CUSTOM;s.side=side;s.fps=rate;s.codec=codec;s.mbps=bits;return s;
        }
        boolean same(Entry b){return side==b.side&&rate==b.rate&&codec==b.codec&&bits==b.bits;}
        int field(int field){return field==0?side:field==1?rate:field==2?codec:bits;}
    }
    static String key(Screen d,Settings s){
        return "customMatrix953."+Build.FINGERPRINT+"."+d.width+"x"+d.height+"."+d.maxHz+"."+s.color;
    }
    static Entry tuple(Screen d,Settings s){
        return new Entry(s.side==0?Math.min(d.width,d.height):s.side,s.fps==0?d.maxHz:s.fps,
            s.codec,s.mbps,CustomCheck947.UNCHECKED,0);
    }
    static LinkedHashMap<String,Entry> read(Context c,Screen d,Settings s){
        LinkedHashMap<String,Entry> out=new LinkedHashMap<>();
        String raw="";
        try{raw=prefs(c).getString(key(d,s),"");}catch(RuntimeException ignored){}
        long now=System.currentTimeMillis();
        for(String line:raw.split(";")){
            try{
                String[] v=line.split(",");
                if(v.length!=6)continue;
                Entry x=new Entry(Integer.parseInt(v[0]),Integer.parseInt(v[1]),Integer.parseInt(v[2]),
                    Integer.parseInt(v[3]),Integer.parseInt(v[4]),Long.parseLong(v[5]));
                if(x.side<=0||x.side>Math.min(d.width,d.height)||x.rate<60||x.rate>d.maxHz||
                    x.codec<0||x.codec>2||x.bits<0||x.bits>160||x.state<0||x.state>3||
                    !CustomCheck947.fresh(now,x.at,TTL))continue;
                out.put(x.id(),x);
            }catch(RuntimeException ignored){}
        }
        return out;
    }
    static void save(Context c,Screen d,Settings s,Map<String,Entry> entries){
        StringBuilder out=new StringBuilder();
        for(Entry e:entries.values())out.append(e.encode()).append(';');
        prefs(c).edit().putString(key(d,s),out.toString()).apply();
    }
    static void remember(Context c,Screen d,Settings s,int state){
        if(!Profiles.basicCustom(s,d))return;
        Entry x=tuple(d,s);
        Map<String,Entry> entries=read(c,d,s);
        entries.put(x.id(),new Entry(x.side,x.rate,x.codec,x.bits,state,System.currentTimeMillis()));
        save(c,d,s,entries);
    }
    static List<Entry> confirmed(Collection<Entry> entries){
        List<Entry> result=new ArrayList<>();
        for(Entry e:entries)if(e.confirmed())result.add(e);
        result.sort((a,b)->{
            int cmp=Boolean.compare(a.bits!=0,b.bits!=0);if(cmp!=0)return cmp;
            cmp=Integer.compare(b.side,a.side);if(cmp!=0)return cmp;
            cmp=Integer.compare(b.rate,a.rate);if(cmp!=0)return cmp;
            cmp=Integer.compare(a.codec,b.codec);return cmp!=0?cmp:Integer.compare(a.bits,b.bits);
        });
        return result;
    }
    static Entry exact(Collection<Entry> entries,Entry target){
        for(Entry e:entries)if(e.confirmed()&&e.same(target))return e;
        return null;
    }
    static Entry alternative(Collection<Entry> entries,Entry wanted,int field){
        Entry best=null;int bestScore=Integer.MIN_VALUE;
        for(Entry e:entries){
            if(!e.confirmed()||e.field(field)!=wanted.field(field))continue;
            int score=0;
            for(int i=0;i<4;i++)if(e.field(i)==wanted.field(i))score+=100;
            if(e.bits==0)score+=3;
            // Prefer closest compatible resolution/rate, not an unexplained downgrade.
            score-=Math.min(30,Math.abs(e.side-wanted.side)/80+Math.abs(e.rate-wanted.rate)/10);
            if(score>bestScore){best=e;bestScore=score;}
        }
        return best;
    }
    static void add(Map<String,Entry> list,int side,int rate,int codec,int bits){
        Entry x=new Entry(side,rate,codec,bits,CustomCheck947.UNCHECKED,0);
        list.putIfAbsent(x.id(),x);
    }
    static List<Entry> videoCandidates(Screen d,Settings base){
        int edge=Math.min(d.width,d.height),max=d.maxHz;
        LinkedHashMap<String,Entry> result=new LinkedHashMap<>();
        if(max<60)return new ArrayList<>();
        Entry current=tuple(d,base);
        if(Profiles.basicCustom(base,d)){
            result.put(current.id(),current);
            if(current.bits!=0)add(result,current.side,current.rate,current.codec,0);
        }
        // Try plausible high-motion anchors before speculative native formats.
        LinkedHashSet<Integer> anchors=new LinkedHashSet<>(Arrays.asList(Math.min(edge,480),Math.min(edge,640),Math.min(edge,720)));
        for(int rate:new int[]{60,max})for(int codec:new int[]{1,2})for(int side:anchors)add(result,side,rate,codec,0);
        LinkedHashSet<Integer> sizes=new LinkedHashSet<>();sizes.add(edge);
        for(int side:SIZES)if(side>0&&side<=edge)sizes.add(side);
        LinkedHashSet<Integer> rates=new LinkedHashSet<>();rates.add(max);rates.add(60);
        for(int rate:RATES)if(rate>=60&&rate<=max)rates.add(rate);
        // Interleave exact sizes and rates; both codecs tested independently.
        for(int rate:rates)for(int side:sizes)for(int codec:new int[]{1,2})add(result,side,rate,codec,0);
        return new ArrayList<>(result.values());
    }
    static List<Entry> bitrateCandidates(Entry anchor){
        List<Entry> out=new ArrayList<>();
        if(anchor==null)return out;
        // Useful rates first; all choices are exact fixed bitrates, not inferred.
        LinkedHashSet<Integer> rates=new LinkedHashSet<>(Arrays.asList(6,8,10,12,16,4,24,32));
        for(int bits:MBPS)if(bits>0)rates.add(bits);
        for(int bits:rates)out.add(new Entry(anchor.side,anchor.rate,anchor.codec,bits,CustomCheck947.UNCHECKED,0));
        return out;
    }
    interface Check {int run(Settings s,CustomCheck947.Budget budget,BooleanSupplier cancel);}
    interface Progress {void update(Entry entry,int checked,int confirmed);}
    static Entry anchor(Screen d,Settings base,Collection<Entry> entries,List<Entry> ordered){
        Entry current=tuple(d,base);
        for(Entry e:entries)if(e.confirmed()&&e.side==current.side&&e.rate==current.rate&&
            (current.codec==0||e.codec==current.codec)&&e.bits==0)return e;
        for(Entry q:ordered)for(Entry e:entries)if(e.confirmed()&&e.bits==0&&e.same(q))return e;
        return null;
    }
    static boolean scanOne(Context c,Screen d,Settings base,LinkedHashMap<String,Entry> entries,Entry q,
                           CustomCheck947.Budget total,BooleanSupplier stop,Check check,Progress progress){
        if(total.done()||stop.getAsBoolean())return false;
        long ms=Math.max(0,(total.endNs-System.nanoTime())/1000000L);
        int cap=Math.min(6,total.remaining);
        CustomCheck947.Budget local=new CustomCheck947.Budget(ms,cap);
        int state;
        try{state=check.run(q.settings(base),local,stop);}catch(RuntimeException ex){state=CustomCheck947.UNCHECKED;}
        total.remaining-=cap-local.remaining;
        if(stop.getAsBoolean()||Thread.currentThread().isInterrupted())return false;
        Entry e=new Entry(q.side,q.rate,q.codec,q.bits,state,System.currentTimeMillis());
        entries.put(q.id(),e);save(c,d,base,entries);
        progress.update(e,entries.size(),CustomGuide954.count(entries.values()));
        return true;
    }
    static LinkedHashMap<String,Entry> run(Context c,Screen d,Settings base,CustomCheck947.Budget total,
                                            BooleanSupplier stop,Check check,Progress progress){
        LinkedHashMap<String,Entry> entries=read(c,d,base);
        List<Entry> video=videoCandidates(d,base);
        // Recheck the current exact tuple (fresh setup cache is reused). This allows
        // additional fixed bitrate tests for a newly chosen profile.
        Entry selected=tuple(d,base);
        if(Profiles.basicCustom(base,d))
            scanOne(c,d,base,entries,selected,total,stop,check,progress);
        int first=Math.min(video.size(),13);
        Set<String> visited=new HashSet<>();visited.add(selected.id());
        for(int i=0;i<first;i++){
            Entry q=video.get(i);visited.add(q.id());
            if(!entries.containsKey(q.id())&&!scanOne(c,d,base,entries,q,total,stop,check,progress))return entries;
        }
        Entry anchor=anchor(d,base,entries.values(),video);
        List<Entry> bitrates=bitrateCandidates(anchor);
        // Reserve time for all four settings: bitrate ladder on a proven
        // combination, plus broad discovery of resolution/rate/codec profiles.
        int bi=0;
        for(int i=first;i<video.size();i++){
            if(bi<bitrates.size()){
                Entry q=bitrates.get(bi++);visited.add(q.id());
                if(!entries.containsKey(q.id())&&!scanOne(c,d,base,entries,q,total,stop,check,progress))return entries;
            }
            Entry q=video.get(i);visited.add(q.id());
            if(!entries.containsKey(q.id())&&!scanOne(c,d,base,entries,q,total,stop,check,progress))return entries;
            if(anchor==null){
                anchor=anchor(d,base,entries.values(),video);
                if(anchor!=null)bitrates=bitrateCandidates(anchor);
            }
        }
        while(bi<bitrates.size()){
            Entry q=bitrates.get(bi++);visited.add(q.id());
            if(!entries.containsKey(q.id())&&!scanOne(c,d,base,entries,q,total,stop,check,progress))return entries;
        }
        // Only after new combinations: retry prior unconfirmed entries, never
        // loop endlessly on the same speculative native configuration.
        for(Entry q:new ArrayList<>(entries.values())){
            if(stop.getAsBoolean()||total.done())break;
            if(!q.confirmed()&&System.currentTimeMillis()-q.at>=120000L&&visited.contains(q.id()))
                scanOne(c,d,base,entries,q,total,stop,check,progress);
        }
        return entries;
    }
}
