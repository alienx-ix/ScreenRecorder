# v0.2.46 • Capture boundaries and idle recording

## Scope

Auto, Quality, Max, Custom, bitrate selection, encoder configuration and the GPU submission path are unchanged. No repeated pictures, interpolation or re-encoding is used. The path for standard MP4 still uses Android MediaMuxer. The new crash checkpoints and the track timebase apply to fragmented MP4 with Crash Recovery enabled.

### 1. Stop boundaries

RecorderService freezes the active clock at the first stop request. Policy.explicitEnd separates a known end of capture from the success label. Writer receives the active duration on user stop, system projection termination, service shutdown, benchmark completion and controlled heat stops. A later drain or audio cleanup failure can still be reported as partial. Unknown encoder failures do not imply a valid last image until shutdown.

The Writer / MovieSink test uses four synthetic buffers timed at 24,691, 252,109, 291,396 and 644,232 microseconds, followed by idle time. The audit previously measured 652,565 microseconds on Android Stop Sharing. The new header ends at 57,650,009 microseconds on all six simulated stop paths, including Android Stop Sharing, service shutdown and audio cleanup timeout. Android services and storage are test doubles.

### 2. Resume

An empty stream after resume no longer triggers the 15-second timeout. The initial sync timeout is retained. After a pause the display reattaches and the encoder still receives sync requests, which back off during silence. An old buffered picture does not count against the new segment. A continuous run of unusable new pictures can still trigger a bounded failure. Until a new sync picture arrives the previous image remains on the timeline. The notification indicates that time continues. Audio uses the pause state and its own restarted segment. The tests leave the video segment unchanged during 49 restarts for each of the three audio modes.

### 3. Recovery

When the writer is idle with a committed video fragment and a pending last duration, it alternates two 40-byte checkpoints in the reserved MP4 free space. Updates require an advance of at least two seconds on the active clock and an idle video gap of at least one second. The existing writer poll and background sync are reused. Paused time is excluded. The checkpoints carry a session token, committed end, sequence number, timestamp and checksum. Recovery selects the latest valid matching checkpoint. It cannot restore uncommitted data or infer an interval before the first valid checkpoint. Loss can exceed two seconds because polling, storage sync and power loss are independent.

A writer JVM was halted without finish and a new JVM recovered 57.5 s using a simulated active clock. A separate damaged-slot test fell back to 55 s. A stale token was rejected. A legacy recovery check preserved three old files byte for byte.

### 4. Long holds

Video media and seek index timestamps use 100,000 ticks per second. Audio and movie headers keep microseconds. Each absolute video time is rounded to the nearest 10 microseconds, with at most 5 microseconds of rounding for each supplied PTS. No accumulating per-frame drift. A single unsigned 32-bit video duration can represent about 11 h 55 min. Longer single-frame intervals remain outside this range. The composition offset is signed, so unusually reordered streams have a separate limit. A fully unchanged display is represented by duration rather than new frames.

The device clip replay preserved the 224 compressed video payloads and decoded frame hashes. The first PTS rounds to 0.024690 s. The explicit sample durations total 57.625320 s and the movie end is 57.650009 s. Normal and forced-idle writes were checked. One- and four-sample timelines spanning 10 and 80 minutes were verified. FFprobe counted one video frame in the 4,800 s independent static test and the repaired version. A stress case using a generated HEVC stream and an 80-minute gap followed by motion retained the 480 original frames and a duration of 4,804 s. The first clock conversion exposed a seek boundary off by one frame with an open GOP. The final code places the anchor a full video tick beyond the prior presentation boundary.

## Reproduction
Run from RecorderStudio with Python 3, JDK 21, FFmpeg and FFprobe with libx264 and libx265. The first test uses the specific original 640 × 1422 user recording supplied separately. The other commands generate their own data.

```sh
python3 tools/static245.py /path/to/Studio_20261231_152716_831.mp4
bash tools/idle246.sh
python3 tools/stop246.py
python3 tools/crash246.py
python3 tools/staticAudio245.py
python3 tools/longGap244.py . --stress
python3 tools/longGap244.py
python3 tools/reorder241_fallback.py
python3 tools/integration229.py
python3 tools/audio233.py
bash tools/check233.sh
bash tools/check235.sh
bash tools/check238.sh
bash tools/check239.sh
bash tools/check241.sh
bash tools/heat231.sh
```

The verification folder contains the relevant outputs, including expected injected exceptions from storage tests. The final real replay, idle and seek tests cover the last boundary changes. The old test scripts and historical reports may assume earlier package IDs, microsecond video ticks or old versions. Legacy246.java accepts copies of external completed legacy test files.

## Device checks still needed

Host tests simulate elapsed times and callback reasons. No physical Android install, actual OS kill, power loss, thermal event or extended gaming run was performed. Device lag, heat and power impact remain unmeasured. Validate each stop control with a static screen, then pause and resume into a still screen with microphone audio. Wait 30 seconds, scroll again and compare playback, audio and duration. Repeat in the original player with recovery enabled and disabled. Check one noncritical recording after an interrupted idle session. Do not uninstall or clear app data to test recovery.
