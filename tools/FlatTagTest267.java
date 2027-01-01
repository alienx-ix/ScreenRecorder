package com.hakunaalabs.screenrecorder.studio;
import java.io.*;
import java.nio.file.*;
import java.util.*;
class FlatTagTest267 {
    public static void main(String[] args)throws Exception{
        Path p=Paths.get(args[0]);byte[] original=Files.readAllBytes(p);boolean hevc=Boolean.parseBoolean(args[1]),shouldPass=Boolean.parseBoolean(args[2]);
        boolean failed=false;
        try(RandomAccessFile f=new RandomAccessFile(p.toFile(),"rw")){
            FlatTag267.patch(f.getChannel(),f.getChannel(),hevc);
        }catch(IOException e){failed=true;}
        if(failed==shouldPass)throw new AssertionError("Wrong outcome");
        byte[] result=Files.readAllBytes(p);
        if(!shouldPass){if(!Arrays.equals(original,result))throw new AssertionError("Failed transaction changed bytes");return;}
        if(result.length!=original.length)throw new AssertionError("Length changed");
        int changes=0;for(int i=0;i<result.length;i++)if(result[i]!=original[i])changes++;
        if(changes<1||changes>4)throw new AssertionError("Unexpected byte changes "+changes);
    }
}
