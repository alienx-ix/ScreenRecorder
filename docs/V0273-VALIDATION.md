# v0.2.73 (77) — medium capture button and refined home spacing

Baseline: v0.2.72 (76). Only home geometry and release version changed.

- Record button capped at 176 dp instead of 244 dp; still adapts down on constrained displays. Use available space primarily to widen comfortable settings rows and distribute remaining space across multiple sections rather than leaving a single dead gap.
- Small, distinct base separation before Device temperature (14 dp), recording mode (12 dp), and Audio/Countdown settings (12 dp), with bounded adaptation on larger windows.
- Recording Videos is now a centered compact tonal secondary button (normally 252 dp wide, minimum 48 dp high, icon and label use matching neutral color), instead of a full-width heavy card. It is lifted above system bars by 34 dp on taller screens, 24 dp on medium screens, and 12 dp on short screens. Larger accessibility fonts can expand the button height/width. Primary coral record control remains distinct.
- Normal portrait remains a one-screen home; unusually constrained windows/warnings/enlarged fonts can scroll rather than clipping necessary controls.

Reference: [Android Views accessibility touch target guidance](https://developer.android.com/guide/topics/ui/accessibility/views/apps-views) and [Material 3 buttons](https://m3.material.io/components/buttons/overview/), with the existing app's native look preserved.

Production source comparison against .72: only MainActivity home sizing/spacing and About version, HomeLayout272 arithmetic, and two RecorderService version report strings differ. The **entire Recording Videos implementation, thumbnail decoding, MP4 facts, storage bar, popup/actions, safe Save As, all encoder/planner/audio/recording/finalization/recovery sources, permissions and signing identity remain unchanged**.

Verification: 100,000 layout allocation assertions plus 2,400 balanced-remainder cases and 3,040 footer-width cases; 29 current UI source checks, complete prior integrated regression suite, compile/sign/alignment and exact payload checks. Physical Android visual fit remains pending; no claim that a host layout model represents all device screens. APK 279,282 bytes, same safe262 certificate. Direct update over .72/.71/.70, no uninstall.
