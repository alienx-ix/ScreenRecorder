# ScreenRecorder v0.2.57 (61): format diversity, explicitly approved compatible fallback, Max Native-first

## Physical reports and confirmed application defects

This independent test is continued from Dot v0.2.55 / 59 and uses v0.2.57 / 61 because the user's later Max report already identifies another v0.2.56 / 60 build. That other build's APK/source was not available for independent byte comparison. The physical reports supplied by the user, not an assumed identical package, motivate these fixes.

**Custom v0.2.55 report:** requested 864p/120, actual 864×1920 target; Android Light thermal; 0 advertised, six setup probes. Live attempts:
1. c2.qti.hevc.encoder Direct, compatible variant 1: IllegalStateException · Pending dequeue output buffer request cancelled.
2. c2.qti.avc.encoder Direct, variant 1: same.
3. c2.qti.hevc.encoder.cq Direct, variant 1: same.
4. c2.qti.avc.encoder GPU rotate, variant 1: IllegalStateException (message unavailable).

The previous automatic retry changed encoder components/routes but never changed the actual optional format variant: all four used variant 1 (SDR metadata and KEY_MAX_B_FRAMES=0). Truly Basic variant 2 and HEVC GPU route were not live-tested by that run. This scheduling gap is confirmed. It is not proof that any single optional key caused the device driver error. [Android AOSP MediaCodec source](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/android16-release/media/libstagefright/MediaCodec.cpp) shows the reported cancellation is returned when a pending dequeue operation is canceled; it does not identify the device-specific reason the codec changed state.

**Max v0.2.56 report:** requested 1080p/120, active 120 Hz, Android Normal/load tier 0. Four native Direct probes rejected configuration. The hardware advertised 864×1920 @60 GPU rotate (coded 1920×864, evidence 2) for both codecs. Despite Native-first, the planner placed a smaller 720×1600 @120 speculative H.264 Direct discovery first; the recording saved at 720p and 79.8 encoded FPS during a 3-second sample. This is an observed application priority issue: the speculative Direct discovery displaced the higher-detail advertised fallback. It does not establish actual 864p/120 availability; the advertised 864p profile is 60 FPS. 864×1920×60 = 99,532,800 configured pixels per second, versus 720×1600×120 = 138,240,000 pixels per second. GPU composition still has independent overhead; pixel-rate comparison is not a measure of game FPS.

## Changes

### 1. Exact Custom: diversify format as well as routes
- When a prior live-start failure exists, try genuinely Basic variant 2 (no optional color/profile/VBR/MAX_B_FRAMES keys) first, then Enhanced variant 0 as needed; consider actual previously confirmed real-start evidence before new probes. Preserve exact width, height, codec if selected, FPS intent, bitrate policy, and audio. Never duplicate samples or silently lower Custom settings.
- Cover both physical Direct/GPU paths and both codec families if Encoder Auto permits, rather than using the same variant on different component names. Exact component + MIME + orientation + format variant is attempted at most once per capture setup. After four basic live failures diversify enhanced format on prior core routes.
- Bounded application-level startup retry of up to six live attempts / 26 seconds, using the existing single authorized VirtualDisplay. The failed codec and empty writer are released in order; short vendor resource-settle delay only after unsuccessful startup. No extra allocations or format changes during active capture. A native call can itself take time.
- Allow an initial natural sync frame before requesting a sync frame at 2.2 seconds; no rapid immediate startup keyframe commands. Regular active recording and resume behavior is untouched. Driver exception class and available diagnostic code/message, format option, route and bitrate appear in the report, even when message is null.
- All failure evidence remains temporary and exact. Only a real sample committed to the writer confirms live startup; setup-only checks do not change live-failed status.

### 2. User-approved Compatible recording (optional, one recording only)
User requested: if 864p/120 fails, try 864p/90 before making resolution smaller. Exact Custom remains default. After a live failure or unavailable configuration, Record offers Retry exact settings, Use compatible settings once or Edit settings. Only an explicit tap on Use compatible settings once authorizes the application to temporarily lower the target:
- Example original 864p/120, active display max 120: first 864p/90, 864p/60, then 720p/120, 720p/90, 720p/60, and lower tiers if required.
- Respect the originally requested upper resolution/FPS and explicit codec, audio, color, storage/heat controls. Original stored settings are not written by the fallback. Compatible session uses a service-local Settings copy. A single existing authorized VirtualDisplay is reused, with resize only when explicitly approved compatible settings change geometry. Failures before the first genuine frame may replan; never switch codecs/resolutions after a sample is accepted.
- Retry budget up to 8 live attempts / 32 seconds, two attempts at same original spatial tier, then bounded lower-tier checks. Every success still requires real first-frame validation. Show original request and actual selected settings in the report, and advertise compatible recording status. No automatic downgrade if exact mode is retained or permission is canceled. Do not promise an actual target FPS just because hardware accepted it.

### 3. Max Native-first: correctly prioritize advertised higher detail before smaller speculative discovery
- Compare against the actual planned backup, including the speculative Direct discovery, not merely the older backup list. Prefer a higher spatial tier with credible hardware support, sensible cadence, adequate quality, no measured instability/blocked state, Normal load and no recent pressure, only if its **configured pixel workload does not increase**. Keep original smaller discovery as later fallback.
- User report capabilities replay: 1080p probes remain first, then advertised 864p/60 HEVC GPU fallback rather than 720p/120 first. Balanced remains original cadence/detail ranking. Heat/memory/storage protection retained. This intentionally chooses detail first ONLY in Native-first; actual video rate may be lower than Balanced.
- This is a supported-profile prioritization correction, not a claim of 864p/120 or guaranteed native hardware availability.

## Package and verification

Signed APK: 238,322 bytes, min API 24, target and compile SDK 36, version 0.2.57 / 61. No permissions added and no network permission. Exact payload comparison and continuity DEX validated. Test APK replaces independent .safe240 test package; included unsigned .safe251 continuation requires the original authorized signing key. Do not uninstall a differently signed Work installation or delete earlier recordings.

Final production class comparison confirms identical bytecode for Writer, Fragments, MovieSink, AudioWorker, RotateBridge, ClipStore, Recovery, BatteryReliability, RecorderApp and EncoderTune versus v0.2.55. Changes confined to startup selection, policy, service wiring, Custom UI and version metadata. Format construction and automatic bitrate formulas themselves are unchanged. Existing compressed-media playback, crash recovery and writer engine remain intact.

Dedicated tests:
- 8,027 exact format diversity/sync timing assertions; four basic format codec/path combinations then two Enhanced; same format not repeated on all routes.
- 140 lifecycle/start safety guard checks.
- 66 extracted real same-display orchestration and user-approved one-shot compatibility assertions: witnessed 864/90 twice, 864/60 twice, then 720/120, exactly one virtual display creation/one resolution resize; saved original settings unchanged and no retry after user stop/accepted samples/unsafe storage/heat/revocation.
- 5,672 deterministic compatibility ladder assertions.
- 134 Native-first detail selection/workload/thermal guard checks.
- Actual Profiles list replay using user-reported dimensions/capability constraints: native 1080 candidates then 864p/60 GPU as first backup, Balanced 720p/120; 167 legacy exact-profile/runtime tests, 72 actual MediaFormat key checks, 1,010 sparse timing safety checks, 93 jitter regressions and 16 history migrations passed. See final verification logs.

Physical device performance is not tested here. Host simulation proves application ordering, not that Qualcomm or any particular hardware will encode every combination. User's physical logs confirm the earlier failure and planner selection; only the application-side gaps have been corrected with code/test evidence. If the entire exact sweep still produces no live frame, use the explicitly approved compatible recording path. A working older exact report or actual old source/APK would be required to attribute remaining vendor failures to a specific prior component/format rather than guess. No claim of universal perfection or zero lag.

Final source regression run `verify952.sh` completed with exit 0, including 427,604 expanded stress assertions plus integrated device/adaptive selection, Custom options, capture/UI/permission and gallery checks. Eight final targeted suites completed with exit 0, including 55,735 targeted checks, 16,404 service combinations, overload/thermal tests, 564 late-save lifecycle tests, Writer/MovieSink integration, original 224-frame 57.650009-second HEVC static/video seek reconstruction and 60-second AVC/HEVC + AAC idle-frame recovery. Recompiled source and exact APK payload matched.
