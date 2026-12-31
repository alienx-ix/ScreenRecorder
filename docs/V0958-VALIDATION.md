# 1MB Recorder v0.9.58 · build 158

Install the signed Test APK over v0.9.57 Test. The application ID ends in .v0954. The unsigned .v0944 build in continuity is for the older signing key holder only. No signing credentials are included.

## Automatic Custom checks

Select Custom or change a value. While the recorder is open and idle, a 450 ms delay lets rapid edits settle. The selected setup is checked first. A smaller option up to 720p at the same requested rate is considered early, then conservative 60 fps alternatives and other available encoders, resolutions and frame rates under the current settings. User settings never change as a result of a scan. The selected manual bitrate is part of the exact key. The scanner does not exhaustively test every cross-product of 160 possible bitrates and all display and codec values.

Opening a picker prioritizes its rows. Grey options are unavailable with the current combination. Changing another field can make them available. A selected unavailable setup leads to Review settings where previously checked alternatives can be accepted explicitly. Success is cached for up to 24 hours and rejection for up to two minutes. Unconfirmed results remain selectable. Incomplete checks can retry twice with 500 ms and 1400 ms backoff subject to budget, cancellation and heat protection. Foreground scans have a shared limit of 45 seconds or 132 setup attempts. A recently rejected selection or open picker can receive one further refresh as cached rejection expires. Individual driver calls can run beyond these budgets.

Record cancels pending discovery, then checks the exact setup before screen permission. It has an eight-second budget for starting up to 30 attempts including retries. No background scan records screen or audio. Setup success cannot establish sustained frame rate. Recording errors can still occur on particular devices. Diagnostics > Last Custom check contains the record-time check when attempted. The recording pipeline and Auto, Quality and Max ranking are unchanged.

## Build and validation

Use JDK 21, Android SDK 36 and set ANDROID_HOME, ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS. From RecorderStudio run bash tools/build_preview.sh then sign separately. Set RECORDER_CLASSES to the absolute app/build/manual-preview/classes directory for bash tools/verify952.sh. See verification for logs. The regression run began before final queue ordering, expiry refresh and lifecycle refinements. Custom replays and UI source checks were repeated. Older documents refer to their named releases.

Desktop replays use simulated Android codec data. No physical Android recording, emulator UI, Gradle release build or lint run here. Verify upgrading, disabled choices, fast mode changes, interruptions, thermal behavior, encoder release, audio, playback and frame timing on phones. Native 1080 × 2400 at 120 fps may still be unavailable.
