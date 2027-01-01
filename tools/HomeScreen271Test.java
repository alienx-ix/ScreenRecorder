package com.hakunaalabs.screenrecorder.studio;
import java.util.Locale;
public class HomeScreen271Test {
 static int count;
 static void check(boolean value,String label){if(!value)throw new AssertionError(label);count++;}
 public static void main(String[] args){
  Locale.setDefault(Locale.US);
  String plan="Estimated setup: 720p · 120 fps target · HEVC";
  check(HomeScreen271.estimate(plan+"\nLast saved: 864p · 60 fps target · H.264\nFinal setup checked at Record").equals("Estimated setup: 720p · 120 fps target (HEVC)"),"only estimate on home");
  check(HomeScreen271.estimate("Compatibility estimate: 640p · 60 fps target · H.264").equals("Compatibility estimate: 640p · 60 fps target (H.264)"),"compatibility remains qualified");
  check(HomeScreen271.estimate("Checking device…").equals("Checking device…"),"checking remains checking");
  check(HomeScreen271.estimate(null).equals("Checking device…"),"unknown");
  check(HomeScreen271.homeNotice("Saved  ·  00:10\nAuto · HEVC\nMotion learning skipped · timing gaps may include still scenes.").isEmpty(),"normal save decluttered");
  check(HomeScreen271.homeNotice("Saved partial clip  ·  00:10\nAuto · HEVC\nStorage full.").contains("Storage full"),"partial reason visible");
  check(HomeScreen271.homeNotice("Saved  ·  00:10\nAuto · HEVC\nAudio unavailable. Video only.").contains("Audio unavailable"),"audio warning visible");
  check(HomeScreen271.homeNotice("No live video frame").equals("No live video frame"),"error visible");
  for(int h=100;h<=1600;h++)for(boolean custom:new boolean[]{false,true}){
   int r=HomeScreen271.recordSize(h,custom);
   check(r>=76&&r<=176,"record target");
   for(int over:new int[]{0,1,18,50,100,1000}){
    int fit=HomeScreen271.fitRecord(r,over);
    check(fit>=76&&fit<=r&&fit==Math.max(76,r-over),"bounded compact fit");
   }
   check(HomeScreen271.showModeNote(h,custom)==(custom||h>=560),"custom note always retained");
  }
  HomeScreen271.Storage storage=new HomeScreen271.Storage();
  check(HomeScreen271.recordedSize(storage).equals("0 B"),"empty");
  for(int j=0;j<12000;j++)storage.add(125000000);
  check(storage.bytes==1500000000000L,"large gallery");
  check(HomeScreen271.recordedSize(storage).equals("1.50 TB"),"large byte format");
  storage.add(-1);check(storage.unknown==1&&HomeScreen271.recordedSize(storage).startsWith("At least "),"unknown metadata not zero");
  storage.add(Long.MAX_VALUE);check(storage.bytes==Long.MAX_VALUE,"saturating addition");
  check(HomeScreen271.bytes(-1).equals("Unavailable"),"unavailable");
  check(HomeScreen271.bytes(11111111).equals("11.1 MB"),"normal");
  System.out.println("PASS "+count+" home estimate, responsive sizing and storage summary assertions (host model)");
 }
}
