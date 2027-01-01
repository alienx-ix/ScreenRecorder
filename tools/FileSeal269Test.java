package com.hakunaalabs.screenrecorder.studio;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
class FileSeal269Test {
 static void ck(boolean b){if(!b)throw new AssertionError();}
 static String hex(byte[] a){StringBuilder h=new StringBuilder();for(byte x:a)h.append(String.format("%02x",x&255));return h.toString();}
 public static void main(String[] args)throws Exception{
  File f=File.createTempFile("seal269",".bin");int tests=0;
  try(RandomAccessFile io=new RandomAccessFile(f,"rw")){
   byte[] input=new byte[1000003];new Random(269).nextBytes(input);io.write(input);
   FileSeal269 seal=FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(6000));
   ck(seal.size==input.length&&seal.hash.equals(hex(MessageDigest.getInstance("SHA-256").digest(input))));tests++;
   ck(seal.same(FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(6000))));tests++;
   io.seek(500000);io.write(input[500000]^1);
   ck(!seal.same(FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(6000))));tests++;
   io.setLength(input.length-1);ck(!seal.same(FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(6000))));tests++;
   try{FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(0));throw new AssertionError();}catch(IOException expected){tests++;}
   int[] polls={0};
   try{FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(6000),()->{if(++polls[0]==2)throw new IOException("recording became active");});throw new AssertionError();}catch(IOException expected){tests++;}
   io.setLength(0);try{FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(6000));throw new AssertionError();}catch(IOException expected){tests++;}
   // >256 MiB sparse file, actual whole-file digest, a same-size last-byte fault.
   io.setLength((260L<<20)+123);io.seek(io.length()-1);io.write(15);
   seal=FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(15000));
   io.seek(io.length()-1);io.write(16);
   ck(!seal.same(FileSeal269.read(io.getChannel(),FileSeal269.deadlineNanos(15000))));tests++;
  }finally{f.delete();}
  System.out.println("PASS "+tests+" actual SHA-256 seal, same-size corruption, truncation, empty, deadline, recording guard and >256 MiB tests");
 }
}
