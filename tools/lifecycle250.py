"""Execute exact RecorderService finalization method bodies on deterministic host doubles."""
from pathlib import Path
import subprocess as sp,tempfile
root=Path(__file__).resolve().parents[1]
src=next((root/'app/src/main').rglob('RecorderService.java')).parent
actual=(src/'RecorderService.java').read_text()
def method(signature):
    start=actual.index(signature)
    b=actual.index('{',start);depth=1;i=b+1
    while depth:
        if actual[i]=='{':depth+=1
        if actual[i]=='}':depth-=1
        i+=1
    return actual[start:i]
members='\n'.join(method(x) for x in ['private void protectLateForeground()','private void endLateForeground(boolean timedOut)','void finish(String result)'])
with tempfile.TemporaryDirectory() as wd:
    d=Path(wd);p=d/'Lifecycle250.java'
    p.write_text('''package com.hakunaalabs.screenrecorder.studio;
class Lifecycle250 {
 static final int ID=701,STOP_FOREGROUND_REMOVE=1;
 static class Build {static class VERSION{static int SDK_INT;}}
 static class ServiceInfo{static final int FOREGROUND_SERVICE_TYPE_SHORT_SERVICE=2048;}
 static class NotificationManager{int notifications;void notify(int id,Object n){notifications++;}}
 static class Profiles{static Pref p=new Pref();static Pref prefs(Object o){return p;}}
 static class Pref{boolean capture=true;Pref edit(){return this;}Pref putBoolean(String k,boolean v){capture=v;return this;}void apply(){}}
 static class Recovery{static int wakes;static void resumeScan(){wakes++;}}
 static class Writer{}
 static class Handler{Runnable scheduled;long delay;void postDelayed(Runnable r,long d){scheduled=r;delay=d;}void removeCallbacks(Runnable r){if(scheduled==r)scheduled=null;}}
 static final LateSave241 lateSave=new LateSave241();
 static Lifecycle250 current;
 static String message="";
 static int finished,checks;
 boolean lateForeground,lateSavePending,destroyed,benchmark,failTransition;
 int demotions,stops,watches,shortStarts,issues;
 final Handler main=new Handler();final NotificationManager notifications=new NotificationManager();
 final Runnable lateDeadline=()->endLateForeground(true);
 Writer writer=new Writer();
 static boolean savingLate(){return lateSave.active();}
 Object savingNotification(){return new Object();}
 void startForeground(int id,Object n,int type){if(failTransition)throw new IllegalStateException();check(type==2048,"short service type");shortStarts++;}
 <T>T getSystemService(Class<T> t){return t.cast(notifications);}
 void stopForeground(int mode){demotions++;}
 void stopSelf(){stops++;}
 void notifyIssue(String text){issues++;}
 void watchLateSave(Writer w){check(w==writer,"same owner");watches++;}
 static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;}
 '''+members+'''
 public static void main(String[] args){
  for(int sdk:new int[]{24,29,33,34,35,36})for(boolean fail:new boolean[]{false,true})for(boolean timeout:new boolean[]{false,true})
  for(boolean benchmark:new boolean[]{false,true}){
   Build.VERSION.SDK_INT=sdk;
   Lifecycle250 x=new Lifecycle250();x.failTransition=fail;x.benchmark=benchmark;current=x;Profiles.p.capture=true;
   x.finish("Saved  ·  normal");
   check(x.stops==1&&x.demotions==1&&!Profiles.p.capture&&!savingLate(),"normal cleanup");
   check(x.watches==0&&!x.lateForeground,"ordinary stop no delayed lifecycle");
   x=new Lifecycle250();x.failTransition=fail;x.benchmark=benchmark;x.lateSavePending=true;current=x;Profiles.p.capture=true;
   x.finish("Storage is slow");
   check(x.lateForeground&&savingLate()&&Profiles.p.capture,"late owner and crash journal retained");
   check(x.demotions==0&&x.stops==0&&x.watches==1,"no early foreground demotion");
   check(x.main.scheduled!=null&&x.main.delay==120000&&x.main.delay<180000,"bounded grace");
   check(x.shortStarts==(sdk>=34&&!fail?1:0),"SDK guarded short type");
   check(x.notifications.notifications==(sdk<34||fail?1:0),"notification fallback");
   if(timeout){
     x.main.scheduled.run();
     check(x.stops==1&&x.demotions==1&&!x.lateForeground,"timeout leaves foreground safely");
     check(savingLate()&&Profiles.p.capture,"timeout must not release writer or crash marker");
     check(x.issues==(benchmark?0:1),"user-visible slow save");
   }
   check(lateSave.release(x.writer),"real completion releases exact writer");
   x.endLateForeground(false);x.endLateForeground(false);
   check(x.stops==1&&x.demotions==1&&!x.lateForeground&&x.main.scheduled==null,"complete or timed-out repeated cleanup");
  }
  System.out.println("PASS "+checks+" executed late-finalization method assertions across SDK24-36, transition failure, timeout/completion, benchmark and immediate stop");
 }
}
''')
    sp.run(['javac','-d',str(d),str(src/'LateSave241.java'),str(p)],check=True)
    sp.run(['java','-cp',str(d),'com.hakunaalabs.screenrecorder.studio.Lifecycle250'],check=True)
