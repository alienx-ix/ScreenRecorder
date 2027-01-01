package com.hakunaalabs.screenrecorder.studio;
import java.nio.channels.FileChannel;
import java.nio.file.*;
public class Mp4Facts272Test{
 public static void main(String[] args)throws Exception{
  try(FileChannel c=FileChannel.open(Paths.get(args[0]),StandardOpenOption.READ)){
   Mp4Facts272.Facts f=Mp4Facts272.read(c,2000000000L,()->false);
   if(f.samples!=Long.parseLong(args[1]))throw new AssertionError("sample count "+f.samples+" expected "+args[1]);
   if(f.width<=0||f.height<=0)throw new AssertionError("dimensions");
   System.out.println("PASS "+args[0]+" "+f.width+"x"+f.height+" "+f.samples+" samples, movie duration="+f.durationMs);
   try{Mp4Facts272.read(c,2000000000L,()->true);throw new AssertionError("cancel");}
   catch(java.io.IOException expected){}
  }
 }
}
