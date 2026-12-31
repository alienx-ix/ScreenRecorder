package com.hakunaalabs.screenrecorder.prototype;
import java.nio.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
final class Checks239 {
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    static void durations(boolean audio)throws Exception{
        Path path=Paths.get("repair.mp4");
        try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"rw")){
            f.setLength(0);
            Fragments.Config c=new Fragments.Config();c.video=new byte[18];c.w=1080;c.h=2400;c.fps=60;
            if(audio)c.audio=new byte[]{0x11,(byte)0x90};
            Fragments w=new Fragments(f.getChannel(),c,239);
            for(int i=0;i<=60;i++){
                w.sample(false,i%30==0,i*1000000L/60,ByteBuffer.wrap(new byte[]{0,0,0,1,101,11,22}),i*1000/60);
                if(audio)w.sample(true,true,i*1000000L/60,ByteBuffer.wrap(new byte[]{1,2,3}),i*1000/60);
            }
            w.idle(3000);long hold=10000000L;w.finish(hold);
            byte[] complete=Files.readAllBytes(path);
            Fragments.Index idx=w.index;
            check(idx.count==3,"index");
            int start=idx.start-40-12*idx.count;
            for(int i=0;i<=8;i++){
                f.setLength(complete.length-i);
                for(int round=0;round<2;round++){
                    check(Fragments.repair(f.getChannel(),f.getChannel(),239)==w.sequence,"count");
                    check(Arrays.equals(complete,Files.readAllBytes(path)),"idempotent hold");
                }
            }
            int[] bad={idx.movie,idx.duration,idx.trackFields[0],idx.trackFields[1],start+12,start+40,start+44,start+68,start+72};
            for(int offset:bad){
                byte[] damaged=complete.clone();damaged[offset]^=1;
                f.seek(0);f.write(damaged);
                Fragments.repair(f.getChannel(),f.getChannel(),239);
                f.seek(idx.movie);long after=f.readLong();
                check(after>=1000000L&&after<1100000L,"bad metadata "+offset+" duration "+after);
            }
            for(long end:new long[]{idx.pos[1],idx.pos[2],w.validEnd-1}){
                f.seek(0);f.write(complete);f.setLength(end);
                int n=Fragments.repair(f.getChannel(),f.getChannel(),239);
                f.seek(idx.movie);check(n>0&&n<w.sequence&&f.readLong()<hold,"torn media");
            }
            System.out.println("PASS static hold, duplicate repair, torn trailers, damaged headers and truncated mdat, audio="+audio);
        }
    }
    static void cadence(int fps,int seconds,int gap,boolean skip){
        Policy.Pacing p=new Policy.Pacing(fps);
        Policy.Motion m=new Policy.Motion();
        long t=0;p.add(0,0);
        for(int i=0;i<seconds;i++){
            long end=(i+1)*1000000L;
            for(int k=0;t+1000000/fps<=end;k++){
                long dt=(gap!=0&&i%5>=3&&k==fps/3)?gap:1000000/fps;
                t+=dt;p.add(t,t);m.gap(dt);
            }
            m.sample(fps,fps);
        }
        check(Policy.uncertainMotion(m,p)==skip,"timing "+fps+" "+seconds+" "+gap);
    }
    public static void main(String[] args)throws Exception{
        durations(false);durations(true);
        for(int fps:new int[]{60,90,120,144,165,240})for(int s:new int[]{6,10,20,60}){
            for(int gap:new int[]{80000,99999,100000,100001,108333,508333})cadence(fps,s,gap,true);
            for(int gap:new int[]{0,25000,33000})cadence(fps,s,gap,false);
        }
        Policy.Pacing p=new Policy.Pacing(120);
        p.add(0,0);p.add(100000,100000);p.resetSegment();p.add(900000,900000);
        check(!Policy.uncertainMotion(new Policy.Motion(),p),"one gap and pause");
        System.out.println("PASS 216 cadence simulations, single gap and pause");
    }
}
