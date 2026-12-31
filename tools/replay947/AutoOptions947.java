package com.hakunaalabs.screenrecorder.prototype;
import android.content.*;
import java.lang.reflect.Proxy;
import java.util.*;
public class AutoOptions947{
 static final Map<String,Object> data=new HashMap<>();static int n,probes;
 static void test(boolean pass,String why){n++;if(!pass)throw new AssertionError(why);}
 static Context context(){
  Context c=new Context();
  c.store=(SharedPreferences)Proxy.newProxyInstance(AutoOptions947.class.getClassLoader(),new Class[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,m,a)->{
   String s=m.getName();if(s.equals("contains"))return data.containsKey(a[0]);if(s.equals("getAll"))return new HashMap<>(data);
   if(s.startsWith("get"))return data.getOrDefault(a[0].toString(),a[1]);if(s.startsWith("put"))data.put(a[0].toString(),a[1]);if(s.equals("remove"))data.remove(a[0].toString());if(s.equals("commit"))return true;return proxy;});
  return c;
 }
 static CustomCheck947.Budget budget(){return new CustomCheck947.Budget(60000,10);}
 public static void main(String[] args){
  Context c=context();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  Profiles.Settings s=new Profiles.Settings(c);s.mode=Profiles.CUSTOM;s.side=720;s.fps=120;s.codec=0;s.mbps=0;
  CustomCheck947.Probe exact=(p,w,v)->{
    probes++;test(p.edge()==720&&p.rate==120,"actual exact tuple");
    return p.rotated?CustomCheck947.PASS:CustomCheck947.REJECT;
  };
  test(CustomCheck947.check(c,d,s,budget(),()->false,exact)==CustomCheck947.SETUP,"fallback setup automatically checked");
  int calls=probes;
  test(CustomCheck947.check(c,d,s,budget(),()->false,exact)==CustomCheck947.SETUP&&probes==calls,"reopen no repeated configure");
  Profiles.Plan pl=Profiles.list(c,s,d,false);
  Profiles.Choice cached=pl.candidates.stream().filter(q->q.rotated&&q.setupVariant947>=0).findFirst().orElseThrow(AssertionError::new);
  test(cached.preferred<0&&cached.configured<0,"setup cache not falsely actual recording verified");
  test(cached.variant(0)==cached.setupVariant947,"remember exact option");
  cached.configured(c,d,cached.setupVariant947);
  test(CustomCheck947.check(c,d,s,budget(),()->false,exact)==CustomCheck947.VERIFIED&&probes==calls,"actual verified cache bypasses probe");
  // A different rate or geometry is a distinct check.
  Profiles.Settings other=new Profiles.Settings(s);other.fps=60;
  test(CustomCheck947.check(c,d,other,new CustomCheck947.Budget(1000,0),()->false,(p,w,v)->{throw new AssertionError();})==CustomCheck947.UNCHECKED,"different FPS not cached");
  test(CustomCheck947.check(c,d,s,budget(),()->true,(p,w,v)->{throw new AssertionError();})==CustomCheck947.UNCHECKED,"dismissal cancels");
  Profiles.Settings unsupported=new Profiles.Settings(s);unsupported.side=1440;
  test(CustomCheck947.check(c,d,unsupported,budget(),()->false,(p,w,v)->{throw new AssertionError();})==CustomCheck947.UNAVAILABLE,"outside display not probed");
  data.clear();Profiles.Settings nativeS=new Profiles.Settings(s);nativeS.side=0;
  int fail=CustomCheck947.check(c,d,nativeS,budget(),()->false,(p,w,v)->CustomCheck947.REJECT);
  test(fail!=CustomCheck947.SETUP&&fail!=CustomCheck947.VERIFIED,"rejected or unresolved native never selectable");
  data.clear();
  int temp=CustomCheck947.check(c,d,s,budget(),()->false,(p,w,v)->CustomCheck947.RETRY);
  test(temp==CustomCheck947.UNCHECKED,"temporary resource issue not permanent unsupported");
  test(CustomCheck947.check(c,d,s,budget(),()->false,(p,w,v)->CustomCheck947.PASS)==CustomCheck947.SETUP,"next available check succeeds");
  // Later actual setup failure revokes exact cached proof and requires new verification.
  Profiles.Choice checked=Profiles.list(c,s,d,false).candidates.stream().filter(q->q.setupVariant947>=0).findFirst().orElseThrow(AssertionError::new);
  String k=checked.memoryKey(d)+".setup947";test(data.containsKey(k+".variant"),"cache saved");
  checked.fail(c,d,checked.setupVariant947,new java.io.IOException("test failure"));
  test(!data.containsKey(k+".variant"),"actual failure invalidates exact setup proof");
  // The service supports compatible/basic variants even on listed routes.
  data.clear();Profiles.Settings retryS=new Profiles.Settings(s);retryS.side=480;retryS.codec=1;
  Profiles.Plan retryPlan=Profiles.list(c,retryS,d,false);
  test(!retryPlan.candidates.isEmpty(),"listed exact tuple exists");
  Profiles.Choice first=retryPlan.candidates.get(0);int firstVariant=first.variant(0);
  test(CustomCheck947.check(c,d,retryS,budget(),()->false,(p,w,v)->p.name.equals(first.name)&&p.rotated==first.rotated&&v!=firstVariant?CustomCheck947.PASS:CustomCheck947.REJECT)==CustomCheck947.SETUP,
       "preferred variant rejection must not hide compatible exact setup");
  data.clear();int limited=CustomCheck947.check(c,d,retryS,new CustomCheck947.Budget(60000,1),()->false,(p,w,v)->CustomCheck947.REJECT);
  test(limited==CustomCheck947.UNCHECKED,"partial variant rejection is unconfirmed, not unsupported");
  test(!data.containsKey(CustomCheck947.resultKey(d,retryS)+".rejectedAt"),"partial rejection not negatively cached");
  data.clear();
  android.media.MediaCodecInfo.dual957=true;
  Set<String> seen=new HashSet<>();
  CustomCheck947.Probe reject=(p,w,v)->{
    String id=p.memoryKey(w)+"."+v;
    test(seen.add(id),"must advance beyond earlier rejections");
    return CustomCheck947.REJECT;
  };
  int possible=Profiles.list(c,s,d,false).candidates.size()*3;
  test(possible>6,"fixture includes more than six exact attempts");
  int one=CustomCheck947.check(c,d,s,budget(),()->false,reject);
  test(one==CustomCheck947.UNCHECKED&&seen.size()==6,"first batch has six only");
  int next=CustomCheck947.check(c,d,s,budget(),()->false,(p,w,v)->{
     test(!seen.contains(p.memoryKey(w)+"."+v),"retry must reach seventh option");
     return CustomCheck947.PASS;
  });
  test(next==CustomCheck947.SETUP,"late compatible option accepted");
  data.clear();seen.clear();
  int outcome=CustomCheck947.UNCHECKED;
  for(int x=0;x<10&&outcome==CustomCheck947.UNCHECKED;x++)
     outcome=CustomCheck947.check(c,d,s,budget(),()->false,reject);
  test(outcome==CustomCheck947.UNAVAILABLE&&seen.size()==possible,"whole plan checked");
  data.clear();
  final boolean[] cancelled={false};
  test(CustomCheck947.check(c,d,s,budget(),()->cancelled[0],(p,w,v)->{
     cancelled[0]=true;return CustomCheck947.PASS;
  })==CustomCheck947.UNCHECKED,"cancelled driver return ignored");
  test(!data.containsKey(CustomCheck947.resultKey(d,s)+".rejectedAt"),"cancel never rejects tuple");
  for(int codec=0;codec<=2;codec++){
   data.clear();data.put("mode935",3);data.put("side",720);data.put("fps",120);
   data.put("codec",codec);data.put("mbps",2);data.put("manual.mbps",2);
   Profiles.Settings migrated=new Profiles.Settings(c);
   test(migrated.mode==3&&migrated.mbps==0,"migrated manual to automatic");
   Profiles.Settings legacy=new Profiles.Settings(migrated);legacy.mbps=2;
   CustomMatrix950.remember(c,d,legacy,CustomCheck947.UNAVAILABLE);
   data.put(CustomCheck947.resultKey(d,legacy)+".rejectedAt",System.currentTimeMillis());
   test(CustomScan958.cached(CustomMatrix950.read(c,d,migrated).get(CustomMatrix950.tuple(d,migrated).id()),System.currentTimeMillis())==CustomCheck947.UNCHECKED,"2 Mbps rejection isolated");
   Profiles.Plan plan=Profiles.list(c,migrated,d,false);
   test(!plan.candidates.isEmpty(),"720p 120 automatic plan");
   for(Profiles.Choice option:plan.candidates){
    test(!option.fixed&&option.bits>2000000&&option.bits<=option.maxBits&&option.bits>=option.minBits,"adaptive encoder range");
    test(option.edge()==720&&option.rate==120&&(codec==0||option.hevc()==(codec==2)),"locked selection");
   }
   test(CustomCheck947.check(c,d,migrated,budget(),()->false,(p,w,v)->CustomCheck947.PASS)==CustomCheck947.SETUP,"auto can pass after manual rejection");
  }
  data.clear();
  for(int heat=-1;heat<=6;heat++)for(boolean ok:new boolean[]{false,true})for(boolean bench:new boolean[]{false,true})
   test(Policy.startAllowed227(heat,ok,bench)==(heat<3||(heat==3&&ok&&!bench)),"start gate");
  for(int mode=0;mode<4;mode++){
   Profiles.Settings saved=new Profiles.Settings(c);saved.mode=mode;saved.codec=2;saved.side=1080;saved.fps=120;saved.audio=3;saved.load=2;
   Profiles.Settings light=Profiles.lightCopy227(saved,d);
   test(light.mode==Profiles.CUSTOM&&light.fps==60&&light.side==480&&light.codec==0&&light.audio==3&&light.mbps==0,"temporary profile");
   Profiles.Plan hotPlan=Profiles.list(c,light,d,false);
   for(Profiles.Choice q:hotPlan.candidates)if(Policy.lightRoute227(q))for(int z=0;z<3;z++)test(q.format(120,z).getFloat("max-fps-to-encoder")==60,"Level 3 input cap");
   test(hotPlan.candidates.stream().anyMatch(p->Policy.lightRoute227(p)),"direct route");
   Profiles.Settings critical=Profiles.lightCopy232(saved,d,true);
   test(critical.fps==30&&critical.criticalOnce&&critical.side==480&&critical.audio==3&&critical.codec==0,"critical-only session");
   Profiles.Plan criticalPlan=Profiles.list(c,critical,d,false);
   test(criticalPlan.candidates.stream().anyMatch(p->Policy.lightRoute232(p,true)),"critical direct route");
   for(Profiles.Choice q:criticalPlan.candidates){
    test(!q.rotated&&q.hardware&&q.rate==30&&q.edge()==480,"critical direct only");
    for(int variant=0;variant<=2;variant++){
     android.media.MediaFormat f=q.format(120,variant);
     test(f.getInteger("frame-rate")==30&&f.getFloat("max-fps-to-encoder")==30,"surface cap on all options");
    }
   }
   critical.criticalOnce=false;
   test(Profiles.list(c,critical,d,false).candidates.isEmpty(),"no unauthorised 30 FPS");
   test(saved.mode==mode&&saved.codec==2&&saved.side==1080&&saved.fps==120&&saved.audio==3,"original unchanged");
  }
  Policy.Candidate route=new Policy.Candidate();route.w=480;route.h=1066;route.rate=60;route.hardware=true;
  test(Policy.lightRoute227(route),"direct");route.rotated=true;test(!Policy.lightRoute227(route),"gpu");
  route.rotated=false;route.hardware=false;test(!Policy.lightRoute227(route),"software");
  route.hardware=true;route.rate=120;test(!Policy.lightRoute227(route),"high fps");
  route.rate=60;route.probe=true;test(!Policy.lightRoute227(route),"unverified");
  System.out.println("PASS thermal policy and session copy");
  System.out.println("PASS "+n+" production automatic setup picker/cache/cancellation and exact tuple checks");
 }
}
