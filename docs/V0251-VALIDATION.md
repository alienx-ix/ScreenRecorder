# ScreenRecorder v0.2.51 (55)

The supplied signed APK uses the independent test package com.hakunaalabs.screenrecorder.prototype.safe251. Install alongside the original .safe240. Settings and private history start fresh. Files in shared storage may still be visible to both apps. Keep the old app installed, particularly if a save or recovery is pending. Never run both recorders simultaneously.

The continuity directory contains an unsigned .safe240 build for the holder of the existing v0.2.50 certificate. It requires signing with that original key to update in place. Check the signer SHA-256 against 5deb1858f056be2754929de94c2ffc1decbef7aceaee1042b7c054bd82b35a4a before installation. No private keys are distributed.

## Changes

* Policy.Pacing counts intervals at least 50 ms long spanning four or more target frames directly from microsecond timestamps. This removes histogram rounding at 66,667 µs for 60 FPS. Existing recurrence and static-screen safeguards remain. This filters learning after capture. It does not replace missing video frames or manipulate timestamps.
* RecorderService applies the same Auto eligibility check to long and short evidence. Reject a compromised sample, including changed framing, nudged timestamps, absent requested audio, moderate or higher Android thermal status, interrupted capture or inconsistent output. Keep actual overload protection. Other modes keep their existing learning criteria.
* At 60 FPS an end-of-session warning checks eligible moving windows in all modes. Require sufficient evidence and repeated affected windows. Existing errors, audio issues, heat and other warnings take precedence. Static scenes or a single hitch are insufficient.
* No new Android permissions, dependencies or background threads. The encoder, color, resolution, bitrate settings, audio, muxing and recovery implementations are unchanged. Future automatic choices may differ because unreliable samples are excluded.

## Build and verify

Use a full JDK 21, Android SDK platform 36, build-tools 36.0.0, Python 3, Bash and FFmpeg. Set JAVA_HOME and ANDROID_HOME. Run from RecorderStudio.

```sh
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/check251.sh
python3 tools/service251.py
bash tools/verify952.sh
RECORDER_PREVIEW_PACKAGE=com.hakunaalabs.screenrecorder.prototype.safe240 bash tools/build_preview.sh /tmp/recorder251-compat
```

The default manual preview is unsigned. Use apksigner with your own test key for a new installation. The release used javac 21 and the Java 8 LambdaMetafactory signature from the installed JDK 17 ct.sym. Compare signed and unsigned payload entries separately from signature data. Verify the extracted source tree with sha256sum -c SHA256SUMS.txt from the archive root.

## Evidence

See verification251 for the new logs. The verification directory holds earlier v0.2.50 evidence and the media fixtures for Safety250 and Fuzz250Extreme. The first UI check still expected the old version string. Only its expected version was updated for the rerun. The production timing test uses synthetic timestamps and a two-choice planner. The service test exercises the extracted gate and warning logic with simulated inputs. No physical device was attached. Actual screen cadence, temperature, gaming response, picture fidelity and OEM service behavior need phone testing. For a fair comparison match the audio, screen refresh, starting heat and mode, then use the same scrolling path for three 60-second recordings and compare moving FPS, p99 interval, longest gap and saved dimensions.

The signed test APK is 230,130 bytes and verifies with APK Signature Schemes v2 and v3. Its eight payload entries matched the clean build. Checks251 passed 55,735 assertions. Service251 passed 16,404 combinations and priority checks. The full rerun passed including 427,604 expanded assertions. Media checks passed 72 cold seeks and eight codec/audio/color combinations. These checks cover sample integrity and metadata. They cannot establish real-world display color matching. For the final exit codes see verification251/final-status.txt and the separate check251, service251, clean and color logs.
