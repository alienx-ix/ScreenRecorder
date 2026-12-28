package com.hakunaalabs.screenrecorder.prototype;

/** Pure policy merged from ChatGPT Studio analysis, adapted to Alien rules. */
final class Policy {
    static boolean cleanFps(int fps, int refresh) {
        return fps > 0 && refresh > 0 && refresh % fps == 0;
    }
    static int snapClean(int wanted, int refresh, double encoderMax) {
        int cap = Math.min(wanted, refresh);
        if (encoderMax > 0) cap = Math.min(cap, (int) Math.floor(encoderMax));
        for (int f = cap; f >= 15; f--) if (cleanFps(f, refresh)) return f;
        return Math.max(15, cap);
    }
    /** Queue full: drop non-key/audio, never stop recording. Key waits briefly. */
    static boolean dropOnFull(boolean audio, boolean keyFrame) {
        return audio || !keyFrame;
    }
    static int learnLevel(int level, boolean heavy, boolean good, int goodStreak) {
        if (heavy) return Math.max(-2, level - 1);
        if (good && goodStreak >= 2) return Math.min(1, level + 1);
        return level;
    }
    static final class Pacing {
        final int fps; long frames, intervals, gaps, worstUs, totalUs, prev=-1;
        long base=Long.MAX_VALUE, highSince, peakDelayUs; boolean overloaded;
        Pacing(int fps){this.fps=Math.max(1,fps);}
        void resetSegment(){prev=-1;base=Long.MAX_VALUE;highSince=0;}
        void add(long ptsUs, long nowUs){
            frames++;
            if(prev>=0 && ptsUs>prev){long gap=ptsUs-prev;totalUs+=gap;intervals++;
                worstUs=Math.max(worstUs,gap); if(gap*fps>1500000L)gaps++;}
            prev=ptsUs;
            long offset=nowUs-ptsUs; base=Math.min(base,offset);
            long delay=offset-base; peakDelayUs=Math.max(peakDelayUs,delay);
            if(delay<160000)highSince=0;
            else if(highSince==0)highSince=nowUs;
            else if(nowUs-highSince>=2000000)overloaded=true;
        }
        double fps(){return totalUs<=0?0:intervals*1000000.0/totalUs;}
        boolean sustained(){return totalUs>=10000000L && !overloaded
            && fps()>=fps*0.92 && fps()<=fps*1.05 && gaps*20<=intervals;}
    }
}
