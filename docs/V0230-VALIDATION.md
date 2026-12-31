# 1MB Recorder v0.2.30 • build 34

Install ScreenRecorder-v0.2.30-Test.apk over v0.2.29 Test. Package com.hakunaalabs.screenrecorder.prototype.thermaltest and signing certificate match. The unsigned original-package build under continuity requires its own signing identity. Private keys are excluded.

## Settings → Advanced → Crash Recovery

One switch applies to Auto, Quality, Max and Custom. It starts on, persists between launches and is locked while a recording is starting or running. The home screen, Diagnostics and recording report identify the format. Changing the switch leaves existing files and pending recovery markers intact.

- On uses the v0.2.29 single-write fragmented MP4 path. After interruption reopen the recorder and keep the app installed until recovery finishes. The last partial fragment or queued data may be lost.
- Off routes the same encoded samples to Android MediaMuxer for a standard MP4. No new fragment marker, fragment writer or periodic recovery sync is started. Always stop normally and wait for saving to finish. An interruption before finalization can make the entire recording unusable. Earlier protected recordings still receive recovery attempts.
- Compare on the same device and workload before drawing conclusions about gaming performance. The switch does not change encoder targets or generate frames.

## Source and validation

Use RecorderStudio, SDK 36, build tools 36.0.0 and JDK 21 with JAVA_HOME and ANDROID_HOME set. Run bash tools/build_preview.sh. For checks set RECORDER_CLASSES to the generated classes directory. See START-HERE-0229.md for the original fragment implementation. Historical files describe earlier builds.

This version ran python3 tools/integration229.py for both paths with Android API test doubles, python3 tools/check_ui940.py, bash tools/check_settings935.sh, python3 tools/check_baseline929.py, bash tools/stress229.sh, python3 tools/restore228.py and bash tools/check_device_metrics.sh. See verification for results. The earlier full regression and real encoded fragment test logs remain under verification-v0.2.29.

Physical Android UI, installation, actual platform MediaMuxer output, OEM crash behavior and performance differences remain unverified. Before release check each mode, reboot persistence, switching after a crash, audio and rotation, playback and seeking, long captures and gaming frame times with both settings.
