# v0.9.52 / 152 — Clear high-heat status and automatic Custom test resumption

## Real-device evidence
At 14:14 the user's screenshot showed battery temperature 39.1 °C, Android severe thermal status, active/max display 120 Hz, and 0 confirmed / 0 attempted setup checks. Android reported severe thermal pressure. Policy.resource943 translates thermal status 3 or greater into load tier 2: no new encoder setup or recording is permitted. This was an intentional thermal guard, not proof that every setting is unsupported. The failure was misleading UI and a manual retry loop.

## Changed workflow
- On Custom home when severe pressure is reported, show "Device too hot" and "Custom temporarily unavailable"; do not show a misleading Ready state. Record is disabled for Custom while the OS reports severe thermal pressure.
- Run Test shows "Device too hot. Custom recording is temporarily unavailable. Let your device cool down. The test will resume automatically. No encoder is running." It does not invoke the codec setup matrix in severe heat.
- Poll Android's actual resource state every three seconds only while the user-started test dialog is visible in the foreground. No busy loop or wake lock. After a thermal pause, require two consecutive safe readings before continuing. Moderate conditions retain the smaller test budget. Recheck heat between actual setup attempts; if it returns to severe before any configuration confirms, pause and wait again, with at most three scan passes. Wait at most five minutes per cooldown. Cancel, dismiss, switch away, or leave the app to stop; no background encoder tests.
- If previously confirmed local results are already available, they may safely be shown without starting an encoder. Actual Custom recording remains blocked until the thermal guard permits it. Zero/untested setups are never depicted as unsupported. If waiting times out or severe heat persists, message explicitly explains the reason and asks the user to try after cooling instead of showing only counters.
- Existing verified-only Custom entry, exact tuple guard, matrix scan, Auto/Quality/Max, hardware codec logic, capture engine, storage/thermal safeguards and recording updates are preserved. Do not raise Android thermal thresholds or treat a battery temperature as a substitute for OS/SoC thermal classification.

## Verification
14 pure state tests reproduce severe load, recovery hysteresis, cancellation and timeout with actual resource mapping. Source tests check the home message, disabled Custom recording, thermal waiting, no setup while severe, and foreground-only resumption. Existing 19 gate and 19 matrix tests, exact checker, production planner and policy/writer regressions are retained. Physical device thermal transitions and throughput not tested here; test may remain waiting while Android reports severe status.

Install over the independent v0.9.51 test (same v0944 package and signer, version code 152). Original Work v0941 aligned unsigned continuity artifact requires its original authorized key.
