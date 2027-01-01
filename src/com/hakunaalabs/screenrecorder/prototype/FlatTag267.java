package com.hakunaalabs.screenrecorder.prototype;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Switch only the disposable flat MP4's video sample entry to the ISO
 * variant that permits new in-band parameter sets. Never edits sample bytes,
 * lengths, offsets, audio, or the original recording. Fail closed on ambiguity.
 */
final class FlatTag267 {
    private static int tag(String s){return s.charAt(0)<<24|s.charAt(1)<<16|s.charAt(2)<<8|s.charAt(3);}
    private static final class Box {
        long pos,data,end;int type;
        Box(long p,long d,long e,int t){pos=p;data=d;end=e;type=t;}
    }
    private static ByteBuffer get(FileChannel f,long pos,int n)throws IOException{
        ByteBuffer b=ByteBuffer.allocate(n);
        while(b.hasRemaining()){
            int count=f.read(b,pos+b.position());
            if(count<=0)throw new IOException("Truncated MP4 box");
        }
        b.flip();return b;
    }
    private static Box box(FileChannel f,long at,long bound)throws IOException{
        if(at<0||bound-at<8)throw new IOException("Invalid MP4 box");
        ByteBuffer h=get(f,at,8);long size=Integer.toUnsignedLong(h.getInt());int type=h.getInt(),header=8;
        if(size==1){if(bound-at<16)throw new IOException("Truncated extended box");size=get(f,at+8,8).getLong();header=16;}
        else if(size==0)size=bound-at;
        if(size<header||size>bound-at)throw new IOException("Invalid MP4 box length");
        return new Box(at,at+header,at+size,type);
    }
    private static Box find(FileChannel f,long begin,long end,String type)throws IOException{
        Box result=null;int count=0,want=tag(type);
        for(long p=begin;p<end;){
            if(++count>4096)throw new IOException("Excessive MP4 boxes");
            Box b=box(f,p,end);p=b.end;
            if(b.type==want){if(result!=null)throw new IOException("Ambiguous MP4 box");result=b;}
        }
        if(result==null)throw new IOException("Required MP4 box missing: "+type);
        return result;
    }
    static void patch(FileChannel in,FileChannel out,boolean hevc)throws IOException{
        Box moov=find(in,0,in.size(),"moov"),entry=null;int tracks=0;
        for(long p=moov.data;p<moov.end;){
            Box trak=box(in,p,moov.end);p=trak.end;
            if(trak.type!=tag("trak"))continue;
            if(++tracks>2)throw new IOException("Unsupported track count");
            Box mdia=find(in,trak.data,trak.end,"mdia"),hdlr=find(in,mdia.data,mdia.end,"hdlr");
            if(hdlr.end-hdlr.data<12)throw new IOException("Invalid track handler");
            if(get(in,hdlr.data+8,4).getInt()!=tag("vide"))continue;
            if(entry!=null)throw new IOException("Multiple video tracks");
            Box minf=find(in,mdia.data,mdia.end,"minf"),stbl=find(in,minf.data,minf.end,"stbl"),stsd=find(in,stbl.data,stbl.end,"stsd");
            if(stsd.end-stsd.data<16||get(in,stsd.data+4,4).getInt()!=1)throw new IOException("Unsupported sample entries");
            entry=box(in,stsd.data+8,stsd.end);
            if(entry.end!=stsd.end)throw new IOException("Unexpected sample entry data");
        }
        int old=tag(hevc?"hvc1":"avc1"),target=tag(hevc?"hev1":"avc3");
        if(entry==null||entry.type!=old&&entry.type!=target)throw new IOException("Unsupported video sample entry");
        if(entry.type==target)return;
        ByteBuffer change=ByteBuffer.allocate(4).putInt(target);change.flip();
        long at=entry.pos+4;
        while(change.hasRemaining()){int n=out.write(change,at);if(n<=0)throw new IOException("Could not mark in-band video entry");at+=n;}
        if(get(in,entry.pos+4,4).getInt()!=target)throw new IOException("Video entry verification failed");
    }
}
