package com.hakunaalabs.screenrecorder.prototype;
import android.content.*;
import java.lang.reflect.Proxy;
import java.util.*;
public class Replay944 {
 static int n;
 static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 static final Map<String,Object> data=new HashMap<>();
 static Context ctx(){
  Context c=new Context();
  c.store=(SharedPreferences)Proxy.newProxyInstance(Replay944.class.getClassLoader(),
   new Class[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,m,a)->{
    String s=m.getName();
    if(s.equals("contains"))return data.containsKey(a[0]);
    if(s.equals("getAll"))return new HashMap<>(data);
    if(s.startsWith("get"))return data.getOrDefault(a[0].toString(),a[1]);
    if(s.startsWith("put"))data.put(a[0].toString(),a[1]);
    if(s.equals("remove"))data.remove(a[0].toString());
    if(s.equals("commit"))return true;
    return proxy;
   });
  return c;
 }
 static Profiles.Choice at(Profiles.Plan p,int edge,int rate){
  for(Profiles.Choice q:p.all)if(!q.rotated&&q.edge()==edge&&q.rate==rate)return q;
  throw new AssertionError("missing "+edge+" @ "+rate);
 }
 static void observe(Context c,Profiles.Screen d,Profiles.Settings s,Profiles.Choice p,double motion,double full,double stability){
  p.configured(c,d,1);Profiles.rememberSmoothMotion(c,d,s,p,motion,stability);
  Profiles.rememberDetail931(c,d,s,p,motion,full,stability,true);
 }
 static String show(Profiles.Choice p){return p==null?"none":p.edge()+"p@"+p.rate;}
 public static void main(String[] args){
  Context c=ctx();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=90;
  android.media.MediaCodecInfo.smallRate=d.maxHz;android.media.MediaCodecInfo.portraitLimit=2400;
  android.media.MediaCodecInfo.measured=0;
  Profiles.Settings s=new Profiles.Settings(c);s.preset(Profiles.AUTO);
  Profiles.Plan fresh=Profiles.list(c,s,d);
  check(!fresh.candidates.isEmpty(),"fresh supported profile");
  check(fresh.diagnostics.contains("Auto unified plan"),"live planner uses unified entry");
  int rate=d.maxHz;
  Profiles.Choice low=at(fresh,480,rate);
  observe(c,d,s,low,rate*.99,rate*.98,.99);
  Profiles.Plan learned=Profiles.list(c,s,d);
  check(learned.detailTrial!=null&&learned.detailTrial.edge()==540,"fresh real evidence progresses within next eligible session");
  check(learned.candidates.get(0)==learned.detailTrial&&learned.candidates.contains(at(learned,480,rate)),"fallback retained");
  Profiles.markDetailTrial931(c,d,s,learned.detailTrial);
  Profiles.rememberDetail931(c,d,s,learned.detailTrial,0,0,0,false);
  Profiles.Plan cooled=Profiles.list(c,s,d);
  check(cooled.detailTrial==null&&cooled.diagnostics.contains("cooled down"),"cooldown visible");
  data.put(Profiles.autoTrialSession934(d,s),System.currentTimeMillis()-240000L);
  Profiles.Plan failed=Profiles.list(c,s,d);
  check(failed.detailTrial==null&&failed.candidates.get(0).edge()==480,"failed intermediate not bypassed");
  data.clear();data.put("manual.fps",30);data.put("smooth.limit919",30);
  check(Profiles.legacyRateNotice944(c),"old explicit rate notice");
  data.clear();s=new Profiles.Settings(c);s.preset(Profiles.AUTO);
  Profiles.Plan init=Profiles.list(c,s,d);
  Profiles.Choice mid=at(init,640,rate);
  Profiles.Settings locked=new Profiles.Settings(s);locked.route=Policy.DIRECT_640;locked.smoothLimit=rate;
  observe(c,d,locked,mid,rate*.883333,rate*.8475,.92);
  observe(c,d,s,at(init,480,rate),rate*.9575,rate*.9258,1);
  Profiles.Plan migrated=Profiles.list(c,s,d);
  check(migrated.candidates.get(0).edge()==640,"cross-route evidence used in actual live selector");
  check(migrated.diagnostics.contains("measured cadence and detail"),"measured reason");
  s.load=3;Profiles.Plan pressure=Profiles.list(c,s,d);
  check(pressure.detailTrial==null&&pressure.diagnostics.contains("Resource pressure"),"pressure suppresses exploration");
  s.load=0;s.autoOptimize=false;Profiles.Plan off=Profiles.list(c,s,d);
  check(off.detailTrial==null,"off respected");
  System.out.println("PASS "+n+" actual Profiles.list replay checks, "+d.maxHz+"Hz; initial "+show(fresh.candidates.get(0))+", next "+show(learned.detailTrial)+", migrated "+show(migrated.candidates.get(0)));
 }
}
