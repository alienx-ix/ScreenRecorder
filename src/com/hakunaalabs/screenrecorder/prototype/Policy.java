package com.hakunaalabs.screenrecorder.prototype;

import java.util.*;

final class Policy {
    static int[] rates(int hz, int target) {
        int cap = Math.min(hz, target == 0 ? hz : target);
        TreeSet<Integer> choices = new TreeSet<>(Collections.reverseOrder());
        choices.add(cap);
        for (int f : new int[]{120,90,60,48,45,40,30,24}) {
            if (f <= cap && (f == 60 || f == 30 || hz % f == 0)) choices.add(f);
        }
        int[] rates = new int[choices.size()];
        int i = 0;
        for (int rate : choices) rates[i++] = rate;
        return rates;
    }

    static int aligned(int raw, int alignment) {
        return raw / Math.max(2, alignment) * Math.max(2, alignment);
    }

    static int bitrate(int w, int h, int hz, boolean hevc, boolean quality) {
        // Quality-only increase: non-quality (Smooth/Auto FPS) bitrate unchanged.
        // Quality AVC 0.147 bpp, HEVC 0.105 bpp; floor keeps small sizes sharp.
        double bits = (double)w * h * hz * (hevc ? .068 : .095) * (quality ? 1.55 : 1);
        double floor = quality ? Math.min(8000000, (double)w * h * 3.0) : 1000000;
        return (int)Math.max(floor, Math.min(bits, 50000000));
    }

    static boolean startWithoutAudio(long waitedMs, int samples, long bytes) {
        return waitedMs >= 1000 || samples >= 144 || bytes >= 4194304;
    }

    static final class Pacing {
        long frames, totalUs, intervals, gaps, worstUs, prev = -1;
        long base = Long.MAX_VALUE, highSince, peakDelay;
        boolean overloaded;
        final int fps;
        Pacing(int target) { fps = target; }
        void resetSegment() { prev = -1; base = Long.MAX_VALUE; highSince = 0; }
        void add(long pts, long nowUs) {
            frames++;
            if (prev >= 0 && pts > prev) {
                long gap = pts - prev;
                totalUs += gap;
                intervals++;
                worstUs = Math.max(gap, worstUs);
                if (gap * fps > 1500000L) gaps++;
            }
            prev = pts;
            long offset = nowUs - pts;
            base = Math.min(offset, base);
            long delay = offset - base;
            peakDelay = Math.max(peakDelay, delay);
            if (delay < 160000) highSince = 0;
            else if (highSince == 0) highSince = nowUs;
            else if (nowUs - highSince >= 2000000) overloaded = true;
        }
        boolean sustained(){
            return totalUs>=30000000L && !overloaded && fps()>=(fps*.98) && fps()<=(fps*1.02)
                    && gaps*100<=intervals && worstUs*fps<=3000000L+fps;
        }
        double fps() { return totalUs <= 0 ? 0 : intervals * 1000000.0 / totalUs; }
    }
}
