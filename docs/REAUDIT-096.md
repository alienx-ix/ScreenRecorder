# v0.9.6 real report correction
User's v0.9.5 Smooth clip: 20.454 seconds, 640x1422 HEVC GPU rotation @120 requested; 1,269 callbacks/acquired/submitted, 1,269 video samples, 61.9 encoded average, peak 3-second source 109.6 and encoded 103.7 FPS. 540 long gaps, p95/p99 25.4/83.4ms, longest 1,383ms; one GPU swap >20ms, peak encoder delay 129ms, writer queue peak 5, thermal and pressure 0. Physical display ranged 60–120 Hz. Virtual display reported 60 Hz; measured capture peak above 100 proves that its reported rate is not a hard 60 FPS limit.

## Concrete defect and corrected algorithm
* Previous GPU-jank trigger required source peak >115% of target and average >=55%; at 120Hz that means 138 FPS, so this real high-refresh case was missed. Detect qualifying high-motion bursts plus uneven output and schedule a direct-path trial. Do not claim that the GPU caused the underlying source pacing.
* On upgrade the existing saved report can activate the corrected trial without needing another slow clip. Scope by actual device, screen dimensions, max refresh, audio/color; temporary exact profile evidence is not a permanent hardware cap. Store real moving clip cadence separately from synthetic encoder throughput and independent of auto bitrate changes.
* In Smooth's bounded hardware preflight prioritize high-refresh direct candidates ahead of the older HD@60-only trial, then try a sharper direct configuration at the same rate if time permits. Avoid redundant exact trials. Configurations must pass the encoder's shape/throughput check before trust. This avoids the extra GPU adapter where feasible; fallback remains available.
* No fabricated frames, forced refresh or claims of reproduced game frame rate. Quality and Custom semantics unchanged. Controlled Device performance check remains available for measurement of actual UI impact.

## Validation boundary
No physical Android device available to the build environment. Unit regressions use exact user-reported measurements, not fabricated device tests. The user must compare the next real capture and its report to verify actual FPS/foreground lag improvement. ADB on physical devices is required for device/OEM coverage.
