"""Read the 16-bit visual counter in motion.html using decoded presentation order."""
import subprocess
import shutil


def count_motion(path, selected, timestamps):
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise ValueError("Install FFmpeg to read the visual counter.")
    cmd = [ffmpeg, "-v", "error", "-xerror", "-nostdin", "-protocol_whitelist", "file",
           "-f", "mov", "-i", str(path.resolve()), "-map", "0:v:0", "-an", "-sn",
           "-vf", "crop=iw:ih/20:0:ih*0.475,scale=24:1:flags=area,format=gray",
           "-vsync", "0", "-f", "rawvideo", "-"]
    changes = repeats = missing = total = 0
    previous = None
    with subprocess.Popen(cmd, stdout=subprocess.PIPE) as proc:
        while True:
            row = proc.stdout.read(24)
            if not row:
                break
            index = total
            total += 1
            if index not in selected:
                continue
            bits = "".join("1" if level >= 128 else "0" for level in row)
            if (len(row) != 24 or bits[:4] != "1010" or bits[-4:] != "0101"
                    or any(84 < level < 172 for level in row)):
                proc.kill()
                raise ValueError("Counter not clear. Select an uninterrupted full-width motion test interval.")
            value = int(bits[4:20], 2)
            if previous is not None:
                jump = (value - previous) % 65536
                if jump > 4096:
                    proc.kill()
                    raise ValueError("Counter reset or obscured. Choose a shorter test interval.")
                changes += int(jump > 0)
                repeats += int(jump == 0)
                missing += max(jump - 1, 0)
            previous = value
    if proc.returncode or total != len(timestamps):
        raise ValueError("Cannot match decoded images to packet timestamps.")
    span = (timestamps[max(selected)] - timestamps[min(selected)]) / 1e6
    return {"counter_changes": changes, "counter_changes_per_second": round(changes/span, 3),
            "repeated_counter_intervals": repeats, "skipped_counter_values": missing,
            "scope": "Changes in the recorded browser counter. The browser may skip rendering callbacks. "
                     "This does not measure game FPS."}
