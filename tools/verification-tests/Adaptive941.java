package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public class Adaptive941 {
    static int n;
    static void verify(boolean ok){if(!ok)throw new AssertionError("failed "+n);n++;}
    static Policy.Candidate profile(int side,int rate){
        Policy.Candidate p=new Policy.Candidate();p.name="avc";p.nominalEdge=p.w=side;p.h=side*20/9;
        p.rate=rate;p.level=2;p.hardware=true;return p;
    }
    public static void main(String[] args){
        verify(Policy.fresh941(44999,"same","same"));
        verify(!Policy.fresh941(45000,"same","same"));
        verify(!Policy.fresh941(1,"landscape","portrait"));
        verify(!Policy.fresh941(-1,"x","x"));
        verify(Policy.load941(0,true,false)==1&&Policy.load941(0,false,true)==1);
        verify(Policy.load941(1,false,false)==0&&Policy.load941(3,true,true)==2);
        verify(Policy.autoSize941(0,864,1920,1080,2400,1080));
        verify(Policy.autoSize941(1,2400,1080,2400,1080,1080));
        verify(!Policy.autoSize941(0,1080,2400,1080,2400,720));
        verify(!Policy.autoSize941(0,1080,1920,1080,2400,1080));
        verify(Policy.detailBits941(1080,2400,60,false)==33592320);
        verify(Policy.detailBits941(1080,2400,60,true)==24261120);
        Policy.Candidate hd=profile(720,120),tiny=profile(480,120),full=profile(1080,60),mid=profile(864,60);
        verify(Policy.balanced941(Arrays.asList(tiny,full),120)==full);
        verify(Policy.balanced941(Arrays.asList(tiny,hd,mid),60)==mid);
        full.benchImpact=true;
        verify(Policy.balanced941(Arrays.asList(full,mid),120)==mid);
        Policy.Candidate slow=profile(1080,40);
        verify(Policy.qualityOrder941(slow,full,60)<0);
        full.benchImpact=false;full.liveMeasured=35;full.liveStability=.72;
        verify(Policy.qualityOrder941(slow,full,60)<0);
        verify(Policy.qualityOrder941(full,hd,60)<0);
        full.liveMeasured=0;full.liveStability=1;
        verify(Policy.qualityOrder941(full,slow,60)<0);
        for(int display:new int[]{480,600,720,800,864,900,1080,1200,1440,2160})
        for(int hz:new int[]{24,30,50,60,75,90,120,144,165,240})
        for(int tier=0;tier<=2;tier++){
            int edge=Policy.autoEdge941(display,0,tier);
            int cap=Policy.ceiling941(hz,tier,false,0);
            verify(cap<=hz&&cap<=(tier==2?30:tier==1?60:240));
            verify(Policy.ceiling941(hz,tier,true,0)<=60);
            verify(Policy.ceiling941(hz,tier,false,40)<=40);
            List<Policy.Candidate> all=new ArrayList<>();
            for(int e:Policy.autoSizes941(display,edge)){
                verify(e<=display&&e<=edge);
                for(int r:Policy.rates(hz,cap))all.add(profile(e,r));
            }
            Policy.Candidate pick=Policy.balanced941(all,cap);
            if(display>=720){
                verify(pick!=null&&pick.edge()>=720&&pick.rate<=cap);
                List<Policy.Candidate> tries=Policy.retries941(all,pick);
                verify(tries.size()<=12&&new HashSet<>(tries).size()==tries.size()&&tries.get(0)==pick);
            }else verify(pick==null);
        }
        System.out.println("PASS "+n+" adaptive launch, HD, load, quality and fallback checks");
    }
}
