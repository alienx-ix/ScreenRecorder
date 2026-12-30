"""Desktop MP4 timing sanity checks only. Not an Android FPS benchmark."""
import tempfile, subprocess, json
for w,h in [(720,1600),(864,1920),(1080,2400)]:
    from pathlib import Path
    with tempfile.TemporaryDirectory() as directory:
        f=Path(directory)/"motion.mp4"
        subprocess.run(["ffmpeg","-nostdin","-v","error","-f","lavfi","-i",f"testsrc2=size={w}x{h}:rate=120:duration=1","-c:v","libx264","-threads","2","-preset","veryfast","-bf","0","-b:v",str(round(w*h*.18*102)),"-pix_fmt","yuv420p",str(f)],check=True)
        data=json.loads(subprocess.check_output(["ffprobe","-v","error","-show_entries","stream=width,height,nb_frames:packet=pts,dts","-of","json",str(f)]))
        stream=data["streams"][0]
        assert (stream["width"],stream["height"],int(stream["nb_frames"]))==(w,h,120)
        packets=data["packets"]
        assert all(x[k]<y[k] for k in ("pts","dts") for x,y in zip(packets,packets[1:]))
        subprocess.run(["ffmpeg","-v","error","-xerror","-i",str(f),"-f","null","-"],check=True)
        print(f"PASS synthetic FFmpeg {w}x{h} H.264 120 frames, 120 fps timebase, increasing PTS/DTS and complete decode")
