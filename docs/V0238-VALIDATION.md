# Screen Recorder 0.2.38 Test · version code 42

Install over 0.2.37 Test. This release retains the same package com.hakunaalabs.screenrecorder.prototype.safe236, signing certificate and permissions. No signing secrets are included.

## Three targeted changes

- The crash-recovery MP4 writer retains its front sidx table. At finalization it writes an empty eight-byte free box after the indexed media. This allows FFmpeg 7.1.6 to discover intervening fragments when seeking. No additional per-frame writes or transcoding. Repair validates the media prefix and rebuilds the trailer once. The standard MP4 writer is unchanged. Existing published clips are not rewritten.
- Short sessions with two or more gaps over 100 ms no longer contribute a misleading short Auto motion sample with Smart optimize enabled. They may include still content. Existing pressure and failure handling remains active. Long-session confidence rules are retained.
- Startup display Hz no longer vetoes three-session history. The existing roughly one-second active display sample must meet 95% of target in at least eight observations and at least 90% of counted observations. Up to two leading low observations are discounted. Later low or missing readings count against eligibility. The previous motion, quality and thermal checks remain in place. No display mode is forced.

## Scope of verification

See verification for test logs and the signed APK digest. Host tests used generated media, Android test doubles and simulated timing. The seek test compares each requested frame against a decoded reference on clean and recovered H.264 and HEVC recordings with and without AAC. LongIndex238 uses synthetic key packets to exercise table capacity, not hours of actual playback. Test on the target phone and player for seeking, A/V sync, game frame pacing, heat and sustained FPS. No hardware performance gain is assumed.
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
bash tools/check238.sh
python3 tools/seek238.py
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
For baseline comparison set COMPARE_ROOT to the extracted 0.2.37 RecorderStudio absolute path and run the same compare237.py script from this version. Compare its stdout with current-plans.txt.
