package android.media;
import java.util.*;
import android.util.Range;
public class MediaCodecInfo {
 public static boolean dual957,softwareOnly259; public static int nativeRate,hdRate,smallRate,portraitLimit;
 public static int maxWidth=2400;
 public static double measured;
 public boolean isHardwareAccelerated(){return !softwareOnly259;}
 public boolean isSoftwareOnly(){return softwareOnly259;}
 public boolean isEncoder(){return true;}
 public boolean isAlias(){return false;}
 public boolean isVendor(){return true;}
 public String getName(){return softwareOnly259?"omx.google.avc.encoder":"test.hw.avc";}
 public String[] getSupportedTypes(){return dual957?new String[]{"video/avc","video/hevc"}:new String[]{"video/avc"};}
 public CodecCapabilities getCapabilitiesForType(String s){return new CodecCapabilities();}
 public static class CodecCapabilities {
  public static final int COLOR_FormatSurface=1;
  public int[] colorFormats={1};
  public CodecProfileLevel[] profileLevels={};
  public EncoderCapabilities getEncoderCapabilities(){return new EncoderCapabilities();}
  public VideoCapabilities getVideoCapabilities(){return new VideoCapabilities();}
 }
 public static class EncoderCapabilities{
  public static final int BITRATE_MODE_CBR=2,BITRATE_MODE_VBR=1;
  public boolean isBitrateModeSupported(int m){return true;}
 }
 public static class CodecProfileLevel{
  public int profile; public static final int AVCProfileHigh=8,HEVCProfileMain=1;
 }
 public static class VideoCapabilities{
  public static class PerformancePoint{
   public PerformancePoint(int w,int h,int r){}
   public boolean covers(PerformancePoint p){return false;}
  }
  public int getWidthAlignment(){return 2;}
  public int getHeightAlignment(){return 2;}
  public Range<Integer> getBitrateRange(){return new Range<>(1,160000000);}
  public Range<Integer> getSupportedWidths(){return new Range<>(2,maxWidth);}
  public Range<Integer> getSupportedHeights(){return new Range<>(2,portraitLimit);}
  public boolean isSizeSupported(int w,int h){return h<=portraitLimit&&w<=maxWidth;}
  public boolean areSizeAndRateSupported(int w,int h,double fps){return isSizeSupported(w,h)&&fps<=(Math.min(w,h)>720?nativeRate:Math.min(w,h)==720?hdRate:smallRate);}
  public Range<Double> getAchievableFrameRatesFor(int w,int h){return measured>0?new Range<>(measured,measured):null;}
  public List<PerformancePoint> getSupportedPerformancePoints(){return null;}
 }
}
