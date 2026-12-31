# 480p Direct

The new Smooth option uses a 480-pixel short edge, keeping the screen aspect ratio within 1.5% to accommodate encoder alignment. A smaller native screen is never enlarged. Portrait 1080 × 2400 normally maps to 480 × 1066. This is about 80% fewer output pixels. The decrease in processing time depends on the device.

The target follows the display peak and recent pressure limits. The app requests a higher bitrate per pixel than ordinary Smooth to protect fine details after scaling. For 480 × 1066 at 120 fps the initial requests are about 12.5 Mbps AVC and 8.8 Mbps HEVC, subject to encoder limits. Small text loses detail compared with native resolution. The app does not force display refresh or duplicate frames.

The new option uses a direct encoder input surface and excludes app GPU rotation and software fallback. Manual Test & tune can try an unlisted peak profile and an alternate codec when Auto is selected. An encoder test does not measure a game. Smooth can now lift its temporary rate limit after two qualifying stable sessions at sub-HD sizes. Interrupted or overloaded sessions do not count.

Gradle Preview and lint passed with 27 warnings and no lint errors. The signed APK passed signature and alignment checks. Desktop checks cover selection, timing, simulated storage and rendering logic. tools/check_480.py uses FFmpeg to encode and decode a synthetic pattern. It does not exercise the Android capture pipeline. Physical-device FPS, heat, responsiveness and image quality remain unverified.
