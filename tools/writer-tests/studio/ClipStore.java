package com.hakunaalabs.screenrecorder.prototype;
import android.media.*;
import android.content.*;
public class ClipStore {
    public final MediaMuxer mux=new MediaMuxer();
    boolean full,failOpen,failPublish,published,discarded,closed,recovery;
    ClipStore(Context c){}
    ClipStore(Context c,boolean temporary){}
    MediaMuxer open(){if(failOpen)throw new IllegalStateException();return mux;}
    boolean lowSpace(){return full;}
    void publish(){if(failPublish)throw new IllegalStateException();published=true;}
    void discard(){discarded=true;close();}
    void close(){closed=true;}
    String recoverLater(){recovery=true;return "Retry publication";}
}
