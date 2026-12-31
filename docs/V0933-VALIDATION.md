# v0.9.33 / 133 — Measured adaptive Direct quality

## Actual feedback (120 Hz handset; nonidentical content/durations)
| Build | Direct H.264 output | Full encoded FPS | Motion-only FPS | Stability | Full p99 interval |
| --- | --- | ---: | ---: | ---: | ---: |
| 0.9.29 | 480×1066 | 110.7 | 114.9 | 1.00 | 17.5 ms |
| 0.9.32 | 640×1422 | 101.3 | 106.0 | 0.92 | 32.9 ms |
| 0.9.31 | 720×1600 | 79.6 | 93.0 | 0.87 | 45.4 ms |

640p proves that the encoder accepts its exact high-rate direct geometry despite incomplete capability metadata. Its pixel count is about 78% higher than 480p, with lower measured cadence. This is a useful intermediate option, not a proof of zero lag. Neither these numbers nor nominal physical refresh independently measure unique rendered game frames. The 144 Hz handset has no comparable report; no results are transplanted to another device.

## Targeted change
- The original v0.9.29 Classic direct capture, MediaCodec drain, compressed writer, GPU fallback, audio and file recovery are unchanged; only between-session selection, evidence persistence, and version/about text change from v0.9.32.
- Existing strict measured detail selection remains first preference. Otherwise, select the largest **previously configured** direct hardware profile at the same target rate with motion >=88% of target above 60Hz, >=90% of best qualifying exact local motion, and tail-aware stability >=0.90; at lower refresh use tighter 95%/97% cadence floors. Newly recorded evidence additionally requires full interval FPS >=80% target. This explicitly trades a bounded portion of measured cadence for substantially better detail, not a fixed 480p lock.
- Honor device fingerprint, exact actual geometry, target, component, MIME, bitrate, audio, color and capture scope. Reuse matching direct manual results in Adaptive. Legacy raw evidence is accepted only when the older detail decision timestamp matches the validated recording; legacy lack of full-FPS evidence is marked internally by zero, not fabricated. The next qualifying recording persists full-FPS evidence. A later failed/rejected recording invalidates it. Evidence expires after 24h.
- No new speculative trial replaces a measured retained profile; prior Classic setup fallback remains. Existing recent pressure, hardware validation, explicit locks, opt-out, and foreground benchmark guards remain. No live resolution switching and no artificial frames.
- For this report set, the 640p result passes the new measured intermediate policy while 720p does not. Host tests reproduce this decision and test different refresh rates and failure cases. Actual app preference history has to be present and fresh; clearing app data discards the evidence. New devices learn from their own results.

## Usage
Upgrade the installed Dot-signed preview without uninstalling or clearing its data. Choose Smooth → Adaptive 480–720p (rather than the manual 640p Direct lock). No manual tier-by-tier test is required. Record normally. Reports distinguish configured target from actual encoded cadence.
If recording pressure occurs, the existing fallback uses a lighter profile next time. Performance varies across devices, scenes, thermal state and concurrent game load; absolute zero lag or 120/144 genuine FPS is not guaranteed.

## Validation
Host tests: 140 new near-maximum selection checks, existing policy, writer, device matrix, source, load, adaptive detail, bridge and stress tests. Compiled and signed with Android SDK 36 / D8 preview. No attached physical Android device; no new measured FPS claim. No signing secrets.
