# v0.9.34 / 134 — Smooth global measured selector

## What the real reports establish
The latest v0.9.33 screenshot shows Adaptive Smooth, 480p HEVC Direct, 99.7 encoded FPS, 110.5 moving FPS, 0.92 stability (34 s). It did not retain the earlier v0.9.32 640p H.264 Direct result (101.3 encoded FPS, 106.0 moving FPS, 0.92 stability, 13.7 s). v0.9.29 480p H.264 yielded 110.7 full / 114.9 moving FPS and stability 1.00; v0.9.31 720p H.264 produced 79.6 full / 93.0 moving FPS, stability 0.87. These are different clips; not a controlled benchmark. No 144 Hz device report has been supplied.

## Defect and correction
The old selector uses a workload-first anchor and only attempted undocumented higher direct profiles if lower and upper real evidence already existed. A trusted 480p high-rate choice could prevent discovering a better intermediate profile on a fresh device. Prior UI-route and explicit FPS-limit scopes were also unnecessary barriers to reusing the same actual codec format.

This build replaces live Adaptive selection (not the media engine) with:
1. Exact direct profile evidence keyed by device fingerprint, display geometry/max refresh, named hardware encoder, MIME, actual geometry/rate/bitrate, audio/color and engine scope. UI route and nominal FPS-limit preference are normalized; the actual rate stays in the key. Current clean results including low cadence are stored, not only passing ones. Later heavy/invalid evidence revokes positive score.
2. Rank actual motion and tail-aware stability across H.264/HEVC; representative full-sample timing also constrains the score. Among profiles within 5% of the best measured score and close to its motion/stability, keep the larger detail. This prioritizes smoothness over a forced resolution. Earlier clean matched evidence can migrate, but the app does not manufacture missing full-FPS data.
3. The first upgraded recording with a migrated champion retains it rather than starting a new trial. After fresh validated evidence, a weak/uneven champion can compare the alternate codec at the same exact size. A stable champion can automatically try ONE nearest higher direct tier on a subsequent ordinary recording, even without an existing upper bracket. Unknown setup gets one bounded attempt and the prior valid champion is kept as setup fallback. No artificial frames or hot-path changes. An unsuccessful or slow trial isn't immediately repeated or skipped over to larger tiers; exact attempts expire after 24 hours, with a 3-minute per-scope cooldown. No synthetic preflight is added.
4. Recent pressure, known foreground impact, exact manual profile locks and Auto Optimize Off remain respected. First or static recordings may have no usable motion proof. Actual game load and unique game FPS are not inferable from encoded timings alone.

## Global behavior
No vendor name or resolution is hardcoded as a winner. Different phones get their own real evidence; stronger phones may reach 720p, weaker ones may be most fluid at 480p or a lower permitted rate. The app can start at a conservative resolution and learn from normal recordings. An automatic one-clip trial can be slower than the champion, because actual device capacity cannot be known without measurement. This is not a zero-lag guarantee. Physical device testing remains necessary for a production release.

## Regression tests
103 new focused host assertions include actual report comparisons, alternative codec selection after weak baseline, fresh 24–240Hz device progression without upper bracket, fallback, rejected tiers, benchmark and GPU guards. All older regression suites and original Direct engine source invariants remain in place. Build and APK validation use local Android SDK/D8; physical device performance is not verified.

Upgrade the preview without uninstalling or clearing data. Smooth → Adaptive 480–720p, Smart optimize Automatic. No manual tier-by-tier testing needed; normal recordings supply evidence.
