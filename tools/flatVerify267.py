"""Exercise production flat-MP4 candidate verification against deterministic Android extractor doubles.
Hardware codec and Android MediaMuxer behavior must be tested on a phone."""
from pathlib import Path
import tempfile,subprocess as sp
root=Path(__file__).resolve().parents[1]
src=next((root/'app/src/main').rglob('IdleTail264.java'))
s=src.read_text()
methods=s[s.index('    static int number267('):s.index('    static final class Color267')]+s[s.index('    private static int rotation('):s.index('    private static void flat(')]+s[s.index('    private static void compareFlat('):s.index('    private static void tagFlat267(')]

with tempfile.TemporaryDirectory() as t:
 d=Path(t)
 def put(name,s): (d/(name+'.java')).write_text(s)
 put('SystemClock','package android.os; public class SystemClock { public static long elapsedRealtime(){return 100;} }')
 put('ActivityManager','''package android.app; public class ActivityManager { public static boolean low; public static class MemoryInfo { public boolean lowMemory; } public void getMemoryInfo(MemoryInfo m){m.lowMemory=low;} }''')
 put('MediaFormat','''package android.media; import java.util.*; import java.nio.*; public class MediaFormat {
 public static final String KEY_DURATION="durationUs",KEY_MIME="mime";
 public Map<String,Object> v=new HashMap<>(); public boolean containsKey(String k){return v.containsKey(k);}
 public int getInteger(String k){return ((Number)v.get(k)).intValue();} public long getLong(String k){return ((Number)v.get(k)).longValue();}
 public String getString(String k){return (String)v.get(k);} public ByteBuffer getByteBuffer(String k){byte[] a=(byte[])v.get(k);return a==null?null:ByteBuffer.wrap(a);}
 public MediaFormat copy(){MediaFormat f=new MediaFormat();f.v.putAll(v);return f;}
 }''')
 put('MediaCodec','''package android.media; public class MediaCodec { public static final int BUFFER_FLAG_KEY_FRAME=1,BUFFER_FLAG_END_OF_STREAM=4;
 public static class BufferInfo{public int offset,size,flags;public long presentationTimeUs;public void set(int o,int s,long p,int f){offset=o;size=s;presentationTimeUs=p;flags=f;}}}''')
 put('MediaExtractor','''package android.media;import java.nio.*;import java.util.*;
 public class MediaExtractor {
 public static final int SAMPLE_FLAG_SYNC=1,SEEK_TO_PREVIOUS_SYNC=0;
 public static class Sample {public int track,flags; public long pts;public byte[] data;public Sample(int t,long p,int f,byte[] a){track=t;pts=p;flags=f;data=a.clone();}}
 public static class FileData {public ArrayList<MediaFormat> f=new ArrayList<>();public ArrayList<Sample> s=new ArrayList<>();}
 final FileData file;boolean[] chosen;int pos;public MediaExtractor(FileData f){file=f;chosen=new boolean[f.f.size()];}
 public int getTrackCount(){return file.f.size();}public MediaFormat getTrackFormat(int i){return file.f.get(i).copy();}
 public void selectTrack(int t){chosen[t]=true;} int idx(){for(int i=pos;i<file.s.size();i++)if(chosen[file.s.get(i).track])return i;return -1;}
 public int getSampleTrackIndex(){int i=idx();return i<0?-1:file.s.get(i).track;}public long getSampleTime(){int i=idx();return i<0?-1:file.s.get(i).pts;}
 public int getSampleFlags(){return file.s.get(idx()).flags;}
 public int readSampleData(ByteBuffer b,int o){byte[] a=file.s.get(idx()).data;b.position(o);b.put(a);return a.length;}
 public boolean advance(){int i=idx();pos=i<0?file.s.size():i+1;return idx()>=0;}
 public void seekTo(long t,int mode){pos=0;for(int i=0;i<file.s.size();i++){Sample s=file.s.get(i);if(chosen[s.track]&&s.pts<=t&&(s.flags&1)!=0)pos=i;}}
 public void release(){}
 }''')
 put('MediaMuxer','''package android.media; import java.nio.*; import java.util.*;
 public class MediaMuxer {
 public static int fault;
 final MediaExtractor.FileData f;boolean started;int angle;
 public MediaMuxer(MediaExtractor.FileData f){this.f=f;}
 public int addTrack(MediaFormat format){f.f.add(format.copy());return f.f.size()-1;}
 public void setOrientationHint(int a){angle=a;}public void start(){started=true;}
 public void writeSampleData(int track,ByteBuffer b,MediaCodec.BufferInfo i){
  if(!started)throw new IllegalStateException();
  if(i.size==0){f.f.get(track).v.put("durationUs",i.presentationTimeUs+(fault==9?1000000:0));return;}
  if(i.presentationTimeUs>50000000L&&track==0&&fault==3)throw new IllegalStateException("anchor write");
  ByteBuffer x=b.duplicate();x.position(i.offset);x.limit(i.offset+i.size);byte[] data=new byte[i.size];x.get(data);
  if(fault==6&&i.presentationTimeUs==0&&track==0)data[data.length-1]^=1;
  long pts=i.presentationTimeUs+(fault==10&&i.presentationTimeUs>50000000L&&track==0?100:0);
  f.s.add(new MediaExtractor.Sample(track,pts,i.flags,data));
 }
 public void stop(){if(fault==4)throw new IllegalStateException("stop");started=false;if(fault==5)f.f.get(0).v.put("rotation-degrees",0);}
 public void release(){}
 }''')
 put('TestContext','''package com.hakunaalabs.screenrecorder.studio; class TestContext { <T>T getSystemService(Class<T> c){return c.cast(new android.app.ActivityManager());} }''')
 put('ClipStore','''package com.hakunaalabs.screenrecorder.studio;import android.media.*;import java.io.*;
 class ClipStore {
 static ClipStore latest;final TestContext context;boolean temporary,published,discarded,isCandidate;MediaExtractor.FileData data=new MediaExtractor.FileData();File path;
 ClipStore(TestContext c)throws IOException{context=c;isCandidate=true;latest=this;path=File.createTempFile("idle266",".mp4");try(FileOutputStream o=new FileOutputStream(path)){o.write(new byte[32]);}}
 MediaMuxer open(){return new MediaMuxer(data);}void publish()throws IOException{if(MediaMuxer.fault==8)throw new IOException("publish");published=true;}
 void discard(){discarded=true;path.delete();}
 }''')
 put('ReadyPlan','package com.hakunaalabs.screenrecorder.studio; class ReadyPlan { static int heat(TestContext c){return 1;} }')
 put('Recovery','package com.hakunaalabs.screenrecorder.studio; class Recovery { static boolean space(TestContext c,long n){return true;} }')
 put('Fragments','package com.hakunaalabs.screenrecorder.studio; class Fragments { static int get(byte[] a,int p){return java.nio.ByteBuffer.wrap(a).getInt(p);} }')
 put('MovieSink','package com.hakunaalabs.screenrecorder.studio; class MovieSink { static byte[] bytes(android.media.MediaFormat f,int i){return (byte[])f.v.get("csd-"+i);} }')
 put('IdleTail264','''package com.hakunaalabs.screenrecorder.studio;import java.io.*;import android.media.*;
 class IdleTail264 {
 static final int LIMIT=16384;static final long GAP=1500000,MAX_COPY=256L<<20;
 static class ReadFile implements Closeable {final ClipStore store;ReadFile(ClipStore s){store=s;}MediaExtractor extractor(){return new MediaExtractor(store.data);}FileInputStream stream()throws IOException{return new FileInputStream(store.path);}public void close(){}}
 static class Picture {int pixel;Picture(int p){pixel=p;}boolean same(Picture p){return p.pixel==pixel;}}
 static void time(long deadline){}
 static int videoTrack(MediaExtractor e){return 0;}
 static Picture picture(MediaExtractor e,long target,long deadline){return new Picture(MediaMuxer.fault==7&&target>50000000L?2:1);}
 static byte[] idr(byte[] a,boolean hevc)throws IOException {
  int type=hevc?(a[4]&255)>>1:a[4]&31;
  if(hevc?(type!=19&&type!=20):type!=5)throw new IOException("predictive");
  return a.clone();
 }
 static byte[] encode(Picture p,MediaFormat f,long deadline,boolean exact)throws IOException{
  if(!exact||MediaMuxer.fault==2)throw new IOException("config unavailable");
  return new byte[]{0,0,0,2,(byte)(f.getString("mime").equals("video/hevc")?38:101),9};
 }
 }''')
 put('FlatAudit','package com.hakunaalabs.screenrecorder.studio;import android.media.*;import java.io.*;import java.nio.*;import java.util.*;class FlatAudit{'+methods+"""
 static int videoTrack(MediaExtractor e){return 0;}
 static void time(long d){}
 static final class ReadFile {final MediaExtractor.FileData f;ReadFile(MediaExtractor.FileData f){this.f=f;}MediaExtractor extractor(){return new MediaExtractor(f);}}
 static MediaFormat fmt(String mime,long end){MediaFormat f=new MediaFormat();f.v.put("mime",mime);f.v.put("durationUs",end);f.v.put("rotation-degrees",0);f.v.put("color-range",1);f.v.put("csd-0",new byte[]{1,2,3});return f;}
 public static void main(String[] args)throws Exception{
  for(int fault=0;fault<13;fault++){
   MediaExtractor.FileData original=new MediaExtractor.FileData(),candidate=new MediaExtractor.FileData();
   for(MediaExtractor.FileData f:new MediaExtractor.FileData[]{original,candidate}){
    f.f.add(fmt("video/hevc",57650000));f.f.add(fmt("audio/mp4a-latm",57600000));
    f.s.add(new MediaExtractor.Sample(0,0,1,new byte[]{0,0,0,2,38,5}));
    f.s.add(new MediaExtractor.Sample(1,0,1,new byte[]{3,4}));
    f.s.add(new MediaExtractor.Sample(0,1000000,0,new byte[]{0,0,0,2,2,9}));
   }
   candidate.s.add(new MediaExtractor.Sample(0,57649000,1,new byte[]{0,0,0,2,38,9}));
   if(fault==1)candidate.f.get(0).v.put("color-range",2);
   if(fault==2)candidate.f.get(0).v.put("csd-0",new byte[]{7,8,9});
   if(fault==3)candidate.f.get(1).v.put("durationUs",30000000L);
   if(fault==4)candidate.s.get(0).flags=0;
   if(fault==5)candidate.f.get(0).v.put("width",480);
   if(fault==6)candidate.f.get(0).v.put("rotation-degrees",90);
   if(fault==7)candidate.f.get(0).v.put("hdr-static-info",new byte[]{1});
   if(fault==8)candidate.f.get(1).v.put("sample-rate",44100);
   if(fault==9)candidate.s.get(1).data[0]^=1;
   if(fault==10)candidate.s.get(2).pts+=1000;
   if(fault==11)candidate.s.get(3).flags=0;
   if(fault==12)candidate.s.get(2).flags=2;
   boolean rejected=false;
   try{compareFlat(new ReadFile(original),new ReadFile(candidate),57649000L,57650000L,2,999);}catch(IOException bad){rejected=true;}
   if(rejected!=(fault!=0))throw new AssertionError("Unexpected verification result for case "+fault);
   System.out.println("PASS flat metadata/sample case "+fault+" rejected="+rejected);

  }
 }
 }""")
 sp.run(['javac','-d',t,*map(str,d.glob('*.java'))],check=True)
 sp.run(['java','-cp',t,'com.hakunaalabs.screenrecorder.studio.FlatAudit'],check=True)
