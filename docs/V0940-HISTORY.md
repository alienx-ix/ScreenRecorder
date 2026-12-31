# 1MB Recorder v0.9.40 · Android build 140

Based on v0.9.39. Open RecorderStudio in Android Studio. Previous device reports and selector history are in RecorderStudio/V0934-VALIDATION.md. Historical files describe earlier versions.

## Simpler controls

Choose Auto, Quality, Max or Custom on the home screen. The text below the record button shows the recording target. Use Audio and Countdown to change everyday settings. Tap a saved result to read the full report.

- Custom opens four controls for resolution, frame rate, codec and bitrate. Tap Video settings to reopen them. Each change still goes through the exact configuration check.
- Max priority appears only in Max. Native first and Balanced are unchanged.
- Settings → Advanced contains color and, for presets, Smart optimize. Auto also offers capture method, codec and frame rate limit.
- The old list of direct resolution locks is retired. Existing saved Auto locks remain usable and are shown under Capture method. After switching to Automatic or Direct only, the retired choices cannot be selected again. Use Custom for new exact resolution choices.
- Settings → Diagnostics contains test tools, recent reports and reset. Reset tuning requires confirmation. About shows the build and save location.

No recorder selection, timing, encoding, audio or storage algorithm changes were intended. This release simplifies the interface. For previous policy details, see the historical entries below.

## Previous v0.9.39 Max performance review

The last phone observation was 720p at about 101 encoded fps on v0.9.38. No new timing distribution came with that observation. An earlier run rejected four 1080 × 2400 configurations at 120 and 60 fps. Screen refresh, encoder configuration, MP4 sample rate and unique game frames are different measurements.

### Changes

- Native first had a blind spot. A trusted native 60 fps setup could prevent discovery of a higher rate. If the encoder lists the exact shape, Max now allows a bounded direct attempt at a higher rate before falling back. Previously rejected profiles still respect their cooldown. No synthetic frames are inserted.
- A saved direct fallback at or above 720p used to end discovery. Max now evaluates higher direct rates and larger sizes. With Smart optimize enabled and a clean moving recording, it may try one step higher on the same encoder. A spatial trial keeps the same target rate, limits extra pixels to 25% and requires geometry evidence. A faster trial at the same dimensions requires high-rate hardware evidence. The cooldown starts when the attempted encoder is reached.
- Max now uses timed motion windows, long gaps and stability in profile ranking. A materially faster measured fallback can recover priority over a larger profile with poor timing. If a trial fails during setup, the prior direct profile remains in the plan. If recording starts but runs slowly, learning affects future sessions. Resolution does not change inside a clip.
- High device temperature suppresses speculative Max setup. Existing live thermal, storage and bitrate protections remain. Auto, Quality and Custom selection rules are unchanged. The measured stability logic also informs the optional Max Balanced ranking.

### Verification limits

The desktop suite models hardware capability combinations, configuration failures, retained 720p setups, motion regressions and higher-rate native trials. These are policy tests. No new phone recording, gameplay measurement or install was available. Vendor codec tables can be incomplete. Setup can succeed even when the requested cadence cannot be sustained. Trials can raise power use and reduce frame rate. This is a bounded search and cannot guarantee a global optimum.

### Compare with v0.9.38

Install over the matching test package without clearing settings. Select Max, Native first and Smart optimize Automatic. Compare the same active scene at a similar temperature and display refresh for at least 30 seconds. Review visible dimensions, codec, direct versus GPU, moving FPS, p95/p99 gaps and heat. Repeat once to observe learned selection. A discovery cooldown or previous rejection may defer trials. Keep the earlier 720p result as the reference. No upscaling is used to claim a higher native resolution.

## Previous v0.9.38 fallback update

The 0.9.37 phone report shows four IllegalArgumentException failures at 1080 × 2400 with AVC and HEVC at 120 and 60 fps using option 1. No native format was advertised. That does not establish a universal 1080p limit. Max fell back to 640 × 1422 GPU rotation. It reached thermal status 3 and the pressure controller reduced the GPU target to 90 fps. The storage queue peaked at five packets. The earlier 720 × 1600 AVC direct capture in 0.9.36 delivered 93 encoded fps. These were different clips and conditions.

Native first used to require recent live cadence for promoting a configured direct fallback. The exact reason this profile was absent from the old plan cannot be identified from the report. The new plan retains configured direct hardware at 720p or above when temporary FPS evidence expires, unless blocked by recent negative evidence. The same fallback works when all native attempts are on cooldown. Without a usable known profile, Smart optimize can try one matching direct configuration under the earlier throughput and geometry checks. Neither the codec nor a phone model is hardcoded. Setup success never supplies a measured FPS value.

New explicit MediaCodec.configure argument rejections on unverified native profiles are remembered for seven days per exact profile and OS fingerprint. Old failures may be retried once. Reset tuning clears these records. Test and tune can separately recheck the profiles. Setup timeouts, temporary busy codecs and later failures do not trigger this seven-day rule. The report lists vendor width and height upper limits separately and checks native shape support. The maxima may not be available together.

Test Max with Native first after the phone cools. Compare the setup fallback line, chosen output dimensions, thermal status, frame gaps and game responsiveness under comparable motion. The fix preserves thermal throttling. Auto, Quality and Custom keep their previous selectors. No physical capture was performed here.

## Previous v0.9.37 resolution priority

The v0.9.36 report confirmed 720 × 1600 direct AVC at 93.0 encoded fps, 96.7 moving fps and a 101.6 fps three-second peak. The single setup attempt never exercised 1080 × 2400. Listed native direct options were unverified. At the same rate the requested native size involves 2.25 times as many pixels per second.

Max now defaults to Native first. Tap the priority row on the main screen to switch back to Balanced for the v0.9.36 ranking. Native first prioritizes exact display dimensions before lower sizes. The mode can sacrifice frame rate, storage and game performance for resolution. Automatic, Quality and Custom selection rules are unchanged.

Up to four eligible exact hardware configurations lead the plan. Known compatible profiles get priority. On unlisted devices with no known native configuration, try direct AVC and HEVC at the display ceiling and up to 60 fps where eligible. Skip unhealthy profiles, attempts under failure cooldown and new speculative attempts after 4.5 seconds of setup. This is a start deadline, not a timeout on a running driver call. When native setup fails, favor a recent usable direct hardware recording where available, then the ranked alternatives. This fallback applies before recording. An accepted encoder configuration may still stall or change output later.

On the phone, compare Max Native first and Balanced with the same moving scene. Look at visible output dimensions, failed attempts and actual motion FPS. Reported targets do not establish actual encoder throughput. Native937 tests use simulated configurations. No real 1080p capture was available for validation.

## Prior v0.9.36 Max behavior

The v0.9.35 phone report requested native 1080 × 2400 at 120 fps. The first configured profile was 640 × 1422 at 120 via GPU rotation. It delivered 86.5 encoded fps with 171 long gaps. The 1,552 callbacks, 1,550 submissions and 1,538 MP4 samples suggest most of the deficit arose by the callback stage. Callback gaps include scheduling delays and idle content. The report alone cannot isolate the cause or establish game FPS.

Max now discounts speculative gains above 90 fps. Its motion term uses 90 × (estimated rate / 90)^0.4 above 90 unless live cadence reaches at least 94% of nominal. This changes ranking only. The original timestamp clock stays intact. A matching direct profile may get one setup attempt before the ranked GPU fallback. Eligibility requires same encoder support for peak rate and rotated geometry at 75% of target or better, within 34% of the leading pixel workload. The check observes prior impact, pressure and a 30-minute discovery cooldown. Smart optimize controls discovery. Failed setup falls back before capture. Successful setup does not establish sustained performance.

Max GPU fallback now checks original texture timestamps instead of scheduling delayed acquisition at lower target rates. Max releases the codec output slot before frame timing statistics and reports moving windows. Other mode policies remain unchanged.

Max936 uses synthetic candidates including a possible 720p at 90 option. The supplied report only lists a subset of encoder capabilities, so the test cannot predict which exact profile the phone will use. Compare direct and GPU reports during the same motion sequence.

## Which mode to use

- Auto is the gaming default. Adaptive capture uses 480–720p, or native on a smaller screen. It favors direct hardware encoding and uses exact-profile motion, gap stability and foreground impact evidence. On a fresh device a matching codec with equally high estimated cadence may start one step sharper within 28% extra pixel throughput. Measured pressure blocks discovery. Explicit Auto path, codec and FPS controls remain in settings.
- Quality prioritizes native detail with a target up to 60 fps. Optional quick calibration tests ranked hardware candidates.
- Max requests up to native resolution and the display ceiling. It prioritizes hardware, avoids known benchmark impact and prefers trusted configurations. It scores relative short edge raised to 1.25 times estimated sustainable cadence fraction times the square root of bitrate coverage, with a 3% penalty for GPU rotation. The starting budget is 125% of Quality at equivalent dimensions and rate, bounded by 160 Mbps and codec limits. Hardware keeps that budget until pressure changes. This heuristic needs physical validation and can increase heat and storage use.
- Custom verifies exact choices at setup. Fixed bitrate bypasses pressure retuning. Encoder FPS targets and bitrate requests do not guarantee delivered values. No interpolation or timestamp inflation was added.

The Smooth tab has been retired. Some internal helpers, preference keys and regression test names retain historical names. Legacy Auto and Smooth migrate to Auto. Only an active legacy Smooth profile carries over path, codec and limit overrides. Quality and Custom keep their meaning. New IDs use mode935. Prior mode-specific performance history may need to rebuild.

## Installation

The supplied test APK uses the workContinuity variant, package com.hakunaalabs.screenrecorder.studio.v0920. Its certificate matches the v0.9.39 test build. The v0.9.34 test build has suffix .v0925 and a different certificate. Leave it installed for comparison. Its app-private data cannot transfer automatically. The preview variant remains available for the original .v0925 signer. No signing credentials are included.

## Build and checks

Use JDK 17, Android SDK 36 and Build Tools 36.0.0 with ANDROID_HOME set. From RecorderStudio run the following commands.

    ./gradlew :app:assembleWorkContinuity :app:lintDebug
    python3 tools/run_checks.py
    python3 tools/run_stress.py
    python3 tools/test_counter.py
    python3 tools/check_480.py
    python3 tools/check_hd.py
    bash tools/check_device_metrics.sh
    bash tools/check_settings935.sh

The video checks use FFmpeg. Align the unsigned workContinuity APK with zipalign and sign with your own Android key for independent builds. Updating an existing install requires the matching key.

See verification for this build. See apk.log for the exact size, certificate and digest. Host tests cover synthetic media, policy, in-memory settings, writer simulation and benchmark state. No physical device or live Android capture was verified for this version.

## Physical verification still needed

Compare the same game scene without capture and in each mode for at least 60 seconds at similar starting temperature. Repeat Auto after it learns. Compare foreground FPS and frame-time tails separately from encoded timing, resolution, heat and file size. Check an independent changing counter for repeated frames. Exercise mic and device audio, pause and resume, low storage, revoked projection and playable recovery. Confirm Custom rejects unsupported settings. Test multiple chipset families and refresh rates before making performance claims.
