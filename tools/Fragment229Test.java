package com.hakunaalabs.screenrecorder.prototype;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class Fragment229Test {
    static final long TOKEN=4902;
    static void check(boolean x){if(!x)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        if(args[0].equals("repair")){
            try(RandomAccessFile f=new RandomAccessFile("cut.mp4","rw")){
                long n=f.length();
                try{Fragments.repair(f.getChannel(),f.getChannel(),TOKEN+1);throw new AssertionError();}catch(IOException ok){}
                check(n==f.length());
                int count=Fragments.repair(f.getChannel(),f.getChannel(),TOKEN);
                check(count>0);
                check(Fragments.repair(f.getChannel(),f.getChannel(),TOKEN)==count);
            }
            return;
        }
        int fps=Integer.parseInt(args[1]);boolean sound=args[2].equals("1");
        byte[] data=Files.readAllBytes(Paths.get("input"));
        List<String> lines=Files.readAllLines(Paths.get("sizes"));
        byte[] audio=Files.readAllBytes(Paths.get("audio.aac"));
        Fragments.Config cfg=new Fragments.Config();
        cfg.hevc=args[0].equals("hevc");cfg.w=fps==30?480:640;cfg.h=fps==30?1066:360;cfg.fps=fps;cfg.angle=Integer.parseInt(args[3]);
        cfg.video=Fragments.config(cfg.hevc,Arrays.copyOf(data,Integer.parseInt(lines.get(0).split(",")[0])));
        if(sound)cfg.audio=new byte[]{0x11,(byte)0x90};
        try(FileOutputStream file=new FileOutputStream("test.mp4")){
            Fragments f=new Fragments(file.getChannel(),cfg,TOKEN);
            int off=0,i=0,j=0,aoff=0;
            long time=0;
            for(String line:lines){
                String[] parts=line.split(",");
                int n=Integer.parseInt(parts[0]);time=i*1000000L/fps;
                if(args.length>4&&args[4].equals("variable"))time+=i*237+((long)i/30)*20000;
                while(sound&&aoff<audio.length&&j*1024000000L/48000<=time){
                    int len=(audio[aoff+3]&3)*2048+(audio[aoff+4]&255)*8+((audio[aoff+5]>>5)&7);
                    f.sample(true,true,j*1024000000L/48000,ByteBuffer.wrap(audio,aoff+7,len-7),time/1000+100);
                    aoff+=len;j++;
                }
                f.sample(false,parts[1].contains("K"),time,ByteBuffer.wrap(data,off,n),time/1000+100);
                i++;off+=n;
                if(args.length>4&&args[4].equals("kill")&&i==fps*2+7)Runtime.getRuntime().halt(19);
            }
            check(data.length==off);
            f.finish(time+1000000L/fps);
            System.out.println("input "+data.length+" bytes, "+i+" samples, "+f.sequence+" fragments, file "+file.getChannel().size());
        }
    }
}
