"""Host tests using real AVC/HEVC encoded fixtures and production Fragments -> flat converter."""
import json,subprocess as sp,tempfile,pathlib,os,hashlib,sys
root=pathlib.Path(__file__).resolve().parent.parent
src=root/'src/com/onemb/screenrecorder'
def run(*args):return sp.check_output(list(map(str,args)),stderr=sp.DEVNULL)
def packets(f):
 p=json.loads(run('ffprobe','-v','error','-show_packets','-show_data_hash','sha256','-of','json',f))['packets']
 return [[x for x in p if x['stream_index']==i] for i in (0,1)]
def hashes(f):
 s=run('ffmpeg','-v','error','-i',f,'-map','0:v:0','-fps_mode','passthrough','-f','framemd5','-').decode()
 return [x.split(',')[-1].strip() for x in s.splitlines() if not x.startswith('#')]
with tempfile.TemporaryDirectory() as temp:
 t=pathlib.Path(temp);run('javac','-d',t,src/'Fragments.java',src/'FlatPlayback117.java',root/'tools/Reorder241.java',root/'tools/FlatPlayback117Test.java')
 for codec in ('h264','hevc'):
  for bf in (0,3):
   for audio in (False,True):
    p=t/f'{codec}-{bf}-{audio}';p.mkdir();os.chdir(p)
    args=['ffmpeg','-v','error','-y','-f','lavfi','-i','testsrc2=size=320x180:rate=60:duration=3']
    if audio:args+=['-f','lavfi','-i','sine=frequency=913:sample_rate=48000:duration=3','-ac','2','-c:a','aac']
    args+=['-c:v','libx264' if codec=='h264' else 'libx265','-threads','1','-bf',str(bf),'-g','60','-pix_fmt','yuv420p']
    if codec=='hevc':args+=['-x265-params','pools=none:frame-threads=1:log-level=error:bframes='+str(bf)]
    run(*args,'reference.mp4')
    run('ffmpeg','-v','error','-y','-i','reference.mp4','-map','0:v','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'input.annex')
    rows=json.loads(run('ffprobe','-v','error','-show_packets','-of','json','reference.mp4'))['packets']
    with open('samples.tsv','w') as f:
     for x in rows:
      pts=round(float(x['pts_time'])*1e6)
      if pts<0:continue
      print(x['pos'],x['size'],pts,int('K' in x['flags']),x['stream_index'],round(float(x['dts_time'])*1000),sep='\t',file=f)
    # A long still end, audio-only fragments and reordered pictures.
    run('java','-cp',t,'com.onemb.screenrecorder.Reorder241',codec,60,int(audio),12000000,'idle')
    h=hashlib.sha256(pathlib.Path('generated.mp4').read_bytes()).hexdigest()
    print(run('java','-cp',t,'com.onemb.screenrecorder.FlatPlayback117Test','generated.mp4','flat.mp4').decode().strip(),flush=True)
    a,b=packets('generated.mp4'),packets('flat.mp4')
    for x,y in zip(a,b):
     assert len(x)==len(y) and [i['data_hash'] for i in x]==[i['data_hash'] for i in y],(codec,bf,audio,'samples')
     if x:
      delta=max(abs(float(i['pts_time'])-float(j['pts_time'])) for i,j in zip(x,y))
      assert delta<=.00002,(codec,bf,audio,'PTS',delta)
    assert hashes('generated.mp4')==hashes('flat.mp4'),(codec,bf,audio,'decoded pixels')
    assert hashlib.sha256(pathlib.Path('generated.mp4').read_bytes()).hexdigest()==h
    # Deliberately corrupt final payload before conversion, source must not be accepted.
    damaged=bytearray(pathlib.Path('generated.mp4').read_bytes());damaged[-20]^=1;pathlib.Path('bad.mp4').write_bytes(damaged)
    q=sp.run(['java','-cp',str(t),'com.onemb.screenrecorder.FlatPlayback117Test','bad.mp4','reject.mp4'],stdout=sp.DEVNULL,stderr=sp.DEVNULL)
    assert q.returncode!=0
    print('PASS',codec,bf,audio,'packet hashes, PTS, decoded pixels, source immutable, corrupted fragment rejects',flush=True)
