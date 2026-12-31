# 1MB Recorder v0.2.35 · test build 39

The signed test APK is an update for v0.2.34 Test with the same certificate and package com.hakunaalabs.screenrecorder.prototype.thermaltest. The original package build in continuity is unsigned and requires the original signing key. No private keys are included. The earlier APK is separate. This version retains the existing synchronous drain, direct surface and GPU fallback architecture.

## Changes

- The service already samples the display after countdown. Ordinary sessions now recheck its orientation immediately after codec setup, even if that configuration failed. On a portrait/landscape change the service releases the old setup and selects again once before attaching the single projection display. A second change returns a retry message. Benchmark and thermal-limited sessions retain their bounded setup. A rotation after attachment may still cause letterboxing.
- The measured-route selector now recognizes a lower foreground rendering impact as a tie breaker. Each profile must have matching capture dimensions and target rate, valid setup and live evidence. The candidate must meet bitrate, quality ratio, cadence, tail latency and benchmark guards. The new tie breaker requires at least 1.5 percentage points less measured jank or 3 points more retention, with no regression in the other benchmark metrics. The benchmark is a proxy using the app's own foreground test. It does not measure a game's frames or wattage. Custom avoids re-ranking.
- Full microphone blocks duplicate mono into stereo without per-channel mixing. Full playback blocks use a reusable little-endian view. Mixed and incomplete blocks retain the former arithmetic. A bounded 3–14 ms wait considers queued PCM and elapsed time. The prior 7 ms retry remains available after a block interval. Pause and resume use the prior input suspension logic.
- Crash recovery ON uses a gathering write for the existing fragment header, video and audio buffers. A short write sends only the remaining bytes. A provider that rejects the write before advancing the file position falls back to sequential writes. A partial exceptional write stops safely without duplicating a prefix. The existing checksum, fragment interval, synchronization policy and standard MP4 option remain. The report includes audio waits and gathered fragment counts.
- No new user settings. No frame interpolation or synthetic frames. No new resolution, frame-rate or bitrate cuts. Existing preset pressure responses, approved lighter sessions and emergency rules still apply. Experimental system rotation and asynchronous drain are deliberately not enabled without device evidence.

## Rebuild and test

Use Linux with JDK 21, Android SDK platform 36 and build tools 36.0.0, Python 3 and FFmpeg/ffprobe with AVC and HEVC. Export JAVA_HOME and ANDROID_HOME. Put the Java tools on PATH. ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS can override default SDK paths. Run these commands from RecorderStudio.

```bash
set -e
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/verify952.sh
bash tools/heat231.sh
bash tools/check233.sh
bash tools/check234.sh
bash tools/check235.sh
python3 tools/landscape235.py
python3 tools/audio233.py
bash tools/static233.sh
bash tools/stress229.sh
python3 tools/critical232.py
python3 tools/integration229.py
bash tools/recovery228.sh
```

Local output is unsigned. A different signer requires a separate test installation. Verification logs and the signed APK digest are under verification. Older release notes and verification folders are historical.

## What the tests mean

Checks235 compares sequential and gathered writes over a 30-fragment host fixture. Video alone used 60 versus 30 FileChannel write calls. With audio the counts were 90 versus 30. The resulting media bytes matched. These are host API calls, not a count of physical flash writes, power savings or FPS gains. Audio tests compare 600 PCM blocks with the earlier mixer and simulate 150 pauses using test doubles.

No Android device or emulator was used. Real rotation timing, codec setup, microphone restart, UI, A/V sync, visual parity across encoders, heat, power consumption, storage provider behavior and game frame times require physical testing. For comparison, use matching game replays with the same brightness, refresh rate, initial thermal state, mode and actual encoder dimensions. Compare no recording, v0.2.34 and v0.2.35. Record motion FPS, p95/p99 frame gaps, game frame times, input waits, thermal changes, energy per minute and file integrity. Simulate thermal transitions without intentionally heating the device.
