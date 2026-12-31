# 1MB Recorder v0.2.61 (65) — Max-only detail and motion correction
## Actual preceding evidence (v0.2.60, user phone only)
- Max: 864p/60 HEVC GPU rotate, 53.6 actual encoded FPS, Moderate thermal; 856 GPU callbacks, 444 frames submitted, 411 discarded by 60-fps source-paced admission; zero storage/queue pressure.
- Custom: same phone, 864p/90 HEVC Direct, saved 12s at 60.2 actual encoded FPS under Moderate thermal. Previous v0.2.59 result 864p/90 at 79.5 real encoded FPS in a short Light-thermal recording.
- These observations prove the exact Direct configuration can start and produce footage; they do not prove 90 sustained unique game FPS.

## Scope
Max Native-first selection and pre-first-frame startup only, apart from the explicitly requested neutral Custom status label. No fixed 864p or device/chipset identification in ranking policy.

## Logic
- Preserves ranked native possibilities but a real/verified faster, sufficiently detailed alternative may precede a slower native fallback when the joint score wins. Smaller spatial tiers do not win solely from advertised-only FPS metadata.
- Fresh exact previously working Direct format (same device fingerprint, dimensions, bitrate, rate, codec, path, color, actual live variant) may enter Max at Moderate thermal only with known Moderate temperature, no low-memory state or battery saver, no recent rising thermal forecast/pressure, and at most 1.50× the prior rotated profile's raw pixel rate. No explicit realtime priority/operating-rate hint. Existing severe/emergency protection remains. Warm proof expires at 15 minutes, and current FPS is never inherited or advertised as measured.
- Max first-frame confirmation uses previously exercised same-projection startup retry path. Failed exact setup variant is scoped and temporarily held, no duplicate route/format attempt; alternative profiles ranked, bounded attempts/deadline with lower credible workload reserved late. Geometry can resize only before initial real video. Stop, revoked projection, heat, storage error or accepted footage disallow retry. No duplicate video samples.
- Retains all ordinary writer, muxing, recovery, audio clock and frame pacing methods. Android system capture consent remains.
- Custom top status uses “Automatic fallback” or “Review settings”; previous exact error stays in diagnostics and saved banner shows actual output. Custom selection/fallback behavior unchanged.

## Verified software
- 212 actual production Max model/policy checks including known 864p/90 Direct at Moderate, preserved 864p/60 prior route, pressure/forecast/memory/thermal guards, proof expiry and dynamic other screen sizes. Native high-rate candidate retained, slower native can be reordered behind materially better evidenced combined score.
- 575 extracted shared first-frame orchestration assertions including Max alternative geometry on the same existing projection, no retry after real frame, storage failure/revocation/stop/heat, no duplicate projection.
- 30 preparation/cache/thermal/memory/saver/forecast checks; 71 preference/UI label checks; 256 exact runtime fault guards.
- 2,158 production planner calls; 21,452 cross-device registry assertions. 4,928 identical non-target Auto, Quality, Balanced Max and Custom plan cases versus v0.2.60.
- Host-only, not physical chip verification.
- Full regression verify952 passed, including 427,604 expanded assertions; 16,404 service gate and 564 finalization cases pass.
- Host-media independent output checks: original 224-sample HEVC clip retains full 57.650009-second playback, compressed bytes and decoded hashes. 10-minute/80-minute static cases, H.264 and HEVC video with 2,813 AAC sample 60-second static footage, decode, timestamp and torn-tail repair pass.
- Signed APK 242,418 bytes, v0.2.61/code65, v2/v3 signature and 4-byte alignment verified, same test package and signing key as v0.2.60.
- SHA-256 27d559ab8c955040d0a35734cc506055c3679804b7cb2d5aee3bd93f437a2392.
