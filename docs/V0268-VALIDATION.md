# v0.2.68 / 72 — safe idle compatibility and interrupted replacement

Baseline: exact delivered v0.2.67 APK (SHA-256 32e138df51e431d3d762362b87500bd7d138b75882264bae95037d69f1a4e204) and source (SHA-256 cc62e0ae92750684eb5773f5c09513a9f327d6a3a9f07a2947c9a314f658cff3).

## Confirmed issues addressed
- HEVC generated PCM IDR now sets no_output_of_prior_pics_flag=0. The old 120 FPS B-picture fixture decoded 239 instead of 241 pictures; this fix preserves all 240 original pictures plus the one playback-only still. Copied/vendor HEVC IDR anchors also clear the flag with checked RBSP re-escaping, without altering original compressed samples. For potentially reordered AVC, choose the safe PCM path rather than an unproven repeated IDR; the legacy optional hardware method skips unproven AVC reorder.
- Explicit source AVC/HEVC SPS VUI is parsed after stop (8-bit progressive 4:2:0 only); preserve exact ISO transfer, primaries, matrix, range, SAR and chroma location when signaled. This resolves the generic Android SDR transfer alias (e.g. SMPTE170M vs BT.709). Unsupported/ambiguous SPS, HDR, decoder or pixel/color result preserves the original.
- A verified replacement pair is committed privately **before** publication. On Android 10+, recovery resolves the pair ahead of publication/fragment recovery, blocks linked pending files when uncertain, retires only the exact owned pending original after verified candidate publication, and never deletes an already-visible original. Both original and candidate pending: prefer original unless original is missing. The original finalized file also has a publication journal. API24–28: hidden scratch in the same directory, atomic rename over the unpublished original only after verification; the writer publishes that path once. Abandoned hidden scratch is cleaned only by its private journal. Pre-existing visible duplicates are not deleted.
- Removed experimental live surface reconnect. Existing "Screen refresh" preference maps to Automatic, which can request a keyframe but never detaches the display during idle.
- Removed fixed 256 MiB copy exclusion. Extra space is checked against actual available storage; cooperative deadline and existing heat/memory eligibility stay in force. Separate candidate storage/time is necessary for original safety; unsuitable cases save the original and may retain previous seek behavior.

Live mode selection, codec settings, frame pacing, bitrate, audio, thermal and pressure policy remain unchanged. Changes are restricted to optional idle helper (no live reconnect), post-stop candidate handling, journal recovery, version/UI labels. Original recordings are not re-encoded; one independent playback still is excluded from capture FPS. No zero-lag claim.

## Host verification
- 14 real AVC/HEVC predictive-tail cases, 30/60/120/144 FPS, actual B-picture streams (2/4 B pictures), AAC and rotation. All original compressed video/audio packets, decoded RGB frames and original sample timestamps preserved; 56 late seeks pass, explicit VUI matches, including SMPTE170M transfer and BT.2020 SDR. Exact reproduced HEVC 120 FPS B-picture case restores 241/241.
- 64 additional RGB late seeks across eight BT.601/BT.709 full/limited range fixtures, fMP4 and host-remuxed flat MP4; all colors and pixels preserved.
- 1,538 copied HEVC IDR flag and escaping checks. 63 production ClipStore journal/ownership/crash/legacy-rename checks, including failed publication, provider unavailable, deletion retry and prior visible originals untouched. 7 isolated writer finalization transactions.
- Actual >256 MiB copy and injected deadline fault test: original retained. This does not measure phone storage speed.
- 427,604 stress assertions; 7,657 idle gate and failure checks; 4,928 planner outputs identical; 21,452 cross-device planner assertions; 564 lifecycle checks. 72 cold seeks, 18 PCM geometry round trips, audio/rotation, crash recovery, and strict flat MP4 verification passed.
- Rebuilt signed test APK 262898 bytes, APK signature and 16 KiB alignment verified; same safe262 identity as v0.2.67. Minimum SDK24; target SDK36.

## Limits
Physical Android vendor encoder/decoder/player, MediaMuxer and MediaStore, actual gaming FPS, battery/heat, and native post-stop latency were not exercised. Host tests include real FFmpeg decode/seek plus deterministic Android doubles. No promise that every device/player accepts PCM or meets the cooperative deadline. When uncertain, the original is retained; existing videos are not modified. Safe265 continuity unsigned build requires the prior key (no signing secrets included).
Stale same-name separate-URI journals and idempotent repeated reconciliation also passed in the final 63-case suite.
