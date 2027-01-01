package com.hakunaalabs.screenrecorder.studio;
import android.media.*;
import android.content.*;
public class ClipStore {
    boolean replacementPending269,journalOK=true,journaled;
    boolean journalFinished266(){journaled=true;return journalOK;}
    Context context;boolean temporary;
    public final MovieSink mux=new MovieSink();
    boolean full,failOpen,failPublish,published,discarded,closed,recovery;
    ClipStore(Context c){}
    ClipStore(Context c,boolean temporary){context=c;this.temporary=temporary;}
    MovieSink output(int rate){if(failOpen)throw new IllegalStateException();return mux;}
    boolean lowSpace(){return full;}
    void publish(){if(failPublish)throw new IllegalStateException();published=true;}
    void discard(){discarded=true;close();}
    void close(){closed=true;}
    String recoverLater(){recovery=true;return "Retry publication";}
}
