package com.hakunaalabs.screenrecorder.studio;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class Idle246 {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static long read(RandomAccessFile r,long at)throws Exception{r.seek(at);return r.readLong();}
 static void repair(RandomAccessFile r,Fragments f,long expected)throws Exception{
  int n=Fragments.repair(r.getChannel(),r.getChannel(),246);
  check(n==1);check(read(r,112)==expected);
  r.seek(f.index.start+88);check(Integer.toUnsignedLong(r.readInt())==(expected+5)/10);
  check(Fragments.repair(r.getChannel(),r.getChannel(),246)==n&&read(r,112)==expected);
 }
 public static void main(String[] args)throws Exception{
  check(!Policy.resumeExpired(3600000,0)&&!Policy.resumeExpired(15000,1));
  check(Policy.resumeExpired(8000,3)&&!Policy.resumeExpired(7999,3));
  check(Policy.syncExpired(true,15000)&&!Policy.syncExpired(false,600000));
  Policy.Timeline tl=new Policy.Timeline();
  check(tl.mapOutput(100,0,100,true,true)==0);
  check(tl.mapOutput(47000000,37000000,47000000,true,true)==37000000);
  System.out.println("PASS idle resume for one simulated hour, bad-output guard, initial timeout, paused time excluded");
  byte[] packet=Files.readAllBytes(Paths.get("single.h264"));
  Fragments.Config c=new Fragments.Config();c.fps=120;c.video=Fragments.config(false,packet);c.w=320;c.h=180;
  for(String mode:new String[]{"crash","torn","wrong session","long","long crash","pause","no evidence"}){
   File dest=new File(mode+".mp4");
   try(RandomAccessFile r=new RandomAccessFile(dest,"rw")){
    r.setLength(0);Fragments f=new Fragments(r.getChannel(),c,246);
    f.sample(false,true,0,ByteBuffer.wrap(packet),0);f.idle(120);
    check(f.sequence==1);long pos=r.getFilePointer();
    if(mode.equals("long")){f.finish(4800000000L);repair(r,f,4800000000L);}
    else if(mode.equals("no evidence"))repair(r,f,8333);
    else {
     check(!f.checkpoint(500000));
     check(f.checkpoint(55000000));check(!f.checkpoint(55000000));
     check(!f.checkpoint(55999999));
     check(f.checkpoint(57500000));check(r.getFilePointer()==pos);
     long end=57500000;
     if(mode.equals("torn")){r.seek(f.index.start-Fragments.INDEX+72+20);r.writeInt(-1);end=55000000;}
     if(mode.equals("wrong session")){
      try{Fragments.repair(r.getChannel(),r.getChannel(),247);throw new AssertionError();}catch(IOException ok){}
     }
     if(mode.equals("long crash")){end=4800000000L;check(f.checkpoint(end));}
     if(mode.equals("pause"))for(int i=0;i<1000;i++)check(!f.checkpoint(end));
     repair(r,f,end);
    }
    System.out.println("PASS "+mode+" recovered us "+read(r,112));
   }
  }
 }
}
