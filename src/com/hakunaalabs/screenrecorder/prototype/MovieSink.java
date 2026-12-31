package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import static android.provider.MediaStore.MediaColumns.*;

/** The only persisted side data for new recordings is a small destination marker. */
final class MovieSink {
    static final String PREFIX="fragment229.";
    static final Set<String> active=Collections.synchronizedSet(new HashSet<String>());
    final ClipStore store;
    static final String PREF="crashRecovery230";
    static boolean enabled(Context context){return Profiles.prefs(context).getBoolean(PREF,true);}
    final MediaMuxer standard;
    final int fps;
    final long token;
    final String key;
    MediaFormat video,audio;
    int rotation;
    FileOutputStream stream;
    Fragments movie;
    long end,reorderHintUs;
    private Thread sync;
    private volatile boolean closing;
    private volatile int dirty;
    private int notified;
    private void changed(){
        if(notified!=movie.sequence){notified=movie.sequence;dirty++;}
    }
    void checkpoint(long activeUs)throws IOException{
        if(movie!=null&&!store.temporary&&movie.checkpoint(activeUs))dirty++;
    }
    // Only request durability for new data. A duplicate descriptor keeps an
    // in-flight sync independent of the writer's channel lifecycle.
    private void syncLater(){
        if(store.temporary)return;
        try{
            final ParcelFileDescriptor descriptor=ParcelFileDescriptor.dup(stream.getFD());
            sync=new Thread(()->{
                try(ParcelFileDescriptor dup=descriptor){
                    int done=0;
                    while(!closing){
                        Thread.sleep(done==0?750:4000);
                        int newest=dirty;
                        if(!closing&&newest!=done){dup.getFileDescriptor().sync();done=newest;}
                    }
                }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
                catch(IOException failed){android.util.Log.w("Studio","Periodic sync unavailable",failed);}
            },"Recording storage sync");
            try{sync.start();}catch(RuntimeException failure){descriptor.close();sync=null;}
        }catch(IOException failure){android.util.Log.w("Studio","Periodic sync unavailable",failure);}
    }
    boolean registered;
    MovieSink(ClipStore store,int rate)throws IOException{
        this.store=store;fps=rate;
        // Read once, before opening the destination. Never switch a live file.
        if(enabled(store.context)){
            standard=null;token=UUID.randomUUID().getLeastSignificantBits();key=PREFIX+token;
            store.begin();
        }else{
            token=0;key=null;standard=store.open();
        }
    }
    int addTrack(MediaFormat f){if(standard!=null)return standard.addTrack(f);if(video==null){video=f;return 0;}audio=f;return 1;}
    void setOrientationHint(int degrees){if(standard!=null)standard.setOrientationHint(degrees);else rotation=degrees;}
    static byte[] bytes(MediaFormat f,int i){
        ByteBuffer data=f.getByteBuffer("csd-"+i);
        if(data==null)return null;
        ByteBuffer view=data.duplicate();byte[] a=new byte[view.remaining()];view.get(a);return a;
    }
    private static int optionalFormatInt(MediaFormat f,String key){
        try{return f.containsKey(key)?f.getInteger(key):0;}catch(RuntimeException malformed){return 0;}
    }
    void start()throws IOException{
        if(standard!=null){standard.start();return;}
        Fragments.Config c=new Fragments.Config();c.fps=Math.max(1,fps);c.angle=rotation;
        c.w=video.getInteger("width");c.h=video.getInteger("height");
        if(video.containsKey("crop-left")&&video.containsKey("crop-right"))c.w=video.getInteger("crop-right")-video.getInteger("crop-left")+1;
        if(video.containsKey("crop-top")&&video.containsKey("crop-bottom"))c.h=video.getInteger("crop-bottom")-video.getInteger("crop-top")+1;
        c.hevc="video/hevc".equals(video.getString("mime"));
        Fragments.color(c,optionalFormatInt(video,"color-standard"),optionalFormatInt(video,"color-transfer"),
            optionalFormatInt(video,"color-range"));
        int maxB=optionalFormatInt(video,"max-bframes");
        c.reorderHintUs=Math.min(500000,Math.max(reorderHintUs,
            maxB>0&&maxB<=32?maxB*1000000L/Math.max(1,fps):0L));
        c.video=Fragments.config(c.hevc,bytes(video,0),bytes(video,1),bytes(video,2));
        if(audio!=null){
            c.audio=bytes(audio,0);
            if(c.audio==null||c.audio.length==0)c.audio=new byte[]{0x11,(byte)0x90};
            if(c.audio.length>104)throw new IOException("Unsupported AAC configuration");
        }
        stream=store.fd==null?new FileOutputStream(store.old):
            new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(store.fd.getFileDescriptor()));
        if(!store.temporary){
            active.add(key);registered=true;
            if(!Profiles.prefs(store.context).edit().putString(key,store.name+"|"+(store.uri==null?"":store.uri.toString())).commit())
                throw new IOException("Could not register recording recovery");
        }
        movie=new Fragments(stream.getChannel(),c,token);syncLater();
    }
    void writeSampleData(int track,ByteBuffer data,MediaCodec.BufferInfo info)throws IOException{
        if(standard!=null){standard.writeSampleData(track,data,info);return;}
        if(info.size==0){end=info.presentationTimeUs;return;}
        movie.sample(track==1,(info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0,info.presentationTimeUs,data,SystemClock.elapsedRealtime());
        changed();
    }
    void idle(long now)throws IOException{if(movie!=null){movie.idle(now);changed();}}
    void stop()throws IOException{stop(end);}
    void stop(long confirmedBoundary)throws IOException{
        if(standard!=null)standard.stop();
        else movie.finish(Math.max(end,confirmedBoundary),confirmedBoundary>0);
    }
    long finalizedUs(){return movie==null?0:movie.index.end;}
    void release(){if(standard!=null){standard.release();return;}closing=true;if(sync!=null)sync.interrupt();if(stream!=null)try{stream.close();}catch(IOException ignored){}}
    boolean keep(){return !store.temporary&&movie!=null&&movie.sequence>0;}
    void completed(boolean clear){
        store.endSession();
        if(!registered)return;
        if(clear)Profiles.prefs(store.context).edit().remove(key).apply();
        active.remove(key);
    }
    static int[] recover(Context c){return recover(c,null);}
    static int[] recover(Context c,Fragments.Progress progress){
        int recovered=0,pending=0,damaged=0;
        SharedPreferences prefs=Profiles.prefs(c);
        for(Map.Entry<String,?> e:prefs.getAll().entrySet()){
            String k=e.getKey();
            if(!k.startsWith(PREFIX)||active.contains(k))continue;
            try{
                long token=Long.parseLong(k.substring(PREFIX.length()));
                String value=(String)e.getValue();int split=value.indexOf('|');
                if(repair(c,token,value.substring(0,split),value.substring(split+1),progress))recovered++;
                prefs.edit().remove(k).apply();
            }catch(Exception failure){
                pending++;
                if(failure instanceof Fragments.InitializationException||failure instanceof Fragments.HoldLimitException)damaged++;
                android.util.Log.w("Studio","Fragment repair deferred",failure);
            }
        }
        return new int[]{recovered,pending,damaged};
    }
    static boolean repair(Context c,long token,String name,String address,Fragments.Progress progress)throws IOException{
        if(!ClipStore.mounted())throw new IOException("Storage unavailable");
        if(!name.matches("Studio_[0-9]{8}_[0-9]{6}_[0-9]{3}[.]mp4"))throw new IOException("Invalid clip name");
        ClipStore store=new ClipStore(c);store.name=name;
        int count;
        if(!address.isEmpty()&&Build.VERSION.SDK_INT>=29){
            if(!ClipStore.validAddress(address))throw new IOException("Invalid clip reference");
            store.uri=Uri.parse(address);
            int state=ClipStore.rowState(c,store.uri,name);
            if(state==ClipStore.MISSING||state==ClipStore.OWN_PUBLISHED)return false;
            if(state!=ClipStore.OWN_PENDING)throw new IOException("Cannot verify recording ownership and path");
            // A finalized file awaiting publication must not be rewritten.
            if(ClipStore.hasPublication(c,name,store.uri))throw new IOException("Publication pending");
            try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(store.uri,"rw")){
                if(fd==null)throw new IOException("Cannot open recording");
                try(FileInputStream input=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(fd.getFileDescriptor()));
                    FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(fd.getFileDescriptor()))){
                    if(input.getChannel().size()<72){
                        // Recheck the exact pending owner, name and path before removal.
                        state=ClipStore.rowState(c,store.uri,name);
                        if(state==ClipStore.MISSING||state==ClipStore.OWN_PUBLISHED)return false;
                        if(state!=ClipStore.OWN_PENDING)throw new IOException("Pending row identity changed");
                        if(c.getContentResolver().delete(store.uri,null,null)<=0)
                            throw new IOException("Pending row cleanup deferred");
                        return false;
                    }
                    count=Fragments.repair(input.getChannel(),out.getChannel(),token,progress);
                }
            }
        }else{
            if(!address.isEmpty())throw new IOException("Invalid destination");
            store.old=new File(new File(Environment.getExternalStorageDirectory(),ClipStore.FOLDER),name);
            if(!store.old.isFile()||store.old.length()<72)return false;
            try(RandomAccessFile file=new RandomAccessFile(store.old,"rw")){
                count=Fragments.repair(file.getChannel(),file.getChannel(),token,progress);
            }
        }
        if(store.uri!=null){
            int state=ClipStore.rowState(c,store.uri,name);
            if(state==ClipStore.MISSING||state==ClipStore.OWN_PUBLISHED)return false;
            if(state!=ClipStore.OWN_PENDING)throw new IOException("Pending row identity changed");
        }
        if(count==0){store.discard();return false;}
        store.publish();return true;
    }
}
