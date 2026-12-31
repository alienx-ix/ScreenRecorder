# HD Direct

Three new fixed short-edge options use the hardware input surface with no app GPU rotation. Startup can retry other frame rates at that size. No downshift to 480p. The prior Lock routes still allow GPU fallback. Older Android versions infer hardware status. A vendor can still reject the requested profile.

For listed direct profiles above 60 FPS, the enhanced format requests the target operating rate to help the encoder plan throughput. It leaves priority unchanged. Drivers can ignore this request. Compatibility setup omits it. A separate format key isolates the new settings. The quality bitrate formula, color options and thermal protections remain unchanged. Compression is lossy.

Within 4% of an unmeasured estimate, selection favors steady recent capture with the same dimensions and at least equal bitrate coverage. A manual fixed-size direct test can now compare the next lower listed rate when already at peak, or check the peak when the baseline is slower, plus an alternative codec in Auto. Trials are bounded by time and availability.

Gradle preview and lint succeeded with 27 warnings and no errors. APK alignment and signature verified against the v0.9.16 test certificate. Run python3 tools/run_checks.py, python3 tools/run_stress.py, bash tools/check_device_metrics.sh and python3 tools/check_hd.py. The latter checks synthetic desktop H.264 timing and decode. None measures Android hardware FPS. Physical Vivo performance, color, heat and sustained recording reliability remain unverified.
