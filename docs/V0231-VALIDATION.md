# 1MB Recorder v0.2.31 • build 35

Install ScreenRecorder-v0.2.31-Test.apk over v0.2.30 Test. The package is com.hakunaalabs.screenrecorder.prototype.thermaltest. The signer matches the earlier test. The unsigned prototype in continuity requires the original signing identity. No private keys are included.

## Starting when hot

The temperature sheet checks current Android thermal status while visible and again on tap. Severe status allows a one-session reduced target after confirmation. The target is 480p (native if smaller), 60 fps, automatic direct hardware encoder and unchanged audio. A critical or higher status disables recording. After a critical or unavailable reading the sheet requires three seconds of continuous fresh readings below critical before enabling the button. A user tap is always required. No stored Custom settings change.

A critical transition during permissions, countdown or encoder setup still prevents capture. During capture it requests stop. If thermal callbacks cannot register but fresh status reads work, the reduced session continues with polling, targeting a 500 ms interval during the video drain loop. A failed read ends the reduced session. Timing depends on device scheduling. Missing thermal support on older phones remains a limitation.

The reduced path prefers a known working encoder option or a compatible option. If only one eligible hardware encoder is available it can retry with basic options. The setup budget remains two calls with a three-second window for initiating attempts. The screen remains visible until the lighter session starts. In Settings → Diagnostics → Last recording inspect START CHECK for approval, permission-time status, start stage, last check, peak status and monitoring. Encoder failures and critical heat have separate messages. An interruption before the service starts may have no new recording report.

## Build and verification

Use RecorderStudio with JDK 21, Android SDK 36 and build tools 36.0.0. Set JAVA_HOME and ANDROID_HOME, then run bash tools/build_preview.sh. See START-HERE-0230.md for crash recovery settings and earlier build details. Versioned historical notes apply to their respective builds.

Host checks include bash tools/heat231.sh, python3 tools/check_ui940.py, bash tools/check_launch941.sh, bash tools/check_device942.sh, python3 tools/replay947.py, python3 tools/integration229.py and python3 tools/check_baseline929.py. Logs are in verification. The reported incident had no thermal trace, so its exact cause is unconfirmed. UI checks are source checks, planner and storage tests simulate Android components. Device installation, real thermal transitions, encoder acceptance and game performance require physical testing. Use simulated thermal events on a test device rather than deliberately heating hardware.
