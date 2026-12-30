package com.hakunaalabs.screenrecorder.prototype;
import android.content.*;
import java.lang.reflect.Proxy;
import java.util.*;
public class MaxReport945 {
 static int n;
 static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 static final Map<String,Object> data=new HashMap<>();
 static Context ctx(){
  Context c=new Context();
  c.store=(SharedPreferences)Proxy.newProxyInstance(MaxReport945.class.getClassLoader(),
   new Class[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,m,a)->{
    String s=m.getName();
    if(s.equals("contains"))return data.containsKey(a[0]);
    if(s.equals("getAll"))return new HashMap<>(data);
    if(s.startsWith("get"))return data.getOrDefault(a[0].toString(),a[1]);
    if(s.startsWith("put"))data.put(a[0].toString(),a[1]);
    if(s.equals("remove"))data.remove(a[0].toString());
    if(s.equals("commit"))return true;
    return proxy;
   });return c;
 }
 static String show(Profiles.Choice p){return p==null?"none":p.edge()+"p@"+p.rate+(p.rotated?" GPU":" Direct")+(p.probe?" (probe)":"");}
 public static void main(String[] args){
   Context c=ctx();Profiles.Screen d=new Profiles.Screen(c);
   // Recreate the report's capability geometry and envelope, not the real Qualcomm driver.
   android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
   android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=60;android.media.MediaCodecInfo.smallRate=120;
   android.media.MediaCodecInfo.measured=0;
   Profiles.Settings s=new Profiles.Settings(c);s.preset(Profiles.MAX);s.load=3;
   Profiles.Plan p=Profiles.list(c,s,d);
   check(!p.candidates.isEmpty(),"known hardware fallback");
   System.out.println("moderate active "+d.hz+" / max "+d.maxHz+": "+show(p.candidates.get(0)));
   for(int i=0;i<Math.min(3,p.candidates.size());i++)System.out.println("  plan "+i+" "+show(p.candidates.get(i)));
   if(Boolean.getBoolean("old")){check(p.candidates.get(0).rotated&&p.candidates.get(0).edge()==640,"old 640 GPU reproduced");return;}
   check(p.discovery!=null&&!p.discovery.rotated&&p.discovery.edge()>=720&&p.discovery.rate==60,"bounded HD Direct setup with useful cadence");
   check(p.candidates.get(0)==p.discovery,"probe precedes actual fallback");
   Profiles.Choice fallback=p.candidates.get(1);
   check(fallback.rotated&&fallback.edge()>=864&&fallback.rate==60,"higher-detail, lower workload listed fallback");
   check(p.diagnostics.contains("deferred by current resource load"),"correct native skip explanation");
   check(p.diagnostics.contains("not a configuration failure"),"no false claim setup rejected");
   data.put(Profiles.smartKey(d,s)+".discovery921",System.currentTimeMillis());
   Profiles.Plan cooldown=Profiles.list(c,s,d);
   check(cooldown.discovery==null&&cooldown.candidates.get(0).edge()>=864,"no immediate repeat, improved fallback");
   data.clear();s.load=2;check(Profiles.list(c,s,d).candidates.isEmpty(),"severe heat still stops setup");
   s.load=1;check(Profiles.list(c,s,d).discovery==null,"battery saver no extra probe");
   s.load=3;s.autoOptimize=false;check(Profiles.list(c,s,d).discovery==null,"opt-out respected");
   s.autoOptimize=true;data.put(d.key(s)+".pressureAt",System.currentTimeMillis());
   check(Profiles.list(c,s,d).discovery==null,"recent sustained overload blocks probe");
   System.out.println("PASS "+n+" exact Max report planner replay checks");
 }
}
