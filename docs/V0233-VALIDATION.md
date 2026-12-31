# 1MB Recorder v0.2.33 · build 37

The signed test APK uses com.hakunaalabs.screenrecorder.prototype.thermaltest and the same certificate as v0.2.32 Test. The unsigned prototype under continuity needs the original prototype signing key. No signing credentials are included. See verification for APK SHA-256, signature details and test output.

## Changes from v0.2.32

1. Controlled thermal stops use the active clock after confirmed codec EOS and successful drain. Interrupted streams retain conservative duration handling. A thermal stop remains separate from a user stop for learning. No additional frames are synthesized.
2. Temporary Level 3 and Level 4 profiles request input rate limits across all direct encoder format variants on high-refresh Android 10+ devices. The platform may enforce lower throughput. The app cannot force a vendor encoder to comply. Saved profiles are unchanged.
3. A shared in-process thermal gate retains the emergency hold across sheet dismissal and activity recreation. Fresh readings over three seconds are required after an emergency. The gate is not persisted across process death. Level 4 still requires explicit consent for a 480p 30 fps attempt. At level 5 or higher, recording is blocked and an active capture requests stop. Cooling is recommended.
4. On pause, the audio worker releases audio inputs, discards incomplete PCM and waits. Resume reacquires inputs and reanchors timestamps. A lost source may require fallback to the remaining audio input or video only.
5. When the bounded writer pool cannot supply a packet, a single staging slot copies the compressed sample before releasing the video codec buffer. The drain can then wait up to 1.2 seconds for FIFO space without holding that buffer. The normal path keeps the existing single queue copy. Extra memory is allocated only on congestion, bounded to one packet up to 16 MiB. Long storage stalls can still interrupt a recording. Reports include the staged packet count.
6. Fragment repair reports per-file CRC scan progress. Android 10+ allows a new session during the scan using a snapshot of pending files. Repair yields at roughly 1 MiB intervals while recording and resumes after the service finishes. Startup checks, older filesystem paths and legacy journal imports can still block. Tiny verified owned pending MediaStore rows can now be cleaned up. Full integrity checking remains enabled.

Auto can prefer a measured direct hardware route over an equivalent GPU rotation route with the same dimensions, rate and codec, no lower bitrate or quality ratio, and suitable cadence and game-impact evidence. Active video capture keeps the fast dequeue path. Sustained idle, paused, countdown and empty writer loops wake less often. The queue still wakes immediately on packet arrival. Existing mode and optional crash recovery controls remain.

## Rebuild

In RecorderStudio use JDK 21, Android platform 36 and Android build tools 36.0.0. Set JAVA_HOME, ANDROID_HOME and PATH for the JDK. Alternatively set ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS explicitly. Run these commands from RecorderStudio on Linux.

```bash
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/verify952.sh
bash tools/heat231.sh
bash tools/check233.sh
python3 tools/audio233.py
bash tools/static233.sh
bash tools/stress229.sh
python3 tools/critical232.py
python3 tools/integration229.py
bash tools/recovery228.sh
```

The script builds an unsigned APK. Sign locally with your own test key for a separate installation. Testing additionally uses Python 3, FFmpeg and ffprobe with AVC/HEVC support. Historical files and directories refer to their own versions.

## Host verification

- 383 thermal checks and 190 setup checks including reduced-profile input caps. Shared gate, missing data, stop, EOS and quality guard cases passed.
- 31 frames across one second of movement followed by a static tail were finalized at ten seconds. FFprobe reported 10.000000 seconds and 31 decoded frames for both H.264 and HEVC. The stop decision, file timing and playback duration were tested in separate host harnesses.
- Instrumented audio doubles exercised 50 pauses per mode, 49 resumes per mode and stop while paused. No reads after suspension. PCM timestamps increased.
- Writer simulation kept data at 100 and 400 ms stalls and finalized the available prefix on a persistent 1,450 ms stall. Simulated 20 Mbps packet tests passed at 60/120/144/240 fps. These test file writing, not live capture throughput.
- Recovery checks exercised interrupted CRC scanning, snapshot isolation, mock ownership, 480 truncation offsets, software decode and frame hashes. Each synthetic codec run recovered 65 of 67 packets after abrupt termination and 61 of 67 after a torn or damaged tail. Actual losses can differ.

## Device verification still required

No Android hardware or emulator was used. Actual game frame times, latency, power, temperature, sustained FPS, UI, vendor encoder behavior, audio synchronization, emergency shutdown survival and concurrent MediaStore behavior need physical testing. Compare against v0.2.32 on matched game replays with identical brightness, resolution, refresh and audio. Use simulated thermal state changes rather than heating the device. Check long recordings and interrupted recovery with a new session. Check microphone, playback, headset changes and Bluetooth across pause and resume. No zero-lag, complete crash survival or energy savings guarantee.
