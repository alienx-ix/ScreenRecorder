# Smooth changes in 0.9.14

- Removed the automatic preference for smaller images at similar estimated speeds. Within the same high-refresh target a larger eligible direct profile may replace the leader if its estimated sustainable rate reaches 96% of the leader and its bitrate coverage reaches 95% of the leader. Eligibility also accounts for foreground slowdown and stability. A proven stable leader is protected from an unmeasured challenger.
- Hardware Smooth starts with the Quality bits-per-pixel budget. At 1080 × 2400 and 120 fps that is 47.59 Mbps AVC or 34.37 Mbps HEVC before codec limits. These are encoder targets. File size and measured rates depend on content. At those rates, video alone would occupy about 357 or 258 MB per minute.
- Smooth skips scene-driven bitrate changes and the overshoot discount on hardware. The encoder can still vary output with content. Load and heat protections can reduce bitrate and restore it when pressure subsides. The app retains its direct capture route and motion-window tracking.
- Previous encoder geometry can guide compatibility checks. Performance measurements stay specific to the actual profile.

The signed APK was built using JDK 17, Android SDK 36 and Gradle 8.13. Signature and alignment checks passed. Lint reported zero errors and 27 warnings. Verification covers desktop checks, simulated workloads and a synthetic FFmpeg counter. No measurements were made on a physical phone. Both codecs use lossy compression. Profile selection cannot guarantee full resolution, zero lag or a specific delivered frame rate.
