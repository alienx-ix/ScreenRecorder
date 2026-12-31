# 0.9.5 re-audit: objective device measurements

## Why another synthetic throughput score is insufficient
The user's v0.9.3 Auto session delivered 1,197 of 1,201 submitted samples,
46.7 average FPS despite a 58.9 peak, with source callback peak 116 and low
writer pressure. GPU rotation incurred additional acquire/draw work, but that
does not prove its impact on actual foreground scrolling. v0.9.4 therefore
reworked acquisition scheduling and direct-route learning. No on-device
v0.9.4 outcome was supplied; the user expressed low confidence after multiple
unverified builds. The next step is a real capture workload whose impact on
foreground rendering is measured on each target phone.

## Changes and audit of production components
| Component | Finding / action |
|---|---|
| Profiles / Policy | Added measured foreground retention, slow-frame delta and actual capture FPS per exact configuration; keyed by exact profile, maximum display refresh and audio state; expire after 30 minutes. Auto avoids demonstrated high-impact choices, Smooth prioritizes sustainable real FPS with foreground impact, Quality retains resolution-first. Hardware/display/codec capability checks and Custom exact verification preserved. Settings persistence validates enum/range/types to prevent invalid stored data from crashing pickers. |
| EncoderTune | Preflight synthetic hardware test remains useful for shape and encoder capacity, but no longer the only performance evidence. Real benchmark is separate and uses the actual recording path. |
| RecorderService | Added explicit benchmark session using normal selection, projection, encoder, GPU/direct bridge, queue and muxer, with audio off and 8-second active cutoff. Freeze metrics when ending, do not overwrite saved clip report, and stop if test page is abandoned. Repeated vendor bitrate adjustment failures are throttled then disabled after three. |
| DeviceBenchmark (new) | Baseline animation (~4.2 seconds) then explicit screen-sharing consent and actual capture of same view. Android FrameMetrics measures foreground UI cadence, p95 frame durations and slow frames. Insufficient rendering samples/excessive dropped reports cannot change learning. User can copy separate result. |
| RotateBridge | Retains 0.9.4 single EGL looper, latest-frame deadline acquisition and genuine source timestamps. No CPU pixel readback or duplicate frames. Benchmark uses it if selected, not a separate easier path. |
| Writer / ClipStore | Bounded packet pool and recoverable congestion wait preserved. Direct buffer allocation exhaustion returns controlled backpressure rather than an uncaught OOM in that allocation. Actual benchmark uses temporary cache-only MP4, inspect metadata/bytes, delete and never publish. Normal MediaStore journal unchanged. |
| AudioWorker | No change to audio mixing, timing, source permissions and video-only fallback. Benchmark intentionally excludes audio to avoid microphone capture; real audio-mode performance still requires actual game tests. |
| MainActivity / Art | In-app benchmark entry and copyable latest report. Device-specific picker, exact verification, max-FPS search, sheet height, pause, gallery and controls preserved. Benchmark draws a lightweight consistent pattern only while active. |
| RecorderApp | Previous crash journal remains. Clean only abandoned app-owned benchmark MP4 cache files on next process startup. No network permission. |

## Using the measurement
Open **Settings → Device performance check → Run device test**. Stay on the
test page and grant screen-sharing permission when requested. The benchmark
records only while the test is active; it uses a private cache file and deletes
it rather than showing it in the gallery. After baseline, the actual recorder
runs for eight seconds (or can be cancelled). Results include real foreground
frame cadence and slow-frame rates before/during capture, encoded FPS, temporary
clip size and pipeline statistics.

Valid foreground slowdown measurements change the next device-specific
preset ranking. On a harmful GPU route, the existing direct HD probe is
enabled; on a harmful direct route, that preference is removed. Measured
results do not silently change Custom or guarantee a game can render 120
unique frames. The test can be repeated in another preset to compare. The
benchmark is explicit and consented, not a hidden background recording or
repeated mandatory permission prompt.

## Limits
We do not have an attached Android device to execute this benchmark in the
current environment. The earlier software emulator's Android framework
crashed before installing the APK; previous builds' compilation and desktop
regressions did not prove actual performance. The new metric calculations, benchmark phase transitions, and synthetic 60/90/120/144 Hz capability/profile matrix are regression tested, but the benchmark's Android lifecycle,
capture path and resulting hardware performance require actual phone testing.
A built-in animation is a controlled foreground workload, not a full GPU
game or global compatibility certification. No claim that every runtime issue
is resolved until representative physical phones have been tested.

Reproduce policy/writer checks: `python3 tools/run_checks.py`. After Gradle preview compilation, run `tools/check_device_metrics.sh` with the SDK/JDK configured to check benchmark state and crash labels.
