"""Report timing of the first video stream of a local MP4 using FFprobe. Python 3.8+."""
import argparse
import json
import math
from pathlib import Path
import shutil
import subprocess


def percentile(ordered, percent):
    return ordered[max(0, math.ceil(len(ordered) * percent / 100) - 1)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mp4", type=Path)
    parser.add_argument("--fps", type=float, required=True, help="target frame rate")
    parser.add_argument("--start", type=float, default=0, help="first second to include")
    parser.add_argument("--end", type=float, help="last second to include")
    parser.add_argument("--counter", action="store_true", help="read a recording of tools/motion.html only")
    args = parser.parse_args()
    if not args.mp4.is_file():
        parser.error("Supply a local recording.")
    if not (0 < args.fps <= 1000) or not math.isfinite(args.start) or args.start < 0:
        parser.error("Check the target FPS and start time.")
    if args.end is not None and (not math.isfinite(args.end) or args.end <= args.start):
        parser.error("End must be later than start.")
    probe = shutil.which("ffprobe")
    if not probe:
        parser.error("Install FFprobe on this computer and add it to PATH.")
    cmd = [probe, "-v", "error", "-protocol_whitelist", "file", "-f", "mov",
           "-select_streams", "v:0", "-show_entries", "packet=pts_time",
           "-of", "csv=p=0", str(args.mp4.resolve())]
    pts = []
    missing = 0
    with subprocess.Popen(cmd, stdout=subprocess.PIPE, text=True) as proc:
        for line in proc.stdout:
            if not line.strip():
                continue
            try:
                pts.append(round(float(line.split(",")[0]) * 1_000_000))
            except (ValueError, OverflowError):
                missing += 1
    if proc.returncode or len(pts) < 2:
        parser.error("Cannot read at least two timed video packets.")
    pts.sort()  # MP4 decode and presentation order can differ.
    zero = pts[0]
    start = round(args.start * 1e6)
    end = round(args.end * 1e6) if args.end is not None else pts[-1] - zero
    all_pts = pts
    selected = range(next((i for i,p in enumerate(all_pts) if p-zero >= start), len(all_pts)),
                     next((i for i,p in enumerate(all_pts) if p-zero > end), len(all_pts)))
    pts = [all_pts[i]-zero for i in selected]
    if len(pts) < 2 or pts[-1] == pts[0]:
        parser.error("Choose a longer interval with different video timestamps.")
    gaps = [b-a for a, b in zip(pts, pts[1:])]
    ordered = sorted(gaps)
    long_count = sum(g * args.fps > 1_500_000 for g in gaps)
    worst = sorted(range(len(gaps)), key=gaps.__getitem__, reverse=True)[:5]
    report = {
        "target_fps": args.fps,
        "first_and_last_seconds": [pts[0]/1e6, pts[-1]/1e6],
        "video_packets": len(pts),
        "encoded_fps": round(len(gaps)*1_000_000/(pts[-1]-pts[0]), 3),
        "median_gap_ms": percentile(ordered, 50)/1000,
        "p95_gap_ms": percentile(ordered, 95)/1000,
        "p99_gap_ms": percentile(ordered, 99)/1000,
        "worst_gap_ms": ordered[-1]/1000,
        "gap_threshold_ms": round(1500/args.fps, 3),
        "long_gap_count": long_count,
        "long_gap_percent": round(100*long_count/len(gaps), 4),
        "same_timestamp_count": gaps.count(0),
        "unreadable_packet_timestamps_in_file": missing,
        "largest_long_gaps": [{"starts_at_s": pts[i]/1e6, "gap_ms": gaps[i]/1000}
                              for i in worst if gaps[i]*args.fps > 1_500_000],
        "scope": "Packet timing only. Repeated images may have new timestamps. Static content can have large gaps."
    }
    if args.counter:
        from counter import count_motion
        if missing:
            parser.error("Cannot map packets with missing timestamps to the visual counter.")
        try:
            report["visual_motion"] = count_motion(args.mp4, selected, all_pts)
        except ValueError as error:
            parser.error(str(error))
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
