package com.hakunaalabs.screenrecorder.prototype;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

// Synthetic key packets stress the existing 5400-entry limit without multi-GB files.
class LongIndex238 {
    public static void main(String[] args)throws Exception{
        Path path=Paths.get("long.mp4");
        Fragments.Config c=new Fragments.Config();c.w=1080;c.h=2400;c.video=new byte[20];c.fps=120;
        try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"rw")){
            Fragments w=new Fragments(f.getChannel(),c,238);
            for(int i=0;i<5500;i++)w.sample(false,true,i*2000000L,ByteBuffer.wrap(new byte[]{0,0,0,1,101,24,31,52}),i*2000L);
            w.finish(11000000000L);
            byte[] full=Files.readAllBytes(path);
            ByteBuffer data=ByteBuffer.wrap(full);
            int i=w.index.start-40-12*5400;
            if(data.getInt(i+4)!=0x73696478||data.getInt(i+36)!=5400)throw new AssertionError();
            int pos=w.index.start;
            for(int k=0;k<5400;k++){
                if(data.getInt(pos+4)!=0x6d6f6f66)throw new AssertionError();
                pos+=data.getInt(i+40+k*12);
            }
            if(pos!=full.length-8||data.getInt(pos+4)!=0x66726565)throw new AssertionError();
            if(Fragments.repair(f.getChannel(),f.getChannel(),238)!=5500||
                !Arrays.equals(full,Files.readAllBytes(path)))throw new AssertionError();
            System.out.println("PASS 5500 synthetic key fragments, 5400 entries, offsets, last segment and exact repair");
        }
    }
}
