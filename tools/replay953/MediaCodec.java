package android.media;
import android.view.Surface;
public class MediaCodec {
 public static final int CONFIGURE_FLAG_ENCODE=1;
 public static int mode,starts,releases;
 public static class CodecException extends IllegalStateException{public boolean isTransient(){return false;}}
 private MediaFormat request;
 public static MediaCodec createByCodecName(String name){return new MediaCodec();}
 public void configure(MediaFormat f,Surface s,MediaCrypto c,int flags){request=f;}
 public MediaFormat getInputFormat(){
  MediaFormat f=MediaFormat.createVideoFormat("video/raw",request.getInteger(MediaFormat.KEY_WIDTH),request.getInteger(MediaFormat.KEY_HEIGHT));
  f.setInteger(MediaFormat.KEY_FRAME_RATE,mode==1?30:request.getInteger(MediaFormat.KEY_FRAME_RATE));
  return f;
 }
 public MediaFormat getOutputFormat(){
  if(mode==4)throw new IllegalStateException("not yet reported");
  MediaFormat f=MediaFormat.createVideoFormat(mode==2?"video/hevc":request.getString(MediaFormat.KEY_MIME),mode==3?320:request.getInteger(MediaFormat.KEY_WIDTH),request.getInteger(MediaFormat.KEY_HEIGHT));
  f.setInteger(MediaFormat.KEY_FRAME_RATE,request.getInteger(MediaFormat.KEY_FRAME_RATE));
  f.setInteger(MediaFormat.KEY_BIT_RATE,mode==5?1000000:request.getInteger(MediaFormat.KEY_BIT_RATE));return f;
 }
 public Surface createInputSurface(){return new Surface();}
 public void start(){starts++;}
 public void stop(){}
 public void release(){releases++;}
}
