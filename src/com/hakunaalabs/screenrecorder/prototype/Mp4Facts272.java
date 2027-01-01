package com.hakunaalabs.screenrecorder.prototype;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.function.BooleanSupplier;

/** Bounded, read-only MP4 box metadata scan. Never reads mdat or decodes a frame.
 *  Counts actual video samples in flat or fragmented files, not encoder targets. */
final class Mp4Facts272 {
    static final class Facts {
        int width,height;long samples,durationMs;
    }
    private static final class Box{
        long data,end;int type;Box(long d,long e,int t){data=d;end=e;type=t;}
    }
    private static int t(String s){return (s.charAt(0)<<24)|(s.charAt(1)<<16)|(s.charAt(2)<<8)|s.charAt(3);}
    private final FileChannel file;
    private final long deadline;
    private final BooleanSupplier stop;
    private final ByteBuffer buf=ByteBuffer.allocate(16);
    private int boxes;
    private Mp4Facts272(FileChannel ch,long nanos,BooleanSupplier cancel){file=ch;deadline=System.nanoTime()+nanos;stop=cancel;}
    private void guard()throws IOException{
        if(stop.getAsBoolean()||Thread.currentThread().isInterrupted()||System.nanoTime()-deadline>=0||boxes>200000)
            throw new IOException("Metadata scan bounded");
    }
    private ByteBuffer read(long at,int n,long limit)throws IOException{
        guard();if(at<0||n<0||at>limit-n)throw new IOException("Invalid MP4 box");
        buf.clear();buf.limit(n);int zeros=0;
        while(buf.hasRemaining()){
            int r=file.read(buf,at+buf.position());
            if(r<0||(r==0&&++zeros>=3))throw new IOException("Incomplete MP4 metadata");
        }
        buf.flip();return buf;
    }
    private Box box(long at,long end)throws IOException{
        boxes++;ByteBuffer b=read(at,8,end);long n=Integer.toUnsignedLong(b.getInt());int type=b.getInt();
        long head=8;
        if(n==1){n=read(at+8,8,end).getLong();head=16;}
        else if(n==0)n=end-at;
        if(n<head||n>end-at)throw new IOException("Invalid MP4 box size");
        return new Box(at+head,at+n,type);
    }
    private Box find(long at,long end,int wanted)throws IOException{
        while(at<end){Box b=box(at,end);if(b.type==wanted)return b;at=b.end;}return null;
    }
    private long uint(long at,long end)throws IOException{return Integer.toUnsignedLong(read(at,4,end).getInt());}
    private static long plus(long a,long b)throws IOException{
        if(b<0||a<0||Long.MAX_VALUE-a<b)throw new IOException("Sample count overflow");return a+b;
    }
    private long movieMs(Box mvhd)throws IOException{
        if(mvhd==null)return 0;int v=read(mvhd.data,1,mvhd.end).get()&255;
        if(v>1)return 0;
        long scale=uint(mvhd.data+(v==1?20:12),mvhd.end);
        long duration=v==1?read(mvhd.data+24,8,mvhd.end).getLong():uint(mvhd.data+16,mvhd.end);
        if(scale==0||duration<=0||(v==0&&duration==0xffffffffL))return 0;
        double ms=1000.0*duration/scale;
        return ms>0&&ms<Long.MAX_VALUE?Math.round(ms):0;
    }
    private Facts scan()throws IOException{
        long length=file.size();if(length<8)throw new IOException("No MP4 metadata");
        Box moov=find(0,length,t("moov"));if(moov==null)throw new IOException("No movie box");
        Facts out=new Facts();out.durationMs=movieMs(find(moov.data,moov.end,t("mvhd")));
        long track=0;
        for(long at=moov.data;at<moov.end;){
            Box trak=box(at,moov.end);at=trak.end;if(trak.type!=t("trak"))continue;
            Box mdia=find(trak.data,trak.end,t("mdia"));if(mdia==null)continue;
            Box hdlr=find(mdia.data,mdia.end,t("hdlr"));
            if(hdlr==null||read(hdlr.data+8,4,hdlr.end).getInt()!=t("vide"))continue;
            Box tkhd=find(trak.data,trak.end,t("tkhd"));if(tkhd==null)throw new IOException("No track header");
            int v=read(tkhd.data,1,tkhd.end).get()&255;if(v>1)throw new IOException("Track header version");
            track=uint(tkhd.data+(v==1?20:12),tkhd.end);
            if(tkhd.end-tkhd.data>40){out.width=(int)(uint(tkhd.end-8,tkhd.end)>>16);out.height=(int)(uint(tkhd.end-4,tkhd.end)>>16);}
            Box minf=find(mdia.data,mdia.end,t("minf"));
            Box stbl=minf==null?null:find(minf.data,minf.end,t("stbl"));
            if(stbl!=null){
                Box stsz=find(stbl.data,stbl.end,t("stsz"));
                if(stsz==null)stsz=find(stbl.data,stbl.end,t("stz2"));
                if(stsz!=null){
                    long n=uint(stsz.data+8,stsz.end),needed=0;
                    if(stsz.type==t("stsz")){
                        if(uint(stsz.data+4,stsz.end)==0)needed=n*4;
                    }else{
                        int field=read(stsz.data+7,1,stsz.end).get()&255;
                        if(field!=4&&field!=8&&field!=16)throw new IOException("Compact sample size width");
                        needed=(n*field+7)/8;
                    }
                    if(needed>stsz.end-stsz.data-12)throw new IOException("Truncated sample table");
                    out.samples=n;
                }
            }
            break;
        }
        if(track==0)throw new IOException("No video track");
        for(long at=0;at<length;){
            Box moof=box(at,length);at=moof.end;if(moof.type!=t("moof"))continue;
            for(long tr=moof.data;tr<moof.end;){
                Box traf=box(tr,moof.end);tr=traf.end;if(traf.type!=t("traf"))continue;
                Box tfhd=find(traf.data,traf.end,t("tfhd"));if(tfhd==null)throw new IOException("No fragment track");
                if(uint(tfhd.data+4,tfhd.end)!=track)continue;
                for(long run=traf.data;run<traf.end;){
                    Box b=box(run,traf.end);run=b.end;if(b.type==t("trun")){
                        long flags=uint(b.data,b.end)&0xffffffL,n=uint(b.data+4,b.end);
                        long header=8+((flags&1)!=0?4:0)+((flags&4)!=0?4:0);
                        long entry=4L*Long.bitCount(flags&0xf00);
                        if(header+n*entry>b.end-b.data)throw new IOException("Truncated fragment sample table");
                        out.samples=plus(out.samples,n);
                    }
                }
            }
        }
        return out;
    }
    static Facts read(FileChannel channel,long nanos,BooleanSupplier stop)throws IOException{
        return new Mp4Facts272(channel,nanos,stop).scan();
    }
}
