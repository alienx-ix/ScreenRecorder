package com.hakunaalabs.screenrecorder.studio;
import java.io.*;import java.nio.*;import java.nio.file.*;import java.util.*;
/** Real AVC/HEVC controls, every immutable metadata byte and extreme duration. */
public final class Safety250 {
 static int checks;
 static void ck(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
 static byte[] make(boolean hevc,byte[] packet,long end,String name)throws Exception{
  Fragments.Config c=new Fragments.Config();c.hevc=hevc;c.fps=120;c.w=320;c.h=180;c.video=Fragments.config(hevc,packet);
  try(RandomAccessFile r=new RandomAccessFile(name,"rw")){
   r.setLength(0);Fragments f=new Fragments(r.getChannel(),c,250321);
   f.sample(false,true,0,ByteBuffer.wrap(packet),0);f.idle(120);f.finish(end,true);
  }
  return Files.readAllBytes(Paths.get(name));
 }
 static int repair(byte[] input,String file,boolean rejection)throws Exception{
  Path path=Paths.get(file);Files.write(path,input);
  try(RandomAccessFile r=new RandomAccessFile(file,"rw")){
   long token=ByteBuffer.wrap(input).getLong(48);
   try{
    int count=Fragments.repair(r.getChannel(),r.getChannel(),token);
    ck(!rejection,"corrupt initialization accepted");
    return count;
   }catch(Fragments.InitializationException bad){
    ck(rejection,"valid initialization rejected");
    ck(Arrays.equals(input,Files.readAllBytes(path)),"rejection changed input");
    return -1;
   }
  }
 }
 static void audit(boolean hevc,byte[] sample,String legacy)throws Exception{
  String prefix=hevc?"hevc":"avc";
  byte[] control=make(hevc,sample,1000000,prefix+"-control.mp4");ByteBuffer h=ByteBuffer.wrap(control);
  int base=h.getInt(56)-Fragments.INDEX,marker=base+112,count=0;
  int[] mutable={h.getInt(60),h.getInt(64),h.getInt(base+8),h.getInt(base+12),h.getInt(base+16),h.getInt(base+20)};
  ck(repair(control,prefix+"-repair.mp4",false)==1,"control valid");ck(Arrays.equals(control,Files.readAllBytes(Paths.get(prefix+"-repair.mp4"))),"control byte exact");
  for(int i=72;i<base;i++){
   boolean exclude=false;for(int off:mutable)if(off>0&&i>=off&&i<off+8)exclude=true;
   if(exclude)continue;
   byte[] bad=control.clone();bad[i]^=1;
   ck(repair(bad,"mutated.mp4",true)==-1,"header byte "+i);count++;
  }
  for(int i=marker;i<marker+12;i++){byte[] bad=control.clone();bad[i]^=1;ck(repair(bad,"mutated.mp4",true)==-1,"checksum marker "+i);}
  // Legitimate patched duration values remain mutable; repair reconstructs them.
  for(int off:mutable){if(off==0)continue;byte[] bad=control.clone();bad[off+7]^=1;ck(repair(bad,"duration-repair.mp4",false)==1,"mutable duration");}
  byte[] old=Files.readAllBytes(Paths.get(legacy));
  ck(repair(old,prefix+"-legacy.mp4",false)>0,"valid legacy");
  ck(Arrays.equals(old,Files.readAllBytes(Paths.get(prefix+"-legacy.mp4"))),"legacy bytes unchanged");
  for(String type:new String[]{hevc?"hvcC":"avcC","stsd"}){
   byte[] bad=old.clone();byte[] tag=type.getBytes("US-ASCII");int at=-1;
   for(int i=72;i<ByteBuffer.wrap(old).getInt(56)-Fragments.INDEX-4;i++){boolean same=true;for(int j=0;j<4;j++)same&=bad[i+j]==tag[j];if(same){at=i;break;}}
   ck(at>=0,"legacy tag");if(type.equals("stsd"))Arrays.fill(bad,at,at+4,(byte)'x');
   else Arrays.fill(bad,at+4,at-4+ByteBuffer.wrap(bad).getInt(at-4),(byte)0);
   ck(repair(bad,"legacy-mutated.mp4",true)==-1,"damaged legacy "+type);
  }
  System.out.println("PASS "+prefix+" "+count+" immutable initialization byte faults, 12 checksum faults, valid legacy repair, damaged legacy retained, mutable clocks accepted");
 }
 public static void main(String[] args)throws Exception{
  byte[] avc=Files.readAllBytes(Paths.get(args[0])),hevc=Files.readAllBytes(Paths.get(args[1]));
  audit(false,avc,args[2]);audit(true,hevc,args[3]);
  long safe=Fragments.SAFE_VIDEO_HOLD_US,max=Fragments.MAX_VIDEO_HOLD_US;
  ck(!Fragments.nearHoldLimit(safe-1,0)&&Fragments.nearHoldLimit(safe,0),"safe guard");
  ck(!Fragments.nearHoldLimit(0,-1)&&!Fragments.nearHoldLimit(0,1),"not active");
  for(int hours=1;hours<=100;hours++)ck(!Fragments.nearHoldLimit(hours*3600000000L,hours*3600000000L-1000),"continuous motion not capped");
  ck(Policy.explicitEnd(Policy.STATIC_LIMIT_STOP,false),"explicit boundary");
  for(long end:new long[]{57650009,4800000000L,safe,max}){
   byte[] v=make(false,avc,end,"hold.mp4");
   ck(ByteBuffer.wrap(v).getLong(112)==end,"exact valid duration");
   ck(repair(v,"hold-repair.mp4",false)==1,"valid long repair");
  }
  for(long end:new long[]{max+10,43200000000L,54000000000L}){
   boolean rejected=false;try{make(false,avc,end,"oversize.mp4");}catch(Fragments.HoldLimitException x){rejected=true;}
   ck(rejected,"unrepresentable hold not published");
  }
  Fragments.Config conf=new Fragments.Config();conf.fps=120;conf.w=320;conf.h=180;conf.video=Fragments.config(false,avc);
  try(RandomAccessFile r=new RandomAccessFile("oversize-crash.mp4","rw")){
   r.setLength(0);Fragments f=new Fragments(r.getChannel(),conf,250321);f.sample(false,true,0,ByteBuffer.wrap(avc),0);f.idle(120);ck(f.checkpoint(max+1000000),"inject old oversized checkpoint");
   boolean refused=false;try{Fragments.repair(r.getChannel(),r.getChannel(),250321);}catch(Fragments.HoldLimitException x){refused=true;}
   ck(refused,"unrepresentable checkpoint not published");
  }
  System.out.println("PASS "+checks+" total integrity, legacy, mutable-clock and static-hold assertions");
 }
}
