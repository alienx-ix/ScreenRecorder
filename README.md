# ScreenRecorder

Hardware-direct Android screen recorder — real FPS, no fake frames.

## Status

Phase 1, v0.2.1. Proper app: professional UI with persisted settings,
countdown, audio modes, pause/resume and a recordings list.

## Features

- **Resolution** Native / 1080p / 720p (default 720p) and **frame rate**
  30 / 60 / 90 / 120 FPS (default 60), clamped to what the phone's
  hardware encoder actually supports — encoder name and supported
  width/height ranges are shown in the UI.
- **Audio** Internal (playback capture, Android 10+), Microphone,
  Internal + Mic (mixed), or None (default Internal). AAC-LC 128 kbps,
  44.1 kHz stereo, muxed into the same MP4. If permission is denied or
  audio setup fails, recording continues video-only with a clear note.
- **Codec** H.264 (Global) by default — plays everywhere. HEVC
  (Small size) is an option; if the phone has no HEVC encoder it falls
  back to H.264 with a clear note.
- **Bitrate** Auto / Low / High (default Auto), VBR with smart caps,
  always computed from the actual encoded size (after any fallback
  shrink), targeting roughly 10-25 MB/min for typical screen content.
- **Smoothness** selected FPS is clamped to the display refresh rate
  and the encoder input is capped at that FPS, so frame timing stays
  regular. Real frames only, never fake FPS.
- **Countdown** 3-2-1 with Cancel after screen-capture permission.
- **Pause / Resume** from the notification and in-app. Samples are
  discarded while paused and timestamps rebased on resume (video
  resumes on a requested sync frame), so the output has no gap.
- **Recordings list** from `Movies/ScreenRecorder`: play, share and
  delete (with system delete consent where Android requires it).
- Dark/light aware UI, settings saved between launches.

## How it works

`MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer`

- Frames go straight from the compositor into the hardware encoder.
  No CPU frame copies, no software encode, no compression during recording.
- No repeat-previous-frame: the encoded FPS is the real FPS, and the app
  reports frames, duration and real FPS after every recording.
- If the encoder rejects the requested size, recording falls back to a
  supported size with the same aspect ratio instead of failing.
- The muxer starts only after every enabled track's format is known;
  earlier samples are buffered, never written before `muxer.start()`.
- Errors are stage-tagged and never empty.
- Recordings are saved to `Movies/ScreenRecorder`.

## Build

Manual pipeline, no Gradle: `aapt2 link -> javac -> d8 -> zipalign -P16
-> apksigner (v2+v3)`. See `build.py`. Every build starts from a full
clean of `out/` so stale artifacts can never ship.

Requires JDK 17 and Android SDK build-tools 35.0.0 / platform android-36.
The debug keystore is generated locally by `build.py` and is never
committed.

- Package: `com.hakunaalabs.screenrecorder.prototype`
- minSdk 24, targetSdk 36
