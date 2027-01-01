"""Real Writer, MovieSink and Fragments with a temporary filesystem and Android test doubles."""
import subprocess as sp,tempfile
from pathlib import Path
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('Fragments.java')).parent
with tempfile.TemporaryDirectory() as wd:
 d=Path(wd)
 for name in ['Writer','Fragments','MovieSink','Policy']:
  (d/(name+'.java')).write_bytes((src/(name+'.java')).read_bytes())
 for f in ('android/media/MediaMuxer.java','android/os/SystemClock.java','android/media/MediaCodec.java'):
  (d/Path(f).name).write_bytes((root/'writer-tests'/f).read_bytes())
 def mock(pkg,name,s):
  (d/(name+'.java')).write_text('package android.'+pkg+'; public class '+name+'{'+s+'}')
 mock('media','MediaFormat','''public int getInteger(String k){return k.equals("width")?720:1600;}public String getString(String k){return "video/avc";}public boolean containsKey(String k){return false;}
 public java.nio.ByteBuffer getByteBuffer(String k){return k.equals("csd-0")?java.nio.ByteBuffer.wrap(new byte[]{0,0,0,1,103,66,0,31,11,0,0,0,1,104,12}):null;}''')
 mock('provider','MediaStore','public static class MediaColumns{public static String OWNER_PACKAGE_NAME="owner",IS_PENDING="p";}')
 mock('net','Uri','public String toString(){return "videos/1";} public static Uri parse(String s){return new Uri();}')
 mock('database','Cursor','public static int pending=1;public boolean moveToFirst(){return true;} public int getInt(int i){return pending;}public String getString(int i){return "studio";}public void close(){}')
 a=d/'Cursor.java';a.write_text(a.read_text().replace('class Cursor{','class Cursor implements AutoCloseable{'))
 mock('content','SharedPreferences','''java.util.Map<String,String>m=new java.util.HashMap<>(); public boolean getBoolean(String k,boolean def){return m.containsKey(k)?Boolean.parseBoolean(m.get(k)):def;}public SharedPreferences putBoolean(String k,boolean b){return putString(k,String.valueOf(b));}public SharedPreferences edit(){return this;}public SharedPreferences putString(String k,String v){m.put(k,v);return this;}public boolean commit(){return true;} public SharedPreferences remove(String k){m.remove(k);return this;}public void apply(){}public java.util.Map<String,?> getAll(){return new java.util.HashMap<>(m);}''')
 mock('content','Context','''public int removed; public int delete(Object... o){removed++;return 1;}public String getPackageName(){return "studio";}public Context getContentResolver(){return this;}public android.database.Cursor query(Object... o){return new android.database.Cursor();} public android.os.ParcelFileDescriptor openFileDescriptor(Object...o)throws java.io.IOException{return new android.os.ParcelFileDescriptor();}''')
 mock('os','Build','public static class VERSION{public static int SDK_INT=36;}')
 mock('os','Environment','public static java.io.File getExternalStorageDirectory(){return new java.io.File(".");}')
 mock('util','Log','public static int w(String a,String b,Throwable e){e.printStackTrace();return 0;}')
 (d/'ParcelFileDescriptor.java').write_text("""package android.os;import java.io.*;
 public class ParcelFileDescriptor implements Closeable{
 RandomAccessFile file;
 public ParcelFileDescriptor()throws IOException{file=new RandomAccessFile("sample.mp4","rw");}
 public FileDescriptor getFileDescriptor()throws IOException{return file.getFD();}
 public static ParcelFileDescriptor dup(FileDescriptor f)throws IOException{return new ParcelFileDescriptor();}
 public void close()throws IOException{file.close();}
 public static class AutoCloseOutputStream extends FileOutputStream{public AutoCloseOutputStream(ParcelFileDescriptor fd)throws IOException{super(fd.getFileDescriptor());}}
 public static class AutoCloseInputStream extends FileInputStream{public AutoCloseInputStream(ParcelFileDescriptor fd)throws IOException{super(fd.getFileDescriptor());}}
 }""")
 (d/'Integration.java').write_text("""package com.hakunaalabs.screenrecorder.studio;
 import android.content.*;import android.media.*;import android.os.*;import java.io.*;import java.nio.*;
 class Profiles { static SharedPreferences p=new SharedPreferences();static SharedPreferences prefs(Context c){return p;} }
 class Recovery {static boolean space(Context c,long n){return true;}}
 class ClipStore{ boolean replacementPending269; boolean journalFinished266(){return true;} void endSession(){}
 static final int MISSING=0,OWN_PENDING=1,OWN_PUBLISHED=2,UNKNOWN=3;
 static int rowOverride=-1;static boolean publicationPending;
 static boolean validAddress(String s){return s.matches("videos/[0-9]+");}
 static int rowState(Context c,android.net.Uri u,String name){return rowOverride>=0?rowOverride:android.database.Cursor.pending==0?OWN_PUBLISHED:OWN_PENDING;}
 static boolean hasPublication(Context c,String name,android.net.Uri u){return publicationPending;}
 Context context;File old;ParcelFileDescriptor fd;boolean temporary;static int published;
 String name="Studio_20261230_101010_123.mp4";android.net.Uri uri;static String FOLDER=".",COLLECTION="videos";
 ClipStore(Context c){context=c;}ClipStore(Context c,boolean t){context=c;temporary=t;}
 static boolean mounted(){return true;}void begin()throws IOException{uri=new android.net.Uri();fd=new ParcelFileDescriptor();}
 MediaMuxer open()throws IOException{begin();return new MediaMuxer();}
 MovieSink output(int fps)throws IOException{return new MovieSink(this,fps);}
 boolean lowSpace(){return false;}void close(){try{if(fd!=null)fd.close();}catch(Exception e){}}
 void publish(){published++;close();}void discard(){throw new AssertionError();}String recoverLater(){return "";}
 }
 public class Integration{
 static void test(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[]args)throws Exception{
 for(String reason:new String[]{"User stopped","Android ended screen sharing","Android stopped the recording service","Emergency heat. Recording stopped.","User stopped after idle resume","audio timeout"}){
 Context c=new Context();Writer w=new Writer(c,false);w.frameRate=120;w.videoFormat=new MediaFormat();w.start();
 for(int i=0;i<4;i++){
 MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(0,8,new long[]{24691,252109,291396,644232}[i],i==0?1:0);
 w.put(false,ByteBuffer.wrap(new byte[]{0,0,0,1,101,34,54,55}),info,info.presentationTimeUs);
 }
 Thread.sleep(300);
 boolean eos=!reason.startsWith("resume");
 String error=reason.contains("timeout")?reason:"";
 boolean clean=Policy.cleanUserStop(reason.startsWith("audio")?"User stopped":reason,eos,eos,error);
 boolean controlled=Policy.explicitEnd(reason.startsWith("audio")||reason.startsWith("User")?"User stopped":reason,reason.startsWith("Emergency heat."));
 test(w.finishWithin(controlled?57650009:0,5000)&&w.saved&&w.videoCount==4);
 try(RandomAccessFile r=new RandomAccessFile("sample.mp4","r")){
 r.seek(112);test(r.readLong()==57650009);r.seek(112);System.out.println(reason+" | header us="+r.readLong()+" | saved="+w.saved);
 }
 }
 }}""")
 sp.run(['javac','-d','.',*map(str,d.glob('*.java'))],check=True,cwd=wd)
 sp.run(['java','com.hakunaalabs.screenrecorder.studio.Integration'],check=True,cwd=wd)
