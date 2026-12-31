# 1MB Recorder v0.2.48 (52) — optional background reliability

## User-facing change

Settings → Advanced → **Background reliability**. Professional, neutral status and standard Android naming. This is a read-only informational sheet and an optional settings shortcut, not a permission requirement or a recording-mode change.

- The Advanced row summarizes the Android status. The sheet shows Battery optimization (Standard/Exempt/Unavailable), Android background restriction (Restricted/None reported/Unavailable), and Battery Saver (On/Off/Unavailable), with separate explanations. Optimization being standard is not presented as a definite OEM restriction.
- Open app settings takes the user to this app's system details (look for App battery usage / Battery, then Allow background usage or Unrestricted). Battery optimization opens Android's system optimization list. Missing screens fall back to the supported alternative and then ordinary Settings; errors are handled. The user makes every choice in Android Settings. Status is read again when returning to the still-visible sheet.
- Access is optional, not a startup prompt, mandatory step, persistent warning, or an operation performed during active capture/saving. No new manifest permission, direct optimization exemption request, wake lock, background process, automatic launch, or recording-engine change.
- Android can still stop an app for resource, user, projection, or thermal reasons. Restrictions and setting names vary by manufacturer; loosening app-specific restrictions may increase battery use and does not guarantee higher FPS or zero kills. A foreground service and crash recovery remain the supported fail-safe.

## Naming references (official)

- Signal's official support uses **Battery optimization** and **Allow background activity** in device-specific troubleshooting: https://support.signal.org/hc/en-us/articles/360027919052-OS-Specific-Troubleshooting
- Google's Pixel Watch support uses **App battery usage / Allow background usage / Unrestricted**: https://support.google.com/googlepixelwatch/answer/13579198
- Android PowerManager and ActivityManager document the read-only allowlist and background-restricted queries: https://developer.android.com/reference/android/os/PowerManager and https://developer.android.com/reference/android/app/ActivityManager
- Android Settings documents the app-details and optimization-list intents: https://developer.android.com/reference/android/provider/Settings
- Android Doze guidance distinguishes optional user settings from direct exemption requests subject to Play policy: https://developer.android.com/training/monitoring-device-state/doze-standby
- vivo's official manual describes app-specific background power management: https://asia-exstatic-vivofs.vivo.com/PSee2l50xoirPK7y/1709715366998/f9532f1c8e2f58c1c7f9b8a7cfeba7bc.pdf#page=24

## Verification

Host mock matrix: 1,388 assertions spanning 216 API/status combinations (API 24–36), unknown/null/error services, restricted status priority, user-initiated intent/fallback ordering, and immediate fresh status reads. Navigation and permission source checks passed. Manifest byte-identical to v0.2.47. Compiled changes confined to new BatteryReliability classes, MainActivity classes and RecorderService version-report string; all other compiled classes are identical to the audited v0.2.47. Prior v0.2.47 recorder hard tests remain applicable to unchanged recorder engine, writer, profile and policy classes. No new physical Android/OEM Settings navigation run was performed.

APK signature/alignment verified, exact unsigned payload matches source-built APK. APK 221,938 bytes (under 1 MB). SHA-256 f895ef8913cd0f3f7ba6ec0816b03ef0b0946deb42dc060ae99354d476861b26.

## Install / package

Signed independent .safe240 test APK, version 52. It updates compatible prior independent .safe240 builds. Work .safe244 has a different original signer; keep those apps and data. Included .safe244 continuity APK is unsigned and needs its authorized original signer. No private signing credentials, user recordings, or new permissions included.

Final regression: verify952 comprehensive planner/codec/timeline/concurrent-writer and source UI suites (427,604 expanded stress assertions), check241, actual-sample encoder-error and injected storage-error tests all passed. v0.2.47 checkpoint and resume guard source is unchanged.
