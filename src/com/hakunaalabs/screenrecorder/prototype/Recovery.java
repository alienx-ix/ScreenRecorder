package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import static android.provider.MediaStore.MediaColumns.*;

/** Journals are private to this installation. Never use a benchmark as a recording. */
final class Recovery {
    static volatile boolean busy;
    private static volatile boolean yielding;
    static boolean blocking(){return busy&&!yielding;}
    static synchronized void resumeScan(){Recovery.class.notifyAll();}
    private static synchronized void waitForRecorder()throws IOException{
        while(RecorderService.current!=null||RecorderService.savingLate()){
            try{Recovery.class.wait(2000);}catch(InterruptedException e){
                Thread.currentThread().interrupt();throw new IOException("Recovery interrupted");
            }
        }
    }
    static volatile String status="";
    static volatile int generation;
    private static final Set<File> live=Collections.synchronizedSet(new HashSet<File>());
    static final long RESERVE=128L<<20;
    static boolean space(Context c,long extra){
        try{return ClipStore.mounted() && new StatFs(c.getNoBackupFilesDir().getAbsolutePath()).getAvailableBytes()>RESERVE+extra &&
                new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath()).getAvailableBytes()>RESERVE+extra;}
        catch(RuntimeException unavailable){return false;}
    }
    private static void format(DataOutputStream out,MediaFormat f)throws IOException{
        out.writeUTF(f.getString(MediaFormat.KEY_MIME));
        for(String key:new String[]{"width","height","sample-rate","channel-count","frame-rate","bitrate","profile","level","color-standard","color-range","color-transfer"}){
            int v=0;try{if(f.containsKey(key))v=f.getInteger(key);}catch(RuntimeException ignored){}
            if(v>0){out.writeUTF(key);out.writeInt(v);}
        }
        out.writeUTF("");
        for(int i=0;i<3;i++){
            ByteBuffer b=f.getByteBuffer("csd-"+i);
            if(b==null){out.writeInt(0);continue;}
            b=b.duplicate();
            if(b.remaining()>1048576)throw new IOException("Codec metadata too large");
            byte[] a=new byte[b.remaining()];b.get(a);out.writeInt(a.length);out.write(a);
        }
    }
    private static MediaFormat format(DataInputStream in)throws IOException{
        MediaFormat f=new MediaFormat();f.setString(MediaFormat.KEY_MIME,in.readUTF());
        for(String k=in.readUTF();!k.isEmpty();k=in.readUTF())f.setInteger(k,in.readInt());
        for(int i=0;i<3;i++){
            int n=in.readInt();if(n<0||n>1048576)throw new IOException("Invalid codec metadata");
            if(n>0){byte[] a=new byte[n];in.readFully(a);f.setByteBuffer("csd-"+i,ByteBuffer.wrap(a));}
        }
        return f;
    }
    static final class Session {
        final File path;
        ReplayLog log;
        Session(ClipStore store,MediaFormat video,MediaFormat audio,int angle)throws IOException{
            path=File.createTempFile("capture-", ".rec",store.context.getNoBackupFilesDir());
            live.add(path);
            try{
                log=new ReplayLog(path);
                DataOutputStream out=log.out;
                out.writeInt(ReplayLog.MAGIC);out.writeUTF(store.name);
                out.writeUTF(store.uri==null?"":store.uri.toString());
                out.writeInt(angle);format(out,video);out.writeBoolean(audio!=null);
                if(audio!=null)format(out,audio);
                out.flush();
            }catch(IOException|RuntimeException e){finish(true);throw e;}
        }
        void finish(boolean published){
            if(log!=null)try{log.close();}catch(IOException ignored){}
            if(published)path.delete();
            live.remove(path);
        }
    }
    static synchronized void scan(Context c){
        if(busy||RecorderService.current!=null||RecorderService.savingLate())return;
        yielding=false;busy=true;status="Checking interrupted clips…";generation++;
        new Thread(()->{
            int count=0,waiting=0,damaged=0;
            try{
                ClipStore.retryPublish(c);
                // The repair list is a preference snapshot. Offer a new recording
                // only after it is captured, on separately owned MediaStore URIs.
                int[] repaired=MovieSink.recover(c,new Fragments.Progress(){
                    long last;
                    int file;
                    public void scanned(long bytes,long total)throws IOException{
                        if(bytes==0){file++;last=0;}
                        long now=SystemClock.elapsedRealtime();
                        if(bytes==0||now-last>=350||bytes==total){
                            last=now;
                            status="Recovering clip "+file+" · "+(int)(bytes*100.0/Math.max(1,total))+"%";
                            if(Build.VERSION.SDK_INT>=29)yielding=true;
                            generation++;
                        }
                        waitForRecorder();
                    }
                });
                count+=repaired[0];waiting+=repaired[1];if(repaired.length>2)damaged+=repaired[2];
                // Retire only exact app-owned empty pending destinations or
                // journals whose rows are already missing/published.
                waiting+=ClipStore.reconcilePending(c);
                File[] files=c.getNoBackupFilesDir().listFiles((dir,n)->n.startsWith("capture-")&&n.endsWith(".rec"));
                if(files!=null&&files.length>0){
                    yielding=false;
                    waitForRecorder();
                    status="Checking interrupted recordings…";generation++;

                    for(File f:files){
                        if(live.contains(f)||!f.exists())continue;
                        try{if(restore(c,f))count++;}
                        catch(Exception e){waiting++;android.util.Log.w("Studio","Recovery deferred",e);}
                    }
                }
            }catch(IOException|RuntimeException e){waiting++;}
            finally{
                status=(count>0?count+" recovered in Movies. ":"")+(waiting>0?waiting+" pending. Files were retained. ":"")+
                    (damaged>0?damaged+" with damaged metadata or an unsupported duration. Not marked as recovered. ":"")+
                    (waiting>damaged?"Check free space and reopen to retry.":"");
                busy=false;yielding=false;generation++;
            }
        },"Clip recovery").start();
    }
    // Reuse only our own pending MediaStore row. A published original wins.
    static boolean restore(Context c,File f)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f),65536))){
            if(in.readInt()!=ReplayLog.MAGIC)throw new IOException("Unknown recovery format");
            String name=in.readUTF(),uri=in.readUTF();int angle=in.readInt();
            MediaFormat video=format(in),audio=in.readBoolean()?format(in):null;
            ClipStore out=new ClipStore(c);
            if(Build.VERSION.SDK_INT>=29&&!uri.isEmpty()){
                if(!ClipStore.validAddress(uri))throw new IOException("Invalid recovery reference");
                Uri original=Uri.parse(uri);
                int state=ClipStore.rowState(c,original,name);
                if(state==ClipStore.OWN_PUBLISHED){f.delete();return false;}
                if(state==ClipStore.OWN_PENDING){
                    if(ClipStore.hasPublication(c,name,original))throw new IOException("Publication pending");
                    out.uri=original;out.name=name;
                }else if(state!=ClipStore.MISSING)throw new IOException("Cannot verify recovery row");
            }
            if(!space(c,out.uri==null?f.length():0))throw new IOException("Free space needed");
            MediaMuxer mux=null;boolean good=false;
            try{
                if(out.uri==null)mux=out.open();
                else{
                    out.fd=c.getContentResolver().openFileDescriptor(out.uri,"rwt");
                    if(out.fd==null)throw new IOException("Storage unavailable");
                    mux=new MediaMuxer(out.fd.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                }
                final MediaMuxer target=mux;
                final int v=mux.addTrack(video),a=audio==null?-1:mux.addTrack(audio);
                if(angle!=0)mux.setOrientationHint(angle);
                mux.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                long frames=ReplayLog.replay(in,(sound,flags,time,buffer)->{
                    info.set(0,buffer.remaining(),time,flags);
                    target.writeSampleData(sound?a:v,buffer,info);
                });
                if(frames==0){f.delete();return false;}
                mux.stop();good=true;
            }finally{
                if(mux!=null)try{mux.release();}catch(RuntimeException ignored){}
                if(!good){if(name.equals(out.name))out.close();else out.discard();}
            }
            try{out.publish();f.delete();return true;}finally{out.endSession();}
        }
    }
}
