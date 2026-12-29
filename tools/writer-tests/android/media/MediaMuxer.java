package android.media;
import java.nio.*;
public class MediaMuxer {
    public int tracks,delay,failAfter=-1,orientation; public boolean failStop,allowVideoReorder;
    public boolean started,finished;
    public long[] previous={-1,-1},frames={0,0};
    public int addTrack(MediaFormat f){if(started||f==null)throw new AssertionError();return tracks++;}
    public void setOrientationHint(int degrees){if(started||tracks<1)throw new AssertionError("orientation order");orientation=degrees;}
    public void start(){if(started)throw new AssertionError();started=true;}
    public void writeSampleData(int index,ByteBuffer b,MediaCodec.BufferInfo info){
        if (!started||index<0||index>=tracks||(previous[index]>=info.presentationTimeUs && !(allowVideoReorder&&index==0&&info.size>0)))throw new AssertionError("Unordered");
        previous[index]=info.presentationTimeUs;
        if(info.size==0)return;
        if(b.get(0)!=(byte)55 || b.remaining()!=info.size)throw new AssertionError("Wrong data");
        if(frames[index]==failAfter)throw new IllegalStateException("Write fault");
        frames[index]++;
        if(delay>0)try{Thread.sleep(delay);}catch(Exception ignored){}
    }
    public void stop(){if(failStop)throw new IllegalStateException("Stop fault");finished=true;}
    public void release(){}
}
