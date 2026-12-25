# ScreenRecorder

Hardware-direct Android screen recorder — real FPS, no fake frames.

## Status

Phase 1, v0.2.4. Proper app: professional UI with persisted settings,
countdown, audio modes, pause/resume and a recordings list.
v0.2.2 added a Smooth (GL) frame-pacing engine (default) next to the
Direct engine, for A/B smoothness compare on the same scene.
v0.2.3 is a smoothness optimization pass (quality unchanged):
low-latency encoder mode, B-frames off, a separate muxer writer
thread so file writes never stall the encoder, urgent thread
priorities, capture size = encoder size (no GPU scaling step), and
pooled sample buffers in the hot loops.
v0.2.4 is smoothness-first: the UI shows the encoder's real max FPS
at the selected size and warns/clamps honestly when the selected FPS
exceeds the encoder max or display refresh; a Game Mode preset (one
tap: Smooth (GL), 720p, stable min(60, encoder max) FPS,
Internal + Mic, Auto bitrate); adaptive bitrate so 120 FPS no longer
doubles file size; a live FPS meter in the notification and app; and
a thermal guard that steps encoder bitrate down on severe heat to
protect smoothness.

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
  shrink). Above 60 FPS the bitrate grows sublinearly (adaptive), so
  120 FPS does not double the file size. The info line shows the
  estimated Mbps and MB/min max.
- **Game Mode** one-tap preset for stable gameplay recording; any
  manual setting change exits the preset.
- **Live FPS meter** rolling real FPS in the notification (~1/s) and
  in-app while recording.
- **Thermal guard** (Android 10+) steps encoder bitrate to 75%/60%
  on severe/critical heat, with a note in the result.
- **Engine** Smooth (GL) by default: the VirtualDisplay renders into a
  SurfaceTexture and a GL thread draws the latest frame to the encoder
  on an exact presentation-time grid (1:1 size, grid-aligned
  timestamps, latest frame wins, previous frame never repeated).
  Direct keeps the v0.2.1 path (VirtualDisplay straight into the
  encoder Surface) for A/B compare. GL failure falls back to Direct
  with a note.
- **Smoothness** selected FPS is clamped to the display refresh rate
  and the encoder input is capped at that FPS, so frame timing stays
  regular. Real frames only, never fake FPS. Results report engine,
  real FPS, stable FPS % and worst frame gap for both engines.
- **Countdown** 3-2-1 with Cancel after screen-capture permission.
- **Pause / Resume** from the notification and in-app. Samples are
  discarded while paused and timestamps rebased on resume (video
  resumes on a requested sync frame), so the output has no gap.
- **Recordings list** from `Movies/ScreenRecorder`: play, share and
  delete (with system delete consent where Android requires it).
- Dark/light aware UI, settings saved between launches.

## How it works

Smooth (GL): `MediaProjection -> VirtualDisplay -> SurfaceTexture ->
GL frame pacing -> MediaCodec input Surface -> MediaMuxer`
Direct: `MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer`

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
