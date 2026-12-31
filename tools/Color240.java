package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class Color240 {
 static final long TOKEN=240321;
 static void check(boolean x){if(!x)throw new AssertionError();}
 public static void main(String[] arg)throws Exception{
  if(arg[0].equals("repair")){
   try(RandomAccessFile f=new RandomAccessFile(arg[1],"rw")){
    int count=Fragments.repair(f.getChannel(),f.getChannel(),TOKEN);
    check(count>0);long n=f.length();
    check(Fragments.repair(f.getChannel(),f.getChannel(),TOKEN)==count&&n==f.length());
   }
   return;
  }
  if(arg[0].equals("map")){
   Fragments.Config c=new Fragments.Config();
   int[][] known={{1,3,2,1,1,1,2},{2,3,1,5,1,6,1},{4,1,2,6,8,6,2},{6,6,1,9,16,9,1},{6,7,2,9,18,9,2},{99,99,99,0,0,0,0}};
   for(int[] a:known){
    Fragments.color(c,a[0],a[1],a[2]);
    check(c.primaries==a[3]&&c.transfer==a[4]&&c.matrix==a[5]&&c.range==a[6]);
   }
   System.out.println("PASS known, unknown and reset color metadata mapping");
   return;
  }
  Fragments.Config c=new Fragments.Config();c.w=320;c.h=180;c.fps=60;c.hevc=arg[0].equals("hevc");
  c.video=Fragments.config(c.hevc,Files.readAllBytes(Paths.get("input.annex")));
  if(arg[1].equals("1"))c.audio=new byte[]{0x11,(byte)0x90};
  boolean color=arg[2].equals("1");
  Fragments.color(c,color?1:99,color?3:99,color?2:99);
  byte[] source=Files.readAllBytes(Paths.get("reference.mp4"));
  try(FileOutputStream file=new FileOutputStream("generated.mp4")){
   Fragments f=new Fragments(file.getChannel(),c,TOKEN);
   long n=0;
   for(String line:Files.readAllLines(Paths.get("samples.tsv"))){
    String[] p=line.split("\t");int pos=Integer.parseInt(p[0]),size=Integer.parseInt(p[1]);long pts=Long.parseLong(p[2]);
    f.sample(p[4].equals("1"),p[3].equals("1"),pts,ByteBuffer.wrap(source,pos,size),Long.parseLong(p[5])+1000);n++;
   }
   f.finish(3000000);check(n>=180);
  }
 }
}
