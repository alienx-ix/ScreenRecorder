package com.hakunaalabs.screenrecorder.prototype;
import java.nio.*;
import java.io.*;
import java.util.Random;
public final class Stalls244 {
 public static void main(String[] args)throws Exception{
  Random rng=new Random(244);
  File file=File.createTempFile("stall244",".bin");
  int frames=0, cases=0;
  try {
   for(int fps:new int[]{24,30,60,90,120,144,240})
   for(int depth:new int[]{1,3,8,15})
   for(boolean idle:new boolean[]{true,false}){
    Fragments.Config c=new Fragments.Config();
    c.w=320;c.h=180;c.hevc=true;c.video=new byte[24];c.reorderHintUs=100000;c.fps=fps;c.audio=new byte[]{17,(byte)144};
    // Structural timing test with synthetic access units. Decode is tested separately.
    try(FileOutputStream out=new FileOutputStream(file)){
     Fragments f=new Fragments(out.getChannel(),c,244);
     byte[] v={0,0,0,3,40,1,1};
     f.sample(false,true,0,ByteBuffer.wrap(v),0);v[4]=2;
     long t=0;
     for(int g=0;g<60;g++){
      long[] pts=new long[depth+1];int split=rng.nextInt(depth+1);
      for(int i=0;i<=depth;i++){
       t+=1000000/fps;
       if(i==split || (g%7==0 && i%3==0))t+=new long[]{180000,399999,500000,835000,2000000,5000000}[rng.nextInt(6)];
       pts[i]=t;
      }
      for(int j=-1;j<depth;j++){
       long now=t/1000;
       if(idle)f.idle(now+130);
       f.sample(false,false,pts[j<0?depth:j],ByteBuffer.wrap(v),now);frames++;
      }
      f.sample(true,false,t,ByteBuffer.wrap(new byte[]{1,2,3}),t/1000);
     }
     f.finish(t+1000000/fps);
     if(f.negativeVideoOffsets!=0)throw new AssertionError(fps+" depth="+depth+" idle="+idle+" negatives="+f.negativeVideoOffsets);
     cases++;
    }
   }
  }finally{file.delete();}
  System.out.println("PASS "+cases+" repeated-stall schedules, "+frames+" reordered samples, zero negative offsets");
 }
}
