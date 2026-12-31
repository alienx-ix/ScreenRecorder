# v0.2.59 candidate (code 63) — exact-first Custom compatibility
Status: host-test candidate, not a verified hardware release. Do not ask the owner to repeatedly install it before physical device verification.

## Evidence
The actual earlier report records 864×1920 HEVC via GPU rotation at a 60-fps configured target (48.0 encoded FPS), which establishes that geometry and route were feasible then. No older successful 864p/120 exact live report was located. The owner reports it worked previously; do not dismiss that report. v0.2.54, .55, .57 and .58 exact 864p/120 start failures are genuine: codec output dequeue cancelled or codec released prior to the first frame. Failure precedes .55 retry orchestration. The underlying native codec/driver/resource cause cannot be identified from the final Java exception alone. v0.2.58 nonblocking startup polling and realtime operating-rate hint did not resolve the user's actual failure. Reverted that unproven experiment by building from .57's previously validated neutral format/engine and moving version to .59.

## Implementation
- On first Custom recording offer persistent Exact first + compatible fallback or Exact only; Settings → Encoder fallback changes preference. Enabled mode visibly stated in Custom and reports.
- Compatibility first tries exact tuple. Only pre-first-frame startup failures can move to lower FPS at same size (864/120 → 864/90 → 864/60), then smaller geometries. User-selected codec, audio and persisted resolution/FPS untouched. Exact-only path unchanged.
- Fresh target ranks live/configured and advertised candidates above speculative direct probes. Fresh tuples start using their normal format variant; existing exact runtime failure holds retained. Previously advertised 864p/60 GPU route prioritized ahead of unverified direct at that target.
- Remains inside one authorized projection; writer retired and surfaces/codec closed before replacement; never switches after first actual frame, after permission revocation, storage failure, stop, or thermal stop. No software encoder or artificial duplicate frames. 8 live attempts/32s cooperative shared retry budget.
- Actual requested and actual chosen tuple in saved report; startup status and exact errors recorded. No changes to audio, writer, recovery or rotation implementation.
- Max Native-first planner from .57 retained: 864p/60 credible profile precedes a smaller speculative profile in original fixture; Balanced unchanged.
- 87 compiled classes identical to .57; 9 changed; no writer/Fragments/MovieSink/RotateBridge/ClipStore/Recovery/Profiles/AudioWorker classes changed.

## Host tests
- 9,276 exact-first ladder and hardware evidence checks.
- 98 extracted production live-retry and one-time compatibility assertions including exact success, 90-fps fallback, 60-fps fallback, 720p fallback, single projection resize, settings preservation and failure safeguards.
- 5,672 previous ladder/rate/approval checks.
- 167 exact setup/history checks, 72 exact format key assertions, 6 cache checks, actual Max planner replay and 16,404 service gate, 564 finalization assertions pass.
- Signed candidate: 242,418 bytes, v2/v3 verified, zipaligned; under 1MB. Not shipped.

## Hardware release gate
Google Firebase console sign-in was initiated with owner's permission but secure credential flow was cancelled. No connected Android hardware is available. Only physical device runs can validate whether each target actually produces frames, exact 864p/120 recovery, game/scroll lag, actual cadence and heat.
Do not state the bug is physically fixed yet.

## Additional global-device audit, retained v0.2.59 candidate (not previously released)
The initial compatibility ladder exhausted its bounded retries on larger/high-refresh screens without ever reaching the lowest permitted workload. Fixed that before release. Reserve the minimum permitted 60-fps tuple at min(480p, native short edge), only for explicitly enabled Custom-compatible fallback. If one live attempt or <=7 seconds of cooperative startup budget remains, advance to that tuple. On the final tuple retain remaining route/format attempts, including for 480p/60 or smaller-native devices. No upscaling, fake frame insertion or change to 60+ FPS policy. If no hardware route works, report failure without publishing an empty recording. No changes to the non-Custom capture paths.
- 119,073 exact-first ladder, bounded retry reservation, rate and resolution checks (360–2160 pixel short edge, 60–240 Hz).
- 2,158 actual production planner invocations and 21,436 cross-device assertions using 14 simulated hardware/profile registries, varied API 24–36, display orientations/ratios, AVC/HEVC availability, 60–240 Hz, load 0–3, and explicit software-only registries. No claim of actual commercial OEM-device coverage.
- 551 actual extracted live-retry orchestration assertions; floor-only availability, higher-detail success, touch-free setup retries, time reserve, no retry after committed media/stop/revocation/heat/storage failure, prior settings retained.
- Full legacy verify952 regression passed (427,604 expanded stress checks plus other suites). Production Max planner fixture still prioritizes 864p/60 advertised route over speculative smaller profile.
- Signed candidate exactly 242,418 bytes. SHA-256 18b66bbe1104569d836c5dea6d5299859191a240c9826d0a4bd31eee7ed3b53d; signature v2/v3 and 4-byte alignment passed. Physical tests remain blocked.
- Final output cross-check: original 224-frame HEVC handset recording preserved with actual full 57.650009 s playback timestamp span, original compressed bytes and decode hashes; 10-minute and 80-minute static holds, decode, timeline and repair pass. H.264 and HEVC 60-second one-frame + 2,813 AAC samples full decode, exact timing, torn-audio recovery pass. No frame duplication. All media tests are host-side.
