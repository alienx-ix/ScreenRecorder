package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class Reorder241 {
 static final long TOKEN=241321;
 public static void main(String[] arg)throws Exception{
  if(arg[0].equals("repair")){
   try(RandomAccessFile f=new RandomAccessFile(arg[1],"rw")){
    int n=Fragments.repair(f.getChannel(),f.getChannel(),TOKEN);
    if(n<=0||Fragments.repair(f.getChannel(),f.getChannel(),TOKEN)!=n)throw new AssertionError("repair");
   }return;
  }
  Fragments.Config c=new Fragments.Config();c.w=320;c.h=180;c.fps=Integer.parseInt(arg[1]);c.hevc=arg[0].equals("hevc");
  c.video=Fragments.config(c.hevc,Files.readAllBytes(Paths.get("input.annex")));
  if(arg[2].equals("1"))c.audio=new byte[]{0x11,(byte)0x90};
  if(arg[4].equals("hint-idle-all"))c.reorderHintUs=100000;
  long end=Long.parseLong(arg[3]);
  byte[] source=Files.readAllBytes(Paths.get("reference.mp4"));
  try(FileOutputStream file=new FileOutputStream("generated.mp4")){
   Fragments f=new Fragments(file.getChannel(),c,TOKEN);
   long n=0;
   for(String line:Files.readAllLines(Paths.get("samples.tsv"))){
    String[] p=line.split("\t");int pos=Integer.parseInt(p[0]),size=Integer.parseInt(p[1]);long pts=Long.parseLong(p[2]);
    long now=Long.parseLong(p[5])+2000;
    if(arg[4].equals("idle")&&n%7==0||arg[4].endsWith("idle-all"))f.idle(now+115);
    f.sample(p[4].equals("1"),p[3].equals("1"),pts,ByteBuffer.wrap(source,pos,size),now);n++;
   }
   f.finish(end);System.out.println("signed offsets "+f.negativeVideoOffsets);
  }
 }
}
