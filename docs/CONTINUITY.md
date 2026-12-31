# v0.2.57 • See [current validation and package instructions](V0257-VALIDATION.md). Previous sections are historical.

# v0.2.55 • See [current validation and package instructions](V0255-VALIDATION.md). Previous sections are historical.

# v0.2.54 • See [current validation and package instructions](V0254-VALIDATION.md). Entries below are historical.

# v0.2.53 • See [current validation and package instructions](V0253-VALIDATION.md). Entries below are historical.

# 0.9.1 — continuity fixes and device feedback

The supplied screenshots show a saved prior 12-second clip and a subsequent
failed 1080 × 2400 / 90 FPS Custom attempt, with zero advertised candidates,
zero configuration probes and zero tested profiles. That is not evidence that
the phone supports or cannot support these exact settings. The previous
recording’s stop reason was not visible; the failed attempt replaced its report.

## Concrete defects corrected

- Explicit Custom no longer excludes previously failed configurations for a
  cooldown interval; it tries the exact requested direct and rotated hardware
  paths even when vendor capability metadata does not advertise them. The
  normal bounded preset selection and retry budgets remain in force.
- Both dimensions are checked against the requested aspect-preserving size,
  including exact even coded dimensions for the rotated path; fixed selected
  bitrate is submitted unchanged. Vendor rejection remains a visible failure.
- Preserve the most recent saved recording report separately from later failed
  attempts. Session details in the saved clip menu reference the saved report.
- Classify user stop, Android projection revocation, service destruction, codec
  EOS before signal, and error separately. Only a user-requested successful EOS
  is clean; interrupted files contain actual captured samples, not an extended
  fabricated tail. A marker identifies interrupted process death on next open.
- Writer retries transient full packet pools for up to 1.2 seconds instead of
  immediately terminating; retain the existing 16 MiB and 192 packet bounds.
  A genuinely stalled writer still stops with an explicit partial-file error.
- Accept temporary transient MediaCodec dequeue failures for up to 1.5 seconds
  and continue; first initial keyframe timeout extended to 15 seconds.
  Static content after resume no longer triggers a five-second forced stop.
  Bounded early audio retention prevents audio-only queue buildup before video.

## Crash visibility

A local application-level uncaught-exception handler records the exception,
message, cause, thread and bounded stack before handing off to the Android
crash handler. On Android 11+, the next process launch checks the app's
historical exit reason, covering native crashes, ANR and low-memory or
system termination during capture. The opening screen shows the reason; the
Settings > Last crash / interruption entry retains the complete copyable
report separately from new recording attempts. No network, telemetry service
or blanket suppression of process crashes. On old Android or if the OS does not
supply the exit cause, the UI explicitly says the exact reason is unavailable.

## Remaining verification

The actual stop trigger on the user's device has not been observed. Android
screen-sharing revocation and process termination cannot be bypassed by the
recorder. Device testing with the new per-clip report is needed. A 120 Hz
display does not prove a 1080p/90 encoder is sustainable. The previous emulator
framework failed before APK installation; do not infer a physical-device
performance pass from these simulations.
