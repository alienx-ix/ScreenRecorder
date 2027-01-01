package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
class AnchorNal268Test {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  int cases=0;
  for(int type:new int[]{19,20})for(int prefix:new int[]{0x80,0xc0,0x40})for(int next=0;next<256;next++){
   byte[] a={(byte)(type<<1),1,(byte)prefix,(byte)next,0,0,3,1,2,0x11};byte[] original=a.clone();
   byte[] safe=AnchorNal268.hevcIdr(a,0,a.length);
   check(Arrays.equals(a,original));check((safe[2]&64)==0);
   check(Arrays.equals(safe,AnchorNal268.hevcIdr(safe,0,safe.length)));cases++;
  }
  // Changing first RBSP 0x40 to 0x00 can introduce an emulation pattern.
  byte[] result=AnchorNal268.hevcIdr(new byte[]{38,1,64,0,1,9},0,6);
  check(Arrays.equals(result,new byte[]{38,1,0,0,3,1,9}));
  try{AnchorNal268.hevcIdr(new byte[]{38,1,64,0,0,3},0,6);throw new AssertionError();}catch(java.io.IOException expected){}
  System.out.println("PASS "+(cases+2)+" copied HEVC IDR flag/escaping cases; source packet untouched");
 }
}
