# Changelog

## 0.9.4 — low-impact capture scheduling (version code 104)

- Replace cross-thread frame signals and per-callback acquisition/gating with one event-driven EGL looper and deadline-coalesced latest real frame acquisition. Never synthesize a frame or catch up by repeating an old one.
- Use actual device pacing evidence to run a bounded direct HD probe and prefer compatible low-impact hardware at comparable rates. Smooth still prioritizes sustainable FPS, Quality retains resolution priority. Adapt and expire path preference.
- Avoid boosting the drain thread above foreground rendering; retain real-time hardware codec hints and bounded writer. Report callbacks, actual acquisitions, submissions, coalescing, real timestamps and virtual refresh.
- Maximum-FPS profile search independent of current selected Custom size/codec; user confirms the exact tested alternative. Retains previous device-aware settings verification, bitrate and crash handling.

## 0.9.3 — device-aware configuration (version code 103)

- Replace static resolution/FPS/codec/bitrate lists with asynchronously filtered exact combinations from actual device capabilities and stored verification.
- Hide options beyond display limits or unsupported fixed bitrate ranges. Distinguish device-listed candidates from tested ones; perform a bounded exact encoder test before committing unverified selections or requesting Custom capture consent.
- Failed choices do not change settings and are temporarily hidden. Maintain a working-profile test for undocumented vendor capabilities. Limit sheet height and preserve crash handling, dynamic FPS, bitrate and existing recording features.

## 0.9.2 — actual capture cadence and file efficiency (version code 102)

- Use recent per-path real capture evidence, not synthetic pin priority. Compare similar sustained FPS before choosing more pixels. Migrate eligible recent 0.9.1 report counts provisionally; evidence expires and can be reset.
- Direct and GPU paths are evaluated separately. Report virtual display refresh and three-window sustained cadence, and never inflate FPS artificially.
- Reduce automatic bitrate budgets and dynamically adjust based on actual delivered cadence; preserve the larger Quality budget and exact Custom fixed bitrate. Prefer HEVC on an equivalent hardware path.
- Retain 0.9.1 continuity fixes, crash journal and notification.

## 0.9.1 — recording continuity patch (version code 101)

- Explicit Custom retries requested dimensions, target FPS and selected encoder on direct or rotated hardware paths without stale cooldown suppression. No silent size change.
- Preserve stop cause and last saved recording report separately from failed setup; classify system revocation, process death, and unsolicited codec EOS accurately.
- Bounded temporary storage queue recovery and transient codec retry; no automatic termination for merely waiting on a post-resume keyframe.
- Corrected preview versioning after the premature 1.0.0 label; Android version code stays monotonic.

## 1.0.0 — earlier audited preview (not stable)

- Calibrate measured usable output separately from full-rate success. Keep valid lower-throughput evidence; dynamically test a sustainable candidate rate rather than treating every below-target result as an unusable encoder. Measured FPS affects selection and expires after 30 days.
- Unified ranked setup retry ladder and deduplicated equivalent codec configurations; preserve distinct mode priorities and strict Custom.
- Report saved-file encoded sample average separately from interval FPS. Correct outdated mode description, remove unused service flags, legacy comparator/retry paths, three unused icon variants and unused string resource.
- R8 optimization and resource shrinking in Gradle preview/release. Mapping included for diagnosis. Preserves AAC, pause/resume, notification, gallery, sharing and storage safety.
- Full audit document, runtime validation evidence and reproducible build files. No claim of real device 1080/120 without hardware evidence.


## 0.9.0 — permanent adaptive four-mode engine

- Separates objectives exactly as requested: Auto balanced medium; Smooth max sustainable real FPS then pixels; Quality pixels/fidelity first; Custom strictly locks resolution, configured FPS, selected codec and fixed bitrate, rejects unsupported settings rather than silently changing them.
- Automatic quick hardware tune before first projection consent per preset/device context; measured result pinned for its preset, failed attempt cooldown and persistent confirmed configuration variants; tested profiles remain available on future sessions. Manual Test & tune and Reset tuning retained.
- Persistent performance scoring from actual pressure and sufficiently sampled motion, avoids treating static/short recordings as proof of failure. User can turn automatic optimization off.
- Live GPU gate reduces target under sustained pressure, then restores with hysteresis; keeps exact timestamps. Direct recording remains no raw-frame copying, adaptive bitrate and next-session selection. No unsupported runtime encoder reconfiguration or mid-clip size changes.
- UI displays smart recommendation and actual output; Auto dynamically scales with native geometry instead of a hardcoded 720p. Source bitrate/color/audio/gallery features preserved.
- Version code 90; same .v05 test signing key and package.


## 0.8.1 — fixes from v0.8.0 device report

- User report: Smooth native/120 requested, 13 setup attempts, 720×1600 GPU-oriented AVC at target 60, observed 50.1 encoded FPS. Display switched 60–120 Hz. GPU input callbacks 880, submitted 522, gated 358; max swap 15 ms, zero swaps over 20 ms. QTI landscape codec advertised 864×1920 at 60. Test & tune exhausted 12 trials with insufficient measured throughput.
- Smooth prioritizes advertised/tested HD candidates, preserving their size ladder; native unverified probes no longer exhaust the budget before a working advertised HD shape. Presets use fewer setup variants. Custom still locks resolution.
- Variable-refresh frame gate reanchors when source reaches the target cadence; accepts jittered near-target input without old-phase rejection while preserving rate limiting at high refresh. No duplicate frames.
- Test & tune starts with advertised HD hardware, submits moving synthetic frames at real-time cadence, avoids a duplicate FPS cap during calibration, tests exact Custom bitrate/geometry, records each trial, and can try a higher landscape-coded target only after a baseline size/rate is advertised.
- Same 0.8.0 preview signing key and application ID, version code 81. No claim of real native 1080p/120 support until hardware evidence exists.


## 0.8.0 — reference-guided direct hardware probing and calibration

- Reviewed the user-provided v0.7.0 APK (same project lineage) against v0.5.2. Main concrete finding: it tries exact even-sized direct hardware configurations despite negative capability metadata, then tests and remembers working parameters. The older engine discarded those candidates.
- Bounded direct hardware configure probes at the requested resolution and reasonable 30/60 FPS, with exact-even and aligned variants; higher unadvertised rates are available only after an explicit synthetic throughput test. Preserve advertised direct and GPU orientation fallbacks.
- Test & tune performs on-device, offline synthetic hardware testing, validates visible output size, measures actual encoded output count/throughput, caches passed format settings, and offers the measured profile. The actual capture path remains surface-direct whenever possible.
- Custom output crop is verified before muxing; final actual MP4 dimensions, rotation and bitrate are reported.
- Remove unnecessary FPS cap when display rate already equals target. Favor a steadier display divisor temporarily after repeated high-rate timing gaps in sufficiently active Smooth recordings.
- Balanced adaptive bitrate budgets comparable to the better reference while retaining high-quality Custom/Quality choices; optional natural SDR metadata, simple compatible format, and bare fallback. No forced FPS synthesis or CPU raw-frame copy.
- Same .v05 test key as preceding Dot previews, version code 80; the user’s separately signed .v04 v0.7.0 remains installed for comparison.


## 0.5.2 — hardware orientation adapter (29 Dec 2026)

- Phone report: v0.5.1 Auto 720p/60 requested, 0 matching direct portrait hardware candidates; both Qualcomm AVC/HEVC advertised 480×1066 at 60. Smooth Native/120 also produced 480p, 93.5 encoded FPS.
- Enumerates supported landscape-coded equivalents with a GPU-only external-OES rotation bridge when direct portrait is constrained. Projection remains portrait; encoded landscape is rotated counterclockwise and MP4 rotation hint 90° restores portrait. No CPU pixel copying or extra video encode.
- Uses coalesced frame notifications, real source timestamps, a target-FPS gate, independent codec drain and bounded stop, and direct path priority at equivalent settings.
- Adds 540p, 800p and 864p sizes; Auto favors requested resolution and viable rate. GPU diagnostics show actual coded/presented shape, gate and swap stats.
- Same test signing key/package, version code 52, updated adaptive tuning namespace.


## 0.5.1 — real-device resolution fix (29 Dec 2026)

- Report from the user: Custom 1080p / 120 FPS requested, selected hardware c2.qti.avc.encoder at 480 × 1066 / 120 target, 81.5 encoded FPS, peak pressure 0/3. The old policy allowed a severe downscale because rate and throughput tiers ranked ahead of requested resolution.
- Custom now **locks the requested resolution tier**, no silent 480p fallback, except minor codec alignment. At that size it tries viable rates and hardware components, then lower rates at the same size. If unavailable, it reports the failure instead of saving a low-resolution clip.
- Quality ranks resolution first. Smooth does not prefer 480p over viable HD solely for estimated FPS.
- Session report includes advertised hardware codec choices, matching target-tier count, and failed configurations even when capture could not start.
- Same preview package and test signing key as 0.5.0, version code 51. Existing apps/features/settings retained.


## 0.5.0 — fidelity-first high-refresh preview (29 Dec 2026)

- Smooth defaults to native resolution and balances spatial fidelity, frame rate, known throughput and available bitrate instead of ranking nominal FPS alone. Explicit Custom FPS can use the supported display-mode ceiling. Auto/Quality/Custom, audio modes, countdown, pause/resume, notification controls, gallery/share/delete and session reports remain.
- Higher adaptive bit budgets use real target frame rate with a smaller high-refresh discount: 1080 × 2400 at 120 FPS starts at ~85.7 Mbps AVC in Smooth versus ~43.6 Mbps in 0.4.0, before codec limits. Quality and full-resolution Custom use still higher per-pixel budgets; optional 120/160 Mbps custom targets.
- Video path remains surface-direct; no bitmap/readback, FPS synthesis, cloud upload or extra runtime dependency. Enhanced format uses supported profiles and rate caps, with two simpler fallback variants. Native-ish lower-rate attempts precede aggressive downscale.
- Compressed-packet writer uses nearby-size buffer reuse and a 16 MiB bounded capacity; detects queue age, packet/byte pressure and slow writes. More headroom for high-bitrate bursts and audio startup. Partial clips still finalize on writer/encoder failure when possible.
- Moderate heat no longer cuts bitrate by itself. Severe thermal or real drain/storage pressure adapts bitrate with hysteresis. Sustained pressure can cap the next Smooth rate; two sustained clean sessions allow retry, and Reset tuning clears learned values.
- Preserves initial capture-time offset for A/V alignment where clocks agree, reports source timestamp regressions, raises AAC target to 192 kbps, and retains bounded stop/pause drains. No promise of audible real-device sync without testing.
- UI: clearer native/target vs actual labels, version badge, display-mode ceiling, fidelity notes, reset tuning, better icon padding, actual encoder output/profile and peak pressure in report. No background code UI animation while game is foreground.
- Storage reserve raised to 96 MiB for high-bitrate output.
- New policy and writer simulations plus existing motion analysis; direct SDK preview build script alongside existing wrapper. New side-by-side preview application ID .v05, test-signed outside the source; release package unchanged.

# 0.4.0 · 28 December 2026

Based on the Studio 0.3.0 source. The separate prototype 0.2.23 APK was inspected for settings and bitrate behavior. Its binary is not part of this app.

| Area | Finding in the handover | Change |
| --- | --- | --- |
| Resolution | Smooth topped out at 720p. The fixed list omitted nonstandard native sizes. | Smooth now requests up to 1080p. Quality and Custom can request the actual screen size. The candidate list includes intermediate sizes and avoids upscaling. |
| Compression | The standard 1600 × 720 at 60 fps AVC request was 6.57 Mbps. | At that size and rate the new standard request is 11.75 Mbps. Detail profiles use higher targets. Adaptive targets are codec-specific, bounded to 1.5–96 Mbps and then clamped to codec limits. Custom includes manual choices. |
| Encoder setup | Finding any eligible hardware excluded all software fallbacks. A long list could consume the setup deadline. | Rank by mode, throughput evidence and size. Try distinct encoders, conservative hardware settings, then limited software AVC. Try reduced options on a configure failure. |
| Frame pacing | The encoder requested periodic repeats. Pause kept feeding frames. | Remove the repeat request. Detach during pause and request a new sync frame on resume. Filter stale keys when timestamps use the monotonic clock. Limit the wait for a sync frame. |
| Load | An overload could reduce bitrate for the remainder of the clip. | Request reductions during pressure and request restoration after 12 seconds of relief. Automatic resolution changes apply to later clips. |
| Saving | A linear buffer search and an unbounded join could add delays. Late audio could create an empty track. | Pool compressed buffers by size, require an audio payload before adding its track, bound the writer wait, check storage and attempt to finalize a valid prefix on write failure. If the encoder stalls at stop, limit the final frame to one interval and flag the incomplete clip. Retry publication for known finalized entries. |
| Audio | Mixing at full amplitude could clip. End-of-stream depended on a single input buffer attempt. | Use weighted mixing, bulk PCM transfer, sample-based timing corrections and a bounded final drain. Continue with the surviving input on a single-source read failure. |
| Controls | Fixed sizes and limited feedback made actual settings difficult to check. | Refined the dark controls, larger touch areas, compact layouts, mode guidance, recording progress ring, mute indication, framing warning and a copyable report. |
| Measurement | A packet rate alone could hide repeated frames. | Add requested and selected settings, measured video bitrate, frame-gap and write percentiles, peak queue occupancy, thermal changes and timing corrections. Include an optional visual counter and decoder. |

## Remaining limits

There is no universal guarantee of 120 unique frames per second, lossless output or unchanged game frame times. The screen compositor, game, encoder, storage, temperature and device policies all matter. Hardware failure during an active clip can still end recording. Dimensions remain fixed within a file. See the verification notes for the tested builds and outstanding checks.
