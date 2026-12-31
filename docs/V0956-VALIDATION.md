# 1MB Recorder v0.9.56 · build 156

Install the signed Test APK over v0.9.55 Test. The application ID still ends in .v0954. The unsigned .v0944 archive in continuity requires the older package owner's original signing key. No credentials are included.

## Custom controls

Select Custom to reveal Resolution, Frame rate, Bitrate and Encoder above the existing Audio and Countdown rows. The first visit starts at up to 720p at 60 fps, automatic codec and bitrate. The previous Custom selection is restored when available. Each selected value is saved immediately. In the bitrate panel, choose Auto or confirm a manual value between 1 and 160 Mbps. Dragging or typing alone leaves the previous value intact. The storage estimate excludes audio and container overhead.

The picker filters by display size or maximum refresh. Checked refers to a setup previously accepted for the exact combination. Untested values remain selectable. Recorded well marks a recent successful setup on the same display and audio selection whose clean motion sample reached at least 90% of the requested rate under moderate or lower thermal load without detected overload. This is a historical indicator. It cannot guarantee sustained FPS or measure unique game frames.

Record runs the exact setup check before projection permission. Setup verification can reuse previously accepted evidence. The actual encoder and output checks remain active. On failure a previously checked alternative can be offered, with every value shown before acceptance. Choosing the suggestion saves it and leaves recording to the user. No automatic downgrade. Recent rejected results are temporary. A failed setup can be retried after the two-minute negative cache expires. Driver calls, thermal conditions and encoder contention can still prevent recording. The exact user-reported error was not available.

## Verification and build

From RecorderStudio with JDK 21, Android SDK 36, ANDROID_HOME, ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS configured, run bash tools/build_preview.sh. Sign the aligned APK separately. For desktop checks set RECORDER_CLASSES to the absolute app/build/manual-preview/classes directory and run bash tools/verify952.sh. The main regression run started before the final scroll and retry-message refinements. Focused checks were repeated separately. Logs are in verification. Older documentation and logs apply to the named versions.

Test on Android before release. Check upgrade, scrolling on narrow screens, text scaling, keyboard and slider, permissions, failed setup recovery, cancellation, heat, actual capture cadence, audio sync and file playback. No physical device or emulator run and no Gradle lint or release build here.
