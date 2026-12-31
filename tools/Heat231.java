package com.hakunaalabs.screenrecorder.prototype;
public final class Heat231{
 static int n;
 static void check(boolean b){n++;if(!b)throw new AssertionError(n);}
 public static void main(String[] args){
  Policy.HeatGate231 gate=new Policy.HeatGate231(false);
  check(gate.ready(3,0));check(gate.ready(4,1));check(!gate.ready(5,2));check(!gate.ready(3,751));
  check(!gate.ready(3,1501));check(!gate.ready(2,2251));check(!gate.ready(3,3001));check(gate.ready(3,3751));
  check(!gate.ready(5,3800));check(!gate.ready(3,4100));check(!gate.ready(3,9500));
  check(!gate.ready(-1,9600));check(!gate.ready(3,9700));check(!gate.ready(5,9800));
  check(!new Policy.HeatGate231(true).ready(2,0));
  for(int level=-1;level<=6;level++)for(int tick=0;tick<5;tick++){
   Policy.HeatGate231 g=new Policy.HeatGate231(true);
   for(int i=0;i<5;i++){
    int state=i==tick?level:3;boolean ready=g.ready(state,750*i);
    check(ready==(level>=0&&level<=4&&i==4));
    if(ready)check(Policy.startAllowed232(state,true,state==4,false));
   }
  }
  for(int level=3;level<=6;level++){
   check(!Policy.startAllowed227(level,false,false));
   check(!Policy.startAllowed227(level,true,true));
   check(Policy.startAllowed227(level,true,false)==(level==3));
  }
  check(Policy.lightVariant231(-1,0)==1&&Policy.lightVariant231(-1,1)==2);
  for(int v=0;v<3;v++){
   check(Policy.lightVariant231(v,0)==v);
   check(Policy.lightVariant231(v,1)!=v);
  }
  for(int t=-1;t<=6;t++)for(boolean approved:new boolean[]{false,true})for(boolean light:new boolean[]{false,true})for(boolean bench:new boolean[]{false,true}){
    boolean ok=Policy.startAllowed232(t,light,approved,bench);
    if(t>=5)check(!ok);
    if(t==4)check(ok==(light&&approved&&!bench));
    if(t==3)check(ok==(light&&!bench));
    if(approved&&(bench||!light||t<0))check(!ok);
    check(Policy.stop232(t,approved)==(t>=5||t==4&&!approved));
  }
  check(Policy.MIN_CAPTURE==60);
  check(!Policy.negotiatedMismatch944(30,29.97));
  check(Policy.negotiatedMismatch944(30,60));
  System.out.println("PASS "+n+" thermal transitions, missing data, resume gaps, fresh consent and encoder option checks");
 }
}
