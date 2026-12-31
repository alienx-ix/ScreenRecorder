package com.hakunaalabs.screenrecorder.studio;
import android.content.*;import java.util.*;
public class MaxPlan256{
 public static void main(String[]args){
  Context c=AutoOptions947.context();Profiles.Screen d=new Profiles.Screen(c);
  android.media.MediaCodecInfo.maxWidth=1920;android.media.MediaCodecInfo.portraitLimit=1088;
  android.media.MediaCodecInfo.nativeRate=60;android.media.MediaCodecInfo.hdRate=120;android.media.MediaCodecInfo.smallRate=120;
  android.media.MediaCodecInfo.dual957=true;
  Profiles.Settings s=new Profiles.Settings(c);s.preset(Profiles.MAX);s.nativeFirst=true;s.autoOptimize=true;s.load=0;
  Profiles.Plan p=Profiles.list(c,s,d,false);
  for(Profiles.Choice q:p.candidates)System.out.println("Max "+q.description()+" probe="+q.probe);
  Profiles.Choice backup=p.candidates.stream().filter(q->q.edge()<1080).findFirst().orElseThrow(AssertionError::new);
  if(backup.edge()!=864||backup.rate!=60)throw new AssertionError("Native-first fallback "+backup.description());
  if(!p.diagnostics.contains("higher supported detail"))throw new AssertionError("no explicit detail reasoning");
  s.nativeFirst=false;Profiles.Plan balanced=Profiles.list(c,s,d,false);
  Profiles.Choice lead=balanced.candidates.stream().filter(q->q.edge()<1080).findFirst().orElseThrow(AssertionError::new);
  if(lead.rate<60)throw new AssertionError("Balanced floor");
  System.out.println("PASS Native-first actual planner: "+backup.description()+"; Balanced "+lead.description());
 }
}
