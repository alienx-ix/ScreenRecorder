v0.2.22 CHATGPT MERGE: writer thread packet pool (queue full drops non-key, never stops), pacing/load measurement + bitrate step, auto learning heavy->lighter good x2->step-up, PerformancePoint encoder confidence, honest session report, Policy tests in tools/. Kept: full native Auto clean60 (120 proven only, never 90 on 120Hz), Smooth720@60, Quality full60, no Settings/Custom, simple dark circle, System+Mic default, crash safe. Earlier:
v0.2.21 EXCELLENT ALGORITHM: Direct MediaCodec Surface zero-copy main all sound, full native Auto clean FPS (120 only if hardware achievable proves native, else 60, never 90 on 120Hz), Smooth 720@60, Quality full@60 High, probe AVC/HEVC, float cap I2s no B repeat500 BT709 VBR thermal internal+mic AAC160 fallback plain Unique FPS, simple dark no Settings. Earlier:
v0.2.20 CRASH FIX: v0.2.19 loadPrefs upgrade called applyMode->updateSelectionUi before buildUi (null views, auto-close). Fields-only applyModeFields during load, UI guards, corrupt-prefs safe defaults, probe fallback note. Smoothness/design unchanged. Earlier:
v0.2.19 MORE SMOOTHNESS/FPS: Smooth 720@90 one-time default, FPS-first fallback (smaller size same FPS before FPS drop), bitrate load tune (720@90 ~10.4Mbps, full1080@60 Auto ~15.6Mbps, quality floor kept), audio load factors, mono mic, MediaRecorder thermal pre-step, setVideoFrameRate correct (setCaptureRate is time-lapse, deliberately not used), Unique FPS result. Earlier:
v0.2.18 PROFESSIONAL ONLY: Settings UI removed entirely; dark home circle record, Auto/Smooth/Quality chips, one Sound line (System+Mic/System/Mic/None), Recent; app auto-selects size/FPS/codec/quality (Auto stable, Smooth 720@90 guarded, Quality 1080@60 guarded). Earlier:
# 1MB Recorder

Hardware-direct Android screen recorder — real FPS, no fake frames.
Target: final Play Store app under 1 MB (currently under 50 KB, no libraries).

## Status

v0.2.16 MOCKUP V2 REDESIGN: dark black home, center red circle record, Auto/Smooth/Quality chips only, Recent, Settings bottom; Smooth=720 target 90 FPS guarded plain note, Quality=native 60, Auto probed stable; research bitrate 720@90 ~12Mbps. Earlier:
v0.2.15 SIMPLE APP: home is title + Auto status + normal Record + Settings toggle + recordings; preset row and big Record button removed; settings hidden; Auto never forced to 480 when 720 exists (720@60 target, both codecs probed, stable 60); hero shows actual plan; result simple size/FPS/duration/MB. Earlier:

v0.2.14 SMOOTHNESS ROOT FIX (audit of v0.2.13 found real defects):
Auto capped at stable 60 FPS (old Auto selected 90/120 when encoder
claimed it), KEY_MAX_FPS_TO_ENCODER set as float (old integer could be
ignored -> 60 selected produced 79.7), ALL hardware encoders probed
per size/codec (old broke on first), strict fallback candidate check
(old accepted 120 with encoder max 47), monotonic quality bitrate
(old Balanced < Auto; bpp H.264 0.075 / HEVC 0.052, floor scales),
bitrate clamped before format set, full-keys -> minimal+cap configure
levels with realtime priority/no B-frames/profile, I-frame 2s, exact
native Max size, Auto pixel-rate cap 125 Mpx/s, Live FPS every frame
(old read ~1/4 real), honest Stable/Worst-gap (all intervals), unique
FPS from distinct PTS, late-frame (>1s behind) drop to keyframe
counted, dynamic-refresh fallback FPS steps, thermal initial status.
Earlier v0.2.13 PROFESSIONAL ALGORITHM (after deep research of AZ/XRecorder/
Mobizen/ADV/Misty/Samsung/Xiaomi + scrcpy/HBRecorder/yrom + Android
docs): visible presets Auto/Game/Tutorial/Small/Max (Max = full
native screen, up to refresh, experimental plain note), device probing
(isSizeSupported, areSizeAndRateSupported, achievable/supported frame
rates, bitrate range, alignment), dynamic sizes with real WxH labels,
dynamic FPS per refresh, Quality Auto/Low/Balanced/High with MB/min,
Format Auto/H.264/HEVC, Audio System+Mic/System/Mic/None, fallback
chain size+fps+codec -> lower fps -> lower resolution -> other codec
-> 720/30 safe with plain auto-correct note, pixel-formula bitrate
clamped to encoder range, unique FPS from frame PTS in result.
Surface.setFrameRate REMOVED from encoder surface (research: display
vote, no effect on codec-consumed surface); FPS cap is
KEY_MAX_FPS_TO_ENCODER + KEY_FRAME_RATE hint + KEY_OPERATING_RATE.
Earlier v0.2.12 ALGORITHM REWORK (full rework, algorithm first): fresh
low-load Direct core — writer thread/queue and per-frame sample
copy removed, drain threads write straight to MediaMuxer under
one lock (copy only for pre-format pending samples), minimal
encoder config only (essential keys + VBR/max-FPS/operating-rate;
no profile/level/priority/colour/B-frame forcing), meter 1/sec,
notification 5 s, dynamic sizes/FPS, Format Auto, Auto Best
margin, any-choice-best guard, Game Mode, heat guard kept.
Earlier v0.2.11, smoothness root-cause fixes after v0.2.10 still felt
the same: per-frame WindowManager rotation IPC throttled to 2 s,
writer thread raised from BACKGROUND (queue starvation), video drain
off DISPLAY priority, notification updates 500 ms -> 5 s, KEY_LOW_LATENCY
removed (streaming mode), max profile LEVEL no longer forced,
KEY_OPERATING_RATE set, FPS cap kept at every fallback level,
keyframe interval 2 s -> 4 s, scaled VirtualDisplay density,
WriteItem pooling, larger audio chunks, Auto Best margin passes
(thin-margin 720@60 no longer beats comfortable 640@60).
Earlier v0.2.10, dynamic global options after Alien's v0.2.9 phone screenshot
(H.264 forced 480, selected 60 produced 79.7 real FPS, worst gap
373 ms): sizes 2K/1080/960/720/640/480 shown only when the screen can
give them, FPS options per refresh (60Hz 24/30/60, 90Hz 24/30/45/90,
120Hz 24/30/40/60/120, 144Hz 24/36/48/72/144), Format Auto default
picking H.264 where supported and HEVC for large portrait sizes,
Auto Best across both codecs, Surface.setFrameRate fixed-source cap
plus encoder FPS cap, static/start gaps excluded from Worst gap,
leaner guarded bitrate. Earlier v0.2.9, algorithm-only strict guard after Alien rejected v0.2.8
(0% satisfy, smoothness still not coming) and ruled algorithm first,
"user edhu choose panalu Best a irukanum": every selectable
combination is guarded (clean divisor FPS within refresh/encoder
max, thin-margin and Both/Game load reduce bitrate ceiling, plain
auto-correct note, never silent lag), strict Auto Best prefers a
clean-60 size with 15% encoder margin, long blocking encoder dequeue
(no 50 ms polling), smaller bounded writer queue dropping late
non-key frames, earlier thermal bitrate step-down. Design unchanged
from v0.2.8 Direct-only. Home is simple and professional — plain-words Auto Best
summary, big Record button, grouped Settings (Video / Sound /
Quality), technical phone details hidden behind a toggle, recordings
list. Auto Best device analysis re-applies on upgrade to v0.2.9 and
by button; manual changes are respected afterwards. Direct recording
keeps clean display-refresh divisor FPS within the encoder's real
max, quality bitrate (bpp 0.06 H.264 / 0.043 HEVC, Auto floor ~5 Mbps
at 720x1600@60, VBR), explicit High profile + BT.709 limited colour,
hardware encoder verified (never silently software), graduated
encoder fallback, countdown inside the foreground service,
stop-while-paused and audio-pause discard fixes, audio started after
the VirtualDisplay for A/V alignment, 48 kHz audio, non-blocking
writer enqueue, O(1) live FPS, thermal guard, landscape capture when
started in landscape. No floating button, facecam, draw, trim, ads
or libraries; final size target stays under 1 MB.

Earlier: v0.2.8 Direct-only redesign; v0.2.7 Auto Best device analysis; v0.2.6 GL cap after the
v0.2.5 scroll/120 FPS/GL phone test failed; v0.2.5 hybrid; v0.2.4
smoothness-first; v0.2.3 optimization; v0.2.2 GL frame-pacing +
Direct A/B; v0.2.1 H.264 global default / HEVC option; v0.2.0
Phase 1 proper app.

## Features

- **Auto Best** device analysis (cached): per-size/codec encoder
  max -> clean FPS; plain-words summary on the home screen, full
  phone-max table under Phone details and in the result; default set
  by the app on first launch/upgrade, re-appliable by button.
- **Resolution** 2K / 1080 / 960 / 720 / 640 / 480, shown dynamically
  per screen (default = Auto Best), and **frame rate** options per
  refresh rate, snapped to a clean divisor the encoder supports.
- **Presets** Auto / Game / Tutorial (720/30 Balanced) / Small
  (480/30 Low) / Max (full native size, up to refresh, High,
  experimental). Game = Auto Best smooth size, 60 FPS, System+Mic.
  Any manual setting change exits the preset to Custom.
- **Direct recording only**: VirtualDisplay straight into the
  encoder Surface with an encoder-side FPS cap. No extra GPU pass,
  no engine choice.
- **Audio** System+Mic (mixed at 0.7x gain), System (playback
  capture, Android 10+), Mic, or None.
  AAC-LC 128 kbps, 48 kHz stereo, muxed into the same MP4. Permission
  denied / setup failure degrades to video-only with a clear note.
- **Codec** H.264 (Global) by default — plays everywhere, High
  profile where supported. HEVC (Small size) optional; falls back to
  H.264 with a note. Hardware encoder is verified and named in the
  result; software encode is never silently used.
- **Video quality** Auto / Low (small file) / Balanced / High,
  VBR, always computed from the actual encoded size. Auto floors at
  ~6 Mbps at 720x1600@60; above 60 FPS bitrate counts at 0.6x.
  Phone details show selected/effective FPS, encoder name/max,
  estimated Mbps and MB/min max, and any limit in plain words.
- **Countdown** 3-2-1 inside the foreground service with Cancel
  (app overlay + notification); switching apps during countdown is
  safe.
- **Pause / Resume** from notification and in-app. Samples discarded
  while paused, timestamps rebased on resume (sync frame), stop
  while paused discards until EOS — output has no gap/jump.
- **Live FPS meter** rolling real FPS in notification and app.
- **Thermal guard** (Android 10+) steps encoder bitrate to 85%/75%/60%
  on moderate/severe/critical heat, never restored mid-record, with a note in the result.
- **Recordings list** from `Movies/ScreenRecorder`: play, share,
  delete (with system delete consent where Android requires it).
- Dark/light aware UI, settings saved between launches.

## How it works

`MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer`

- Frames go straight from the compositor into the hardware encoder.
  No CPU frame copies, no software encode, no compression during
  recording, no libraries.
- No repeat-previous-frame: encoded FPS is the real FPS; results
  report codec, encoder, frames, duration, real FPS, stable %,
  worst gap, dropped samples and MB/min.
- Encoder fallback is graduated (all keys -> mid keys -> minimal ->
  aspect-fit size) instead of failing.
- The muxer starts only after every enabled track's format is known;
  earlier samples are buffered, never written before `muxer.start()`.
- Errors are stage-tagged and never empty.
- Recordings are saved to `Movies/ScreenRecorder`.

## Build

Manual pipeline, no Gradle: `aapt2 link -> javac -> d8 -> zipalign -P16
-> apksigner (v2+v3)`. See `build.py`. Every build starts from a full
clean of `out/` so stale artifacts can never ship.

Requires JDK 17 and Android SDK build-tools 35.0.0 / platform android-36.
The debug keystore is generated locally by `build.py` and is never
committed.

- Package: `com.hakunaalabs.screenrecorder.prototype` (final Play
  package still to be decided)
- minSdk 24, targetSdk 36


v0.2.18: hybrid vera algorithm — Mic/None MediaRecorder Surface engine full screen 60 FPS, Smooth 720@90 target, Quality 1080@60 high bitrate; System/Both Direct engine. Simple dark home, no Settings UI.
