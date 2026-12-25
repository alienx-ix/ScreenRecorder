# 1MB Recorder

Hardware-direct Android screen recorder — real FPS, no fake frames.
Target: final Play Store app under 1 MB (currently ~50 KB, no libraries).

## Status

v0.2.6, fix after the v0.2.5 phone test failed (scroll + 120 FPS +
Smooth (GL) = full lag, poor quality, phone performance affected):
Direct is now the default engine (zero extra GPU pass), Smooth (GL)
is hard-capped at 60 FPS effective with the reason shown in the UI
and result (90/120 FPS is Direct-only, still divisor-snapped to the
encoder's real max), Auto bitrate floors at ~6 Mbps at 720x1600@60
generally (not Game Mode only) and FPS above 60 counts at 0.6x so
per-frame quality does not collapse. Game Mode uses Direct (scrcpy
model). Earlier v0.2.5 hybrid (internet + GitHub research + deep
code analysis). Effective FPS snaps to
clean display-refresh divisors (120 Hz -> 120/60/40/30) within the
encoder's real max — no judder values, Game Mode never collapses to
30 when the encoder sustains 40+. Quality bitrate (bpp 0.07 H.264 /
0.05 HEVC, Game Mode ~6 Mbps floor at 720x1600@60, VBR), explicit
High profile + BT.709 limited colour, hardware encoder verified
(never silently software), graduated encoder fallback, countdown
inside the foreground service (switching to a game during countdown
is safe), stop-while-paused and audio-pause discard fixes, audio
started after the VirtualDisplay for A/V alignment, 48 kHz audio,
lower thread priorities, non-blocking writer enqueue, O(1) live FPS,
landscape capture when started in landscape.

Earlier: v0.2.4 smoothness-first (encoder max FPS detect, Game Mode
preset, adaptive bitrate, live FPS meter, thermal guard); v0.2.3
optimization (low-latency, B-frames off, writer thread); v0.2.2 GL
frame-pacing engine + Direct A/B; v0.2.1 H.264 global default / HEVC
option with actual-size bitrate; v0.2.0 Phase 1 proper app.

## Features

- **Auto Best** device analysis (cached): per-size/codec encoder
  max -> clean FPS table in the UI and result; default set by the
  app on first launch/upgrade, re-appliable by button.
- **Resolution** Native / 1080p / 720p / 540p / 480p (default =
  Auto Best), orientation from the display at record start, and
  **frame rate** 30 / 60 / 90 / 120 FPS snapped to a clean refresh
  divisor the hardware encoder actually supports; unsustainable
  options disabled/marked with the real effective rate.
- **Game Mode** one-tap preset: Direct engine, Auto Best smooth
  size, stable divisor FPS up to 60, Internal + Mic, Auto quality
  bitrate. Any manual setting change exits the preset.
- **Engine** Direct default (recommended 60 FPS for scroll/game). Smooth (GL), hard-capped at 60 FPS: VirtualDisplay -> SurfaceTexture ->
  GL thread draws the latest frame to the encoder on an exact
  presentation-time grid (buffer always consumed, latest wins,
  previous frame never repeated). Direct: VirtualDisplay straight
  into the encoder Surface with encoder-side FPS cap. GL failure
  falls back to Direct with a note.
- **Audio** Internal (playback capture, Android 10+), Microphone,
  Internal + Mic (mixed at 0.7x gain), or None (default Internal).
  AAC-LC 128 kbps, 48 kHz stereo, muxed into the same MP4. Permission
  denied / setup failure degrades to video-only with a clear note.
- **Codec** H.264 (Global) by default — plays everywhere, High
  profile where supported. HEVC (Small size) optional; falls back to
  H.264 with a note. Hardware encoder is verified and named in the
  result; software encode is never silently used.
- **Bitrate** Auto / Low / High (default Auto), VBR, always computed
  from the actual encoded size. Auto floors at ~6 Mbps at
  720x1600@60; above 60 FPS bitrate counts at 0.6x. Low stays the
  small-file option. Info line shows engine, selected/effective FPS,
  encoder name/max, estimated Mbps and MB/min max, and any cap
  reason in plain words.
- **Countdown** 3-2-1 inside the foreground service with Cancel
  (app overlay + notification); switching apps during countdown is
  safe.
- **Pause / Resume** from notification and in-app. Samples discarded
  while paused, timestamps rebased on resume (sync frame), stop
  while paused discards until EOS — output has no gap/jump.
- **Live FPS meter** rolling real FPS in notification and app.
- **Thermal guard** (Android 10+) steps encoder bitrate to 75%/60%
  on severe/critical heat, with a note in the result.
- **Recordings list** from `Movies/ScreenRecorder`: play, share,
  delete (with system delete consent where Android requires it).
- Dark/light aware UI, settings saved between launches.

## How it works

Direct: `MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer`
Smooth (GL): `MediaProjection -> VirtualDisplay -> SurfaceTexture -> GL frame pacing -> MediaCodec input Surface -> MediaMuxer`

- Frames go straight from the compositor into the hardware encoder.
  No CPU frame copies, no software encode, no compression during
  recording, no libraries.
- No repeat-previous-frame: encoded FPS is the real FPS; results
  report engine, encoder, frames, duration, real FPS, stable %,
  worst gap, dropped samples and MB/min.
- Encoder fallback is graduated (all keys -> mid keys -> minimal ->
  aspect-fit size) instead of failing.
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

- Package: `com.hakunaalabs.screenrecorder.prototype` (final Play
  package still to be decided)
- minSdk 24, targetSdk 36
