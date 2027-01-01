"""Host-only proof of output transaction with real compressed media; no Android codec claim."""
from pathlib import Path
import subprocess as sp, tempfile, json, os, re, struct, hashlib
ROOT=Path(__file__).resolve().parents[1]
def run(*a):return sp.check_output(list(map(str,a)))
def ff(*a):return run('ffmpeg','-v','error','-y',*a)
def packets(path):
 b=Path(path).read_bytes()
 p=json.loads(run('ffprobe','-v','error','-show_packets','-of','json',path))['packets']
 return {i:[(float(x['pts_time']),b[int(x['pos']):int(x['pos'])+int(x['size'])]) for x in p if x['stream_index']==i] for i in [0,1]}
def hashes(path):
 return [l.rsplit(',',1)[-1].strip() for l in run('ffmpeg','-v','error','-xerror','-noautorotate','-i',path,'-map','0:v','-fps_mode','passthrough','-f','framemd5','-').decode().splitlines() if not l.startswith('#')]
with tempfile.TemporaryDirectory() as tmp:
 d=Path(tmp);run('javac','-d',d,next((ROOT/'app/src/main').rglob('Fragments.java')),next((ROOT/'app/src/main').rglob('FileSeal269.java')),ROOT/'tools/TailFile264Test.java',ROOT/'tools/StillTest266.java',next((ROOT/'app/src/main').rglob('Still266.java')),next((ROOT/'app/src/main').rglob('ColorSps268.java')),next((ROOT/'app/src/main').rglob('Mp4Facts272.java')),ROOT/'tools/Mp4Facts272Test.java')
 for codec,audio in [('h264',False),('hevc',False),('h264',True),('hevc',True)]:
  folder=d/(codec+str(audio));folder.mkdir();os.chdir(folder)
  enc='libx264' if codec=='h264' else 'libx265'
  opts=[] if codec=='h264' else ['-x265-params','pools=none:log-level=error']
  args=['-f','lavfi','-i','testsrc2=size=320x180:rate=30:duration=2']
  if audio:args+=['-f','lavfi','-i','sine=frequency=880:sample_rate=48000:duration=57.65','-ac','2','-c:a','aac']
  ff(*args,'-c:v',enc,'-threads','1','-bf','0','-g','30',*opts,'reference.mp4')
  ff('-i','reference.mp4','-map','0:v','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'input.annex')
  ff('-i','reference.mp4','-map','0:v','-vf','select=eq(n\\,59)','-frames:v','1','-pix_fmt','yuv420p','-f','rawvideo','last.yuv')
  run('java','-cp',d,'com.hakunaalabs.screenrecorder.studio.StillTest266',320,180)
  rows=json.loads(run('ffprobe','-v','error','-show_packets','-of','json','reference.mp4'))['packets']
  source=Path('reference.mp4');offset=source.stat().st_size
  anchor=Path(codec+'.packet').read_bytes()
  with source.open('ab') as f:f.write(anchor)
  with open('samples.tsv','w') as f:
   for p in rows:
    t=round(float(p['pts_time'])*1e6)
    if t>=0:print(p['pos'],p['size'],t,int('K'in p['flags']),p['stream_index'],t//1000,sep='\t',file=f)
   print(offset,len(anchor),57649000,1,0,57649,sep='\t',file=f)
  print(run('java','-cp',d,'com.hakunaalabs.screenrecorder.studio.TailFile264Test',codec,*(['audio'] if audio else [])).decode().strip())
  for filename,count in [('original.mp4',60),('candidate.mp4',61)]:
   print(run('java','-cp',d,'com.hakunaalabs.screenrecorder.studio.Mp4Facts272Test',filename,count).decode().strip())
  a,b=packets('original.mp4'),packets('candidate.mp4');assert len(a[0])==60 and a[0]==b[0][:-1] and a[1]==b[1]
  h=hashes('original.mp4');assert hashes('candidate.mp4')==h+[h[-1]]
  for t in (10,30,55,57):
   md=run('ffmpeg','-v','error','-noautorotate','-ss',t,'-i','candidate.mp4','-map','0:v','-frames:v','1','-f','md5','-').decode().strip()
   assert md=='MD5='+hashlib.md5(Path('last.yuv').read_bytes()).hexdigest()
  meta=lambda p:json.loads(run('ffprobe','-v','error','-show_entries','stream_side_data=rotation:format=duration','-of','json',p))
  assert meta('original.mp4')==meta('candidate.mp4')
  print('PASS',codec,'audio',audio,'video',len(a[0]),'AAC',len(a[1]),'exact bytes/PTS/pixels/duration/rotation, all late seeks',flush=True)
