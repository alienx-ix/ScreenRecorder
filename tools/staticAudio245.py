"""Exercise the real muxer with one video frame and a continuous AAC track."""
from pathlib import Path
import tempfile,subprocess,json,os,struct
src=Path(__file__).resolve().parents[1]
def run(*a):return subprocess.check_output([str(x) for x in a])
def probe(p):
 return json.loads(run('ffprobe','-v','error','-show_packets','-show_streams','-of','json',p))
def mux(*args):run('java','com.hakunaalabs.screenrecorder.studio.Reorder241',*args)
with tempfile.TemporaryDirectory() as tmp:
 os.chdir(tmp)
 run('javac','-d','.',next((src/'app/src/main').rglob('Fragments.java')),src/'tools/Reorder241.java')
 for codec in ['h264','hevc']:
  opts=['-x265-params','pools=none:frame-threads=1:log-level=error'] if codec=='hevc' else []
  run('ffmpeg','-v','error','-y','-f','lavfi','-i','testsrc2=size=320x180:rate=1:duration=1','-f','lavfi','-i','sine=frequency=440:sample_rate=48000:duration=60','-ac',2,'-c:a','aac','-c:v','libx265' if opts else 'libx264',*opts,'-bf',0,'-threads',1,'reference.mp4')
  run('ffmpeg','-v','error','-y','-i','reference.mp4','-map','0:v','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'input.annex')
  packets=[p for p in probe('reference.mp4')['packets'] if float(p['pts_time'])>=0]
  with open('samples.tsv','w') as f:
   for p in packets:
    ts=round(float(p['pts_time'])*1000000)
    print(p['pos'],p['size'],ts,1,p['stream_index'],ts//1000,sep='\t',file=f)
  mux(codec,120,1,60000000,'normal')
  f=Path('generated.mp4')
  data=f.read_bytes();out=probe(f)
  assert len(out['packets'])==len(packets)
  for i in [0,1]:
   a=[x for x in packets if x['stream_index']==i];b=[x for x in out['packets'] if x['stream_index']==i]
   assert [round(float(x['pts_time'])*1000000) for x in a]==[round(float(x['pts_time'])*1000000) for x in b]
   assert abs(float(out['streams'][i]['duration'])-60)<.025
  k=data.index(b'moof')-4
  assert abs(struct.unpack_from('>I',data,k+88)[0]*10-60000000)<25000
  run('ffmpeg','-v','error','-xerror','-i',f,'-fps_mode','passthrough','-f','null','-')
  mux('repair',f)
  assert data==f.read_bytes()
  # Truncate a trailing audio fragment and ensure the video still spans the verified audio.
  f.write_bytes(data[:-2000]);mux('repair',f)
  result=probe(f)
  assert abs(float(result['streams'][0]['duration'])-float(result['streams'][1]['duration']))<.025
  print('PASS',codec,'one static frame plus',len(packets)-1,'AAC samples, 60s playback, exact timestamps, full decode, repair and torn audio tail',flush=True)
