# 1MB Recorder v0.2.60 (64) — targeted automatic fallback UX and Native-first Max selection
This is a software-tested build. User's v0.2.59 screenshot is real-device evidence: requested 864p/120, automatically selected 864p/90 HEVC Direct, saved 4 s at 79.5 actual encoded FPS. The v0.2.60 Max outcomes are model replays, not physical results.

## Changes
- Automatic exact-first compatibility is default when preference absent (including fresh install). Existing explicit Exact-only selection remains respected. Custom Record does not open the v0.2.59 first-use choice sheet. The preference is accessible once in Settings. Android consent, severe/critical thermal checks, storage and teardown barriers remain.
- The amber label describes **exact target** failure/unavailability and automatic fallback state, not a failed saved recording. Saved banner and actual output remain separate.
- In Max Native-first, reuse only a recent (<24h) actual first-frame proof for the exact unadvertised hardware format (build fingerprint, geometry/orientation, component/MIME, rate, bitrate, color, variant). Retain that successful Custom quality bitrate rather than blindly reserving the higher Max bitrate for an unadvertised route. Do not copy its measured cadence, claim verified sustained Max FPS, or reuse a held/failed/expired variant. Only Normal load and no recent pressure qualify; explicit Smart Optimize OFF remains respected.
- Moderate-load Native-first accepts a credible higher-detail profile at the same/lower configured pixel workload even when active display is at its maximum. Ordinary advertised-only Normal selection retains the prior equal/lower-workload guard. Previously live-start-proven Normal profile may use up to 1.50× prior configured workload only at the same or lower target rate; this is a bounded setup opportunity, not a promise of low lag or sustained cadence.
- All other modes, writer, audio, MP4, recovery and active frame handling remain unchanged. A reused Max exact format that fails before any frame is invalidated temporarily without changing user's Custom settings. Max live runtime failures are not automatically restarted; ordinary Max setup failure retains its existing ranked alternatives.

## Verification
- 71 actual compiled default/migration/status tests, plus entry/thermal/Android consent wiring checks.
- 551 extracted live retry orchestration checks (same v0.2.59 Custom engine).
- 17 new production Max replay assertions: model of Qualcomm-like limited portrait registry with stored exact proof picks 864p/90 HEVC Direct at 17,468,006 bps in Normal load, 864p/60 HEVC GPU route under Moderate load. Balanced retains existing selection; previous exact failure, expiry and color separation verified. These are simulated profiles, not physical capture.
- 2,158 production planner invocations across 14 simulated registry profiles, API24–36, 60–240 Hz; explicit software-only rejection.
- 4,928 byte-identical planner outputs for Auto, Quality, Balanced Max and Custom comparing v0.2.59 to v0.2.60 across devices, route settings, load, codec, and actual format evidence seeds.
- Full existing software regression suite, including 427,604 expanded stress assertions.

## Physical device release gate
Only the prior v0.2.59 compatible outcome reported by the owner has physical evidence. v0.2.60 actual Max recorder/thermal performance and broad OEM coverage remain unverified. No universal zero-lag or universal genuine 120 FPS claim.

## Final verification receipt
- 512 compiled Max exact-proof failure revocation and original Custom guard assertions, 16,404 service gate checks, and 564 late-finalization lifecycle checks passed.
- 21,452 cross-device production planner assertions passed. 4,928 unrelated planner output lines matched byte-for-byte.
- 71 compiled classes are byte-identical vs v0.2.59. In particular Writer, Fragments, MovieSink, AudioWorker, RotateBridge, ClipStore and Recovery classes all match; changed source files are MainActivity, RecorderService, Profiles and Policy. Runtime capture-loop changes are limited to classifying pre-first-frame failure of the reused Max format and diagnostics, not packet/pacing logic.
- Signed test APK 242,418 bytes, SHA-256 749cb006964df68bd8bf96807bf73135d6141732ef26a23986e3d1cc07f7d31e. APK v2/v3 signature, four-byte alignment, package continuity and version 0.2.60/code64 verified.
