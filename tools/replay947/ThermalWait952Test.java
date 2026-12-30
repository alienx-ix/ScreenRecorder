package com.hakunaalabs.screenrecorder.prototype;
public final class ThermalWait952Test {
 static int n;
 static void check(boolean value,String why){if(!value)throw new AssertionError(why);n++;}
 public static void main(String[] args){
   ThermalWait952 w=new ThermalWait952();
   check(w.next(0,0,false)==ThermalWait952.RUN,"normal starts");
   check(w.next(10,2,false)==ThermalWait952.WAIT,"severe blocks hardware");
   check(w.next(3010,2,false)==ThermalWait952.WAIT,"still severe no setup");
   check(w.next(6010,3,false)==ThermalWait952.WAIT,"first safe moderate sample waits");
   check(w.next(9010,2,false)==ThermalWait952.WAIT,"severe resets hysteresis");
   check(w.next(12010,0,false)==ThermalWait952.WAIT,"first normal sample");
   check(w.next(15010,3,false)==ThermalWait952.RUN,"second stable safe sample resumes without tap");
   check(!w.cooling(),"cooldown resets");
   check(w.next(18010,2,false)==ThermalWait952.WAIT,"new severe condition waits");
   check(w.next(21010,0,true)==ThermalWait952.STOP,"cancel during wait");
   ThermalWait952 timeout=new ThermalWait952();
   check(timeout.next(100,2,false)==ThermalWait952.WAIT,"begin elapsed wait");
   check(timeout.next(100+ThermalWait952.MAX_WAIT_MS,2,false)==ThermalWait952.STOP,"bounded foreground wait");
   check(new ThermalWait952().next(0,3,false)==ThermalWait952.RUN,"moderate allowed with smaller setup budget");
   check(Policy.resource943(3,false,false)==2&&Policy.resource943(2,false,false)==3,"actual Android thermal classification matches screenshot");
   System.out.println("PASS "+n+" severe thermal wait, recovery hysteresis, cancellation, timeout and resource mapping checks");
 }
}
