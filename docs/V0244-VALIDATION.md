# Screen Recorder v0.2.44 • 48

## What changed

The reproduction used generated 120 fps HEVC with B pictures and an 835 ms gap. In v0.2.43 FFprobe shifted 480 video timestamps by 343334 microseconds while audio stayed put. A reference picture could move the decode clock past pictures presented earlier. The original 500 ms maximum decode lead could not cover that jump.

In Fragments.java a forward step above 400 ms in reorder-capable video now starts a rolling window of 16 timestamps. It constrains the decode clock across fragment boundaries. A closed random-access point clears that window. The last packet before a jump no longer receives the whole gap as its decode duration. The writer bounds the contribution of decode catch-up to the movie's presentation end. The 16 longs add 128 bytes of timestamp storage plus array and field overhead. No queued media, new worker, re-encoding, duplicate frames or second recording write is needed.

The feature applies to fragmented MP4 with recovery enabled. Standard MP4, capture, resolution and codec selection, bitrate, mode rules, thermal policy and audio processing are unchanged. The source cannot restore motion that the phone never delivered.

## Host verification

Under RecorderStudio use JDK 21, Python 3, FFmpeg with libx264 and libx265, and FFprobe. Run these commands individually.

```sh
python3 tools/longGap244.py . --reverse
python3 tools/longGap244.py . --continuous
javac -d /tmp/stall244 $(find app/src/main/java -name Fragments.java) tools/Stalls244.java tools/Sps243.java
java -cp /tmp/stall244 com.hakunaalabs.screenrecorder.studio.Stalls244
java -cp /tmp/stall244 com.hakunaalabs.screenrecorder.studio.Sps243
python3 tools/first243_final.py
python3 tools/hard_short242.py
python3 tools/reorder241_fallback.py
bash tools/check241.sh
```

The long-gap tests compare packet bytes and per-track presentation times, monotonic decode timestamps, decoded frame hashes, duration, seeking at selected boundaries with a 2 microsecond tolerance, and four truncation positions per case. The continuous tests keep AAC running during a video-only stall. The repeated-stall test uses structural synthetic packets to exercise the real writer at 24–240 fps. It is separate from the real-media decode comparisons.

The host logs include prior regression suites from the same development cycle. The last fragment-boundary adjustment was exercised with the long-gap, continuous-audio, structural stall, SPS, integration, write-path and first-session fallback checks. The UI source test was updated to check the new version and rerun. Deliberately injected storage failures in the integration log test error handling.

## Results

All nine long-gap runs passed with 3,270 decoded frames and 36 cut points. Each compared every supplied compressed audio and video packet and its presentation timestamp. The 835 ms HEVC 120 fps cases passed with normal flushing, forced per-packet idle flushing and continuous AAC. The 56 repeated-stall schedules covered 26,040 reordered samples with no negative offsets. See verification/apk.sha256 for the separate APK digest.

## Remaining limits

FFprobe DTS values increase strictly in the long-gap checks. Nominal sample duration can still extend into the next fragment in reordered streams. The logs show overlap counts and worst microseconds under DTS ranges. A timestamp shift in the tested readers and a nominal duration overlap are different measurements. Testing cannot cover malformed encoder declarations, unbounded reordering, every player or very long gaps beyond the signed MP4 offset range.

No physical Android installation, device temperature, battery, game frame-time or microphone loopback measurement was performed. Verify on a phone with recovery enabled, HEVC and microphone audio. Record moving video, leave a static screen for several seconds, resume motion, then seek back and forth and compare a visible tap with its sound. Check the saved report for signed offsets. Repeat with pause/resume and a long game session. Recovery can only salvage complete valid fragments.
