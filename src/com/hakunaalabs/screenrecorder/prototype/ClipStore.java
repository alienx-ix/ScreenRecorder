package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.system.Os;
import android.system.StructStatVfs;
import java.util.regex.Pattern;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import static android.provider.MediaStore.MediaColumns.*;

final class ClipStore {
    static final Uri COLLECTION = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
    static final String FOLDER = Environment.DIRECTORY_MOVIES+"/1MB Recorder/";
    private static final Pattern NAME=Pattern.compile("Studio_[0-9]{8}_[0-9]{6}_[0-9]{3}\\.mp4");
    private static final String RECOVERY="publish.";
    final Context context;
    final boolean temporary;
    long testBytes;String testMetadata="";
    String name="Studio_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date())+".mp4";
    Uri uri;
    File old;
    ParcelFileDescriptor fd;
    ClipStore(Context c){this(c,false);}
    ClipStore(Context c,boolean temporary) {context=c.getApplicationContext();this.temporary=temporary;}
    static boolean mounted() {
        return Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState());
    }
    MovieSink output(int fps)throws IOException{return new MovieSink(this,fps);}
    // Standard MP4 and legacy v0.2.28 recovery imports.
    MediaMuxer open()throws IOException{
        begin();
        return fd!=null?new MediaMuxer(fd.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4):
                new MediaMuxer(old.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
    }
    void begin() throws IOException {
        if(temporary){old=File.createTempFile("recorder-benchmark-", ".mp4",context.getCacheDir());return;}
        if(!mounted())throw new IOException("Movies storage is unavailable. Wait for storage to mount and try again.");
        if(Build.VERSION.SDK_INT>=29) {
            ContentValues v=values();
            v.put(RELATIVE_PATH,FOLDER);
            v.put(IS_PENDING,1);
            try {
                uri=context.getContentResolver().insert(COLLECTION,v);
            }catch(IllegalArgumentException unavailable){
                throw new IOException("Android media storage is unavailable. Try again after it restarts.",unavailable);
            }
            if(uri==null)throw new IOException("Could not create a video in Movies.");
            fd=context.getContentResolver().openFileDescriptor(uri,"rw");
            if(fd==null)throw new IOException("Storage unavailable.");
            return;
        }
        File dir=new File(Environment.getExternalStorageDirectory(),FOLDER);
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException("Could not open Movies.");
        old=new File(dir,name);
        if(!old.createNewFile())throw new IOException("Recording already exists");
    }
    // Check on the writer only. Reserve room for buffered samples and MP4 metadata.
    boolean lowSpace() {
        try {
            if(fd!=null) {
                StructStatVfs stat=Os.fstatvfs(fd.getFileDescriptor());
                return stat.f_bavail*stat.f_frsize < 96L*1024*1024;
            }
            if(old==null)return false;
            return new StatFs(old.getParent()).getAvailableBytes()<96L*1024*1024;
        }catch(Exception unavailable){return false;}
    }
    ContentValues values() {
        ContentValues v=new ContentValues();
        v.put(DISPLAY_NAME,name);
        v.put(MIME_TYPE,"video/mp4");
        return v;
    }
    void close() {
        if(fd!=null)try{ fd.close(); }catch(IOException ignored){}
        fd=null;
    }
    // Pre-Q MediaStore inserts don't automatically extract the video length.
    // Called only on the writer or the gallery's I/O worker.
    private static long durationMs(Context context, Uri source) {
        MediaMetadataRetriever info = new MediaMetadataRetriever();
        try {
            info.setDataSource(context, source);
            String value = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return value == null ? 0 : Math.max(0L, Long.parseLong(value));
        } catch (RuntimeException ignored) {
            return 0;
        } finally {
            try { info.release(); } catch (Exception ignored) {}
        }
    }
    // Inspect final MP4 on the service worker after capture has ended.
    // Metadata is an independent output-shape check, not distinct-motion FPS.
    String inspectSaved(){
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{
            if(uri!=null)r.setDataSource(context,uri);else if(old!=null)r.setDataSource(old.getAbsolutePath());else return "MP4 metadata unavailable";
            String w=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            String rotation=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            String b=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
            String duration=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long actualBytes=old==null?-1:old.length();
            if(uri!=null)try(ParcelFileDescriptor finalFd=context.getContentResolver().openFileDescriptor(uri,"r")){
                if(finalFd!=null&&finalFd.getStatSize()>=0)actualBytes=finalFd.getStatSize();
            }catch(Exception unavailable){}
            return "Final MP4 "+w+" × "+h+" · rotation "+(rotation==null?"0":rotation)+"°"+
                    (actualBytes>=0?String.format(Locale.US," · %.2f MB",actualBytes/1000000.):"")+
                    (b==null?"":String.format(Locale.US," · %.1f Mbps total",Long.parseLong(b)/1000000.))+
                    (duration==null?"":" · "+duration+" ms");
        }catch(RuntimeException ex){return "MP4 metadata unavailable";}
        finally{try{r.release();}catch(Exception ignored){}}
    }
    // Before publishing, persist the retry journal synchronously on the writer thread.
    @android.annotation.SuppressLint("ApplySharedPref")
    void publish() throws IOException {
        close();
        if(temporary){testBytes=old==null?0:old.length();testMetadata=inspectSaved();discard();return;}
        if(Build.VERSION.SDK_INT>=29) {
            // Only journal fully finalized files, never unfinished MP4s.
            SharedPreferences pref=Profiles.prefs(context);
            pref.edit().putString(RECOVERY+name,uri.toString()).commit();
            if(!complete(context,uri))throw new IOException("Could not publish the video.");
            pref.edit().remove(RECOVERY+name).apply();
        } else {
            ContentValues v=values();
            v.put(DATA,old.getAbsolutePath()); v.put(SIZE,old.length());
            long duration=durationMs(context,Uri.fromFile(old));
            if(duration>0) v.put(MediaStore.Video.Media.DURATION,duration);
            uri=context.getContentResolver().insert(COLLECTION,v);
            if(uri==null)throw new IOException("Video saved in Movies. Gallery indexing failed.");
        }
    }
    private static boolean complete(Context c,Uri target) {
        ContentValues v=new ContentValues();
        v.put(IS_PENDING,0);
        return c.getContentResolver().update(target,v,null,null)>0;
    }
    String recoverLater() {
        if(temporary){discard();return "Benchmark file could not be finalized.";}
        if(Build.VERSION.SDK_INT>=29)
            return "Video finalized. Reopen the recorder to retry saving to Movies.";
        try {
            MediaScannerConnection.scanFile(context,new String[]{old.getAbsolutePath()},
                    new String[]{"video/mp4"},null);
        }catch(RuntimeException ignored){}
        return "Video saved in Movies / 1MB Recorder. Gallery indexing failed.";
    }
    static void retryPublish(Context c) {
        if(Build.VERSION.SDK_INT<29 || RecorderService.current!=null)return;
        SharedPreferences pref=Profiles.prefs(c);
        for(Map.Entry<String,?> e:pref.getAll().entrySet()) {
            if(!e.getKey().startsWith(RECOVERY))continue;
            try{
                Uri target=Uri.parse((String)e.getValue());
                if(target.toString().startsWith(COLLECTION.toString()+"/") && complete(c,target))
                    pref.edit().remove(e.getKey()).apply();
            }catch(RuntimeException ignored){}
        }
    }
    void discard() {
        close();
        try {
            if(uri!=null)context.getContentResolver().delete(uri,null,null);
            if(old!=null)old.delete();
        }catch(RuntimeException ignored){}
    }
    static final class Clip {
        Uri uri;
        String name;
        long bytes,seconds,date;
    }
    static final class Page {
        final List<Clip> rows=new ArrayList<>();
        int total,start;
    }
    static Page recent(Context c,boolean all,int page,CancellationSignal stop) {
        Page out=new Page();
        stop.throwIfCanceled();
        if(!mounted())return out;
        retryPublish(c);
        boolean q=Build.VERSION.SDK_INT>=29;
        String selection=q?RELATIVE_PATH+"=? AND "+IS_PENDING+"=0 AND "+DISPLAY_NAME+" LIKE ?":
                DATA+" LIKE ? AND "+DISPLAY_NAME+" LIKE ?";
        String where=q?FOLDER:new File(Environment.getExternalStorageDirectory(),FOLDER).getAbsolutePath()+"/%";
        ClipPage960 selectionPage=new ClipPage960(all,page);
        stop.throwIfCanceled();
        try(Cursor cur=c.getContentResolver().query(COLLECTION,
                new String[]{_ID,DISPLAY_NAME,SIZE,MediaStore.Video.Media.DURATION,DATE_ADDED},
                selection,new String[]{where,"Studio_%.mp4"},DATE_ADDED+" DESC, "+_ID+" DESC",stop)) {
            if(cur!=null) while(cur.moveToNext()) {
                stop.throwIfCanceled();
                String name=cur.getString(1);
                if(name==null||!NAME.matcher(name).matches())continue;
                selectionPage.match(cur.getPosition());
            }
            out.start=selectionPage.start;out.total=selectionPage.total;
            for(int i=0;i<selectionPage.count;i++){
                stop.throwIfCanceled();
                if(!cur.moveToPosition(selectionPage.positions[i]))continue;
                String name=cur.getString(1);
                if(name==null||!NAME.matcher(name).matches())continue;
                Clip clip=new Clip();
                clip.uri=ContentUris.withAppendedId(COLLECTION,cur.getLong(0));
                clip.name=name;clip.bytes=cur.getLong(2);clip.date=cur.getLong(4)*1000;
                clip.seconds=cur.getLong(3); // milliseconds until the cursor closes
                out.rows.add(clip);
            }
        }
        // Close MediaStore before opening potentially slow MP4 metadata readers.
        for(Clip clip:out.rows){
            stop.throwIfCanceled();
            if(clip.seconds<=0)clip.seconds=durationMs(c,clip.uri);
            clip.seconds/=1000;
        }
        return out;
    }
}
