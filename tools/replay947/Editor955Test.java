package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
import static com.hakunaalabs.screenrecorder.studio.CustomEditor955.*;
import static com.hakunaalabs.screenrecorder.studio.CustomMatrix950.*;
public class Editor955Test {
    static int count;
    static void expect(boolean b){if(!b)throw new AssertionError("Failed "+count);count++;}
    public static void main(String[] args){
        for(int edge:new int[]{360,480,600,720,800,1080,1220,1440,2160})
        for(int hz:new int[]{60,72,80,90,96,100,119,120,144,165,240})
        for(int f=0;f<4;f++){
            int[] raw=f==0?Profiles.SIZES:f==1?Profiles.RATES:f==2?new int[]{0,1,2}:Profiles.MBPS;
            for(int sel:raw){
                if(f==0&&sel>edge||f==1&&sel>hz)continue;
                List<Integer> small=choices(f,edge,hz,sel,false),full=choices(f,edge,hz,sel,true);
                expect(small.contains(sel)&&small.size()<=3&&full.containsAll(small));
                int max=f==0?edge:f==1?hz:Integer.MAX_VALUE;
                for(int v:raw)if(v<=max)expect(full.contains(v)||v==0&&full.contains(max)||v==max&&full.contains(0));
                if(f<2)expect(Collections.max(full)<=max&&!(full.contains(0)&&full.contains(max)));
            }
        }
        android.content.Context c=AutoOptions947.context();
        Profiles.Screen d=new Profiles.Screen(c);
        Profiles.Settings s=new Profiles.Settings(c);
        s.mode=Profiles.CUSTOM;s.side=720;s.fps=120;s.mbps=16;s.codec=1;
        expect(preview(d,s).contains("720 × 1600")&&preview(d,s).contains("120 MB/min"));
        expect(Arrays.equals(suggestion(d,s,Collections.emptyList()),new int[]{3,0}));
        List<Entry> h=Arrays.asList(new Entry(480,60,1,16,1,1),new Entry(720,120,2,16,0,1),new Entry(640,120,1,16,1,1));
        expect(Arrays.equals(suggestion(d,s,h),new int[]{0,640}));
        expect(s.side==720&&s.fps==120&&s.mbps==16&&s.codec==1);
        s.side=0;s.fps=0;s.mbps=0;s.codec=0;
        expect(preview(d,s).contains("1080 × 2400")&&preview(d,s).contains("120 fps"));
        expect(Arrays.equals(suggestion(d,s,h),new int[]{0,720}));
        for(int i=-20;i<200;i++)expect(parse(""+i)==(i>0&&i<=160?i:0));
        expect(parse("")==0&&parse("bad")==0);
        Entry original=new Entry(720,120,1,16,1,1);
        expect(alternative(original,h,"").side==640);
        expect(alternative(original,Arrays.asList(original,h.get(1)),"")==null);
        expect(status(h.get(2),h.get(2).id()).equals("Recorded well"));
        expect(status(h.get(1),"").equals(""));
        expect(status(new Entry(720,60,1,0,0,System.currentTimeMillis()),"").equals("Recently failed"));
        remember(c,d,s);
        expect(lastGood(c,d,s).equals(tuple(d,s).id()));
        s.audio=2;expect(lastGood(c,d,s).equals(""));
        for(int side:new int[]{0,480,640,720,864,1080})for(int rate:new int[]{0,60,90,120})
        for(int codec:new int[]{0,1,2})for(int bits:new int[]{0,1,16,160}){
            s.side=side;s.fps=rate;s.codec=codec;s.mbps=bits;
            Entry base=tuple(d,s);Set<String> ids=new HashSet<>();
            List<Profiles.Settings> all=CustomScan958.queue(d,s);
            expect(tuple(d,all.get(0)).same(base));
            for(Profiles.Settings opt:all)expect(opt!=s&&ids.add(tuple(d,opt).id())&&Profiles.basicCustom(opt,d));
            for(int field=0;field<3;field++)for(int v:choices(field,1080,120,field==0?side:field==1?rate:codec,true)){
                Profiles.Settings x=new Profiles.Settings(s);
                if(field==0)x.side=v;else if(field==1)x.fps=v;else x.codec=v;
                expect(ids.contains(tuple(d,x).id()));
            }
            expect(s.side==side&&s.fps==rate&&s.codec==codec&&s.mbps==bits);
        }
        long now=100000000L;
        for(int code=0;code<=3;code++){
            Entry e=new Entry(720,120,1,16,code,now-1);
            expect(CustomScan958.cached(e,now)==code);
            expect(CustomScan958.cached(e,now+120000)==(code==0?3:code));
            expect(CustomScan958.cached(e,now+86400000)==3);
            expect(CustomScan958.cached(e,now-10)==3);
            for(int i=0;i<4;i++)expect((CustomScan958.delay(code,i)>0)==(code==3&&i<2));
        }
        Entry auto=new Entry(720,120,0,0,1,1),oldFixed=new Entry(720,120,2,2,1,1);
        expect(alternative(auto,Arrays.asList(oldFixed),oldFixed.id())==null);
        expect(Policy.bitrate(720,1600,120,true,true)>Policy.bitrate(720,1600,60,true,true));
        expect(Policy.bitrate(720,1600,120,true,true)<Policy.bitrate(720,1600,120,false,true));
        int beforeBatch=count;
        for(String scope:new String[]{"a","b",null})for(String tuple:new String[]{"x","y",null})
        for(String nextScope:new String[]{"a","b",null})for(String nextTuple:new String[]{"x","y",null})
            expect(CustomScan958.samePicker(scope,tuple,nextScope,nextTuple)==
                (scope!=null&&tuple!=null&&scope.equals(nextScope)&&tuple.equals(nextTuple)));
        for(int batch=1;batch<=5;batch++)for(int incomplete=0;incomplete<=16;incomplete++)
        for(int settled=0;settled<=16;settled++)for(boolean exhausted:new boolean[]{false,true})
        for(boolean hot:new boolean[]{false,true})
            expect(CustomScan958.continuePicker(batch,incomplete,settled,exhausted,hot)==
                (batch<3&&incomplete>0&&settled>0&&exhausted&&!hot));
        // Model a cold picker with 13 exact choices requiring 12 attempts each;
        // prior build stops after four; continuing consumes only unresolved entries.
        int remainingOptions=13;
        for(int batch=1;batch<=3;batch++){
            int settled=Math.min(remainingOptions,48/12);remainingOptions-=settled;
            boolean next=CustomScan958.continuePicker(batch,remainingOptions,settled,true,false);
            expect(next==(batch<3&&remainingOptions>0));
        }
        expect(remainingOptions==1); // Continue button resumes without a relaunch.
        System.out.println("PASS "+(count-beforeBatch)+" bounded first-open picker continuation assertions");
        System.out.println("PASS Custom editor "+count+" assertions");
    }
}
