package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
public class Matrix950Test {
 static int n;
 static void test(boolean ok,String message){if(!ok)throw new AssertionError(message);n++;}
 public static void main(String[] args){
  Context c=AutoOptions947.context();AutoOptions947.data.clear();
  Profiles.Screen d=new Profiles.Screen(c);
  Profiles.Settings base=new Profiles.Settings(c);base.mode=Profiles.CUSTOM;base.side=0;base.fps=0;base.codec=0;base.mbps=0;
  List<CustomMatrix950.Entry> candidates=CustomMatrix950.videoCandidates(d,base);
  test(candidates.stream().anyMatch(x->x.side==480&&x.rate==60&&x.codec==1),"low-load hardware anchor");
  test(candidates.stream().anyMatch(x->x.side==640&&x.rate==120&&x.codec==1),"real direct intermediate candidate");
  test(candidates.stream().anyMatch(x->x.side==720&&x.rate==120&&x.codec==2),"HEVC tested independently");
  test(candidates.stream().anyMatch(x->x.side==1080&&x.rate==60&&x.codec==1),"native tested");
  test(candidates.stream().noneMatch(x->x.side>1080||x.rate>120||x.rate<60),"device bounds");
  test(candidates.stream().map(CustomMatrix950.Entry::id).distinct().count()==candidates.size(),"unique exact tuples");
  AtomicInteger attempts=new AtomicInteger();
  CustomMatrix950.Check scan=(s,b,cancel)->{
    if(!b.take()||cancel.getAsBoolean())return CustomCheck947.UNCHECKED;
    attempts.incrementAndGet();
    return s.side==640&&s.fps==120&&s.codec==1&&(s.mbps==0||s.mbps==8||s.mbps==12)?CustomCheck947.SETUP:CustomCheck947.UNCHECKED;
  };
  CustomCheck947.Budget budget=new CustomCheck947.Budget(60000,40);
  Map<String,CustomMatrix950.Entry> first=CustomMatrix950.run(c,d,base,budget,()->false,scan,(e,total,yes)->{});
  List<CustomMatrix950.Entry> confirmed=CustomMatrix950.confirmed(first.values());
  test(confirmed.stream().anyMatch(e->e.side==640&&e.rate==120&&e.codec==1&&e.bits==0),"actual confirmed alternative survives invalid current tuple");
  test(confirmed.stream().anyMatch(e->e.bits==8),"fixed bitrate checked separately");
  test(confirmed.stream().noneMatch(e->e.bits==160),"no bitrate inferred");
  test(attempts.get()<=40,"bounded actual checks");
  test(base.side==0&&base.fps==0&&base.codec==0&&base.mbps==0,"no automatic settings mutation");
  test(CustomMatrix950.read(c,d,base).size()==first.size(),"durable local catalogue");
  CustomMatrix950.Entry wanted=new CustomMatrix950.Entry(640,60,2,0,3,0);
  CustomMatrix950.Entry alternative=CustomMatrix950.alternative(confirmed,wanted,0);
  test(alternative!=null&&alternative.side==640,"one field can locate a joint tested setup");
  Profiles.Settings apply=alternative.settings(base);
  test(apply.side==640&&apply.fps==120&&apply.codec==1,"exact explicit suggestion");
  test(CustomMatrix950.exact(confirmed,wanted)==null,"never claim other tuple verified");
  int previous=first.size();int count=attempts.get();
  Map<String,CustomMatrix950.Entry> second=CustomMatrix950.run(c,d,base,new CustomCheck947.Budget(60000,20),()->false,scan,(e,total,yes)->{});
  test(second.size()>previous&&attempts.get()-count<=20,"resume checks new combinations");
  count=attempts.get();
  CustomMatrix950.run(c,d,base,new CustomCheck947.Budget(60000,20),()->true,scan,(e,total,yes)->{});
  test(attempts.get()==count,"cancel performs no new setup");
  Profiles.Settings other=new Profiles.Settings(base);other.color=1;
  test(CustomMatrix950.read(c,d,other).isEmpty(),"device color settings invalidate catalogue scope");
  CustomMatrix950.remember(c,d,apply,CustomCheck947.UNAVAILABLE);
  test(CustomMatrix950.exact(CustomMatrix950.confirmed(CustomMatrix950.read(c,d,base).values()),CustomMatrix950.tuple(d,apply))==null,"later negative recheck revokes catalogue result");
  System.out.println("PASS "+n+" production matrix tests: cross-field discovery, bitrate proof, bounds, resume, cancel and scope");
 }
}
