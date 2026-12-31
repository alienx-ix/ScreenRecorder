# v0.9.41 engineering notes

## Preparation

MainActivity schedules one metadata scan for the active preset on idle resume, settings changes and return from recording. The serial worker shares no codec with a game. Settings and display are snapshotted. Stale work is superseded by generation, and UI updates are checked against the current request. No always-on background service, new permission or synthetic preflight was added. Quality retains its first-use calibration at recording time. Custom remains explicitly verified.

ReadyPlan checks external storage readiness and the existing 96 MiB reserve, power saver, Android low-memory state and thermal status where available. The actual movie destination is still checked while writing. A plan may be consumed once, within 45 seconds. At capture start it must match the screen, current and peak refresh, density, mode, route, codec, rate cap, audio, color, load group, recent session count and optimization preferences. If missing or invalid, selection runs on the capture worker. The permission callback preserves a pending plan. Setup failures can change the final output. Diagnostics distinguish a reused plan from fresh selection.

## Decisions

Auto's former 720p candidate ceiling was in enumeration and again in live setup. Both now use the same size guard. The HD rank considers sustainable rate, motion stability, actual size, bitrate coverage, foreground slowdown, rotation, direct capture and estimated pixels per second. Gains beyond 60 fps have lower weight. A high-load or recently overloaded device gets a lower ceiling. Same-size codec and rate retries and an economical HD option are retained when available. The previous lower-tier selection still handles constrained profiles. On Automatic with no hardware candidates or discovery, an advertised software AVC path may be shown as Compatibility at up to 480p/30. Strict direct modes never take that path.

Quality uses a 20% larger initial hardware video budget than the prior detail formula. At the same short edge it ranks measured foreground impact, trusted geometry, budget coverage and sustained cadence ahead of prior pins. Stable hardware budgets preserve detail after a static screen. Pressure protection and codec limits still apply. Timing statistics are accumulated after releasing hardware output buffers. Movement samples inform future selections. The app never invents game frames.

Moderate heat, power saving or low memory limit preset targets to 60 fps. Severe heat limits them to 30 fps. Speculative Max discovery is reduced while constrained. Quality and Max remember a lower rate for 15 minutes after sustained overload in a clean session of at least ten seconds. Two qualifying stable sessions can clear the cap early. Native first and Balanced have separate pressure history. The selected size stays fixed during a clip.

## Validation

See verification/tests.log for desktop simulations, source invariants, synthetic MP4 checks and lifecycle tests. The suite is not a physical performance benchmark. Lint has 25 warnings and no errors. The preview APK passed apksigner verification and zipalign checks.

For a phone comparison, capture the same 30-second continuous scroll and then the same game scene in each preset. Compare actual dimensions, encoded motion windows, p95/p99 gaps, heat and foreground responsiveness at similar starting temperatures. Inspect the plan source in the capability section. Determine whether the device rejects a requested geometry before interpreting FPS. No real Vivo, game, sustained heat or visual color measurements were available.
