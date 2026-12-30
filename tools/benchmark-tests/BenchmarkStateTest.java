package com.hakunaalabs.screenrecorder.prototype;

public final class BenchmarkStateTest {
    static int checks;
    static void check(boolean condition){if(!condition)throw new AssertionError();checks++;}
    public static void main(String[] args){
        DeviceBenchmark.Run r=new DeviceBenchmark.Run(Profiles.AUTO,120);
        r.phase(DeviceBenchmark.BASELINE);
        long start=r.phaseAt;
        r.metric(start+100000L,4000000L,8333333L,0);
        check(r.baseline.count()==0); // early warm-up
        for(int i=0;i<360;i++)r.metric(start+500000000L+Math.round(i*1000000000./120),5000000L,8333333L,0);
        check(r.baseline.valid());
        long baselineFrames=r.baseline.count();
        r.phase(DeviceBenchmark.CONSENT);
        r.metric(r.phaseAt+1000000000L,5000000L,8333333L,0);
        check(r.baseline.count()==baselineFrames&&r.capture.count()==0);
        r.phase(DeviceBenchmark.CAPTURE);long cap=r.phaseAt;
        r.metric(cap-1,4000000L,8333333L,0);
        check(r.capture.count()==0); // stale baseline callback excluded
        for(int i=0;i<180;i++)r.metric(cap+500000000L+Math.round(i*1000000000./60),11000000L,8333333L,0);
        check(r.capture.valid());
        check(Policy.renderImpact(Policy.renderRetention(r.baseline.fps(),r.capture.fps()),r.capture.jank()-r.baseline.jank()));
        long captured=r.capture.count();
        r.phase(DeviceBenchmark.FINISHING);
        r.metric(r.phaseAt+1000000000L,5000000L,8333333L,0);
        check(r.capture.count()==captured);
        r.finish("finished");
        check(r.phase==DeviceBenchmark.DONE&&"finished".equals(r.report));
        System.out.println("PASS "+checks+" benchmark state checks");
    }
}
