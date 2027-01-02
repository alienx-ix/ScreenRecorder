# v0.2.117 (121) — full-duration playback compatibility

## Exact reproducer
The user-provided v0.2.116 report and Studio_20270102_093844_554.mp4 match: 35,595,825 bytes, 1,187 AVC video samples and 1,207 AAC samples, finalized movie boundary 26,484,333 µs. The final video timestamp is 26.426790 s, audio 26.463000 s. All samples decode on the desktop. Original is a fragmented MP4 (226 moofs/mdat pairs, 6 seek entries). Therefore the data did not stop at 5 seconds. Desktop playback is not the user's Android player; the exact vendor-player failure is not independently reproduced.

The old idle-seek path needs a long *final* still interval (>=1.5 seconds). This real clip's final interval is about 58 ms; it would not trigger it. Do not confuse this issue with low FPS or video truncation. The source is preserved.

## Narrow fix
- Leave MediaProjection, MediaCodec, capture cadence, bitrate, queue implementation, audio worker, and fragmented crash-recovery writer unchanged.
- After a normal capture and encoder release, a bounded lossless playback finalizer converts the completed, CRC-verified fragmented file to a conventional non-fragmented MP4 (ordinary sample tables). Reuses the original stsd, track matrix, color tags, video/audio bytes, exact decode/presentation clocks, durations, track offsets and sample flags. No re-encoding or artificial FPS.
- The existing long-tail verified still-anchor path remains for long static endings; recovery OFF standard path unchanged. Critical heat, unavailable space, unusually large sample table (>400,000 per track), timeout, corruption, or failed verification retains the original recovery MP4 and makes manual repair available. No new background work during capture. Conversion has a 6-second optional post-stop budget, temporarily needs room for another copy, and is checked for heat/memory. Original crash recovery is unchanged, even if the process is interrupted during finalization.
- New Records / three-dot / Repair playback action works for normal fragmented clips, not just a still ending. It creates a separate verified copy; original remains unchanged. Existing flat-file idle-tail tool remains available through the same action. The signed test is isolated from the production package.
- The saved output may still be fragmented when conversion is skipped; diagnostics disclose this. Do not claim universal Android-player compatibility until real device testing.

## Executed host verification
- The production converter processed the actual problematic clip. Exact per-track SHA-256 compressed packet hashes (1,187 video + 1,207 audio) and every PTS/DTS matched; 1,187 decoded frame hashes exactly matched. Playback-ready flat file 35,485,581 bytes. Final boundary 26.484333 s; desktop FFprobe reports video track duration 26.462740 s starting at 0.021590 s. Audio end 26.484333 s. Frames returned when seeking to 5, 10, 20, 25 and 26 seconds. No content or audio quality change.
- Eight real-media fixture combinations (AVC/HEVC, with/without audio, 0/3 B-frames, long still interval and idle flushes): exact per-packet hashes, PTS within 20 µs, matching decoded pixels; source immutable. Payload corruption in input rejected; mutated candidate rejected by readback.
- 427,604 policy/writer stress checks passed (including 38,400 simulated packets).
- 884 simulated production storage lifecycle assertions, 192 crossed recovery/fault cases passed. The test fixture's folder name was aligned with v0.2.116's renamed folder. No real Android behavior is asserted.
- Both original and test APKs built; identical classes.dex; signature v2/v3 on test, 16 KB alignment, ZIP CRC pass. SDK min 24, target 36. No added permission.
- Re-run `python3 tools/test_flat117.py`, `python3 tools/stress284.py`, `python3 tools/gallery284.py` with a JDK, FFmpeg/ffprobe and Python 3. The user clip is intentionally not included in the source project.

## Build and install
Original app ID com.onemb.screenrecorder; the supplied v0.2.116 APK signer SHA-256 d5664c5d488fe921cba3bbca5e83cc4dd9d59681f3a17a231506d693dc030a52. The ZIP did **not** contain the matching key.
- Signed isolated installable test: com.onemb.screenrecorder.playback117; 362,346 bytes. Install alongside old app, do not uninstall old app. Its gallery may not see the old app's recordings due to Android media ownership.
- `upgrade/ScreenRecorder-v0.2.117-OriginalPackage-Unsigned.apk`: sign in the original build environment with the existing key, never with a newly generated key for an installed package. Existing build.py supports RECORDER_UNSIGNED=1; output is unsigned if requested. For a separately signed test set RECORDER_TEST_PACKAGE explicitly. Signing command logs redact pass: arguments and refuse to generate a replacement debug key by default.
- A real handset test (motion + idle, device + mic, H.264/HEVC) is still required before Play release. The current original 26-second clip is independently repaired and can be played without installing an APK.
