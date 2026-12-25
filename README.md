# ScreenRecorder

Hardware-direct Android screen recorder — real FPS, no fake frames.

## Status

Prototype v0.1.1. Video-only recording proof-of-concept; the proper app
(audio modes, pause/resume, recordings list) is planned in phases.

## How it works

`MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer`

- Frames go straight from the compositor into the hardware encoder.
  No CPU frame copies, no software encode, no compression during recording.
- No repeat-previous-frame: the encoded FPS is the real FPS, and the app
  reports frames, duration and real FPS after every recording.
- Resolution (Native / 1080p / 720p) and frame rate (30 / 60 / 90 / 120)
  are selectable and clamped to what the phone's hardware encoder
  actually supports — the supported ranges are shown in the UI.
- If the encoder rejects the requested size, recording falls back to a
  supported size with the same aspect ratio instead of failing.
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
