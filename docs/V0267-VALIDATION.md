# v0.2.67 / 71 — idle still color fidelity and flat MP4 integrity

## Baseline and changes
Exact user-supplied v0.2.66 source (SHA-256 c6d3e0bbe191dc3cc11253748d7e7abf80184b81ba873de4f2da385bc0aef261) and APK (SHA-256 b1203dfde2c7a758cb880765f5e63059693e2efd96adbb67806fdbeb03e970a7). The previous optional write-through failure remains removed. Candidate creation is entirely after original finalization. No changes to live profiles, frame pacing, bitrate, codec drain, writer, Fragmented MP4 engine, audio, battery, permissions, thermal policy, or storage/recovery logic; RecorderService/MainActivity changes are version strings only.

- Preserve source effective SDR color range and ISO VUI primaries, matrix and transfer on both AVC and HEVC PCM still headers. Compare decoder effective color as well as every YUV plane before publication. Conflicting/unsupported metadata fails closed; generated HDR stills are not attempted.
- The standard MP4 candidate now compares codec-specific data, video geometry/crop/rotation/color, audio configuration/duration, original sample flags, bytes and timestamps. Unknown or changed values reject the candidate. A newly generated in-band parameter set is marked avc3/hev1 on the **candidate only**, with a bounded flat-MP4 box parser and exact write verification.
- Preserve the existing post-stop transaction: original fallback when storage, time, heat, format, decoder, metadata or candidate publication fails. No synthetic FPS is reported.

## Verification (host)
- 8 real AVC/HEVC color fixtures: BT.709/BT.601 and full/limited range. 60 original decoded RGB frames unchanged per case; final still has exactly matching RGB and frame color metadata. 64 late RGB seeks across fragmented and host-remuxed flat MP4 at 10/30/55/57 s pass.
- 13 standard verification cases: clean accepted; all 12 injected metadata, config, audio duration, sync flag, geometry, rotation, HDR, audio sampling, payload, timestamp, anchor flag and unsupported flag mutations rejected (Android extractor doubles).
- Four real flat MP4 files (both codecs, normal/faststart, AAC): avc3/hev1 patch changes only entry tag and leaves all compressed samples, timestamps, and decoded frames unchanged. Wrong codec and truncated candidates rejected untouched.
- 18 real PCM YUV round trips across 9 geometries, up to 1440 × 3200; four predictive-tail tests with/without AAC and rotation; 72 exact cold seeks, repair and crash tests.
- 427,604 prior stress assertions, 7,657 idle-gate/finalization assertions, 21,452 cross-device planner assertions, 4,928 actual mode planner comparisons identical, 564 lifecycle assertions. Full verify952.sh passed.
- APK size 258,802 bytes. Signature and 16 KiB alignment verified. SDK 24–36 (min/target).
- Real Android MediaCodec/MediaMuxer/MediaStore, device players, physical FPS and thermal/battery performance were **not tested**; host media tests and test doubles do not guarantee every vendor accepts PCM, in-band parameter set changes or exact color extraction. If a candidate cannot be verified, the original is retained and idle seeking may remain unchanged. Existing files are unchanged. Post-stop full copy can add temporary storage and time; the prior 256 MiB and cooperative deadline limits remain.

## Build and package continuity
Signed test APK uses the available safe262 certificate (same as v0.2.62/v0.2.64 test; separate from user-supplied safe265 v0.2.65/v0.2.66). Keep the safe265 app installed and do not run both simultaneously. The included **unsigned** safe265 continuity build can only be signed using the prior safe265 signing key; signing material is not included.
