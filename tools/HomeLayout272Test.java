package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class HomeLayout272Test{
 public static void main(String[] args){
  Random r=new Random(272);int cases=0;
  for(int i=0;i<100000;i++){
   int n=1+r.nextInt(15),spare=r.nextInt(2000),cap[]=new int[n],weights[]=new int[n],sum=0;
   for(int j=0;j<n;j++){cap[j]=r.nextInt(300);weights[j]=1+r.nextInt(10);sum+=cap[j];}
   int[] allocated=HomeLayout272.distribute(spare,cap,weights);int used=0;
   for(int j=0;j<n;j++){if(allocated[j]<0||allocated[j]>cap[j])throw new AssertionError("cap");used+=allocated[j];}
   if(used!=Math.min(sum,spare))throw new AssertionError("gap");
   cases++;
  }
  for(int room=0;room<2400;room++){int sum=0;for(int j=0;j<5;j++)sum+=HomeLayout272.remainingPart(room,j,5);if(sum!=room)throw new AssertionError("distributed remainder");}
  if(HomeLayout272.MAX_RECORD_DP!=176)throw new AssertionError("medium cap");
  if(HomeLayout272.footerHeight(850)-HomeLayout272.footerBottom(850)!=56||
     HomeLayout272.footerBottom(850)!=34||HomeLayout272.footerBottom(650)!=12)throw new AssertionError("footer");
  for(int width=240;width<1000;width++)for(float font:new float[]{1,1.2f,1.5f,2}){int w=HomeLayout272.footerWidth(width,font);if(w>width-40||w<48)throw new AssertionError("footer fit");}
  System.out.println("PASS "+cases+" measured-height allocation cases; no unassigned room before control caps, raised footer");
 }
}
