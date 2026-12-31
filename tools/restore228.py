"""Host test of real Recovery.Session and restore with substitute Android APIs."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess as sp
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('Recovery.java')).parent
with TemporaryDirectory() as td:
 d=Path(td)
 for name in ('Recovery','ReplayLog'):
  (d/(name+'.java')).write_bytes((src/(name+'.java')).read_bytes())
 for name in ('MediaMuxer','MediaCodec'):
  (d/(name+'.java')).write_bytes((root/'writer-tests/android/media'/(name+'.java')).read_bytes())
 p=d/'MediaMuxer.java'
 p.write_text(p.read_text().replace('public class MediaMuxer {','''public class MediaMuxer {
 public static class OutputFormat{public static int MUXER_OUTPUT_MPEG_4=0;}
 public MediaMuxer(){} public MediaMuxer(java.io.FileDescriptor f,int format){}
 public static int formats;public static MediaMuxer last;{last=this;}
 ''').replace('return tracks++;','if(f.getByteBuffer("csd-0").get(0)!=6)throw new AssertionError();formats++;return tracks++;'))
 def mock(pkg,name,s):
  (d/(name+'.java')).write_text('package android.'+pkg+'; public class '+name+'{'+s+'}')
 mock('media','MediaFormat','''public static final String KEY_MIME="mime";
 java.util.Map<String,Object> m=new java.util.HashMap<>();
 public boolean containsKey(String k){return m.containsKey(k);}
 public int getInteger(String k){return (Integer)m.get(k);}
 public String getString(String k){return (String)m.get(k);}
 public java.nio.ByteBuffer getByteBuffer(String k){return (java.nio.ByteBuffer)m.get(k);}
 public void setByteBuffer(String k,java.nio.ByteBuffer v){m.put(k,v);}
 public void setString(String k,String v){m.put(k,v);}
 public void setInteger(String k,int v){m.put(k,v);}''')
 mock('provider','MediaStore','public static class MediaColumns {public static String DISPLAY_NAME="n",IS_PENDING="p",OWNER_PACKAGE_NAME="o";}')
 mock('database','Cursor','public static int pending=1;public boolean moveToFirst(){return true;}public String getString(int i){return i==0?"example.mp4":"example";}public int getInt(int i){return pending;}public void close(){}')
 p=d/'Cursor.java';p.write_text(p.read_text().replace('class Cursor{','class Cursor implements AutoCloseable{'))
 mock('os','Build','public static class VERSION {public static int SDK_INT=36;}')
 mock('os','StatFs','public StatFs(String path){}public static long free=1000000000L;public long getAvailableBytes(){return free;}')
 mock('os','SystemClock','public static long elapsedRealtime(){return System.currentTimeMillis();}')
 mock('os','Environment','public static java.io.File getExternalStorageDirectory(){return new java.io.File(".");}')
 mock('net','Uri','public String toString(){return "mock/42";}public static Uri parse(String s){return new Uri();}')
 mock('util','Log','public static int w(String t,String s,Throwable e){return 0;}')
 mock('content','Context','''public java.io.File getNoBackupFilesDir(){return new java.io.File(".");}
 public String getPackageName(){return "example";}public Context getContentResolver(){return this;}
 public android.database.Cursor query(Object... o){return new android.database.Cursor();}
 public Context openFileDescriptor(Object...o){return this;}
 public java.io.FileDescriptor getFileDescriptor(){return null;}''')
 (d/'Restore.java').write_text("""package com.hakunaalabs.screenrecorder.studio;
 import android.content.*;import android.os.*;import android.media.*;import java.io.*;import java.nio.*;
 class Fragments {interface Progress {void scanned(long bytes,long total)throws IOException;}}
 class MovieSink { static int[] recover(Context c,Fragments.Progress p){return new int[2];} }
 class RecorderService { static Object current; static boolean savingLate(){return false;} }
 class Profiles { static String prefs(Context c){return "";} }
 class ClipStore {
 static String COLLECTION="mock"; static boolean mounted(){return true;}static void retryPublish(Context c){}
 static final int MISSING=0, OWN_PENDING=1, OWN_PUBLISHED=2, UNKNOWN=3;
 static boolean unknown,publication;
 static boolean validAddress(String s){return s.equals("mock/42");}
 static int rowState(Context c,android.net.Uri u,String n){return unknown?UNKNOWN:android.database.Cursor.pending==1?OWN_PENDING:OWN_PUBLISHED;}
 static boolean hasPublication(Context c,String n,android.net.Uri u){return publication;}
 static int reconcilePending(Context c){return 0;}
 void endSession(){}
 android.net.Uri uri;Context fd,context; String name="example.mp4";static MediaMuxer mux;static boolean fail,published;
 ClipStore(Context c){context=c;} MediaMuxer open(){return mux=new MediaMuxer();}
 void close(){}void discard(){}void publish()throws IOException{if(fail)throw new IOException("publish");published=true;}
 }
 public class Restore{
 public static void main(String[] ignored)throws Exception{
 Context c=new Context(); MediaFormat video=new MediaFormat(),audio=new MediaFormat();
 video.setString("mime","video/avc");video.setInteger("width",720);video.setInteger("height",1600);
 audio.setString("mime","audio/mp4a-latm");audio.setInteger("sample-rate",48000);audio.setInteger("channel-count",2);
 for(MediaFormat f:new MediaFormat[]{video,audio})f.setByteBuffer("csd-0",ByteBuffer.wrap(new byte[]{6,5}));
 Recovery.Session s=new Recovery.Session(new ClipStore(c),video,audio,90);
 ByteBuffer packet=ByteBuffer.wrap(new byte[]{55,20,30});
 for(int i=0;i<25;i++){s.log.append(packet,false,i==0?1:0,16667*i,i);s.log.append(packet,true,0,21333*i,i);}
 s.finish(false);
 StatFs.free=10;
 try{Recovery.restore(c,s.path);throw new AssertionError();}catch(IOException expected){}
 if(!s.path.exists())throw new AssertionError();
 StatFs.free=1000000000L;ClipStore.fail=true;
 try{Recovery.restore(c,s.path);throw new AssertionError();}catch(IOException expected){}
 if(!s.path.exists())throw new AssertionError();
 ClipStore.fail=false;
 if(!Recovery.restore(c,s.path)||s.path.exists()||!ClipStore.published)throw new AssertionError();
 MediaMuxer m=ClipStore.mux;
 if(m.frames[0]!=25||m.frames[1]!=25||m.orientation!=90||!m.finished||m.previous[0]!=24*16667||m.previous[1]!=24*21333)throw new AssertionError();
 ClipStore pending=new ClipStore(c);pending.uri=new android.net.Uri();
 Recovery.Session retry=new Recovery.Session(pending,video,null,0);
 retry.log.append(packet,false,1,12345,1);retry.finish(false);
 ClipStore.unknown=true;
 try{Recovery.restore(c,retry.path);throw new AssertionError();}catch(IOException expected){}
 if(!retry.path.exists())throw new AssertionError("unknown row must retain legacy log");
 ClipStore.unknown=false;ClipStore.publication=true;
 try{Recovery.restore(c,retry.path);throw new AssertionError();}catch(IOException expected){}
 if(!retry.path.exists())throw new AssertionError("publication pending must retain legacy log");
 ClipStore.publication=false;
 if(!Recovery.restore(c,retry.path)||retry.path.exists()||MediaMuxer.last.frames[0]!=1||MediaMuxer.last.tracks!=1)throw new AssertionError();
 android.database.Cursor.pending=0;
 MediaMuxer before=MediaMuxer.last;
 Recovery.Session done=new Recovery.Session(pending,video,null,0);
 done.log.append(packet,false,1,12345,1);done.finish(false);
 if(Recovery.restore(c,done.path)||done.path.exists()||MediaMuxer.last!=before)throw new AssertionError();
 System.out.println("PASS simulated pending URI reuse and already-published duplicate prevention");
 System.out.println("PASS Recovery.Session and restore, mocked Android APIs, CSD, 25+25 samples, timestamps, rotation, low storage and failed publish retries, cleanup");
 }}""")
 sp.run(['javac','-d','.',*map(str,d.glob('*.java'))],cwd=d,check=True)
 sp.run(['java','com.hakunaalabs.screenrecorder.studio.Restore'],cwd=d,check=True)
