# 1MB Recorder 0.9.42 · Android build 142

Install 1MB-Recorder-v0.9.42-Test.apk over the matching v0.9.41 preview without uninstalling. Both use the same test certificate and com.hakunaalabs.screenrecorder.studio.v0941. The older v0.9.40 package remains separate.

## Device status

A compact card below the recording target and above the modes shows battery temperature, thermal status and active screen refresh. Tap for a snapshot of available RAM, memory pressure, storage, battery saver, current and maximum refresh, recording target and the main selection reason. Missing readings are omitted or marked unavailable. The temperature comes from the battery, not the CPU. The card uses Android resource signals. It does not claim to measure game FPS or system CPU/GPU utilization.

The worker samples approximately every eight seconds while the recorder is foregrounded and idle. It stops scheduling work during consent and capture. Load changes can trigger another profile selection. No new permissions, continuous background service or benchmark on launch.

## Frame rate

The idle display shows an intended target. A setup trial can fail. The saved result now includes both the final encoder target and encoded FPS. Open Last recording to compare active screen Hz, video dimensions, codec, trial failures, motion timing and storage pressure. Static content can reduce encoded FPS.

- Auto compares viable faster direct HD configurations before settling for slower ones. With Smart optimize on, a bounded higher-rate attempt can precede the old HD leader on a cool device. The existing ranked fallback remains available.
- Quality retains the 60 fps ceiling. When the device advertises a lower rate, one higher-rate hardware attempt can be made at the same resolution with evidence of geometry support. If rejected, the slower profile remains available.
- Max retains Native first. To prioritize rate over native size, select Settings → Max priority → Balanced. The balanced and non-native backup rankings now compare viable faster direct HD choices. No recording is padded with synthetic frames.
- Custom preserves exact user settings. No automatic trials or preset limits are imposed on it.

An overload cap from a previous clip now lasts up to two minutes instead of fifteen. The app still honors Android thermal protection, battery saver, memory pressure, explicit Auto limits and encoder failure cooldowns. At severe heat, preset targets can be limited to 30 fps. Moderate heat, low memory or saver can limit them to 60 fps. Battery temperature alone does not impose a cap.

## Build and verification

Open RecorderStudio in Android Studio with JDK 17 and SDK 36. From that directory run gradle :app:assemblePreview :app:lintDebug :app:compileWorkContinuityJavaWithJavac using Gradle 8.13. Sign a personal build with your own certificate. No private signing keys are included. Run bash tools/verify941.sh with Android SDK, Java, Python and FFmpeg installed. See verification/ for tests and limitations. Historical files describe previous releases.

For a real phone comparison, keep room temperature and screen content similar. Record 30 seconds of steady scrolling per mode. Check the device card, saved target, motion FPS, gap p95/p99 and thermal status. Repeat while cool if the report mentions heat or a recent overload. Hardware support and real-world FPS vary by device.
