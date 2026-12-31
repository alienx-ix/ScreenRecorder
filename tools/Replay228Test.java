package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class Replay228Test {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File journal=new File("test.rec");
        if(args[0].equals("crash")){
            ReplayLog writer=new ReplayLog(journal);
            byte[] data=Files.readAllBytes(Paths.get("input"));
            int pos=0,i=0;
            for(String line:Files.readAllLines(Paths.get("sizes"))){
                int n=Integer.parseInt(line.trim());
                ByteBuffer packet=ByteBuffer.wrap(data,pos,n);
                writer.append(packet,false,i==0?1:0,i*16667L,i*17);
                check(packet.position()==pos);pos+=n;
                writer.append(ByteBuffer.wrap(new byte[]{0,1,(byte)i}),true,0,i*16667L,i*17);
                i++;
            }
            check(pos==data.length&&i==120);
            writer.out.writeInt(80000);writer.out.write(new byte[2000]);writer.out.flush();
            Runtime.getRuntime().halt(19);
        }
        int[] counts=new int[2];
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(journal)));
            OutputStream video=new FileOutputStream("replayed")){
            check(ReplayLog.replay(in,(a,flags,pts,b)->{
                int seq=counts[a?1:0]++;
                check(pts==seq*16667L);
                if(a)check(b.remaining()==3&&b.get(2)==(byte)seq);
                else video.write(b.array(),0,b.remaining());
            })==120);
        }
        check(counts[1]==120);
        byte[] data=Files.readAllBytes(journal.toPath());
        data[23]^=1;
        check(ReplayLog.replay(new DataInputStream(new ByteArrayInputStream(data)),(a,b,c,d)->{})==0);
        check(Policy.resumeExpired(15000,0)&&!Policy.resumeExpired(14999,0));
        check(Policy.resumeExpired(8000,3)&&!Policy.resumeExpired(7999,500));
        System.out.println("PASS "+args[0]+" 120 video + 120 synthetic audio markers, torn tail, CRC and resume bounds");
    }
}
