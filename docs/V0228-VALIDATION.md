# 1MB Recorder v0.2.28 • build 32

The signed APK uses com.hakunaalabs.screenrecorder.prototype.thermaltest with the same certificate as the v0.2.27 Test APK. Install directly over that test version. The separate continuity APK is unsigned and requires the original prototype signing identity. This branch descends from the available v0.9.60 source port. No private signing keys are distributed.

## After an interruption

Open the recorder again and keep it open during recovery. Look in Movies / 1MB Recorder. Diagnostics → Recovery shows pending work. If space is low, free space and reopen. Clearing app data or uninstalling removes private recovery files.

For regular recordings, Writer starts a private journal when tracks are chosen. ReplayLog copies compressed samples on the MP4 writer thread, flushes each record to the OS and requests storage sync on the first sample and roughly every four seconds of activity. Each record has a checksum. The reader stops at a torn or damaged tail. Recovery stores codec configuration, orientation, sample timestamps and flags, then tries to rebuild the MP4 on a later app resume. On Android 10+ an owned, matching pending MediaStore entry may be reused. Successful publication normally removes the journal. Benchmarks stay temporary.

Plan for approximately twice the finished video size during recording plus at least 128 MiB of headroom. Rebuilding into another file can require additional space. The backup adds storage writes, which may increase heat, latency and power use. No guarantee of complete recovery. Crashes before track selection, writes in flight, unavailable storage, a damaged header, unsupported codecs, revoked permissions, and abrupt power loss may leave gaps or prevent recovery. Older Android versions may retain incomplete public files. Do not uninstall while recovery is pending.

## Other changes

- Resume requests fresh sync frames. Audio drops blocks while waiting for video to resume. The app warns after 2.5 seconds and ends the session after 15 seconds without sync, or after 8 seconds with at least three unusable samples. A genuinely static screen can also trigger the timeout.
- When one mixed source stops delivering, the remaining audio source can continue alone. Real microphone latency and synchronization remain device dependent.
- Severe heat interrupts tuning and performance tests. Critical heat blocks new sessions and requests stop. The temporary reduced-load recording avoids writing encoder failure and success preferences into normal profile history. Devices without usable thermal status cannot guarantee these transitions.
- Storage is checked before projection and during writing. Quality keeps its configured bitrate budget until pressure calls for adjustment. Diagnostic text separates encoded samples from game FPS.

## Build and test

Use SDK 36 with build tools 36 and JDK 21. From RecorderStudio run bash tools/build_preview.sh for an unsigned test build. Set RECORDER_CLASSES to the generated classes directory for bash tools/verify952.sh. Run bash tools/recovery228.sh with FFmpeg, FFprobe and JDK, then python3 tools/restore228.py. See verification for logs. Older version folders are historical.

The desktop process termination tests use generated H.264 and HEVC packets, synthetic audio markers and an intentionally incomplete final record. FFmpeg remux and decode are separate from the Android API simulation. The restore tests substitute Android storage, format and muxer APIs.

Before release test process termination during capture on physical devices, reopen and inspect the clip, confirm audio sync, test repeated pause and resume, static scenes, game frame times with and without recording, 30+ minute captures, thermal transitions, rotation, storage pressure, Android 7–9 storage permissions and Android 10+ pending file recovery. Do not deliberately overheat hardware. Real Android installation, sustained FPS, power use and OEM crash recovery are unverified.
