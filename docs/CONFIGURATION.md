# 0.9.3 — supported configuration picker

## User feedback
The v0.9.2 screenshots show a 120 Hz maximum display with a static 144 FPS
menu item, and a static bitrate list extending to 160 Mbps. The user reported
that many offered choices failed to configure. The old UI accepted all
catalog choices without checking the other three settings.

## Fix
- Each video setting picker builds proposed **exact** Custom combinations
  in an asynchronous worker. The candidates must match visible width and
  height, FPS target, selected codec and fixed bitrate, including GPU rotation
  when appropriate. Display size/refresh upper bounds and advertised bitrate
  range are checked. Adaptive bitrate may be clamped within the device range.
- Only device-listed or previously configured/tested tuples appear. 144 FPS
  is not shown on a 120 Hz display; 160 Mbps cannot be shown merely because it
  was present in the static catalogue. Lower bitrate options are available
  if the encoder can use them. UI differentiates a device-listed candidate
  from one that has completed a full-rate hardware test.
- Selecting an unverified candidate runs a bounded exact hardware encode
  test with a synthetic moving producer, checks dimensions and delivery,
  and saves the settings only when the target passes. A test can be canceled;
  the previous settings remain unchanged. An unsuccessful combination shows
  specific test attempts and is temporarily filtered. Previously verified
  settings reuse their evidence; if a real configuration later fails, the
  invalidated variant is not treated as confirmed.
- Pressing record in Custom verifies a legacy or inherited combination
  before requesting screen-sharing permission. It does not silently
  downgrade resolution, configured FPS, selected codec, or fixed bitrate.
- If no compatible values exist for the other fields, the sheet offers
  Test & tune to find a verified complete profile, or back to settings so
  the user can change another field. Vendor capability information can be
  wrong, so successful tested configurations outside advertised metadata
  can still be unlocked through testing.
- Bottom sheets are capped to available screen height so long menus no
  longer obscure headings under the status bar.

## Boundaries
Actual device conditions can change after validation (encoder resources,
thermal conditions, and screen orientation). Device-listed is not a claim
of successful configuration, and a passed synthetic test does not prove
actual game FPS. App runtime on the user's phone remains to be verified.
The prior v0.9.2 evidence-based Smooth path selection, dynamic bitrate and
crash reporting are retained.
