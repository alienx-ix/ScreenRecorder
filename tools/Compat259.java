package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class Compat259 {
 static int n;
 static void ck(boolean yes,String why){n++;if(!yes)throw new AssertionError(why);}
 public static void main(String[]args){
  for(int size=360;size<=2160;size+=40) for(int hz:new int[]{60,72,80,90,96,100,120,144,165,180,200,240})for(int fps:new int[]{30,60,72,80,90,96,100,120,144,165,180,200,240}){
   List<int[]> plan=Policy.compatibleStart259(size,fps,hz);
   if(fps>hz||fps<60){ck(plan.isEmpty(),"invalid exact rejected");continue;}
   ck(Arrays.equals(plan.get(0),new int[]{size,fps}),"exact first");
   ck(Arrays.equals(plan.get(plan.size()-1),new int[]{Math.min(size,480),60}),"always reserve floor for globally supported configuration");
   ck(plan.size()<=10,"bounded schedule");
   Policy.StartRetry255 budget=new Policy.StartRetry255();budget.allowCompatibility();budget.startClock(100);
   for(int count=0;count<7;count++)ck(budget.begin(100+count),"reserve budget");
   ck(!Policy.reserveCompatible259(budget,0,plan.size(),120),"exact first not bypassed");
   if(plan.size()>1)ck(Policy.reserveCompatible259(budget,1,plan.size(),120),"reserve floor live attempt");
   ck(!Policy.reserveCompatible259(budget,plan.size(),plan.size(),120),"already at floor");
   Policy.StartRetry255 timed=new Policy.StartRetry255();timed.allowCompatibility();timed.startClock(100);
   if(plan.size()>1){
    ck(!Policy.reserveCompatible259(timed,1,plan.size(),1000),"no premature time reserve");
    ck(Policy.reserveCompatible259(timed,1,plan.size(),27000),"time reserve");
   }
   Set<String> seen=new HashSet<>();int lastSize=size;
   for(int[] t:plan){ck(t[0]>0&&t[0]<=lastSize&&t[1]>=60&&t[1]<=fps,"no upgrade");ck(seen.add(t[0]+":"+t[1]),"no repeats");lastSize=t[0];}
   if(fps>60&&size>=480)ck(plan.get(1)[0]==size&&plan.get(1)[1]<fps,"reduce fps first");
  }
  Policy.Candidate direct=new Policy.Candidate(),gpu=new Policy.Candidate();direct.hardware=gpu.hardware=true;
  direct.probe=true;gpu.rotated=true;direct.rate=gpu.rate=60;
  ck(Policy.compatibleEvidence259(gpu)<Policy.compatibleEvidence259(direct),"advertised 864p60 beats speculative direct profile");
  direct.configured=1;
  ck(Policy.compatibleEvidence259(direct)<Policy.compatibleEvidence259(gpu),"configured exact route before advertised");
  direct.configured=-1;direct.liveMeasured=59;
  ck(Policy.compatibleEvidence259(direct)<Policy.compatibleEvidence259(gpu),"real evidence before advertised");
  System.out.println("PASS "+n+" exact-first ladder and hardware evidence checks");
 }
}
