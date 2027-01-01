"""Host tests for the actual Gallery retry decision code. Android adapters and mux transaction simulated."""
from pathlib import Path
import subprocess as sp,tempfile
s=next((Path(__file__).resolve().parents[1]/'src').rglob('IdleTail264.java')).read_text()
body=s[s.index('    static String seekCopy285'):s.index('    private static ClipStore attempt285')]
guard=s[s.index('    private static volatile Thread manualWorker'):s.index('    static void planes')]
src='''
import java.io.*;
class Retry {
 static class Build{static class VERSION{static int SDK_INT=29;}}
 static class SystemClock{static long now;static long elapsedRealtime(){return now;}}
 static class RecorderService{static Object current;}
 static class ReadyPlan{static int status;static int heat(Object o){return status;}}
 static class Recovery{static boolean enough=true;static boolean space(Object o,long b){return enough;}}
 static class ClipStore{Object uri;ClipStore(Object c){}static class Clip{Object uri="original";long bytes=200;}}
 static class ReadFile implements AutoCloseable{ReadFile(ClipStore s){}MediaExtractor extractor(){return new MediaExtractor();}public void close(){closed++;}}
 static class MediaFormat{static int KEY_DURATION;long getLong(int k){return duration;}}
 static class MediaExtractor{
  int i;MediaFormat getTrackFormat(int i){return new MediaFormat();}void selectTrack(int i){}
  long getSampleTime(){return times[i];}boolean advance(){SystemClock.now+=cost;return ++i<times.length;}void release(){released++;}
 }
 static int videoTrack(MediaExtractor e){return 0;}
 static long duration=58000000,cost=0;static long[] times={0,2000000,1500000};
 static long MAX_COPY=Long.MAX_VALUE-(256L<<20),LIMIT=16<<20,GAP=1500000;
 static int closed,released,called;
 static ClipStore attempt285(ClipStore a,Object mux,long last,long end,long n,boolean lossless,long dl){
  check(mux==null&&a.uri=="original"&&last==2000000&&n==3&&end==duration&&lossless);
  called++;return called==1?new ClipStore(null):null;
 }
 static void check(boolean ok){if(!ok)throw new AssertionError();}
''' + (guard+body).replace('android.content.Context','Object') + '''
 public static void main(String[] a)throws Exception{
  ClipStore.Clip c=new ClipStore.Clip();
  ReadyPlan.status=3;check(seekCopy285(null,c).contains("cool"));
  ReadyPlan.status=0;Recovery.enough=false;check(seekCopy285(null,c).contains("space"));Recovery.enough=true;
  duration=3499999;check(seekCopy285(null,c).contains("No long"));check(called==0);
  duration=3500000;check(seekCopy285(null,c).contains("saved"));
  duration=58000000;check(seekCopy285(null,c).contains("unchanged"));
  cost=120001;try{seekCopy285(null,c);throw new AssertionError();}catch(IOException expected){}
  RecorderService.current=new Object();try{seekCopy285(null,c);throw new AssertionError();}catch(IOException expected){}
  check(called==2&&closed==5&&released==5&&manualWorker==null&&manualApp==null);
  System.out.println("PASS retry gates, heat, space, exact gap boundary, reordered PTS, copy refusal, timeout, recording conflict, cleanup");
 }
}
'''
with tempfile.TemporaryDirectory() as tmp:
 p=Path(tmp)/'Retry.java';p.write_text(src)
 sp.run(['javac',str(p)],check=True);sp.run(['java','-cp',tmp,'Retry'],check=True)
