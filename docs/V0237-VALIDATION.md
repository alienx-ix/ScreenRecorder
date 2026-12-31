# Screen Recorder 0.2.37 Test · version code 41

This test APK uses the same package com.hakunaalabs.screenrecorder.prototype.safe236 and signing certificate as the supplied 0.2.36 Test build. Install over that version to retain local data. Version 0.2.35 uses a different package. Private signing material is excluded.

## Scope and tradeoffs

- At the end of recording, Smart optimize skips motion scoring for mixed sessions with at least two gaps over 100 ms and either full cadence below 85% of motion cadence or a long-gap share of at least 0.3%. This avoids treating a few smooth windows as proof of sustained performance. Stills and stalls can be indistinguishable. The full report, error handling and pressure protections remain active.
- A new tie break runs only when the existing measured selector retains the original lead. It compares three qualifying sessions per Direct hardware encoder in a rolling 30-minute window, scoped by device, display, mode, codec, dimensions, rate, bitrate, format option, audio and color. It runs after capture and at profile selection, with no additional per-frame sampling or test recording.
- The alternative needs equal or better recent cadence and p95/p99 gaps, plus at least 3% better median cadence or 10% lower median p95 or p99 gap with no median regression. These are decision thresholds, not observed phone gains. Only matching codec, bitrate, resolution, rate and format settings qualify. The previous route remains available. Custom, Smart optimize off, live resource pressure and trial leaders bypass this tie break.
- A device with a single suitable encoder or too few qualifying recordings can stay on the original selection indefinitely. No new probes, bitrate cuts, quality changes, synthetic frames, thermal exceptions or runtime encoder switches were added. Encoder output may vary by vendor.

## Validation

See verification for host tests and signing details. The cold comparison covered 1,536 simulated scenarios across orientations, four modes, refresh rates, codec offerings, load and settings. These are software checks. No Android handset was connected. For physical verification compare identical scrolling content and game replays with matching resolution, encoder, audio, brightness, refresh setting and starting heat. Compare motion FPS, p95/p99 frame gaps, interruptions, audio sync and fine text. A single FPS average does not establish unique game frames or input latency. Simulate thermal transitions without deliberately heating hardware.

## Rebuild and test

Use Linux with JDK 21, Android SDK platform 36 and build tools 36.0.0, Python 3 and FFmpeg/ffprobe with AVC and HEVC. Export JAVA_HOME and ANDROID_HOME. Put the Java tools on PATH. ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS can override default SDK paths. Run these commands from RecorderStudio.

```bash
set -e
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/verify952.sh
python3 tools/check236.py
python3 tools/check237.py
python3 tools/compare237.py > current-plans.txt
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
The preview build is unsigned. Sign it with your own test key. Signing secrets and historical APKs are excluded. Older notes and logs are historical.
For baseline comparison set COMPARE_ROOT to the extracted 0.2.36 RecorderStudio absolute path and run the same compare237.py script from this version. Compare its stdout with current-plans.txt.
