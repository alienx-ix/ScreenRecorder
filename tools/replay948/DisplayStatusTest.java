package com.hakunaalabs.screenrecorder.prototype;
public final class DisplayStatusTest {
    static int count;
    static void eq(String expected,String value) {
        count++;
        if(!expected.equals(value))throw new AssertionError(expected+" != "+value);
    }
    public static void main(String[] args) {
        eq("Display · 60 Hz active / 120 Hz max",DisplayStatus948.label(60,120));
        eq("Display · 120 Hz active / 120 Hz max",DisplayStatus948.label(119.998f,120));
        eq("Display · 90 Hz active / 144 Hz max",DisplayStatus948.label(90,144));
        eq("Display · 60 Hz active / 60 Hz max",DisplayStatus948.label(59.94f,60));
        eq("Display · active unavailable / 120 Hz max",DisplayStatus948.label(Float.NaN,120));
        eq("Unavailable",DisplayStatus948.active(0));
        eq("Unavailable",DisplayStatus948.active(Float.POSITIVE_INFINITY));
        eq("Unavailable",DisplayStatus948.active(241));
        eq("144 Hz",DisplayStatus948.active(144));
        eq("Display · 120 Hz active / 120 Hz max",DisplayStatus948.label(120,60));
        System.out.println("PASS "+count+" refresh-rate display checks");
    }
}
