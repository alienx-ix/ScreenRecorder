package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
class Stress229 {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Random r=new Random(229);
        for(int fps:new int[]{60,120,144,240}){
            int n=2500000/fps;
            byte[] packet=new byte[n];r.nextBytes(packet);
            Fragments.put(packet,0,n-4);
            ByteBuffer data=ByteBuffer.allocateDirect(n);data.put(packet);
            Fragments.Config c=new Fragments.Config();c.w=1080;c.h=2400;c.video=new byte[20];c.fps=fps;
            try(RandomAccessFile f=new RandomAccessFile("stress.mp4","rw")){
                f.setLength(0);
                Fragments writer=new Fragments(f.getChannel(),c,229);
                int total=0;
                for(int i=0;i<fps*10;i++){
                    data.rewind();
                    writer.sample(false,i%fps==0,i*1000000L/fps,data,i*1000L/fps);
                    total+=n;
                }
                writer.finish(10000000);
                long size=f.length()-8;
                f.seek(size);check(f.readInt()==8&&f.readInt()==0x66726565);
                long pos=writer.index.start,videoBytes=0,frames=0;
                while(pos<size){
                    f.seek(pos);int moof=f.readInt();check(f.readInt()==0x6d6f6f66);
                    f.seek(pos+moof);int mdat=f.readInt();check(f.readInt()==0x6d646174);
                    check((mdat-8)%n==0);frames+=(mdat-8)/n;videoBytes+=mdat-8;
                    pos+=moof+mdat;
                }
                check(frames==fps*10&&total==videoBytes&&pos==size&&size<total*1.02);
                check(Fragments.repair(f.getChannel(),f.getChannel(),229)==writer.sequence);
                System.out.println("PASS "+fps+" fps, 10s simulated 20Mbps, "+frames+" samples, input="+total+" mdat="+videoBytes+" final="+size);
            }
        }
        byte[] sample={0,0,0,1,0x65,32,73,0,0,1,9,10,41};
        Fragments.Config c=new Fragments.Config();c.w=1280;c.h=720;c.video=new byte[16];c.fps=60;
        try(RandomAccessFile f=new RandomAccessFile("small.mp4","rw")){
            Fragments writer=new Fragments(f.getChannel(),c,229);
            for(int i=0;i<180;i++)writer.sample(false,i%60==0,i*16667L,ByteBuffer.wrap(sample),i*17);
            writer.finish(3000000);
            long length=f.length()-8;
            byte[] original=Files.readAllBytes(Paths.get("small.mp4"));
            for(int cut=writer.index.start;cut<length;cut+=19){
                f.seek(0);f.write(original,0,cut);f.setLength(cut);
                int recovered=Fragments.repair(f.getChannel(),f.getChannel(),229);
                check(recovered<writer.sequence);
                if(recovered>0){
                    check(f.length()-8<=cut);
                    f.seek(f.length()-8);check(f.readInt()==8&&f.readInt()==0x66726565);
                }else check(f.length()<=cut);
                if(recovered>0)check(Fragments.repair(f.getChannel(),f.getChannel(),229)==recovered);
            }
            System.out.println("PASS mixed 3/4 byte NAL prefixes, "+((length-writer.index.start+18)/19)+" truncation positions and repeat repairs");
        }
    }
}
