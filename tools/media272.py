from pathlib import Path
import tempfile,subprocess as sp,json
from contextlib import contextmanager
root=Path(__file__).resolve().parents[1]
source=next((root/'app/src/main').rglob('Mp4Facts272.java'))
with tempfile.TemporaryDirectory() as td:
 d=Path(td);sp.run(['javac','-d',td,str(source),str(root/'tools/Mp4Facts272Test.java')],check=True)
 for codec in ('libx264','libx265'):
  for frag in (False,True):
   p=d/(codec+str(frag)+'.mp4')
   cmd=['ffmpeg','-hide_banner','-loglevel','error','-y','-f','lavfi','-i','testsrc2=size=320x180:rate=120','-f','lavfi','-i','anullsrc=r=48000:cl=stereo','-t','1.5','-c:v',codec,'-preset','ultrafast','-threads','2','-c:a','aac','-pix_fmt','yuv420p']
   if codec=='libx265': cmd+=['-x265-params','pools=2:frame-threads=1:log-level=error']
   if frag:cmd+=['-movflags','+frag_keyframe+empty_moov+default_base_moof','-frag_duration','300000']
   cmd+=[str(p)];sp.run(cmd,check=True)
   probe=sp.check_output(['ffprobe','-v','error','-select_streams','v:0','-count_packets','-show_entries','stream=nb_read_packets','-of','json',str(p)])
   count=json.loads(probe)['streams'][0]['nb_read_packets']
   sp.run(['java','-cp',td,'com.hakunaalabs.screenrecorder.studio.Mp4Facts272Test',str(p),count],check=True)
