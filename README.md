v0.2.64: UI-only professional redesign — bottom Home/Files/center Big Record/Advanced/Profile, Home no recent, estimate/temperature/storage/background, Files search/filters/Compress with Femilaa, Advanced/Profile pages, clear Pause+Stop above details, Light+Dark+System. Algorithm files unchanged from v0.2.62. Phone test owed; Partially Completed.

v0.2.62: v0.2.61 complete-source exact copy UI/algorithm/battery-reliability/Max-joint-ranking/Custom-first-frame/learning/thermal/crash-recovery/fragmented-MP4/settings/custom/report; only package prototype (install-over v0.2.50), version 0.2.62/66, label 1MB Recorder, prefs/action prototype, manual build/signing ours. No Compress-with-Femilaa button added. Source docs in docs/, tests in tools/. Phone test owed; not claimed smooth/perfect.

v0.2.50: v0.2.49 complete-source exact copy UI/algorithm/battery-reliability/estimate/custom-check/learning/thermal/crash-recovery/fragmented-MP4/timing-seek/settings/custom/report; only package prototype (install-over v0.2.45), version 0.2.50/54, label 1MB Recorder, prefs/action prototype, manual build/signing ours. No Compress-with-Femilaa button added. Source docs in docs/, tests in tools/. Phone test owed; not claimed smooth/perfect.

v0.2.45: v0.2.44 complete-source exact copy UI/algorithm/learning/thermal/crash-recovery/fragmented-MP4/timing-seek/settings/custom/report; only package prototype (install-over v0.2.36), version 0.2.45/49, label 1MB Recorder, prefs/action prototype, manual build/signing ours. No Compress-with-Femilaa button added. Source docs in docs/, tests in tools/. Phone test owed; not claimed smooth/perfect.

v0.2.36: v0.2.35 complete-source exact copy UI/algorithm/measured-route/foreground-impact/rotation-recheck/thermal/crash-recovery/settings/custom/report; only package prototype (install-over v0.2.34), version 0.2.36/40, label 1MB Recorder, prefs/action prototype, manual build/signing ours. No Compress-with-Femilaa button added. Source docs in docs/, tests in tools/. Phone test owed; not claimed smooth/perfect.

v0.2.34: v0.2.33 complete-source exact copy UI/algorithm/thermal-consent/crash-recovery/fragmented-MP4/settings/custom/report; only package prototype (install-over v0.2.26), version 0.2.34/38, label 1MB Recorder, prefs/action prototype, manual build/signing ours. No Compress-with-Femilaa button added. Source docs in docs/, tests in tools/. Phone test owed; not claimed smooth/perfect.

v0.2.26: ChatGPT v0.9.60 exact copy UI/algorithm/modes/settings/custom/report; only package prototype (install-over v0.2.25), version 0.2.26/30, prefs/action rename, manual build/signing ours. Auto/Quality/Max/Custom, minimum-60 hardware-only. Phone test owed; not claimed smooth.

v0.2.25 Smooth excellent fix: size floor (sub-640 FPS-band penalty, 480 only strong live proof/fallback), 640/720 preference on small band diff, steady capped larger size first, balanced Smooth bitrate AVC 0.115/HEVC 0.08 bpp, honest best-3s vs full-clip average label, droppedNonKey in summary+report, learning decay 10-30min. Base ChatGPT v0.9.12 UI/algorithm via v0.2.24. Phone test owed; not claimed smooth.
v0.2.24 ultra smooth: ChatGPT v0.9.12 exact base UI/algorithm, only version/package ours. Ranked ideas: proven direct 640 HEVC preference in Smooth, lean Smooth >60fps bitrate (AVC 0.10/HEVC 0.07 bpp), steady-divisor fallback learning after uneven cadence, writer drop-nonkey in Smooth instead of blocking, Smooth AAC 128kbps, thermal early gentle step (moderate=90% bitrate), Smooth I-frame 4s. Other modes/UI unchanged. Phone test owed; not claimed smooth.

v0.2.23 quality fix: Quality bitrate up (AVC 0.147/HEVC 0.105 bpp, floor), exact full size before alignment shrink, HEVC preferred in Quality Auto, BT.709 limited colour, 1s keyframe, gentler heat bitrate steps protecting FPS. FPS/UI/modes/settings unchanged.

v0.2.23: ChatGPT all ideas used (Smooth max refresh 720, Auto learning, Quality 1080@60, Custom/settings sheet, writer pool, pacing, report, tests, audio choices); only version 0.2.23 and our package changed.

# 1MB Recorder • 0.2.23

A self-contained Android screen recorder rebuilt from the behavior of the supplied v0.2.21 APK. This is an independent project. It has its own application ID, `com.hakunaalabs.screenrecorder.prototype`, installing over v0.2.21.

## Try it

Use **Smooth** to target the display's active refresh rate at up to a 720-pixel short edge. Keep **Audio** off for the first comparison. Tap the red button, accept Android's capture prompt, then switch to the desired app during the countdown. The notification and the recorder both have pause, resume and stop controls. If notifications are disabled, return to the app for controls.

| Mode | Behavior |
| --- | --- |
| Smooth | Requests the active display rate and tries smaller aligned frames before reducing FPS on comparable encoders. |
| Auto | Starts at up to 720p and 60 FPS. Can reuse a higher target after two qualifying Smooth sessions in the same configuration. Tries a smaller picture after sustained pressure. |
| Quality | Requests up to 1080p at 60 FPS with a higher bitrate target. |
| Custom | Offers resolution, frame rate and AVC or HEVC preferences. Actual dimensions and rate depend on support. |

Tap the sliders for settings. Change audio on the home screen. Android 10 or later allows device audio capture for eligible apps. Some apps disable it and protected content can be blank. Device audio and microphone require Android audio permission. Android 7–9 also require storage access. Videos are saved in Movies / 1MB Recorder. Only Studio recordings are listed. Tap a recording to open it, or use the menu for sharing and deletion.

The session report shows encoded timing, gap counts, audio and video samples, write delay and resume skips. A stationary screen can produce few samples. A high encoded FPS alone cannot prove that every frame has a new image or that the game maintained its frame rate.

## Build from source

Open this directory in Android Studio. Use JDK 17, Android SDK Platform 36 and Build Tools 36.0.0. Gradle 8.13 is pinned by the included wrapper. Its first run downloads the build dependencies. The APK has no internet permission, analytics SDK or third-party runtime libraries.

On Windows run `gradlew.bat :app:assembleDebug`. On Linux or macOS run `./gradlew :app:assembleDebug`. The result is in `app/build/outputs/apk/debug/`. For release packaging, run `:app:assembleRelease` and sign the output with your own release key. Keep that key outside source control. No signing credentials are included here.

The supplied APK uses a separate test certificate. Builds made with a different key cannot upgrade it in place. Use another application ID for side-by-side testing of your own build, or back up recordings and remove only the test build before switching certificates.

## Engine

- `Profiles.java` checks hardware, surface input, dimensions, frame rate, alignment and bitrate before opening a component by name. Software AVC is limited to a 480-pixel short side and 30 FPS when the device exposes no eligible hardware profile.
- `RecorderService.java` runs a foreground session with one MediaProjection virtual display and a MediaCodec input surface. It drains video on a worker thread. Resume requests a sync frame. Relative backlog informs thermal and load control. It does not discard a GOP simply because a timestamp has a large constant offset.
- `Writer.java` serializes MP4 writes on a separate worker using pooled compressed packets. The limits are 192 active packets and 8 MiB of managed packet capacity. The startup audio wait ends after one second, 144 packets or 4 MiB, whichever comes first, once video format is available. This memory budget is separate from APK size.
- `AudioWorker.java` captures PCM and encodes stereo AAC at 48 kHz. When both inputs are enabled it mixes device and microphone audio. If sound is unavailable, the app can continue video-only.
- `ClipStore.java` writes directly to a pending MediaStore entry on Android 10+. Older versions use the public Movies directory. Avoid rotating during a session. The encoded frame dimensions remain fixed until stop.

## Verification

Run the policy checks with a JDK from this directory.

```sh
mkdir -p checks
P=com/hakunaalabs/screenrecorder/studio
javac -d checks app/src/main/java/$P/Policy.java app/src/test/java/$P/PolicyTest.java
java -cp checks com.hakunaalabs.screenrecorder.prototype.PolicyTest
```

To inspect an MP4 on a computer with Python and FFprobe, run `python tools/check_mp4.py recording.mp4 --fps 60`. Use the actual target. Check a continuous-motion interval separately from pauses, launchers and static screens.

Before a public release, compare a repeatable game scene with and without recording on physical phones at 60, 90 and 120 Hz. Check game frame times, visible motion, microphone sync after multiple pauses, device audio policy, gallery playback, thermal behavior over 10 minutes, storage exhaustion and stopping through Android's system screen-sharing control. The target rate is a request. No phone performance or zero-lag guarantee is implied.

To run both the 42 policy checks and the six MP4 writer simulations, put JDK 17 on your PATH and run `python tools/run_checks.py`. The writer simulations use stand-ins for Android classes under `tools/writer-tests`. These files are excluded from the Android application. They cover video alone, mixed audio and video, delayed audio, empty output, startup timeout and the memory limit.

### Test coverage for this build

The recording engine produced a playable 85.376-second H.264 MP4 at 480 × 986 on an Android 7.1 x86 emulator. The test exercised start, pause, resume and stop with audio off. The MP4 contained 141 encoded frames and decoded through the end. The mostly stationary screen and software-only encoder yielded about 1.65 frames per second. These measurements do not establish performance for games. The gallery and permission handling were refined after the capture test. Android 15 emulator system restarts prevented a complete second recording test. Physical-device frame pacing, audio and extended recording tests are outstanding.
