# v0.9.29 / 129 — measured Classic baseline, minimal change

## Selection rationale

Use the exact v0.9.21 source delivered earlier (100.2 encoded FPS on the user's physical phone, 108.3 moving-window FPS, 15.4/31.2 ms p95/p99, 273 ms maximum gap). Later v0.9.26 achieved 90.1 full / 109.7 moving-window FPS, v0.9.28 Classic 65.2 full / 104.6 moving-window FPS, and v0.9.28 Native 98.9 full FPS. User reported foreground lag also with Native. These clips are not identical workload benchmarks: compare magnitudes and user feedback, not causal guarantees. The user requested the good FPS APK with small optimization, not another new engine.

## Exact change

- Original v0.9.21 profile scoring, resolution ladder (480–720 adaptive), chosen codec, bitrate, hardware configuration, capture path, synchronous drain, writer copy/queue, encoder tune, storage, audio, Auto/Quality/Custom, pause/stop lifecycle retained. No async/Native trials, speculative larger quality challenger or priority/rate override.
- Direct hardware Smooth only: capture source PTS and drain arrival before the unchanged writer copy and enqueue; finish codec release before computing local frame cadence and motion counters, while preserving the same input timestamps and counter ordering. Other modes and GPU path unchanged. No extra thread, timer, copy, callback, frame cap, duplicate frame or post-processing.
- Isolate Smooth scoring/pressure evidence from the later experimental preview builds with a new preview scope. User preferences, validated geometry/configuration history and recording files are not removed. The Work signing continuity flavor retains the original scope.
- Preview v0.9.29 updates Dot-signed .v0925 releases in place. Work continuity flavor .v0920 requires original Work signer, not included. Experimental native one-shot is intentionally omitted.

## Validation

Host policy, Writer mock, geometry matrix, timing fixtures and regression tests; signed, zip-aligned SDK/D8 preview. No connected physical Android device; no measured gain or zero-lag claim. The optimization only removes local statistics from codec slot hold; real impact may be small. The original phone benchmark is the reference, not a result for this APK.

Compare a 15–30 second continuous scroll under the same conditions (Smooth Adaptive, display max, Audio Off) and inspect full and moving FPS/intervals and foreground responsiveness. No developer settings or tracing necessary. If there is a regression, preserve the older signed APK/source as rollback.
