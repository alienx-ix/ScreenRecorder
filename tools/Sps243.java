package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class Sps243 {
 static int checks;
 static void eq(int a,int b){checks++;if(a!=b)throw new AssertionError("expected "+b+" got "+a);}
 static final class Bits {
  ByteArrayOutputStream o=new ByteArrayOutputStream();int v,n;
  void bits(long x,int size){for(int i=size-1;i>=0;i--){v=v*2+(int)((x>>>i)&1);if(++n==8){o.write(v);v=n=0;}}}
  void ue(int value){int x=value+1,n=32-Integer.numberOfLeadingZeros(x);bits(0,n-1);bits(x,n);}
  byte[] nal(int... header){
   bits(1,1);while(n!=0)bits(0,1);
   ByteArrayOutputStream r=new ByteArrayOutputStream();for(int h:header)r.write(h);
   int zeros=0;for(byte a:o.toByteArray()){int b=a&255;if(zeros>=2&&b<4){r.write(3);zeros=0;}r.write(b);zeros=b==0?zeros+1:0;}return r.toByteArray();
  }
 }
 static byte[] avc(int profile,int flags,int order,boolean vui,boolean restriction,boolean hrd){
  Bits b=new Bits();b.bits(profile,8);b.bits(flags,8);b.bits(40,8);b.ue(0);
  if(profile==100){b.ue(1);b.ue(0);b.ue(0);b.bits(0,2);}
  b.ue(0);b.ue(0);b.ue(0);b.ue(4);b.bits(0,1);b.ue(19);b.ue(11);
  b.bits(1,1);b.bits(1,1);b.bits(0,1);b.bits(vui?1:0,1);
  if(vui){
   b.bits(1,1);b.bits(255,8);b.bits(1,16);b.bits(1,16);b.bits(0,1);
   b.bits(1,1);b.bits(5,3);b.bits(0,1);b.bits(1,1);b.bits(0x010101,24);
   b.bits(0,1);b.bits(1,1);b.bits(1,32);b.bits(120,32);b.bits(1,1);
   b.bits(hrd?1:0,1);
   if(hrd){b.ue(1);b.bits(0,8);for(int i=0;i<2;i++){b.ue(5);b.ue(6);b.bits(1,1);}b.bits(0,20);}
   b.bits(0,1);if(hrd)b.bits(0,1);b.bits(0,1);b.bits(restriction?1:0,1);
   if(restriction){b.bits(1,1);for(int i=0;i<4;i++)b.ue(0);b.ue(order);b.ue(8);}
  }
  return b.nal(0x67);
 }
 static byte[] hevc(int layers,boolean all,int order){
  Bits b=new Bits();b.bits(0,4);b.bits(layers,3);b.bits(1,1);
  b.bits(0,56);b.bits(0,40);
  for(int i=0;i<layers;i++)b.bits(i%2==0?3:0,2);
  if(layers>0)b.bits(0,(8-layers)*2);
  for(int i=0;i<layers;i++)if(i%2==0){b.bits(0,48);b.bits(0,40);b.bits(0,8);}
  b.ue(0);b.ue(1);b.ue(320);b.ue(180);b.bits(0,1);b.ue(0);b.ue(0);b.ue(4);b.bits(all?1:0,1);
  for(int i=all?0:layers;i<=layers;i++){b.ue(8);b.ue(i==layers?order:0);b.ue(0);}
  return b.nal(0x42,1);
 }
 static byte[] cc(boolean hevc,byte[]... sps)throws Exception{
  ByteArrayOutputStream raw=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(raw);
  if(hevc){byte[] h=new byte[23];h[0]=1;h[21]=3;h[22]=1;d.write(h);d.writeByte(33);d.writeShort(sps.length);}
  else{d.write(new byte[]{1,100,0,40,(byte)255,(byte)(224+sps.length)});}
  for(byte[] n:sps){d.writeShort(n.length);d.write(n);}return raw.toByteArray();
 }
 public static void main(String[] args)throws Exception{
  if(args.length==2){boolean h=args[0].equals("hevc");byte[] c=Fragments.config(h,Files.readAllBytes(Paths.get(args[1])));
    System.out.println(Fragments.configReorderDepth(h,c));return;}
  eq(Fragments.configReorderDepth(false,cc(false,avc(66,0,0,true,true,false))),0);
  eq(Fragments.configReorderDepth(false,cc(false,avc(100,0,3,true,true,true))),3);
  eq(Fragments.configReorderDepth(false,cc(false,avc(100,0,0,false,false,false))),16);
  eq(Fragments.configReorderDepth(false,cc(false,avc(100,16,0,false,false,false))),0);
  eq(Fragments.configReorderDepth(false,cc(false,avc(77,0,0,true,false,true))),16);
  eq(Fragments.configReorderDepth(false,cc(false,avc(100,0,9,true,true,false))),16);
  eq(Fragments.configReorderDepth(false,cc(false,avc(66,0,0,true,true,false),avc(100,0,4,true,true,false))),4);
  eq(Fragments.configReorderDepth(false,cc(false,new byte[]{0x67, (byte)200,0,40, (byte)0x80})),16);
  eq(Fragments.configReorderDepth(false,cc(false,avc(100,0,0,true,true,false),new byte[]{0x67,(byte)200,0,40,(byte)0x80})),16);
  for(int l=0;l<=6;l++)for(boolean all:new boolean[]{false,true}){
   eq(Fragments.configReorderDepth(true,cc(true,hevc(l,all,0))),0);
   eq(Fragments.configReorderDepth(true,cc(true,hevc(l,all,4))),4);
   eq(Fragments.configReorderDepth(true,cc(true,hevc(l,all,9))),16);
  }
  for(boolean h:new boolean[]{false,true}){
   byte[] valid=h?cc(true,hevc(3,true,4)):cc(false,avc(100,0,4,true,true,true));
   for(int n=0;n<valid.length;n++)eq(Fragments.configReorderDepth(h,Arrays.copyOf(valid,n)),-1);
   Random rng=new Random(243);
   for(int k=0;k<20000;k++){
    byte[] a=k%2==0?valid.clone():new byte[rng.nextInt(128)];
    if(k%2==0)a[rng.nextInt(a.length)]^=(byte)(1<<rng.nextInt(8));else rng.nextBytes(a);
    int x=Fragments.configReorderDepth(h,a);checks++;if(x< -1||x>16)throw new AssertionError("range "+x);
   }
  }
  System.out.println("PASS "+checks+" SPS configuration, malformed and fuzz assertions");
 }
}
