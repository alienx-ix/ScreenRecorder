# v0.2.45 • Static screen timing

## Failure

The supplied HEVC recording contained 224 samples. Its header ended at 57.650009 s, and the last presentation time was 57.571028 s. The fragment sample durations added to 2.342760 s. A player that advances by sample durations can finish early. The originating phone player was unavailable.

## Change

When a fragment is saved without a known next video timestamp, its last sample initially gets a provisional duration. The writer now records a small hold marker in that fragment. At the next video fragment or clean stop it updates the four-byte duration if required. A subsequent video frame resolves the previous hold across any intervening audio-only fragments. Closed files use the movie end including any final audio tail. The earlier decode schedule for reordered video remains in use.

The compressed data is written once. A pending hold adds 16 bytes in the metadata plus a possible seek and four-byte update on the writer thread. No frames are synthesized and no extra video encoding or bitrate changes occur. The standard MP4 path and mode selection are unchanged.

Recovery checks each marked fragment using the protected original duration, then reconstructs that field from verified clocks. An interrupted duration write does not invalidate the media payload. Previous unmarked fragments retain their original checksum validation. After a hard crash, time with no surviving audio, video or confirmed stop timestamp cannot be inferred reliably. A single MP4 sample duration has a 32-bit limit, about 71.6 minutes at this timescale. Extremely long unchanging intervals beyond that bound are untested.

## Verification

The Python tools use FFmpeg, FFprobe, Python 3 and JDK 21. Run from RecorderStudio.

- python3 tools/static245.py /path/to/original.mp4 replays the specific external 640 × 1422 HEVC report. Both normal and forced idle runs preserve the 224 original packet payloads, decoded frames and presentation times. Durations add to 57.625318 seconds from the first sample at 0.024691 s. End time is 57.650009 s. Tests seek at five positions, replay one and four samples to a simulated 600 s stop, and reconstruct deliberately damaged mutable durations.
- python3 tools/staticAudio245.py generates a single frame plus 60 seconds of AAC in H.264 and HEVC. Both preserve all 2,813 audio samples and pass decode, timeline, repeat repair and torn audio-tail checks.
- python3 tools/reorder241_fallback.py tests reordered video and checks byte-identical repeat recovery. An initial test exposed a difference at the AAC tail. The final build resolves the last hold to the longer verified track end consistently.
- bash tools/check233.sh, bash tools/check235.sh, bash tools/check241.sh and python3 tools/integration229.py cover writer backpressure, file integrity, UI version wiring and simulated Android storage. Injected failures in the integration log are expected.
- python3 tools/longGap244.py and tools/Stalls244.java exercise sparse and reordered inputs. These ran before the last AAC-tail adjustment. The device replay, static audio, first-session fallback, integration and controlled stop tests ran with the final source.

These are host tests. A simulated ten-minute timeline does not measure ten minutes of physical device behavior. Test on the phone with Crash Recovery on, audio off and on, and the original player. Check playback length and the transition back to scrolling. No claim of universal player compatibility, zero lag or measured battery improvements.
