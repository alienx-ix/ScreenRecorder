package com.hakunaalabs.screenrecorder.studio;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
class Legacy246 {
 public static void main(String[] paths)throws Exception{
  for(String path:paths){
   byte[] original=Files.readAllBytes(Paths.get(path));
   File copy=File.createTempFile("old246",".mp4");
   try(RandomAccessFile f=new RandomAccessFile(copy,"rw")){
    f.write(original);f.seek(48);long token=f.readLong();
    if(Fragments.repair(f.getChannel(),f.getChannel(),token)<=0)throw new AssertionError();
    if(!Arrays.equals(original,Files.readAllBytes(copy.toPath())))throw new AssertionError("changed: "+path);
   }finally{copy.delete();}
  }
  System.out.println("PASS legacy 1 MHz repair, exact bytes for "+paths.length+" files");
 }
}
