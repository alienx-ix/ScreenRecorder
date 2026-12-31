# v0.9.2: actual phone report and changes

The v0.9.1 phone report shows 26.192 s, 640 × 1422 at 120 configured FPS,
1,567 GPU input callbacks, 1,560 submitted frames and 1,544 saved video
samples (58.9 encoded FPS). This means about 59.8 incoming frames/s,
59.6 submitted/s and 58.9 saved/s. The GPU gate discarded only seven
notifications, the queue peaked at three packets, and pressure was 0/3.
The main observed shortfall was upstream of the codec, not packet writing.
Display refresh varied between 60 and 120 Hz. The actual game/render rate
and virtual display refresh were not independently reported in that build.

The previous comparator prioritized a synthetic-tested pin even when actual
screen input was slower. A synthetic producer can generate 120 test frames
per second but cannot prove screen capture receives them. This patch removes
that precedence in Smooth. Real per-path estimates use sustained peak across
multiple active one-second windows, exclude short or idle tests, and expire
after 15 minutes. The preceding saved report can seed a provisional 60 FPS
estimate for the GPU path if matching the device/mode and there is little
gate/encoder loss. A separate hardware direct path can then be selected at
its higher supported rate. If that path is also observed around 60 FPS,
a higher-detail hardware profile is preferred at comparable measured rates.
The path-specific estimate isn't a permanent cap and never forces a game
refresh rate. No artificial duplicate frames or synthetic motion in recording.

The user also reported 38 MB in 12 seconds, about 25.3 Mbps. The older preset
budgeted 22.3 Mbps at 640p/120 even when only ~60 real frames per second
arrived. Its 26.192-second example consumed 50.6 MB at roughly 15.5 Mbps.
The new target bitrate coefficients give about 7.1 Mbps AVC / 4.9 Mbps HEVC
for 640 × 1422 at 60 FPS in Smooth/Auto, or about 12.1/8.4 Mbps at 120.
Quality retains a higher bitrate-per-frame budget. These are requested
targets, not guaranteed file sizes; content and OEM codec behaviour vary.
The recorder updates bitrate from the last three active cadence windows and
raises the budget promptly on renewed high motion, with hysteresis and
pressure protection. A fixed chosen Custom bitrate is never adjusted.

The capture API keeps public MediaProjection consent and avoids private or
hidden Android APIs. The virtual display's reported refresh rate will be
included alongside physical display refresh, actual incoming GPU frames,
submitted frames and saved encoded samples. Direct input cadence isn't
measured independently, because inserting a GPU bridge solely for diagnostics
would undermine the low-overhead path. See the public Android MediaProjection
API: https://developer.android.com/reference/android/media/projection/MediaProjection

Physical device results for this patch remain to be measured. A 120 Hz
display does not guarantee 120 unique source frames or sustainable 120 FPS
encoding. This release does not certify perfect runtime or lossless quality.
