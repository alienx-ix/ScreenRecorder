package com.onemb.screenrecorder;

import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;

/** Optional post-stop compatibility transaction. Never touches live capture or the original file. */
final class IdleTail264 {
    static final long MAX_COPY=Long.MAX_VALUE-(256L<<20), GAP=1500000L;
    static final int LIMIT=16<<20;
    static int number267(MediaFormat f,String key){
        return f.containsKey(key)?f.getInteger(key):0;
    }
    static final class Color267 {
        final int standard,transfer,range;
        Color267(MediaFormat track,MediaFormat decoded)throws IOException{
            standard=merge(track,decoded,"color-standard");transfer=merge(track,decoded,"color-transfer");range=merge(track,decoded,"color-range");
        }
        static int merge(MediaFormat a,MediaFormat b,String k)throws IOException{
            int x=number267(a,k),y=number267(b,k);
            if(x<0||y<0||x!=0&&y!=0&&x!=y)throw new IOException("Ambiguous decoded color metadata");
            return y!=0?y:x;
        }
        boolean same(Color267 c){return c!=null&&standard==c.standard&&transfer==c.transfer&&range==c.range;}
        Fragments.Config iso()throws IOException{
            Fragments.Config c=new Fragments.Config();Fragments.color(c,standard,transfer,range);
            if(standard!=0&&(c.primaries==0||c.matrix==0)||transfer!=0&&c.transfer==0||range!=0&&c.range==0)
                throw new IOException("Unsupported still color metadata");
            // The PCM path is SDR 8-bit. Never manufacture a replacement HDR picture.
            if(transfer==6||transfer==7)throw new IOException("Unsupported HDR still");
            return c;
        }
    }
    static final class Picture {
        final int w,h; final byte[][] yuv; final Color267 color;
        Picture(int w,int h,Color267 color){this.w=w;this.h=h;this.color=color;yuv=new byte[][]{new byte[w*h],new byte[w*h/4],new byte[w*h/4]};}
        boolean same(Picture p){return p!=null&&w==p.w&&h==p.h&&color.same(p.color)&&Arrays.deepEquals(yuv,p.yuv);}
    }
    // Only the explicit Gallery job has this guard. No polling in live capture.
    // v0.2.111: clear skip reason for the manual Gallery copy. Recording
    // logic is unchanged; this only names why a copy was not made.
    static volatile String lastReason285="";
    private static ClipStore fail285(String reason){lastReason285=reason;return null;}
    static String reason285(Throwable failure){
        String m=failure==null?"":String.valueOf(failure.getMessage());
        if(m.contains("time limit"))return "Copy timed out after 2 minutes. Original unchanged.";
        if(m.contains("device load"))return "Phone got hot or recording started, so the copy stopped. Let it cool and try again. Original unchanged.";
        if(m.contains("HDR"))return "This video uses HDR, so a safe copy cannot be made. Original unchanged.";
        return "Could not verify a playback copy. Original unchanged.";
    }
    private static volatile Thread manualWorker;
    private static android.content.Context manualApp;
    private static long nextPoll;
    static void time(long deadline)throws IOException{
        if(Thread.currentThread()==manualWorker&&SystemClock.elapsedRealtime()>=nextPoll){
            if(RecorderService.current!=null||ReadyPlan.heat(manualApp)>=3)throw new IOException("Playback copy paused for device load");
            nextPoll=SystemClock.elapsedRealtime()+500;
        }
        if(SystemClock.elapsedRealtime()>=deadline)throw new IOException("Idle compatibility time limit");
    }
    static void planes(Image image, Picture p, boolean write)throws IOException{
        if(image==null||image.getFormat()!=ImageFormat.YUV_420_888)throw new IOException("Unsupported YUV frame");
        Rect crop=image.getCropRect();
        if(crop.width()!=p.w||crop.height()!=p.h||(crop.left&1)!=0||(crop.top&1)!=0)throw new IOException("Unsupported frame crop");
        Image.Plane[] planes=image.getPlanes();
        if(planes.length!=3)throw new IOException("Unsupported YUV planes");
        for(int i=0;i<3;i++){
            ByteBuffer buffer=planes[i].getBuffer().duplicate();
            int shift=i==0?0:1,width=p.w>>shift,height=p.h>>shift;
            int row=planes[i].getRowStride(),pixel=planes[i].getPixelStride();
            if(row<=0||pixel<=0)throw new IOException("Unsupported YUV strides");
            long base=(long)buffer.position()+(long)(crop.top>>shift)*row+(long)(crop.left>>shift)*pixel;
            long last=base+(long)(height-1)*row+(long)(width-1)*pixel;
            if(base<0||last>=buffer.limit())throw new IOException("Short YUV plane");
            byte[] data=p.yuv[i];
            for(int y=0;y<height;y++){
                int off=(int)(base+(long)y*row),at=y*width;
                if(pixel==1){buffer.position(off);if(write)buffer.put(data,at,width);else buffer.get(data,at,width);}
                else for(int x=0;x<width;x++){int pos=off+x*pixel;if(write)buffer.put(pos,data[at+x]);else data[at+x]=buffer.get(pos);}
            }
        }
    }
    static final class ReadFile implements Closeable{
        final ParcelFileDescriptor fd;final File path;
        ReadFile(ClipStore s)throws IOException{
            path=s.old;
            fd=s.uri==null?null:s.context.getContentResolver().openFileDescriptor(s.uri,"r");
            if(fd==null&&path==null)throw new IOException("No recording source");
        }
        MediaExtractor extractor()throws IOException{
            MediaExtractor e=new MediaExtractor();
            try{if(fd==null)e.setDataSource(path.getAbsolutePath());else e.setDataSource(fd.getFileDescriptor());return e;}
            catch(IOException|RuntimeException error){e.release();throw error;}
        }
        FileInputStream stream()throws IOException{return fd==null?new FileInputStream(path):new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(fd.getFileDescriptor()));}
        @Override public void close(){if(fd!=null)try{fd.close();}catch(IOException ignored){}}
    }
    static int videoTrack(MediaExtractor e)throws IOException{
        for(int i=0;i<e.getTrackCount();i++){String m=e.getTrackFormat(i).getString(MediaFormat.KEY_MIME);if("video/avc".equals(m)||"video/hevc".equals(m))return i;}
        throw new IOException("Unsupported video track");
    }
    static Picture picture(MediaExtractor e,long target,long deadline)throws IOException{
        int track=videoTrack(e);MediaFormat f=e.getTrackFormat(track);
        int w=f.getInteger(MediaFormat.KEY_WIDTH),h=f.getInteger(MediaFormat.KEY_HEIGHT);
        if(w<16||h<16||(w&1)!=0||(h&1)!=0||(long)w*h>9000000L)throw new IOException("Unsupported frame size");
        e.selectTrack(track);e.seekTo(Math.max(0,target),MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        String mime=f.getString(MediaFormat.KEY_MIME);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        if(f.containsKey("rotation-degrees"))f.setInteger("rotation-degrees",0);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,Math.max(f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)?f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE):0,Math.min(LIMIT,2*w*h+65536)));
        MediaCodec c=MediaCodec.createDecoderByType(mime);boolean started=false,inputEnd=false;
        try{
            c.configure(f,null,null,0);c.start();started=true;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(true){
                time(deadline);
                if(!inputEnd){int index=c.dequeueInputBuffer(1000);
                    if(index>=0){
                        ByteBuffer b=c.getInputBuffer(index);if(b==null)throw new IOException("Decoder buffer unavailable");b.clear();
                        long pts=e.getSampleTime();
                        int n=pts<0?-1:e.readSampleData(b,0);
                        if(n<0){c.queueInputBuffer(index,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}
                        else{c.queueInputBuffer(index,0,n,pts,0);e.advance();}
                    }
                }
                int i=c.dequeueOutputBuffer(info,1000);
                if(i<0)continue;
                try{
                    if(info.size>0&&Math.abs(info.presentationTimeUs-target)<=10){
                        Picture p=new Picture(w,h,new Color267(f,c.getOutputFormat(i)));
                        try(Image img=c.getOutputImage(i)){planes(img,p,false);}
                        return p;
                    }
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)throw new IOException("Exact final picture unavailable");
                }finally{c.releaseOutputBuffer(i,false);}
            }
        }finally{if(started)try{c.stop();}catch(RuntimeException ignored){}c.release();}
    }
    static byte[] config(MediaFormat f,boolean hevc)throws IOException{
        return Fragments.config(hevc,MovieSink.bytes(f,0),MovieSink.bytes(f,1),MovieSink.bytes(f,2));
    }
    static byte[] headers(byte[] c,boolean hevc)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        int p=hevc?23:6,groups=hevc?c[22]&255:2;
        for(int g=0;g<groups;g++){
            int n;
            if(hevc){if(p>c.length-3)throw new IOException("Short HEVC configuration");p++;n=(c[p]&255)<<8|c[p+1]&255;p+=2;}
            else if(g==0)n=c[5]&31;else{if(p>=c.length)throw new IOException("Short AVC configuration");n=c[p++]&255;}
            for(int i=0;i<n;i++){if(p>c.length-2)throw new IOException("Short configuration");int len=(c[p]&255)<<8|c[p+1]&255;p+=2;
                if(len<=0||p>c.length-len)throw new IOException("Invalid configuration");out.writeInt(len);out.write(c,p,len);p+=len;}
        }
        return bytes.toByteArray();
    }
    // Normalize length-prefixed or Annex B NALs; require actual closed IDR, not flags.
    static byte[] idr(byte[] a,boolean hevc)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        int p=0;while(p+4<=a.length){int n=Fragments.get(a,p);if(n<=0||n>a.length-p-4)break;p+=4+n;}
        boolean annex=p!=a.length,found=false;p=0;
        while(p<a.length){
            int s,end;if(annex){
                if(p+3>a.length||a[p]!=0||a[p+1]!=0)throw new IOException("Unknown NAL framing");
                if(a[p+2]==1)s=p+3;
                else if(p+4<=a.length&&a[p+2]==0&&a[p+3]==1)s=p+4;
                else throw new IOException("Unknown NAL framing");
                end=Fragments.start(a,s,a.length);
            }else{s=p+4;end=s+Fragments.get(a,p);}
            if(s>=end||end>a.length)throw new IOException("Empty NAL");
            int n=hevc?(a[s]>>>1)&63:a[s]&31;
            if((a[s]&128)!=0)throw new IOException("Invalid NAL");
            if(hevc?n<32:n>=1&&n<=5){
                if(hevc?n!=19&&n!=20:n!=5)throw new IOException("Dependent still");
                found=true;
            }
            if(hevc&&(n==19||n==20)){
                byte[] safe=AnchorNal268.hevcIdr(a,s,end);out.writeInt(safe.length);out.write(safe);
            }else{out.writeInt(end-s);out.write(a,s,end-s);}
            p=end;
        }
        if(!found)throw new IOException("No independent still");
        return bytes.toByteArray();
    }
    static byte[] encode(Picture p,MediaFormat source,long deadline)throws IOException{
        String mime=source.getString(MediaFormat.KEY_MIME);boolean hevc="video/hevc".equals(mime);
        MediaFormat f=MediaFormat.createVideoFormat(mime,p.w,p.h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        f.setInteger(MediaFormat.KEY_FRAME_RATE,30);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,0);
        for(String key:new String[]{"color-standard","color-range","color-transfer"})if(source.containsKey(key))f.setInteger(key,source.getInteger(key));
        MediaCodec c=MediaCodec.createEncoderByType(mime);boolean started=false;
        try{
            MediaCodecInfo.CodecCapabilities caps=c.getCodecInfo().getCapabilitiesForType(mime);
            android.util.Range<Integer> b=caps.getVideoCapabilities().getBitrateRange();
            f.setInteger(MediaFormat.KEY_BIT_RATE,b.clamp((int)Math.min(100000000L,(long)p.w*p.h*24)));
            MediaCodecInfo.EncoderCapabilities ec=caps.getEncoderCapabilities();
            if(ec.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CQ)){
                f.setInteger(MediaFormat.KEY_BITRATE_MODE,MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CQ);
                if(Build.VERSION.SDK_INT>=28)f.setInteger("quality",ec.getQualityRange().getUpper());
            }
            c.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);c.start();started=true;
            boolean sent=false;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();MediaFormat actual=null;
            while(true){
                time(deadline);
                if(!sent){int i=c.dequeueInputBuffer(1000);
                    if(i>=0){ByteBuffer buffer=c.getInputBuffer(i);if(buffer==null)throw new IOException("Encoder input unavailable");
                        int size=buffer.capacity();try(Image image=c.getInputImage(i)){planes(image,p,true);}
                        c.queueInputBuffer(i,0,size,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);sent=true;}
                }
                int i=c.dequeueOutputBuffer(info,1000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){actual=c.getOutputFormat();continue;}
                if(i<0)continue;
                try{
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                        if(info.size>LIMIT||actual==null)throw new IOException("Unsupported still format");
                        for(String key:new String[]{"color-standard","color-range","color-transfer"})
                            if(source.containsKey(key)&&(!actual.containsKey(key)||source.getInteger(key)!=actual.getInteger(key)))throw new IOException("Still color metadata changed");
                        ByteBuffer o=c.getOutputBuffer(i);if(o==null)throw new IOException("Still buffer unavailable");o.position(info.offset);o.limit(info.offset+info.size);
                        byte[] sample=new byte[info.size];o.get(sample);byte[] n=idr(sample,hevc),prefix=headers(config(actual,hevc),hevc);
                        if((long)n.length+prefix.length>LIMIT)throw new IOException("Oversized still");
                        byte[] result=Arrays.copyOf(prefix,prefix.length+n.length);System.arraycopy(n,0,result,prefix.length,n.length);return result;
                    }
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)throw new IOException("No independent still");
                }finally{c.releaseOutputBuffer(i,false);}
            }
        }finally{if(started)try{c.stop();}catch(RuntimeException ignored){}c.release();}
    }
    static void copy(FileChannel in,FileChannel out,long deadline)throws IOException{
        long size=in.size();if(size<=0||size>MAX_COPY)throw new IOException("Compatibility copy limit");
        in.position(0);out.position(0);ByteBuffer buffer=ByteBuffer.allocateDirect(256<<10);
        while(in.position()<size){
            time(deadline);buffer.clear();buffer.limit((int)Math.min(buffer.capacity(),size-in.position()));
            if(in.read(buffer)<=0)throw new IOException("Recording read failed");buffer.flip();Fragments.write(out,buffer);
        }
        out.truncate(size);
    }
    // Recovery OFF stays a flat MP4. Remux only into a new destination and
    // compare each original compressed sample on a second read before publication.
    private static int rotation(MediaFormat f){
        return f.containsKey("rotation-degrees")?f.getInteger("rotation-degrees"):0;
    }
    private static void compareTrack267(MediaFormat a,MediaFormat b,boolean video,long end)throws IOException{
        if(!a.getString("mime").equals(b.getString("mime")))throw new IOException("Track codec changed");
        String[] keys=video?new String[]{"width","height","rotation-degrees","color-standard","color-transfer","color-range","profile","level","crop-left","crop-right","crop-top","crop-bottom","sar-width","sar-height"}:
            new String[]{"sample-rate","channel-count","aac-profile","channel-mask","encoder-delay","encoder-padding"};
        for(String k:keys)if(a.containsKey(k)!=b.containsKey(k)||number267(a,k)!=number267(b,k))throw new IOException("Track metadata changed: "+k);
        for(String k:new String[]{"csd-0","csd-1","csd-2","hdr-static-info","hdr10-plus-info"}){
            ByteBuffer x=a.containsKey(k)?a.getByteBuffer(k):null,y=b.containsKey(k)?b.getByteBuffer(k):null;
            if(!Objects.equals(x,y))throw new IOException("Track configuration changed: "+k);
        }
        long old=a.getLong(MediaFormat.KEY_DURATION),now=b.getLong(MediaFormat.KEY_DURATION);
        if(video?Math.abs(now-end)>50000L||Math.abs(old-end)>50000L:Math.abs(now-old)>50L)
            throw new IOException("Track duration changed");
    }
    private static int sampleFlags267(MediaExtractor e)throws IOException{
        int f=e.getSampleFlags();
        if((f&~MediaExtractor.SAMPLE_FLAG_SYNC)!=0)throw new IOException("Unsupported sample flags");
        return f;
    }
    private static void flat(ReadFile source,ClipStore candidate,byte[] packet,long at,long end,long deadline)throws IOException{
        MediaExtractor e=source.extractor();
        MediaMuxer out=null;
        try{
            int video=videoTrack(e),count=e.getTrackCount();
            if(count<1||count>2)throw new IOException("Unsupported tracks");
            out=candidate.open();
            int[] ids=new int[count];
            for(int t=0;t<count;t++){
                MediaFormat f=e.getTrackFormat(t);
                if(t==video)out.setOrientationHint(rotation(f));
                ids[t]=out.addTrack(f);e.selectTrack(t);
            }
            out.start();
            ByteBuffer b=ByteBuffer.allocateDirect(Math.max(4<<20,packet.length));
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(e.getSampleTrackIndex()>=0){
                time(deadline);
                int t=e.getSampleTrackIndex();long pts=e.getSampleTime();
                b.clear();int n=e.readSampleData(b,0);
                if(n<=0||n>b.capacity()||pts<0||t==video&&pts>=at)throw new IOException("Unusable sample");
                info.set(0,n,pts,(sampleFlags267(e)&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);
                b.position(0);b.limit(n);out.writeSampleData(ids[t],b,info);
                if(!e.advance())break;
            }
            // MediaMuxer takes Annex B on Android. Do not alter source packets.
            b.clear();b.put(packet);b.flip();
            while(b.hasRemaining()){
                int prefix=b.position(),size=b.getInt();
                if(size<=0||size>b.remaining())throw new IOException("Invalid IDR");
                b.putInt(prefix,1);b.position(b.position()+size);
            }
            b.rewind();info.set(0,packet.length,at,MediaCodec.BUFFER_FLAG_KEY_FRAME);
            out.writeSampleData(ids[video],b,info);
            info.set(0,0,end,MediaCodec.BUFFER_FLAG_END_OF_STREAM);out.writeSampleData(ids[video],b,info);
            out.stop();
        }finally{e.release();if(out!=null)out.release();}
    }
    private static void compareFlat(ReadFile source,ReadFile result,long at,long end,long expected,long deadline)throws IOException{
        ByteBuffer a=ByteBuffer.allocateDirect(4<<20),b=ByteBuffer.allocateDirect(4<<20);
        for(int t=0;t<2;t++){
            MediaExtractor x=source.extractor(),y=null;
            try{
                y=result.extractor();
                if(x.getTrackCount()!=y.getTrackCount())throw new IOException("Track count changed");
                if(t>=x.getTrackCount())break;
                boolean video=t==videoTrack(x);
                MediaFormat old=x.getTrackFormat(t),now=y.getTrackFormat(t);
                compareTrack267(old,now,video,end);
                x.selectTrack(t);y.selectTrack(t);long seen=0;
                while(x.getSampleTime()>=0){
                    time(deadline);a.clear();b.clear();
                    int n=x.readSampleData(a,0);
                    if(n<=0||n>a.capacity()||y.getSampleTime()<0||Math.abs(x.getSampleTime()-y.getSampleTime())>12||sampleFlags267(x)!=sampleFlags267(y)||
                        n!=y.readSampleData(b,0))throw new IOException("Sample timing or size changed");
                    a.position(0);b.position(0);a.limit(n);b.limit(n);
                    if(!a.equals(b))throw new IOException("Sample bytes changed");
                    seen++;x.advance();y.advance();
                }
                if(video){
                    if(seen!=expected||Math.abs(y.getSampleTime()-at)>12||
                       (sampleFlags267(y)&MediaExtractor.SAMPLE_FLAG_SYNC)==0)throw new IOException("Missing seek picture");
                    y.advance();
                }
                if(y.getSampleTime()>=0)throw new IOException("Unexpected samples");
            }finally{x.release();if(y!=null)y.release();}
        }
    }
    private static void tagFlat267(ClipStore s,boolean hevc)throws IOException{
        if(s.fd!=null){
            try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(s.fd.getFileDescriptor()));
                FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(s.fd.getFileDescriptor()))){
                FlatTag267.patch(in.getChannel(),out.getChannel(),hevc);
            }
        }else try(RandomAccessFile io=new RandomAccessFile(s.old,"rw")){
            FlatTag267.patch(io.getChannel(),io.getChannel(),hevc);
        }
    }
    private static void verifyFragments270(ClipStore candidate,Fragments original,long deadline)throws IOException{
        int expected=original.sequence+1,count;
        if(candidate.fd!=null){
            try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(candidate.fd.getFileDescriptor()));
                FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(candidate.fd.getFileDescriptor()))){
                count=Fragments.repair(in.getChannel(),out.getChannel(),original.session,(done,total)->time(deadline));
            }
        }else try(RandomAccessFile io=new RandomAccessFile(candidate.old,"rw")){
            count=Fragments.repair(io.getChannel(),io.getChannel(),original.session,(done,total)->time(deadline));
        }
        if(count!=expected)throw new IOException("Candidate fragment verification changed");
        // Even a successful repair must be byte-idempotent; the commit later
        // compares the whole-file SHA to the seal taken before this check.
    }
    static ClipStore publish(ClipStore original,MovieSink mux,long last,long end,long samples)throws IOException{
        return attempt(original,mux,last,end,samples,false);
    }
    static ClipStore publish266(ClipStore original,MovieSink mux,long last,long end,long samples)throws IOException{
        return attempt(original,mux,last,end,samples,true);
    }
    private static ClipStore attempt(ClipStore original,MovieSink mux,long last,long end,long samples,boolean lossless)throws IOException{
        return attempt285(original,mux,last,end,samples,lossless,SystemClock.elapsedRealtime()+6500);
    }
    // A published URI is read-only here. Never pass it to the replacement journal.
    static String seekCopy285(android.content.Context app,ClipStore.Clip clip)throws IOException{
        if(Build.VERSION.SDK_INT<29||clip.uri==null)throw new IOException("Unavailable source");
        if(ReadyPlan.heat(app)>=3)return "Let the phone cool before making a playback copy.";
        if(clip.bytes>0&&(clip.bytes>MAX_COPY||!Recovery.space(app,clip.bytes+LIMIT)))
            return "Free up space for another copy and try again.";
        lastReason285="";
        long deadline=SystemClock.elapsedRealtime()+120000;
        ClipStore source=new ClipStore(app);source.uri=clip.uri;
        manualApp=app;nextPoll=0;manualWorker=Thread.currentThread();
        try{
            long last=-1,count=0,end;
            try(ReadFile file=new ReadFile(source)){
                MediaExtractor e=file.extractor();
                try{
                    int track=videoTrack(e);
                    end=e.getTrackFormat(track).getLong(MediaFormat.KEY_DURATION);
                    e.selectTrack(track);
                    while(e.getSampleTime()>=0){
                        time(deadline);last=Math.max(last,e.getSampleTime());count++;
                        if(!e.advance())break;
                    }
                }finally{e.release();}
            }
            if(last<0||end<=0)throw new IOException("Missing timing");
            if(end-last<GAP)return "No long still ending found. No copy created.";
            ClipStore copy=attempt285(source,null,last,end,count,true,deadline);
            if(copy==null)return lastReason285.isEmpty()?"Could not verify this copy. Original unchanged.":lastReason285;
            return "Playback copy saved in All. Original unchanged.";
        }finally{manualWorker=null;manualApp=null;}
    }
    private static ClipStore attempt285(ClipStore original,MovieSink mux,long last,long end,long samples,boolean lossless,long deadline)throws IOException{
        boolean separate=mux==null;
        Fragments movie=separate?null:mux.movie;
        if(original.temporary)return fail285("This recording is still being saved. Try again in a moment. Original unchanged.");
        if(end-last<GAP)return fail285("No long still ending found. No copy created. Original unchanged.");
        if(ReadyPlan.heat(original.context)>=3)return fail285("Let the phone cool before making a playback copy. Original unchanged.");
        if(movie==null){if(!lossless||(!separate&&mux.standard==null))return fail285("This video format cannot be copied safely. Original unchanged.");}
        else if(movie.finalHold264<0||Math.abs(movie.index.end-end)>50000L)return fail285("The still ending could not be verified. Original unchanged.");
        try{android.app.ActivityManager.MemoryInfo memory=new android.app.ActivityManager.MemoryInfo();original.context.getSystemService(android.app.ActivityManager.class).getMemoryInfo(memory);if(memory.lowMemory)return fail285("Phone memory is low. Close other apps and try again. Original unchanged.");}catch(RuntimeException unavailable){return fail285("Phone memory could not be checked. Try again. Original unchanged.");}
        if(movie!=null)end=movie.index.end;long anchor=end-1000;
        long lastPts=movie==null?last:Fragments.ticks(last,Fragments.UNIT)*Fragments.UNIT;
        ClipStore candidate=null;boolean published=false;
        try(ReadFile file=new ReadFile(original)){
            long size;try(FileInputStream in=file.stream()){size=in.getChannel().size();}
            if(size<=0)return fail285("This video file could not be read. Original unchanged.");
            if(size>MAX_COPY)return fail285("This video is too large to copy safely. Original unchanged.");
            if(!Recovery.space(original.context,size+LIMIT))return fail285("Free up space for another copy and try again. Original unchanged.");
            MediaExtractor e=file.extractor();MediaFormat format;byte[] packet=null;Picture finalPicture;
            boolean inBand=false;
            try{
                int track=videoTrack(e);format=e.getTrackFormat(track);boolean hevc="video/hevc".equals(format.getString(MediaFormat.KEY_MIME));
                e.selectTrack(track);e.seekTo(lastPts,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                ByteBuffer b=ByteBuffer.allocateDirect(LIMIT);
                while(e.getSampleTime()>=0){
                    time(deadline);long pts=e.getSampleTime();
                    if(Math.abs(pts-lastPts)<=10){
                        b.clear();int n=e.readSampleData(b,0);if(n<=0||n>LIMIT)break;
                        byte[] raw=new byte[n];b.position(0);b.get(raw,0,n);
                        try{
                            if(hevc||Fragments.configReorderDepth(false,config(format,false))==0)packet=idr(raw,hevc);
                        }catch(IOException dependent){packet=null;}
                        break;
                    }
                    if(!e.advance())break;
                }
            }finally{e.release();}
            MediaExtractor decoder=file.extractor();try{finalPicture=picture(decoder,lastPts,deadline);}finally{decoder.release();}
            if(packet==null){
                if(lossless){
                    if(format.containsKey("hdr-static-info")||format.containsKey("hdr10-plus-info"))throw new IOException("Unsupported HDR still metadata");
                    Fragments.Config color=finalPicture.color.iso();
                    packet=Still266.encode(finalPicture.w,finalPicture.h,finalPicture.yuv,
                        "video/hevc".equals(format.getString(MediaFormat.KEY_MIME)),color.range,color.primaries,color.transfer,color.matrix,
                        ColorSps268.read(config(format,"video/hevc".equals(format.getString(MediaFormat.KEY_MIME))),"video/hevc".equals(format.getString(MediaFormat.KEY_MIME))));
                }else {
                    if("video/avc".equals(format.getString(MediaFormat.KEY_MIME))&&Fragments.configReorderDepth(false,config(format,false))!=0)
                        throw new IOException("Unproven legacy AVC B-frame still");
                    packet=encode(finalPicture,format,deadline);
                }
                inBand=true;
            }
            time(deadline);
            if(ReadyPlan.heat(original.context)>=3)return fail285("Phone got hot, so the copy stopped. Let it cool and try again. Original unchanged.");
            // Pending originals remain recoverable if Android kills the process
            // during the optional copy. Never touch an unjournaled standard file.
            candidate=new ClipStore(original.context);candidate.candidate266=true;
            if(movie==null){
                flat(file,candidate,packet,anchor,end,deadline);
                if(inBand)tagFlat267(candidate,"video/hevc".equals(format.getString("mime")));
            }
            else {
            candidate.begin();
            try(FileInputStream in=file.stream()){
                if(candidate.fd!=null){
                    try(FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(candidate.fd.getFileDescriptor()));
                        FileInputStream back=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(candidate.fd.getFileDescriptor()))){
                        copy(in.getChannel(),out.getChannel(),deadline);
                        Fragments.appendAnchor264(back.getChannel(),out.getChannel(),movie,packet,anchor,end,inBand,(done,total)->time(deadline));
                    }
                }else try(RandomAccessFile out=new RandomAccessFile(candidate.old,"rw")){
                    copy(in.getChannel(),out.getChannel(),deadline);
                    Fragments.appendAnchor264(out.getChannel(),out.getChannel(),movie,packet,anchor,end,inBand,(done,total)->time(deadline));
                }
            }
            }
            time(deadline);
            FileSeal269 verified=candidate.prepareSeal270(deadline-SystemClock.elapsedRealtime());
            if(movie!=null)verifyFragments270(candidate,movie,deadline);
            try(ReadFile trial=new ReadFile(candidate)){
                if(movie==null)compareFlat(file,trial,anchor,end,samples,deadline);
                MediaExtractor check=trial.extractor();try{
                    Picture decoded=picture(check,movie==null?anchor:Fragments.ticks(anchor,Fragments.UNIT)*Fragments.UNIT,deadline);
                    if(!finalPicture.same(decoded))throw new IOException("Still pixels or color changed");
                }finally{check.release();}
            }
            time(deadline);
            if(separate){
                if(ReadyPlan.heat(original.context)>=3)return fail285("Phone got hot, so the copy stopped. Let it cool and try again. Original unchanged.");
                if(RecorderService.current!=null)return fail285("Recording started, so the copy stopped. Try again after recording. Original unchanged.");
                if(!verified.same(candidate.prepareSeal270(deadline-SystemClock.elapsedRealtime())))return fail285("The copy changed while checking, so it was not saved. Original unchanged.");
                time(deadline);
                candidate.publish();published=true;return candidate;
            }
            ClipStore result=candidate.commitReplacement270(original,verified,deadline-SystemClock.elapsedRealtime());published=true;return result;
        }catch(RuntimeException|OutOfMemoryError failure){return fail285(reason285(failure));}
        finally{if(candidate!=null&&!published){
            if(original.replacementPending269){candidate.close();candidate.endSession();}
            else candidate.discard();
        }}
    }
}
