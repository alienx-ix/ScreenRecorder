package com.hakunaalabs.screenrecorder.prototype;
public class PolicyTest {
 static void ck(boolean c,String m){if(!c)throw new AssertionError(m);}
 public static void main(String[] a){
  ck(Policy.snapClean(90,120,120)==60,"90 on 120Hz -> 60");
  ck(Policy.snapClean(120,120,120)==120,"120 proven");
  ck(Policy.snapClean(120,120,47)==40,"encoder47 ->40");
  ck(Policy.snapClean(90,90,90)==90,"90Hz 90");
  ck(Policy.dropOnFull(false,false),"drop non-key");
  ck(!Policy.dropOnFull(false,true),"key waits");
  ck(Policy.learnLevel(0,true,false,0)==-1,"heavy lighter");
  ck(Policy.learnLevel(0,false,true,2)==1,"good step-up");
  Policy.Pacing p=new Policy.Pacing(60);
  for(int i=0;i<700;i++)p.add(i*16667L,i*16667L+5000);
  ck(p.sustained(),"pacing sustained "+p.fps());
  Policy.Pacing q=new Policy.Pacing(60);
  for(int i=0;i<700;i++)q.add(i*33333L,i*33333L+5000);
  ck(!q.sustained(),"pacing gaps");
  System.out.println("PolicyTest PASS");
 }
}
