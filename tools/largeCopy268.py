"""Actual production copy body: files larger than 256 MiB, bounded deadline fallback.
Uses sparse scratch source and deterministic time/failure doubles, not Android I/O claims."""
from pathlib import Path
import tempfile,subprocess as sp
root=Path(__file__).resolve().parents[1];src=next((root/'app/src/main').rglob('IdleTail264.java'));s=src.read_text()
body=s[s.index('    static void copy('):s.index('    // Recovery OFF')]
maxconst=s[s.index('    static final long MAX_COPY='):s.index('    static final int LIMIT')]
with tempfile.TemporaryDirectory() as t:
 d=Path(t);j=d/'LargeCopy268.java'
 j.write_text('''package com.hakunaalabs.screenrecorder.studio;import java.io.*;import java.nio.*;import java.nio.channels.*;
 class LargeCopy268 {
 static int polls,failAt;static void time(long deadline)throws IOException{if(++polls==failAt)throw new IOException("deadline");}
 '''+maxconst+body+'''
 public static void main(String[] args)throws Exception{
 long size=(260L<<20)+123;
 try(RandomAccessFile in=new RandomAccessFile("source","rw");RandomAccessFile out=new RandomAccessFile("candidate","rw")){
   in.setLength(size);in.seek(size-1);in.write(123);
   failAt=2;try{copy(in.getChannel(),out.getChannel(),1);throw new AssertionError("expected deadline");}catch(IOException expected){}
   if(in.length()!=size||out.length()>=size)throw new AssertionError("deadline fallback");
   failAt=0;polls=0;copy(in.getChannel(),out.getChannel(),1);
   out.seek(size-1);if(out.length()!=size||out.read()!=123||in.length()!=size)throw new AssertionError("copy");
   System.out.println("PASS >256 MiB copy and injected deadline failure; original retained, no fixed 256 MiB exclusion");
 }
 }
 }''')
 f=next((root/'app/src/main').rglob('Fragments.java'))
 sp.run(['javac','-d',d,f,j],check=True)
 sp.run(['java','-cp',d,'com.hakunaalabs.screenrecorder.studio.LargeCopy268'],cwd=d,check=True)
