from pathlib import Path
import subprocess as sp, tempfile, os, random
root=Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory() as tmp:
 os.chdir(tmp)
 sp.run(['javac','-d','.',next((root/'app/src/main').rglob('Still266.java')),next((root/'app/src/main').rglob('ColorSps268.java')),root/'tools/StillTest266.java'],check=True)
 for w,h in [(16,16),(18,22),(480,1066),(640,1422),(720,1600),(864,1920),(1080,2400),(2400,1080),(1440,3200)]:
  size=w*h*3//2
  raw=random.Random(w+h).randbytes(size) if w!=640 else bytes(size)
  Path('last.yuv').write_bytes(raw)
  sp.run(['java','com.hakunaalabs.screenrecorder.studio.StillTest266',str(w),str(h)],check=True)
  for codec in ('h264','hevc'):
   y=sp.check_output(['ffmpeg','-v','error','-xerror','-threads','1','-f',codec,'-i',codec+'.annex','-f','rawvideo','-'])
   assert y==raw,(w,h,codec,len(y),len(raw))
   print('PASS',w,h,codec,'YUV bytes',size,'packet',Path(codec+'.packet').stat().st_size,flush=True)
