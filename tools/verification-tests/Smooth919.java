package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Smooth919 {
    static int n;
    static void check(boolean ok,String what){n++;if(!ok)throw new AssertionError(what);}
    static Policy.Candidate p(String name,int edge,int fps,boolean probe,boolean gpu){
        Policy.Candidate x=new Policy.Candidate();x.name=name;x.w=edge;x.h=edge*20/9;x.rate=fps;
        x.hardware=true;x.level=probe?0:2;x.probe=probe;x.rotated=gpu;return x;
    }
    public static void main(String[] args){
        // Timestamp admission must never synthesize extra frames or duplicate
        // PTS. It should preserve source-available frames at lower frequencies,
        // and regulate only genuine excess at a higher physical rate.
        for(int panel:new int[]{24,30,48,60,72,90,96,120,144,165,240}){
            for(int rate:new int[]{24,30,45,60,72,90,120,144,165,240}){
                Policy.SourceAdmission gate=new Policy.SourceAdmission(rate);
                long prev=0;int count=0;
                for(int i=0;i<panel*12;i++){
                    long stamp=1000000000L+i*1000000000L/panel;
                    if(gate.accept(stamp)){check(stamp>prev,"monotonic source PTS");prev=stamp;count++;}
                    check(!gate.accept(stamp),"duplicate never accepted");
                }
                check(Math.abs(count-Math.min(panel,rate)*12)<=2,"source-rate distribution "+panel+"/"+rate+": "+count);
            }
        }
        Policy.SourceAdmission gate=new Policy.SourceAdmission(90);
        check(gate.accept(1000000000L),"first actual sample");
        check(!gate.accept(1001000000L),"excess below target interval skipped");
        check(gate.accept(3000000000L),"long stall reanchors to actual sample");
        check(!gate.accept(3000500000L),"no post-stall synthetic burst");
        gate.reset();check(gate.accept(1000000000L),"reset after segment");
        gate.setRate(60);check(gate.accept(4000000000L),"changed rate reanchors");
        check(!gate.accept(4008333333L),"new target filters genuine excess");
        check(gate.accept(4016666667L),"new target accepts due sample");
        check(!Policy.swapCongested(120,2)&&!Policy.swapCongested(4,4)&&!Policy.swapCongested(120,9),"isolated or idle swaps not sustained contention");
        check(Policy.swapCongested(90,8)&&Policy.swapCongested(60,5),"measured swap contention");
        check(Policy.tailAwareStability(111,12,20,90,17,125,1000,20)<.85,"discarded long gaps still penalize moving profile");
        check(Policy.tailAwareStability(111,12,20,25,90,500,1000,40)==Policy.smoothStability(111,12,20),"idle-heavy clip cannot set false permanent pacing limit");
        check(Policy.shortMovingEvidence(120,120,88.9,83.7,429,5120000),"actual short report qualifies as temporary exact evidence");
        check(!Policy.shortMovingEvidence(120,120,88.9,83.7,300,3500000),"too short not learned");
        check(!Policy.shortMovingEvidence(120,120,88.9,30,429,12000000),"static-heavy clip not learned");
        check(!Policy.shortMovingEvidence(120,60,60,56,300,5000000),"low active refresh not a 120fps ceiling");
        Policy.Candidate gpu=p("gpu",864,120,false,true),direct60=p("direct60",720,60,false,false);
        Policy.Candidate h720=p("hd720",720,120,true,false),h864=p("hd864",864,120,true,false),low=p("480",480,120,true,false);
        List<Policy.Candidate> base=new ArrayList<>(Arrays.asList(gpu,direct60));
        List<Policy.Candidate> probes=new ArrayList<>(Arrays.asList(low,h864,h720));
        check(Policy.hdDiscovery(base,probes,120,0)==h720,"one low-pixel HD preview before GPU, not 480");
        h720.blockedMask=1;check(Policy.hdDiscovery(base,probes,120,0)==h864,"failed exact tuple skipped");h720.blockedMask=0;
        h720.unverifiedHardware=true;check(Policy.hdDiscovery(base,probes,120,0)==h864,"unverified hardware excluded");h720.unverifiedHardware=false;
        h864.benchImpact=true;check(Policy.hdDiscovery(base,probes,120,0)==h720,"harmful profile excluded");h864.benchImpact=false;
        check(Policy.hdDiscovery(base,probes,120,Policy.DIRECT_864)==h864,"manual 864 lock never tries 720");
        check(Policy.hdDiscovery(base,probes,60,0)==null,"no high rate startup speculation at 60");
        Policy.Candidate good=p("direct720",720,120,false,false);base.add(0,good);
        check(Policy.hdDiscovery(base,probes,120,0)==null,"known high-rate hardware direct not disturbed");
        check(Policy.hdDiscovery(base,probes,120,Policy.DIRECT_480)==null,"explicit 480 route preserved");
        check(!Policy.smoothSize(0,480,1066,1080,2400),"reference Smart HD never silently scales to 480");
        check(Policy.smoothCeiling(120,false,0,0)==120,"default high target preserved");
        check(Policy.smoothCeiling(120,false,0,60)==60,"optional same-size 60fps test");
        check(Policy.smoothCeiling(120,true,0,90)==60,"direct up-to-60 route stays capped");
        check(Policy.smoothCeiling(90,false,45,60)==45,"pressure guard beats manual limit");
        check(Policy.smoothCeiling(60,false,0,120)==60,"physical display ceiling unaffected");
        System.out.println("PASS "+n+" source admission, cadence and HD discovery assertions");
    }
}
