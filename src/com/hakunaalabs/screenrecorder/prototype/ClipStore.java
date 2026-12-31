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
    private static final String RECOVERY="publish.", PENDING="pending240.";
    // The service can stop while a slow writer is still finalizing. Keep its
    // row protected until the writer actually exits.
    private static final Map<String,String> activePending=Collections.synchronizedMap(new HashMap<String,String>());
    String pendingKey;
    boolean retryJournalFailed;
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
        // Persist intent before creating a row. A process death after insert
        // but before the URI or fragment marker is saved can still be found
        // by exact name, path and owner. No journal work on the capture loop.
        if(Build.VERSION.SDK_INT>=29) {
            pendingKey=PENDING+UUID.randomUUID();
            activePending.put(pendingKey,name);
            if(!Profiles.prefs(context).edit().putString(pendingKey,name+"|").commit())
                throw new IOException("Could not register recording storage.");
            ContentValues v=values();
            v.put(RELATIVE_PATH,FOLDER);
            v.put(IS_PENDING,1);
            try {
                uri=context.getContentResolver().insert(COLLECTION,v);
            }catch(IllegalArgumentException unavailable){
                throw new IOException("Android media storage is unavailable. Try again after it restarts.",unavailable);
            }
            if(uri==null)throw new IOException("Could not create a video in Movies.");
            // Retain the pre-insert intent on failure; exact name remains a
            // safe fallback for discovery. Stop before writing any video.
            if(!Profiles.prefs(context).edit().putString(pendingKey,name+"|"+uri).commit())
                throw new IOException("Could not register the new video.");
            fd=context.getContentResolver().openFileDescriptor(uri,"rw");
            if(fd==null)throw new IOException("Storage unavailable.");
            return;
        }
        File dir=new File(Environment.getExternalStorageDirectory(),FOLDER);
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException("Could not open Movies.");
        File target=new File(dir,name);
        // Never give discard() a path we did not create (e.g. name collision).
        if(!target.createNewFile())throw new IOException("Recording already exists");
        old=target;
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
            boolean journal= pref.edit().putString(RECOVERY+name,uri.toString()).commit();
            // A direct publish can still succeed even if private preferences
            // cannot be persisted. If both fail, never claim a retry is durable.
            retryJournalFailed=!journal;
            if(!complete(context,uri))throw new IOException(journal?"Could not publish the video.":"Could not register or publish the finalized video.");
            clearPending(pref.edit().remove(RECOVERY+name));
            retryJournalFailed=false;
            endSession();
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
            return retryJournalFailed?"Video finalized, but saving and the publication journal failed. The file was retained; reopening may not recover it.":
                    "Video finalized. Reopen the recorder to retry saving to Movies.";
        try {
            MediaScannerConnection.scanFile(context,new String[]{old.getAbsolutePath()},
                    new String[]{"video/mp4"},null);
        }catch(RuntimeException ignored){}
        return "Video saved in Movies / 1MB Recorder. Gallery indexing failed.";
    }
    // Query metadata on the storage worker. An unavailable provider or an
    // ownership/path mismatch is NOT evidence that a file is safe to change.
    static final int MISSING=0, OWN_PENDING=1, OWN_PUBLISHED=2, UNKNOWN=3;
    static boolean validAddress(String value){
        String prefix=COLLECTION.toString()+"/";
        if(!value.startsWith(prefix))return false;
        String id=value.substring(prefix.length());
        return id.matches("[0-9]+");
    }
    static int rowState(Context c,Uri target,String expected){
        // API 29+ explicit pending inclusion. Without it, some providers
        // return an empty cursor for an existing, still-pending row.
        try(Cursor cur=c.getContentResolver().query(MediaStore.setIncludePending(target),
                new String[]{DISPLAY_NAME,RELATIVE_PATH,OWNER_PACKAGE_NAME,IS_PENDING},null,null,null)){
            if(cur==null)return UNKNOWN;
            if(!cur.moveToFirst())return MISSING;
            if(!expected.equals(cur.getString(0))||!FOLDER.equals(cur.getString(1))||
                    !c.getPackageName().equals(cur.getString(2))||cur.isNull(3))return UNKNOWN;
            int pending=cur.getInt(3);
            return pending==1?OWN_PENDING:pending==0?OWN_PUBLISHED:UNKNOWN;
        }catch(RuntimeException unavailable){return UNKNOWN;}
    }
    static void retryPublish(Context c) {
        if(Build.VERSION.SDK_INT<29 || RecorderService.current!=null||!mounted())return;
        SharedPreferences pref=Profiles.prefs(c);
        for(Map.Entry<String,?> e:pref.getAll().entrySet()) {
            String k=e.getKey();
            if(!k.startsWith(RECOVERY))continue;
            String expected=k.substring(RECOVERY.length());
            if(activePending.containsValue(expected))continue;
            try{
                String address=(String)e.getValue();
                if(!NAME.matcher(expected).matches()||!validAddress(address))continue;
                Uri target=Uri.parse(address);
                int state=rowState(c,target,expected);
                if(state==MISSING||state==OWN_PUBLISHED||state==OWN_PENDING&&complete(c,target))
                    pref.edit().remove(k).apply();
            }catch(RuntimeException ignored){}
        }
    }
    // Row lookup for the interval immediately after insertion but before the
    // URI commit. Never pick among ambiguous matching rows.
    private static Uri findPending(Context c,String name)throws IOException{
        try(Cursor cur=c.getContentResolver().query(MediaStore.setIncludePending(COLLECTION),
                new String[]{_ID,OWNER_PACKAGE_NAME},
                RELATIVE_PATH+"=? AND "+DISPLAY_NAME+"=? AND "+IS_PENDING+"=1",
                new String[]{FOLDER,name},null)){
            if(cur==null)throw new IOException("Media provider unavailable");
            Uri target=null;
            while(cur.moveToNext()){
                String owner=cur.getString(1);
                if(owner==null||owner.isEmpty())throw new IOException("Cannot verify recording owner");
                if(!c.getPackageName().equals(owner))continue;
                if(target!=null)throw new IOException("Ambiguous recording");
                target=ContentUris.withAppendedId(COLLECTION,cur.getLong(0));
            }
            return target;
        }
    }
    // Provider size metadata for pending rows can be stale; only an opened
    // descriptor's verified zero length permits cleanup.
    private static boolean definitelyEmpty(Context c,Uri target){
        try(ParcelFileDescriptor read=c.getContentResolver().openFileDescriptor(target,"r")){
            return read!=null&&read.getStatSize()==0;
        }catch(IOException|RuntimeException unavailable){return false;}
    }
    static boolean hasPublication(Context c,String name,Uri target){
        return target.toString().equals(Profiles.prefs(c).getString(RECOVERY+name,""));
    }
    private static boolean alreadyJournaled(SharedPreferences pref,String name,Uri target){
        if(target.toString().equals(pref.getString(RECOVERY+name,"")))return true;
        String value=name+"|"+target;
        for(Map.Entry<String,?> e:pref.getAll().entrySet())
            if(e.getKey().startsWith(MovieSink.PREFIX)&&value.equals(e.getValue()))return true;
        return false;
    }
    // Called after fragment repair. Preserve any nonempty/unknown file rather
    // than assuming standard MP4 or an unverified fragment is unrecoverable.
    // Existing fragment/publication markers have their own retry paths.
    static int reconcilePending(Context c){
        if(Build.VERSION.SDK_INT<29||!mounted())return 0;
        int waiting=0;
        SharedPreferences pref=Profiles.prefs(c);
        for(Map.Entry<String,?> e:pref.getAll().entrySet()){
            String key=e.getKey();
            if(!key.startsWith(PENDING)||activePending.containsKey(key))continue;
            try{
                String value=(String)e.getValue();int split=value.indexOf('|');
                if(split<0)throw new IOException("Invalid storage journal");
                String name=value.substring(0,split),address=value.substring(split+1);
                if(!NAME.matcher(name).matches()||!address.isEmpty()&&!validAddress(address))
                    throw new IOException("Invalid recording reference");
                if(activePending.containsValue(name))continue;
                Uri target=address.isEmpty()?findPending(c,name):Uri.parse(address);
                if(target==null){pref.edit().remove(key).apply();continue;}
                int state=rowState(c,target,name);
                if(state==MISSING||state==OWN_PUBLISHED){pref.edit().remove(key).apply();continue;}
                if(state!=OWN_PENDING){waiting++;continue;}
                if(alreadyJournaled(pref,name,target))continue;
                if(!definitelyEmpty(c,target)){waiting++;continue;}
                // Revalidate identity just before removal, and do not touch a
                // writer that became active since the preference snapshot.
                if(activePending.containsKey(key)||activePending.containsValue(name)||rowState(c,target,name)!=OWN_PENDING){waiting++;continue;}
                if(c.getContentResolver().delete(target,null,null)>0||rowState(c,target,name)==MISSING)
                    pref.edit().remove(key).apply();
                else waiting++;
            }catch(IOException|RuntimeException unavailable){waiting++;}
        }
        return waiting;
    }
    private void clearPending(SharedPreferences.Editor edit){
        if(pendingKey!=null)edit.remove(pendingKey);
        edit.apply();
    }
    void endSession(){
        if(pendingKey!=null)activePending.remove(pendingKey);
    }
    void discard() {
        close();
        try {
            // The current writer created this row/file and has not published
            // it. Do not remove the intent until deletion is confirmed.
            if(uri!=null){
                boolean removed=context.getContentResolver().delete(uri,null,null)>0;
                if(removed&&pendingKey!=null)clearPending(Profiles.prefs(context).edit());
            }
            if(old!=null)old.delete();
        }catch(RuntimeException ignored){}
        finally{endSession();}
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
