"""Real reordered-media compatibility regression. No encoder or Android-player claim."""
import collections,json,os,shutil,struct,subprocess,tempfile,sys,math
from pathlib import Path
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('Fragments.java'))
def run(*args,**kw):return subprocess.check_output(args,stderr=subprocess.DEVNULL,**kw)
def ff(*args):subprocess.run(['ffmpeg','-hide_banner','-loglevel','error',*args],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def packets(f):return json.loads(run('ffprobe','-v','error','-show_packets','-show_entries','packet=stream_index,pts_time,dts_time,size,pos,flags,duration_time','-of','json',f))['packets']
def us(s):return round(float(s)*1e6)
def times(p,i):return [us(v['pts_time']) for v in p if v['stream_index']==i]
def framehash(f,seek=None):
 opts=[] if seek is None else ['-ss',f'{seek/1e6:.6f}']
 tail=[] if seek is None else ['-frames:v','1']
 lines=run('ffmpeg','-v','error',*opts,'-i',f,'-map','0:v:0','-fps_mode','passthrough',*tail,'-f','framemd5','-').decode().splitlines()
 return [x.split(',')[-1].strip() for x in lines if not x.startswith('#')]
def duration(f):return float(run('ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',f).strip())
def jav(*args):subprocess.run(['java','com.hakunaalabs.screenrecorder.studio.Reorder241',*args],check=True)
fail=0
with tempfile.TemporaryDirectory() as wd:
 os.chdir(wd);subprocess.run(['javac','-d','.',str(src),str(root/'Reorder241.java')],check=True)
 cases=[(codec,fps,bf,audio,mode) for codec in ('h264','hevc') for fps,bf,audio,mode in [(30,3,True,'normal'),(60,3,True,'normal'),(120,3,True,'normal'),(144,3,False,'normal'),(60,8,True,'normal'),(60,3,True,'idle'),(60,3,True,'variable'),(60,3,True,'hint-idle-all'),(30,8,True,'normal')]]
 for codec,fps,bf,audio,mode in cases:
  # Three seconds of genuine encoded motion. Open/closed GOP implementations differ by codec.
  enc='libx264' if codec=='h264' else 'libx265'
  args=['-f','lavfi','-i',f'testsrc2=size=320x180:rate={fps}']
  if audio:args+=['-f','lavfi','-i','sine=frequency=1000:sample_rate=48000:duration=3']
  extra=['-x265-params',f'pools=1:frame-threads=2:bframes={bf}:log-level=error'] if codec=='hevc' else ['-x264-params',f'bframes={bf}:b-adapt=0']
  args+=['-t','3','-c:v',enc,'-preset','medium','-threads','2','-bf',str(bf),'-g',str(fps),'-pix_fmt','yuv420p',*extra]
  args+=['-c:a','aac','-ac','2','-b:a','192k'] if audio else ['-an']
  ff(*args,'-y','reference.mp4')
  ff('-i','reference.mp4','-map','0:v:0','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'-y','input.annex')
  inp=[p for p in packets('reference.mp4') if p['stream_index']==0 or us(p['pts_time'])>=0]
  expected={0:[],1:[]}
  def transform(t):return t+(int(t/1000000)*23000 if mode=='variable' else 0)
  with open('samples.tsv','w') as f:
   for n,p in enumerate(inp):
    t=transform(us(p['pts_time']));expected[p['stream_index']].append(t)
    wall=round(float(p['dts_time'])*1000)
    if mode=='variable':wall+=int(wall/1000)*23
    f.write(f"{p['pos']}\t{p['size']}\t{t}\t{int('K' in p['flags'])}\t{p['stream_index']}\t{wall}\n")
  assert any(a>b for a,b in zip(expected[0],expected[0][1:]))
  end=transform(3000000)
  jav(codec,str(fps),str(int(audio)),str(end),mode)
  out=packets('generated.mp4')
  issues=[]
  for i in (0,1):
   a,b=expected[i],times(out,i)
   if a!=b:issues.append((i,'PTS delta',collections.Counter(y-x for x,y in zip(a,b)).most_common(3),'counts',len(a),len(b)))
   dt=[us(p['dts_time']) for p in out if p['stream_index']==i]
   if any(x>=y for x,y in zip(dt,dt[1:])):issues.append((i,'nonmonotonic DTS'))
  ref=framehash('reference.mp4')
  if ref!=framehash('generated.mp4'):issues.append('decoded frame mismatch')
  if abs(duration('generated.mp4')-end/1e6)>.12:issues.append(('duration',duration('generated.mp4'),end/1e6))
  # B-frame output timestamps in decode order; seek to sorted display time.
  sorted_pts=sorted(expected[0])
  for n in (fps//2,fps,2*fps+5,len(ref)-1):
   if n>=len(ref):continue
   try:
    if framehash('generated.mp4',sorted_pts[n])!=ref[n:n+1]:issues.append(('seek',n))
   except subprocess.CalledProcessError:issues.append(('seek failed',n))
  data=Path('generated.mp4').read_bytes();shutil.copyfile('generated.mp4','repaired.mp4');jav('repair','repaired.mp4')
  if Path('repaired.mp4').read_bytes()!=data:issues.append('repair byte mismatch')
  Path('cut.mp4').write_bytes(data[:-9]);jav('repair','cut.mp4')
  cut=packets('cut.mp4')
  for i in (0,1):
   if times(cut,i)!=times(out,i)[:len(times(cut,i))]:issues.append(('repair timing',i))
  ff('-i','cut.mp4','-map','0:v:0','-f','null','-')
  print(('PASS' if not issues else 'FAIL'),codec,fps,bf,audio,mode,issues,flush=True)
  fail+=bool(issues)
print('FAILURES',fail)
sys.exit(bool(fail))
