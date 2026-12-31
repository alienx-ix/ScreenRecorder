# 1MB Recorder 0.9.19

Read ../START-HERE.md and V0917-VALIDATION.md for the current release. See V0912-VALIDATION.md for the v0.9.12 Smooth-engine change and limitations. V0911-VALIDATION.md and V0910-VALIDATION.md record earlier revisions. REAUDIT-097.md describes the prior release. Older audit sections below describe their respective versions.

An offline Android screen recorder for Android 7.0 and newer. Open this folder in Android Studio. The app has no network permission and no third-party runtime dependencies.

## Start recording

1. Start with **Smooth → Smart HD**, sound off. Optional **Test & tune** checks the exact low-impact Smooth format and caches successful geometry; **Device performance check** compares foreground animation impact. No automatic synthetic calibration starts in Smooth. Pick a countdown long enough to switch to the game and get into the desired orientation. Android will request screen-sharing consent.
2. Use the notification or reopen the recorder to pause, resume or stop. If notifications are disabled, switch apps manually after starting.
3. Open the saved banner or **Recording settings → Last session**. Check the requested and selected sizes, codec, encoded FPS, bitrate and frame intervals. Tap a clip to play it. The menu includes sharing and confirmed deletion.

| Mode | Selection objective |
| --- | --- |
| Auto | Balance motion, detail and load. Resolution ceiling scales with native screen (normally approximately 80%, no smaller than screen if under 720p); target up to 60 FPS. Actual profile is measured/learned. |
| Smooth | **Maximum sustainable real motion with minimal foreground impact.** Smart HD prioritizes a compatible direct hardware route at useful cadence before GPU rotation; a genuinely faster, steady GPU route with matched foreground evidence may win. Then maximize detail, using the physical display peak as the upper request. Direct only and the 60 fps ceiling remain available. |
| Quality | **Maximum supported detail first**, then FPS up to 60. Try native dimensions, including a bounded direct configuration probe; step down only when the hardware cannot configure a native profile. |
| Custom | **Exact selected output resolution and encoder FPS target, selected codec (unless Auto), and fixed bitrate (unless Adaptive).** Unsupported combinations fail explicitly; no silent lower rate or resolution. Actual encoded/unique motion FPS can still be lower because source content and display refresh vary. |


On a 1080 × 2400 screen with 120 Hz maximum, Smooth searches for the highest sustainable hardware FPS and maximum detail at that rate. Quality requests the same size at up to 60 FPS. Auto targets a balanced resolution ceiling around 864p and 60 FPS; those are device-dependent candidates, not forced outputs. The encoder may align preset dimensions. Adaptive bitrate depends on codec, resolution, cadence and pressure. Full resolution means native-sized capture where supported, not pixel-identical output: AVC/HEVC are lossy.

If a game slows down, try Auto or set Custom to 720p and 60 fps. If motion looks good but small text is soft, try Quality or Full resolution. Adaptive bitrate is recommended. Increasing bitrate costs storage and cannot restore detail lost to scaling. At 40 Mbps, video alone is about 300 MB per minute; 63 Mbps is about 473 MB/min. Reset previous adaptive tuning via Recording settings → Reset tuning. The 1 MB limit applies to the APK.

## Sound and storage

- Audio defaults to Off. Microphone, eligible device playback and mixed capture require audio permission. Device audio requires Android 10+. Games may opt out. A track can contain silence. Headphones help avoid capturing the speakers twice.
- The output folder is Movies / 1MB Recorder. Android 7–9 request storage access. Android 10+ uses pending MediaStore entries. A finalized clip that fails publication can be retried on the next gallery load if the entry still exists. An interrupted recording cannot always be recovered.
- Sharing a single app or changing orientation can cause letterboxing. Keep the same orientation throughout a file. Protected content may be blank.
- The preview uses a separate application ID. Android can restrict access to clips created by other installations. Check the system gallery for older files.

## Build

Use JDK 17, SDK Platform 36 and Build Tools 36.0.0. The included wrapper pins Gradle 8.13 and the project pins Android Gradle Plugin 8.11.1. Initial setup requires dependency access. Replace ./gradlew with gradlew.bat on Windows.

```sh
./gradlew :app:assembleDebug :app:assemblePreview :app:assembleRelease :app:lintDebug
python3 tools/run_checks.py
python3 tools/test_counter.py
bash tools/check_device_metrics.sh
```

| Build | Application ID | Output under app/build/outputs/apk |
| --- | --- | --- |
| Debug | com.hakunaalabs.screenrecorder.studio | debug/app-debug.apk |
| Preview test | com.hakunaalabs.screenrecorder.studio.v0910 | preview/app-preview-unsigned.apk |
| Continuity (requires original signing key) | com.hakunaalabs.screenrecorder.studio.v097 | continuity/app-continuity-unsigned.apk |
| Release | com.hakunaalabs.screenrecorder.studio | release/app-release-unsigned.apk |

Use Android Studio's **Generate Signed Bundle / APK** or Android SDK apksigner with a private key of your own. The 0.9.19 preview updates the Dot 0.9.18 test package (.v0910) using the same preview signer; the separately supplied 0.9.17 reference (.v0913) remains separate. The Continuity build retains .v097 for an update signed with the original v0.9.9 certificate. The direct SDK script makes an unminified development preview; Gradle preview enables R8 and resource shrinking. An APK signed with another key cannot update an existing installation with the same ID. Keep production keys private. No signing key or credentials are included.

### Alternative direct SDK build (Linux/macOS shell)

The included `tools/build_preview.sh` compiles resources and Java, dexes, packages and zipaligns an unsigned preview from the same project source without Gradle dependencies. Set `ANDROID_SDK_ROOT` or the explicit `ANDROID_PLATFORM_JAR` and `ANDROID_BUILD_TOOLS` paths, set `JAVA_HOME`/PATH for a full JDK, then run:

```sh
bash tools/build_preview.sh
```

Use your own key to sign the resulting APK. The script uses the preview namespace/package/version, no private credentials or hidden dependencies. The Gradle wrapper is still included for normal Android Studio builds.

## Measure motion

Run the same 60-second continuous scroll or game scene three times with recording off and on. Keep the screen refresh setting, game graphics, brightness and starting temperature consistent. Compare game p95 and p99 frame times using the same game performance tool. Repeat for ten minutes and check heat, video detail and audio sync near the end. Include a visible and audible cue before and after several pauses.

For any MP4, use the **selected encoder rate** from the report. Choose seconds that contain continuous motion. Install FFmpeg and FFprobe on the computer.

```sh
python3 tools/check_mp4.py clip.mp4 --fps 120 --start 5 --end 55
ffmpeg -v error -xerror -i clip.mp4 -f null -
```

For a controlled motion test, copy tools/motion.html to the phone and open it in a browser. Tap Start full screen and record the entire width of the moving counter without rotating. Analyze only the interval where the bars fill the width and remain visible across the middle of the frame.

```sh
python3 tools/check_mp4.py counter.mp4 --fps 120 --start 5 --end 55 --counter
```

The analyzer reads a 16-bit marker from decoded frames. It counts visible changes, repeated counter values and skipped values. The browser may skip rendering some callbacks. The counter does not measure game FPS and cannot identify which component skipped a value. The optional analysis expects one timed video packet per decoded frame. Ordinary clips use packet timing only.

## Developer notes

- MainActivity and Art draw the controls, status, settings, report and local gallery. Android handles screen sharing, external playback and sharing.
- Profiles and Policy rank aligned surface encoders, limit setup retries, estimate rates, rank quality and motion jointly, calculate a higher adaptive bitrate, and track pacing and source timestamp anomalies. Software AVC is a last resort capped at 480p and 30 fps. If advertised codec caps under-report support, bounded direct hardware probes at sensible target sizes and at ≤60 fps are attempted during setup. Higher unadvertised rates can only be used after Test & tune verifies them; Custom locks size, and a mismatched output crop causes a clear error rather than a mislabeled file.
- RecorderService uses a single MediaProjection display and an encoder input surface. No raw frames are copied through Java. v0.5.2 enumerates direct portrait and landscape-coded hardware configurations. If the latter is a better fit, a SurfaceTexture / OpenGL ES external texture quad rotates the image counterclockwise directly into the landscape encoder input Surface. A 90° clockwise MP4 orientation hint restores portrait playback in compliant players. The direct path remains preferred at equivalent resolution and rate; the GPU path is only used if its advertised fit is better or direct setup fails. Moderate thermal status alone does not reduce quality; severe thermal or measured queue/drain pressure triggers bounded bitrate reduction. Recovery has 12 seconds of hysteresis. Smooth lowers the next target only after sustained overload, rather than considering idle content evidence of slow FPS. Pause detaches the surface when supported. Resume requests a sync frame and resets pacing. No frame repetition or interpolation is requested. Enhanced codec options request a supported AVC High / HEVC Main profile and no B frames on API 29+, with compatible/basic retries. Video stays on the direct MediaProjection → VirtualDisplay → hardware encoder surface path where available; otherwise the single GPU orientation pass connects projection to the hardware encoder.
- AudioWorker sends 48 kHz stereo PCM to AAC-LC at a 192 kbps target. It mixes two inputs with bounded gain, tracks sample time and drains the encoder at stop.
- Writer copies compressed packets before releasing codec output, reusing nearby-size direct buffers. Queue age, active bytes and packet count detect pressure before backpressure stalls the encoder. One thread owns MediaMuxer. Limits are 192 active packets and 16 MiB of managed packet capacity. Late audio can time out after one second, 144 packets or 8 MiB. The service waits up to eight seconds for writer completion after ending the tracks. Slow native calls can still outlive the UI.
- ClipStore keeps a 96 MiB free-space reserve and only records finalized MediaStore entries for publication retries. Recovery depends on Android storage availability.
- Test & tune submits a synthetic moving pattern to the actual hardware encoder without capturing the screen or saving a recording. It first tests advertised HD profiles, submits real-time-paced moving frames, measures encoded sample throughput, verifies dimensions and caches the successful exact Custom profile/format variant for that device. Higher landscape-coded rates are explored only during tuning if the coded size has an advertised lower-rate baseline, and only a measured pass is used on normal capture. The test collects per-trial outcomes and the failure sheet shows the last failure and attempt count. This does not predict game FPS. The GPU source-timestamp gate adapts when display cadence switches between 60 and 120 Hz; it keeps near-target source frames and reanchors the deadline instead of rejecting frames on an old high-refresh phase. The session report includes coded dimensions, portrait presentation dimensions and orientation if applicable, GPU callbacks/coalescing/gated frames and swap latency, actual encoder output profile if reported, requested and measured bitrate, source timestamp anomalies, observed display refresh range, final saved MP4 metadata and pressure level. Repeated high-refresh cadence gaps in an adequately sampled moving session can temporarily select a steadier display-divisor rate; static/short clips do not trigger that policy. It also records per-hardware-encoder advertised maximum candidates, strict-resolution match count and failed configuration attempts; a failed setup now saves a report too. Advertised capability is not evidence of actual captured motion. The standalone JDK checks compile selected production classes against test doubles. They cannot establish phone performance or simulate a vendor driver. The counter test additionally needs FFmpeg with libx264 and FFprobe.

## GPU orientation compatibility

The hardware bridge uses the Android [SurfaceTexture](https://developer.android.com/reference/android/graphics/SurfaceTexture), [EGLExt](https://developer.android.com/reference/android/opengl/EGLExt) presentation time and [MediaMuxer](https://developer.android.com/reference/android/media/MediaMuxer) orientation hint APIs. A coalesced callback wakes a dedicated GL thread, which samples the most recent frame and schedules at the chosen max cadence using source timestamps; no frame interpolation or duplication. Hardware profile support is not real-device performance evidence. Rotation metadata is respected by most Android players but other tools may show coded landscape if they ignore metadata.

## Persistent device optimizer (v0.9.0)

Auto, Smooth and Quality have separate ranking objectives and per-mode
calibration keys. On the first tap to record for a new hardware/screen
context, a bounded quick synthetic test runs before projection consent.
It saves a passed profile and continues to consent, or falls back to
normal selection if no test passes. Close the test to cancel; the next
tap can record without repeating the cancelled test. The user may
disable automatic optimization or run Test & tune manually. Successful
smart recommendations are reused for up to 30 days, unsuccessful
automatic attempts for one day, with keys including device build
fingerprint, geometry, display peak, mode, audio and color configuration.
Reset tuning clears the cache.

Actual encoder output confirmation remembers the working configuration
variant. Failed variants cool down for 30 minutes (two minutes on
transient codec failures); they are not permanently blocked. Measured
sustained pressure de-ranks a profile, good sustained cadence restores
its score, and short/static recordings do not count as hardware failure.
A poor learned profile loses its automatic recommendation. All data stays
in the app.

During a GPU-oriented preset recording, sustained pressure can reduce
the target gate rate in supported steps and recover after a cool interval.
Direct capture adapts bitrate and subsequent profile choice rather than
using an unsupported live frame-rate setter. Fixed Custom bitrate and
configured FPS/size are not silently changed. MP4 resolution remains
constant for the whole recording; a different resolution is selected
only before the next recording. No forced refresh or duplicated frames.

## Previous audited preview (labelled 1.0.0; not stable)

See AUDIT.md for the full component review. One retry ladder replaces obsolete duplicate policy paths and identical candidate configurations are deduplicated. Synthetic calibration stores geometry-validated partial throughput as a separate observation rather than discarding a valid encoder; it can recommend a sustainable lower target and score candidates using measured capacity. Full-rate and partial results are labeled separately. The saved summary reports encoded samples per actual clip duration, with interval FPS separately. Release packaging uses R8 and resource shrinking; the R8 mapping is supplied in verification for crash diagnosis.

This audited version rolls the calibration namespace forward so v0.9.0 learning is not reused. Existing recordings and user settings remain. Runtime verification was attempted; Android system-server failures blocked installation in the emulator. See AUDIT.md and verification/runtime-attempt.txt for the actual evidence.


## 0.9.1 — recording continuity patch

Version code 101 keeps Android upgrades compatible with the earlier build
labelled 1.0.0. Custom explicitly retries exact hardware paths (including
GPU rotation) despite stale failed-setup cooldowns. Stop causes are preserved
independently from the next attempt; an Android revocation or unsolicited EOS
is an interrupted recording, not a successful user stop. Transient queue
pressure and transient codec dequeue errors are retried within fixed bounds.
No frame synthesis, silent resolution reduction or indefinite unbounded queues.
See CONTINUITY.md for details.


## 0.9.2 — real capture cadence and file size

Smooth ranks recent screen-source / direct-output evidence before synthetic
encoder capacity. It explores the other hardware input path after a measured
shortfall and selects sharper output at comparable observed frame rates;
provisional evidence expires after 15 minutes. It never creates duplicate
frames to claim 120 FPS. The target label is explicitly distinct from measured
encoded FPS, and reports include virtual refresh and sustained input/output
cadence. Automatic bitrates use a more efficient quality budget, prefer HEVC
on otherwise equivalent hardware, and adjust to actual non-idle encoded
cadence while fixed Custom bitrate remains unchanged. See MOTION.md.


## 0.9.3 — device-aware settings

Resolution, frame rate, codec and bitrate pickers enumerate only exact
current cross-field combinations that are device-listed or previously
configured/verified. 144 FPS is absent on a 120 Hz display; fixed Mbps above
advertised encoder ranges are excluded unless actually verified. Unverified
device-listed choices undergo a bounded real encoder test before settings
are saved; failure keeps the previous settings, with an explicit reason.
Custom recording also preflights inherited choices before asking for screen
sharing. See CONFIGURATION.md.


## 0.9.4 — low-impact capture scheduling

The GPU adapter uses a single event-driven EGL looper. It coalesces excess
source callbacks before acquiring the latest available texture at a capture
deadline, instead of acquiring and discarding every faster source frame.
Only actual distinct source timestamps are submitted. Direct hardware is
preferred at comparable motion targets on a device that has observed
irregular GPU capture pacing; a bounded direct HD encoder probe avoids
unnecessary downscaling when feasible. Quality keeps resolution priority.
Evidence expires and is reevaluated. A maximum-FPS profile search tests
combinations independently of current Custom resolution/codec. See
LOW-IMPACT.md.


## 0.9.5 — real device performance check

Settings → Device performance check runs an actual MediaProjection recording
of an animated test view: baseline foreground frames first, capture using
the normal encoder/acquisition/MP4 writer second. It compares FrameMetrics
cadence, slow frames, foreground retention, actual output samples and
temporary file size. The test clip is created only in app-private cache,
never published to Movies, and deleted after inspection (startup removes
any abandoned benchmark cache clip). Valid actual measurements inform
device-local candidate ranking and direct/GPU path trial; no cloud data or
hand-coded phone model. The test is a consistent animation workload,
not a game benchmark. Normal recording retains all modes and features.
See REAUDIT-095.md.

## 0.9.6 — actual high-refresh report correction

A real 120 FPS-target 0.9.5 recording delivered uneven source frames, despite all 1,269 received frames being encoded. Corrected the missed high-refresh direct-path detector and added temporary profile-specific real capture evidence. See REAUDIT-096.md. The physical test remains necessary.

### v0.9.19: HD working-baseline rebuild
This release starts with the user's supplied v0.9.17 source, not the v0.9.18 resolution-selection fork. Smart HD and fixed HD routes retain the reference's higher-detail bitrate budget, size floor, and direct-first policy. The new preview continues the Dot .v0910 package (same preview certificate as v0.9.18); the supplied v0.9.17 reference uses .v0913 and remains independent. New Smooth GPU compatibility path promptly acquires real source buffers, admits by source PTS to its configured rate, and reduces only persistent measured swap congestion. A bounded HD direct configuration discovery is attempted when high-rate direct availability is unproven, with normal reference fallback. Smooth FPS limit is optional and defaults to Display max. Android 10+ direct uses the existing surface-input encoder limit where the target is below display maximum; older devices may treat target as a hint. No global display refresh changes, artificial frames, or same-file resolution changes. See V0919-VALIDATION.md.
