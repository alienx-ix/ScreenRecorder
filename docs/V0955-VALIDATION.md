# 1MB Recorder v0.9.55 · build 155

Install 1MB-Recorder-v0.9.55-Test.apk over the v0.9.54 Test build. Both use com.hakunaalabs.screenrecorder.studio.v0954 and the same signing certificate. The signed APK has 168690 bytes and SHA-256 3fe8a3cfe28bac37aae7410abc7af626d134b06d642fff38321e78b45d440f94. The separate unsigned .v0944 file under continuity is for the older package owner to sign with their original key. Signing credentials are excluded.

## Using Custom

Tap Custom to edit a private draft. It starts with the saved Custom values, or up to 720p at 60 fps with automatic codec and adaptive bitrate on a first visit. Select resolution, frame rate, codec and bitrate in any order. Tap All to expand a row. Native and Max follow the display. A video-only storage estimate uses the requested bitrate or an approximate codec budget. Audio, container overhead, alignment, thermal load, encoder limits and content affect actual results.

Check & save validates the exact draft before switching modes. Closing the editor discards edits. Back to settings during verification returns to the draft. A failed setup keeps the draft open. When possible, a one-field suggestion uses a previously confirmed combination on this display, otherwise a simpler candidate. Applying a suggestion edits the draft only. Check again to save. A temporary rejection may require waiting before retrying.

The editor replaces the mandatory multi-profile scan and suggestion screens. Diagnostic tests are still available. Exact checks can use cached evidence and otherwise budget up to six setup attempts within 7.5 seconds. A driver call can outlast the budget. Recording rechecks eligibility before screen permission. Thermal and display guards remain. Existing capture, Auto, Quality and Max policies are unchanged. Setup success does not establish sustained FPS.

## Build and verification

In RecorderStudio set ANDROID_HOME, ANDROID_PLATFORM_JAR for SDK 36, ANDROID_BUILD_TOOLS and a JDK 21 PATH. Run bash tools/build_preview.sh and sign the aligned APK separately. For desktop checks set RECORDER_CLASSES to the absolute app/build/manual-preview/classes folder and run bash tools/verify952.sh. See verification for logs. The full desktop run began before the final back-navigation and display review changes. UI source checks, settings and Custom replays were run separately on the final revision. Older verification folders and historical documentation refer to earlier releases.

Manual checks still needed on phones include upgrade and saved settings, narrow screens, font scaling, rotation during editing and verification, heat and cancellation, real encoder acceptance, playback, measured cadence, audio sync and gaming impact. No device or emulator run, Gradle release build or lint run was performed here.
