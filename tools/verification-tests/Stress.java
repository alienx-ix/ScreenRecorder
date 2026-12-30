package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
public class Stress {
 static long checks;
 static void check(boolean x,String label){checks++;if(!x)throw new AssertionError(label);}
 static final Random R=new Random(990);
 static Policy.Candidate c(){
  final boolean hevc=R.nextBoolean();
  Policy.Candidate p=new Policy.Candidate(){boolean hevc(){return hevc;}};
  int[] edges={480,540,640,720,864,960,1080,1440}; int[] rates={24,30,45,60,72,90,120,144};
  p.w=edges[R.nextInt(edges.length)];p.h=(int)(p.w*2.2);p.nominalEdge=p.w;p.rate=rates[R.nextInt(rates.length)];p.name="codec"+R.nextInt(6);
  p.hardware=R.nextBoolean();p.rotated=p.hardware&&R.nextBoolean();p.probe=p.hardware&&!p.rotated&&R.nextBoolean();p.level=R.nextInt(4)-1;
  p.preferred=R.nextBoolean()?R.nextInt(3):-1;p.configured=R.nextBoolean()?R.nextInt(3):-1;
  p.pinned=p.preferred>=0&&R.nextBoolean();p.lowImpact=R.nextBoolean();p.benchImpact=R.nextBoolean();
  p.liveFactor=.55+R.nextDouble()*.53;p.benchFactor=.5+R.nextDouble()*.5;p.qualityRatio=.25+R.nextDouble()*.75;
  p.benchKnown=R.nextBoolean();p.benchRetention=.5+R.nextDouble()*.5;p.benchJank=R.nextDouble()*.2;
  p.liveMeasured=R.nextBoolean()?p.rate*(.45+R.nextDouble()*.55):0;p.benchFps=R.nextBoolean()?p.rate*(.5+R.nextDouble()*.5):0;p.pathFps=R.nextBoolean()?p.rate*.8:0;
  return p;
 }
 public static void main(String[] args)throws Exception{
  for(int hz=24;hz<=240;hz++){
   for(int target:new int[]{0,24,30,45,60,90,120,144,240}){
    int cap=Math.min(hz,target==0?hz:target), previous=1000;
    int[] rates=Policy.rates(hz,target);
    check(rates[0]==cap,"rate ceiling");
    for(int rate:rates){check(rate>0&&rate<=cap&&rate<previous,"rate order");previous=rate;}
   }
  }
  long n=checks;System.out.println("PASS "+n+" rate-ladder assertions (24-240 Hz)");
  for(int mode=0;mode<3;mode++){
   final int m=mode;
   for(int i=0;i<200;i++){
    int hz=new int[]{60,90,120,144}[i%4];int codec=i%3;
    Comparator<Policy.Candidate> cmp=(a,b)->m==0?Policy.compareAuto(a,b,codec,1080,hz):m==1?Policy.compareSmooth(a,b,codec,1080,hz):Policy.compareResolution(a,b,codec,hz);
    List<Policy.Candidate> list=new ArrayList<>();for(int j=0;j<32;j++)list.add(c());
    Collections.sort(list,cmp);
    for(int a=0;a<32;a++)for(int b=a;b<32;b++){
     int ab=cmp.compare(list.get(a),list.get(b)),ba=cmp.compare(list.get(b),list.get(a));
     check(ab<=0&&Integer.signum(ab)==-Integer.signum(ba),"comparator ordered / antisymmetric m="+m);
    }
   }
  }
  System.out.println("PASS "+(checks-n)+" randomized ranking-order assertions across Auto/Smooth/Quality");n=checks;
  // Plan-level route preference is deliberately separate from total sort.
  for(int i=0;i<1000;i++){
   int hz=new int[]{60,90,120,144}[i%4];
   List<Policy.Candidate> order=new ArrayList<>();
   for(int j=0;j<32;j++){Policy.Candidate p=c();p.unverifiedHardware=R.nextBoolean()&&R.nextBoolean();
       p.compatibilityHint=R.nextBoolean();p.liveStability=.60+R.nextDouble()*.4;order.add(p);}
   order.sort((a,b)->Policy.compareSmooth(a,b,0,1080,hz));
   Policy.Candidate lead=order.get(0),expected=null;
   for(Policy.Candidate q:order)if(Policy.smoothDirectEligible(q,hz)){expected=q;break;}
   Set<Policy.Candidate> before=new HashSet<>(order);
   Policy.Candidate selected=Policy.chooseDirect(order,hz);
   check((selected==null)==(expected==null),"eligible path not lost");
   if(selected!=null && selected!=expected){
       check(Policy.smoothDirectEligible(selected,hz),"no unsafe promotion");
       check(hz>60 && expected.rate>60 && selected.rate>60,"high refresh only");
       double ratio=Policy.sustainableRate(selected)/Policy.sustainableRate(expected);
       check(selected.edge()>expected.edge() && selected.rate==expected.rate,"only a sharper same-target profile can replace the lead");
       check(ratio>=.96-1e-8 && selected.liveStability>=.90,"speed and stability threshold");
       check(selected.qualityRatio>=expected.qualityRatio*.95,"available bitrate guard");
       check(expected.liveMeasured<=0 || expected.liveStability<.94 || selected.liveMeasured>0,"protect proven motion");
   }
   boolean proven=selected!=null&&Policy.smoothGpuWin(lead,selected);
   Policy.smoothOrder(order,hz);
   check(order.size()==32&&new HashSet<>(order).equals(before),"plan preserves candidate set");
   if(expected!=null&&!proven)check(order.get(0)==selected,"selected direct, never cooldown");
   if(proven)check(order.get(0)==lead,"preserve measured GPU advantage");
   List<Policy.Candidate> attempts=Policy.smoothAttempts(order,false);
   check(attempts.size()<=12&&new HashSet<>(attempts).size()==attempts.size(),"bounded unique fallback attempts");
   check(before.containsAll(attempts),"no fabricated profiles");
   boolean direct=false,gpu=false,tryDirect=false,tryGpu=false;
   for(Policy.Candidate p:order)if(p.hardware){if(p.rotated)gpu=true;else direct=true;}
   for(Policy.Candidate p:attempts)if(p.hardware){if(p.rotated)tryGpu=true;else tryDirect=true;}
   check(!direct||tryDirect,"direct compatibility fallback retained");
   check(!gpu||tryGpu,"GPU compatibility fallback retained");
  }
  System.out.println("PASS "+(checks-n)+" randomized Smooth route and fallback assertions");n=checks;
  for(int i=0;i<10000;i++){
   int w=2*(240+R.nextInt(1000)),h=2*(300+R.nextInt(1600)),rate=24+R.nextInt(217);
   int avc=Policy.bitrate(w,h,rate,false,false),hevc=Policy.bitrate(w,h,rate,true,false);
   check(avc>=hevc&&hevc>=2000000&&avc<=160000000,"bitrate bounds");
   check(Policy.bitrate(w,h,rate,false,true)>=avc,"quality floor AVC");
   check(Policy.bitrate(w,h,rate,true,true)>=hevc,"quality floor HEVC");
   check(Policy.bitrate(w,h,rate+1,false,false)>=avc,"bitrate cadence monotonic");
  }
  System.out.println("PASS "+(checks-n)+" bitrate model assertions");n=checks;
  for(int target:new int[]{24,30,60,90,120,144,165,240}){
   Policy.Pacing p=new Policy.Pacing(target);
   for(int i=0;i<=target*35;i++){long stamp=i*1000000L/target;p.add(stamp,stamp+2000);}
   check(p.sustained()&&p.outOfOrder==0&&p.gaps==0,"steady 35s "+target);
   check(Math.abs(p.fps()-target)<.01,"exact cadence");
   p.resetSegment();p.add(50000000,50002000);
   check(p.gaps==0,"pause gap not counted");
   p.add(51000000,51002000);check(p.gaps==1&&!p.sustained(),"freeze detected");
   p.add(50900000,51003000);check(p.outOfOrder==1,"reordered timestamp");
   Policy.Timeline t=new Policy.Timeline();long prev=-1;
   for(int s=0;s<5;s++){
    long start=10000000L*s+1000000L;
    for(int i=0;i<target*2;i++){
     long pts=t.mapOutput(start+i*1000000L/target,s*2000000L,start+i*1000000L/target+2000,i==0,true);
     check(pts>prev&&pts>=0,"monotonic across pause");prev=pts;
    }
   }
  }
  Policy.AudioClock audio=new Policy.AudioClock();long prev=-1;
  for(int i=0;i<48000;i++){long active=(i+1)*1024*1000000L/48000L; long pts=audio.next(active,1024);check(pts>prev,"audio clock monotonic");prev=pts;}
  System.out.println("PASS "+(checks-n)+" frame-pacing/timeline/AAC-clock assertions");n=checks;
  for(int run=0;run<8;run++){
   Writer writer=new Writer(null,true); writer.videoFormat=new android.media.MediaFormat();writer.audioFormat=new android.media.MediaFormat();Check.put(writer,false,0,1400);Check.put(writer,true,0,128);writer.start();
   for(int i=0;i<200&&!writer.started;i++)Thread.sleep(5);check(writer.started&&!writer.videoOnly,"initial A/V tracks started");
   AtomicReference<Throwable> error=new AtomicReference<>();
   Thread a=new Thread(()->{try{for(int i=1;i<2400;i++)Check.put(writer,true,i,128+(i%11)*16);}catch(Throwable t){error.set(t);}});
   Thread v=new Thread(()->{try{for(int i=1;i<2400;i++)Check.put(writer,false,i,1400+(i%23)*512);}catch(Throwable t){error.set(t);}});
   a.start();v.start();a.join(10000);v.join(10000);
   check(!a.isAlive()&&!v.isAlive()&&error.get()==null,"producer completion "+error.get());
   check(writer.finishWithin(24000000,5000),"finish within timeout");
   check(!writer.isAlive()&&writer.saved&&writer.error.isEmpty(),"mux completion");
   check(writer.videoCount==2400&&writer.audioCount==2400,"all simultaneous packets saved: "+writer.videoCount+"/"+writer.audioCount);
   check(writer.peakBytes<=Writer.MAX_BYTES&&writer.highWater<=Writer.COUNT,"queue bounds");
  }
  System.out.println("PASS "+(checks-n)+" concurrent writer assertions; 38,400 total simulated packets (not device encoding)");
  for(int i=0;i<10;i++){
   Writer idle=new Writer(null,false);idle.videoFormat=new android.media.MediaFormat();
   Check.put(idle,false,0,1800);idle.start();
   for(int j=0;j<200&&!idle.started;j++)Thread.sleep(5);
   check(idle.started,"idle muxer started");
   Thread.sleep(20);
   long begin=System.nanoTime();
   check(idle.finishWithin(900000,3000),"idle finish");
   check(idle.videoCount==1&&idle.audioCount==0&&idle.active==0&&idle.saved,"no marker as frame");
   System.out.println("Idle writer stop "+(System.nanoTime()-begin)/1000+" us");
  }
  System.out.println("TOTAL "+checks+" expanded assertions");
 }
}
