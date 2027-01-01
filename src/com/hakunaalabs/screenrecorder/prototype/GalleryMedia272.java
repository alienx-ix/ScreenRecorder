package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.util.Locale;

/** Only used on visible recording-library pages. All operations are read-only.
 * v0.2.90 (Alien): thumbnail request raised 256x192 -> 512x640 so the
 * 100x76dp card (about 275x209px on Alien phone, portrait video) is
 * downscaled sharp instead of upscaled blurry. Visible page only. */
final class GalleryMedia272 {
    static final int MAX_W=512,MAX_H=640;
    static final class Info{
        Bitmap image;long durationMs,samples;
        int width,height;
        String quality(){return width>0&&height>0?Math.min(width,height)+"p":"Resolution unavailable";}
        String fps(){
            if(samples<=0||durationMs<=0)return "FPS unavailable";
            double fps=samples*1000.0/durationMs;
            return Double.isFinite(fps)&&fps>0&&fps<=1000?String.format(Locale.getDefault(),"%.1f fps",fps):"FPS unavailable";
        }
    }
    private static long number(MediaMetadataRetriever r,int key){
        try{String s=r.extractMetadata(key);return s==null?0:Math.max(0,Long.parseLong(s));}
        catch(RuntimeException ignored){return 0;}
    }
    static Info read(Context c,Uri uri,long duration,CancellationSignal signal){
        Info info=new Info();info.durationMs=duration;
        try{
            signal.throwIfCanceled();
            ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(uri,"r",signal);
            if(fd!=null)try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
                Mp4Facts272.Facts m=Mp4Facts272.read(in.getChannel(),350000000L,signal::isCanceled);
                info.width=m.width;info.height=m.height;info.samples=m.samples;
                if(m.durationMs>0)info.durationMs=m.durationMs;
            }
        }catch(IOException|RuntimeException unavailable){}
        signal.throwIfCanceled();
        // Platform fallback only when container facts couldn't be established.
        if(info.width<=0||info.height<=0||info.durationMs<=0||info.samples<=0){
            MediaMetadataRetriever r=new MediaMetadataRetriever();
            try{
                r.setDataSource(c,uri);
                if(info.width<=0)info.width=(int)Math.min(Integer.MAX_VALUE,number(r,MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                if(info.height<=0)info.height=(int)Math.min(Integer.MAX_VALUE,number(r,MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                if(info.durationMs<=0)info.durationMs=number(r,MediaMetadataRetriever.METADATA_KEY_DURATION);
                if(info.samples<=0&&Build.VERSION.SDK_INT>=28)info.samples=number(r,MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT);
            }catch(RuntimeException unavailable){}
            finally{try{r.release();}catch(Exception ignored){}}
        }
        signal.throwIfCanceled();
        try{
            Bitmap b=Build.VERSION.SDK_INT>=29?Api29.thumbnail(c,uri,signal):
                MediaStore.Video.Thumbnails.getThumbnail(c.getContentResolver(),ContentUris.parseId(uri),MediaStore.Video.Thumbnails.MINI_KIND,null);
            if(b!=null){
                float scale=Math.min(1f,Math.min((float)MAX_W/b.getWidth(),(float)MAX_H/b.getHeight()));
                info.image=scale<1?Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*scale)),Math.max(1,Math.round(b.getHeight()*scale)),true):b;
            }
        }catch(IOException|RuntimeException|OutOfMemoryError unavailable){}
        signal.throwIfCanceled();
        return info;
    }
    private static final class Api29{
        static Bitmap thumbnail(Context c,Uri uri,CancellationSignal signal)throws IOException{
            return c.getContentResolver().loadThumbnail(uri,new android.util.Size(MAX_W,MAX_H),signal);
        }
    }
}
