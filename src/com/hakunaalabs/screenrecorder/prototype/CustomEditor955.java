package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;

/** Pure presentation model. No preferences, codec calls or live capture state. */
final class CustomEditor955 {
    static List<Integer> choices(int field,int edge,int hz,int selected,boolean all){
        int[] values=field==0?SIZES:field==1?RATES:field==2?new int[]{0,1,2}:MBPS;
        int[] priority=field==0?new int[]{720,0,1080,480,640}:field==1?new int[]{60,0,90,120}:
                field==2?new int[]{0,1,2}:new int[]{0,8,16,24};
        TreeSet<Integer> result=new TreeSet<>();
        result.add(selected);
        for(int v:all?values:priority){
            if(!all&&result.size()==3)break;
            if(field==0&&(v>edge||v==edge&&selected!=edge||v==0&&selected==edge))continue;
            if(field==1&&(v>hz||v==hz&&selected!=hz||v==0&&selected==hz))continue;
            result.add(v);
        }
        List<Integer> out=new ArrayList<>(result);
        if(field<2&&out.remove(Integer.valueOf(0)))out.add(0);
        return out;
    }
    static String preview(Screen d,Settings s){
        int edge=Math.min(d.width,d.height),fps=s.fps==0?d.maxHz:s.fps;
        double scale=s.side==0?1:s.side/(double)edge;
        int w=Policy.aligned((int)Math.round(d.width*scale),2);
        int h=Policy.aligned((int)Math.round(d.height*scale),2);
        return w+" × "+h+"   ·   "+fps+" fps target\n"+estimate(w,h,fps,s.codec,s.mbps);
    }
    static String estimate(int w,int h,int fps,int codec,int mbps){
        long low=Math.round((mbps>0?mbps*1000000:Policy.bitrate(w,h,fps,codec!=1,true))*7.5e-6);
        long high=Math.round((mbps>0?mbps*1000000:Policy.bitrate(w,h,fps,codec==2,true))*7.5e-6);
        return "Video ≈ "+Math.min(low,high)+(low==high?"":"–"+Math.max(low,high))+" MB/min";
    }
    // Only suggest a change to one field. A dismissed draft can never save it.
    static int[] suggestion(Screen d,Settings s,Collection<CustomMatrix950.Entry> history){
        CustomMatrix950.Entry current=CustomMatrix950.tuple(d,s);
        int[] best=null;
        double score=Double.MAX_VALUE;
        for(CustomMatrix950.Entry e:history){
            if(!e.confirmed())continue;
            int changes=0,k=-1;
            for(int i=0;i<4;i++)if(e.field(i)!=current.field(i)){changes++;k=i;}
            if(changes!=1)continue;
            double cost=(k==2?0:k==3?1:k==0?2:3)+Math.abs(e.field(k)-current.field(k))/(1.0+Math.max(e.field(k),current.field(k)));
            if(cost<score){score=cost;best=new int[]{k,e.field(k)};}
        }
        if(best!=null)return best;
        if(s.mbps!=0)return new int[]{3,0};
        if(s.codec!=0)return new int[]{2,0};
        if(current.side>720)return new int[]{0,720};
        if(current.rate>60)return new int[]{1,60};
        return null;
    }

    static int parse(String text){
        try{int n=Integer.parseInt(text);return n>0&&n<=160?n:0;}catch(NumberFormatException e){return 0;}
    }
    static String lastGood(android.content.Context c,Screen d,Settings s){
        return prefs(c).getString("good956."+CustomMatrix950.key(d,s)+"."+s.audio,"");
    }
    static void remember(android.content.Context c,Screen d,Settings s){
        CustomMatrix950.remember(c,d,s,CustomCheck947.VERIFIED);
        prefs(c).edit().putString("good956."+CustomMatrix950.key(d,s)+"."+s.audio,CustomMatrix950.tuple(d,s).id()).apply();
    }
    static String status(CustomMatrix950.Entry e,String good){
        if(e==null)return "";
        if(e.confirmed())return e.id().equals(good)?"Recorded well":"Checked";
        return e.state==CustomCheck947.UNAVAILABLE&&CustomCheck947.fresh(System.currentTimeMillis(),e.at,120000L)?"Recently failed":"";
    }
    static CustomMatrix950.Entry alternative(CustomMatrix950.Entry current,Collection<CustomMatrix950.Entry> entries,String good){
        CustomMatrix950.Entry best=null;
        double score=Double.MAX_VALUE;
        for(CustomMatrix950.Entry e:entries){
            if(!e.confirmed()||e.bits!=current.bits||current.same(e))continue;
            double cost=e.id().equals(good)?-3:0;
            for(int i=0;i<4;i++)if(current.field(i)!=e.field(i))
                cost+=5+(i==1?2:i==0?1:0)+Math.abs(current.field(i)-e.field(i))/(1.0+Math.max(current.field(i),e.field(i)));
            if(cost<score){score=cost;best=e;}
        }
        return best;
    }
}
