"""Run a known 60 packet/s, 30 counter change/s clip through the analyzer."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile

with tempfile.TemporaryDirectory() as tmp:
    path = Path(tmp) / "counter.mp4"
    cmd = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-f", "rawvideo",
           "-pix_fmt", "gray", "-s", "480x270", "-r", "60", "-i", "-",
           "-pix_fmt", "yuv420p", "-c:v", "libx264", "-crf", "19", str(path)]
    with subprocess.Popen(cmd, stdin=subprocess.PIPE) as proc:
        for i in range(121):
            bits = "1010" + format((65515 + i//2) % 65536, "016b") + "0101"
            row = b"".join(bytes([255 if b == "1" else 0]) * 20 for b in bits)
            proc.stdin.write(row * 270)
    assert proc.returncode == 0
    analyzer = Path(__file__).with_name("check_mp4.py")
    for duration in [1, 2]:
        report = json.loads(subprocess.check_output(
            [sys.executable, str(analyzer), str(path), "--fps", "60", "--counter",
             "--end", str(duration)]))
        motion = report["visual_motion"]
        assert report["encoded_fps"] == 60 and motion["counter_changes_per_second"] == 30
        assert motion["repeated_counter_intervals"] == duration*30
        assert motion["skipped_counter_values"] == 0
    print("PASS FFmpeg visual counter, 60 encoded FPS / 30 changes per second, trim and wrap")
