# START HERE — 1MB Recorder v0.9.12

Full source for versionName 0.9.12 / versionCode 112, based on v0.9.11. User's latest 120Hz Smooth result was GPU rotation H.264, 640p, 84.2 encoded FPS with 33 long gaps and 354 ms maximum, zero storage/thermal pressure, despite an available 480p120 direct candidate. See RecorderStudio/V0912-VALIDATION.md for exact changes, previous evidence and test plan.

Install the provided tested-signature v0.9.12 preview over v0.9.11/v0.9.10 (same application ID .v0910 and signing certificate). Keep known-good v0.9.9 separate. Original .v097 updates need the original authorized signing key; no key included in this archive.

Start with **Smooth → Smart direct-first**, codec Auto and audio Off. Direct routes omit explicit real-time encoder boost, no synthetic preflight in Smooth. Direct only prohibits GPU/software, and Direct up to 60 reduces capture load. Manual Test & tune is available for sharper exact-format options. Clip size, codec, actual resolution, frame timing and bitrate are reported. Android physical max refresh, reported nominal virtual mode, requested encoder FPS and actual saved FPS are different quantities.

Record a 25–30 second continuous identical scrolling/game workload and check Last session. Compare actual direct route, FPS, gaps, foreground feel, size and quality. No physical device performance guarantee or artificial FPS. Output quality uses efficient lossy compression and remains hardware dependent.

Auto balances; Smooth prioritizes sustained genuine FPS/foreground impact; Quality prioritizes supported detail; Custom keeps an exact supported target without silent downgrade. All historical source docs included.

## Build
JDK 17/21, Android SDK 36. From RecorderStudio:
- `./gradlew :app:assemblePreview` (Gradle R8/shrinking)
- `./gradlew :app:assembleContinuity` (original .v097 only with authorized original signer)
- `bash tools/build_preview.sh` (verified SDK-only D8 preview build, unsigned; sign with authorized test key)
- `python3 tools/run_checks.py`, `python3 tools/run_stress.py`, `python3 tools/test_counter.py`.

Verification logs are in verification/. Checks are software assertions and simulations, not physical capture.
