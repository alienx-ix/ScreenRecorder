package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import java.util.*;
import java.util.function.BooleanSupplier;
import static com.hakunaalabs.screenrecorder.prototype.CustomMatrix950.*;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;

/** Device-local suggestions. A successful setup is never treated as measured speed. */
final class CustomGuide954 {
    static final String[] NAMES={"Balanced","High frame rate","Fine detail"};
    static double score(Entry e,int goal,int edge,int hz){
        double size=e.side/(double)edge, rate=e.rate/(double)hz;
        // For each use case prefer adaptive rate control, then familiar AVC
        // on equal settings. Detail and frame rate have different priorities.
        double utility=goal==1?e.rate*10000.+e.side:goal==2?e.side*1000.+e.rate:
            Math.min(1.,e.side/(double)Math.min(720,edge))*.5+rate*.45-size*size*rate*.12;
        return utility+(e.bits==0?.025:0)+(e.codec==1?.001:0);
    }
    static Map<String,Entry> picks(Collection<Entry> entries,int edge,int hz){
        Map<String,Entry> result=new LinkedHashMap<>();
        Set<String> seen=new HashSet<>();
        for(int i=0;i<NAMES.length;i++){
            Entry best=null;
            for(Entry e:entries)if(e.confirmed()&&e.side<=edge&&e.rate<=hz&&
                (best==null||score(e,i,edge,hz)>score(best,i,edge,hz)))best=e;
            if(best!=null&&seen.add(best.id()))result.put(NAMES[i],best);
        }
        return result;
    }
    static int count(Collection<Entry> entries){
        int n=0;for(Entry e:entries)if(e.confirmed())n++;return n;
    }
    static String changes(Entry before,Entry after,int field){
        StringJoiner j=new StringJoiner(" · ");
        if(field!=0&&before.side!=after.side)j.add(after.side+"p");
        if(field!=1&&before.rate!=after.rate)j.add(after.rate+" fps");
        if(field!=2&&before.codec!=after.codec)j.add(CODECS[after.codec]);
        if(field!=3&&before.bits!=after.bits)j.add(after.bits==0?"Adaptive":after.bits+" Mbps");
        return j.toString();
    }
    // Interleave light and higher-load profiles. Use the existing exact checker,
    // shared catalogue and cancellation contract. More tests remain opt-in.
    static LinkedHashMap<String,Entry> quick(Context c,Screen d,Settings base,
            CustomCheck947.Budget budget,BooleanSupplier stop,Check check,Progress progress){
        LinkedHashMap<String,Entry> entries=read(c,d,base);
        int edge=Math.min(d.width,d.height),hz=d.maxHz;
        if(hz<60||stop.getAsBoolean())return entries;
        LinkedHashMap<String,Entry> queue=new LinkedHashMap<>();
        if(basicCustom(base,d)){Entry selected=tuple(d,base);queue.put(selected.id(),selected);}
        for(int[] item:new int[][]{{480,60,1},{720,hz,1},{720,60,2},{640,hz,2},
                {edge,60,1},{720,60,1},{640,hz,1},{720,hz,2},{edge,hz,2},{480,60,2},{edge,60,2}}){
            add(queue,Math.min(item[0],edge),item[1],item[2],0);
        }
        for(Entry q:queue.values()){
            if(budget.done()||stop.getAsBoolean())return entries;
            Entry old=entries.get(q.id());
            if(old!=null&&(old.confirmed()||CustomCheck947.fresh(System.currentTimeMillis(),old.at,120000L)))continue;
            if(!scanOne(c,d,base,entries,q,budget,stop,check,progress))return entries;
        }
        Entry anchor=anchor(d,base,entries.values(),new ArrayList<>(queue.values()));
        if(anchor!=null)for(int bits:new int[]{8,12,16}){
            Entry q=new Entry(anchor.side,anchor.rate,anchor.codec,bits,CustomCheck947.UNCHECKED,0);
            if(!entries.containsKey(q.id())&&!scanOne(c,d,base,entries,q,budget,stop,check,progress))break;
        }
        return entries;
    }
}
