"""Generate synthetic motion and silence. Validate exact sample timelines and simulated crashes."""
import tempfile,subprocess as sp,os,json,struct,hashlib
from pathlib import Path
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('Fragments.java'))
def run(*a):return sp.check_output(a)
def java(*args):return run('java','com.hakunaalabs.screenrecorder.studio.Fragment229Test',*map(str,args))
def ff(*args):return run('ffmpeg','-nostdin','-y','-loglevel','error','-xerror',*args)
def probe(name):
 return json.loads(run('ffprobe','-v','error','-show_streams','-show_packets','-show_entries','packet=pts,stream_index:stream=codec_name,time_base,channels,duration','-of','json',name))
def hashes(name):
 return [row.split(b',')[-1] for row in ff('-threads','2','-noautorotate','-i',name,'-map','0:v','-vsync','0','-f','framemd5','-').splitlines() if not row.startswith(b'#')]
with tempfile.TemporaryDirectory() as d:
 os.chdir(d)
 run('javac','-d','.',src,root/'Fragment229Test.java')
 ff('-f','lavfi','-i','anullsrc=r=48000:cl=stereo','-t','4','-c:a','aac','-f','adts','audio.aac')
 for fmt,fps in [('h264',120),('hevc',144)]:
  opts=['-c:v','libx264'] if fmt=='h264' else ['-c:v','libx265','-x265-params','pools=none:frame-threads=1:log-level=error']
  ff('-f','lavfi','-i',f'testsrc2=size=640x360:rate={fps}','-frames:v',str(3*fps),*opts,'-threads','2','-g',str(fps),'-bf','0','-preset','ultrafast','-f',fmt,'input')
  Path('sizes').write_bytes(run('ffprobe','-v','error','-f',fmt,'-show_entries','packet=size,flags','-of','csv=p=0','input'))
  original=hashes('input')
  assert len(original)==fps*3
  for sound,rot,mode in [(0,0,'variable'),(1,90,'fixed')]:
   print(java(fmt,fps,sound,rot,mode).decode().strip(),flush=True)
   info=probe('test.mp4');v=[p['pts'] for p in info['packets'] if p['stream_index']==0]
   expected=[i*1000000//fps+(i*237+i//30*20000 if mode=='variable' else 0) for i in range(fps*3)]
   assert v==[(x+5)//10 for x in expected],(v[:6],expected[:6],len(v))
   assert hashes('test.mp4')==original
   if sound:
    a=[p['pts'] for p in info['packets'] if p['stream_index']==1]
    assert a==[i*1024000000//48000 for i in range(len(a))] and len(a)>130
    assert abs(info['streams'][0]['side_data_list'][0]['rotation'])==rot
    ff('-i','test.mp4','-map','0:a','-f','null','-')
   print('PASS',fmt,fps,mode,'all decoded frame hashes and packet timestamps, audio',sound,'rotation',rot,flush=True)
  result=sp.run(['java','com.hakunaalabs.screenrecorder.studio.Fragment229Test',fmt,str(fps),'1','0','kill'])
  assert result.returncode==19
  raw=Path('test.mp4').read_bytes()
  for mode in ['killed','torn','corrupt']:
   cut=raw if mode=='killed' else raw[:-127] if mode=='torn' else raw[:-1]+bytes([raw[-1]^1])
   Path('cut.mp4').write_bytes(cut);java('repair')
   recovered=hashes('cut.mp4')
   assert len(recovered)>=fps*1.65 and recovered==original[:len(recovered)]
   repaired=Path('cut.mp4').read_bytes()
   assert repaired[-8:]==bytes.fromhex('0000000866726565') and len(repaired)-8<=len(cut)
   print('PASS',fmt,mode,'recovered',len(recovered),'of',fps*2+7,'frames submitted to writer',flush=True)
