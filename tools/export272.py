"""Actual GalleryExport272 against mock document provider backed by host files."""
from pathlib import Path
import tempfile,subprocess as sp
root=Path(__file__).resolve().parents[1]
src=next((root/'app/src/main').rglob('GalleryExport272.java'))
with tempfile.TemporaryDirectory() as td:
 d=Path(td);(d/'GalleryExport272.java').write_bytes(src.read_bytes())
 def put(name,s):(d/(name+'.java')).write_text(s)
 put('Uri','''package android.net;public class Uri{
  public final java.nio.file.Path path;public final String id;
  public Uri(java.nio.file.Path p,String i){path=p;id=i;}
  public boolean equals(Object x){return x instanceof Uri && id.equals(((Uri)x).id);}
 }''')
 put('Context','''package android.content;public class Context{
  public Context getContentResolver(){return this;}
  public android.os.ParcelFileDescriptor openFileDescriptor(android.net.Uri u,String m)throws java.io.IOException{
   return new android.os.ParcelFileDescriptor(u.path,m);
  }
 }''')
 put('ParcelFileDescriptor','''package android.os;import java.io.*;import java.nio.file.*;
 public class ParcelFileDescriptor implements AutoCloseable{
  private final RandomAccessFile file;private final FileDescriptor fd;
  public static final java.util.Map<FileDescriptor,Path> paths=new java.util.IdentityHashMap<>();
  public ParcelFileDescriptor(Path p,String m)throws IOException{file=new RandomAccessFile(p.toFile(),m);fd=file.getFD();paths.put(fd,p);}
  public FileDescriptor getFileDescriptor(){return fd;}
  public void close()throws IOException{file.close();}
  public static class AutoCloseInputStream extends FileInputStream{
   public AutoCloseInputStream(ParcelFileDescriptor p){super(p.fd);}
  }
  public static class AutoCloseOutputStream extends FileOutputStream{
   public AutoCloseOutputStream(ParcelFileDescriptor p){super(p.fd);}
  }
 }''')
 put('StructStat','''package android.system;public class StructStat{public int st_mode=32768;public long st_size,st_dev,st_ino;}''')
 put('OsConstants','''package android.system;public class OsConstants{public static boolean S_ISREG(int m){return m==32768;}}''')
 put('Os','''package android.system;import java.io.*;import java.nio.file.*;
 public class Os{
 public static StructStat fstat(FileDescriptor f)throws Exception{
  Path p=android.os.ParcelFileDescriptor.paths.get(f);StructStat s=new StructStat();
  s.st_size=Files.size(p);s.st_dev=((Number)Files.getAttribute(p,"unix:dev")).longValue();
  s.st_ino=((Number)Files.getAttribute(p,"unix:ino")).longValue();return s;
 }
 }''')
 put('ExportTest','''package com.hakunaalabs.screenrecorder.studio;import android.net.Uri;import android.content.Context;import java.io.*;import java.nio.file.*;import java.util.*;
 public class ExportTest{
 static void reject(Context c,Uri a,Uri b)throws Exception{try{GalleryExport272.copy(c,a,b);throw new AssertionError("unsafe accepted");}catch(IOException expected){}}
 public static void main(String[] args)throws Exception{
  Path base=Paths.get(args[0]);Path src=base.resolve("source"),dst=base.resolve("copy"),existing=base.resolve("existing"),alias=base.resolve("alias"),cancel=base.resolve("cancel");
  byte[] expected=new byte[1034567];new Random(272).nextBytes(expected);Files.write(src,expected);Files.write(dst,new byte[0]);Files.write(existing,new byte[]{4,5,6});Files.createLink(alias,src);Files.write(cancel,new byte[0]);
  Context c=new Context();Uri a=new Uri(src,"a");
  reject(c,a,a);reject(c,a,new Uri(alias,"alias"));reject(c,a,new Uri(existing,"existing"));
  if(!Arrays.equals(Files.readAllBytes(src),expected)||!Arrays.equals(Files.readAllBytes(existing),new byte[]{4,5,6}))throw new AssertionError("changed existing");
  Thread.currentThread().interrupt();reject(c,a,new Uri(cancel,"cancel"));Thread.interrupted();
  if(Files.size(cancel)!=0||!Arrays.equals(Files.readAllBytes(src),expected))throw new AssertionError("cancel");
  long bytes=GalleryExport272.copy(c,a,new Uri(dst,"dst"));
  if(bytes!=expected.length||!Arrays.equals(expected,Files.readAllBytes(dst))||!Arrays.equals(expected,Files.readAllBytes(src)))throw new AssertionError("copy bytes");
  System.out.println("PASS exact 1,034,567-byte copy, same URI and hard-link rejection, nonempty target preserved, interruption preserves original");
 }
 }''')
 sp.run(['javac','-d',td,*map(str,d.glob('*.java'))],check=True)
 sp.run(['java','-cp',td,'com.hakunaalabs.screenrecorder.studio.ExportTest',td],check=True)
