# 1MB Recorder v0.2.32 • build 36

ScreenRecorder-v0.2.32-Test.apk uses the same test package and signer as v0.2.31 Test. The unsigned prototype in continuity requires the original signer. Signing keys are excluded.

## Recording when hot

The live temperature sheet uses Android thermal status. It separates the risk from the temporary target, with a thermometer, text labels, a cancel action and a fresh check on tap. It never starts automatically. Let the device cool whenever possible.

- Severe (3) offers a temporary 480p 60 fps target.
- Critical (4) needs separate approval to attempt 480p 30 fps using direct hardware encoding with a surface input rate limit. Smaller screens keep their native size. Audio is unchanged. Saved mode preferences remain intact. Setup may fail if no suitable encoder is available. Actual FPS depends on load.
- Other recordings reaching Critical request stop and save. Start a new clip with approval to use the 30 fps target.
- Emergency (5) or Shutdown (6) hides Start and requests stop on detection for all recordings. The app tries to finalize available footage. Shutdown may interrupt the save. With recovery enabled, incomplete fragments can be lost.
- Callback delivery and polling depend on OS scheduling and device support. Earlier Android versions may lack thermal status. No temperature in degrees maps universally to these levels.

## Build and checks

In RecorderStudio set JAVA_HOME to JDK 21 and ANDROID_HOME to an Android SDK with platform 36 and build tools 36.0.0. Run bash tools/build_preview.sh for an unsigned preview. Sign locally using your own test key for a separate installation. See verification for test logs and signed APK checksums.

Host tests include tools/heat231.sh, tools/check_ui940.py, tools/replay947.sh and tools/critical232.py (Python, Java, FFmpeg and ffprobe). The latter exercises synthetic 480×1066 AVC and HEVC media with timestamp and decoded frame comparisons plus interrupted writes. No physical device or emulator UI verification was performed. Test the sheet using simulated thermal states on a test device, including permission, countdown, pause, emergency, recovery and large fonts. Do not deliberately heat hardware. Sustained performance, real audio sync, emergency save and OEM behavior remain unverified.

Older release notes describe historical behavior.
