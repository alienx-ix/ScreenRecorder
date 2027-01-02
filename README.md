# 1MB Screen Recorder

Smooth Android screen recording in an app under 1 MB — by Hakunaa Labs.

- **Package:** `com.onemb.screenrecorder`
- **Version:** 0.2.116 (versionCode 120)
- **Launcher name:** 1MB Recorder (full name inside the app and on Play: 1MB Screen Recorder)
- **Licence:** Proprietary — [Licence](https://alienx-ix.github.io/1MB-Screen-Recorder/licence.html) ([LICENSE](LICENSE)). All rights reserved.
- **Privacy:** [Privacy Policy](https://alienx-ix.github.io/1MB-Screen-Recorder/privacy.html) ([PRIVACY.md](PRIVACY.md)) · **Terms:** [Terms of Use](https://alienx-ix.github.io/1MB-Screen-Recorder/terms.html) ([TERMS.md](TERMS.md))
- **Modes:** Auto · Quality · Max · Custom (fresh open starts in Auto)
- **Honest FPS:** real encoded frames only — no fake, repeated or interpolated frames
- **Offline:** no network permission, no ads, no analytics; recordings stay on your device in `Movies / 1MB Screen Recorder`
- **Crash recovery:** fragmented MP4 protection, on by default
- **Size:** ~0.33 MB APK (manual `aapt2 + javac + d8` build, no heavy libraries)

Build: `python3 build.py` (JDK 17 + Android SDK, targetSdk 36, minSdk 24).
Set `ANDROID_HOME`/`JAVA_HOME` if they are not on PATH. Image resources are
stored as text in `res-images/*.b64` and restored byte-for-byte by build.py,
so a fresh GitHub clone builds directly. Signing: set `KEYSTORE_PATH`,
`KEYSTORE_PASS`, `KEY_ALIAS`, `KEY_PASS` for a release key; without them a
local debug key is used (prototype only, never for Play).

---

## History

Earlier version notes below are historical; package/name before v0.2.110 were
`com.hakunaalabs.screenrecorder.prototype` / "1MB Recorder".

# v0.2.64 • See [idle-tail candidate validation and limitations](V0264-VALIDATION.md).

# v0.2.62 • See [current validation and package instructions](V0262-VALIDATION.md). Diagnostic wording only.

# v0.2.61 • See [current validation and package instructions](V0261-VALIDATION.md). Earlier entries are historical.

# v0.2.60 • See [current validation and package instructions](V0260-VALIDATION.md). Earlier sections are historical.

# v0.2.57 • See [current validation and package instructions](V0257-VALIDATION.md). Previous sections are historical.

# v0.2.55 • See [current validation and package instructions](V0255-VALIDATION.md). Previous sections are historical.

# v0.2.54 • See [current validation and package instructions](V0254-VALIDATION.md). Entries below are historical.

# v0.2.53 • See [current validation and package instructions](V0253-VALIDATION.md). Entries below are historical.

# 1MB Recorder v0.9.60 / 160

Recording list, Custom checks and idle writer shutdown improvements. See V0960-VALIDATION.md for details and test scope. Older entries are historical.

# 1MB Recorder v0.9.59 / 159

Custom now selects bitrate automatically. See V0959-VALIDATION.md for migration, checks and build steps. Earlier sections are historical.

# 1MB Recorder v0.9.58 / 158

Automatic Custom compatibility, retry and recovery. See V0958-VALIDATION.md for limits and build steps. Earlier entries are historical.

# 1MB Recorder v0.9.57 / 157

Automatic foreground Custom checks, live option status and resumable encoder probes. See V0957-VALIDATION.md for checks and limits. Older sections are historical.

# 1MB Recorder v0.9.56 / 156

Custom controls now appear inline. See V0956-VALIDATION.md for exact start checks, historical status labels, build steps and limitations. Earlier sections are historical.

# 1MB Recorder v0.9.55 / 155

Custom now opens directly into a draft editor with video size estimates and exact Check & save validation. See V0955-VALIDATION.md for installation, workflow and checks. Earlier sections are historical.

# 1MB Recorder v0.9.54 / 154

See V0954-VALIDATION.md for the guided Custom setup, exact selection checks, updated test package and build instructions. Earlier records below apply to their named versions.

# 1MB Recorder 0.9.47 · build 147

Read V0947-VALIDATION.md, V0946-VALIDATION.md, V0945-VALIDATION.md and V0944-VALIDATION.md and the source archive START-HERE.md. This update keeps Auto / Quality / Max / Custom and hardware surface capture, and fixes the identified competing Auto selector and related diagnostic/reliability issues. Hardware-only 60+ FPS TARGET remains, not a guaranteed actual FPS floor.

The independently signed Test package v0944 updates the v0.9.44–0.9.46 independent preview and remains separate from the v0941 Work preview. Original-package updates require the exact original Work signing key; the unsigned original package is included for that purpose. No signing credentials included.

Build with Android SDK 36 and JDK 17+ using Gradle 8.13. `./gradlew :app:assemblePreview` preserves the original package; `:app:assemblePortablePreview` uses separate package v0944. For the SDK/D8 preview, set ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS and run `bash tools/build_preview.sh`. Set RECORDER_PREVIEW_PACKAGE to com.hakunaalabs.screenrecorder.studio.v0944 only for an independent test. See tools/verify944.sh for checks.
