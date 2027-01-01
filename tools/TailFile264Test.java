package com.hakunaalabs.screenrecorder.studio;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class TailFile264Test {
 public static void main(String[] args)throws Exception{
  long stop=57650000L;boolean audio=args.length>1;
  Fragments.Config c=new Fragments.Config();c.w=320;c.h=180;c.fps=30;c.hevc=args[0].equals("hevc");
  if(System.getProperty("standard")!=null)Fragments.color(c,Integer.parseInt(System.getProperty("standard")),Integer.parseInt(System.getProperty("transfer","3")),Integer.parseInt(System.getProperty("range")));
  c.video=Fragments.config(c.hevc,Files.readAllBytes(Paths.get("input.annex")));if(audio){c.audio=new byte[]{0x11,(byte)0x90};c.angle=90;}
  byte[] raw=Files.readAllBytes(Paths.get("reference.mp4"));
  ArrayList<String> rows=new ArrayList<>(Files.readAllLines(Paths.get("samples.tsv")));
  String[] tail=rows.remove(rows.size()-1).split("\\t"); int off=Integer.parseInt(tail[0]),length=Integer.parseInt(tail[1]);byte[] packet=Arrays.copyOfRange(raw,off,off+length);
  try(RandomAccessFile f=new RandomAccessFile("original.mp4","rw")){
   Fragments frag=new Fragments(f.getChannel(),c,241321);
   for(String line:rows){String[] p=line.split("\\t");int pos=Integer.parseInt(p[0]),size=Integer.parseInt(p[1]);long pts=Long.parseLong(p[2]);frag.sample(p[4].equals("1"),p[3].equals("1"),pts,ByteBuffer.wrap(raw,pos,size),pts/1000);}
   frag.idle(60000);frag.finish(stop);long end=frag.index.end,at=end-1000;
   if(frag.finalHold264<0)throw new AssertionError("no final hold");
   byte[] before=Files.readAllBytes(Paths.get("original.mp4"));Files.copy(Paths.get("original.mp4"),Paths.get("candidate.mp4"),StandardCopyOption.REPLACE_EXISTING);
   try(RandomAccessFile copy=new RandomAccessFile("candidate.mp4","rw")){
    Fragments.appendAnchor264(copy.getChannel(),copy.getChannel(),frag,packet,at,end,true);
    byte[] improved=Files.readAllBytes(Paths.get("candidate.mp4"));
    FileSeal269 verified=FileSeal269.read(copy.getChannel(),FileSeal269.deadlineNanos(15000));
    if(Fragments.repair(copy.getChannel(),copy.getChannel(),241321)!=frag.sequence+1||!Arrays.equals(improved,Files.readAllBytes(Paths.get("candidate.mp4")))||
      !verified.same(FileSeal269.read(copy.getChannel(),FileSeal269.deadlineNanos(15000))))throw new AssertionError("non-idempotent sealed candidate");
   }
   // A checksum alone would bless a corrupted pre-verification file.
   // Recheck every fragment after the first seal. A byte fault before that seal
   // must fail CRC/count or change the sealed bytes. A fault afterwards must
   // fail the second seal. Never modify the original or the valid candidate.
   Files.copy(Paths.get("candidate.mp4"),Paths.get("bracket-damaged.mp4"),StandardCopyOption.REPLACE_EXISTING);
   try(RandomAccessFile damaged=new RandomAccessFile("bracket-damaged.mp4","rw")){
     damaged.seek(frag.index.start);int moof=damaged.readInt();long payload=frag.index.start+moof+8L;
     damaged.seek(payload);int x=damaged.readUnsignedByte();damaged.seek(payload);damaged.write(x^1);
     FileSeal269 pre=FileSeal269.read(damaged.getChannel(),FileSeal269.deadlineNanos(15000));
     boolean rejected=false;
     try{int count=Fragments.repair(damaged.getChannel(),damaged.getChannel(),241321);
         rejected=count!=frag.sequence+1||!pre.same(FileSeal269.read(damaged.getChannel(),FileSeal269.deadlineNanos(15000)));
     }catch(IOException expected){rejected=true;}
     if(!rejected)throw new AssertionError("corruption before seal not rejected");
   }
   Files.copy(Paths.get("candidate.mp4"),Paths.get("bracket-damaged.mp4"),StandardCopyOption.REPLACE_EXISTING);
   try(RandomAccessFile damaged=new RandomAccessFile("bracket-damaged.mp4","rw")){
     FileSeal269 pre=FileSeal269.read(damaged.getChannel(),FileSeal269.deadlineNanos(15000));
     damaged.seek(frag.index.start);int moof=damaged.readInt();long payload=frag.index.start+moof+8L;
     damaged.seek(payload);int x=damaged.readUnsignedByte();damaged.seek(payload);damaged.write(x^1);
     if(pre.same(FileSeal269.read(damaged.getChannel(),FileSeal269.deadlineNanos(15000))))throw new AssertionError("post-verification change accepted");
   }
   Files.copy(Paths.get("original.mp4"),Paths.get("interrupted.mp4"),StandardCopyOption.REPLACE_EXISTING);
   try(RandomAccessFile damaged=new RandomAccessFile("interrupted.mp4","rw")){
    boolean failed=false;try{Fragments.appendAnchor264(damaged.getChannel(),damaged.getChannel(),frag,packet,at,end,true,
      (done,total)->{throw new IOException("injected verification interruption");});}catch(IOException expected){failed=true;}
    if(!failed)throw new AssertionError("fault not injected");
   }
   if(!Arrays.equals(before,Files.readAllBytes(Paths.get("original.mp4"))))throw new AssertionError("original mutation");
  }
  System.out.println("PASS atomic copy, sealed CRC recheck, before/after corruption rejection, original untouched");
 }
}
