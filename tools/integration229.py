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
 Context c=new Context();Writer w=new Writer(c,false);w.frameRate=120;w.videoFormat=new MediaFormat();w.start();
 for(int i=0;i<120;i++){
 MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(0,8,i*1000000L/120,i%30==0?1:0);
 w.put(false,ByteBuffer.wrap(new byte[]{0,0,0,1,101,34,54,55}),info,info.presentationTimeUs);
 }
 test(w.finishWithin(1000000L,5000)&&w.saved&&w.videoCount==120&&Profiles.p.getAll().isEmpty());
 MovieSink sink=new MovieSink(new ClipStore(c),120);sink.addTrack(new MediaFormat());sink.start();
 for(int i=0;i<100;i++)sink.movie.sample(false,i==0,i*8333L,ByteBuffer.wrap(new byte[]{0,0,0,1,101,24}),i*8);
 long complete=sink.movie.validEnd;sink.release();sink.store.close();MovieSink.active.clear();
 try(FileOutputStream f=new FileOutputStream("sample.mp4",true)){f.write(new byte[333]);}
 Profiles.p.putBoolean(MovieSink.PREF,false);
 long[] progress={-1,0};
 test(MovieSink.recover(c,(pos,total)->{
   test(pos>=progress[0]&&pos<=total);progress[0]=pos;progress[1]++;
   if(pos==0)Profiles.p.putString("fragment229.9001","Studio_20261230_101011_123.mp4|videos/2");
 })[0]==1&&ClipStore.published==2&&new File("sample.mp4").length()==complete+8);
 test(progress[0]==complete&&progress[1]>=2&&Profiles.p.getAll().containsKey("fragment229.9001"));
 Profiles.p.remove("fragment229.9001");
 test(MovieSink.recover(c)[0]==0&&ClipStore.published==2);
 Profiles.p.putString(sink.key,sink.store.name+"|videos/1");android.database.Cursor.pending=0;
 test(MovieSink.recover(c)[0]==0&&ClipStore.published==2&&Profiles.p.getAll().size()==1&&!MovieSink.enabled(c));
 try(RandomAccessFile tiny=new RandomAccessFile("sample.mp4","rw")){tiny.setLength(24);}
 Profiles.p.putString(sink.key,sink.store.name+"|videos/1");
 test(MovieSink.recover(c)[0]==0&&c.removed==0);
 android.database.Cursor.pending=1;
 // Pending but unverified owner/name/path or provider unavailable: retain the
 // marker and never delete. A finalized row awaiting publish must also remain.
 Profiles.p.putString(sink.key,sink.store.name+"|videos/1");
 ClipStore.rowOverride=ClipStore.UNKNOWN;
 test(MovieSink.recover(c)[1]==1&&c.removed==0&&Profiles.p.getAll().containsKey(sink.key));
 ClipStore.rowOverride=ClipStore.OWN_PENDING;ClipStore.publicationPending=true;
 test(MovieSink.recover(c)[1]==1&&c.removed==0&&Profiles.p.getAll().containsKey(sink.key));
 ClipStore.publicationPending=false;ClipStore.rowOverride=-1;
 Profiles.p.putString(sink.key,sink.store.name+"|videos/1");
 test(MovieSink.recover(c)[0]==0&&c.removed==1&&Profiles.p.getAll().size()==1);
 System.out.println("PASS repair snapshot excludes new sessions, reports progress, preserves published rows and removes owned pending short file");
 Writer plain=new Writer(c,true);plain.orientation=90;plain.frameRate=120;
 plain.videoFormat=new MediaFormat();plain.audioFormat=new MediaFormat();
 for(int i=0;i<30;i++)for(int t=0;t<2;t++){
    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    info.set(0,8,i*(t==0?8333L:21333L),i==0&&t==0?1:0);
    plain.put(t==1,ByteBuffer.wrap(new byte[]{55,2,3,4,5,6,7,8}),info,info.presentationTimeUs);
 }
 plain.start();test(plain.finishWithin(700000,5000)&&plain.saved);
 MediaMuxer m=plain.mux.standard;
 test(m!=null&&m.finished&&m.orientation==90&&m.frames[0]==30&&m.frames[1]==30);
 test(m.previous[0]==700000&&m.previous[1]==29*21333L);
 test(plain.mux.movie==null&&!plain.mux.registered&&plain.mux.key==null&&MovieSink.active.isEmpty());
 test(Profiles.p.getAll().size()==1&&!MovieSink.enabled(c));
 MovieSink frozen=new MovieSink(new ClipStore(c),60);
 Profiles.p.putBoolean(MovieSink.PREF,true);
 test(frozen.standard!=null&&MovieSink.enabled(c));frozen.release();frozen.store.close();
 MovieSink again=new MovieSink(new ClipStore(c),60);
 test(again.standard==null);again.release();again.store.close();
 // New initialization fault must remain pending, never publish/delete.
 try(RandomAccessFile reset=new RandomAccessFile("sample.mp4","rw")){reset.setLength(0);}
 MovieSink guarded=new MovieSink(new ClipStore(c),120);guarded.addTrack(new MediaFormat());guarded.start();
 guarded.movie.sample(false,true,0,ByteBuffer.wrap(new byte[]{0,0,0,1,101,24}),0);guarded.movie.idle(120);
 guarded.release();guarded.store.close();MovieSink.active.clear();
 java.nio.file.Path sample=java.nio.file.Paths.get("sample.mp4");byte[] valid=java.nio.file.Files.readAllBytes(sample),bad=valid.clone();
 bad[76]^=1;java.nio.file.Files.write(sample,bad);
 int prevPublished=ClipStore.published,prevRemoved=c.removed;
 int[] outcome=MovieSink.recover(c);
 test(outcome[0]==0&&outcome[1]==1&&outcome[2]==1&&ClipStore.published==prevPublished&&c.removed==prevRemoved&&Profiles.p.getAll().containsKey(guarded.key));
 test(java.util.Arrays.equals(bad,java.nio.file.Files.readAllBytes(sample)));
 java.nio.file.Files.write(sample,valid);test(MovieSink.recover(c)[0]==1&&ClipStore.published==prevPublished+1&&!Profiles.p.getAll().containsKey(guarded.key));
 System.out.println("PASS corrupted initialization never published or deleted; pending journal and exact bytes retained; valid control recovers");
 System.out.println("PASS default ON, interrupted ON recovery with OFF selected, standard MP4 dispatch, 30 video + 30 audio samples, 90 degree rotation, EOS, no marker, session isolation, ON restored");
 System.out.println("PASS production Writer and MovieSink with stub Android storage, 120 packets, marker cleanup, damaged tail repair, duplicate prevention");
 }}""")
 sp.run(['javac','-d','.',*map(str,d.glob('*.java'))],check=True,cwd=wd)
 sp.run(['java','com.hakunaalabs.screenrecorder.studio.Integration'],check=True,cwd=wd)
