package com.hakunaalabs.screenrecorder.studio;
import java.util.*;

public final class Checks251 {
    static int checks;
    static void expect(boolean pass,String why){
        checks++;
        if(!pass)throw new AssertionError(why);
    }
    static void evidence(){
        for(int flags=0;flags<128;flags++)for(int heat=-1;heat<=6;heat++){
            boolean ok=Policy.cleanAuto((flags&1)==0,(flags&2)!=0,(flags&4)!=0,
                (flags&8), (flags&16)==0,heat,(flags&32)!=0,(flags&64)==0);
            expect(ok==(flags==0&&heat>=0&&heat<=1),"auto "+flags+" heat "+heat);
        }
    }
    static void edges(){
        for(int rate=60;rate<=240;rate++){
            Policy.Pacing p=new Policy.Pacing(rate);
            long threshold=Math.max(50000,(4000000+rate-1)/rate);
            long time=0,expected=0;
            p.add(0,0);
            for(int k=-150;k<=150;k++){
                long dt=threshold+k;
                time+=dt;p.add(time,time);
                if(k>=0)expected++;
                expect(p.stalls==expected,"edge "+rate+" "+dt);
            }
            p.resetSegment();p.add(time+900000,time+900000);
            expect(p.stalls==expected,"pause");
        }
    }
    static void motion(int rate,int delay,int seconds,int stride,boolean skip,boolean warn){
        Policy.Motion m=new Policy.Motion();Policy.Pacing p=new Policy.Pacing(rate);
        long t=0;p.add(t,t);
        for(int s=0;s<seconds;s++){
            for(int i=1;i<=rate;){
                long g=Math.round(i*1e6/rate)-Math.round((i-1)*1e6/rate);
                if(delay>0&&s%stride==1&&i==1){g=delay;i+=Math.round(delay*rate/1e6)-1;}
                i++;t+=g;p.add(t,t);m.gap(g);
            }
            m.sample(rate,rate);m.observeRefresh(rate,rate);
        }
        boolean uncertain=Policy.uncertainMotion(m,p);
        expect(uncertain==skip,"skip "+rate+" "+delay);
        expect((rate==60&&m.uneven60())==warn,"warning "+rate+" "+delay);
        if(seconds<15)return;
        double stability=Policy.tailAwareStability(m.fps(),m.timing.percentile(95),m.timing.percentile(99),
            p.fps(),p.distribution.percentile(95),p.distribution.percentile(99),p.intervals,p.over100);
        Policy.Candidate x=new Policy.Candidate(),y=new Policy.Candidate();
        for(Policy.Candidate a:Arrays.asList(x,y)){
            a.hardware=true;a.name="test";a.rate=rate;a.level=3;a.configured=0;
        }
        x.w=720;x.h=1600;y.w=864;y.h=1920;
        x.autoKnown934=x.autoFresh934=!uncertain;
        x.autoFull934=p.fps();x.autoMotion934=m.fps();x.autoStability934=stability;
        boolean trial=Policy.autoNext944(x,Arrays.asList(x,y),Collections.emptyList(),rate)==y;
        expect(trial!=skip,"trial "+rate+" "+delay);
        System.out.printf(Locale.ROOT,"%d fps, injected %d us, %.2f fps, skip=%b, trial=%b, warning60=%b%n",
            rate,delay,p.fps(),uncertain,trial,rate==60&&m.uneven60());
    }
    public static void main(String[] args){
        evidence();edges();
        for(int rate:new int[]{60,90,120,144,165,240}){
            motion(rate,0,30,4,false,false);
            motion(rate,66667,30,4,true,rate==60);
        }
        motion(60,66666,30,4,false,false);
        motion(60,66667,30,100,false,false);
        motion(60,66667,6,4,true,false);
        motion(60,180000,30,4,true,false);
        Policy.Motion m=new Policy.Motion();
        for(int s=0;s<30;s++){m.gap(1000000);m.sample(60,60);}
        expect(!m.uneven60(),"static");
        for(int s=0;s<12;s++){
            for(int i=0;i<40;i++)m.gap(i%2==0?33333:16667);
            m.sample(60,60);
        }
        expect(m.uneven60(),"repeated misses in qualifying windows");
        System.out.println("PASS "+checks+" targeted checks");
    }
}
