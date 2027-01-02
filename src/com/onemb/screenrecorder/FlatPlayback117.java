package com.onemb.screenrecorder;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;
import java.util.zip.CRC32;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Finalized recorder fMP4 -> ordinary MP4, no decoder/encoder. Source never modified.
 * Strictly accepts our own bounded fragment format; preserves encoded samples, sample
 * description, rotation, colors, decode/presentation timing and track offsets. */
final class FlatPlayback117 {
    static final int MAX_SAMPLES=400000;
    interface Guard { void check() throws IOException; }
    static final class Result {
        final int video,audio; final long durationUs,payloadAt,tail;
        final byte[] header,payloadHash,moovHash; final int moovSize;
        Result(int v,int a,long d,long p,long t,byte[] h,byte[] ph,byte[] mh,int ms){video=v;audio=a;durationUs=d;payloadAt=p;tail=t;header=h;payloadHash=ph;moovHash=mh;moovSize=ms;}
        void verify(FileChannel file,Guard guard)throws IOException{
            require(file.size()==tail+moovSize&&Arrays.equals(read(file,0,header.length).array(),header),"Playback header changed");
            MessageDigest sha=digest();ByteBuffer b=ByteBuffer.allocate(256<<10);long pos=payloadAt;
            while(pos<tail){guard.check();b.clear();b.limit((int)Math.min(b.capacity(),tail-pos));int n=file.read(b,pos);require(n>0,"Playback payload unreadable");sha.update(b.array(),0,n);pos+=n;}
            require(Arrays.equals(sha.digest(),payloadHash),"Playback payload changed");
            sha=digest();pos=tail;while(pos<file.size()){guard.check();b.clear();b.limit((int)Math.min(b.capacity(),file.size()-pos));int n=file.read(b,pos);require(n>0,"Playback metadata unreadable");sha.update(b.array(),0,n);pos+=n;}
            require(Arrays.equals(sha.digest(),moovHash),"Playback metadata changed");
        }
    }
    static MessageDigest digest()throws IOException{try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}}
    static int type(String s){return (s.charAt(0)<<24)|(s.charAt(1)<<16)|(s.charAt(2)<<8)|s.charAt(3);}
    static void require(boolean ok,String message)throws IOException{if(!ok)throw new IOException(message);}
    static ByteBuffer read(FileChannel f,long at,int n)throws IOException{
        require(at>=0&&n>=0&&at<=f.size()-n,"Truncated MP4");
        ByteBuffer b=ByteBuffer.allocate(n); f.position(at); while(b.hasRemaining())if(f.read(b)<=0)throw new EOFException(); b.flip();return b;
    }
    static void write(FileChannel f,ByteBuffer b)throws IOException{while(b.hasRemaining())if(f.write(b)<=0)throw new IOException("MP4 write failed");}
    static int end(ByteBuffer b,int at,int limit)throws IOException{
        require(at>=0&&at<=limit-8,"Truncated box");int n=b.getInt(at);
        require(n>=8&&n<=limit-at,"Invalid box");return at+n;
    }
    static int find(ByteBuffer b,int at,int limit,String kind)throws IOException{
        for(int p=at;p<limit;p=end(b,p,limit))if(b.getInt(p+4)==type(kind))return p;
        throw new IOException("Missing "+kind);
    }
    static long u(int n){return n&0xffffffffL;}
    static final class Track {
        final int id,scale; final byte[] tkhd,mdhd,hdlr,mediaHeader,dinf,stsd;
        long[] dts=new long[1024], chunkOffset=new long[256];
        int[] duration=new int[1024],size=new int[1024],cto=new int[1024],sync=new int[1024],chunkCount=new int[256];
        int n,chunks,keys;
        Track(ByteBuffer init,int at,int limit)throws IOException{
            int te=end(init,at,limit),t=find(init,at+8,te,"tkhd"),m=find(init,at+8,te,"mdia"),me=end(init,m,te);
            int d=find(init,m+8,me,"mdhd"),h=find(init,m+8,me,"hdlr"),mi=find(init,m+8,me,"minf"),mie=end(init,mi,me);
            require(init.getInt(t+8)==0x01000007 && init.getInt(d+8)==0x01000000,"Unsupported track version");
            id=init.getInt(t+28);scale=init.getInt(d+28);
            require((id==1&&scale==100000)||(id==2&&scale==1000000),"Unsupported track clock");
            require(init.getInt(h+16)==type(id==1?"vide":"soun"),"Track type");
            int st=find(init,mi+8,mie,"stbl"),ste=end(init,st,mie);
            tkhd=bytes(init,t,te);mdhd=bytes(init,d,me);hdlr=bytes(init,h,me);mediaHeader=bytes(init,find(init,mi+8,mie,id==1?"vmhd":"smhd"),mie);
            dinf=bytes(init,find(init,mi+8,mie,"dinf"),mie);stsd=bytes(init,find(init,st+8,ste,"stsd"),ste);
        }
        void chunk(long offset,int count)throws IOException{
            require(count>0&&count<=Fragments.MAX&&n<=MAX_SAMPLES-count,"Playback table limit");
            if(chunks==chunkOffset.length){int c=Math.min(MAX_SAMPLES,chunkOffset.length*2);chunkOffset=Arrays.copyOf(chunkOffset,c);chunkCount=Arrays.copyOf(chunkCount,c);}
            chunkOffset[chunks]=offset;chunkCount[chunks++]=count;
        }
        void sample(long time,int dur,int bytes,int flags,int composition)throws IOException{
            require(time>=0&&time<=Long.MAX_VALUE-0xffffffffL&&dur!=0&&bytes>0&&bytes<=Fragments.LIMIT+131072,"Invalid sample");
            require(n==0||time>dts[n-1],"Non-increasing decode timestamps");
            if(n==dts.length){int c=Math.min(MAX_SAMPLES,dts.length*2);dts=Arrays.copyOf(dts,c);duration=Arrays.copyOf(duration,c);size=Arrays.copyOf(size,c);cto=Arrays.copyOf(cto,c);sync=Arrays.copyOf(sync,c);}
            dts[n]=time;duration[n]=dur;size[n]=bytes;cto[n]=composition;
            if((flags&0x10000)==0)sync[keys++]=n+1;
            n++;
        }
        byte[] table(long movieEnd)throws IOException{
            require(n>0&&chunks>0&&(id!=1||keys>0&&sync[0]==1),"Missing track samples");
            long first=dts[0],minPts=Long.MAX_VALUE,maxPts=Long.MIN_VALUE;int minCto=0;
            for(int i=0;i<n;i++){
                long delta=i+1<n?dts[i+1]-dts[i]:u(duration[i]);
                require(delta>0&&delta<=0xffffffffL,"Decode interval out of range");
                duration[i]=(int)delta;minCto=Math.min(minCto,cto[i]);long p=dts[i]+cto[i];
                require(p>=0&&p<Long.MAX_VALUE/10,"Presentation time out of range");minPts=Math.min(minPts,p);maxPts=Math.max(maxPts,p);
            }
            long shift=-(long)minCto,unit=1000000L/scale;
            long trackEnd=(id==1?Math.max(movieEnd,(maxPts+1)*unit):(dts[n-1]+u(duration[n-1])+cto[n-1])*unit);
            // Video holds its final genuine picture to the finalized stop boundary.
            // When no reordering is present, the exact final sample duration can
            // represent that still interval directly.
            if(id==1&&minCto==0&&maxPts==dts[n-1]&&cto[n-1]==0){
                long delta=(trackEnd+unit/2)/unit-dts[n-1];require(delta>0&&delta<=0xffffffffL,"Final interval out of range");duration[n-1]=(int)delta;
            }
            long mediaTime=minPts-first+shift,decodeEnd=dts[n-1]-first+u(duration[n-1]);
            long mediaDuration=Math.max(decodeEnd,mediaTime+(trackEnd-minPts*unit+unit-1)/unit);
            require(mediaTime>=0&&trackEnd>minPts*unit,"Invalid track edit");
            ByteBuffer.wrap(tkhd).putLong(36,trackEnd);ByteBuffer.wrap(mdhd).putLong(32,mediaDuration);
            byte[] stts=runs("stts",duration,n,0);
            byte[] ctts=null;boolean comp=false;for(int i=0;i<n;i++)if(cto[i]!=0){comp=true;break;}
            if(comp){for(int i=0;i<n;i++){long v=cto[i]+shift;require(v>=0&&v<=0xffffffffL,"Composition range");cto[i]=(int)v;}ctts=runs("ctts",cto,n,0);}
            int groups=0;for(int i=0;i<chunks;i++)if(i==0||chunkCount[i]!=chunkCount[i-1])groups++;
            ByteBuffer sc=ByteBuffer.allocate(8+12*groups).putInt(0).putInt(groups);
            for(int i=0;i<chunks;i++)if(i==0||chunkCount[i]!=chunkCount[i-1])sc.putInt(i+1).putInt(chunkCount[i]).putInt(1);
            ByteBuffer sz=ByteBuffer.allocate(12+4*n).putInt(0).putInt(0).putInt(n);for(int i=0;i<n;i++)sz.putInt(size[i]);
            ByteBuffer co=ByteBuffer.allocate(8+8*chunks).putInt(0).putInt(chunks);for(int i=0;i<chunks;i++)co.putLong(chunkOffset[i]);
            ByteBuffer ss=ByteBuffer.allocate(id==1?8+4*keys:0);
            if(id==1){ss.putInt(0).putInt(keys);for(int i=0;i<keys;i++)ss.putInt(sync[i]);}
            byte[] stbl=box("stbl",stsd,stts,ctts,box("stsc",sc.array()),box("stsz",sz.array()),box("co64",co.array()),id==1?box("stss",ss.array()):null);
            long start=minPts*unit;
            ByteBuffer el=ByteBuffer.allocate(start>0?48:28).putInt(1<<24).putInt(start>0?2:1);
            if(start>0)el.putLong(start).putLong(-1).putInt(0x10000);
            el.putLong(trackEnd-start).putLong(mediaTime).putInt(0x10000);
            return box("trak",tkhd,box("edts",box("elst",el.array())),box("mdia",mdhd,hdlr,box("minf",mediaHeader,dinf,stbl)));
        }
    }
    static byte[] bytes(ByteBuffer b,int at,int limit)throws IOException{int e=end(b,at,limit);return Arrays.copyOfRange(b.array(),at,e);}
    static byte[] box(String type,byte[]... data)throws IOException{
        long n=8;for(byte[] a:data)if(a!=null)n+=a.length;require(n<=Integer.MAX_VALUE,"MP4 table too large");
        ByteBuffer b=ByteBuffer.allocate((int)n).putInt((int)n).putInt(type(type));for(byte[] a:data)if(a!=null)b.put(a);return b.array();
    }
    static byte[] runs(String kind,int[] values,int n,int flags)throws IOException{
        int count=0;for(int i=0;i<n;i++)if(i==0||values[i]!=values[i-1])count++;
        ByteBuffer b=ByteBuffer.allocate(8+count*8).putInt(flags).putInt(count);
        for(int i=0;i<n;){int j=i+1;while(j<n&&values[j]==values[i])j++;b.putInt(j-i).putInt(values[i]);i=j;}
        return box(kind,b.array());
    }
    static Result convert(FileChannel in,FileChannel out,Guard guard,int expectedVideo,int expectedAudio)throws IOException{
        require(in!=out,"Source must not be overwritten");guard.check();
        ByteBuffer head=read(in,0,72);CRC32 crc=new CRC32();crc.update(head.array(),0,68);
        require(head.getLong(40)==Fragments.MAGIC&&head.getInt(68)==(int)crc.getValue(),"Not a finalized recorder fragment file");
        int start=head.getInt(56),length=start-Fragments.INDEX;require(length>=72&&length<=196608,"Invalid initialization layout");
        ByteBuffer init=read(in,0,length),offsets=read(in,length+8,20),marker=read(in,length+112,12);
        crc.reset();crc.update(offsets.array(),0,16);require(offsets.getInt(16)==(int)crc.getValue(),"Damaged track offsets");
        Fragments.Index idx=new Fragments.Index();idx.start=start;idx.movie=head.getInt(60);idx.duration=head.getInt(64);
        for(int i=0;i<4;i++)idx.trackFields[i]=offsets.getInt(i*4);
        require(idx.movie==112&&idx.duration<length-8&&idx.duration>idx.movie&&marker.getInt(0)==Fragments.INIT_GUARD&&marker.getInt(4)==~marker.getInt(8)&&Fragments.initializationCrc(init.array(),idx)==marker.getInt(4),"Damaged initialization");
        int mo=find(init,0,length,"moov"),me=end(init,mo,length),mv=find(init,mo+8,me,"mvhd");
        long movieEnd=init.getLong(mv+32);require(movieEnd>0&&movieEnd<Long.MAX_VALUE/10,"Missing movie duration");
        byte[] mvhd=bytes(init,mv,me);Track[] tracks=new Track[3];
        for(int p=mo+8;p<me;p=end(init,p,me))if(init.getInt(p+4)==type("trak")){
            Track t=new Track(init,p,me);require(tracks[t.id]==null,"Duplicate track");tracks[t.id]=t;
        }
        require(tracks[1]!=null,"Missing video");
        out.truncate(0);out.position(0);
        byte[] ftyp=box("ftyp",ByteBuffer.allocate(20).putInt(type("isom")).putInt(0x200).putInt(type("isom")).putInt(type("iso6")).putInt(type("mp41")).array());
        write(out,ByteBuffer.wrap(ftyp));
        long mdat=out.position();ByteBuffer mh=ByteBuffer.allocate(16).putInt(1).putInt(type("mdat")).putLong(0);mh.flip();write(out,mh);
        MessageDigest payloadSha=digest();
        long pos=start,sourceSize=in.size();int seq=0;ByteBuffer buffer=ByteBuffer.allocate(256<<10);
        while(pos<sourceSize){
            guard.check();ByteBuffer b=read(in,pos,8);int n=b.getInt(0),kind=b.getInt(4);
            if(kind==type("free")&&n==8&&pos+8==sourceSize){pos+=8;break;}
            require(kind==type("moof")&&n>=100&&n<=65528,"Unexpected fragment");b=read(in,pos,n+8);
            int media=b.getInt(n);require(b.getInt(n+4)==type("mdat")&&media>8&&media<=Fragments.LIMIT+1048584&&pos+n<=sourceSize-media,"Damaged media fragment");
            require(b.getInt(20)==++seq,"Fragment sequence discontinuity");
            long target=out.position(),payload=0;int mutable=-1,original=0;
            boolean hold=n>=148&&b.getInt(n-44)==44&&b.getInt(n-40)==type("free")&&b.getInt(n-36)==0x484f4c44;
            boolean[] seen=new boolean[3];
            for(int at=8;at<n;at=end(b,at,n))if(b.getInt(at+4)==type("traf")){
                int te=end(b,at,n),h=find(b,at+8,te,"tfhd"),d=find(b,at+8,te,"tfdt"),r=find(b,at+8,te,"trun");
                require(b.getInt(h+8)==0x020000&&b.getInt(d+8)==0x01000000&&b.getInt(r+8)==0x01000f01,"Unsupported fragment fields");
                int id=b.getInt(h+12),count=b.getInt(r+12);require(id>=1&&id<=2&&tracks[id]!=null&&!seen[id],"Unexpected fragment track");seen[id]=true;
                require(count>0&&count<=Fragments.MAX&&end(b,r,te)==r+20+count*16,"Invalid sample count");
                require(b.getInt(r+16)==n+8+payload,"Fragment data offset mismatch");
                Track t=tracks[id];t.chunk(target+payload,count);long time=b.getLong(d+12);
                for(int i=0;i<count;i++){
                    int q=r+20+i*16,du=b.getInt(q),sz=b.getInt(q+4),flags=b.getInt(q+8),ct=b.getInt(q+12);
                    t.sample(time,du,sz,flags,ct);payload+=sz;require(payload<=media-8,"Sample exceeds media");time+=u(du);
                    if(id==1&&hold&&i==count-1){mutable=q;original=b.getInt(n-32);}
                }
            }
            require(payload==media-8,"Unaccounted media bytes");if(hold)require(mutable>=0,"Invalid duration journal");
            int checksum=b.getInt(n-4);if(mutable>=0)b.putInt(mutable,original);crc.reset();crc.update(b.array(),0,n-4);
            in.position(pos+n+8);long left=payload;
            while(left>0){guard.check();buffer.clear();buffer.limit((int)Math.min(left,buffer.capacity()));while(buffer.hasRemaining())if(in.read(buffer)<=0)throw new EOFException();int len=buffer.position();crc.update(buffer.array(),0,len);payloadSha.update(buffer.array(),0,len);buffer.flip();write(out,buffer);left-=len;}
            require(checksum==(int)crc.getValue(),"Fragment checksum failure");pos+=n+media;
        }
        require(pos==sourceSize&&seq>0&&tracks[1].n>0,"Incomplete fragment file");
        int audio=tracks[2]==null?0:tracks[2].n;require((expectedVideo<0||tracks[1].n==expectedVideo)&&(expectedAudio<0||audio==expectedAudio),"Captured sample counts did not match");
        long tail=out.position();out.position(mdat+8);ByteBuffer mdsize=ByteBuffer.allocate(8).putLong(tail-mdat);mdsize.flip();write(out,mdsize);out.position(tail);
        guard.check();byte[] v=tracks[1].table(movieEnd),a=tracks[2]==null?null:tracks[2].table(movieEnd);
        long end=movieEnd;end=Math.max(end,ByteBuffer.wrap(v).getLong(44));if(a!=null)end=Math.max(end,ByteBuffer.wrap(a).getLong(44));ByteBuffer.wrap(mvhd).putLong(32,end);
        byte[] moovBytes=box("moov",mvhd,v,a);
        write(out,ByteBuffer.wrap(moovBytes));out.truncate(out.position());out.force(true);
        byte[] header=ByteBuffer.allocate(ftyp.length+16).put(ftyp).putInt(1).putInt(type("mdat")).putLong(tail-mdat).array();
        return new Result(tracks[1].n,audio,end,mdat+16,tail,header,payloadSha.digest(),digest().digest(moovBytes),moovBytes.length);
    }
}
