# 1MB Recorder v0.9.54 · build 154

This release starts from the source matching the attached v0.9.53 APK. Its SHA-256 was 019de953eb74a87733ba98de0f56a89045ef5efd488a7e5e28886174986d6a76.

## Installation

Install 1MB-Recorder-v0.9.54-Test.apk alongside the existing app. Its package ends in .v0954 and has a separate test certificate. Keep v0.9.53 installed. Its private settings and test results do not transfer. The original .v0944 signing key was unavailable. The continuity folder includes a separate unsigned .v0944 build for the original signer. Do not install the unsigned file directly. No signing credentials are included.

## Custom workflow

1. Select Custom and tap Run Test. A quick setup check uses the same exact encoder checks as v0.9.53. No projection, audio recording or video file is needed. Under normal load the first pass budgets up to 12 seconds and 24 attempts, reduced to 7 seconds and 12 attempts under moderate load. These are limits for starting work, not deadlines for a running driver call. Severe heat can delay the check.
2. Choose a suggested setup or open Video settings. A previously confirmed selection can go directly to the editor. Balanced rewards high frame rates and useful detail with a pixel workload penalty. High frame rate prioritizes FPS and Fine detail prioritizes resolution. Duplicates are removed. Suggestions rank tested configurations only. A setup test cannot prove sustained FPS or gaming performance.
3. Review changed values before applying a linked combination. Test & apply only checks the requested single change with every other value held constant. Failure leaves the previous selection intact. An exact one-field change already in the catalogue applies directly. Fixed bitrate estimates are approximate video-only sizes.
4. Test more options resumes the longer catalogue scan. Confirmed results are scoped by device build, orientation, dimensions, maximum refresh rate and color for up to 24 hours. Run Test can reuse these results. Closing a scan cancels it. The app checks the exact selection before requesting screen permission. It retains the live output checks, thermal protection and existing preset logic.

## Developer notes

Open RecorderStudio as a Gradle project. Use the guidedPreview build type for the separate package or portablePreview for the .v0944 signer. The supplied APK used Android SDK 36, Build Tools 36.0.0 and JDK 21 via the manual build path. From RecorderStudio, with ANDROID_HOME set and JDK tools on PATH, run

    export RECORDER_PREVIEW_PACKAGE=com.hakunaalabs.screenrecorder.studio.v0954
    bash tools/build_preview.sh "$PWD/app/build/custom54"
    export RECORDER_CLASSES="$PWD/app/build/custom54/classes"
    bash tools/verify952.sh

Sign the aligned output using an authorized key. See verification for host tests, build output, certificate and manifest. Test hardware is simulated. Physical-device startup, visual layout, driver compatibility, scan duration and actual recording performance remain unverified.

Signed test APK size is 176882 bytes. SHA-256 is 25277e75c8602c876ec29fe8804b98b5780975a8b4b75ca4ac5d4a8b8616b92a.
