package android.media;
import java.util.*;
public class MediaFormat {
 public static final String MIMETYPE_VIDEO_AVC="video/avc",MIMETYPE_VIDEO_HEVC="video/hevc";
 public static final String KEY_WIDTH="width",KEY_HEIGHT="height",KEY_MIME="mime",KEY_FRAME_RATE="frame-rate",KEY_BIT_RATE="bitrate",KEY_COLOR_FORMAT="color-format",KEY_I_FRAME_INTERVAL="i-frame-interval",KEY_MAX_FPS_TO_ENCODER="max-fps-to-encoder",KEY_COLOR_STANDARD="color-standard",KEY_COLOR_TRANSFER="color-transfer",KEY_COLOR_RANGE="color-range",KEY_BITRATE_MODE="bitrate-mode",KEY_PROFILE="profile",KEY_MAX_B_FRAMES="max-bframes";
 public static final int COLOR_STANDARD_BT709=1,COLOR_TRANSFER_SDR_VIDEO=3,COLOR_RANGE_LIMITED=2;
 private final Map<String,Object> map=new HashMap<>();
 public static MediaFormat createVideoFormat(String mime,int w,int h){MediaFormat f=new MediaFormat();f.setString(KEY_MIME,mime);f.setInteger(KEY_WIDTH,w);f.setInteger(KEY_HEIGHT,h);return f;}
 public boolean containsKey(String k){return map.containsKey(k);}
 public int getInteger(String k){return (Integer)map.get(k);}
 public float getFloat(String k){return (Float)map.get(k);}
 public long getLong(String k){return (Long)map.get(k);}
 public String getString(String k){return (String)map.get(k);}
 public void setInteger(String k,int v){map.put(k,v);}
 public void setFloat(String k,float v){map.put(k,v);}
 public void setString(String k,String v){map.put(k,v);}
}
