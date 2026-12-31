# 1MB Recorder v0.2.47 (51) — interrupted idle and resume protection

## Baseline and scope

This independent test build continues the uploaded Work v0.2.46 (50), exact APK SHA256 656be1619eb37eb58581b7373ff4683eba3ca9700a0a02ed5a4e9444dba8dc7b. Its source and signed payload matched. The user-provided v0.2.46 audit evidence identified two concrete related defects. Both were independently reproduced and fixed here. Source changes are limited to Fragments, MovieSink, Writer, Policy.Timeline, RecorderService (plus version labels/tests/docs). No codec negotiation, GPU submission, mode selection, resolution, target FPS, bitrate, compression quality, audio mixer, or new recording permissions were changed.

## H1 — preserve already checkpointed idle time when an encoder or writer fails

The production Writer/MovieSink/Fragments with Android test doubles reproduced v0.2.46 publishing a single-frame clip with 8,333 microseconds duration despite a valid 57,500,000 us active-clock checkpoint. The pending marker was cleared, although manual repair could recover that time.

The finalization path now distinguishes an explicit capture boundary from a nominal fallback. It uses only an actually committed checkpoint associated with the exact current fragment sequence and committed file end. It never extends an explicit earlier stop using an older future checkpoint. A failed fragment write may already have provisionally resolved an earlier sample duration: if a matching checkpoint would be lost, the valid prefix is deferred to checksum-verified pending recovery rather than published with a misleading short duration. Standard MediaMuxer is unchanged. The saved-duration report uses the finalized recording duration when there is no explicit stop duration.

Tests: both actual sample-duration and metadata checks reach 57,500,000 us for an encoder-error-style unknown stop and a genuinely injected Writer storage failure, with one real sample, zero duplicates, and no pending publication marker after successful recovery. Explicit 58s, earlier 50s, newer committed prefix 60.008333s, paused clock, no checkpoint, repeat repair, and incomplete-fragment recovery all pass. A clean earlier confirmed boundary clears any later stale slots so repair cannot re-extend it.

## M1 — reject stale pre-resume pictures using clock-domain evidence

The old static age heuristic rejected a pre-resume picture only if its age was under five seconds. Reusing a five- or ten-second-old sync sample as an origin added that time to the next active picture.

The new Timeline tracks whether accepted timestamps are consistent with the monotonic clock, including slow initial outputs that later establish the domain. In an established absolute domain, a packet before resume is rejected regardless of age. Relative-clock encoders reanchor to active time rather than comparing an unrelated epoch against wall time. A clear relative-clock reset is accepted only after corroborating advancing low timestamps and a fresh sync; ambiguous single packets remain rejected. No extra work on the codec input/GPU path. The already accepted normal timestamp mapping and no-duplication behavior are preserved.

Tests: 11 clock/domain schedules, 128 delayed old keyframes, slow first-output domain establishment, known-clock ages including 4.999999/5/10 seconds and one hour, relative reset and ambiguous reset, 60/90/120/144/240 fps real-packet cadence. All 2,400 decoded frames match, 10-us video-timebase rounding <=5 us, no artificial extra samples, no gap above 1.5 expected intervals in these regular fixtures.

## Background behavior

RecorderService is a non-exported Android foreground service with mediaProjection and microphone service types as needed, an ongoing notification, projection callback, and explicit user/OS stop reason. Moving MainActivity to the background or closing its UI does not stop the service; its onPause/onDestroy cleanup is UI work only. No always-on wake lock, battery-optimization exemption, or external connection was added. Android can still terminate the process, revoke projection, stop the app, or enforce heat/resource restrictions. With Crash Recovery enabled, complete valid fragments and a surviving active-clock checkpoint can be recovered on the next open. The latest checkpoint may lag actual capture due polling/storage/power loss; no guarantee of zero lost time or zero kills.

## Verified limitations and continuity

The v0.2.46 original user clip replay retains all 224 packets, decoded frames, and its 57.650009s movie duration (video ticks round to the nearest 10 us). The static hold length and previous long-gap fixes are retained. A synthetic reordered final sample can have a minor presentation-end difference from headers by a frame interval; this existed in v0.2.45 and is not evidence of the reported 56s truncation returning. FFmpeg accurate seek into the tail of a single very long sample can return no frame even with a valid standard MP4 control; physical OEM player behavior remains unverified. No physical Android phone or reliable Android hardware emulator capture was available during this audit. No zero-lag or universal codec/player guarantee.

The signed APK is the independent .safe240 test package and can update that same signed test line. It cannot overwrite Work .safe244 because the original Work signing key is not held by this environment. Keep the existing application/data. The included .safe244 continuity APK is unsigned, for the authorized original signer. No private signing credentials or original user screen recording are included.

## Final test results

- 26 regression command groups, six previous reordered/long-gap media groups, seven targeted writer/stop/recovery groups, two explicit sample-end variants, three final affected repeat tests, four byte-identical no-B controls, and final boundary/cadence tests passed.
- Three historical test scripts in v0.2.46 assumed 1 MHz raw VIDEO timestamps. Updated only their expected video ticks to 100 kHz; audio expectations, packet/decoded-frame checks, and all recovery assertions remained. All three now pass.
- All 1,536 cold configuration plan rows byte-identical to v0.2.46; regular no-B AVC/HEVC outputs with and without color metadata are byte-identical.
- Original 224-packet MP4 replay, normal and forced-idle, plus one/four-frame 10/80-minute holds, continuous AAC, 80-minute gap/real moving stream, previous initial reordering and recovery tests pass.
- Final small guard revision affects only broken fragment finalization: the compiled delta from pre-guard release is Fragments.class / Fragments$Index.class, other classes unchanged. The final boundary, error/exception, crash, and cadence tests were rerun.
- Signed APK 221,938 bytes; version code 51; SHA-256 d0b57e67ac6e982141a6987bfa795dcf9607ff31b4bcab216d99f857c9e69db9; v2/v3 signature, alignment and source payload match.

The uploaded .46 was also audited separately. All four previously reported fixes passed the original recording replay and hard tests. The added 83 corrupt/torn checkpoint slots, three legacy MP4 copies, six actual stop sample timelines and seven irregular multi-gap cases passed. Both findings in the supplied audit were reproduced. We did not modify the user-provided APK or recordings.
