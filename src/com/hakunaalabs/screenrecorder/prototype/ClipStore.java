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
    // Only throwaway post-stop copies may be non-empty and incomplete.
    private static final String CANDIDATE266=PENDING+"tail266.";
    private static final String REPLACE268="replace268.", LEGACY268="legacytail268.";
    private static final Pattern LEGACY_FILE268=Pattern.compile("[.]idle268-[0-9a-f-]{36}[.]tmp");
    boolean candidate266;
    // True once a durable verified replacement pair owns publication resolution.
    // The writer must not publish the original or blindly discard either file.
    boolean replacementPending269;
    boolean journalFinished266(){
        if(Build.VERSION.SDK_INT<29)return true;
        return uri!=null&&Profiles.prefs(context).edit().putString(RECOVERY+name,uri.toString()).commit();
    }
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
            pendingKey=(candidate266?CANDIDATE266:PENDING)+UUID.randomUUID();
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
        File target;
        if(candidate266){
            // Hidden scratch, same filesystem, atomically replaces the as-yet
            // unpublished original on API 24–28 only after verification.
            String scratch=".idle268-"+UUID.randomUUID()+".tmp";
            pendingKey=LEGACY268+UUID.randomUUID();activePending.put(pendingKey,name);
            if(!Profiles.prefs(context).edit().putString(pendingKey,scratch).commit())
                throw new IOException("Could not register legacy scratch");
            target=new File(dir,scratch);
        }else target=new File(dir,name);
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
    // A verified, closed replacement may be published only after this pair is durable.
    // The original is never deleted on ambiguity, and published originals are never
    // auto-deleted. This covers a kill between candidate publication and original retirement.
    private static FileSeal269 seal269(Context c,Uri target,long deadline,boolean recovery)throws IOException{
        ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(target,"r");
        if(fd==null)throw new IOException("Replacement file unavailable");
        try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
            return FileSeal269.read(in.getChannel(),deadline,recovery?()->{
                if(RecorderService.current!=null)throw new IOException("Recovery paused for recording");
            }:null);
        }
    }
    // 1=match; 0=confirmed mismatch/empty; -1=unreadable/timeout. Never discard
    // the last original because a provider is temporarily unavailable.
    private static int checkSeal269(Context c,Uri target,FileSeal269 expected,long deadline,boolean recovery){
        if(expected==null)return 0; // v0.2.68 journal had no byte-integrity seal
        try{
            try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(target,"r")){
                if(fd==null)return -1;
                long size=fd.getStatSize();if(size>=0&&size!=expected.size)return 0;
            }
            return expected.same(seal269(c,target,deadline,recovery))?1:0;
        }catch(IOException|RuntimeException|OutOfMemoryError unavailable){return -1;}
    }
    // Take the first seal BEFORE semantic media validation, not after it.
    // The same exact bytes must survive validation, sync and publication.
    FileSeal269 prepareSeal270(long millisLeft)throws IOException{
        if(!candidate266||temporary)throw new IOException("Invalid verification candidate");
        long deadline=FileSeal269.deadlineNanos(millisLeft);FileSeal269.time(deadline);
        if(Build.VERSION.SDK_INT<29){
            if(old==null||!LEGACY_FILE268.matcher(old.getName()).matches())throw new IOException("Unverified legacy scratch");
            try(RandomAccessFile f=new RandomAccessFile(old,"rw")){
                f.getFD().sync();return FileSeal269.read(f.getChannel(),deadline);
            }
        }
        if(fd==null||uri==null||!validAddress(uri.toString())||rowState(context,uri,name)!=OWN_PENDING)
            throw new IOException("Verification candidate unavailable");
        fd.getFileDescriptor().sync();
        return seal269(context,uri,deadline,false);
    }
    ClipStore commitReplacement270(ClipStore original,FileSeal269 verified,long millisLeft)throws IOException{
        if(verified==null)throw new IOException("Missing verification seal");

        if(!candidate266||original==this||temporary||original.temporary)throw new IOException("Invalid replacement");
        long deadline=FileSeal269.deadlineNanos(millisLeft);
        FileSeal269.time(deadline);
        if(Build.VERSION.SDK_INT<29){
            if(old==null||original.old==null||!LEGACY_FILE268.matcher(old.getName()).matches()||
                !old.getParentFile().equals(original.old.getParentFile())||!NAME.matcher(original.old.getName()).matches())
                throw new IOException("Unverified legacy destination");
            // Sync the verified hidden scratch before the atomic rename.
            try(RandomAccessFile f=new RandomAccessFile(old,"rw")){
                f.getFD().sync();
                if(!verified.same(FileSeal269.read(f.getChannel(),deadline)))throw new IOException("Legacy candidate changed during verification");
            }
            close();original.close();
            try{Os.rename(old.getAbsolutePath(),original.old.getAbsolutePath());}
            catch(Exception e){throw new IOException("Could not replace finalized file",e);}
            old=null;
            if(pendingKey!=null)Profiles.prefs(context).edit().remove(pendingKey).apply();
            endSession();
            return original;
        }
        if(uri==null||original.uri==null||uri.equals(original.uri)||name.equals(original.name)||
            !NAME.matcher(name).matches()||!NAME.matcher(original.name).matches()||
            !validAddress(uri.toString())||!validAddress(original.uri.toString())||
            rowState(context,uri,name)!=OWN_PENDING||rowState(context,original.uri,original.name)!=OWN_PENDING)
            throw new IOException("Unverified replacement rows");
        // Ensure the byte seal describes the final durable file, not an intermediate copy.
        if(fd==null)throw new IOException("Candidate descriptor unavailable");
        fd.getFileDescriptor().sync();
        long hashStarted=System.nanoTime();
        FileSeal269 seal=seal269(context,uri,deadline,false);
        if(!verified.same(seal))throw new IOException("Candidate changed during verification");
        long cost=Math.max(0,System.nanoTime()-hashStarted);
        FileSeal269.time(deadline);
        // Do not publish when the remaining optional budget is already too
        // small for a second read. Slow storage cleanly retains the original.
        if(deadline-System.nanoTime()<cost+100000000L)throw new IOException("Insufficient replacement verification time");
        String key=REPLACE268+UUID.randomUUID();
        String pair=original.name+"|"+original.uri+"|"+name+"|"+uri+"|"+seal.size+"|"+seal.hash;
        SharedPreferences pref=Profiles.prefs(context);
        if(!pref.edit().putString(key,pair).commit())throw new IOException("Could not register verified replacement");
        original.replacementPending269=true;
        // An uncertain provider response must not lead to a second publication
        // or deletion of the candidate. The durable pair owns all next steps.
        publish();
        if(rowState(context,uri,name)!=OWN_PUBLISHED||checkSeal269(context,uri,seal,deadline,false)!=1||
            rowState(context,uri,name)!=OWN_PUBLISHED)
            throw new IOException("Replacement publication integrity pending");
        original.close();
        // Retire only the current writer's exact still-pending original. If
        // cleanup fails, leave the pair for recovery; the candidate is safe.
        if(rowState(context,original.uri,original.name)==OWN_PENDING){
            boolean removed=context.getContentResolver().delete(original.uri,null,null)>0||
                rowState(context,original.uri,original.name)==MISSING;
            if(removed){
                SharedPreferences.Editor edit=pref.edit();
                retireMarkers268(pref,edit,original.name,original.uri.toString());
                retireMarkers268(pref,edit,name,uri.toString());
                edit.remove(key).commit();
            }
        }
        return this;
    }
    private static String[] pair268(Object value){
        if(!(value instanceof String))return null;
        String[] p=((String)value).split("[|]",-1);
        if((p.length!=4&&p.length!=6)||!NAME.matcher(p[0]).matches()||!NAME.matcher(p[2]).matches()||
            !validAddress(p[1])||!validAddress(p[3])||p[1].equals(p[3])||p[0].equals(p[2]))return null;
        if(p.length==6)try{new FileSeal269(Long.parseLong(p[4]),p[5]);}catch(IOException|NumberFormatException e){return null;}
        return p;
    }
    private static boolean blocked268(SharedPreferences pref,String name,String address){
        for(Map.Entry<String,?> e:pref.getAll().entrySet())if(e.getKey().startsWith(REPLACE268)){
            String[] p=pair268(e.getValue());if(p!=null&&(p[0].equals(name)&&p[1].equals(address)||p[2].equals(name)&&p[3].equals(address)))return true;
        }
        return false;
    }
    private static void retireMarkers268(SharedPreferences pref,SharedPreferences.Editor edit,String name,String address){
        if(address.equals(pref.getString(RECOVERY+name,"")))edit.remove(RECOVERY+name);
        String v=name+"|"+address;
        for(Map.Entry<String,?> e:pref.getAll().entrySet())if((e.getKey().startsWith(PENDING)||e.getKey().startsWith(MovieSink.PREFIX))&&v.equals(e.getValue()))
            edit.remove(e.getKey());
    }
    private static boolean removePending268(Context c,Uri target,String name){
        if(activePending.containsValue(name)||rowState(c,target,name)!=OWN_PENDING)return false;
        return c.getContentResolver().delete(target,null,null)>0||rowState(c,target,name)==MISSING;
    }
    private static boolean publishPending268(Context c,Uri target,String name){
        return !activePending.containsValue(name)&&rowState(c,target,name)==OWN_PENDING&&
            complete(c,target)&&rowState(c,target,name)==OWN_PUBLISHED;
    }
    private static boolean cleanEmptyReplacement269(Context c,Uri original,String old,Uri candidate,String name){
        // The original must already be visible. Only a proven zero-byte exact
        // app-owned candidate is cleanable; any nonempty visible file is kept.
        if(rowState(c,original,old)!=OWN_PUBLISHED||rowState(c,candidate,name)!=OWN_PUBLISHED||
            !definitelyEmpty(c,candidate))return true;
        if(rowState(c,candidate,name)!=OWN_PUBLISHED||!definitelyEmpty(c,candidate))return false;
        return c.getContentResolver().delete(candidate,null,null)>0||rowState(c,candidate,name)==MISSING;
    }
    static void resolveReplacement268(Context c){
        if(Build.VERSION.SDK_INT<29||RecorderService.current!=null||!mounted())return;
        SharedPreferences pref=Profiles.prefs(c);
        for(Map.Entry<String,?> e:pref.getAll().entrySet()){
            if(RecorderService.current!=null)return;
            if(!e.getKey().startsWith(REPLACE268))continue;
            String[] p=pair268(e.getValue());if(p==null||activePending.containsValue(p[0])||activePending.containsValue(p[2]))continue;
            try{
                Uri original=Uri.parse(p[1]),candidate=Uri.parse(p[3]);
                int o=rowState(c,original,p[0]),n=rowState(c,candidate,p[2]);
                if(o==UNKNOWN||n==UNKNOWN)continue;
                SharedPreferences.Editor edit=pref.edit();
                FileSeal269 expected=p.length==6?new FileSeal269(Long.parseLong(p[4]),p[5]):null;
                if(n==OWN_PUBLISHED){
                    if(o==OWN_PENDING){
                        // Old unsealed journals are not proof of candidate integrity.
                        int safe=checkSeal269(c,candidate,expected,FileSeal269.deadlineNanos(15000),true);
                        if(safe<0||RecorderService.current!=null)continue;
                        if(safe==1){
                            if(rowState(c,candidate,p[2])!=OWN_PUBLISHED||!removePending268(c,original,p[0]))continue;
                        }else {
                            // Definite mismatch (or old unsealed journal): publish the
                            // original, never auto-delete the visible replacement.
                            if(!publishPending268(c,original,p[0]))continue;
                        }
                        retireMarkers268(pref,edit,p[0],p[1]);
                    }else if(o==MISSING)retireMarkers268(pref,edit,p[0],p[1]);
                    if(!cleanEmptyReplacement269(c,original,p[0],candidate,p[2]))continue;
                    retireMarkers268(pref,edit,p[2],p[3]);
                }else if(n==OWN_PENDING){
                    if(o==MISSING){
                        // With no original, never publish an unverified replacement.
                        if(checkSeal269(c,candidate,expected,FileSeal269.deadlineNanos(15000),true)!=1||RecorderService.current!=null||
                            !publishPending268(c,candidate,p[2]))continue;
                        retireMarkers268(pref,edit,p[0],p[1]);retireMarkers268(pref,edit,p[2],p[3]);
                    }else{
                        // No publication happened: prefer the safe original.
                        if(!removePending268(c,candidate,p[2]))continue;
                        if(o==OWN_PENDING&&!publishPending268(c,original,p[0]))continue;
                        if(o==OWN_PENDING)retireMarkers268(pref,edit,p[0],p[1]);
                        retireMarkers268(pref,edit,p[2],p[3]);
                    }
                }else{
                    if(o==OWN_PENDING&&!publishPending268(c,original,p[0]))continue;
                    if(o==OWN_PENDING)retireMarkers268(pref,edit,p[0],p[1]);
                    retireMarkers268(pref,edit,p[2],p[3]);
                    if(o==MISSING)retireMarkers268(pref,edit,p[0],p[1]);
                }
                edit.remove(e.getKey()).commit();
            }catch(IOException|RuntimeException unavailable){/* retain both and retry later */}
        }
    }
    private static void cleanLegacy268(Context c){
        SharedPreferences pref=Profiles.prefs(c);
        File dir=new File(Environment.getExternalStorageDirectory(),FOLDER);
        for(Map.Entry<String,?> e:pref.getAll().entrySet()){
            if(!e.getKey().startsWith(LEGACY268)||activePending.containsKey(e.getKey())||!(e.getValue() instanceof String))continue;
            String name=(String)e.getValue();if(!LEGACY_FILE268.matcher(name).matches())continue;
            try{
                File f=new File(dir,name);if(!f.getCanonicalFile().equals(new File(dir.getCanonicalFile(),name)))continue;
                if(!f.exists()||f.delete())pref.edit().remove(e.getKey()).apply();
            }catch(IOException|RuntimeException unavailable){/* retry later */}
        }
    }
    static void retryPublish(Context c) {
        if(RecorderService.current!=null||!mounted())return;
        if(Build.VERSION.SDK_INT<29){cleanLegacy268(c);return;}
        resolveReplacement268(c);
        SharedPreferences pref=Profiles.prefs(c);
        for(Map.Entry<String,?> e:pref.getAll().entrySet()) {
            if(RecorderService.current!=null)return;
            String k=e.getKey();
            if(!k.startsWith(RECOVERY))continue;
            String expected=k.substring(RECOVERY.length());
            if(activePending.containsValue(expected))continue;
            try{
                String address=(String)e.getValue();
                if(!NAME.matcher(expected).matches()||!validAddress(address)||blocked268(pref,expected,address))continue;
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
                if(blocked268(pref,name,address)){waiting++;continue;}
                Uri target=address.isEmpty()?findPending(c,name):Uri.parse(address);
                if(target==null){pref.edit().remove(key).apply();continue;}
                int state=rowState(c,target,name);
                if(state==MISSING||state==OWN_PUBLISHED){pref.edit().remove(key).apply();continue;}
                if(state!=OWN_PENDING){waiting++;continue;}
                if(alreadyJournaled(pref,name,target))continue;
                // A complete original is separately journaled before creating a
                // disposable candidate. Never extend this exception to recordings.
                boolean scratch=key.startsWith(CANDIDATE266)&&!address.isEmpty();
                if(!scratch&&!definitelyEmpty(c,target)){waiting++;continue;}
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
            if(old!=null){boolean gone=old.delete()||!old.exists();if(gone&&pendingKey!=null&&pendingKey.startsWith(LEGACY268))clearPending(Profiles.prefs(context).edit());}
        }catch(RuntimeException ignored){}
        finally{endSession();}
    }
    static final class Clip {
        Uri uri;
        String name;
        long bytes,seconds,date,durationMillis;
    }
    static final class Page {
        final List<Clip> rows=new ArrayList<>();
        int total,start,libraryTotal;
        final HomeScreen271.Storage storage=new HomeScreen271.Storage();
        long free=-1,volumeTotal=-1;
        boolean available;
    }
    static Page recent(Context c,boolean all,int page,CancellationSignal stop) {
        return recent(c,all,page,stop,GalleryFilter284.ALL,"");
    }
    static Page recent(Context c,boolean all,int page,CancellationSignal stop,int filter,String query) {
        Page out=new Page();
        stop.throwIfCanceled();
        if(!mounted())return out;
        retryPublish(c);
        boolean q=Build.VERSION.SDK_INT>=29;
        String selection=q?RELATIVE_PATH+"=? AND "+IS_PENDING+"=0 AND "+DISPLAY_NAME+" LIKE ?":
                DATA+" LIKE ? AND "+DISPLAY_NAME+" LIKE ?";
        String where=q?FOLDER:new File(Environment.getExternalStorageDirectory(),FOLDER).getAbsolutePath()+"/%";
        ClipPage960 selectionPage=new ClipPage960(all,page);
        boolean filtering=filter!=GalleryFilter284.ALL||!query.trim().isEmpty();
        GalleryFilter284 predicate=filtering?new GalleryFilter284(filter,query,Profiles.prefs(c).getAll(),
                System.currentTimeMillis(),java.util.Locale.getDefault(),java.util.TimeZone.getDefault()):null;
        stop.throwIfCanceled();
        try(Cursor cur=c.getContentResolver().query(COLLECTION,
                new String[]{_ID,DISPLAY_NAME,SIZE,MediaStore.Video.Media.DURATION,DATE_ADDED},
                selection,new String[]{where,"Studio_%.mp4"},DATE_ADDED+" DESC, "+_ID+" DESC",stop)) {
            if(cur==null)return out;
            while(cur.moveToNext()) {
                stop.throwIfCanceled();
                String name=cur.getString(1);
                if(name==null||!NAME.matcher(name).matches())continue;
                out.libraryTotal++;
                out.storage.add(cur.isNull(2)?-1:cur.getLong(2));
                if(predicate==null||predicate.matches(ContentUris.withAppendedId(COLLECTION,cur.getLong(0)).toString(),
                        name,cur.getLong(4)*1000L))selectionPage.match(cur.getPosition());
            }
            out.start=selectionPage.start;out.total=selectionPage.total;out.available=true;
            for(int i=0;i<selectionPage.count;i++){
                stop.throwIfCanceled();
                if(!cur.moveToPosition(selectionPage.positions[i]))continue;
                String name=cur.getString(1);
                if(name==null||!NAME.matcher(name).matches())continue;
                Clip clip=new Clip();
                clip.uri=ContentUris.withAppendedId(COLLECTION,cur.getLong(0));
                clip.name=name;clip.bytes=cur.isNull(2)?-1:cur.getLong(2);clip.date=cur.getLong(4)*1000;
                clip.seconds=cur.getLong(3); // milliseconds until the cursor closes
                out.rows.add(clip);
            }
        }
        try{StatFs fs=new StatFs(Environment.getExternalStorageDirectory().getPath());out.free=fs.getAvailableBytes();out.volumeTotal=fs.getTotalBytes();}
        catch(RuntimeException ignored){}
        // Close MediaStore before opening potentially slow MP4 metadata readers.
        for(Clip clip:out.rows){
            stop.throwIfCanceled();
            if(clip.seconds<=0)clip.seconds=durationMs(c,clip.uri);
            clip.durationMillis=clip.seconds;clip.seconds/=1000;
        }
        return out;
    }
}
