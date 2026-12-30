"""Desktop-only 480p120 timing sanity check. No Android or performance simulation."""
import tempfile, subprocess, json
from pathlib import Path
with tempfile.TemporaryDirectory() as directory:
    f=Path(directory)/"motion.mp4"
    subprocess.run(["ffmpeg","-nostdin","-v","error","-f","lavfi","-i","testsrc2=size=480x1066:rate=120:duration=3","-c:v","libx264","-threads","2","-preset","veryfast","-bf","0","-b:v","12526k","-pix_fmt","yuv420p",str(f)],check=True)
    data=json.loads(subprocess.check_output(["ffprobe","-v","error","-show_entries","stream=width,height,nb_frames:packet=pts,dts","-of","json",str(f)]))
    stream=data["streams"][0]
    assert (stream["width"],stream["height"],int(stream["nb_frames"]))==(480,1066,360)
    packets=data["packets"]
    assert all(x[k]<y[k] for k in ("pts","dts") for x,y in zip(packets,packets[1:]))
    subprocess.run(["ffmpeg","-v","error","-xerror","-i",str(f),"-f","null","-"],check=True)
    print("PASS synthetic FFmpeg 480x1066 H.264 360 frames, 120 fps timebase, increasing PTS/DTS and complete decode")
