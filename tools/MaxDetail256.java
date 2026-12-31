package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class MaxDetail256{
 static int checks;
 static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static Policy.Candidate p(int edge,int fps,boolean gpu){Policy.Candidate c=new Policy.Candidate();c.w=edge;c.h=Math.round(edge*2400f/1080);c.nominalEdge=edge;c.rate=fps;c.hardware=true;c.level=2;c.rotated=gpu;c.name="test";return c;}
 public static void main(String[]a){
  Policy.Candidate direct=p(720,120,false),gpu=p(864,60,true),high=p(864,120,true);
  ck(Policy.maxDetailFallback256(Arrays.asList(direct,gpu),direct,120,0,false)==gpu,"864/60 before 720/120 in native-first");
  ck(Policy.maxDetailFallback256(Arrays.asList(direct,high),direct,120,0,false)==direct,"no workload increase");
  for(int load=1;load<=3;load++)ck(Policy.maxDetailFallback256(Arrays.asList(direct,gpu),direct,120,load,false)==direct,"load guard");
  ck(Policy.maxDetailFallback256(Arrays.asList(direct,gpu),direct,120,0,true)==direct,"pressure hold");
  for(int mask=1;mask<128;mask++){
   Policy.Candidate q=p(864,60,true);
   if((mask&1)!=0)q.probe=true;
   if((mask&2)!=0)q.liveFactor=.6;
   if((mask&4)!=0)q.liveStability=.7;
   if((mask&8)!=0)q.blockedMask=1;
   if((mask&16)!=0)q.benchImpact=true;
   if((mask&32)!=0)q.liveMeasured=40;
   if((mask&64)!=0)q.qualityRatio=.7;
   ck(Policy.maxDetailFallback256(Arrays.asList(direct,q),direct,120,0,false)==direct,"reject risky "+mask);
  }
  Policy.Candidate small=p(640,120,false),higher=p(960,60,true);
  ck(Policy.maxDetailFallback256(Arrays.asList(small,gpu,higher),small,120,0,false)==gpu,"864 bounded workload vs 640, 960 too heavy");
  System.out.println("PASS "+checks+" Native-first detail, workload, low-motion and thermal guards");
 }
}
