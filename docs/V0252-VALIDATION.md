# ScreenRecorder v0.2.52 (56)

The signed .safe251 test APK updates the v0.2.51 .safe251 test APK with the same certificate. Do not uninstall the earlier app. It does not replace the .safe240 v0.2.50 installation. The default unsigned build needs signing. No private signing material is distributed.

## Targeted correction

The earlier 66,667 microsecond test did not exercise frequent shorter gaps. The new synthetic trace contains twelve moving seconds with one 30 ms gap per ten intervals and nine shorter intervals keeping the average near 60. This reproduces the reported 72/720 count and score. The exact original trace was unavailable.

In Auto at 60, Policy.sessionStability now applies the existing moving-window advisory to post-capture learning. When that advisory fires, the effective score cannot exceed 0.89, below the 0.90 detail trial threshold. The raw percentile metric and measured FPS are unchanged. The score limit is a policy decision, not a measured FPS improvement. A same-size codec test may still be allowed. Earlier cached results are not retroactively rewritten.

Moderate or hotter Auto sessions and one-time reduced sessions cannot invalidate the stored detail proof, penalize the profile factor or unpin it. The overload path still sets temporary pressure limits and clears its transient trial counters. Cool overloads retain the old response. No encoder, resolution, bitrate, color, audio, mux or capture-loop change.

## Verification

From RecorderStudio use a full JDK 21, Android SDK 36 with build-tools 36.0.0, Python 3 and FFmpeg. Set ANDROID_HOME and JAVA_HOME. Run these commands.

```sh
bash tools/build_preview.sh
export RECORDER_CLASSES="$PWD/app/build/manual-preview/classes"
export ANDROID_PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
bash tools/check252.sh
bash tools/check251.sh
python3 tools/service251.py
bash tools/verify952.sh
```

See verification252 for current evidence and before/after tests. Prior verification folders are historical. Jitter252 exercises policy and a two-profile planner. hot252.py executes the actual post-stop branch against simulated preference writes. The heat test simulates overload, not a physical temperature run. The signed payload and certificate were verified. No connected Android device was available for installation, actual display FPS, image quality or gaming tests. Compare repeated continuous scrolling with the same settings after the update.
