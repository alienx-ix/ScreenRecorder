package com.hakunaalabs.screenrecorder.prototype;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.nio.channels.*;
class Checks235 {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static Policy.Candidate profile(){
   Policy.Candidate p=new Policy.Candidate();
   p.w=1600;p.h=720;p.hardware=true;p.configured=1;p.bits=18000000;p.rate=120;
   p.benchKnown=p.actualTail944=p.liveLong931=true;
   p.benchRetention=.96;p.benchJank=.03;p.benchFps=114;
   p.liveMeasured=114;p.motion95=15;p.motion99=31;p.liveStability=.95;return p;
 }
 static void tests(){
   ok(Policy.orientationChanged(1080,2400,2400,1080));
   ok(Policy.orientationChanged(2400,1080,1080,2400));
   ok(!Policy.orientationChanged(1600,720,2400,1080));
   ok(!Policy.orientationChanged(720,720,1600,720));
   ok(!Policy.orientationChanged(0,720,1600,720));
   Policy.Candidate r=profile(),q=profile();
   List<Policy.Candidate> list=Arrays.asList(r,q);
   ok(Policy.measuredRoute(list,r,true)==r);
   q.benchJank=.008;
   ok(Policy.measuredRoute(list,r,true)==q);
   q.benchFps=113;ok(Policy.measuredRoute(list,r,true)==r);q.benchFps=114;
   q.benchRetention=.94;ok(Policy.measuredRoute(list,r,true)==r);q.benchRetention=.96;
   q.bits--;ok(Policy.measuredRoute(list,r,true)==r);q.bits++;
   q.rate=90;ok(Policy.measuredRoute(list,r,true)==r);q.rate=120;
   q.motion99++;ok(Policy.measuredRoute(list,r,true)==r);
   for(int m=0;m<1024;m++)for(int time=0;time<30;time++){
      int wait=Policy.pcmWait(m,2*m,true,true,time);
      ok(wait>=3&&wait<=14);
      if(time>=21)ok(wait==7);
   }
   System.out.println("PASS orientation, encoder impact, target guards, 30720 PCM timing cases");
 }
 static class Sink extends FileChannel {
   final FileChannel ch; final int mode;int plain,groups;
   Sink(FileChannel ch,int mode){this.ch=ch;this.mode=mode;}
   public int write(ByteBuffer b)throws IOException{plain++;return ch.write(b);}
   public long write(ByteBuffer[] b,int off,int n)throws IOException{
     groups++;
     switch(mode){
       case 2:throw new UnsupportedOperationException();
       case 3:return 0;
       case 4:throw new IOException("gather unavailable");
       case 5:case 6:{
          ByteBuffer h=b[off];int limit=h.limit();h.limit(h.position()+7);
          int written=ch.write(h);h.limit(limit);
          if(mode==6)throw new IOException("interrupted");
          return written;
       }
     }
     return ch.write(b,off,n);
   }
   public long position()throws IOException{return ch.position();}
   public FileChannel position(long n)throws IOException{ch.position(n);return this;}
   public FileChannel truncate(long n)throws IOException{ch.truncate(n);return this;}
   public void force(boolean b)throws IOException{ch.force(b);}
   public long size()throws IOException{return ch.size();}
   protected void implCloseChannel()throws IOException{ch.close();}
   public int read(ByteBuffer b){throw new AssertionError();}
   public int read(ByteBuffer b,long n){throw new AssertionError();}
   public long read(ByteBuffer[] b,int off,int n){throw new AssertionError();}
   public int write(ByteBuffer b,long n){throw new AssertionError();}
   public long transferTo(long a,long b,WritableByteChannel c){throw new AssertionError();}
   public long transferFrom(ReadableByteChannel a,long b,long c){throw new AssertionError();}
   public MappedByteBuffer map(MapMode m,long a,long b){throw new AssertionError();}
   public FileLock lock(long a,long b,boolean c){throw new AssertionError();}
   public FileLock tryLock(long a,long b,boolean c){throw new AssertionError();}
 }
 static byte[] run(int mode,boolean audio)throws Exception{
   Path path=Paths.get("probe");Files.deleteIfExists(path);
   try(RandomAccessFile r=new RandomAccessFile(path.toFile(),"rw")){
     Sink s=new Sink(r.getChannel(),mode);
     Fragments.Config c=new Fragments.Config();c.w=1600;c.h=720;c.video=new byte[20];c.fps=120;
     if(audio)c.audio=new byte[]{0x11,(byte)144};
     Fragments f=new Fragments(s,c,1234);if(mode==0)f.gather=false;
     int start=s.plain;
     try{
       for(int i=0;i<360;i++){
         f.sample(false,i%120==0,i*1000000L/120,ByteBuffer.wrap(new byte[]{0,0,0,1,101,2,3,4}),i*1000L/120);
         if(audio&&i%3==0)f.sample(true,true,i*1000000L/120,ByteBuffer.wrap(new byte[400]),i*1000L/120);
       }
       f.flush(3000000,-1,3000);ok(mode!=6);
     }catch(IOException e){if(mode!=6)throw e;ok(f.sequence==0&&s.position()==f.index.start+7);return null;}
     if(mode<=1)System.out.println("audio="+audio+" mode="+mode+" fragments="+f.sequence+" fragment write calls="+(s.plain+s.groups-start));
     if(mode==1)ok(f.batches==f.sequence&&s.plain==start);
     f.finish(3000000);
   }
   return Files.readAllBytes(path);
 }
 public static void main(String[]args)throws Exception{
   tests();
   for(boolean audio:new boolean[]{false,true}){
     byte[] gold=run(0,audio);
     for(int mode=1;mode<=5;mode++)ok(Arrays.equals(gold,run(mode,audio)));
     run(6,audio);
   }
   System.out.println("PASS identical files on sequential, gather, partial, zero and unsupported writes. Interrupted prefix not duplicated.");
 }
}
