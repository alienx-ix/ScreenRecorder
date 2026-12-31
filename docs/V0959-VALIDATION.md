# 1MB Recorder v0.9.59 · build 159

Install 1MB-Recorder-v0.9.59-Test.apk over the v0.9.58 Test build. The package still ends in .v0954 and the signing certificate matches. The signed APK has 176882 bytes. Its digest appears in verification/apk.sha256. The separate unsigned .v0944 file requires the older package owner's signing key. No signing secrets are included.

## Automatic bitrate

Custom now shows Resolution, Frame rate and Encoder, followed by Audio and Countdown. The video-only storage estimate is informational. The bitrate picker, slider and manual entry are removed. On upgrade the app removes both legacy bitrate preferences. Previously checked fixed-bitrate setups are excluded from automatic recovery offers. Eligibility evidence for automatic bitrate is separate from fixed-rate evidence. The exact resolution, FPS and encoder preference remain unchanged. Auto, Quality and Max selection logic is unchanged.

Custom uses the existing adaptive recording path. Its initial video budget accounts for dimensions, target cadence, encoder type and advertised bitrate range. The live controller tracks delivered cadence and sustained load. It can adjust bitrate while retaining the requested frame rate and size. Hardware may ignore a live bitrate request. Sustained FPS, output quality and file sizes depend on the device and screen content. 720p at 120 fps may require substantially more storage than a 2 Mbps target. Diagnostics include initial and last requested bitrate and measured video bitrate.

## Build and checks

Use JDK 21, SDK 36, ANDROID_HOME, ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS. From RecorderStudio run bash tools/build_preview.sh, then sign separately. Set RECORDER_CLASSES to the absolute app/build/manual-preview/classes directory for bash tools/verify952.sh. See verification for desktop logs. Earlier docs and reports apply to their named versions.

The migration replay simulates a saved 2 Mbps setup and prior rejection for 720p at 120 fps under Auto, H.264 and HEVC. Older manual inputs are retained in test fixtures to validate migration and isolation. Android device installation, real codec acceptance and actual recording quality remain unverified. No emulator, Gradle release build or lint run was performed here.
