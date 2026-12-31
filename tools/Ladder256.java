package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class Ladder256 {
 static int checks;
 static void ck(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
 public static void main(String[]args){
  List<int[]> list=Policy.compatibleTargets256(864,120,120);
  ck(Arrays.equals(list.get(0),new int[]{864,90}),"same resolution 90 first");
  ck(Arrays.equals(list.get(1),new int[]{864,60}),"same resolution 60 second");
  ck(Arrays.equals(list.get(2),new int[]{720,120}),"then detail");
  for(int side:new int[]{360,480,540,640,720,864,960,1080,1440,1800})for(int hz:new int[]{60,90,120,144,165,240})for(int fps:new int[]{60,90,120,144,165,240}){
   List<int[]> tuples=Policy.compatibleTargets256(side,fps,hz);Set<String> seen=new HashSet<>();int prior=side;
   ck(tuples.size()<=8,"bounded ladder");
   for(int[] t:tuples){ck(t[0]<=prior&&t[0]>0&&t[1]<=Math.min(fps,hz)&&t[1]>=60,"no resolution/rate upgrade");ck(t[0]<side||t[1]<Math.min(fps,hz),"strictly lesser");ck(seen.add(t[0]+":"+t[1]),"no duplicate");prior=t[0];}
  }
  Policy.StartRetry255 a=new Policy.StartRetry255();
  ck(a.limitAttempts==6&&a.limitMs==26000,"exact default budget");
  a.allowCompatibility();a.startClock(100);
  ck(a.limitAttempts==8&&a.limitMs==32000,"one time approved budget");
  for(int i=0;i<8;i++)ck(a.begin(100+i),"budget");
  ck(!a.available(120),"bounded");
  System.out.println("PASS "+checks+" compatible ladder, exact default, no upgrade and bounded approval checks");
 }
}
