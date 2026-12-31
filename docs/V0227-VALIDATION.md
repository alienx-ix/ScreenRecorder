# 1MB Recorder v0.2.27 • build 31

This is a test port based on the available v0.9.60 RecorderStudio source and the v0.2.26 APK (build 30). The original v0.2.26 source and signing key were unavailable. Source equivalence and migration are unproven. Older notes, versioned tests and reports are historical.

The separately supplied signed APK installs as com.hakunaalabs.screenrecorder.prototype.thermaltest with its own settings. Keep the existing app installed. The unsigned APK under continuity uses com.hakunaalabs.screenrecorder.prototype and requires the original signing identity for updates. Test migration before distribution. No private keys included.

## Behavior

On phones reporting severe Android thermal status, Record offers Cancel or Record anyway. Consent covers one recording with a 480p short edge (native if smaller), a 60 fps target, automatic bitrate and direct hardware encoding. Audio and countdown remain selected. If that setup cannot start or monitoring is unavailable the attempt ends. No synthetic frames. Device temperature, encoder performance and frame delivery can still vary.

The service checks heat through startup and countdown. A newly severe reading without consent cancels startup and requires another tap. Critical or worse blocks start and requests stop during capture. Saving depends on encoder and storage completion. No thermal guarantee on devices lacking reliable status reports, including Android versions below API 29.

## Build and verification

Use RecorderStudio with SDK 36 and JDK 21. See tools/build_preview.sh for the SDK-only build and app/build.gradle for package variants. Run bash tools/verify952.sh and python3 tools/replay947.py from RecorderStudio. See verification for build, regression, targeted and signing logs. Desktop tests use simulated Android components and source checks.

## Physical testing still required

- On a test device with simulated thermal events, cancel the warning and confirm no recording begins. Accept once for each mode and confirm saved settings after stop. Check a second start requires fresh consent.
- Change status during permission, countdown and active recording. Verify critical stop, MP4 playback and recovery after cooling. Avoid deliberately heating hardware.
- Check real game performance, frame timestamps, battery use, audio sync, rotation, long captures, unavailable encoders and low storage across vendors. No sustained FPS or crash-free claim.
