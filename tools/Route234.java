package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import java.io.*;
import java.nio.*;
public class Route234 {
 static void check(boolean v){if(!v)throw new AssertionError();}
 static Policy.Candidate route(boolean gpu,boolean useHevc){
   Policy.Candidate p=new Policy.Candidate(){boolean hevc(){return useHevc;}};
   p.hardware=true;p.configured=1;p.rotated=gpu;p.w=720;p.h=1600;p.rate=120;
   p.actualTail944=p.liveLong931=true;p.liveMeasured=111;p.liveStability=.95;p.bits=24000000;p.motion95=15;p.motion99=32;
   return p;
 }
 static boolean pick(Policy.Candidate a,Policy.Candidate b,boolean auto){
   return Policy.measuredRoute(Arrays.asList(a,b),a,auto)==b;
 }
 public static void main(String[]argv)throws Exception{
   Policy.Forecast f=new Policy.Forecast();
   check(!f.sample(Float.NaN)&&!f.sample(.86f)&&f.sample(.87f)&&f.sample(.80f)&&!f.sample(.71f));
   check(f.sample(1.1f)&&!f.sample(Float.POSITIVE_INFINITY)&&!f.sample(-1f));
   check(!Policy.recentForecast(999,1000)&&Policy.recentForecast(120999,1000)&&!Policy.recentForecast(121000,1000));
   Policy.Candidate a=route(true,false),b=route(false,true);
   check(pick(a,b,true)&&!pick(a,b,false));
   b.motion99=33;check(!pick(a,b,true));b.motion99=30;
   b.liveMeasured=110;check(!pick(a,b,true));b.liveMeasured=112;
   b.benchImpact=true;check(!pick(a,b,true));b.benchImpact=false;
   b.bits--;check(!pick(a,b,true));b.bits++;
   a.rotated=false;check(!pick(a,b,true));b.motion99=28;check(pick(a,b,true));
   b.actualTail944=false;check(!pick(a,b,true));b.actualTail944=true;
   System.out.println("PASS headroom hysteresis, unavailable readings, expiry and exact route selection");
   Random random=new Random(234);
   int picks=0;
   for(int i=0;i<100000;i++){
     b.w=720-(random.nextInt(3)==0?80:0);b.rate=random.nextBoolean()?120:90;
     b.motion95=8+random.nextInt(12);b.motion99=21+random.nextInt(25);
     b.liveMeasured=90+random.nextInt(31);b.bits=23000000+random.nextInt(3000000);
     b.liveStability=.93+random.nextDouble()*.07;
     if(pick(a,b,true)){
       check(b.w==a.w&&b.rate==a.rate&&b.liveMeasured>=a.liveMeasured&&b.liveStability>=a.liveStability&&b.bits>=a.bits&&b.motion95<=a.motion95&&b.motion99<=a.motion99);
       picks++;
     }
   }
   check(picks>0);System.out.println("PASS 100000 randomized comparisons with "+picks+" eligible changes");
   try(RandomAccessFile file=new RandomAccessFile("nal","rw")){
    Fragments.Config cfg=new Fragments.Config();cfg.w=720;cfg.h=1600;cfg.fps=120;cfg.video=new byte[32];
    Fragments.Track t=new Fragments(file.getChannel(),cfg,234).video;
    for(int k=0;k<1200;k++){
      int units=k==0?4096:1+random.nextInt(60);
      ByteArrayOutputStream input=new ByteArrayOutputStream(),output=new ByteArrayOutputStream();
      DataOutputStream expected=new DataOutputStream(output);
      for(int j=0;j<units;j++){
        if(random.nextBoolean())input.write(0);
        input.write(new byte[]{0,0,1});
        byte[] payload=new byte[k==0?128:1+random.nextInt(350)];
        random.nextBytes(payload);for(int z=0;z<payload.length;z++)if(payload[z]<2)payload[z]=3;
        input.write(payload);expected.writeInt(payload.length);expected.write(payload);
      }
      t.used=9;t.count=0;
      t.add(ByteBuffer.wrap(input.toByteArray()),true,0);
      check(Arrays.equals(Arrays.copyOfRange(t.data,9,t.used),output.toByteArray()));
      t.used=3;t.count=0;
      t.add(ByteBuffer.wrap(output.toByteArray()),false,10000);
      check(Arrays.equals(Arrays.copyOfRange(t.data,3,t.used),output.toByteArray()));
    }
    System.out.println("PASS 1200 mixed-prefix and 1200 length-prefixed samples including a 4096-unit sample");
   }
 }
}
