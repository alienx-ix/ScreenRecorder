# 1MB Recorder v0.9.57 · build 157

Install the signed Test APK over v0.9.56 Test. The application ID ends in .v0954. The separate unsigned .v0944 file is only for the older package owner to sign with their original key. Signing credentials are excluded.

## When checks run

With Custom active in the foreground the app schedules an encoder setup check 450 ms after selection or resume. It reuses recent exact evidence. A failed selection can prompt checks of up to 720p at the requested rate and then 60 fps with the same codec and bitrate. No suggestion is automatically applied. Open Resolution, Frame rate or Encoder to check options under the other selected values. Current selection comes first. Changing a setting, leaving the screen, or starting capture cancels pending work. No projection or microphone is used for these checks.

The picker has a shared budget of 18 seconds or 48 encoder attempts. The selected combination gets up to 18 attempts and a different row up to 12, with up to 5.5 seconds per combination. Not confirmed can mean the budget ran out or a temporary resource issue occurred. Reopening the list allows another pass. Unavailable is for a rejected combination or no eligible exact route. Setup checked means encoder configuration succeeded. It makes no promise about actual capture rate.

Record still validates the exact choice before asking for screen sharing. This check budgets up to 30 attempts and 8 seconds. Running driver calls can outlast these budgets. Diagnostics > Last Custom check shows the most recent record-time setup result and encoder counters. A two-minute cache retains explicitly rejected variants. A bounded pass stores its next route so another pass can reach a later compatible encoder option. Temporary errors stay retryable.

## Verification and build

Use JDK 21 and Android SDK 36. In RecorderStudio set ANDROID_HOME, ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS. Run bash tools/build_preview.sh and sign the aligned APK separately. Set RECORDER_CLASSES to the absolute app/build/manual-preview/classes directory and run bash tools/verify952.sh for desktop checks. The full regression run began before the final picker dismissal and alternative-order refinements. See verification for logs and the signed APK digest. Older reports are historical.

Injected AVC and HEVC mock cases cover reaching a seventh working option, full rejection, cancellation, cache and temporary failures. These do not reproduce the exact phone error. No Android device, emulator, Gradle release or lint run here. Verify on-device upgrade, thermal behavior, permission flow, fast option changes, live capture, audio and measured frame pacing. Previous 1080 × 2400 configuration failures may persist if no hardware encoder supports that size and rate.
