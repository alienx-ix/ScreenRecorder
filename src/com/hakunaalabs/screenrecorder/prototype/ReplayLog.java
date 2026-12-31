package com.hakunaalabs.screenrecorder.prototype;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/** Append-only encoded packets. A short or damaged tail never reaches the muxer. */
final class ReplayLog implements Closeable {
    static final int MAGIC=0x52454332, MAX=16<<20;
    final FileOutputStream file;
    final DataOutputStream out;
    private final byte[] chunk=new byte[65536];
    private final CRC32 crc=new CRC32();
    private long nextSync;
    ReplayLog(File path) throws IOException {
        file=new FileOutputStream(path);
        out=new DataOutputStream(new BufferedOutputStream(file,65536));
    }
    private static void number(CRC32 c,long value){
        for(int i=0;i<8;i++){c.update((int)value&255);value>>>=8;}
    }
    private static void begin(CRC32 c,int size,int track,int flags,long time){
        c.reset();number(c,size);number(c,track);number(c,flags);number(c,time);
    }
    void append(ByteBuffer data,boolean audio,int flags,long pts,long now) throws IOException {
        int pos=data.position(),n=data.remaining(),track=audio?1:0;
        if(n<=0||n>MAX||pts<0)throw new IOException("Invalid packet");
        begin(crc,n,track,flags,pts);
        out.writeInt(n);out.writeByte(track);out.writeInt(flags);out.writeLong(pts);
        try{
            while(data.hasRemaining()){
                int bytes=Math.min(chunk.length,data.remaining());
                data.get(chunk,0,bytes);crc.update(chunk,0,bytes);out.write(chunk,0,bytes);
            }
        }finally{data.position(pos);}
        out.writeInt((int)crc.getValue());
        // Each packet reaches the OS before it is submitted to MediaMuxer.
        out.flush();
        if(now>=nextSync){file.getFD().sync();nextSync=now+4000;}
    }
    public void close() throws IOException {out.close();}
    interface Sink {void write(boolean audio,int flags,long pts,ByteBuffer data) throws IOException;}
    static long replay(DataInputStream in,Sink sink) throws IOException {
        CRC32 crc=new CRC32();byte[] bytes=new byte[65536];long count=0;
        for(;;){
            int n,track,flags;long pts;
            try{
                n=in.readInt();track=in.readUnsignedByte();flags=in.readInt();pts=in.readLong();
                if(n<=0||n>MAX||track>1||pts<0)break;
                if(n>bytes.length)bytes=new byte[n];
                in.readFully(bytes,0,n);
                begin(crc,n,track,flags,pts);crc.update(bytes,0,n);
                if(in.readInt()!=(int)crc.getValue())break;
            }catch(EOFException tail){break;}
            sink.write(track==1,flags,pts,ByteBuffer.wrap(bytes,0,n));
            if(track==0)count++;
        }
        return count;
    }
}
