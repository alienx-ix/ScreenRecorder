# v0.9.45 / 145 — Max moderate-load fallback fix

## Real v0.9.44 report supplied by Black
Max Native first requested 1080p/120, screen 1080×2400, active display **60 Hz throughout**, maximum 120 Hz. Background plan load tier 3; peak thermal status 2 (moderate); 0 advertised native, unverified native configuration probes present. Only **one** codec setup attempt: 640×1422 HEVC GPU rotate @120 target, 55.9 encoded FPS, 56.2 sample interval FPS, source peak 52.4, final 3.787s, 5.98 MB. No sustained writer pressure or congestion wait. This was not a failed 1080p hardware setup; untrusted native candidates were removed under moderate load. Their compatibility is unproven, not disproven by this report.

Advertised portrait 480×1066@120 and landscape 1920×864@60; reported AVC/HEVC width/height envelope 1920×1088. The 640p120 choice rewarded a high nominal frame-rate target even though active display and source were about 60. Max Native first now chooses higher supported detail at the current active cadence when moderate resources and active refresh is lower than the maximum, only if configured pixel rate is no greater than the original fallback. It can try one bounded same-component Direct profile with matching advertised landscape evidence; if setup fails, the trusted higher-resolution landscape route remains fallback, then prior ranked routes. No unlisted native experimentation under moderate load. Recent pressure, trial cooldown, explicit opt-out, battery saver and severe thermal restrictions stay respected. Cool/high-active/native-supported and Max Balanced paths remain. This is not a fixed 864/60 global lock; dimensions and active rate determine the choice. Actual source can change after start; a 60 FPS encoder target selected for the current lower active rate will not deliver 120 if display later switches higher. It reduces the priority of a speculative high-rate target only in the moderate-load Native-first fallback scenario.

## Reproduction
Production Profiles.list with deterministic mock decoder/encoder geometry and load envelope from the report, not a real vendor driver:
- v0.9.44: 640p@120 GPU leader; 540p@120 GPU, 640p@90 GPU.
- v0.9.45: **864p@60 Direct setup probe → 864p@60 listed GPU fallback → 640p@120 original ranked fallback.**
- 11 actual planner replay checks, 12 policy guard checks, and all prior regressions passed. 22 Auto planner 120/144Hz mock checks unchanged, 427,566 expanded stress assertions and original capture order tests passed. The 864p GPU route was advertised in the real report, but actual 864p setup/60 FPS/lag is not verified. Nominal pixel rate is a configured workload proxy, not measured GPU utilization.
- No change to original media capture engine, writer, bitrate or thermal protection from v0.9.44.

## Installation
Signed test APK **updates the v0.9.44 separate v0944-package test in place**, version code 145, same certificate 5deb1858f056be2754929de94c2ffc1decbef7aceaee1042b7c054bd82b35a4a. Original v0.9.43 Work v0941 package is different; matching original-package unsigned APK included in continuity/ for authorized Work signing, not direct installation. Keep existing app data.
