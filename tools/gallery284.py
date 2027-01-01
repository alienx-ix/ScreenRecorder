"""Production ClipStore pending/publication journal lifecycle, simulated Android MediaStore."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess as sp
root=Path(__file__).resolve().parent
src=next((root.parent/'src').rglob('ClipStore.java'))
with TemporaryDirectory() as td:
 d=Path(td)
 (d/'ClipStore.java').write_bytes(src.read_bytes())
 (d/'HomeScreen271.java').write_bytes((src.parent/'HomeScreen271.java').read_bytes())
 (d/'ClipPage960.java').write_bytes((src.parent/'ClipPage960.java').read_bytes())
 (d/'GalleryFilter284.java').write_bytes((src.parent/'GalleryFilter284.java').read_bytes())
 (d/'FileSeal269.java').write_bytes((src.parent/'FileSeal269.java').read_bytes())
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
   public long id,actual,date;public Long shownSize=0L;public long duration=5000;public int dataTag;public String name,owner="studio",path="Movies/1MB Recorder/";public int pending=1;
   Row(long i,String n){id=i;date=i;name=n;}
   Object col(String c){switch(c){case "id":return id;case "name":return name;case "owner":return owner;case "path":return path;case "pending":return pending;case "size":return shownSize;case "duration":return duration;case "date":return date;default:return 0L;}}
  }
  public final SharedPreferences prefs=new SharedPreferences();
  public final Map<Long,Row> rows=new LinkedHashMap<>();
  public boolean crashAfterInsert,failOpen,failUpdate,providerDown,failRead,failDelete;public boolean failAfterUpdate,corruptAfterUpdate;
  public int deletes,updates,inserts;
  public Context getApplicationContext(){return this;}public Context getContentResolver(){return this;}public String getPackageName(){return "studio";}
  public java.io.File getCacheDir(){return new java.io.File(".");}
  public Row add(String n){Row r=new Row(++inserts,n);rows.put(r.id,r);return r;}
  public Uri uri(Row r){return Uri.parse(BASE+"/"+r.id);}
  Row get(Uri u){try{return rows.get(Long.parseLong(u.toString().split("[?]")[0].substring(BASE.length()+1)));}catch(Exception x){return null;}}
  public Uri insert(Uri u,ContentValues v){Row r=add((String)v.get("name"));if(crashAfterInsert)throw new IllegalArgumentException("simulated process death after insert");return uri(r);}
  public ParcelFileDescriptor openFileDescriptor(Uri u,String mode)throws java.io.IOException{
   if(failOpen&&mode.equals("rw")||failRead&&mode.equals("r"))throw new java.io.IOException("unavailable");
   Row r=get(u);return r==null?null:new ParcelFileDescriptor(r.actual,r.dataTag);
  }
  public int delete(Uri u,String s,String[] a){if(failDelete)return 0;if(rows.remove(get(u)==null?-1L:get(u).id)!=null){deletes++;return 1;}return 0;}
  public int update(Uri u,ContentValues v,String s,String[] args){updates++;Row r=get(u);if(failUpdate||r==null)return 0;r.pending=0;if(corruptAfterUpdate){corruptAfterUpdate=false;r.dataTag^=1;}if(failAfterUpdate){failAfterUpdate=false;return 0;}return 1;}
  public Cursor query(Uri u,String[] columns,String s,String[] args,String sort){return query(u,columns,s,args,sort,null);}
  public Cursor query(Uri u,String[] columns,String s,String[] args,String sort,CancellationSignal stop){
   if(providerDown)return null;List<Object[]> out=new ArrayList<>();
   for(Row r:rows.values()){
    // Simulate a provider which hides pending rows by default, even if the
    // SQL selection expressly requests them.
    if(r.pending==1&&!u.toString().contains("includePending=1"))continue;
    boolean collection=u.toString().split("[?]")[0].equals(BASE);
    if(!collection&&r!=get(u))continue;
    boolean listing=collection&&args!=null&&"Studio_%.mp4".equals(args[1]);
    if(listing){if(!args[0].equals(r.path)||r.pending!=0||!r.name.startsWith("Studio_")||!r.name.endsWith(".mp4"))continue;}
    else if(collection&&args!=null&&(!args[0].equals(r.path)||!args[1].equals(r.name)||r.pending!=1))continue;
    Object[] data=new Object[columns.length];for(int i=0;i<columns.length;i++)data[i]=r.col(columns[i]);out.add(data);
   }
   if(args!=null&&"Studio_%.mp4".equals(args[1]))java.util.Collections.reverse(out);
   return new Cursor(out);
  }
 }''')
 mock('os','ParcelFileDescriptor','''public class ParcelFileDescriptor implements java.io.Closeable{
  final long size; final java.io.File path; final java.io.RandomAccessFile file;
  public ParcelFileDescriptor(long n,int tag)throws java.io.IOException{
    size=n;path=java.io.File.createTempFile("mock-recorder",".bin");file=new java.io.RandomAccessFile(path,"rw");file.setLength(n);
    if(n>0){file.seek(0);file.write(tag);file.seek(0);}
  }
  public long getStatSize(){return size;}
  public java.io.FileDescriptor getFileDescriptor()throws java.io.IOException{return file.getFD();}
  public void close()throws java.io.IOException{try{file.close();}finally{path.delete();}}
  public static class AutoCloseInputStream extends java.io.FileInputStream{final ParcelFileDescriptor owner;
   public AutoCloseInputStream(ParcelFileDescriptor fd)throws java.io.IOException{super(fd.getFileDescriptor());owner=fd;}
   public void close()throws java.io.IOException{try{super.close();}finally{owner.close();}}
  }
 }''')
 mock('os','Build','public class Build{public static class VERSION{public static int SDK_INT=36;}}')
 mock('os','Environment','''public class Environment{public static final String DIRECTORY_MOVIES="Movies",MEDIA_MOUNTED="mounted";public static String getExternalStorageState(){return MEDIA_MOUNTED;}public static java.io.File getExternalStorageDirectory(){return new java.io.File(".");}}''')
 mock('os','CancellationSignal','public class CancellationSignal{public int left=Integer.MAX_VALUE;public void throwIfCanceled(){if(--left<=0)throw new IllegalStateException("cancelled");}}')
 mock('os','StatFs','public class StatFs{public StatFs(String s){}public long getAvailableBytes(){return 10000000000L;}public long getTotalBytes(){return 64000000000L;}}')
 mock('system','StructStatVfs','public class StructStatVfs{public long f_bavail=1000000,f_frsize=4096;}')
 mock('system','Os','public class Os{public static boolean failRename;public static StructStatVfs fstatvfs(java.io.FileDescriptor fd){return new StructStatVfs();}public static void rename(String a,String b)throws java.io.IOException{if(failRename)throw new java.io.IOException("rename");java.nio.file.Files.move(java.nio.file.Paths.get(a),java.nio.file.Paths.get(b),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}}')
 mock('media','MediaMuxer','''public class MediaMuxer{public static class OutputFormat{public static int MUXER_OUTPUT_MPEG_4;}public MediaMuxer(java.io.FileDescriptor d,int t){}public MediaMuxer(String p,int t){}}''')
 mock('media','MediaMetadataRetriever','''public class MediaMetadataRetriever{public static int METADATA_KEY_DURATION,METADATA_KEY_VIDEO_WIDTH,METADATA_KEY_VIDEO_HEIGHT,METADATA_KEY_VIDEO_ROTATION,METADATA_KEY_BITRATE;public void setDataSource(android.content.Context c,android.net.Uri u){}public void setDataSource(String p){}public String extractMetadata(int k){return "0";}public void release(){}}''')
 mock('media','MediaScannerConnection','public class MediaScannerConnection{public static void scanFile(android.content.Context c,String[] p,String[] m,Object l){}}')
 (d/'Pending240Test.java').write_text('''package com.hakunaalabs.screenrecorder.prototype;
 import android.content.*;import android.os.*;import android.net.*;import java.io.*;import java.util.*;
 class Profiles{static SharedPreferences prefs(Context c){return c.prefs;}}
 class MovieSink{static final String PREFIX="fragment229.";MovieSink(ClipStore s,int f){}}
 class RecorderService{static Object current;}
 public class Pending240Test{
  static int cases;
  static void check(boolean b,String why){if(!b)throw new AssertionError(why);cases++;}
  static String name(int i){return String.format("Studio_20261231_111100_%03d.mp4",i);}
  static void marker(Context c,String key,String value){c.prefs.edit().putString(key,value).apply();}
  static boolean has(Context c,String key){return c.prefs.contains(key);}
  static String seal(Context.Row r)throws Exception{byte[] a=new byte[(int)r.actual];if(a.length>0)a[0]=(byte)r.dataTag;
    byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(a);StringBuilder h=new StringBuilder();
    for(byte x:hash)h.append(String.format("%02x",x&255));return r.actual+"|"+h;}
  static String pair(Context c,Context.Row o,Context.Row n)throws Exception{return o.name+"|"+c.uri(o)+"|"+n.name+"|"+c.uri(n)+"|"+seal(n);}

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
   c=new Context();s=store(c,15);s.begin();
   check(s.journalFinished266(),"finished standard original gets publication record");
   Context.Row original=c.rows.values().iterator().next();original.actual=50000;
   ClipStore temp=store(c,16);temp.candidate266=true;temp.begin();
   for(Context.Row row:c.rows.values())if(row!=original)row.actual=9000;
   check(ClipStore.reconcilePending(c)==0&&c.rows.size()==2,"active candidate protected");
   s.close();s.endSession();temp.close();temp.endSession();
   check(ClipStore.reconcilePending(c)==0&&c.rows.size()==1&&c.rows.containsValue(original),"only abandoned candidate removed");
   ClipStore.retryPublish(c);check(original.pending==0,"original published after optional interruption");
   c=new Context();r=c.add(name(17));r.actual=5000;r.owner="other";marker(c,"pending240.tail266.foreign",r.name+"|"+c.uri(r));
   ClipStore.reconcilePending(c);check(c.rows.size()==1&&c.deletes==0,"foreign candidate never deleted");
   Build.VERSION.SDK_INT=28;c=new Context();s=store(c,14);File dir=new File("Movies/1MB Recorder");dir.mkdirs();
   File existing=new File(dir,s.name);try(FileOutputStream out=new FileOutputStream(existing)){out.write(21);}
   try{s.begin();throw new AssertionError();}catch(IOException expected){}
   s.discard();check(existing.isFile()&&existing.length()==1,"legacy file name collision never deleted");
   // Exact production pair journal: explore before/after publish, failure, unknown owner,
   // candidate missing, original missing, old published, and an active writer.
   Build.VERSION.SDK_INT=36;
   for(int mode=0;mode<10;mode++){
    c=new Context();Context.Row o=c.add(name(101)),n=c.add(name(102));o.actual=5000;n.actual=6000;
    String op=o.name+"|"+c.uri(o),np=n.name+"|"+c.uri(n);
    marker(c,"replace268.test",pair(c,o,n));
    marker(c,"publish."+o.name,c.uri(o).toString());marker(c,"publish."+n.name,c.uri(n).toString());
    marker(c,"fragment229.22",op);marker(c,"pending240.tail266.test",np);
    if(mode==1||mode==2||mode==5||mode==7)n.pending=0;
    if(mode==2)c.failDelete=true;
    if(mode==3)c.providerDown=true;
    if(mode==4)n.owner="foreign";
    if(mode==5)o.pending=0;
    if(mode==6)c.rows.remove(n.id);
    if(mode==7)c.rows.remove(o.id);
    if(mode==8)c.rows.remove(o.id);
    if(mode==9)o.pending=0;
    ClipStore.retryPublish(c);
    if(mode==0||mode==6||mode==9)check(c.rows.size()==1&&c.rows.containsValue(o)&&o.pending==0&&!has(c,"replace268.test"),"original chosen "+mode);
    if(mode==1||mode==7||mode==8)check(c.rows.size()==1&&c.rows.containsValue(n)&&n.pending==0&&!has(c,"replace268.test")&&!has(c,"fragment229.22"),"candidate chosen "+mode);
    if(mode==2||mode==3||mode==4){
     check(o.pending==1&&c.rows.size()==2&&has(c,"replace268.test"),"ambiguous state retains both without publishing original "+mode);
     if(mode==2){c.failDelete=false;ClipStore.retryPublish(c);check(c.rows.size()==1&&c.rows.containsValue(n)&&!has(c,"replace268.test"),"deletion retried safely");}
    }
    if(mode==5)check(c.rows.size()==2&&c.deletes==0&&!has(c,"replace268.test"),"both previously visible never auto-deleted");
   }
   // Replayed stale pair with identical display names on unrelated URIs.
   for(int mode=0;mode<3;mode++){
    c=new Context();Context.Row o=c.add(name(121)),n=c.add(name(122)),other=c.add(o.name);
    o.actual=5000;n.actual=6000;other.actual=7000;
    marker(c,"replace268.stale",pair(c,o,n));
    marker(c,"publish."+o.name,c.uri(other).toString()); // ambiguous name-key now belongs to another recording
    if(mode==1)c.rows.remove(n.id);
    if(mode==2)n.pending=0;
    ClipStore.resolveReplacement268(c);
    check(c.rows.containsValue(other)&&other.pending==1&&has(c,"publish."+o.name),"other URI untouched "+mode);
    if(mode==2)check(!c.rows.containsValue(o)&&c.rows.containsValue(n)&&n.pending==0,"published replacement converges");
    else check(c.rows.containsValue(o)&&o.pending==0&&!c.rows.containsValue(n),"original converges despite stale candidate or name alias");
    int updates=c.updates,deletes=c.deletes;ClipStore.resolveReplacement268(c);
    check(c.updates==updates&&c.deletes==deletes&&!has(c,"replace268.stale"),"idempotent pair reconciliation");
   }
   // Commit actual verified replacement. Kill after publication before old discard.
   c=new Context();s=store(c,110);s.begin();s.journalFinished266();temp=store(c,111);temp.candidate266=true;temp.begin();
   for(Context.Row rr:c.rows.values())rr.actual=5000;
   c.failDelete=true;ClipStore chosen=temp.commitReplacement270(s,temp.prepareSeal270(6000),6000);
   check(chosen==temp&&c.rows.size()==2&&s.replacementPending269,"candidate published before original retired; failed cleanup deferred");c.failDelete=false;
   s.close();s.endSession();temp.endSession();ClipStore.retryPublish(c);
   check(c.rows.size()==1&&c.rows.values().iterator().next().name.equals(temp.name),"crash window leaves one recording");
   // Failed pair journal cannot publish candidate; original survives.
   c=new Context();s=store(c,112);s.begin();s.journalFinished266();temp=store(c,113);temp.candidate266=true;temp.begin();c.prefs.failCommit=1;
   for(Context.Row rr:c.rows.values())rr.actual=5000;try{temp.commitReplacement270(s,temp.prepareSeal270(6000),6000);throw new AssertionError("expected journal failure");}catch(IOException expected){}
   check(c.updates==0&&c.rows.size()==2,"pair journal gate");
   temp.discard();s.publish();check(c.rows.size()==1&&c.rows.values().iterator().next().name.equals(s.name),"original publication fallback");
   // Legacy scratch uses atomic same-directory move and one public destination.
   Build.VERSION.SDK_INT=28;c=new Context();s=store(c,114);s.begin();temp=store(c,115);temp.candidate266=true;temp.begin();
   File oldFile=s.old,scratchFile=temp.old;try(FileOutputStream out=new FileOutputStream(oldFile)){out.write(21);}try(FileOutputStream out=new FileOutputStream(scratchFile)){out.write(42);}
   android.system.Os.failRename=true;
   try{temp.commitReplacement270(s,temp.prepareSeal270(6000),6000);throw new AssertionError();}catch(IOException expected){}
   check(java.nio.file.Files.readAllBytes(oldFile.toPath())[0]==21&&scratchFile.exists(),"legacy rename failure retains original");
   android.system.Os.failRename=false;
   check(temp.commitReplacement270(s,temp.prepareSeal270(6000),6000)==s&&!scratchFile.exists()&&java.nio.file.Files.readAllBytes(oldFile.toPath())[0]==42,"legacy atomic replacement");
   s.discard();c=new Context();temp=store(c,116);temp.candidate266=true;temp.begin();scratchFile=temp.old;temp.endSession();
   ClipStore.retryPublish(c);check(!scratchFile.exists(),"abandoned legacy scratch cleaned only by journal");
   // Independent faults from v0.2.68: finalized original is journaled before
   // optional processing, so an interruption before candidate creation is recoverable.
   Build.VERSION.SDK_INT=36;c=new Context();s=store(c,180);s.begin();r=c.rows.values().iterator().next();r.actual=50000;
   check(s.journalFinished266(),"journal before optional work");s.close();s.endSession();ClipStore.retryPublish(c);
   check(r.pending==0,"standard original visible after optional pre-copy interruption");
   // A published candidate can become empty or same-size corrupted after restart.
   for(int mode=0;mode<4;mode++){
     c=new Context();Context.Row old=c.add(name(181)),n=c.add(name(182));old.actual=50000;n.actual=60000;n.pending=0;
     marker(c,"replace268.sealed",pair(c,old,n));marker(c,"publish."+old.name,c.uri(old).toString());
     if(mode==0)n.actual=0;if(mode==1)n.dataTag=7;if(mode==2)c.failRead=true;
     ClipStore.retryPublish(c);
     if(mode==0)check(c.rows.size()==1&&c.rows.containsValue(old)&&old.pending==0,"empty candidate removed only after original visible");
     if(mode==1)check(c.rows.size()==2&&old.pending==0&&c.rows.containsValue(old),"same-size corrupt candidate retains original and visible file");
     if(mode==2){check(old.pending==1&&c.rows.size()==2&&has(c,"replace268.sealed"),"unreadable candidate never retires original");c.failRead=false;ClipStore.retryPublish(c);check(c.rows.size()==1&&c.rows.containsValue(n),"read retry converges");}
     if(mode==3)check(c.rows.size()==1&&c.rows.containsValue(n)&&n.pending==0,"verified replacement retires original");
   }
   // An older v0.2.68 pair lacks the seal: prefer original over deletion.
   c=new Context();Context.Row unsealedOld=c.add(name(185)),unsealedNew=c.add(name(186));unsealedOld.actual=10000;unsealedNew.actual=10000;unsealedNew.pending=0;
   marker(c,"replace268.legacy",unsealedOld.name+"|"+c.uri(unsealedOld)+"|"+unsealedNew.name+"|"+c.uri(unsealedNew));
   ClipStore.retryPublish(c);check(c.rows.size()==2&&unsealedOld.pending==0,"unsealed legacy pair retains original");
   // Ambiguous provider update, failed cleanup: defer both until recovery, then exactly one.
   c=new Context();s=store(c,183);s.begin();s.journalFinished266();temp=store(c,184);temp.candidate266=true;temp.begin();
   for(Context.Row rr:c.rows.values())rr.actual=5000;
   c.failAfterUpdate=true;c.failDelete=true;
   try{temp.commitReplacement270(s,temp.prepareSeal270(6000),6000);throw new AssertionError("expected ambiguous reply");}catch(IOException expected){}
   check(s.replacementPending269&&c.rows.size()==2,"ambiguous transaction owns resolution; do not publish original");
   temp.close();temp.endSession();s.close();s.endSession();c.failDelete=false;
   ClipStore.retryPublish(c);check(c.rows.size()==1&&c.rows.values().iterator().next().name.equals(temp.name),"ambiguous update reconciles once");
   int up=c.updates,del=c.deletes;ClipStore.retryPublish(c);check(up==c.updates&&del==c.deletes,"ambiguous retry idempotent");
   // Corruption after normal candidate publication but before retiring the original
   // is detected by a second full byte seal. The visible damaged file is preserved.
   c=new Context();s=store(c,187);s.begin();s.journalFinished266();temp=store(c,188);temp.candidate266=true;temp.begin();
   for(Context.Row rr:c.rows.values())rr.actual=5000;
   c.corruptAfterUpdate=true;
   try{temp.commitReplacement270(s,temp.prepareSeal270(6000),6000);throw new AssertionError("expected post-publish seal mismatch");}catch(IOException expected){}
   check(s.replacementPending269&&c.deletes==0&&c.rows.size()==2,"post-publication same-size corruption cannot retire original");
   temp.close();temp.endSession();s.close();s.endSession();ClipStore.retryPublish(c);
   check(c.rows.size()==2&&c.rows.values().iterator().next().pending==0,"safe original visible after post-publish damage");
   // Empty candidate cleanup failure after original becomes visible, then retry.
   c=new Context();Context.Row old=c.add(name(189)),empty=c.add(name(190));old.actual=5000;empty.actual=6000;empty.pending=0;
   marker(c,"replace268.empty-retry",pair(c,old,empty));empty.actual=0;c.failDelete=true;
   ClipStore.retryPublish(c);check(old.pending==0&&c.rows.size()==2&&has(c,"replace268.empty-retry"),"empty cleanup failure retains safe original and journal");
   c.failDelete=false;ClipStore.retryPublish(c);check(c.rows.size()==1&&c.rows.containsValue(old),"empty cleanup retry converges");
   // Already active recording suppresses background recovery I/O.
   c=new Context();old=c.add(name(191));Context.Row replacement=c.add(name(192));old.actual=5000;replacement.actual=6000;replacement.pending=0;
   marker(c,"replace268.active",pair(c,old,replacement));RecorderService.current=new Object();
   ClipStore.retryPublish(c);check(c.rows.size()==2&&c.updates==0&&c.deletes==0,"recovery pauses during capture");
   RecorderService.current=null;ClipStore.retryPublish(c);check(c.rows.size()==1&&c.rows.containsValue(replacement),"resume recovery after capture");
   // Too little optional save time: do not expose a candidate that cannot be sealed twice.
   c=new Context();s=store(c,193);s.begin();s.journalFinished266();temp=store(c,194);temp.candidate266=true;temp.begin();
   for(Context.Row rr:c.rows.values())rr.actual=5000;
   try{temp.commitReplacement270(s,temp.prepareSeal270(6000),50);throw new AssertionError("expected inadequate verification time");}catch(IOException expected){}
   check(c.updates==0&&!s.replacementPending269,"deadline rejected before candidate publication");
   temp.discard();s.publish();check(c.rows.size()==1&&c.rows.values().iterator().next().name.equals(s.name),"deadline fallback normal original");
   // v0.2.69 gap: candidate altered after semantic verification and before
   // publication. The pre-verification seal must match after verification.
   Build.VERSION.SDK_INT=36;c=new Context();s=store(c,201);s.begin();s.journalFinished266();temp=store(c,202);temp.candidate266=true;temp.begin();
   Context.Row keep=null,mutated=null;for(Context.Row rr:c.rows.values()){rr.actual=5000;if(rr.name.equals(s.name))keep=rr;else mutated=rr;}
   FileSeal269 verified=temp.prepareSeal270(6000);mutated.dataTag=33;
   try{temp.commitReplacement270(s,verified,6000);throw new AssertionError("expected pre-publication mismatch");}catch(IOException expected){}
   check(c.updates==0&&!s.replacementPending269&&c.rows.containsValue(keep),"pre-publication same-size change never retires original");
   temp.discard();s.publish();check(c.rows.size()==1&&c.rows.containsValue(keep)&&keep.pending==0,"original saved after pre-seal mismatch");
   // Old SDK uses same exact byte-seal gate before atomic same-path replacement.
   Build.VERSION.SDK_INT=28;c=new Context();s=store(c,203);s.begin();temp=store(c,204);temp.candidate266=true;temp.begin();
   File oo=s.old,nn=temp.old;try(FileOutputStream out=new FileOutputStream(oo)){out.write(new byte[]{10,11,12});}
   try(FileOutputStream out=new FileOutputStream(nn)){out.write(new byte[]{20,21,22});}
   verified=temp.prepareSeal270(6000);try(RandomAccessFile f=new RandomAccessFile(nn,"rw")){f.seek(1);f.write(99);}
   try{temp.commitReplacement270(s,verified,6000);throw new AssertionError("expected legacy seal mismatch");}catch(IOException expected){}
   check(java.util.Arrays.equals(java.nio.file.Files.readAllBytes(oo.toPath()),new byte[]{10,11,12})&&nn.exists(),"legacy mismatch preserves exact original");
   temp.discard();s.discard();Build.VERSION.SDK_INT=36;
   Build.VERSION.SDK_INT=36;c=new Context();s=new ClipStore(c,true);s.begin();check(s.pendingKey==null&&c.prefs.getAll().isEmpty(),"benchmark has no persistent intent");s.discard();
   // Independent state-space recovery gate. All rows and byte mutations are
   // simulated; execute the actual delivered ClipStore resolver repeatedly.
   int matrix=0;
   for(int state=0;state<3;state++)for(int damage=0;damage<4;damage++)for(int faults=0;faults<16;faults++){
    c=new Context();Context.Row priorRow=c.add(name(210)),next=c.add(name(211)),other=c.add(priorRow.name);
    priorRow.actual=5000;next.actual=6000;other.actual=9000;other.pending=0;
    marker(c,"replace268.matrix",pair(c,priorRow,next));marker(c,"publish."+priorRow.name,c.uri(priorRow).toString());
    if(state==1)next.pending=0;if(state==2)c.rows.remove(next.id);
    if(damage==1)next.actual=0;if(damage==2)next.actual=5999;if(damage==3)next.dataTag=123;
    c.failRead=(faults&1)!=0;c.failUpdate=(faults&2)!=0;c.failDelete=(faults&4)!=0;c.providerDown=(faults&8)!=0;
    ClipStore.resolveReplacement268(c);
    check(c.rows.containsValue(other)&&other.pending==0,"unrelated same-name URI preserved");
    if(!c.rows.containsValue(priorRow))check(c.rows.containsValue(next)&&next.pending==0&&damage==0,"original removed only for verified visible candidate");
    c.failRead=c.failUpdate=c.failDelete=c.providerDown=false;
    ClipStore.resolveReplacement268(c);
    check(c.rows.containsValue(other)&&other.pending==0,"unrelated session untouched after retry");
    if(damage==0&&state==1)check(!c.rows.containsValue(priorRow)&&c.rows.containsValue(next)&&next.pending==0,"valid visible candidate wins");
    else check(c.rows.containsValue(priorRow)&&priorRow.pending==0,"original visible on missing or invalid candidate");
    int upCount=c.updates,delCount=c.deletes;ClipStore.resolveReplacement268(c);
    check(upCount==c.updates&&delCount==c.deletes,"idempotent recovery");
    matrix++;
   }
   // Gallery storage includes all matching published clips, not just current page.
   c=new Context();long expectedBytes=0;
   for(int j=0;j<31;j++){Context.Row galleryRow=c.add(name(300+j));galleryRow.pending=0;galleryRow.shownSize=j==3?null:1000000L*(j+1);if(galleryRow.shownSize!=null)expectedBytes+=galleryRow.shownSize;}
   Context.Row hidden=c.add(name(400));hidden.shownSize=999999999L;
   Context.Row invalid=c.add("Studio_fake.mp4");invalid.pending=0;invalid.shownSize=777777777L;
   Context.Row elsewhere=c.add(name(401));elsewhere.pending=0;elsewhere.path="Movies/Other/";elsewhere.shownSize=666666666L;
   for(int pg:new int[]{0,1,2,99}){
     ClipStore.Page view=ClipStore.recent(c,true,pg,new CancellationSignal());
     check(view.available&&view.total==31&&view.storage.bytes==expectedBytes&&view.storage.unknown==1,"all published valid clips counted across pages");
     check(view.start==Math.min(pg,2)*12&&view.rows.size()==Math.min(12,31-view.start),"bounded page");
     check(view.free==10000000000L&&view.volumeTotal==64000000000L,"free storage");
     check(c.deletes==0&&c.updates==0,"listing does not modify rows");
   }
   // Exact production cursor path: search/favorite across hidden pages, totals, paging, mutation and cancellation.
   long today=System.currentTimeMillis()/1000L;
   java.util.ArrayList<Context.Row> valid=new java.util.ArrayList<>();
   for(Context.Row g:c.rows.values())if(g.pending==0&&g.path.equals("Movies/1MB Recorder/")&&g.name.matches("Studio_[0-9]+_[0-9]+_[0-9]+[.]mp4"))valid.add(g);
   check(valid.size()==31,"valid fixture");
   for(int i=0;i<valid.size();i++){
     Context.Row g=valid.get(i);g.date=today;
     String k=GalleryFilter284.key(c.uri(g).toString(),g.name,g.date*1000);
     if(i<20)c.prefs.m.put("fav275."+k,true);
     if(i==0)c.prefs.m.put("clipTitle272."+k,"Rare needle");
   }
   ClipStore.Page filtered=ClipStore.recent(c,true,0,new CancellationSignal(),0,"needle");
   check(filtered.total==1&&filtered.libraryTotal==31&&filtered.rows.get(0).uri.toString().equals(c.uri(valid.get(0)).toString()),"alias outside first page found");
   check(filtered.storage.bytes==expectedBytes&&filtered.storage.unknown==1,"storage unfiltered");
   for(int pg:new int[]{0,1,100}){
     ClipStore.Page fav=ClipStore.recent(c,true,pg,new CancellationSignal(),2,"");
     check(fav.total==20&&fav.libraryTotal==31&&fav.start==Math.min(pg,1)*12&&fav.rows.size()==(pg==0?12:8),"filtered pages and clamp");
   }
   String k=GalleryFilter284.key(c.uri(valid.get(0)).toString(),valid.get(0).name,valid.get(0).date*1000);
   c.prefs.m.remove("fav275."+k);
   check(ClipStore.recent(c,true,0,new CancellationSignal(),2,"needle").total==0,"removed favorite refresh");
   c.prefs.m.put("clipTitle272."+k,"Renamed title");
   check(ClipStore.recent(c,true,0,new CancellationSignal(),0,"needle").total==0,"stale title excluded");
   check(ClipStore.recent(c,true,0,new CancellationSignal(),0,"renamed").total==1,"new title found");
   check(ClipStore.recent(c,true,0,new CancellationSignal(),1,"").total==31,"global today");
   CancellationSignal stop=new CancellationSignal();stop.left=7;
   try{ClipStore.recent(c,true,0,stop,0,"renamed");throw new AssertionError("ignored cancellation");}catch(IllegalStateException expected){}
   check(c.deletes==0&&c.updates==0,"filter has no writes or deletions");
   System.out.println("PASS production cursor filter-before-page, 31 records, favorites across pages, alias changes, today, global storage, cancellation and zero mutation");
   c.providerDown=true;ClipStore.Page unavailable=ClipStore.recent(c,true,0,new CancellationSignal());
   check(!unavailable.available,"null cursor reported as unavailable");
   c.providerDown=false;c.rows.clear();ClipStore.Page galleryEmpty=ClipStore.recent(c,true,0,new CancellationSignal());
   check(galleryEmpty.available&&galleryEmpty.total==0&&galleryEmpty.storage.bytes==0&&galleryEmpty.rows.isEmpty(),"genuine empty library");
   System.out.println("PASS gallery storage totals, unknown size, unrelated and pending rows, final-page fallback and unavailable provider");
   System.out.println("PASS "+matrix+" crossed real resolver state/fault combinations, no original deletion unless verified candidate published");
   System.out.println("PASS "+cases+" pending storage lifecycle assertions, provider ownership, missing row, crash windows, no duplicate publish and legacy collision");
  }
 }
 ''')
 sp.run(['javac','-d','.',*map(str,d.glob('*.java'))],check=True,cwd=td)
 sp.run(['java','com.hakunaalabs.screenrecorder.prototype.Pending240Test'],check=True,cwd=td)
