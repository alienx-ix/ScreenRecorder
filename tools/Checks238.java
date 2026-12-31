package com.hakunaalabs.screenrecorder.prototype;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

final class Checks238 {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void clip(int seconds,boolean interrupted){
        Policy.Motion m=new Policy.Motion();
        Policy.Pacing p=new Policy.Pacing(120);
        Policy.CaptureCadence c=new Policy.CaptureCadence();
        long t=0;p.add(0,0);
        for(int i=0;i<seconds;i++){
            int n=interrupted&&i%5>=3?60:120;
            for(int j=0;j<n;j++){
                int dt=n==60&&j==30?508333:8333;
                t+=dt;m.gap(dt);p.add(t,t);
            }
            m.observeRefresh(120,120);m.sample(120,120);c.add(n);
        }
        check(Policy.uncertainMotion(m,p)==interrupted);
        if(seconds<=10&&interrupted)check(!m.ready()&&Policy.shortMovingEvidence(120,120,c.peak,p.fps(),p.intervals,p.totalUs));
        System.out.println("PASS "+seconds+"s gaps="+p.over100+" skip="+Policy.uncertainMotion(m,p));
    }
    static void panel(int target,int initialLow,int high,int lateLow,boolean expected){
        Policy.Motion m=new Policy.Motion();
        for(int i=0;i<initialLow;i++)m.observeRefresh(target,60);
        for(int i=0;i<high;i++)m.observeRefresh(target,target);
        for(int i=0;i<lateLow;i++)m.observeRefresh(target,0);
        check(m.sustainedRefresh()==expected);
    }
    static void footer()throws Exception{
        Fragments.Config cfg=new Fragments.Config();cfg.w=640;cfg.h=360;cfg.fps=60;cfg.video=new byte[18];
        Path path=Paths.get("test.mp4");
        try(RandomAccessFile file=new RandomAccessFile(path.toFile(),"rw")){
            Fragments f=new Fragments(file.getChannel(),cfg,238);
            byte[] packet={0,0,0,1,101,24,31,52};
            for(int i=0;i<360;i++)f.sample(false,i%120==0,i*1000000L/60,ByteBuffer.wrap(packet),i*1000L/60);
            f.finish(6000000);
            byte[] full=Files.readAllBytes(path);
            check(full.length==f.validEnd+8);
            for(int i=0;i<=8;i++){
                file.setLength(f.validEnd+i);
                check(Fragments.repair(file.getChannel(),file.getChannel(),238)==f.sequence);
                check(Arrays.equals(full,Files.readAllBytes(path)));
            }
        }
        System.out.println("PASS missing, partial and complete trailer repair with exact bytes");
    }
    public static void main(String[] args)throws Exception{
        for(int n:new int[]{6,10,20,60}){clip(n,true);clip(n,false);}
        for(int rate:new int[]{90,120,144,165,240}){
            panel(rate,2,8,0,true);panel(rate,1,9,1,true);panel(rate,0,8,2,false);
            panel(rate,2,7,0,false);panel(rate,4,8,0,false);panel(rate,20,0,0,false);
            panel(rate,0,9,1,true);panel(rate,0,17,3,false);
        }
        panel(60,0,8,0,true);
        System.out.println("PASS 41 refresh simulations including 60 to 120 Hz, late drops and missing samples");
        footer();
    }
}
