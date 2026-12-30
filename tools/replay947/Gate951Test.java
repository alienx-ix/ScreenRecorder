package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
public final class Gate951Test {
 static int n;
 static void test(boolean value,String msg){if(!value)throw new AssertionError(msg);n++;}
 static CustomMatrix950.Entry entry(int side,int rate,int codec,int bits,int state){
   return new CustomMatrix950.Entry(side,rate,codec,bits,state,1);
 }
 public static void main(String[] args){
   CustomGate951 gate=new CustomGate951();
   CustomMatrix950.Entry nativeFail=entry(1080,120,0,0,CustomCheck947.UNAVAILABLE);
   CustomMatrix950.Entry unknown=entry(960,120,2,0,CustomCheck947.UNCHECKED);
   CustomMatrix950.Entry first=entry(640,120,1,0,CustomCheck947.SETUP);
   CustomMatrix950.Entry second=entry(720,60,2,8,CustomCheck947.VERIFIED);
   List<CustomMatrix950.Entry> mixed=Arrays.asList(nativeFail,unknown,first,second);
   test(!gate.unlocked("120Hz"),"fresh entry locked");
   test(!gate.unlock("120Hz",Arrays.asList(nativeFail,unknown),false),"no proof never unlocks");
   test(!gate.unlock("120Hz",mixed,true),"cancelled test never unlocks");
   test(gate.unlock("120Hz",mixed,false)&&gate.unlocked("120Hz"),"positive test unlocks");
   test(!gate.unlocked("144Hz"),"screen change requires scoped test");
   test(!CustomGate951.mayRecord(mixed,nativeFail),"native unconfirmed cannot record");
   test(CustomGate951.mayRecord(mixed,first),"confirmed exact configuration may proceed");
   test(Arrays.equals(CustomGate951.options(mixed,0),new int[]{640,720}),"resolution values only confirmed");
   test(Arrays.equals(CustomGate951.options(mixed,1),new int[]{60,120}),"FPS values only confirmed");
   test(Arrays.equals(CustomGate951.options(mixed,2),new int[]{1,2}),"codec values only confirmed");
   test(Arrays.equals(CustomGate951.options(mixed,3),new int[]{0,8}),"bitrate only confirmed");
   CustomMatrix950.Entry requested=entry(720,120,1,0,CustomCheck947.UNCHECKED);
   CustomMatrix950.Entry alternative=CustomGate951.choice(mixed,requested,0);
   test(alternative==second&&!alternative.same(requested),"different fields need explicit tested tuple");
   test(CustomGate951.choice(mixed,first,0)==first,"exact tuple prioritized");
   test(CustomGate951.choice(mixed,unknown,0)==null,"untested option never fabricated");
   for(int f=0;f<4;f++)test(CustomGate951.options(Collections.singletonList(first),f).length==1,"one positive means no empty menus");
   gate.lock();test(!gate.unlocked("120Hz"),"mode change/reset relocks");
   System.out.println("PASS "+n+" actual Custom gate, exact tested choices, cancellation and scope tests");
 }
}
