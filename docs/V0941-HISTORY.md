# 1MB Recorder v0.9.41 · build 141

Based on the supplied v0.9.40 project. Install 1MB-Recorder-v0.9.41-Test.apk alongside the old app. The v0.9.40 APK has a different signing certificate. This build uses com.hakunaalabs.screenrecorder.studio.v0941 and a local test certificate. Keep your old app. Its private settings, reports, history and tuning do not transfer. Android can restrict access to clips created by the other app. Locate them in Movies / 1MB Recorder.

## Start

Choose Auto with Automatic capture method, Auto codec and Smart optimize enabled. Reopen the app and wait for the target below the record button. The target is an estimate and the saved report has the actual size, frame timing and bitrate. No capture or synthetic test runs at launch. A system screen-sharing prompt is required for recording.

- Auto balances sharpness and motion. It can now choose 864p or up to 1080p where supported. The previous adaptive lower tiers are available if HD is not usable or the device is under pressure. A legacy explicit size still takes precedence.
- Quality prioritizes high resolution up to 60 fps. At 1080 × 2400 and 60 fps its initial hardware targets are about 33.6 Mbps AVC and 24.3 Mbps HEVC, subject to codec range. The high-quality budget uses more disk space. Natural SDR is the default. Compression is lossy and wide-gamut color can vary.
- Max retains Native first and Balanced. Max can request high refresh capture but backs off under load. Encoder and display capability reports do not prove sustainable FPS.
- Custom preserves the exact settings check.

See RecorderStudio/V0941-VALIDATION.md for details and verification/ for results. The historical notes are in RecorderStudio/V0940-HISTORY.md.

## Build

Open RecorderStudio in Android Studio with JDK 17 and SDK 36. Gradle 8.13 was used for the preview. Run gradle :app:assemblePreview :app:lintDebug :app:compileWorkContinuityJavaWithJavac. Sign the unsigned preview with your own private key. No private credentials are included. The workContinuity variant retains the v0.9.40 package name and requires the matching original certificate for upgrades. Never share a private signing key in chat.

Run bash tools/verify941.sh from RecorderStudio with ANDROID_HOME set and FFmpeg, Python 3 and JDK 17 available.
