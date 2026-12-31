package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class Format256{
 static int checks;
 static void ck(boolean condition,String label){checks++;if(!condition)throw new AssertionError(label);}
 static class C extends Policy.Candidate{
  final boolean h265;final String key;int cached=1;int proven=-1;
  C(String name,boolean hevc,boolean rotated){this.name=name;h265=hevc;this.rotated=rotated;w=864;h=1920;nominalEdge=864;rate=120;hardware=true;key=name+"|"+hevc+"|"+rotated;}
  @Override boolean hevc(){return h265;}
 }
 public static void main(String[]args){
  // Reproduce the report's six candidates, all with compatible format variant 1.
  List<C> choices=Arrays.asList(new C("hevc",true,false),new C("hevc.cq",true,false),new C("avc",false,false),new C("hevc",true,true),new C("hevc.cq",true,true),new C("avc",false,true));
  Set<String> tried=new HashSet<>(),routes=new HashSet<>(),families=new HashSet<>();
  Boolean lastRotate=null,lastHevc=null;int basics=0;
  for(int n=0;n<6;n++){
   final Boolean lr=lastRotate,lh=lastHevc;final boolean enhanced=basics>=4;List<C> ranked=new ArrayList<>(choices);
   ranked.sort(Comparator.comparingInt(p->Policy.liveRetryRank256(p,routes,families,lr,lh,true,enhanced)));
   C selected=null;int variant=-1;
   pick:for(int phase:Policy.livePhases256(true,basics))for(C p:ranked){
    if(phase==-1&&p.proven<0)continue;
    int v=phase==-1?p.proven:phase;
    if((p.blockedMask&(1<<v))!=0||!tried.add(p.key+"|"+v))continue;
    selected=p;variant=v;break pick;
   }
   ck(selected!=null,"eligible "+n);ck(Policy.exactCustom(selected,864,120,0,0),"same exact tuple");
   ck(variant==(n<4?2:0),"format diversity after 4 basic failures "+n);
   if(n<4)ck(!families.contains(Policy.liveFamily256(selected)),"cover codec/path families before repeats");
   else ck(routes.contains(Policy.liveRoute255(selected)),"enhanced retries on the core routes, not only new components");
   System.out.println("Attempt "+(n+1)+" "+selected.key+" variant "+variant);
   routes.add(Policy.liveRoute255(selected));families.add(Policy.liveFamily256(selected));lastRotate=selected.rotated;lastHevc=selected.hevc();
   if(variant==2)basics++;
  }
  ck(tried.size()==6&&families.size()==4,"all four family/path combinations and two enhanced options");
  ck(Arrays.equals(Policy.livePhases256(false,0),new int[]{-2}),"normal path unchanged");
  for(int ms=0;ms<4000;ms++){
   ck(Policy.naturalSync256(true,false,ms)==(ms>=2200),"initial natural sync "+ms);
   ck(Policy.naturalSync256(true,true,ms)&&Policy.naturalSync256(false,false,ms),"resume and other modes unchanged");
  }
  // Explicit HEVC does not permit AVC even during variant sweep.
  ck(Policy.exactCustom(choices.get(0),864,120,2,0)&&!Policy.exactCustom(choices.get(2),864,120,2,0),"Codec lock");
  System.out.println("PASS "+checks+" exact format diversity and startup sync checks");
 }
}
