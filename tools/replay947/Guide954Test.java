package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
import android.content.Context;
import static com.hakunaalabs.screenrecorder.prototype.CustomMatrix950.*;
public class Guide954Test {
 static int n;
 static void check(boolean result){if(!result)throw new AssertionError("check "+n);n++;}
 public static void main(String[] args){
  Context c=AutoOptions947.context();AutoOptions947.data.clear();
  Profiles.Screen screen=new Profiles.Screen(c);
  Profiles.Settings s=new Profiles.Settings(c);
  s.mode=Profiles.CUSTOM;s.side=1080;s.fps=120;s.codec=1;s.mbps=0;
  int[] calls={0};
  Check probe=(q,b,stop)->{
    check(b.take());calls[0]++;
    return q.side==1080&&q.fps>60?CustomCheck947.UNAVAILABLE:CustomCheck947.SETUP;
  };
  Map<String,Entry> result=CustomGuide954.quick(c,screen,s,new CustomCheck947.Budget(12000,24),()->false,probe,(q,t,k)->check(k<=t));
  check(calls[0]<=15);check(result.size()==calls[0]);
  check(s.side==1080&&s.fps==120&&s.codec==1&&s.mbps==0);
  check(!CustomGate951.mayRecord(result.values(),tuple(screen,s)));
  Map<String,Entry> choices=CustomGuide954.picks(result.values(),1080,120);
  check(choices.size()==2);check(choices.get("Balanced").side==720);
  check(choices.get("Fine detail").side==1080);
  for(Entry e:choices.values())check(e.confirmed()&&CustomGate951.mayRecord(result.values(),e));
  int prior=calls[0];
  CustomGuide954.quick(c,screen,s,new CustomCheck947.Budget(12000,24),()->false,probe,(q,t,k)->{});
  check(calls[0]==prior);
  AutoOptions947.data.clear();
  check(CustomGuide954.quick(c,screen,s,new CustomCheck947.Budget(12000,24),()->true,probe,(q,t,k)->{}).isEmpty());
  check(CustomGuide954.quick(c,screen,s,new CustomCheck947.Budget(12000,2),()->false,probe,(q,t,k)->{}).size()==2);
  check(CustomGuide954.changes(tuple(screen,s),choices.get("Balanced"),0).isEmpty());
  for(int hz:new int[]{60,90,120,144,165,240}){
    List<Entry> pool=new ArrayList<>();
    for(int side:new int[]{480,640,720,864,1080})for(int rate:new int[]{60,90,120,144,165,240})
      pool.add(new Entry(side,rate,1,0,side==1080?0:1,1));
    Map<String,Entry> best=CustomGuide954.picks(pool,1080,hz);
    check(best.size()<=3);check(best.get("Balanced").side==720);
    for(Entry e:best.values()){check(e.rate<=hz&&e.rate>=60);check(e.confirmed());}
  }
  System.out.println("PASS "+n+" quick setup, ranking, exact selection, cache and cancellation checks");
 }
}
