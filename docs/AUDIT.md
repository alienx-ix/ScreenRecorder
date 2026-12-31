# Full capture pipeline audit — v1.0.0

Scope: v0.9.0 source (all 10 production classes), manifest/resources,
Gradle project, policy/writer checks, user-supplied v0.7.0 reference and
actual phone reports from earlier versions. No protected code from a
third-party app was fetched. The reference is the user's own uploaded
project-lineage build and its analysis is documented separately.

## Highest-priority findings and corrective actions

| Area | Issue / evidence | Change |
|---|---|---|
| Settings & UI | Previous iterations mixed priorities, and the About screen retained legacy descriptions. Target and actual result were not always clearly distinguished. | Four separate mode objectives, corrected About and result wording. Presets may optimize; Custom locks configured settings and refuses unsupported combinations. |
| Profile selection | A negative capability query was previously treated as a hard exclusion; subsequent attempts sometimes picked speculative native profiles too early or skipped a viable size. | Retain bounded real direct hardware probes and optional GPU orientation. Deduplicate identical configurations and use one ranked retry ladder with limited retries per shape/component. |
| Calibration | A valid encoder that produced fewer/slower samples than the requested rate was treated as total failure. This discarded useful device evidence. | Geometry- and EOS-validated partial throughput now updates the measured capacity separately from a full-rate pass. Try the next plausible lower setting based on observed capacity; prioritize measured performance over nominal target. A partial result is explicitly labeled below target. |
| Smooth ranking | Nominal rate alone may hide hardware throughput shortfall; choosing resolution first conflicts with Smooth. | Rank expected/observed sustainable rate first, then detail, prefer tested stable settings at comparable rates. Auto uses a separate balance score. |
| Quality & Custom | Full/native is not guaranteed on constrained hardware. Custom previously risked silent fallback. | Quality searches the largest supported detail tier first. Custom requires the selected size, target rate, explicit codec and fixed bitrate, checks actual output crop and fails clearly on mismatch. |
| Device memory | Repeating failed attempts is wasted setup work; measured results can become stale. | Store configured variant, measured capacity and timestamp with device/profile keys; expire old synthetic observations, preserve failure cooldown and runtime feedback. |
| Projection & lifecycle | Android consent/foreground restrictions and start/stop ordering matter. Multiple projection sessions or reconfiguring dimensions within one MP4 would be invalid. | Keep one consent and one virtual display per clip; bounded setup, EOS drain and partial finalization. Automatic test runs before projection consent. |
| GPU orientation/fps | Portrait-sized hardware constraints and variable source refresh caused fallback and cadence issues. | Retain direct surface where available, use optional GPU orientation only for suitable landscape-coded profiles, coherent frame gate / pressure recovery; no bitmap readback or duplicated frames. |
| Codec output timing | A nominal FPS or first-to-last timestamp estimate alone is not actual file FPS. | Use saved video sample count / clip duration for summary, report interval FPS separately, verify actual output crop and final MP4 metadata. |
| Audio | Capture/mic availability and pause/resume synchronization vary by OS/app. | Retain bounded PCM/AAC queues, timestamp correction, no-audio fallback and explicit warning. Audio starts only when enabled and permitted. |
| Writer/storage | Compressed packet ownership must not stall the encoder; slow storage and finalization must not destroy usable clips. Phone report showed little storage pressure. | Retain asynchronous bounded packet pool, prompt codec buffer release, storage reserve, EOS/partial handling, MediaStore pending publication recovery. |
| Gallery & UI | Clip access, deletion and sharing must remain local; no UI work while game is foreground. | Preserve scoped media handling, confirmed deletion, view/share intents and stop/pause notification controls. Remove unused artwork/icons/resource and obsolete report flag. |
| Build optimization | Older test-only selection logic and unused resources remained in production source; prior signed APKs were built with an unminified D8 path. | Delete legacy comparator/retry code and unused artwork/string/fields. Use R8 optimized preview with resource shrinking; source remains editable and direct SDK script available for development. |

## Boundaries
No software can guarantee unique 1080p/120 FPS when the game/display or
encoder does not produce/support that output. The earlier phone reports
confirmed a 720x1600 GPU path at 50.1 encoded FPS and advertised
864x1920/60; do not report unmeasured 1080/120 as proven. Calibration is
a short synthetic encoder check, not gameplay measurement; direct
capture remains first choice at comparable supported settings. A device
can have variable refresh, protected screen/audio, or OS capture limits.

## Verification plan
Run policy/writer simulations and the synthetic moving-counter validation.
Build and lint the optimized APK; verify package, signature, alignment and
size. Attempt an actual emulator install/launch/record/save/MP4 decode
using the final APK. Record exactly what passes or blocks; the emulator's
software codec and CPU emulation cannot validate Qualcomm hardware FPS.

## Actual runtime attempt and blocker (Android 7.1 test image)
Two attempted emulator boots were audited in this task. The first
software-emulated Android 7.1 instance exposed ADB but did not mount
/system, so its shell/package manager was not usable. Restarting with
a writable system image resolved that mount and Android's framework
began starting. The package service appeared, but installation could
not start because the mount service was still missing; after that
service started, installation still failed and all three Android
framework services disappeared. The Android system_server process
terminated with signal 11 twice, which restarted zygote before the
app was installed. No app start, screen recording or successful MP4
runtime demo occurred in that environment. This is a test environment
failure, not a measured app crash. Evidence is summarized in verification.

The final upgrade deliberately uses a NEW learning-cache namespace so
the user's previous failing profile recommendations or cooldowns are
not reused. User mode/audio/preferences and saved videos are not deleted.
