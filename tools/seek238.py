"""Compare cold input seeks to full decoded frames. No Android player required."""
import tempfile,subprocess as sp,struct
from pathlib import Path
base=Path(__file__).resolve().parent
src=next((base.parent/'app/src/main').rglob('Fragments.java'))
def run(*args):
 return sp.check_output([str(a) for a in args])
def ff(*args):return run('ffmpeg','-nostdin','-loglevel','error','-y','-threads','2',*args)
def frames(f,seek=None):
 opts=[] if seek is None else ['-ss',str(seek/60)]
 tail=[] if seek is None else ['-frames:v','1']
 return [line.split(b',')[-1] for line in ff(*opts,'-i',f,'-an','-fps_mode','passthrough',*tail,'-f','framemd5','-').splitlines() if not line.startswith(b'#')]
def java(*args):run('java','com.hakunaalabs.screenrecorder.studio.Fragment229Test',*args)
def index(data):
 assert data[-8:]==b'\0\0\0\x08free'
 i=data.index(b'sidx')-4
 pos=i+struct.unpack_from('>I',data,i)[0]
 count=struct.unpack_from('>H',data,i+38)[0]
 for j in range(count):
  n,dt,flags=struct.unpack_from('>III',data,i+40+12*j)
  assert data[pos+4:pos+8]==b'moof' and dt>0 and flags==0x90000000
  pos+=n
 assert pos==len(data)-8
with tempfile.TemporaryDirectory() as tmp:
 import os
 os.chdir(tmp)
 run('javac','-d','.',src,base/'Fragment229Test.java')
 ff('-f','lavfi','-i','anullsrc=r=48000:cl=stereo','-t','12','-c:a','aac','-f','adts','audio.aac')
 count=0
 for fmt in ['h264','hevc']:
  opts=['-c:v','libx264'] if fmt=='h264' else ['-c:v','libx265','-x265-params','pools=none:frame-threads=1:log-level=error']
  ff('-f','lavfi','-i','testsrc2=size=640x360:rate=60','-t','12',*opts,'-threads','2','-bf','0','-g','120','-preset','ultrafast','-f',fmt,'input')
  Path('sizes').write_bytes(run('ffprobe','-v','error','-f',fmt,'-show_entries','packet=size,flags','-of','csv=p=0','input'))
  ref=frames('input');assert len(ref)==720
  for audio in [0,1]:
   java(fmt,60,audio,0)
   raw=Path('test.mp4').read_bytes()
   Path('cut.mp4').write_bytes(raw[:-12000]);java('repair')
   for f in ['test.mp4','cut.mp4']:
    index(Path(f).read_bytes())
    decoded=frames(f);assert len(decoded)>682 and decoded==ref[:len(decoded)]
    for i in [603,33,119,425,120,306,121,681,0]:
     actual=frames(f,i)
     assert actual==[ref[i]],(fmt,audio,f,i)
     count+=1
    print('PASS',fmt,'audio',audio,f,len(decoded),'frames, 9 exact seeks',flush=True)
 print('PASS',count,'cold seeks')
