# Screen Recorder 0.2.36 Test · build 40

This test package com.hakunaalabs.screenrecorder.prototype.safe236 installs alongside 0.2.35. It has a separate signing certificate and starts with fresh permissions, preferences and measurement history. Keep the previous app installed. Do not run both recorders at once.

## Scope

- A previous recording could cap Auto resolution even with Smart optimize disabled. FPS and resolution now use the same two-minute pressure eligibility check. Live resource limits and manual selection remain in effect.
- A temporary resolution ceiling can now appear in the existing Device Status explanation. The home preview refreshes on the first eligible status poll after pressure expiry, replacing repeated 30-second planning while the limit is active. Cached plans also distinguish active and expired pressure at capture start.
- Virtual display nominal Hz is a report field. After initial sampling, the drain loop polls it at five-second intervals. Short nominal changes might be missed. Panel sampling and motion windows stay at one second. No change to encoder configuration, bitrate, frame deadlines, audio, muxing, recovery, rotation or thermal rules. Critical heat still requires explicit one-session 30 fps approval.

## Validation

Host logs are in verification. The APK digest is in verification/apk.sha256. No phone benchmark was performed. For a fair comparison use the same display settings and bright moving content, codec, resolution, FPS, audio and starting heat in both builds. Compare 60 seconds of continuous scrolling and a sustained game replay. Check encoded motion rate, p95/p99 gaps, game responsiveness, A/V sync and saved dimensions. Use simulated heat tests only.

## Rebuild and test

Use Linux with JDK 21, Android SDK platform 36 and build tools 36.0.0, Python 3 and FFmpeg/ffprobe with AVC and HEVC. Export JAVA_HOME and ANDROID_HOME. Put the Java tools on PATH. ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS can override default SDK paths. Run these commands from RecorderStudio.

```bash
set -e
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/verify952.sh
python3 tools/check236.py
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
