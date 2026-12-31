package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
public class ShortRepairAudit {
 public static void main(String[] args)throws Exception {
  try(RandomAccessFile f=new RandomAccessFile(args[0],"rw")){
   long original=f.length();int n=Fragments.repair(f.getChannel(),f.getChannel(),241321);
   if(n==0&&f.length()!=original)throw new AssertionError("no complete fragments must not alter file");
   if(n>0&&Fragments.repair(f.getChannel(),f.getChannel(),241321)!=n)throw new AssertionError("idempotent repair");
   System.out.println(n);
  }
 }
}
