package android.media;
public class MediaCodec {
    public static final int BUFFER_FLAG_KEY_FRAME=1,BUFFER_FLAG_CODEC_CONFIG=2,BUFFER_FLAG_END_OF_STREAM=4;
    public static class BufferInfo {
        public int size,offset,flags;
        public long presentationTimeUs;
        public void set(int o,int s,long p,int f){offset=o;size=s;presentationTimeUs=p;flags=f;}
    }
}
