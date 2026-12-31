package com.hakunaalabs.screenrecorder.studio;
import java.io.*;import java.nio.*;import java.nio.file.*;import java.util.*;
public final class Boundaries247 {
 static void ck(boolean b,String m){if(!b)throw new AssertionError(m);}
 static Policy.Timeline wall(){
  Policy.Timeline t=new Policy.Timeline();t.mapOutput(8000000,0,8000000,true,true);t.mapOutput(9999000,1999000,9999000,false,true);return t;
 }
 static long readEnd(RandomAccessFile r)throws Exception{r.seek(112);return r.readLong();}
 static void validate(Policy.Timeline t,long resume,long source,long now,boolean key,boolean expected,String context){
  ck(t.staleForResume(source,resume,now,key)==expected,context);
 }
 public static void main(String[] args)throws Exception{
  int checks=0;
  for(long gap:new long[]{1,4999999,5000000,6000000,10000000,100000000,3600000000L}){
   Policy.Timeline t=wall();long resume=4000000000L,source=resume-gap;
   validate(t,resume,source,resume,true,true,"old monotonic age "+gap);
   validate(t,resume,resume+8333,resume+8333,true,false,"fresh sync");
   ck(t.mapOutput(resume+8333,2008333,resume+8333,true,true)==2008333L,"no paused time");
   checks++;
  }
  // Persistent old buffered timestamps, even when they advance and carry IDRs,
  // never acquire a new clock epoch just because their age exceeds five seconds.
  Policy.Timeline t=wall();
  for(int i=0;i<128;i++)validate(t,20000000,8000000+i*8333,20000000+i*8333,true,true,"stale buffered packet "+i);
  // A genuinely relative encoder clock cannot be compared with wall time;
  // segment reset and no reset each re-anchor to the active clock.
  for(long source:new long[]{0,12345,5000000,1000000000}){
   t=new Policy.Timeline();t.mapOutput(0,0,100000000,true,true);t.mapOutput(1999000,1999000,101999000,false,true);
   validate(t,200000000,source,200000000,true,false,"relative source");
   ck(t.mapOutput(source,2000000,200000000,true,true)==2000000,"relative reset");
   ck(t.mapOutput(source+8333,2008333,200008333,false,true)==2008333,"relative next");
   checks++;
  }
  t=new Policy.Timeline();t.mapOutput(8000000,0,12000000,true,true);
  t.mapOutput(13000000,5000000,13000000,false,true);
  validate(t,20000000,14000000,20000000,true,true,"slow start then monotonic evidence");
  // Clear low relative reset after a proven monotonic session must have
  // advancing corroborating output and a sync picture, not a lone stale IDR.
  t=wall();validate(t,20000000,0,20000000,true,true,"one ambiguous packet");
  validate(t,20000000,8333,20008333,false,true,"reset evidence non-key");
  validate(t,20000000,16666,20016666,true,false,"confirmed relative reset");
  ck(t.mapOutput(16666,2000000,20016666,true,true)==2000000,"reset reanchor");
  ck(t.mapOutput(24999,2008333,20024999,false,true)==2008333,"reset next");
  t=wall();validate(t,20000000,0,20000000,true,true,"ambiguous reset");
  validate(t,20000000,9000000,20008333,true,true,"old domain invalidates");
  validate(t,20000000,8333,20016666,true,true,"no false reset");
  validate(t,20000000,20020000,20020000,true,false,"fresh wall");
  System.out.println("PASS "+checks+" clock-domain cases, 128 buffered keyframes, confirmed relative reset and active timeline");
  byte[] packet=Files.readAllBytes(Paths.get("single.h264"));
  Fragments.Config c=new Fragments.Config();c.fps=120;c.video=Fragments.config(false,packet);c.w=320;c.h=180;
  String[] modes={"unknown","known","known earlier","new fragment","paused","no checkpoint","broken write"};
  for(String mode:modes){
   File path=new File("boundary.mp4");
   try(RandomAccessFile r=new RandomAccessFile(path,"rw")){
    r.setLength(0);Fragments f=new Fragments(r.getChannel(),c,247);
    f.sample(false,true,0,ByteBuffer.wrap(packet),0);f.idle(120);
    if(!mode.equals("no checkpoint")){ck(f.checkpoint(55000000),"checkpoint");ck(f.checkpoint(57500000),"second");}
    long end=8333,expected=57500000;boolean known=false;
    if(mode.equals("known")){known=true;end=58000000;expected=end;}
    if(mode.equals("known earlier")){known=true;end=50000000;expected=end;}
    if(mode.equals("paused")){for(int i=0;i<100;i++)ck(!f.checkpoint(57500000),"no paused time");}
    if(mode.equals("no checkpoint"))expected=8333;
    if(mode.equals("new fragment")){
      f.sample(false,true,60000000,ByteBuffer.wrap(packet),60000);f.idle(60150);
      end=60008333;expected=end;
    }
    if(mode.equals("broken write")){
      // Simulate the already failed new-fragment write after its predecessor's
      // mutable duration was tentatively resolved.
      f.hold.resolve(r.getChannel(),60000000L);
      r.seek(f.validEnd);r.write(new byte[33]);f.broken=true;
      boolean deferred=false;try{f.finish(end,false);}catch(IOException safe){deferred=true;}
      ck(deferred,"broken prefix must be deferred");ck(Fragments.repair(r.getChannel(),r.getChannel(),247)==1,"broken prefix repair");
    }else f.finish(end,known);
    ck(readEnd(r)==expected,mode+" end "+readEnd(r));
    byte[] bytes=Files.readAllBytes(path.toPath());ck(Fragments.repair(r.getChannel(),r.getChannel(),247)>0,mode+" repair");
    ck(Arrays.equals(bytes,Files.readAllBytes(path.toPath())),mode+" idempotence");
    System.out.println("PASS "+mode+" finalization "+expected+" us");
   }
  }
 }
}
