# v0.9.48 / 148 — Separate active and maximum display refresh

## Verified findings and changes

1. A device with a 120 Hz panel showed a bare “60 Hz” in the Home device card. The v0.9.47 code displayed only Android's active refresh snapshot, not the panel's maximum; an idle display can select a lower refresh. The recording target above the card was separate and could still be up to 120 FPS. The updated card has a dedicated display line, e.g. **Display · 60 Hz active / 120 Hz max**, with actual active Hz sampled on the existing foreground idle tick and text updated only when it changes. No extra thread or recording-time work. Unavailable readings are labeled unavailable instead of presenting a made-up active value. Device details show the values separately and explain Hz versus FPS.
2. The warm Native-first Max preview depends on the current refresh rate, but the previous idle plan refreshed only on resource, geometry, or maximum-refresh changes. It now revalidates that preview on active-rate changes at the existing 8-second device status cadence in the affected mode/load tier. No changes to actual Auto/Quality/Max selection policies. The tap path refreshes the display snapshot before validating the current maximum; the service independently revalidates at capture setup.
3. The Custom setup checker could reject an exact combination after trying only the first format variant of each listed route, although the live service also supports compatible/basic variants. Preserve the existing Direct probe ordering, try additional exact variants within the existing global time/attempt budget (maximum six setup attempts per tuple), and only negatively cache when all variants were attempted and definitively rejected. Temporary or incomplete checks remain unconfirmed. Negative cache version advanced so previous incomplete rejection does not exclude an option; prior successful exact setup caches continue working.

No artificial frames, display refresh forcing, new permission, profile priority change, change to target FPS rules, GPU path or codec drain/writer. Recorded FPS and foreground responsiveness still depend on the device and content. The new UI does not change the Android refresh rate.

## Validation
SDK 36 Java compilation and D8, APK structure/alignment and signing identity verified. Host tests cover display text including 60/120/144 Hz and invalid readings, idle-only integration, automatic exact tuple setup/caching and compatible variant fallback, and retained earlier policy/recording/settings regressions. These are host/mock/source tests, not actual Android device rendering or codec throughput tests. See bundled verification logs.

## Upgrade
Independent v0944 test package, version code 148, same signer as 0.9.44–0.9.47. Install over v0.9.47 without clearing settings. The optional original-package unsigned continuity artifact must be signed with the original authorized Work key before installing over that package. No signing credentials included.
