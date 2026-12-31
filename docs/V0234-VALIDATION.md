# 1MB Recorder v0.2.34 · build 38

ScreenRecorder-v0.2.34-Test.apk is a signed update for the v0.2.33 Test package com.hakunaalabs.screenrecorder.prototype.thermaltest. The unsigned original-package variant under continuity requires the original prototype key. Signing keys are excluded.

## Changes and scope

- Auto, Quality and Max can compare recent moving clips when optimization is enabled. Save moving-window p95 and p99 gaps under the existing exact profile key. Only consider a direct hardware candidate in the existing permitted list with the same dimensions and target rate, non-decreasing requested bitrate and quality ratio, equal or higher measured motion FPS and stability, and no worse measured gaps. Respect explicit encoder preferences, setup failures and benchmark evidence. Require meaningful timing improvement for a direct-to-direct change. Keep the prior candidate for setup fallback. Discovery and explicit trial leaders retain their existing order. Custom bypasses this new ranking. Existing preset selection, protective load responses and emergency limits still apply.
- Auto GPU capture now releases the output slot before recording timing statistics, like the other hardware paths. No added screen readback or duplicate frames.
- On supported Android 11+ devices a 10-second thermal forecast is sampled off the encoder thread, about every 12 seconds during ordinary active capture. Two readings at or above 0.85 or one at or above 1.0 trigger a conservative warning state. Below 0.75 clears it. Invalid readings fall back to thermal status. This reduces optional virtual-display sampling and defers speculative Auto trials for two minutes in this process. It never changes the live FPS or bitrate on its own. Existing thermal stop, notification and permission logic remains in force.
- Fragmented MP4 converts short Annex B prefixes with one backwards expansion and a reusable array of offsets. Packet order, timestamps, single payload write and CRC recovery are preserved. Standard MP4 remains available.
- The recording dial batches its 72 markings in two draw calls. Avoid unnecessary banner, card, text and dial redraws. Show recovery activity when recording is blocked. Disable repeat stop while saving. Gallery rows expand with larger text. Existing four modes and automatic bitrate remain.

The v0.2.33 source and APK are separately preserved. The in-app fallback uses the previous selection and drain mechanisms. There is no bundled second APK or live codec swap.

## Build and repeat checks

Use Linux, JDK 21, Android SDK platform 36 and build tools 36.0.0, Python 3 and FFmpeg with ffprobe, H.264 and HEVC. Set JAVA_HOME and ANDROID_HOME, and include Java on PATH. ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS may override SDK defaults. From RecorderStudio run the following.

```bash
set -e
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/verify952.sh
bash tools/check234.sh
bash tools/check233.sh
bash tools/heat231.sh
python3 tools/audio233.py
bash tools/static233.sh
bash tools/stress229.sh
python3 tools/critical232.py
python3 tools/integration229.py
bash tools/recovery228.sh
```

The local build is unsigned. Use your own key for a separate test installation. Current logs, package details and APK digest are in verification. Older documents describe earlier versions.

## Verification limits

Policy and container tests ran on a host JVM. Android storage, audio and encoder tests use test doubles. UI tests check source and state transitions. No Android phone or emulator was used. The 100,000 comparisons are randomized policy cases. The 2,400 packet tests compare payload bytes. Neither is a hardware FPS benchmark. FFmpeg decode tests compare synthetic frame hashes and timestamps in AVC and HEVC. Synthetic interruption tests do not guarantee recovery after shutdown.

Before release, compare matched game replays on 60, 120 and 144 Hz phones with an unrecorded baseline and both test builds. Hold brightness, actual refresh rate, game detail, recording settings and initial thermal conditions constant. Compare game frame-time tails, output cadence, decoded detail, energy per minute and thermal events. Check large fonts, rotation, permissions, Bluetooth audio, long A/V sync and concurrent MediaStore recovery. Simulate thermal changes without heating hardware. Device-level speedup, image quality parity across encoders and battery savings remain unmeasured.
