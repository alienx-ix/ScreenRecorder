package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
public class Jitter252 {
 public static void main(String[] args){
  for(int gap:new int[]{16667,30000,33333}){
   Policy.Pacing p=new Policy.Pacing(60);Policy.Motion m=new Policy.Motion();
   long t=0;p.add(0,0);
   for(int s=0;s<12;s++){
    for(int i=0;i<60;i++){
     int g=i%10==0?gap:(int)Math.round((1000000./6-gap)/9);
     t+=g;p.add(t,t);m.gap(g);
    }
    m.sample(60,60);m.observeRefresh(60,60);
   }
   double st=Policy.sessionStability(m,p,true);
   if(Policy.sessionStability(m,p,false)!=Policy.tailAwareStability(m.fps(),m.timing.percentile(95),m.timing.percentile(99),p.fps(),p.distribution.percentile(95),p.distribution.percentile(99),p.intervals,p.over100))throw new AssertionError("other modes");
   Policy.Candidate x=new Policy.Candidate(),y=new Policy.Candidate();
   for(Policy.Candidate a:Arrays.asList(x,y)){a.hardware=true;a.name="test";a.rate=60;a.level=3;a.configured=0;}
   x.w=720;x.h=1600;y.w=864;y.h=1920;
   x.autoKnown934=x.autoFresh934=!Policy.uncertainMotion(m,p);x.autoMotion934=m.fps();x.autoFull934=p.fps();x.autoStability934=st;
   boolean trial=Policy.autoNext944(x,Arrays.asList(x,y),Collections.emptyList(),60)==y;
   System.out.printf(Locale.ROOT,"%d us, %d/%d, %.4f fps, warning=%b stability=%.4f higherTrial=%b%n",gap,p.gaps,p.intervals,p.fps(),m.uneven60(),st,trial);
   if(args.length==0 && (trial!=(gap==16667)||m.uneven60()==trial||p.intervals!=720||p.gaps!=(trial?0:72)))throw new AssertionError();
  }
 }
}
