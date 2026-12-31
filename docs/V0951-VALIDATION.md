# v0.9.51 / 151 — Custom starts with one Run Test button

## User correction
Selecting Custom must not immediately open a configuration sheet. Instead the lower mode-specific area of the home screen shows a single Run Test button. The test should discover and verify settings first. This revision changes the entry workflow, not the recording path.

## Workflow changes
- Selecting Custom restores its saved values but locks the Custom controls. There is no modal on tab selection. Until the user runs the device test, the video/audio/countdown card is hidden, the mode-specific area shows only Run Test, and recording is disabled. Other modes retain their original UI and controls.
- Run Test executes the existing bounded, resumable device-local setup matrix from v0.9.50. It checks actual encoder setup without capturing screen/audio or writing a video. It reuses exact validated cached proof and continues pending combinations, with cancellation and resource limits. If no confirmed configuration exists or the test is cancelled, the gate stays locked and the Run Test button remains available.
- Once the test produces confirmed configurations scoped to the current screen/OS/color, it automatically opens the Custom settings for a confirmed current tuple, or presents the tested setups to choose if the previous tuple is incompatible. The complete tested profile must be selected explicitly before recording; no automatic downgrade. Home then shows the ordinary video settings, audio and countdown controls.
- Each field menu now projects only values contained in the confirmed complete tuples, and clearly shows if a value was tested with a different combination. Applying a different tuple requires explicit confirmation. One confirmed profile gives at least one choice for all four menus, so filtering cannot recreate the earlier empty-settings deadlock. Untested configurations are discoverable via More compatible choices / Run Test, rather than labeled unsupported.
- The exact setup is independently checked at record start. Reset tuning, switching mode, cold start or display-scope changes relock this entry flow. Existing compatible results are retained for the normal catalogue lifetime and reused on the next test. Resolution labels remain familiar p values, not pixel dimensions.

Setup compatibility is not a throughput or no-lag certification. The scan remains bounded and can be continued; it does not claim all Cartesian combinations of fixed bitrate, resolution, codec and FPS are covered in one pass. Actual sustainable FPS and foreground responsiveness require real recording measurements.

## Verification
19 production gate tests exercise the initial locked state, absent/unknown/cancelled proof, current-scope success, exact tuple recording readiness, all four field projections and alternate tested tuple selection. Source invariants assert that Custom tab selection never opens a modal or starts testing, only Run Test is shown before the gate unlocks, recording cannot start early and proven setting lists stay nonempty. Prior matrix, exact checker, actual production planner replay and policy/writer stress regressions included; original capture engine unchanged. APK SDK36/D8 compilation, signing, ZIP integrity and alignment verified. Physical Android visual and hardware performance verification remains pending.

Install over the independent v0.9.50 test (same v0944 package and signer, version code 151). Original Work v0941 aligned unsigned continuity artifact requires its original authorized key.
