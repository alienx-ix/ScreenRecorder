# v0.2.69 (73) — recording publication integrity

Baseline: exact delivered v0.2.68 APK SHA-256 5f9753ae110a8a86322c8ff3549f2db6b575122640646ddba04770e5bc4224f2; source SHA-256 38f7af38d9c529d0b6d9c1fd913f06d684d365110b164409d9d7f99e07449055.

## Targeted fixes for independent v0.2.68 audit findings
1. **Early interrupted save:** Writer now durably journals the original finalized MP4 before entering any optional idle picture processing. If that fails, skip enhancement and attempt ordinary original publication.
2. **Damaged replacement:** sync the verified candidate and store its exact size and SHA-256 in the durable replacement journal before publication. Re-read the entire published candidate and compare the seal before retiring the exact still-pending original; recovery rechecks the seal again after a process interruption. Mismatch/empty restores the original. Proven empty owned replacement may be removed only after original is visible; nonempty visible corrupt or old unsealed replacements are retained rather than risk deleting user content. Read failure or time limit defers the pair.
3. **Ambiguous provider response:** once the journal owns resolution, neither candidate nor original is blindly discarded or published a second time by the writer. Resolve the actual pending/published/missing state and seal on retry. Successful sealed replacement converges to one published recording. New recovery hashing pauses when capture starts; a post-stop budget estimate avoids publication if a second seal cannot fit. API24–28 retains verified hidden scratch and atomic same-path replacement, with scratch sync before rename.

Only ClipStore, optional idle finalization, FileSeal269, Writer's post-finalization branch, and version strings changed. Normal video/audio packets, capture profiles, bitrate, true FPS, GPU/direct paths, ordinary MP4 muxer, idle header/VUI, thermal and mode rules are unchanged. No extra hashing/sync is performed on the live capture loop.

## Tests
- 82 actual production ClipStore lifecycle assertions against Android storage doubles. Reproduced and corrected all three audit faults; same-size corruption, zero-length published candidate, cleanup failure, ambiguous update/retry, same-name other URIs, old unsealed migration, recording-active pause and deadline fallback tested.
- 8 actual SHA-256 seal tests (same-size byte corruption, truncation, empty file, deadline, capture guard and >256 MiB).
- 10 post-stop Writer transaction tests, including early durable journal, rejected journal, ambiguous publication deferred and no double retirement.
- 427,604 expanded stress assertions; 4,928 identical mode planner outputs; 21,452 cross-device assertions; 7,657 idle gate/finalization assertions and 564 service lifecycle assertions. Full verify952.sh passed; final storage-only deadline guard independently retested.
- Re-ran v0.2.68 14 real predictive/B-frame/color cases, 64 earlier plus 56 extended late RGB seeks, 18 real PCM geometry round trips, 72 cold seeks, full audio/rotation, recovery, flat tag and metadata tests. All passed.
- APK 266,994 bytes, valid signature and 16 KiB alignment; exact rebuilt Android payload. Same safe262 identity as v0.2.68. SDK24 min, SDK36 target.

Real Android vendor hardware, MediaStore, MediaMuxer and player compatibility are not tested in this environment. Host faults are simulated; normal playback output and encoded bytes are tested with real media. The optional candidate needs extra temporary storage and bounded post-stop I/O; unsupported, hot, low-memory, low-space or slow conditions retain the original and may skip idle compatibility. No 100% all-device or zero-lag claim. Old already-visible nonempty duplicates are never automatically deleted. Unsigned safe265 continuity build requires the original signing key; no key is included.
