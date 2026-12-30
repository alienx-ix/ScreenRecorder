package com.hakunaalabs.screenrecorder.prototype;
import java.util.Arrays;
public class StopProbe {
 public static void main(String[] args)throws Exception {
    long[] times=new long[15];
    for(int i=0;i<times.length;i++){
      Writer w=new Writer(null,false);w.videoFormat=new android.media.MediaFormat();
      Check.put(w,false,0,1800);w.start();
      for(int j=0;j<200&&!w.started;j++)Thread.sleep(5);
      Thread.sleep(20);
      long start=System.nanoTime();
      if(!w.finishWithin(900000,3000)||w.videoCount!=1||w.audioCount!=0||!w.saved||w.active!=0)throw new AssertionError();
      times[i]=(System.nanoTime()-start)/1000;
    }
    Arrays.sort(times);
    System.out.println(args[0]+" idle finish microseconds "+Arrays.toString(times)+" median "+times[7]);
 }
}
