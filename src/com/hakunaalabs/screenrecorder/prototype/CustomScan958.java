package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;
import static com.hakunaalabs.screenrecorder.prototype.CustomCheck947.*;

/** Exact combinations reachable by one control change, plus a conservative recovery candidate. */
final class CustomScan958 {
    static List<Settings> queue(Screen d,Settings base){
        Map<String,Settings> out=new LinkedHashMap<>();
        Settings copy=new Settings(base);
        put(out,d,copy);
        int edge=Math.min(d.width,d.height);
        Settings safe=new Settings(base);
        safe.side=Math.min(720,Math.min(edge,CustomMatrix950.tuple(d,base).side));if(basicCustom(safe,d))put(out,d,safe);
        safe=new Settings(safe);safe.fps=60;
        if(basicCustom(safe,d))put(out,d,safe);
        safe=new Settings(safe);safe.codec=0;safe.mbps=0;
        if(basicCustom(safe,d))put(out,d,safe);
        for(int f:new int[]{2,0,1}){
            List<Integer> values=CustomEditor955.choices(f,edge,d.maxHz,f==0?base.side:f==1?base.fps:base.codec,true);
            if(f==0)Collections.reverse(values);
            for(int v:values){
                Settings s=new Settings(base);
                if(f==0)s.side=v;else if(f==1)s.fps=v;else s.codec=v;
                if(basicCustom(s,d))put(out,d,s);
            }
        }
        return new ArrayList<>(out.values());
    }
    // Home only verifies the selected exact tuple. One useful alternative
    // is eligible if that tuple fails; the opened picker handles its own values.
    static List<Settings> homeQueue(Screen d,Settings base){
        Map<String,Settings> out=new LinkedHashMap<>();
        put(out,d,new Settings(base));
        Settings fallback=new Settings(base);
        int edge=Math.min(d.width,d.height);
        fallback.side=Math.min(720,edge);
        fallback.fps=60;fallback.codec=0;fallback.mbps=0;
        if(basicCustom(fallback,d))put(out,d,fallback);
        return new ArrayList<>(out.values());
    }
    static void put(Map<String,Settings> out,Screen d,Settings s){
        String id=CustomMatrix950.tuple(d,s).id();
        if(!out.containsKey(id))out.put(id,s);
    }
    static int cached(CustomMatrix950.Entry e,long now){
        if(e==null)return UNCHECKED;
        if(e.confirmed()&&fresh(now,e.at,POSITIVE_MS))return e.state;
        if(e.state==UNAVAILABLE&&fresh(now,e.at,NEGATIVE_MS))return UNAVAILABLE;
        return UNCHECKED;
    }
    static boolean samePicker(String oldScope,String oldTuple,String scope,String tuple){
        return oldScope!=null&&oldTuple!=null&&oldScope.equals(scope)&&oldTuple.equals(tuple);
    }
    static boolean continuePicker(int batch,int incomplete,int settled,boolean exhausted,boolean hot){
        return batch<3&&incomplete>0&&settled>0&&exhausted&&!hot;
    }
    static long delay(int result,int retries){
        return result!=UNCHECKED||retries>=2?-1:retries==0?500:1400;
    }
}
