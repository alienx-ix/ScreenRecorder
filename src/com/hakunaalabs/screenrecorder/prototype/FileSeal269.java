package com.hakunaalabs.screenrecorder.prototype;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** A verified candidate's durable length and SHA-256. Only used after stop
 * and during interrupted replacement recovery, never on the capture loop.
 */
final class FileSeal269 {
    final long size;final String hash;
    FileSeal269(long size,String hash)throws IOException{
        if(size<=0||hash==null||!hash.matches("[0-9a-f]{64}"))throw new IOException("Invalid replacement seal");
        this.size=size;this.hash=hash;
    }
    boolean same(FileSeal269 s){return s!=null&&size==s.size&&hash.equals(s.hash);}
    static long deadlineNanos(long millis){
        return System.nanoTime()+Math.max(0,millis)*1000000L;
    }
    static void time(long deadline)throws IOException{
        if(System.nanoTime()-deadline>=0)throw new IOException("Replacement integrity check timed out");
    }
    interface Guard{void check()throws IOException;}
    static FileSeal269 read(FileChannel f,long deadline)throws IOException{return read(f,deadline,null);}
    static FileSeal269 read(FileChannel f,long deadline,Guard guard)throws IOException{
        long size=f.size();if(size<=0)throw new IOException("Empty replacement");
        MessageDigest sha;try{sha=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}
        ByteBuffer b=ByteBuffer.allocate(256<<10);long pos=0;
        while(pos<size){
            time(deadline);if(guard!=null)guard.check();b.clear();b.limit((int)Math.min(size-pos,b.capacity()));
            int n=f.read(b,pos);if(n<=0)throw new IOException("Replacement unreadable");
            sha.update(b.array(),0,n);pos+=n;
        }
        time(deadline);if(guard!=null)guard.check();if(f.size()!=size)throw new IOException("Replacement length changed");
        byte[] bytes=sha.digest();StringBuilder hex=new StringBuilder(64);
        for(byte a:bytes){hex.append(Character.forDigit((a>>>4)&15,16));hex.append(Character.forDigit(a&15,16));}
        return new FileSeal269(size,hex.toString());
    }
}
