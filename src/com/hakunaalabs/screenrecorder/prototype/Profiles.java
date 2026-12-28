package com.hakunaalabs.screenrecorder.prototype;

import android.content.*;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.media.*;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.*;
import java.util.*;
import static android.media.MediaFormat.*;

final class Profiles {
    static final int AUTO=0, SMOOTH=1, QUALITY=2, CUSTOM=3;
    static final String[] MODES={"Auto","Smooth","Quality","Custom"};
    static final String[] SOUNDS={"Off","Microphone","Device audio","Device + mic"};
    static final String[] CODECS={"Auto","H.264","HEVC"};
    static final int[] SIZES={480,640,720,960,1080,1440};
    static final int[] RATES={30,45,60,90,120,144,0};

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("screen_recorder_prefs",Context.MODE_PRIVATE);
    }
    static final class Settings {
        int mode, side, fps, audio, codec, delay;
        Settings(Context c) {
            SharedPreferences p=prefs(c);
            mode=p.getInt("mode",SMOOTH); audio=p.getInt("audio",0); delay=p.getInt("delay",3);
            codec=p.getInt("codec",0); side=p.getInt("side",720); fps=p.getInt("fps",0);
        }
        void save(Context c) {
            prefs(c).edit().putInt("mode",mode).putInt("audio",audio).putInt("delay",delay)
                    .putInt("codec",codec).putInt("side",side).putInt("fps",fps).apply();
        }
        void preset(int index) {
            mode=index;
            if (index!=CUSTOM) {
                side=index==QUALITY?1080:720;
                fps=index==SMOOTH?0:60;
                codec=0;
            }
        }
        boolean mic() {return (audio&1)!=0;}
    }

    static final class Screen {
        final int width,height,dpi,hz;
        Screen(Context c) {
            Display d=((DisplayManager)c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(0);
            DisplayMetrics m=new DisplayMetrics();
            d.getRealMetrics(m);
            int w=m.widthPixels, h=m.heightPixels;
            if (Build.VERSION.SDK_INT>=30 && c instanceof android.app.Activity) {
                Rect b=((WindowManager)c.getSystemService(Context.WINDOW_SERVICE)).getMaximumWindowMetrics().getBounds();
                w=b.width(); h=b.height();
            }
            width=w; height=h; dpi=m.densityDpi;
            int refresh=Math.round(d.getRefreshRate());
            hz=refresh>=24 && refresh<=240 ? refresh:60;
        }
        String key(Settings s) {
            return "safe."+Build.FINGERPRINT+"."+width+"."+height+"."+hz+"."+s.audio;
        }
    }

    static int requested(Context c, Settings s, Screen screen) {
        if(s.mode!=AUTO) return s.fps;
        String k=screen.key(s);
        if(prefs(c).getBoolean(k,false))return 60;
        return Math.max(60,prefs(c).getInt(k+".fps",60));
    }
    static final class Choice {
        String name,mime;
        int w,h,rate,bits,level;
        boolean hardware,vbr,quality;
        boolean hevc(){return MIMETYPE_VIDEO_HEVC.equals(mime);}
        String description() {
            return w+" × "+h+"  ·  "+rate+" fps  ·  "+(hevc()?"HEVC":"H.264")+
                    (hardware?"":"  ·  Software");
        }
        MediaFormat format(int displayHz,boolean extra) {
            MediaFormat f=createVideoFormat(mime,w,h);
            f.setInteger(KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(KEY_BIT_RATE,bits);
            f.setInteger(KEY_FRAME_RATE,rate);
            // Keyframe balance: Quality 1s (scene detail), others 2s (FPS/file).
            f.setInteger(KEY_I_FRAME_INTERVAL,quality?1:2);
            if (Build.VERSION.SDK_INT>=29 && displayHz>rate)
                f.setFloat(KEY_MAX_FPS_TO_ENCODER,rate);
            if(extra) {
                if (vbr) f.setInteger(KEY_BITRATE_MODE,MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
                f.setInteger(KEY_PRIORITY,0);
                f.setFloat(KEY_OPERATING_RATE,rate);
                if(Build.VERSION.SDK_INT>=29) f.setInteger(KEY_MAX_B_FRAMES,0);
                f.setLong(KEY_REPEAT_PREVIOUS_FRAME_AFTER,500000L);
                // BT.709 limited colour; extra-only so minimal fallback stays clean.
                f.setInteger(KEY_COLOR_STANDARD,COLOR_STANDARD_BT709);
                f.setInteger(KEY_COLOR_RANGE,COLOR_RANGE_LIMITED);
                f.setInteger(KEY_COLOR_TRANSFER,COLOR_TRANSFER_SDR_VIDEO);
            }
            return f;
        }
    }
    static boolean hardware(MediaCodecInfo i) {
        if (Build.VERSION.SDK_INT>=29) return i.isHardwareAccelerated() && !i.isSoftwareOnly();
        String n=i.getName().toLowerCase(Locale.ROOT);
        return !n.startsWith("omx.google.") && !n.startsWith("c2.android.") &&
                !n.startsWith("c2.google.") && !n.contains(".sw.") && !n.contains("ffmpeg");
    }
    static int confidence(MediaCodecInfo.VideoCapabilities v,int w,int h,int fps) {
        if (Build.VERSION.SDK_INT>=29) try {
            List<MediaCodecInfo.VideoCapabilities.PerformancePoint> pts=v.getSupportedPerformancePoints();
            if(pts!=null) {
                MediaCodecInfo.VideoCapabilities.PerformancePoint goal=
                        new MediaCodecInfo.VideoCapabilities.PerformancePoint(w,h,fps);
                for(MediaCodecInfo.VideoCapabilities.PerformancePoint point:pts)
                    if(point.covers(goal))return 2;
            }
        } catch(RuntimeException ignored){}
        try {
            android.util.Range<Double> r=v.getAchievableFrameRatesFor(w,h);
            if(r!=null)return r.getUpper()+.5>=fps?1:-1;
        }catch(RuntimeException ignored){}
        return 0;
    }

    static List<Choice> list(Context c, Settings s, Screen screen) {
        List<Choice> hard=new ArrayList<>(),soft=new ArrayList<>();
        boolean lighter=s.mode==AUTO && prefs(c).getBoolean(screen.key(s),false);
        int maxSide=lighter?640:s.side;
        int target=requested(c,s,screen);
        int nativeSide=Math.min(screen.width,screen.height);
        for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if(!info.isEncoder() || (Build.VERSION.SDK_INT>=29 && info.isAlias()))continue;
            boolean hw=hardware(info);
            for(String mime:info.getSupportedTypes()) {
                boolean hevc=mime.equals(MIMETYPE_VIDEO_HEVC);
                if(!hevc && !mime.equals(MIMETYPE_VIDEO_AVC))continue;
                if(!hw && hevc) continue;
                try {
                    MediaCodecInfo.CodecCapabilities caps=info.getCapabilitiesForType(mime);
                    boolean surface=false;
                    for(int format:caps.colorFormats)
                        if(format==MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)surface=true;
                    if(!surface)continue;
                    MediaCodecInfo.VideoCapabilities v=caps.getVideoCapabilities();
                    if(v==null)continue;
                    for(int side:SIZES) {
                        if (side>maxSide || (side>nativeSide && side>480) || (!hw&&side>480)) continue;
                        double scale=Math.min(1.0,side/(double)nativeSide);
                        int rawW=(int)Math.round(screen.width*scale);
                        int rawH=(int)Math.round(screen.height*scale);
                        // Exact full size first (1080x2400, not 1072): alignment
                        // shrink only when encoder rejects the exact size.
                        int w=rawW, h=rawH;
                        if(!v.isSizeSupported(w,h)) {
                            w=Policy.aligned(rawW,v.getWidthAlignment());
                            h=Policy.aligned(rawH,v.getHeightAlignment());
                        }
                        if(!v.isSizeSupported(w,h)) continue;
                        for(int rate:Policy.rates(screen.hz,hw?target:30)) {
                            if(!v.areSizeAndRateSupported(w,h,rate))continue;
                            Choice p=new Choice();
                            p.name=info.getName(); p.mime=mime; p.w=w; p.h=h; p.rate=rate;
                            p.hardware=hw; p.quality=s.mode==QUALITY; p.level=confidence(v,w,h,rate);
                            p.vbr=caps.getEncoderCapabilities().isBitrateModeSupported(
                                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
                            p.bits=v.getBitrateRange().clamp(Policy.bitrate(w,h,rate,hevc,s.mode==QUALITY));
                            (hw?hard:soft).add(p);
                        }
                    }
                }catch(RuntimeException ignored){}
            }
        }
        // Never put CPU encoders in competition with valid hardware profiles.
        List<Choice> result=hard.isEmpty()?soft:hard;
        Collections.sort(result,(a,b)-> {
            int cmp=Boolean.compare(a.level<0,b.level<0);
            if(cmp==0)cmp=Integer.compare(b.rate,a.rate);
            if(cmp==0 && s.codec!=0) cmp=Boolean.compare(a.hevc()!=(s.codec==2),b.hevc()!=(s.codec==2));
            if(cmp==0 && s.mode==QUALITY) {
                // Quality: largest exact size first, then confidence, then HEVC
                // (same quality, smaller file) when codec is Auto.
                cmp=Long.compare((long)b.w*b.h,(long)a.w*a.h);
                if(cmp==0)cmp=Integer.compare(b.level,a.level);
                if(cmp==0 && s.codec==0)cmp=Boolean.compare(b.hevc(),a.hevc());
            } else {
                if(cmp==0)cmp=Integer.compare(b.level,a.level);
                if(cmp==0)cmp=Long.compare((long)b.w*b.h,(long)a.w*a.h);
                if(cmp==0)cmp=Boolean.compare(a.hevc(),b.hevc());
            }
            return cmp;
        });
        return result;
    }
}
