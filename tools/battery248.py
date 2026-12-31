"""Mocked Android API matrix for optional, read-only background battery guidance."""
from pathlib import Path
import tempfile, subprocess
root=Path(__file__).resolve().parents[1]
src=root/'app/src/main/java/com/hakunaalabs/screenrecorder/studio'
ui=(src/'MainActivity.java').read_text()
battery=(src/'BatteryReliability.java').read_text()
manifest=(root/'app/src/main/AndroidManifest.xml').read_text()
assert 'option(content,"Background reliability",BatteryReliability.read(this).summary(),this::batteryReliabilitySheet)' in ui
advanced=ui.split('void advancedSheet(){',1)[1].split('\n    }',1)[0]
assert advanced.index('Background reliability')<advanced.index('if(settings.mode')
assert 'refreshBatteryReliability();' in ui.split('void onResume(){',1)[1].split('\n    }',1)[0]
assert 'if(!canChangeRecovery()||RecorderService.savingLate())' in ui.split('void openBatteryReliability',1)[1].split('\n    }',1)[0]
assert 'if(Build.VERSION.SDK_INT>=28)' in battery
assert 'Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS' not in battery
assert 'REQUEST_IGNORE_BATTERY_OPTIMIZATIONS' not in manifest and 'WAKE_LOCK' not in manifest
for file in ['RecorderService.java','Policy.java','Profiles.java','Writer.java','MovieSink.java','Fragments.java']:
 assert 'BatteryReliability' not in (src/file).read_text()
print('PASS Advanced-only status, return refresh, capture/saving lock, no new permission or recording path coupling',flush=True)
with tempfile.TemporaryDirectory() as tmp:
 d=Path(tmp)
 def write(name,body):
  p=d/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
 write('android/os/Build.java','package android.os; public class Build {public static class VERSION {public static int SDK_INT=36;}}')
 write('android/os/PowerManager.java','''package android.os; public class PowerManager {
 public int exempt,saver,calls; public boolean isIgnoringBatteryOptimizations(String p){calls++;if(exempt<0)throw new SecurityException();if(!p.equals("test.pkg"))throw new AssertionError(p);return exempt==1;}
 public boolean isPowerSaveMode(){calls++;if(saver<0)throw new IllegalStateException();return saver==1;} }''')
 write('android/app/ActivityManager.java','''package android.app; public class ActivityManager {
 public int restricted,calls;public boolean isBackgroundRestricted(){calls++;if(android.os.Build.VERSION.SDK_INT<28)throw new AssertionError("legacy API");if(restricted<0)throw new SecurityException();return restricted==1;} }''')
 write('android/net/Uri.java','''package android.net;public class Uri{public String value;private Uri(String s){value=s;}public static Uri fromParts(String s,String p,String f){return new Uri(s+":"+p);}}''')
 write('android/content/Intent.java','''package android.content;public class Intent{public String action;public android.net.Uri data;public Intent(String a){action=a;}public Intent(String a,android.net.Uri u){action=a;data=u;}}''')
 write('android/provider/Settings.java','''package android.provider;public class Settings{
 public static final String ACTION_APPLICATION_DETAILS_SETTINGS="app_details";
 public static final String ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS="optimization_list";
 public static final String ACTION_SETTINGS="settings";}''')
 write('android/content/Context.java','''package android.content;public class Context {
 public android.os.PowerManager pm=new android.os.PowerManager();public android.app.ActivityManager am=new android.app.ActivityManager();
 public boolean pmMissing,amMissing,servicesFail;public String getPackageName(){return "test.pkg";}
 public <T>T getSystemService(Class<T> c){if(servicesFail)throw new IllegalStateException();return c.cast(c==android.os.PowerManager.class?(pmMissing?null:pm):(amMissing?null:am));}
 }''')
 write('android/app/Activity.java','''package android.app;public class Activity extends android.content.Context{
 public java.util.ArrayList<android.content.Intent> tries=new java.util.ArrayList<>();public java.util.HashSet<String> rejected=new java.util.HashSet<>();
 public void startActivity(android.content.Intent i){tries.add(i);if(rejected.contains(i.action))throw new IllegalStateException("unavailable");}
 }''')
 write('Battery248Test.java','''package com.hakunaalabs.screenrecorder.studio;
 import android.app.Activity;import android.os.Build;import android.provider.Settings;
 public class Battery248Test{
 static int checks;static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static String want(int ex,int res,int sav){return res==1?"Restricted":sav==1?"Saver on":ex==1?"Exempt":ex==0?"Optimized":"Check settings";}
 public static void main(String[] args){
 for(int api:new int[]{24,27,28,29,31,33,35,36})
 for(int ex=-1;ex<=1;ex++)
 for(int res=-1;res<=1;res++)
 for(int sav=-1;sav<=1;sav++){
  Build.VERSION.SDK_INT=api;Activity a=new Activity();a.pm.exempt=ex;a.pm.saver=sav;a.am.restricted=res;
  BatteryReliability.Status s=BatteryReliability.read(a);int expected=api<28?-1:res;
  ck(s.exempt==ex&&s.restricted==expected&&s.saver==sav,"status API "+api);
  ck(s.summary().equals(want(ex,expected,sav)),"priority");
  ck(s.attention()==(expected==1||sav==1),"attention");
  ck(a.am.calls==(api>=28?1:0),"legacy call");
  ck(a.tries.isEmpty(),"read must not launch settings");
  ck(s.details().contains("Battery optimization:")&&s.details().contains("Background restriction:")&&s.details().contains("Battery Saver:")&&!s.guidance().isEmpty(),"copy");
 }
 Activity a=new Activity();a.pmMissing=true;a.amMissing=true;BatteryReliability.Status s=BatteryReliability.read(a);
 ck(s.exempt==-1&&s.restricted==-1&&s.saver==-1,"null services");
 a.servicesFail=true;s=BatteryReliability.read(a);ck(s.exempt==-1&&s.restricted==-1&&s.saver==-1,"runtime errors");
 for(boolean list:new boolean[]{false,true})for(int mask=0;mask<8;mask++){
  a=new Activity();String[] order=list?new String[]{"optimization_list","app_details","settings"}:new String[]{"app_details","optimization_list","settings"};
  for(int i=0;i<3;i++)if((mask&(1<<i))!=0)a.rejected.add(order[i]);
  ck(BatteryReliability.open(a,list)==(mask!=7),"settings fallback "+mask);
  int n=mask==7?3:Integer.numberOfTrailingZeros(~mask)+1;
  ck(a.tries.size()==n,"attempt count");
  for(int i=0;i<n;i++){
   android.content.Intent in=a.tries.get(i);ck(in.action.equals(order[i]),"order");
   ck(in.action.equals("app_details")?in.data!=null&&in.data.value.equals("package:test.pkg"):in.data==null,"package scope");
  }
 }
 a=new Activity();a.pm.exempt=0;ck(BatteryReliability.read(a).summary().equals("Optimized"),"standard");
 a.pm.exempt=1;ck(BatteryReliability.read(a).summary().equals("Exempt"),"changed setting read");
 System.out.println("PASS "+checks+" assertions: 216 API/status combinations, null/error fallback, settings intent ordering, fresh reads");
 }
 }''')
 files=[str(p) for p in d.rglob('*.java')]
 subprocess.run(['javac','-d',str(d),str(src/'BatteryReliability.java'),*files],check=True)
 subprocess.run(['java','-cp',str(d),'com.hakunaalabs.screenrecorder.studio.Battery248Test'],check=True)
