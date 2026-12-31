# v0.9.12 Smooth engine: direct-first performance rebuild

## Owner report (v0.9.11)

Smooth requested native 1080×2400 @120 fps. Selected 640×1422 GPU rotation H.264, target120, 84.2 encoded fps over 5.749 s; active display120 Hz, virtual display reported nominal60 Hz. 504 callbacks, 503 submitted, 488 video samples; source/encoded sustained peak72.3 fps, 33 long gaps, longest354 ms, callback p99 89.4 ms, output p99 127.0 ms, GPU swap p99 10.9 ms. No writer pressure (3 packets / 100 KiB peak, max write4.3 ms), thermal0. Direct 480p120 was listed/tested with estimated120; ranking still selected GPU and reported direct trial cooldown. Prior v0.9.9 strict direct path had a user-reported substantial lag improvement. Previous Custom test demonstrated exact 640×1422 @120 HEVC direct geometry can configure with a different format/bitrate; synthetic 138.4 FPS was not real game FPS.

These observations show irregular timing at the point of capture callbacks, not solely storage congestion. They do not prove GPU rotation, AVC, display mode, or any one component caused all lag. A 5.749s recording is too brief to establish a stable capacity limit.

## Implementation

1. **Smart direct-first** default Adaptive route (existing route 0): plan-level prioritization of verified/inferred (pre-29) hardware direct at credible useful cadence and no known harmful foreground evidence. No cooldown demotion for route, no larger-picture tie or synthetic-only GPU override. A well-measured GPU path can win when its sustained stable real rate is at least 20% and 12 FPS higher and matching foreground test has retention at least 90%, extra jank at most 8%; otherwise eligible direct leads. Hardware setup errors have bounded fallback to other direct profiles, GPU compatibility, and existing Adaptive software emergency path. Strict Direct and Direct up to 60 remain explicit, never GPU/software.
2. **No Smooth realtime/operating-rate boost or automatic synthetic startup.** Direct uses v0.9.9's existing low-impact format, including compatible/basic retries. GPU compatibility format is also not explicitly boosted. No added GPU copies on direct. Pressure checks in Smooth run at 300ms instead of 150ms; encoder output drains continuously. Other presets unchanged.
3. **Compatibility not performance:** an exact prior configuration at the same geometry/codec/FPS/color, including an old accepted automatic-bitrate Custom target, permits testing the actual Smooth format at its own bitrate. This does not copy test pass status, claimed throughput, or foreground evidence. A manual Smooth encoder test caches actual Smooth format and checks nearest sharper same-rate tier and matched alternate codec within three trials. Optional Custom apply remains independently validated.
4. **Sustained, exact-profile evidence:** new format-scoped real capture key, temporary (30 minute) cadence and stability (p95/p99 relative to actual interval, not requested interval). Moving evidence gate: at least 8 seconds/240 intervals, sufficient sustained motion, active display observation at least 80% of target, clean geometry-verified output, no reordering/pause/heavy pressure. No shared GPU path FPS ceiling. Existing recent pressure learning remains mode/route/codec/audio/color/display scoped. Short, idle, low-refresh and interrupted tests cannot demote the new Smooth motion ranking. Steady actual 60 fps is not classified as jitter merely because target120. No artificial interpolation, sample duplication, timestamp compression or forced display refresh.
5. **Other modes:** v0.9.11 native Quality probes and bitrate sizing, exact Custom choices, actual refresh display and settings shortcut, audio, pause/resume, clip management, partial save and failure reporting preserved.

## Device acceptance check

- Keep the original v0.9.9 comparison and install v0.9.12 over the v0.9.11 preview (same package and cert). Select **Smooth → Smart direct-first**, codec Auto, audio Off, same display settings and game/scroll workload.
- Record the same continuously moving scene for 25–30 seconds. Send Last session report and whether the foreground feels smoother. Confirm recording method shows Direct surface or a reason for fallback, actual encoded FPS, p95/p99/longest gap, actual visible resolution and bitrate.
- If foreground still lags, compare Strict Direct (maximum) vs Direct up to 60 on the same scene. Do not compare differing resolutions/routes as equivalent. For sharper direct output use manual Test & tune; a synthetic pass is not physical game evidence.
- Optional Device performance check compares a controlled foreground animation with and without capture; it is not a benchmark of all games or devices. Android ordinary screen capture cannot guarantee 120 unique frames, globally force physical refresh, or promise zero impact.
- Independently verify clean stop, playable MP4 and resolution, audio variants and Custom exact support on actual devices across hardware/OEM classes.

## Software verification

- 380 policy assertions (including v0.9.11 failure regression), 26 writer simulations, 8 benchmark state and 11 crash-label checks: **425 checks**. FFmpeg visual counter passes.
- 426,566 expanded deterministic/randomized assertions; 38,400 simulated writer packets (not device output). No physical Android capture was performed here.
- Signed D8 SDK preview, minSdk24 / targetSdk36, v112 / v0.9.12, package .v0910; same v0.9.11 and v0.9.10 signer. APK below 1,000,000 bytes. Full logs and SHA in verification directory of source bundle. Not a newly run Gradle/R8 build or physical install test; source also supports Gradle release/preview/authorized continuity variant.

