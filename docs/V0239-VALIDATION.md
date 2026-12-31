# Screen Recorder 0.2.39 Test · version code 43

Install over 0.2.38 Test. Package com.hakunaalabs.screenrecorder.prototype.safe236, signing certificate and permissions match the earlier build. Private signing material is excluded.

## Three changes

- Recovery preserves the final static hold when the movie, track and fragment duration fields agree and the complete sidx table matches the verified media boundaries and timestamps. If evidence is missing or damaged, recovery uses the valid fragment timeline. Published files are untouched.
- At stop, Smart optimize checks the existing timing histogram for repeated long gaps. A moving sample with at least two gaps of four target frame intervals or longer (minimum 50 ms) at a frequency of at least one per five seconds is treated as uncertain. The histogram has 0.1 ms resolution in this range. Prior protections for longer pauses remain. This skips ambiguous motion learning without adding per-frame work, lowering the target or creating frames.
- Quality and Max show the planned and encoder-reported visible dimensions if they differ. Crop and rotation are accounted for. The message is separate from audio and heat warnings. No encoder restart or stop was added. Auto and Custom keep their existing validation.

## Verification scope

See verification for host logs. Includes generated H.264 and HEVC files with and without audio, idempotent repair, damaged metadata, seek checks, timing simulations and a test of the output notice block with simulated Android format metadata. Cold selection comparisons cover all four modes. No physical device was connected. Verify actual frame cadence, phone-specific encoder output and notification rendering on hardware. No FPS gain is assumed.
## Rebuild and test

Use Linux with JDK 21, Android SDK platform 36 and build tools 36.0.0, Python 3 and FFmpeg/ffprobe with AVC and HEVC. Export JAVA_HOME and ANDROID_HOME. Put the Java tools on PATH. ANDROID_PLATFORM_JAR and ANDROID_BUILD_TOOLS can override default SDK paths. Run these commands from RecorderStudio.

```bash
set -e
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/verify952.sh
python3 tools/check236.py
python3 tools/check237.py
bash tools/check238.sh
bash tools/check239.sh
bash tools/static239.sh
python3 tools/notice239.py
python3 tools/seek238.py
python3 tools/compare237.py > current-plans.txt
bash tools/heat231.sh
bash tools/check233.sh
bash tools/check234.sh
bash tools/check235.sh
python3 tools/landscape235.py
python3 tools/audio233.py
bash tools/static233.sh
bash tools/stress229.sh
python3 tools/critical232.py
python3 tools/integration229.py
bash tools/recovery228.sh
```
The preview build is unsigned. Sign it with your own test key. Signing secrets and historical APKs are excluded. Older notes and logs are historical.
For baseline comparison set COMPARE_ROOT to the extracted 0.2.38 RecorderStudio absolute path and run the same compare237.py script from this version. Compare its stdout with current-plans.txt.
