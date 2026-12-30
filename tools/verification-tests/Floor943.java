package com.hakunaalabs.screenrecorder.prototype;
public class Floor943 {
 static int n;
 static void test(boolean b){if(!b)throw new AssertionError(n);n++;}
 public static void main(String[] args){
  for(int hz=24;hz<=240;hz++)for(int load=0;load<=3;load++)
   for(int learned:new int[]{0,24,30,40,45,50,60,90,120})for(boolean quality:new boolean[]{true,false}){
    int target=Policy.ceiling943(hz,load,quality,learned);
    int[] rates=Policy.captureRates943(hz,target);
    if(hz<60||load==2){test(target==0&&rates.length==0);continue;}
    test(target>=60&&target<=hz);
    if(quality||load==1)test(target==60);
    test(rates.length>0&&rates[rates.length-1]==60);
    for(int r:rates)test(r>=60&&r<=target);
   }
  for(int fps:new int[]{60,90,120,144,165,240}){
   Policy.LiveRate p=new Policy.LiveRate(fps,fps);
   for(long t=1;t<90000;t+=300)test(p.update(t,3)>=60);
   test(p.min==60);
  }
  for(int v:new int[]{1,24,30,40,45,50,59})test(Policy.migrateRate943(v)==60);
  test(Policy.migrateRate943(0)==0&&Policy.migrateRate943(120)==120);
  test(Policy.belowFloor943(30)&&!Policy.belowFloor943(59.94)&&!Policy.belowFloor943(0));
  test(Policy.resource943(2,false,false)==3&&Policy.resource943(1,true,false)==1);
  System.out.println("PASS "+n+" minimum FPS, load, migration, codec and runtime pacing assertions");
 }
}
