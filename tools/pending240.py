"""Production ClipStore pending/publication journal lifecycle, simulated Android MediaStore."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess as sp
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('ClipStore.java'))
with TemporaryDirectory() as td:
 d=Path(td)
 (d/'ClipStore.java').write_bytes(src.read_bytes())
 def mock(pkg,name,content):
  (d/(name+'.java')).write_text('package android.'+pkg+';\n'+content)
 mock('annotation','SuppressLint','public @interface SuppressLint{String[] value();}')
 mock('net','Uri','''public class Uri {
  final String raw;private Uri(String s){raw=s;}public static Uri parse(String s){return new Uri(s);}
  public static Uri fromFile(java.io.File f){return parse(f.getAbsolutePath());}
  public String toString(){return raw;}
 }''')
 mock('provider','MediaStore','''public class MediaStore {
  public static android.net.Uri setIncludePending(android.net.Uri u){return android.net.Uri.parse(u.toString()+"?includePending=1");}
  public static class MediaColumns {public static final String DISPLAY_NAME="name",RELATIVE_PATH="path",OWNER_PACKAGE_NAME="owner",IS_PENDING="pending",MIME_TYPE="mime",DATA="data",SIZE="size",_ID="id",DATE_ADDED="date";}
  public static class Video {public static class Media {public static final android.net.Uri EXTERNAL_CONTENT_URI=android.net.Uri.parse("content://media/external/video/media");public static final String DURATION="duration";}}
 }''')
 mock('content','ContentValues','''public class ContentValues extends java.util.HashMap<String,Object>{
  public void put(String k,String v){super.put(k,v);}public void put(String k,Integer v){super.put(k,v);}public void put(String k,Long v){super.put(k,v);}
 }''')
 mock('content','ContentUris','''public class ContentUris {public static android.net.Uri withAppendedId(android.net.Uri u,long id){return android.net.Uri.parse(u+"/"+id);}}''')
 mock('content','SharedPreferences','''import java.util.*;
 public class SharedPreferences{
  public final Map<String,Object> m=new HashMap<>();public int failCommit=0;
  public Map<String,?> getAll(){return new HashMap<>(m);}public boolean contains(String k){return m.containsKey(k);}public String getString(String k,String fallback){return (String)m.getOrDefault(k,fallback);}
  public Editor edit(){return new Editor();}
  public class Editor{
   Map<String,Object> add=new HashMap<>();Set<String> remove=new HashSet<>();
   public Editor putString(String k,String v){add.put(k,v);return this;}public Editor remove(String k){remove.add(k);return this;}
   public void apply(){m.putAll(add);for(String k:remove)m.remove(k);}
   public boolean commit(){apply();return failCommit==0||--failCommit!=0;}
  }
 }''')
 mock('database','Cursor','''import java.util.*;
 public class Cursor implements java.lang.AutoCloseable{
  final List<Object[]> rows;int position=-1;
  public Cursor(List<Object[]> r){rows=r;}
  public boolean moveToFirst(){position=0;return position<rows.size();}
  public boolean moveToNext(){return ++position<rows.size();}
  public boolean moveToPosition(int i){position=i;return i>=0&&i<rows.size();}
  public int getPosition(){return position;}
  public String getString(int i){Object o=rows.get(position)[i];return o==null?null:String.valueOf(o);}
  public boolean isNull(int i){return rows.get(position)[i]==null;}public int getInt(int i){return ((Number)rows.get(position)[i]).intValue();}
  public long getLong(int i){return ((Number)rows.get(position)[i]).longValue();}
  public void close(){}
 }''')
 mock('content','Context','''import java.util.*;import android.net.Uri;import android.database.Cursor;import android.os.*;
 public class Context{
  public static final String BASE="content://media/external/video/media";
  public static class Row{
   public long id,actual;public String name,owner="studio",path="Movies/1MB Recorder/";public int pending=1;
   Row(long i,String n){id=i;name=n;}
   Object col(String c){switch(c){case "id":return id;case "name":return name;case "owner":return owner;case "path":return path;case "pending":return pending;case "size":return 0L;default:return 0L;}}
  }
  public final SharedPreferences prefs=new SharedPreferences();
  public final Map<Long,Row> rows=new LinkedHashMap<>();
  public boolean crashAfterInsert,failOpen,failUpdate,providerDown,failRead;
  public int deletes,updates,inserts;
  public Context getApplicationContext(){return this;}public Context getContentResolver(){return this;}public String getPackageName(){return "studio";}
  public java.io.File getCacheDir(){return new java.io.File(".");}
  public Row add(String n){Row r=new Row(++inserts,n);rows.put(r.id,r);return r;}
  public Uri uri(Row r){return Uri.parse(BASE+"/"+r.id);}
  Row get(Uri u){try{return rows.get(Long.parseLong(u.toString().split("[?]")[0].substring(BASE.length()+1)));}catch(Exception x){return null;}}
  public Uri insert(Uri u,ContentValues v){Row r=add((String)v.get("name"));if(crashAfterInsert)throw new IllegalArgumentException("simulated process death after insert");return uri(r);}
  public ParcelFileDescriptor openFileDescriptor(Uri u,String mode)throws java.io.IOException{
   if(failOpen&&mode.equals("rw")||failRead&&mode.equals("r"))throw new java.io.IOException("unavailable");
   Row r=get(u);return r==null?null:new ParcelFileDescriptor(r.actual);
  }
  public int delete(Uri u,String s,String[] a){if(rows.remove(get(u)==null?-1L:get(u).id)!=null){deletes++;return 1;}return 0;}
  public int update(Uri u,ContentValues v,String s,String[] args){updates++;Row r=get(u);if(failUpdate||r==null)return 0;r.pending=0;return 1;}
  public Cursor query(Uri u,String[] columns,String s,String[] args,String sort){return query(u,columns,s,args,sort,null);}
  public Cursor query(Uri u,String[] columns,String s,String[] args,String sort,CancellationSignal stop){
   if(providerDown)return null;List<Object[]> out=new ArrayList<>();
   for(Row r:rows.values()){
    // Simulate a provider which hides pending rows by default, even if the
    // SQL selection expressly requests them.
    if(r.pending==1&&!u.toString().contains("includePending=1"))continue;
    boolean collection=u.toString().split("[?]")[0].equals(BASE);
    if(!collection&&r!=get(u))continue;
    if(collection&&args!=null&&(!args[0].equals(r.path)||!args[1].equals(r.name)||r.pending!=1))continue;
    Object[] data=new Object[columns.length];for(int i=0;i<columns.length;i++)data[i]=r.col(columns[i]);out.add(data);
   }
   return new Cursor(out);
  }
 }''')
 mock('os','ParcelFileDescriptor','''public class ParcelFileDescriptor implements java.io.Closeable{
  final long size;public ParcelFileDescriptor(long n){size=n;}public long getStatSize(){return size;}
  public java.io.FileDescriptor getFileDescriptor(){return new java.io.FileDescriptor();}
  public void close()throws java.io.IOException{}
 }''')
 mock('os','Build','public class Build{public static class VERSION{public static int SDK_INT=36;}}')
 mock('os','Environment','''public class Environment{public static final String DIRECTORY_MOVIES="Movies",MEDIA_MOUNTED="mounted";public static String getExternalStorageState(){return MEDIA_MOUNTED;}public static java.io.File getExternalStorageDirectory(){return new java.io.File(".");}}''')
 mock('os','CancellationSignal','public class CancellationSignal{public void throwIfCanceled(){}}')
 mock('os','StatFs','public class StatFs{public StatFs(String s){}public long getAvailableBytes(){return 10000000000L;}}')
 mock('system','StructStatVfs','public class StructStatVfs{public long f_bavail=1000000,f_frsize=4096;}')
 mock('system','Os','public class Os{public static StructStatVfs fstatvfs(java.io.FileDescriptor fd){return new StructStatVfs();}}')
 mock('media','MediaMuxer','''public class MediaMuxer{public static class OutputFormat{public static int MUXER_OUTPUT_MPEG_4;}public MediaMuxer(java.io.FileDescriptor d,int t){}public MediaMuxer(String p,int t){}}''')
 mock('media','MediaMetadataRetriever','''public class MediaMetadataRetriever{public static int METADATA_KEY_DURATION,METADATA_KEY_VIDEO_WIDTH,METADATA_KEY_VIDEO_HEIGHT,METADATA_KEY_VIDEO_ROTATION,METADATA_KEY_BITRATE;public void setDataSource(android.content.Context c,android.net.Uri u){}public void setDataSource(String p){}public String extractMetadata(int k){return "0";}public void release(){}}''')
 mock('media','MediaScannerConnection','public class MediaScannerConnection{public static void scanFile(android.content.Context c,String[] p,String[] m,Object l){}}')
 (d/'Pending240Test.java').write_text('''package com.hakunaalabs.screenrecorder.studio;
 import android.content.*;import android.os.*;import android.net.*;import java.io.*;import java.util.*;
 class Profiles{static SharedPreferences prefs(Context c){return c.prefs;}}
 class MovieSink{static final String PREFIX="fragment229.";MovieSink(ClipStore s,int f){}}
 class RecorderService{static Object current;}
 class ClipPage960{int total,start,count;int[] positions={0};ClipPage960(boolean a,int p){}void match(int p){}}
 public class Pending240Test{
  static int cases;
  static void check(boolean b,String why){if(!b)throw new AssertionError(why);cases++;}
  static String name(int i){return String.format("Studio_20261231_111100_%03d.mp4",i);}
  static void marker(Context c,String key,String value){c.prefs.edit().putString(key,value).apply();}
  static boolean has(Context c,String key){return c.prefs.contains(key);}
  static ClipStore store(Context c,int n){ClipStore s=new ClipStore(c);s.name=name(n);return s;}
  static void failed(ClipStore s)throws Exception{try{s.begin();throw new AssertionError("expected begin failure");}catch(IOException expected){}s.endSession();}
  public static void main(String[] args)throws Exception{
   Context c=new Context();ClipStore s=store(c,1);c.prefs.failCommit=1;failed(s);
   check(c.inserts==0,"preinsert journal commit must succeed before insertion");
   check(ClipStore.reconcilePending(c)==0&&!has(c,s.pendingKey),"no row marker retired");
   c=new Context();s=store(c,2);c.crashAfterInsert=true;failed(s);check(c.rows.size()==1,"insert completed before URI commit");
   c.crashAfterInsert=false;check(ClipStore.reconcilePending(c)==0&&c.rows.isEmpty()&&!has(c,s.pendingKey),"name-only marker repairs empty orphan");
   c=new Context();s=store(c,3);c.failOpen=true;failed(s);check(c.rows.size()==1,"row exists before descriptor opened");
   c.failOpen=false;check(ClipStore.reconcilePending(c)==0&&c.rows.isEmpty()&&!has(c,s.pendingKey),"URI marker empty orphan removed");
   c=new Context();s=store(c,4);c.prefs.failCommit=2;failed(s);check(c.rows.size()==1,"URI commit failure after creation");
   check(ClipStore.reconcilePending(c)==0&&c.rows.isEmpty(),"intent/URI commit failure still discoverable");
   c=new Context();s=store(c,5);s.begin();
   check(ClipStore.reconcilePending(c)==0&&c.rows.size()==1&&c.deletes==0,"active writer protected");
   s.close();s.endSession();check(ClipStore.reconcilePending(c)==0&&c.rows.isEmpty(),"writer ended and empty now deletable");
   c=new Context();Context.Row r=c.add(name(6));r.actual=4096;marker(c,"pending240.nonempty",r.name+"|"+c.uri(r));
   check(ClipStore.reconcilePending(c)==1&&c.rows.size()==1&&c.deletes==0,"provider reports zero but actual bytes preserved");
   c.failRead=true;r.actual=0;check(ClipStore.reconcilePending(c)==1&&c.rows.size()==1,"unknown descriptor size preserved");
   c.failRead=false;r.actual=4096;marker(c,"fragment229.1",r.name+"|"+c.uri(r));
   check(ClipStore.reconcilePending(c)==0&&c.rows.size()==1,"fragment owns pending file");
   c=new Context();r=c.add(name(7));r.owner="other";marker(c,"pending240.foreign",r.name+"|"+c.uri(r));check(ClipStore.reconcilePending(c)==1&&c.deletes==0,"foreign owner not deleted");
   r.owner="studio";r.path="Movies/Unrelated/";check(ClipStore.reconcilePending(c)==1&&c.deletes==0,"wrong path not deleted");
   r.path="Movies/1MB Recorder/";r.owner=null;check(ClipStore.reconcilePending(c)==1&&c.deletes==0,"unknown owner not deleted");
   r.owner="studio";r.pending=0;check(ClipStore.reconcilePending(c)==0&&c.rows.size()==1&&!has(c,"pending240.foreign"),"published row untouched and marker cleared");
   c=new Context();r=c.add(name(8));r.owner=null;marker(c,"pending240.unknown",r.name+"|");
   check(ClipStore.reconcilePending(c)==1&&c.deletes==0&&has(c,"pending240.unknown"),"unknown pre-URI owner marker retained");
   c=new Context();r=c.add(name(8));c.add(r.name);marker(c,"pending240.ambiguous",r.name+"|");
   check(ClipStore.reconcilePending(c)==1&&c.rows.size()==2&&c.deletes==0,"ambiguous name preserves rows");
   c=new Context();r=c.add(name(9));r.actual=100;marker(c,"publish."+r.name,c.uri(r).toString());
   c.providerDown=true;ClipStore.retryPublish(c);check(has(c,"publish."+r.name)&&c.updates==0,"provider unavailable never treated as missing");
   c.providerDown=false;r.owner="other";ClipStore.retryPublish(c);check(c.updates==0&&has(c,"publish."+r.name),"foreign publication not attempted");
   r.owner="studio";ClipStore.retryPublish(c);check(c.updates==1&&r.pending==0&&!has(c,"publish."+r.name),"owned finalized row published");
   ClipStore.retryPublish(c);check(c.updates==1,"no duplicate publication");
   marker(c,"publish."+r.name,c.uri(r).toString());ClipStore.retryPublish(c);check(!has(c,"publish."+r.name)&&c.updates==1,"published journal retired without another update");
   marker(c,"publish."+name(10),Context.BASE+"/999");ClipStore.retryPublish(c);check(!has(c,"publish."+name(10)),"deleted row journal cleared");
   c=new Context();s=store(c,11);s.begin();c.prefs.failCommit=1;s.publish();
   check(c.rows.values().iterator().next().pending==0&&!s.retryJournalFailed&&!has(c,s.pendingKey),"direct publish succeeds after journal commit failure");
   c=new Context();s=store(c,12);s.begin();r=c.rows.values().iterator().next();r.actual=5000;c.prefs.failCommit=1;c.failUpdate=true;
   try{s.publish();throw new AssertionError();}catch(IOException expected){}
   check(s.retryJournalFailed&&s.recoverLater().contains("may not recover"),"double failure is explicit");
   c.prefs.edit().remove("publish."+s.name).apply();s.endSession();check(ClipStore.reconcilePending(c)==1&&c.rows.size()==1,"nonempty unjournaled finalized data retained");
   c=new Context();s=store(c,13);s.begin();s.publish();check(!has(c,s.pendingKey)&&!has(c,"publish."+s.name)&&c.updates==1,"success clears both journals");
   Build.VERSION.SDK_INT=28;c=new Context();s=store(c,14);File dir=new File("Movies/1MB Recorder");dir.mkdirs();
   File existing=new File(dir,s.name);try(FileOutputStream out=new FileOutputStream(existing)){out.write(21);}
   try{s.begin();throw new AssertionError();}catch(IOException expected){}
   s.discard();check(existing.isFile()&&existing.length()==1,"legacy file name collision never deleted");
   Build.VERSION.SDK_INT=36;c=new Context();s=new ClipStore(c,true);s.begin();check(s.pendingKey==null&&c.prefs.getAll().isEmpty(),"benchmark has no persistent intent");s.discard();
   System.out.println("PASS "+cases+" pending storage lifecycle assertions, provider ownership, missing row, crash windows, no duplicate publish and legacy collision");
  }
 }
 ''')
 sp.run(['javac','-d','.',*map(str,d.glob('*.java'))],check=True,cwd=td)
 sp.run(['java','com.hakunaalabs.screenrecorder.studio.Pending240Test'],check=True,cwd=td)
