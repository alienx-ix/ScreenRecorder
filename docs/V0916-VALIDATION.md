# Smooth HD selection in 0.9.16

The old Smart ranking allowed a fast 480p candidate to beat every HD choice. A persisted 480p Direct route could also keep forcing low resolution. This release migrates that preference once, isolates route history and filters sizes before ranking and during setup retries. Ordinary Smooth targets at least a 720-pixel short edge on HD displays. Smaller native screens are never enlarged. Lock modes hold the selected short edge, and 480p Direct remains opt-in. The estimate displays the current target. Output dimensions are checked before muxing.

Smart HD keeps direct capture first and allows rotation fallback. Startup retries include lower-load HD choices. Strict direct routes remain direct. No generated frames are added.

## Verification

The preview build passed. Lint reported 0 errors and 27 warnings. Signature and alignment checks passed and the test certificate matches 0.9.15. See ../verification for detailed results. Run python3 tools/run_checks.py for host checks.

The HD matrix includes 7,634 assertions on simulated configurations. Smart HD preferred 1080p at 60 over 480p at 120 and selected 720p at 90 when available in the faster HD case. These are selection tests. No physical Vivo recording, sustained game frame rate, thermal stability, color fidelity or OEM encoder reliability was measured in this release. A 120 Hz panel does not guarantee 120 unique captured frames per second.
