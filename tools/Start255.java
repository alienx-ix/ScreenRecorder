package com.hakunaalabs.screenrecorder.studio;
import java.util.*;
class Start255{
 static int checks;
 static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static Policy.Candidate candidate(String name,boolean hevc,boolean rotated){
  Policy.Candidate c=new Policy.Candidate(){@Override boolean hevc(){return hevc;}};c.name=name;c.rotated=rotated;c.hardware=true;c.w=864;c.h=1920;c.nominalEdge=864;c.rate=120;return c;
 }
 public static void main(String[]a){
  for(int mask=0;mask<64;mask++){
   Policy.StartRetry255 s=new Policy.StartRetry255();ck(s.begin(100),"first");
   boolean allowed=s.retry(101,(mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0,(mask&32)!=0);
   ck(allowed==(mask==57),"all safety constraints "+mask);
  }
  Policy.StartRetry255 s=new Policy.StartRetry255();
  for(int i=0;i<6;i++)ck(s.begin(100+i),"bounded attempt "+i);
  ck(!s.begin(106)&&!s.retry(106,true,false,false,true,true,true),"fixed attempts");
  s=new Policy.StartRetry255();ck(s.begin(100),"deadline initial");
  ck(s.retry(26099,true,false,false,true,true,true)&&!s.retry(26100,true,false,false,true,true,true),"hard app budget");
  Policy.Candidate hevc=candidate("q.hevc",true,false),avc=candidate("q.avc",false,false),gpu=candidate("q.avc",false,true),oldGpu=candidate("q.hevc",true,true);
  Set<String> c=new HashSet<>(Arrays.asList("q.hevc")),r=new HashSet<>(Arrays.asList(Policy.liveRoute255(hevc)));
  int fail=Policy.liveRetryRank255(hevc,c,r,true,true),other=Policy.liveRetryRank255(avc,c,r,true,true);
  ck(Policy.liveRetryRank255(candidate("q.hevc",false,false),c,r,true,true)<fail,"same name different MIME not failed route");
  ck(other<fail&&other<Policy.liveRetryRank255(gpu,c,r,true,true)&&Policy.liveRetryRank255(oldGpu,c,r,true,true)<fail,"Auto codec direct first; old GPU still fallback");
  ck(Policy.exactCustom(avc,864,120,0,0)&&!Policy.exactCustom(avc,864,120,2,0)&&!Policy.exactCustom(avc,720,120,0,0)&&!Policy.exactCustom(avc,864,60,0,0),"exact tuple");
  System.out.println("PASS "+checks+" retry bounds, cancel/projection/thermal/storage/first-frame guards, and exact fallback ordering");
 }
}
