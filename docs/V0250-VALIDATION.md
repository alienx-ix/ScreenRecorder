# 1MB Recorder v0.2.50 (54) — recovery integrity and rare-edge safety

## Targeted fixes

### 1. Damaged initialization metadata cannot be falsely marked recovered

The independent v0.2.49 audit reproduced a positive fragment recovery count for invalid H.264/HEVC decoder configuration or sample descriptions, while FFmpeg could not decode the resulting file.

New fragmented recordings use a versioned session marker and a checksum of all immutable MP4 initialization metadata. The checksum excludes only the six known mutable duration fields and is stored outside the duration-map, both static checkpoints, and the largest seek index. The existing fragment and payload CRC rules remain unchanged. Recovery validates the initialization before modifying any fragment duration or truncating a file. A missing/damaged guard or invalid initialization defers recovery, retains the original file and its journal, and shows a clear pending metadata/duration reason instead of claiming the video was recovered. No new media scan, decoder or per-frame checksum operation is needed in the live recording path.

Legacy files remain supported; for those without an initialization checksum, recovery checks the actual generated moov/track/sample-description structure, codec-configuration record and required AVC/HEVC parameter sets before modifying the file. Valid v0.2.49 AVC/HEVC + AAC color-tagged files and the earlier 1 MHz-clock legacy sample repaired byte-for-byte. A legacy file cannot be retrospectively proven free from every bit-level corruption; malformed legacy files are retained, never deleted or marked recovered. An older app build cannot repair a new pending v0.2.50 initialization version; upgrade normally, do not downgrade or uninstall while a recording is pending.

### 2. Extremely long unchanged screens

The existing 100 kHz video timebase is retained, including its ≤5 µs rounding precision. A single MP4 sample has a finite 32-bit duration. If the saved video has not produced a newer frame by roughly 11 h 54 min 49.67 s of active time, the fragmented recorder requests a controlled stop with a clear reason and saves before the 11 h 55 min 49.67 s limit. Active motion, paused wall time, and ordinary recordings are not capped. A mathematically unrepresentable video sample duration is rejected rather than silently truncated or marked saved. The same defensive check applies to oversize corrupted/old checkpoints; pending footage is preserved. No artificial or duplicated frames, no reduced video-time precision, no extra constraint on the normal encoder pipeline. This is an explicit rare-format safety bound, not a claim that a single static sample can be extended indefinitely. Standard MP4 (recovery off) remains on the existing native muxer path.

### 3. Protect late saving in the background

The original eight-second wait and exact writer ownership gate remain. After capture/encoding/projection/audio release, a writer that still owns a pending destination keeps the existing service visibly foreground while finalizing, for up to an additional two minutes. Android 14+ transitions the existing foreground service to the documented shortService type; lower Android versions retain the current service while saving. No new permission or battery exemption is requested. The manifest adds only the shortService type, not a new permission. Notification reports Saving video; stale Pause/Stop/Start actions cannot terminate or restart the protected instance. Completion or bounded timeout removes foreground status; timeout does not release writer ownership, delete files, interrupt the writer, or erase crash recovery evidence. Android's timeout callbacks safely stop the service. OS force stop/resource termination can still happen; the persistent recovery marker remains the fallback. Source: https://developer.android.com/develop/background-work/services/fgs/service-types (Short service) and https://developer.android.com/guide/components/activities/process-lifecycle.

## Isolation and verification

- Profiles, EncoderTune, Writer, RotateBridge, AudioWorker, Custom checker, preview and all app permissions preserved. Policy source changes are limited to the newly explicit static-limit stop reason. MainActivity source change is version only.
- Four real AVC/HEVC + AAC outputs with and without color metadata compared between v0.2.49 and v0.2.50: media payload, fragment boxes, timestamps, seek table and file length identical. Only 18 bytes of private initialization integrity metadata changed; valid legacy audio/color files repair byte-for-byte.
- 4,316 targeted integrity and duration assertions: 1,360 individual immutable-header byte flips, 24 checksum-marker byte flips, mutable time fields, valid and damaged legacy AVC/HEVC, correct duration and overflow guard. Actual MovieSink test confirmed damaged initialization is not published or deleted, marker and file bytes retained, then valid control recovered.
- 40,000 fresh-seed pause/resume segments, 459,066 exact timestamps, 400,000 stale sync frames rejected, 1,440 checkpoint/stop-repair scenarios. 65 first-repair 7 µs-or-smaller rounding adjustments confined to mutable duration; repeated repair byte-identical.
- 564 executed host lifecycle assertions copied from actual service method bodies: immediate stop, API24–36 shortService transition, transition failure/fallback, timeout, completion, benchmark, exact writer ownership. Source checks also verify stale-command and timeout callback handling.
- 5,500 key fragments / 5,400 seek entries, exact repair and guard storage disjoint from the largest index.
- Full regression, original 58-second recording, static/AAC, timed gaps, cold seeks, storage, crash/recovery, thermal, Custom and battery tests are documented in separate evidence logs. These are host and actual compressed sample tests, not physical phone MediaProjection throughput.
- Signed APK is 230,130 bytes (under 1 MB), v0.2.50 / 54. SHA-256: e0dd33ae7c37ebc64a9d9d2514abc1be282a3f5a2e63d66e8cb3442596fd35a2. Signed APK payload matches unsigned build; continuity DEX identical. Android min SDK 24, target SDK 36, original signer.

## Installation

Signed .safe240 test APK supplied separately. Updates earlier compatible .safe240 test releases. Unsigned .safe244 continuity build requires original authorized signer. Keep your existing apps and recordings; never uninstall to upgrade. No private signing credentials or user media are included.

## Final results

Final source-built release completed verify952 (427,604 expanded assertions and full configuration/UI regression), 14 additional stress groups including storage/pending rows, restoration, writer/muxer integration, error injection, idle, high-FPS writer, audio and color. Original 58-second user clip: 224 genuine compressed samples retained, correct end, exact decode hashes and seeks. Static + audio verified through 60 seconds; 10/80-minute holds passed. Seven irregular AVC/HEVC real sample gap cases passed and 72 exact cold seeks verified on complete and repaired clips. All release checks passed; physical Android/OEM UI, actual hardware encoder/gaming throughput and lifecycle under real system memory pressure remain unverified.
