# 1MB Recorder v0.9.60 · build 160

Install the signed Test APK over v0.9.59 Test. The package still ends in .v0954 and the signing certificate matches. The verified APK has 176882 bytes. Its SHA-256 is in verification/apk.sha256. The unsigned .v0944 file requires the older package owner's signing key. No signing keys are included.

## Responsiveness changes

* Writer.finishWithin now wakes the queue after signaling the end of input. An idle writer previously waited for its poll timeout. The marker is never a media sample. Already queued packets still drain before finalization. Encoding policy, capture timing and the audio mixing path are unchanged.
* The recordings list runs on a dedicated executor with cancellation on pause, replacement and permission flow. Stale results cannot overwrite a newer page. The default shows three recent clips. View all has Previous and Next with up to twelve clips per page. MediaStore still enumerates matching names for the count. Fallback duration reads and row creation are restricted to the current page. Unchanged results skip rebuilding views.
* Custom checks reuse a single snapshot of previous results per pass and reload it for expiry checks. Resume avoids redundant preparation when the service just finished. Queued idle work is cancelled when leaving the activity, preserving a requested recording plan. The four modes, automatic bitrate and exact Custom choices remain as in v0.9.59.

## Verification

The desktop queue stress run saved 38400 simulated packets. StopProbe ran 15 trials per version against the same simulated muxer, after allowing the queue to idle for 20 ms. Median writer finish time was 225.929 ms in v0.9.59 and 0.558 ms in v0.9.60. Outliers reached 352.639 ms and 137.963 ms respectively. See verification/idle-comparison.log. This measures the isolated idle queue path only. Gallery tests cover 260 page and count combinations including deletions. Regression checks began before final cursor and activity changes. Focused checks ran against the final build.

Physical phone installation, MediaStore permissions and cancellation, actual recording and save latency, gameplay FPS, thermal impact, audio sync, playback, rotation, pause and resume still need device testing. No emulator, Gradle lint or production release signing was performed.

## Build

Use JDK 21 and SDK 36. Set ANDROID_HOME, ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS. In RecorderStudio run bash tools/build_preview.sh then sign separately. Set RECORDER_CLASSES to the absolute app/build/manual-preview/classes directory for bash tools/verify952.sh. The comparison helper in tools/verification-tests/StopProbe.java uses the same host stubs as tools/run_stress.py. Older documents and reports refer to their named releases.
