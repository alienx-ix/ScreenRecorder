# 1MB Recorder v0.2.49 (53) — accurate estimates and first-open Custom checks

## User-reported behavior

- Home screen showed estimated Auto 720p/60 fps although recording configured 120 fps; Max estimated 640p but produced 864p.
- Opening the Custom resolution picker sometimes showed unconfirmed checks on the first pass; reopening showed checked options.

## Targeted correction

The preset preview is explicitly labeled **Estimated setup** with FPS **target**, not measured FPS or a guarantee. It uses the existing prepared plan and same revalidation rules and resource policy. A second line shows **Last saved**, based on saved visible resolution and selected codec/rate, scoped to device and preferences. Prior versions' configured target can show as **Previous setup**, not as a verified saved file. Changes in heat, display, encoder compatibility or availability can legitimately change the final selected profile. Final setup is checked at Record.

Custom preserves an open exact-tuple picker when an unrelated activity/device refresh would previously cancel it. The existing single-worker, selected-first checks remain. A fresh picker can exhaust a 48-attempt/24-second batch before every option is visited. The UI now rereads committed results immediately, distinguishes not-yet-checked from attempted/unconfirmed, and continues remaining options in the same open sheet for at most three bounded batches, only if the previous batch made progress and heat permits. Previously settled entries are reused, not re-probed. **Continue checking** resumes remaining options without restarting the app. The thermal pause stays visible and a cooled device can restart checks. Record continues enforcing the exact Custom selection; no unsupported choice is falsely marked Checked.

No change to Profiles ranking, Policy, EncoderTune, CustomCheck947, CustomMatrix950, audio, Writer, fragmented MP4, crash recovery, orientation adapter, bitrate, thermal limits or manifest permissions. RecorderService changes only the version report and post-save historical label in its existing preferences transaction.

## Independent v0.2.48 extreme audit (unchanged capture engine)

- Complete verify952 regression passed: 427,604 expanded stress assertions, plus production-planner/Custom/launch/gallery checks.
- Fresh-seed randomized audit: 25,000 pause/resume segments, 287,243 exact active timestamps, 250,000 stale absolute-clock sync samples rejected. 720 randomized end/checkpoint cases. 47 first-repair adjustments confined to final mutable duration rounding, max 7 microseconds; repeated repair byte-identical.
- Real stored HEVC sample replay: original clip contained 224 compressed samples and ~2.34276 seconds of sample duration, despite a 57.650009-second movie header. Current writer preserves all 224 compressed samples and decoded hashes, keeps PTS within 5 microseconds, corrects playback through 57.65 seconds, and seeks at 1, 10, 30, 55, 57 seconds. One/four-frame 10- and 80-minute holds passed. No duplicated video samples.
- H.264 and HEVC static video + 2,813 AAC samples, exact timebase, playback through 60 seconds, repair/torn audio tail passed. 600 PCM mix blocks byte-identical; 50 pauses per each of three audio modes.
- Abrupt process and damaged checkpoint recovery, six stop reasons, injected writer/storage errors including preserved 57.5-second checkpoint, one-hour simulated idle/resume passed.
- Seven real compressed H.264/HEVC audio/video stress cases (500 ms through 5 s inserted gaps, B-picture reorder and idle flushing) passed payload, decode hashes, PTS, seek and fragment recovery checks.
- Battery reliability 1,388 assertions, 216 status/API combinations.

### Remaining findings (not introduced by v0.2.49)

1. **Extreme static hold, reproduced in actual MP4 box fields:** the fragmented writer uses a 100 kHz video timebase and 32-bit sample duration. One static video sample can span 42,949.67295 seconds (11 h 55 min 49.67 s). At a simulated 12-hour hold, header is 12 h but sample duration caps at 11 h 55 min 49.67 s (250.327 s difference). This is distinct from the previous 58-second regression, which passed. Do not change precision or duplicate frames as part of a UI correction.
2. **Very slow finalization foreground-lifecycle risk, source confirmed but not reproduced on physical Android:** after the eight-second writer stop timeout, the ownership gate correctly blocks overlapping recording and retains the writer/recovery marker, but removes the foreground service before the late writer exits. If Android reclaims the background process, saving may depend on crash recovery. Consider a separately validated, compliant user-visible finalization lifecycle. Android docs: https://developer.android.com/guide/components/activities/process-lifecycle and https://developer.android.com/develop/background-work/services/fgs/stop-fgs.
3. Android 15 QPR1+ can end projection on device lock, and Android's active-apps Stop may terminate without callback. No battery optimization setting guarantees zero such terminations. https://developer.android.com/media/grow/media-projection and https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping.

No physical handset UI/codec run was performed for v0.2.49. Host simulations and real compressed sample decode do not establish universal zero lag or exact hardware performance.

## Installation

The signed .safe240 test APK upgrades earlier signed .safe240 builds. Unsigned .safe244 continuity requires the original authorized signer; keep existing apps and recordings. No user media or private signing credentials included.

## v0.2.49 regression and package verification

- 23 launch/estimate/history lifecycle simulations; 5,865 new bounded picker continuation/ownership assertions; 67,028 total Custom editor assertions; all exact setup, cache, cancellation, thermal and raw-input test paths passed.
- 427,604 expanded stress assertions passed. A historical source invariant caught an unnecessary active-refresh preview change before release. Restored the original warm-Max-only refresh policy, rebuilt, and reran the affected display/UI/gallery tests successfully (10 + 6 display/UI checks; 260 gallery checks). No failed invariant remains in the final scope. The final-only correction changed only MainActivity classes, not the recording engine.
- Battery reliability 1,388 assertions and 756 late-writer ownership assertions passed on the targeted build. Original v0.2.48 extreme media evidence remains applicable: all capture engine, mux/recovery, audio, policy and profile classes are byte-identical.
- Compiled comparison: 84 unchanged classes; 9 new/changed only in MainActivity, CustomScan958, PresetPreview249, ReadyPlan and RecorderService (post-save history/version). Signed payload byte-identical to rebuilt unsigned payload; unsigned continuity DEX identical. Manifest unchanged.
- Signed APK v0.2.49 / 53, 226,034 bytes. SHA-256 ef2a8f9563f8cb52a512d2270bd7ab19701cb0efba0dc27b736b998c50ea3544.
