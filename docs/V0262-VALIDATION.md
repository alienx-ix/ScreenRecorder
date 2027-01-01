# ScreenRecorder v0.2.62 (66) – diagnostic wording patch only

## Scope
At the owner's request, fix only the three misleading Max startup exceptions identified by the independent v0.2.61 re-audit. A Max retry that is waiting for GPU retirement, waiting for the previous empty writer to close, or exceeds its startup budget now correctly names Max. For Custom the original text is exactly retained. There are no changes to retry decisions, encoder configuration, cadence, bitrates, quality, audio, writer, recovery, thermal controls, permissions or mode policy. Version numbers are updated sequentially.

## Verification
- Source comparison with the original, verified v0.2.61: only RecorderService.java's three mode-aware message expressions and two report version labels, and MainActivity.java's two About version labels changed in production Java.
- Fresh build using Android SDK 36/build tools 36. 94 of 96 compiled Java class files byte-identical to v0.2.61; only RecorderService and MainActivity differ.
- 599 executed live-retry assertions, including 24 additional checks for the three error paths in Max and Custom, verifying exact wording and unchanged bounded behavior.
- Full verify952 regression passed: 427,604 expanded assertions and all other executed suites.
- 212 Max joint ranking and safety checks, 4,928 identical unrelated-mode plan cases, 2,158 simulated production planner invocations and 21,452 cross-device assertions. Host models, not hardware performance measures.
- Same compiled DEX and resource payload across continuity and separate test variants, except Android manifest and resources.arsc for the package identity.
- APK signature/zip alignment verified. Android 7+ (min SDK 24), target SDK 36, no INTERNET permission, under 1 MB.

## Installation
The historical independent v0.2.61 signing key is not present in the current workspace. Do NOT uninstall the old app to install this minor patch. The installable separate Test APK uses a new test signature and package com.hakunaalabs.screenrecorder.prototype.safe262, and is intended to coexist with the previous safe240 app. Existing recordings/shared media are not deleted by installing another package; app-private settings and history are independent. The unsigned original-package APK (safe240) is also included in the complete source archive for signing with the original certificate if available. No keys are included. It cannot be installed unsigned and the old key cannot be recovered from an APK.

No physical Android execution was performed. This patch is not a performance change, and no new hardware FPS or lag claims are made.
