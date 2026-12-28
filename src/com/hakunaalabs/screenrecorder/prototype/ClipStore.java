package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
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
    final Context context;
    final String name="Studio_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date())+".mp4";
    Uri uri;
    File old;
    ParcelFileDescriptor fd;
    ClipStore(Context c) { context=c.getApplicationContext(); }
    MediaMuxer open() throws IOException {
        if(Build.VERSION.SDK_INT>=29) {
            ContentValues v=values();
            v.put(RELATIVE_PATH,FOLDER);
            v.put(IS_PENDING,1);
            uri=context.getContentResolver().insert(COLLECTION,v);
            if(uri==null)throw new IOException("Could not create a video in Movies.");
            fd=context.getContentResolver().openFileDescriptor(uri,"rw");
            if(fd==null)throw new IOException("Storage unavailable.");
            return new MediaMuxer(fd.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        }
        File dir=new File(Environment.getExternalStorageDirectory(),FOLDER);
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException("Could not open Movies.");
        old=new File(dir,name);
        return new MediaMuxer(old.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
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
    void publish() throws IOException {
        close();
        if(Build.VERSION.SDK_INT>=29) {
            ContentValues v=new ContentValues();
            v.put(IS_PENDING,0);
            if(context.getContentResolver().update(uri,v,null,null)<1)
                throw new IOException("Could not publish the video.");
        } else {
            ContentValues v=values();
            v.put(DATA,old.getAbsolutePath()); v.put(SIZE,old.length());
            long duration=durationMs(context,Uri.fromFile(old));
            if(duration>0) v.put(MediaStore.Video.Media.DURATION,duration);
            uri=context.getContentResolver().insert(COLLECTION,v);
            if(uri==null)throw new IOException("Video saved in Movies. Gallery indexing failed.");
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
    static List<Clip> recent(Context c) {
        boolean q=Build.VERSION.SDK_INT>=29;
        String selection=q?RELATIVE_PATH+"=? AND "+IS_PENDING+"=0 AND "+DISPLAY_NAME+" LIKE ?":
                DATA+" LIKE ? AND "+DISPLAY_NAME+" LIKE ?";
        String where=q?FOLDER:new File(Environment.getExternalStorageDirectory(),FOLDER).getAbsolutePath()+"/%";
        List<Clip> clips=new ArrayList<>();
        try(Cursor cur=c.getContentResolver().query(COLLECTION,
                new String[]{_ID,DISPLAY_NAME,SIZE,MediaStore.Video.Media.DURATION,DATE_ADDED},
                selection,new String[]{where,"Studio_%.mp4"},DATE_ADDED+" DESC, "+_ID+" DESC")) {
            if(cur!=null) while(cur.moveToNext()) {
                Clip clip=new Clip();
                clip.uri=ContentUris.withAppendedId(COLLECTION,cur.getLong(0));
                clip.name=cur.getString(1); clip.bytes=cur.getLong(2);
                clip.date=cur.getLong(4)*1000;
                if(clip.name!=null && clip.name.matches("Studio_[0-9]{8}_[0-9]{6}_[0-9]{3}\\.mp4")) {
                    long duration=cur.getLong(3);
                    if(duration<=0) duration=durationMs(c,clip.uri);
                    clip.seconds=duration/1000;
                    clips.add(clip);
                }
            }
        }
        return clips;
    }
}
