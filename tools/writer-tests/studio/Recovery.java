package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.media.MediaFormat;
import java.io.*;
class Recovery {
    static boolean space(Context c,long extra){return true;}
    static class Session {
        final ReplayLog log;
        final File file;
        Session(ClipStore s,MediaFormat v,MediaFormat a,int angle)throws IOException{
            file=File.createTempFile("mock", ".rec");log=new ReplayLog(file);
        }
        void finish(boolean saved){try{log.close();}catch(IOException e){throw new AssertionError(e);}file.delete();}
    }
}
