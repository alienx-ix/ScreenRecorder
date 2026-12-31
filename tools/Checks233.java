package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.util.*;
import java.nio.*;
import android.media.*;
class Checks233 {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static void congestion(int delay)throws Exception{
   Writer w=new Writer(null,false);w.videoFormat=new MediaFormat();
   Check.put(w,false,0,Writer.MAX_BYTES);
   ByteBuffer src=ByteBuffer.allocate(1028);src.put(4,(byte)55);
   MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(4,1024,10000,0);
   w.stageVideo(src,info,10000);
   ok(w.stagedCount==1);src.put(4,(byte)0); // simulate release before any writer progress
   w.store.mux.delay=delay;w.start();w.commitStaged();
   Check.end(w,2,0);
   ok(w.peakBytes<=Writer.MAX_BYTES);
   System.out.println("PASS staged offset packet at full pool with "+delay+"ms writer delay, timestamps and payload intact");
 }
 public static void main(String[]args)throws Exception{
   Policy.HeatGate231 first=Policy.emergencyGate;
   ok(!first.ready(5,1000));
   Policy.HeatGate231 reopened=Policy.emergencyGate;
   ok(!reopened.ready(4,1100));ok(!reopened.ready(4,2300));ok(!reopened.ready(4,3800));
   ok(reopened.ready(4,4100));ok(!reopened.pending());ok(!reopened.ready(6,4800));
   ok(!reopened.ready(3,5000));ok(!reopened.ready(-1,6000));ok(!reopened.ready(3,7500));
   ok(!reopened.ready(3,9500));
   for(int i=0;i<16;i++){
     boolean heat=(i&1)>0,video=(i&2)>0,eos=(i&4)>0;
     String error=i<8?"":"write fault";
     ok(Policy.controlledEnd(false,heat,video,eos,error)==(i==7));
   }
   ok(!Policy.cleanUserStop("Emergency heat. Recording stopped.",true,true,""));
   System.out.println("PASS shared cooldown, unknown, gap, controlled stop and learning exclusions");
   Policy.Candidate a=new Policy.Candidate(),b=new Policy.Candidate();
   for(Policy.Candidate p:Arrays.asList(a,b)){
    p.w=720;p.h=1600;p.hardware=true;p.rate=120;p.configured=1;p.bits=12000000;
   }
   a.rotated=true;b.autoKnown934=true;b.autoMotion934=b.autoFull934=120;b.autoStability934=1;
   ok(Policy.equivalentDirect(Arrays.asList(a,b),a)==b);
   b.bits--;ok(Policy.equivalentDirect(Arrays.asList(a,b),a)==a);b.bits++;
   b.benchImpact=true;ok(Policy.equivalentDirect(Arrays.asList(a,b),a)==a);
   b.benchImpact=false;b.autoMotion934=90;ok(Policy.equivalentDirect(Arrays.asList(a,b),a)==a);
   System.out.println("PASS Auto equivalent video target, quality, game impact and cadence guards");
   congestion(100);congestion(400);
   Writer blocked=new Writer(null,false);blocked.videoFormat=new MediaFormat();
   Check.put(blocked,false,0,Writer.MAX_BYTES);
   ByteBuffer packet=ByteBuffer.allocate(8);MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(0,8,10000,0);
   blocked.stageVideo(packet,info,10000);blocked.store.mux.delay=1450;blocked.start();
   try{blocked.commitStaged();throw new AssertionError();}catch(IOException expected){ok(expected.getMessage().contains("remained full"));}
   ok(blocked.finishWithin(0,3000)&&blocked.saved&&blocked.videoCount==1);
   System.out.println("PASS persistent 1450ms stall, explicit error and available clip finalized");
   try(RandomAccessFile file=new RandomAccessFile("recovery.mp4","rw")){
     Fragments.Config c=new Fragments.Config();c.fps=30;c.w=480;c.h=1066;c.video=new byte[20];
     Fragments f=new Fragments(file.getChannel(),c,101);
     byte[] packetBytes=new byte[131072];Fragments.put(packetBytes,0,packetBytes.length-4);
     for(int i=0;i<=30;i++)f.sample(false,i==0,i*1000000L/30,ByteBuffer.wrap(packetBytes),i*1000L/30);
     f.idle(1400);f.finish(Policy.controlledEnd(false,true,true,true,"")?10000000:0);
     file.seek(f.index.movie);ok(file.readLong()==10000000);
     long original=file.length();long[] prev={-1,0};
     try{Fragments.repair(file.getChannel(),file.getChannel(),101,(pos,size)->{if(pos>0)throw new IOException("interrupted");});throw new AssertionError();}
     catch(IOException expected){ok(expected.getMessage().equals("interrupted"));}
     ok(file.length()==original);
     int count=Fragments.repair(file.getChannel(),file.getChannel(),101,(pos,size)->{
       ok(pos>=prev[0]&&pos<=size);prev[0]=pos;prev[1]++;
     });
     ok(count==f.sequence&&prev[1]>=4&&prev[0]==original);
     System.out.println("PASS 10-second controlled duration, interrupted scan, CRC replay and progress on "+original+" bytes");
   }
 }
}
