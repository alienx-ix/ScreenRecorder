# 1MB Recorder v0.2.29 • build 33

Install ScreenRecorder-v0.2.29-Test.apk over v0.2.28 Test. The test application ID is com.hakunaalabs.screenrecorder.prototype.thermaltest and the signing certificate matches. The continuity directory contains an unsigned original-package build requiring the original signing identity. This branch descends from the v0.9.60 port. Private keys are excluded. Treat prior version folders as history.

## Recording and recovery

New recordings use a single fragmented MP4. Encoded media goes to Movies / 1MB Recorder once. A small private preference links the destination to a per-recording identifier. There is no second full video file. Writer still returns copied packets to its bounded pool. MovieSink and Fragments batch samples on the MP4 writer thread, convert Annex B to MP4 NAL lengths, include the AVC or HEVC configuration, preserve video timestamps and carry the recorder's 48 kHz stereo AAC when available. The writer adds no synthetic video samples. It targets about 110 ms per group during steady motion and also cuts on keyframes and size limits. Periodic storage sync runs on another thread. Final indexing, duration changes and in-place recovery can update metadata.

After a crash reopen the app and keep it open until recovery finishes. Check Movies and Diagnostics → Recovery. Keep the app installed with its data intact. The reader validates the identifier and consecutive fragments with checksums. It trims an incomplete or damaged tail and rebuilds the index and duration fields in the same file. Legacy .rec files from v0.2.28 still use the previous import path. Recovery needs a valid initial header, at least one complete video fragment, usable storage and access to the destination. An app crash, encoder backlog, power loss or storage failure can cost more than one fragment. Android may expire pending files. Recovery reads the file and can take time on long clips.

## Build

From RecorderStudio set JAVA_HOME to JDK 21 and ANDROID_HOME to an Android SDK with platform 36 and build tools 36.0.0. Run bash tools/build_preview.sh. The manual build uses the Android boot class path and a JDK lambda signature for Java 8 compilation. Set RECORDER_CLASSES to the resulting classes directory for desktop checks. Sign your own build with an appropriate test key.

## Verification

- bash tools/verify952.sh runs regression, policy and simulated queue tests.
- python3 tools/test229.py uses FFmpeg and FFprobe with libx264 and libx265. Generated clips have no B-frames. Tests compare decoded video hash sequences and per-sample timestamps for fixed and variable timing, silent AAC and rotation. The subprocess exits abruptly at a known sample and fresh processes repair the MP4.
- bash tools/stress229.sh checks media byte counts at four synthetic rates and repeated repairs at different truncation offsets. These rates describe input data.
- python3 tools/integration229.py runs Writer and MovieSink with simulated Android storage. python3 tools/restore228.py checks legacy import with mock APIs. Logs are in verification.
- Test results are from a desktop. Physical Android installation, real gaming latency, sustained capture rate, CPU and battery load, MediaStore interruption recovery, audible sync, vendor-specific codec configuration, reordered frames and third-party editor compatibility remain unverified. Some players have limited fragmented MP4 seeking support. The optional seek index is bounded to 5,400 entries. Test long captures, static scenes, pause and resume, low storage and force-stop on test phones before release.
