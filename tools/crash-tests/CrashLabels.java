package com.hakunaalabs.screenrecorder.prototype;

import android.app.ApplicationExitInfo;

/** Desktop check of pure exit-label mapping using the installed Android SDK jar. */
public final class CrashLabels {
    private static int count;
    private static void check(boolean value) {if(!value)throw new AssertionError();count++;}
    public static void main(String[] args){
        check(RecorderApp.exitLabel(ApplicationExitInfo.REASON_CRASH).equals("Java crash"));
        check(RecorderApp.exitLabel(ApplicationExitInfo.REASON_CRASH_NATIVE).equals("Native crash"));
        check(RecorderApp.exitLabel(ApplicationExitInfo.REASON_ANR).contains("ANR"));
        check(RecorderApp.exitLabel(ApplicationExitInfo.REASON_LOW_MEMORY).contains("low-memory"));
        check(RecorderApp.exitLabel(ApplicationExitInfo.REASON_SIGNALED).contains("signal"));
        check(RecorderApp.abnormal(ApplicationExitInfo.REASON_CRASH));
        check(RecorderApp.abnormal(ApplicationExitInfo.REASON_CRASH_NATIVE));
        check(RecorderApp.abnormal(ApplicationExitInfo.REASON_ANR));
        check(!RecorderApp.abnormal(ApplicationExitInfo.REASON_USER_REQUESTED));
        check(RecorderApp.limit("123456",3).equals("123…"));
        check(RecorderApp.limit("123",3).equals("123"));
        System.out.println("PASS "+count+" crash label checks");
    }
}
