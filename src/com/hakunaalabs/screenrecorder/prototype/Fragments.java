package com.hakunaalabs.screenrecorder.prototype;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;
import java.util.zip.CRC32;

/** One sequential payload stream. Only the writer thread touches this class. */
final class Fragments {
    static final int SCALE=1000000, INDEX=65536, LIMIT=16<<20, MAX=256;
    // Movie and audio clocks stay in microseconds. Absolute video rounding
    // avoids cumulative drift and gives a 32-bit duration nearly 12 hours.
    static final int UNIT=10;
    static long ticks(long us,int unit){return (us+unit/2)/unit;}
    static final long LEGACY_MAGIC=0x314d425245433239L, MAGIC=0x314d425245433530L;
    static final int INIT_GUARD=0x494e4932;
    static final long MAX_VIDEO_HOLD_US=0xffffffffL*UNIT;
    static final long SAFE_VIDEO_HOLD_US=MAX_VIDEO_HOLD_US-60000000L;
    static boolean nearHoldLimit(long active,long latest){
        return latest>=0&&active>=latest&&active-latest>=SAFE_VIDEO_HOLD_US;
    }
    static final class InitializationException extends IOException{
        InitializationException(){super("Damaged MP4 initialization metadata. Recording retained for recovery.");}
    }
    static final class HoldLimitException extends IOException{
        HoldLimitException(){super("Static video duration exceeds MP4 sample limit. Recording retained for recovery.");}
    }
    private static int type(String t){
        return t.charAt(0)<<24|t.charAt(1)<<16|t.charAt(2)<<8|t.charAt(3);
    }
    static final class Boxes {
        ByteBuffer b=ByteBuffer.allocate(131072);
        int box(String name){int p=b.position();b.putInt(0).putInt(type(name));return p;}
        void end(int p){b.putInt(p,b.position()-p);}
        void zero(int n){while(n-->0)b.put((byte)0);}
        void matrix(int angle,int h){
            boolean rot=angle==90;
            b.putInt(rot?0:65536).putInt(rot?65536:0).putInt(0);
            b.putInt(rot?-65536:0).putInt(rot?0:65536).putInt(0);
            b.putInt(rot?h<<16:0).putInt(0).putInt(0x40000000);
        }
    }
    static final class Config {
        int w,h,angle,fps;
        int primaries,transfer,matrix,range;
        long reorderHintUs;
        boolean hevc;
        byte[] video,audio;
    }
    // Android public MediaFormat -> ISO/IEC 14496-12 nclx values. Do not
    // guess an unspecified or vendor-specific value. nclx has no unknown-range
    // flag, so require a complete recognized triple before writing the box.
    static void color(Config c,int standard,int transfer,int range){
        switch(standard){
            case 1: c.primaries=1;c.matrix=1;break;      // BT.709
            case 2: c.primaries=5;c.matrix=6;break;      // BT.601 PAL
            case 4: c.primaries=6;c.matrix=6;break;      // BT.601 NTSC
            case 6: c.primaries=9;c.matrix=9;break;      // BT.2020 nonconstant
            default: c.primaries=c.matrix=0;
        }
        switch(transfer){
            case 1: c.transfer=8;break;                 // Linear
            case 3: c.transfer=1;break;                 // SDR video, AOSP ISO mapping
            case 6: c.transfer=16;break;                // ST2084
            case 7: c.transfer=18;break;                // HLG
            default: c.transfer=0;
        }
        c.range=range==1||range==2?range:0;
    }
    static int start(byte[] a,int p,int n){
        for(int i=p+2;i<n;){
            if((a[i]&255)>1){i+=3;continue;}
            if(a[i]==1&&a[i-1]==0&&a[i-2]==0)return i>p+2&&a[i-3]==0?i-3:i-2;
            i++;
        }
        return n;
    }
    static int get(byte[] a,int p){
        return a[p]<<24|(a[p+1]&255)<<16|(a[p+2]&255)<<8|(a[p+3]&255);
    }
    static void put(byte[] a,int p,int n){
        a[p]=(byte)(n>>>24);a[p+1]=(byte)(n>>>16);a[p+2]=(byte)(n>>>8);a[p+3]=(byte)n;
    }
    static byte[] config(boolean hevc,byte[]... csd)throws IOException{
        byte[][] units=new byte[3][];
        for(byte[] raw:csd){
            if(raw==null||raw.length==0)continue;
            if(raw[0]==1&&raw.length>(hevc?22:6)){
                if((raw[hevc?21:4]&3)!=3)throw new IOException("Unsupported NAL length field");
                return raw;
            }
            int n=raw.length,p=start(raw,0,n);
            boolean annex=p==0;
            if(!annex)p=0;
            while(p<n){
                int s=annex?p+(raw[p+2]==1?3:4):p;
                int end=annex?start(raw,s,n):n;
                if(s<end){
                    int id=hevc?((raw[s]>>1)&63)-32:(raw[s]&31)-6;
                    if(id>=0&&id<3&&units[id]==null)units[id]=Arrays.copyOfRange(raw,s,end);
                }
                p=end;
            }
        }
        byte[] sps=units[1];if(sps==null||sps.length<4||units[2]==null)throw new IOException("Missing video parameter sets");
        ByteBuffer d=ByteBuffer.allocate(60000);
        d.put((byte)1);
        if(hevc){
            if(units[0]==null)throw new IOException("Missing HEVC VPS");
            // Remove emulation prevention bytes before profile_tier_level.
            byte[] rbsp=new byte[sps.length];int k=0;
            for(int j=2;j<sps.length;j++){
                if(j>=4&&sps[j]==3&&sps[j-1]==0&&sps[j-2]==0)continue;
                rbsp[k++]=sps[j];
            }
            if(k<13)throw new IOException("Short HEVC SPS");
            d.put(rbsp,1,12).putShort((short)0xf000).put((byte)0xfc).put((byte)0xfd)
                .put((byte)0xf8).put((byte)0xf8).putShort((short)0)
                .put((byte)((((rbsp[0]>>1)&7)+1)*8+((rbsp[0]&1)<<2)+3)).put((byte)3);
        }else d.put(sps,1,3).put((byte)255).put((byte)225);
        for(int i=hevc?0:1;i<3;i++){
            if(hevc)d.put((byte)(160+i)).putShort((short)1);
            else if(i==2)d.put((byte)1);
            d.putShort((short)units[i].length).put(units[i]);
        }
        return Arrays.copyOf(d.array(),d.position());
    }
    // Inspect the decoder configuration once. An explicit zero leaves the
    // normal path unchanged. A valid AVC SPS without an explicit restriction
    // can allow reorder; use a bounded conservative DPB allowance. Invalid
    // or unsupported SPS syntax is not proof of zero. A structurally usable
    // configuration with a real SPS NAL but unknown depth gets the same
    // conservative guard; a broken record is left to existing validation.
    // No parsing error can fail a recording setup.
    static int configReorderDepth(boolean hevc,byte[] config){
        if(config==null||config.length<(hevc?23:7)||config.length>262144||config[0]!=1||
                (config[hevc?21:4]&3)!=3)return -1;
        try{
            int p=hevc?23:6,groups=hevc?config[22]&255:1,best=-1;
            for(int g=0;g<groups;g++){
                int count;
                boolean sps;
                if(hevc){sps=(config[p++]&63)==33;count=u16(config,p);p+=2;}
                else {sps=true;count=config[5]&31;}
                if(count>256)return -1;
                for(int i=0;i<count;i++){
                    int n=u16(config,p);p+=2;
                    if(n<=0||n>config.length-p)return -1;
                    if(sps){
                        if(hevc?(n<13||((config[p]>>>1)&63)!=33):(n<4||(config[p]&31)!=7))return -1;
                        int order;
                        try{order=hevc?hevcOrder(config,p,n):avcOrder(config,p,n);}
                        catch(RuntimeException malformed){order=-1;}
                        // An unknown SPS may be the active one in a multi-SPS
                        // record. Never treat missing evidence as low-delay.
                        best=Math.max(best,order<0?16:order);
                    }
                    p+=n;
                }
            }
            return best;
        }catch(RuntimeException invalid){return -1;}
    }
    private static int u16(byte[] a,int p){
        return ((a[p]&255)<<8)|(a[p+1]&255);
    }
    private static final class SpsBits {
        final byte[] rbsp;int bit,limit;
        SpsBits(byte[] a,int p,int n,int header){
            if(n<=header||n>65535||p<0||n>a.length-p)throw new IllegalArgumentException();
            rbsp=new byte[n-header];int zeros=0,k=0;
            for(int i=p+header;i<p+n;i++){
                int b=a[i]&255;
                if(zeros>=2&&b==3){
                    if(i+1>=p+n||(a[i+1]&255)>3)throw new IllegalArgumentException();
                    zeros=0;continue;
                }
                rbsp[k++]=a[i];zeros=b==0?zeros+1:0;
            }
            limit=k*8;
        }
        int bits(int n){
            if(n<0||n>30||n>limit-bit)throw new IllegalArgumentException();
            int v=0;while(n-->0){v=(v<<1)|((rbsp[bit>>>3]>>>(7-(bit&7)))&1);bit++;}return v;
        }
        void skip(int n){if(n<0||n>limit-bit)throw new IllegalArgumentException();bit+=n;}
        boolean flag(){return bits(1)!=0;}
        int ue(){
            int zeros=0;
            while(!flag()){if(++zeros>29)throw new IllegalArgumentException();}
            return ((1<<zeros)-1)+bits(zeros);
        }
        int bounded(int max){int value=ue();if(value>max)throw new IllegalArgumentException();return value;}
        int se(){int v=ue();return (v&1)==0?-(v/2):(v+1)/2;}
        void trailing(){
            if(!flag())throw new IllegalArgumentException();
            while(bit<limit)if(flag())throw new IllegalArgumentException();
        }
    }
    private static int avcOrder(byte[] a,int p,int n){
        if((a[p]&31)!=7)return -1;
        SpsBits b=new SpsBits(a,p,n,1);
        int profile=b.bits(8);int constraints=b.bits(8);b.skip(8);b.bounded(31);
        switch(profile){
            case 100:case 110:case 122:case 244:case 44:case 83:case 86:
            case 118:case 128:case 134:case 135:case 138:case 139:case 144:
                int chroma=b.bounded(3);if(chroma==3)b.skip(1);
                b.bounded(6);b.bounded(6);b.skip(1);
                if(b.flag())for(int j=0;j<(chroma==3?12:8);j++){
                    if(b.flag()){
                        int last=8,next=8;
                        for(int k=0;k<(j<6?16:64);k++){
                            if(next!=0)next=(last+b.se())&255;
                            if(next!=0)last=next;
                        }
                    }
                }
                break;
            case 66:case 77:case 88:break;
            default:return -1;
        }
        b.bounded(12);int poc=b.bounded(2);
        if(poc==0)b.bounded(12);
        else if(poc==1){
            b.skip(1);b.se();b.se();int cycle=b.bounded(255);
            while(cycle-->0)b.se();
        }
        b.bounded(32);b.skip(1);b.ue();b.ue();
        if(!b.flag())b.skip(1);b.skip(1);
        if(b.flag())for(int j=0;j<4;j++)b.ue();
        if(!b.flag()){b.trailing();return avcUnspecifiedDepth(profile,constraints);}
        if(b.flag()&&b.bits(8)==255)b.skip(32);
        if(b.flag())b.skip(1);
        if(b.flag()){b.skip(4);if(b.flag())b.skip(24);}
        if(b.flag()){b.ue();b.ue();}
        if(b.flag())b.skip(65);
        boolean nal=b.flag();if(nal)avcHrd(b);
        boolean vcl=b.flag();if(vcl)avcHrd(b);
        if(nal||vcl)b.skip(1);
        b.skip(1);
        if(!b.flag()){b.trailing();return avcUnspecifiedDepth(profile,constraints);}
        b.skip(1);for(int j=0;j<4;j++)b.ue();
        int order=b.bounded(16),buffer=b.bounded(16);b.trailing();
        return order<=buffer?order:-1;
    }
    private static int avcUnspecifiedDepth(int profile,int constraints){
        // AVC Annex E infers zero for these constraint-set-3 profiles.
        // Otherwise the inferred limit is MaxDpbFrames (at most sixteen).
        if((constraints&16)!=0&&(profile==44||profile==86||profile==100||
                profile==110||profile==122||profile==244))return 0;
        return 16;
    }
    private static void avcHrd(SpsBits b){
        int cpb=b.bounded(31)+1;b.skip(8);
        while(cpb-->0){b.ue();b.ue();b.skip(1);}
        b.skip(20);
    }
    private static int hevcOrder(byte[] a,int p,int n){
        if(n<3||((a[p]>>>1)&63)!=33)return -1;
        SpsBits b=new SpsBits(a,p,n,2);
        b.skip(4);int layers=b.bits(3);if(layers>6)return -1;
        b.skip(1);b.skip(96);
        int profiles=0,levels=0;
        for(int i=0;i<layers;i++){if(b.flag())profiles|=1<<i;if(b.flag())levels|=1<<i;}
        if(layers>0)b.skip((8-layers)*2);
        for(int i=0;i<layers;i++){if((profiles&(1<<i))!=0)b.skip(88);if((levels&(1<<i))!=0)b.skip(8);}
        b.bounded(15);int chroma=b.bounded(3);if(chroma==3)b.skip(1);
        b.ue();b.ue();
        if(b.flag())for(int j=0;j<4;j++)b.ue();
        b.bounded(8);b.bounded(8);b.bounded(12);
        int first=b.flag()?0:layers,best=0;
        for(int i=first;i<=layers;i++){
            int buffer=b.bounded(15),order=b.bounded(15);b.ue();
            if(order>buffer)return -1;
            best=Math.max(best,order);
        }
        return best;
    }
    final Boxes boxes=new Boxes();
    final ByteBuffer b=boxes.b;
    final FileChannel file;
    final long session;
    private final ByteBuffer mark=ByteBuffer.allocate(40);
    private long markedAt,markedEnd;
    private int markedSequence;
    private int markSlot;
    // Two checksummed slots in reserved free space, outside the duration
    // map and largest possible sidx. Only the writer moves the file cursor.
    boolean checkpoint(long activeUs)throws IOException{
        if(broken||sequence==0||hold.pos<0||activeUs<=index.end||
           activeUs-markedAt<2000000L||activeUs-video.maxInput<1000000L)return false;
        mark.clear();mark.putInt(0x484c4432).putLong(session).putLong(validEnd)
            .putInt(sequence).putLong(activeUs).putInt(0);
        crc.reset();crc.update(mark.array(),0,36);mark.putInt((int)crc.getValue());mark.flip();
        long old=file.position();
        try{file.position(index.start-INDEX+32+40*markSlot);write(file,mark);}
        finally{file.position(old);}
        markSlot^=1;markedAt=activeUs;markedEnd=validEnd;markedSequence=sequence;return true;
    }
    static long checkpointEnd(FileChannel input,ByteBuffer h,Index idx,long token,long pos,int count,CRC32 crc)throws IOException{
        input.position(idx.start-INDEX+32);h.clear();h.limit(80);read(input,h);
        long best=idx.end;
        for(int off=0;off<=40;off+=40){
            crc.reset();crc.update(h.array(),off,36);
            if(h.getInt(off)==0x484c4432 && h.getLong(off+4)==token &&
               h.getLong(off+12)==pos && h.getInt(off+20)==count &&
               h.getInt(off+36)==(int)crc.getValue())best=Math.max(best,h.getLong(off+24));
        }
        return best;
    }
    final Config c;
    final Index index=new Index();
    int sequence;
    long firstAt=-1,validEnd,negativeVideoOffsets;
    long finalHold264=-1;
    final CRC32 crc=new CRC32();
    final ByteBuffer[] group=new ByteBuffer[3];
    boolean gather=true;
    int batches;
    // The three buffers already contain the complete checksummed fragment.
    // A short gather advances their positions. Finish only the unsent bytes.
    private void sendFragment(long start)throws IOException{
        int n=0;group[n++]=b;
        if(video.used>0){video.view.clear();video.view.limit(video.used);group[n++]=video.view;}
        if(audio.used>0){audio.view.clear();audio.view.limit(audio.used);group[n++]=audio.view;}
        if(gather){
            try{
                if(file.write(group,0,n)>0)batches++;
                else gather=false;
            }catch(UnsupportedOperationException|IOException unsupported){
                // Retry only if no bytes reached the file. Never append a duplicate prefix.
                if(file.position()!=start)throw new IOException("Partial fragment write",unsupported);
                for(int i=0;i<n;i++)group[i].rewind();
                gather=false;
            }
        }
        for(int i=0;i<n;i++){
            if(group[i].hasRemaining())write(file,group[i]);
            group[i]=null;
        }
        video.clear();audio.clear();
    }
    final Track video=new Track(false),audio=new Track(true);
    // The final video sample of an idle flush is already durable before
    // its successor exists. Resolve just its four-byte duration on the
    // writer thread. Keep the immutable fallback under the fragment CRC.
    static final int HOLD=0x484f4c44;
    static final class Hold {
        final ByteBuffer word=ByteBuffer.allocate(4);
        long pos=-1,stamp;
        int unit=UNIT;
        int current,fallback;
        void set(long at,long dts,int value,int original){
            pos=at;stamp=dts;current=value;fallback=original;
        }
        void resolve(FileChannel ch,long next)throws IOException{
            if(pos<0)return;
            long span=ticks(next,unit)-ticks(stamp,unit);
            if(span>0xffffffffL)throw new HoldLimitException();
            int value=span>0?(int)span:fallback;
            if(value!=current){
                long restore=ch.position();
                word.clear();word.putInt(value);word.flip();
                try{ch.position(pos);write(ch,word);}
                finally{ch.position(restore);}
            }
            pos=-1;
        }
    }
    final Hold hold=new Hold();
    boolean broken;
    Fragments(FileChannel file,Config c,long token)throws IOException{
        this.file=file;this.c=c;session=token;
        // A reported or previously observed exact-profile reorder condition
        // lets us start the bounded decode lead before any frame is written.
        long hint=c.reorderHintUs;
        if(hint<=0){
            int depth=configReorderDepth(c.hevc,c.video);
            if(depth>0)hint=Math.max(100000,depth*1000000L/Math.max(1,c.fps));
        }
        if(hint>0){
            video.streamReorder=true;
            video.backward=Math.min(500000,hint);
        }
        int f=boxes.box("ftyp");b.putInt(type("iso6")).putInt(0).putInt(type("iso6")).putInt(type("isom")).putInt(type("mp41")).putInt(type("dash"));boxes.end(f);
        int tag=boxes.box("free");b.putLong(MAGIC).putLong(token);boxes.zero(16);boxes.end(tag);
        int moov=boxes.box("moov"),mvhd=boxes.box("mvhd");
        b.putInt(1<<24).putLong(0).putLong(0).putInt(SCALE);index.movie=b.position();
        b.putLong(0).putInt(65536).putShort((short)256);boxes.zero(10);boxes.matrix(0,0);boxes.zero(24);b.putInt(3);boxes.end(mvhd);
        track(false);if(c.audio!=null)track(true);
        int mvex=boxes.box("mvex"),mehd=boxes.box("mehd");b.putInt(1<<24);index.duration=b.position();b.putLong(0);boxes.end(mehd);
        for(int i=1;i<=(c.audio==null?1:2);i++){
            int t=boxes.box("trex");b.putInt(0).putInt(i).putInt(1);boxes.zero(12);boxes.end(t);
        }
        boxes.end(mvex);boxes.end(moov);
        b.putInt(INDEX).putInt(type("free"));index.start=b.position()+INDEX-8;
        int offsets=b.position();
        for(int o:index.trackFields)b.putInt(o);
        crc.update(b.array(),offsets,16);b.putInt((int)crc.getValue());crc.reset();
        b.putInt(56,index.start).putInt(60,index.movie).putInt(64,index.duration);
        crc.update(b.array(),0,68);b.putInt(68,(int)crc.getValue());
        // Versioned immutable initialization checksum. The reserved free box
        // keeps this outside the largest sidx and both checkpoint slots.
        int init=initializationCrc(b.array(),index);
        b.position(index.start-INDEX+112);b.putInt(INIT_GUARD).putInt(init).putInt(~init);
        b.flip();write(file,b);file.position(index.start);
    }
    static int initializationCrc(byte[] bytes,Index idx)throws IOException{
        int limit=idx.start-INDEX;
        if(limit<72||limit>bytes.length)throw new InitializationException();
        int[] mutable={idx.movie,idx.duration,idx.trackFields[0],idx.trackFields[1],idx.trackFields[2],idx.trackFields[3]};
        Arrays.sort(mutable);
        CRC32 sum=new CRC32();int from=72;
        for(int at:mutable){
            if(at==0)continue;
            if(at<from||at>limit-8)throw new InitializationException();
            sum.update(bytes,from,at-from);
            for(int i=0;i<8;i++)sum.update(0);
            from=at+8;
        }
        sum.update(bytes,from,limit-from);return (int)sum.getValue();
    }
    // Legacy files have no immutable CRC. Walk the actual box structure,
    // not byte-pattern search, and require structurally usable decoder records.
    // Preserve questionable legacy files pending instead of rewriting them.
    private static int boxEnd(byte[] a,int p,int limit)throws IOException{
        if(p<0||p>limit-8||limit>a.length)throw new InitializationException();
        int n=get(a,p);if(n<8||n>limit-p)throw new InitializationException();
        return p+n;
    }
    private static int child(byte[] a,int start,int end,String tag)throws IOException{
        int found=-1;
        for(int p=start;p<end;){int next=boxEnd(a,p,end);
            if(get(a,p+4)==type(tag)){if(found>=0)throw new InitializationException();found=p;}
            p=next;
        }
        if(found<0)throw new InitializationException();return found;
    }
    private static void decoderRecord(byte[] a,int start,int end,boolean hevc)throws IOException{
        if(end-start<(hevc?23:7)||a[start]!=1||(a[start+(hevc?21:4)]&3)!=3)throw new InitializationException();
        int p=start+(hevc?23:6),groups=hevc?(a[start+22]&255):2,mask=0;
        if(groups==0)throw new InitializationException();
        for(int g=0;g<groups;g++){
            int kind,n;
            if(hevc){if(p>end-3)throw new InitializationException();kind=a[p++]&63;n=u16(a,p);p+=2;}
            else if(g==0){kind=7;n=a[start+5]&31;}
            else {if(p>=end)throw new InitializationException();kind=8;n=a[p++]&255;}
            if(n>256)throw new InitializationException();
            for(int i=0;i<n;i++){
                if(p>end-2)throw new InitializationException();int len=u16(a,p);p+=2;
                if(len<(hevc?2:1)||len>end-p||(hevc?(a[p]>>>1)&63:a[p]&31)!=kind)throw new InitializationException();
                if(hevc&&kind>=32&&kind<=34)mask|=1<<(kind-32);
                if(!hevc&&kind>=7&&kind<=8)mask|=1<<(kind-7);
                p+=len;
            }
        }
        // AVC extensions, when present, follow PPS; do not reject a valid
        // high-profile decoder record solely because it has extension bytes.
        if(mask!=(hevc?7:3)||hevc&&p!=end)throw new InitializationException();
    }
    private static void legacyInitialization(byte[] a,Index idx)throws IOException{
        int end=idx.start-INDEX;
        if(boxEnd(a,72,end)!=end||get(a,76)!=type("moov"))throw new InitializationException();
        int mvhd=child(a,80,end,"mvhd"),mvex=child(a,80,end,"mvex"),mehd=child(a,mvex+8,boxEnd(a,mvex,end),"mehd");
        if(idx.movie!=mvhd+32||idx.duration!=mehd+12)throw new InitializationException();
        int videoTracks=0,audioTracks=0;
        for(int p=80;p<end;){
            int next=boxEnd(a,p,end);
            if(get(a,p+4)==type("trak")){
                int tkhd=child(a,p+8,next,"tkhd");
                int mdia=child(a,p+8,next,"mdia"),me=boxEnd(a,mdia,next);
                int mdhd=child(a,mdia+8,me,"mdhd");
                int hdlr=child(a,mdia+8,me,"hdlr"),he=boxEnd(a,hdlr,me);
                if(he-hdlr<20)throw new InitializationException();
                boolean sound=get(a,hdlr+16)==type("soun");
                if(!sound&&get(a,hdlr+16)!=type("vide"))throw new InitializationException();
                if(idx.trackFields[sound?2:0]!=tkhd+36||idx.trackFields[sound?3:1]!=mdhd+32)throw new InitializationException();
                int minf=child(a,mdia+8,me,"minf"),mine=boxEnd(a,minf,me);
                int stbl=child(a,minf+8,mine,"stbl"),se=boxEnd(a,stbl,mine);
                int stsd=child(a,stbl+8,se,"stsd"),de=boxEnd(a,stsd,se);
                if(de-stsd<24||get(a,stsd+12)!=1)throw new InitializationException();
                int entry=stsd+16,ee=boxEnd(a,entry,de),kind=get(a,entry+4);
                if(ee!=de)throw new InitializationException();
                if(sound){
                    if(kind!=type("mp4a")||entry+36>ee)throw new InitializationException();
                    int es=child(a,entry+36,ee,"esds"),esEnd=boxEnd(a,es,ee);
                    if(esEnd-es<24||a[es+12]!=3)throw new InitializationException();
                    audioTracks++;
                }else{
                    boolean hevc=kind==type("hvc1");
                    if(!hevc&&kind!=type("avc1")||entry+86>ee)throw new InitializationException();
                    int cfg=child(a,entry+86,ee,hevc?"hvcC":"avcC"),ce=boxEnd(a,cfg,ee);
                    decoderRecord(a,cfg+8,ce,hevc);videoTracks++;
                }
            }
            p=next;
        }
        if(videoTracks!=1||audioTracks!=(idx.trackFields[2]!=0?1:0))throw new InitializationException();
    }
    private static void verifyInitialization(FileChannel input,Index idx,boolean versioned)throws IOException{
        // At most the small initialization prefix; never read compressed media.
        int length=idx.start-INDEX;
        ByteBuffer setup=ByteBuffer.allocate(length);input.position(0);read(input,setup);
        if(versioned){
            ByteBuffer marker=ByteBuffer.allocate(12);input.position(length+112);read(input,marker);
            int tag=marker.getInt(),expected=marker.getInt(),inverse=marker.getInt();
            if(tag!=INIT_GUARD||inverse!=~expected||initializationCrc(setup.array(),idx)!=expected)
                throw new InitializationException();
        }else legacyInitialization(setup.array(),idx);
    }
    static void inBand264(FileChannel in,FileChannel out,Index idx,boolean hevc)throws IOException{
        int length=idx.start-INDEX;
        ByteBuffer prefix=ByteBuffer.allocate(length);in.position(0);read(in,prefix);byte[] a=prefix.array();
        int moov=72,end=boxEnd(a,moov,length),entry=-1,cfg=-1;
        for(int p=80;p<end;){int next=boxEnd(a,p,end);
            if(get(a,p+4)==type("trak")){
                int mdia=child(a,p+8,next,"mdia"),me=boxEnd(a,mdia,next),handler=child(a,mdia+8,me,"hdlr");
                if(get(a,handler+16)==type("vide")){
                    int minf=child(a,mdia+8,me,"minf"),mi=boxEnd(a,minf,me);
                    int stbl=child(a,minf+8,mi,"stbl"),st=boxEnd(a,stbl,mi);
                    int stsd=child(a,stbl+8,st,"stsd"),de=boxEnd(a,stsd,st);
                    if(entry>=0||get(a,stsd+12)!=1)throw new InitializationException();
                    entry=stsd+16;int ee=boxEnd(a,entry,de);
                    if(get(a,entry+4)!=type(hevc?"hvc1":"avc1")||ee!=de)throw new InitializationException();
                    cfg=child(a,entry+86,ee,hevc?"hvcC":"avcC");
                    int ce=boxEnd(a,cfg,ee);decoderRecord(a,cfg+8,ce,hevc);
                    if(hevc){int q=cfg+8+23,groups=a[cfg+8+22]&255;
                        for(int g=0;g<groups;g++){a[q]&=0x7f;int n=u16(a,q+1);q+=3;
                            for(int i=0;i<n;i++){int size=u16(a,q);q+=2+size;}}
                    }
                }
            }p=next;
        }
        if(entry<0||cfg<0)throw new InitializationException();
        put(a,entry+4,type(hevc?"hev1":"avc3"));
        int init=initializationCrc(a,idx);out.position(0);write(out,ByteBuffer.wrap(a));
        ByteBuffer guard=ByteBuffer.allocate(12).putInt(INIT_GUARD).putInt(init).putInt(~init);guard.flip();
        out.position(length+112);write(out,guard);
    }
    // Append only to a private, disposable copy of a finalized recording.
    // The original is never changed. Repair rebuilds the verified sidx and
    // shortens the previous mutable hold to this exact presentation anchor.
    static void appendAnchor264(FileChannel in,FileChannel out,Fragments original,byte[] packet,long time,long end,boolean inBand)throws IOException{
        appendAnchor264(in,out,original,packet,time,end,inBand,null);
    }
    static void appendAnchor264(FileChannel in,FileChannel out,Fragments original,byte[] packet,long time,long end,boolean inBand,Progress progress)throws IOException{
        if(original.broken||original.finalHold264<0||packet.length==0||packet.length>LIMIT||
            time<=original.video.maxInput||end-time<UNIT||original.index.end!=end||
            in.size()<original.validEnd)throw new IOException("Ineligible idle tail");
        if(inBand)inBand264(in,out,original.index,original.c.hevc);
        Boxes z=new Boxes();ByteBuffer q=z.b;
        int moof=z.box("moof"),mfhd=z.box("mfhd");q.putInt(0).putInt(original.sequence+1);z.end(mfhd);
        int traf=z.box("traf"),tfhd=z.box("tfhd");q.putInt(0x020000).putInt(1);z.end(tfhd);
        int tfdt=z.box("tfdt");q.putInt(1<<24).putLong(ticks(time,UNIT));z.end(tfdt);
        int trun=z.box("trun");q.putInt(0x01000f01).putInt(1);int off=q.position();q.putInt(0)
            .putInt((int)(ticks(end,UNIT)-ticks(time,UNIT))).putInt(packet.length).putInt(0x02000000).putInt(0);
        z.end(trun);z.end(traf);
        int check=z.box("free");q.putLong(time).putLong(end).putInt(0);z.end(check);z.end(moof);
        int data=q.position()+8;q.putInt(off,data);CRC32 sum=new CRC32();sum.update(q.array(),0,data-12);sum.update(packet);
        q.putInt(data-12,(int)sum.getValue());q.putInt(packet.length+8).putInt(type("mdat"));q.flip();
        out.position(original.validEnd);write(out,q);write(out,ByteBuffer.wrap(packet));out.truncate(out.position());
        int count=repair(in,out,original.session,progress);
        if(count!=original.sequence+1)throw new IOException("Idle anchor verification failed");
    }
    void track(boolean sound){
        int id=sound?2:1;
        int trak=boxes.box("trak"),tkhd=boxes.box("tkhd");
        index.trackFields[sound?2:0]=b.position()+28;
        b.putInt(0x1000007).putLong(0).putLong(0).putInt(id).putInt(0).putLong(0);boxes.zero(12);
        b.putShort((short)(sound?256:0)).putShort((short)0);boxes.matrix(sound?0:c.angle,c.h);
        b.putInt(sound?0:c.w<<16).putInt(sound?0:c.h<<16);boxes.end(tkhd);
        int mdia=boxes.box("mdia"),mdhd=boxes.box("mdhd");
        index.trackFields[sound?3:1]=b.position()+24;
        b.putInt(1<<24).putLong(0).putLong(0).putInt(sound?SCALE:SCALE/UNIT).putLong(0).putShort((short)0x55c4).putShort((short)0);boxes.end(mdhd);
        int hdlr=boxes.box("hdlr");b.putLong(0).putInt(type(sound?"soun":"vide"));boxes.zero(13);boxes.end(hdlr);
        int minf=boxes.box("minf"),mh=boxes.box(sound?"smhd":"vmhd");b.putInt(sound?0:1);boxes.zero(sound?4:8);boxes.end(mh);
        int dinf=boxes.box("dinf"),dref=boxes.box("dref");b.putInt(0).putInt(1);
        int url=boxes.box("url ");b.putInt(1);boxes.end(url);boxes.end(dref);boxes.end(dinf);
        int stbl=boxes.box("stbl"),stsd=boxes.box("stsd");b.putInt(0).putInt(1);
        int entry=boxes.box(sound?"mp4a":c.hevc?"hvc1":"avc1");b.putLong(1);
        if(sound){
            b.putLong(0).putShort((short)2).putShort((short)16).putInt(0).putInt(48000<<16);
            int es=boxes.box("esds"),n=c.audio.length;
            b.putInt(0).put((byte)3).put((byte)(23+n)).putShort((short)2).put((byte)0)
             .put((byte)4).put((byte)(15+n)).put((byte)64).put((byte)21);boxes.zero(3);
            b.putInt(192000).putInt(192000).put((byte)5).put((byte)n).put(c.audio).put((byte)6).put((byte)1).put((byte)2);boxes.end(es);
        }else{
            boxes.zero(16);b.putShort((short)c.w).putShort((short)c.h).putInt(72<<16).putInt(72<<16).putInt(0).putShort((short)1);
            boxes.zero(32);b.putShort((short)24).putShort((short)-1);
            int extra=boxes.box(c.hevc?"hvcC":"avcC");b.put(c.video);boxes.end(extra);
            if(c.primaries>0&&c.transfer>0&&c.matrix>0&&c.range>0){
                int colr=boxes.box("colr");
                b.putInt(type("nclx")).putShort((short)c.primaries).putShort((short)c.transfer)
                    .putShort((short)c.matrix).put((byte)(c.range==1?0x80:0));
                boxes.end(colr);
            }
        }
        boxes.end(entry);boxes.end(stsd);
        for(String name:new String[]{"stts","stsc","stsz","stco"}){
            int empty=boxes.box(name);b.putLong(0);if(name.equals("stsz"))b.putInt(0);boxes.end(empty);
        }
        boxes.end(stbl);boxes.end(minf);boxes.end(mdia);boxes.end(trak);
    }
    static void write(FileChannel ch,ByteBuffer bytes)throws IOException{
        while(bytes.hasRemaining())if(ch.write(bytes)<=0)throw new IOException("Storage stalled");
    }
    static void read(FileChannel ch,ByteBuffer bytes)throws IOException{
        while(bytes.hasRemaining())if(ch.read(bytes)<=0)throw new EOFException();
        bytes.flip();
    }
    final class Track {
        final boolean sound;
        byte[] data;
        ByteBuffer view;
        int used,count;
        final long[] pts=new long[MAX],dts=new long[MAX];
        final int[] sizes=new int[MAX],flags=new int[MAX];
        long end,previous=-1,maxInput=-1,backward=0;
        boolean reorder,streamReorder;
        private int[] shortPrefixes;
        long keyAnchor=-1;
        // Decode-only fence. A future reference can cross an arbitrary idle
        // interval while older B pictures are still outstanding. Keep only
        // timestamps here, never a queue of compressed frames. This state
        // spans flushes, unlike the sample arrays.
        long[] history;
        int cursor,available,fenceLeft;
        boolean fencedFragment;
        long decodeInput(long time){
            if(sound||!streamReorder)return time;
            if(keyAnchor==time){available=fenceLeft=0;return time;} // closed random access
            if(maxInput>=0 && time-maxInput>400000)fenceLeft=16;
            if(fenceLeft==0)return time;
            // A rolling window also bounds the lead on repeated stalls.
            if(available==0)cursor=0;
            long fence=available<16?(available==0?maxInput:history[0]):history[cursor];
            history[cursor]=maxInput;
            cursor=(cursor+1)&15;
            if(available<16)available++;
            if(--fenceLeft==0)available=0;
            fencedFragment=true;
            // Stay inside signed trun composition range even on very long
            // static screens. Only the decode schedule moves, never the PTS.
            return Math.max(time-(Integer.MAX_VALUE*(long)UNIT-500000L),Math.min(time,fence));
        }
        Track(boolean sound){this.sound=sound;if(!sound)history=new long[16];data=new byte[sound?16384:262144];view=ByteBuffer.wrap(data);}
        void ensure(int n)throws IOException{
            if(n>LIMIT+131072)throw new IOException("Encoded packet exceeds buffer limit");
            if(n>data.length){
                data=Arrays.copyOf(data,Math.min(LIMIT+131072,Math.max(data.length*2,n)));
                view=ByteBuffer.wrap(data);
            }
        }
        void add(ByteBuffer packet,boolean key,long time)throws IOException{
            int from=used,n=packet.remaining(),to=from+n;
            ensure(to);packet.get(data,from,n);
            if(!sound){
                // Keep valid 4-byte AVCC lengths. Convert Annex B in the reusable buffer.
                int pos=from;
                while(pos+4<=to){
                    int length=get(data,pos);
                    if(length<=0||length>to-pos-4)break;
                    pos+=length+4;
                }
                if(pos!=to){
                    pos=start(data,from,to);
                    if(pos!=from)throw new IOException("Unsupported NAL framing");
                    // Expand 3-byte Annex B prefixes in one backwards pass.
                    // Store only short prefix positions. Each payload byte moves at most once.
                    int shortCount=0;
                    while(pos<to){
                        int prefix=data[pos+2]==1?3:4;
                        int payload=pos+prefix;
                        if(payload>=to)throw new IOException("Empty NAL");
                        int next=start(data,payload,to);
                        if(next<=payload)throw new IOException("Empty NAL");
                        if(prefix==3){
                            if(shortCount>=131072)throw new IOException("Too many NAL units");
                            if(shortPrefixes==null)shortPrefixes=new int[16];
                            if(shortCount==shortPrefixes.length)shortPrefixes=Arrays.copyOf(shortPrefixes,shortCount*2);
                            int len=next-payload;
                            if(len>0xffffff)throw new IOException("Invalid NAL length");
                            data[pos]=(byte)(len>>>16);data[pos+1]=(byte)(len>>>8);data[pos+2]=(byte)len;
                            shortPrefixes[shortCount++]=pos;
                        }else put(data,pos,next-payload);
                        pos=next;
                    }
                    if(shortCount>0){
                        ensure(to+shortCount);
                        int end=to;
                        // Short NAL lengths must exclude subsequent 4-byte units.
                        // Their first three prefix bytes can hold a temporary length.
                        for(int i=shortCount-1;i>=0;i--){
                            int at=shortPrefixes[i],length=((data[at]&255)<<16)|((data[at+1]&255)<<8)|(data[at+2]&255);
                            System.arraycopy(data,at+3,data,at+4+i,end-at-3);
                            put(data,at+i,length);
                            end=at;
                        }
                        to+=shortCount;
                    }
                }
            }
            if(!sound&&count==0&&key&&streamReorder){
                // Avoid scheduling an actual random-access point hundreds of ms
                // before its presentation position. Closed points cannot have
                // leading pictures. Open IRAPs can: keep the full earlier decode
                // schedule unless a prior presentation boundary is available.
                // Scan only key packets after normalization; ordinary capture
                // (without evidence of reordering) remains byte-identical.
                for(int at=from;at+4<to;){
                    int length=get(data,at);
                    if(length<=0||length>to-at-4)break;
                    int nal=c.hevc?(data[at+4]>>>1)&63:data[at+4]&31;
                    if(!c.hevc&&nal==5){keyAnchor=time;break;}
                    if(c.hevc&&(nal==18||nal==20)){keyAnchor=time;break;}
                    if(c.hevc&&nal>=16&&nal<=21&&maxInput>=0&&maxInput<time){
                        // Previous GOP's highest input PTS, rather than the
                        // IRAP PTS, bounds the start without assuming no RASL/RADL.
                        keyAnchor=ticks(maxInput,UNIT)*UNIT+UNIT;break;
                    }
                    // Don't infer random access from a later NAL after an ordinary VCL.
                    if(c.hevc?nal<32:nal>=1&&nal<=5)break;
                    at+=4+length;
                }
            }
            if(count>0&&time<pts[count-1])reorder=true;
            dts[count]=decodeInput(time);
            maxInput=Math.max(maxInput,time);
            pts[count]=time;sizes[count]=to-from;
            flags[count++]=key||sound?0x02000000:0x01010000;used=to;
        }
        int traf(long next)throws IOException{
            if(count==0)return -1;
            if(reorder)Arrays.sort(dts,0,count);
            // Only reordered video receives an earlier decode schedule. The
            // encoded presentation timestamps are retained in composition offsets.
            // Use a limited lead to absorb reorder across fragment boundaries.
            long step=Math.max(1,SCALE/Math.max(1,c.fps));
            long lead=!sound&&streamReorder?Math.min(500000,Math.max(Math.max(100000,12*step),backward+4*step)):0;
            for(int i=0;i<count;i++){
                long stamp=Math.max(0,dts[i]-lead);
                if(i==0&&count==1&&keyAnchor>=0)stamp=Math.max(stamp,keyAnchor);
                dts[i]=sound?Math.max(stamp,previous+1):Math.max(ticks(stamp,UNIT)*UNIT,previous<0?0:previous+UNIT);previous=dts[i];
            }
            int traf=boxes.box("traf"),head=boxes.box("tfhd");
            b.putInt(0x020000).putInt(sound?2:1);boxes.end(head);
            int tfdt=boxes.box("tfdt");b.putInt(1<<24).putLong(sound?dts[0]:dts[0]/UNIT);boxes.end(tfdt);
            int trun=boxes.box("trun");b.putInt(0x01000f01).putInt(count);int offset=b.position();b.putInt(0);
            for(int i=0;i<count;i++){
                // At a fragment edge, next is a presentation timestamp,
                // not a decode timestamp. Account for the same lead so a
                // reordered final sample does not artificially extend duration.
                long nextDecode=next<0?next:Math.max(0,next-lead);
                // Flush can precede decodeInput for the first post-stall picture.
                // Do not give its gap to the previous fragment as decode duration.
                if(i+1==count && !sound && streamReorder &&
                   ((fencedFragment && fenceLeft>0) || next-maxInput>400000))nextDecode=dts[i]+UNIT;
                long delta=(i+1<count?dts[i+1]:nextDecode)-dts[i];
                if(delta<=0)delta=sound?21333:Math.max(1,SCALE/c.fps);
                long units=sound?delta:Math.max(1,ticks(delta,UNIT));
                if(!sound&&units>0xffffffffL)throw new HoldLimitException();
                units=Math.min(0xffffffffL,units);
                long composition=sound?pts[i]-dts[i]:ticks(pts[i],UNIT)-dts[i]/UNIT;
                if(composition<Integer.MIN_VALUE||composition>Integer.MAX_VALUE)
                    throw new IOException("Encoder timestamp order exceeds MP4 composition range. Saving complete fragments.");
                if(!sound&&composition<0)negativeVideoOffsets++;
                b.putInt((int)units).putInt(sizes[i]).putInt(flags[i]).putInt((int)composition);
                // A catch-up jump in decode time is not extra presentation
                // duration. The movie end also includes the actual stop time.
                end=Math.max(end,pts[i]+(fencedFragment?Math.min(delta,step):delta));
            }
            boxes.end(trun);boxes.end(traf);return offset;
        }
        void clear(){count=used=0;reorder=false;keyAnchor=-1;fencedFragment=false;}
    }
    void sample(boolean sound,boolean key,long time,ByteBuffer packet,long now)throws IOException{
        if(broken)throw new IOException("Fragment stream closed");
        if(time<0||packet.remaining()==0||packet.remaining()>LIMIT)throw new IOException("Invalid encoded packet");
        if(sound&&c.audio==null)return;
        if(!sound&&sequence==0&&video.count==0&&!key)throw new IOException("First frame must be sync");
        // Recognize a backwards presentation sample before the existing
        // fragment flush, including reordering across the boundary.
        // A reordered-capable stream can emit a future reference picture
        // across a sudden presentation gap before its earlier B pictures.
        // Reserve the bounded lead before this packet can be flushed, not
        // only after a backwards timestamp appears. No effect on a stream
        // whose configuration says zero reorder and has not reordered.
        if(!sound&&video.streamReorder&&video.maxInput>=0&&time>video.maxInput){
            video.backward=Math.max(video.backward,Math.min(500000,time-video.maxInput));
        }
        if(!sound&&video.maxInput>=0&&time<video.maxInput){
            video.streamReorder=true;
            video.backward=Math.max(video.backward,video.maxInput-time);
        }
        if((video.count>0||audio.count>0)&&(sequence>0||video.count>0)&&
            ((!sound&&key&&video.count>0)||video.count>=MAX||audio.count>=MAX||
            video.used+audio.used+packet.remaining()>(2<<20)||now-firstAt>=110||
            (video.count==1&&video.flags[0]==0x02000000&&!sound))){
            flush(sound?-1:time,sound?time:-1,now);
        }
        if(firstAt<0)firstAt=now;
        (sound?audio:video).add(packet,key,time);
    }
    void idle(long now)throws IOException{
        if(firstAt>=0&&now-firstAt>=110)flush(-1,-1,now);
    }
    void flush(long nextVideo,long nextAudio,long now)throws IOException{
        if(broken||(video.count==0&&audio.count==0)||(sequence==0&&video.count==0))return;
        broken=true;
        long pos=file.position();
        long key=video.count>0&&video.flags[0]==0x02000000?video.pts[0]:-1;
        b.clear();int moof=boxes.box("moof"),mfhd=boxes.box("mfhd");
        b.putInt(0).putInt(sequence+1);boxes.end(mfhd);
        int v=video.traf(nextVideo),a=audio.traf(nextAudio);
        int pending=-1;
        if(v>=0){
            hold.resolve(file,video.dts[0]);
            // The trun data-offset word precedes 16-byte sample entries.
            // Normal video-triggered flushes already know the next timestamp.
            if(nextVideo<0 || (video.streamReorder && nextVideo-video.maxInput>400000))
                pending=v+4+(video.count-1)*16;
        }
        int check=boxes.box("free");
        if(pending>=0)b.putInt(HOLD).putInt(b.getInt(pending)).putLong(video.maxInput);
        b.putLong(key).putLong(Math.max(video.end,audio.end)).putInt(0);
        boxes.end(check);boxes.end(moof);
        int off=b.position()+8;
        if(v>=0)b.putInt(v,off);
        if(a>=0)b.putInt(a,off+video.used);
        crc.reset();crc.update(b.array(),0,off-12);
        crc.update(video.data,0,video.used);crc.update(audio.data,0,audio.used);
        b.putInt(off-12,(int)crc.getValue());
        b.putInt(8+video.used+audio.used).putInt(type("mdat"));
        b.flip();sendFragment(pos);
        if(pending>=0)hold.set(pos+pending,video.previous,b.getInt(pending),b.getInt(pending));
        validEnd=file.position();sequence++;index.add(pos,key,Math.max(video.end,audio.end));
        firstAt=-1;broken=false;

    }
    void finish(long end)throws IOException{finish(end,true);}
    void finish(long end,boolean explicitBoundary)throws IOException{
        flush(end,-1,0);
        if(sequence==0)throw new IOException("No complete fragment");
        file.truncate(validEnd);
        // A failed fragment write may already have resolved the preceding
        // mutable duration from uncommitted data. Do not publish that prefix
        // with a lost checkpoint: let checksum-based pending recovery restore
        // the last verified fragment and matching clock record.
        if(broken&&markedSequence==sequence&&markedEnd==validEnd&&markedAt>index.end&&
                (!explicitBoundary||end>=markedAt))
            throw new IOException("Interrupted fragment finalization; recover the verified recording.");
        if(!broken){
            long stop=Math.max(end,index.end);
            // An interrupted writer can still publish a valid prefix. Use only
            // an actually committed checkpoint for this exact prefix, as repair
            // does, rather than discarding a proven interval of static video.
            if(!explicitBoundary&&hold.pos>=0&&markedSequence==sequence&&markedEnd==validEnd)
                stop=Math.max(stop,markedAt);
            // A known earlier stop must not be extended by a stale time slot,
            // including if this finalized file is later repaired.
            if(explicitBoundary&&markedAt>stop){
                long old=file.position();
                try{file.position(index.start-INDEX+32);write(file,ByteBuffer.allocate(80));file.force(true);}
                finally{file.position(old);}
            }
            index.end=Math.max(index.end,stop);
            // A reordered track may already include a decode lead. Avoid
            // adding that lead to the final frame's presentation duration.
            if(hold.pos>=0 && video.streamReorder && stop>video.maxInput)
                stop=hold.stamp+(stop-video.maxInput);
            finalHold264=hold.pos;
            hold.resolve(file,stop);
        }
        index.finish(file,validEnd);
    }
    static final class Index {
        int start,movie,duration,count,unit=UNIT;
        long tick(long us){return ticks(us,unit);}
        final int[] trackFields=new int[4];
        long end;
        final long[] pts=new long[5400],pos=new long[5400];
        void add(long offset,long key,long finish){
            if(key>=0&&count<pts.length&&(count==0||key>pts[count-1])){
                pos[count]=offset;pts[count++]=key;
            }
            end=finish;
        }
        // A clean stop can hold a static last frame past the last flushed mdat.
        // Trust that extra time only when all duration copies AND the original
        // seek table describe exactly the CRC-verified media prefix.
        void restoreHold(FileChannel in,ByteBuffer h,long mediaEnd)throws IOException{
            if(count==0||pos[0]!=start||trackFields[0]==0||trackFields[1]==0)return;
            long saved=readDuration(in,h,movie);
            if(saved<=end||saved<=pts[count-1]||tick(saved)-tick(pts[count-1])>0xffffffffL||
                    readDuration(in,h,duration)!=saved)return;
            for(int offset:trackFields)
                if(offset!=0&&readDuration(in,h,offset)!=(offset==trackFields[1]?tick(saved):saved))return;
            int bytes=40+12*count;
            in.position(start-bytes);h.clear();h.limit(bytes);read(in,h);
            if(h.getInt()!=bytes||h.getInt()!=type("sidx")||h.getInt()!=(1<<24)||
               h.getInt()!=1||h.getInt()!=SCALE/unit||h.getLong()!=tick(pts[0])||
               h.getLong()!=0||h.getInt()!=count)return;
            for(int i=0;i<count;i++){
                long size=(i+1<count?pos[i+1]:mediaEnd)-pos[i];
                long span=tick(i+1<count?pts[i+1]:saved)-tick(pts[i]);
                if(size<=0||span<=0||h.getInt()!=size||(h.getInt()&0xffffffffL)!=span||
                        h.getInt()!=0x90000000)return;
            }
            end=saved;
        }
        private static long readDuration(FileChannel in,ByteBuffer h,int offset)throws IOException{
            in.position(offset);h.clear();h.limit(8);read(in,h);return h.getLong();
        }
        void finish(FileChannel file,long size)throws IOException{
            ByteBuffer header=ByteBuffer.allocate(INDEX);
            header.putLong(end);header.flip();file.position(movie);write(file,header);
            header.rewind();file.position(duration);write(file,header);
            for(int o:trackFields)if(o!=0){header.clear();header.putLong(o==trackFields[1]?tick(end):end);header.flip();file.position(o);write(file,header);}
            if(count>0){
                int bytes=40+12*count;
                header.clear();header.putInt(bytes).putInt(type("sidx")).putInt(1<<24)
                    .putInt(1).putInt(SCALE/unit).putLong(tick(pts[0])).putLong(0).putInt(count);
                boolean fits=true;
                for(int i=0;i<count;i++){
                    long n=(i+1<count?pos[i+1]:size)-pos[i],dt=tick(i+1<count?pts[i+1]:end)-tick(pts[i]);
                    if(n<=0||n>Integer.MAX_VALUE||dt<=0||dt>0xffffffffL){fits=false;break;}
                    header.putInt((int)n).putInt((int)dt).putInt(0x90000000);
                }
                if(fits){
                    header.flip();file.position(start-bytes);write(file,header);
                    header.clear();header.putInt(INDEX-bytes);header.flip();file.position(start-INDEX);write(file,header);
                    // Each sidx entry spans multiple moofs. Leave a legal empty
                    // box outside the indexed media so readers such as FFmpeg
                    // 7.1 can discover the intervening fragments on seek.
                    // Repair truncates to the last CRC-verified mdat before
                    // rebuilding this footer. Never discard media on ENOSPC.
                    header.clear();header.putInt(8).putInt(type("free"));header.flip();
                    try{file.position(size);write(file,header);}
                    catch(IOException noSpace){file.truncate(size);}
                }
            }
            file.force(true);
        }
    }
    /** Validate the per-session token before touching a pending destination.
     * Rebuild only the seek table and durations, leaving media bytes in place. */
    interface Progress {void scanned(long bytes,long total)throws IOException;}
    static int repair(FileChannel input,FileChannel output,long token)throws IOException{
        return repair(input,output,token,null);
    }
    static int repair(FileChannel input,FileChannel output,long token,Progress progress)throws IOException{
        long size=input.size();
        ByteBuffer h=ByteBuffer.allocate(65536);CRC32 crc=new CRC32();
        input.position(0);h.limit(72);read(input,h);crc.update(h.array(),0,68);
        long magic=h.getLong(40);
        if((magic!=MAGIC&&magic!=LEGACY_MAGIC)||h.getLong(48)!=token||h.getInt(68)!=(int)crc.getValue())
            throw new IOException("Unrecognized recording");
        Index idx=new Index();idx.start=h.getInt(56);idx.movie=h.getInt(60);idx.duration=h.getInt(64);
        if(idx.start<INDEX+72||idx.start>262144||idx.movie!=112||idx.duration<idx.movie+8||idx.duration>idx.start-INDEX-8)
            throw new IOException("Invalid recording layout");
        if(size<idx.start)return 0;
        input.position(idx.start-INDEX+8);h.clear();h.limit(20);read(input,h);
        crc.reset();crc.update(h.array(),0,16);
        if((int)crc.getValue()!=h.getInt(16))throw new InitializationException();
        for(int i=0;i<4;i++){
            int o=h.getInt();
            if(o!=0&&(o<idx.movie+8||o>idx.duration-8))throw new InitializationException();
            idx.trackFields[i]=o;
        }
        if(idx.trackFields[1]<8)throw new InitializationException();
        // Validate setup before reading its mutable clock or changing any file data.
        verifyInitialization(input,idx,magic==MAGIC);
        input.position(idx.trackFields[1]-4);h.clear();h.limit(4);read(input,h);
        int scale=h.getInt();
        if(scale!=SCALE && scale!=SCALE/UNIT)throw new InitializationException();
        idx.unit=SCALE/scale;
        long pos=idx.start;int count=0;
        Hold pending=new Hold();pending.unit=idx.unit;long pendingPts=-1;
        long checkpoint=pos;
        if(progress!=null)progress.scanned(0,size);
        while(pos+8<=size){
            input.position(pos);h.clear();h.limit(8);read(input,h);
            int m=h.getInt();
            if(h.getInt()!=type("moof")||m<100||m>65528||pos+m+8>size)break;
            input.position(pos);h.clear();h.limit(m+8);read(input,h);
            int length=h.getInt(m)-8,expected=h.getInt(m-4);
            long key=h.getLong(m-20),end=h.getLong(m-12);
            if(h.getInt(m+4)!=type("mdat")||h.getInt(20)!=count+1||length<=0||length>LIMIT+1048576||pos+m+8+length>size)break;
            // Only a validated v245 marker permits a mutable duration.
            // Use the original value for CRC, then reconstruct from verified
            // track clocks. Older files keep their exact original CRC rules.
            boolean video=m>=132 && h.getInt(28)==type("traf") &&
                h.getInt(36)==type("tfhd") && h.getInt(44)==1 &&
                h.getInt(52)==type("tfdt") && h.getInt(72)==type("trun");
            boolean mutable=video && m>=148 && h.getInt(m-44)==44 &&
                h.getInt(m-40)==type("free") && h.getInt(m-36)==HOLD;
            long base=video?h.getLong(60):0,last=base,maxPts=mutable?h.getLong(m-28):0;
            int slot=-1,original=0,observed=0;
            if(mutable){
                int n=h.getInt(80);
                if(n<1||n>MAX||88+16*n>m-44||h.getInt(68)!=20+16*n)break;
                slot=88+16*(n-1);
                for(int i=88;i<slot;i+=16)last+=h.getInt(i)&0xffffffffL;
                observed=h.getInt(slot);original=h.getInt(m-32);
                h.putInt(slot,original);
            }
            crc.reset();crc.update(h.array(),0,m-4);
            int remaining=length;
            while(remaining>0){
                int n=Math.min(remaining,h.capacity());h.clear();h.limit(n);read(input,h);
                crc.update(h.array(),0,n);remaining-=n;
                long done=pos+m+8+length-remaining;
                if(progress!=null&&done-checkpoint>=1048576){
                    progress.scanned(done,size);checkpoint=done;
                }
            }
            if((int)crc.getValue()!=expected||(count==0&&key<0))break;
            if(video)pending.resolve(output,base*idx.unit);
            if(mutable){pending.set(pos+slot,last*idx.unit,observed,original);pendingPts=maxPts;}
            idx.add(pos,key,end);count++;pos+=m+8+length;
        }
        if(progress!=null){
            // A verified trailing free box counts as scanned, never as media.
            boolean trailer=false;
            if(count>0&&size-pos==8){
                input.position(pos);h.clear();h.limit(8);read(input,h);
                trailer=h.getInt()==8&&h.getInt()==type("free");
            }
            progress.scanned(trailer?size:pos,size);
        }
        if(count>0){
            // Skip the hint on a torn media tail. The sidx length also excludes
            // a cut exactly on a prior fragment boundary.
            if(size-pos<=8)idx.restoreHold(input,h,pos);
            if(pending.pos>=0 && idx.unit==UNIT)
                idx.end=checkpointEnd(input,h,idx,token,pos,count,crc);
            pending.resolve(output,pending.stamp+(idx.end-pendingPts));
            output.truncate(pos);idx.finish(output,pos);
        }
        return count;
    }
}
