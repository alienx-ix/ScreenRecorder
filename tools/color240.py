"""Exercise actual v0.2.40 Fragments color metadata with AVC/HEVC and real AAC packets."""
import hashlib,json,os,shutil,struct,subprocess,tempfile
from pathlib import Path
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('Fragments.java'))
def run(*args,**kw):
 return subprocess.check_output(args,stderr=subprocess.DEVNULL,**kw)
def ff(*args):
 subprocess.run(['ffmpeg','-hide_banner','-loglevel','error',*args],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def packets(f):
 return json.loads(run('ffprobe','-v','error','-show_packets','-show_entries','packet=stream_index,pts_time,dts_time,size,pos,flags','-of','json',f))['packets']
def pts(a):
 return round(float(a['pts_time'])*1e6)
def timestamps(p,i):
 return [pts(v) for v in p if v['stream_index']==i]
def framehash(f,seek=None):
 opts=[] if seek is None else ['-ss',f'{seek/1e6:.6f}']
 tail=[] if seek is None else ['-frames:v','1']
 lines=run('ffmpeg','-v','error',*opts,'-i',f,'-map','0:v:0','-fps_mode','passthrough',*tail,'-f','framemd5','-').decode().splitlines()
 return [x.split(',')[-1].strip() for x in lines if not x.startswith('#')]
def duration(f):
 return float(run('ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',f).strip())
def colr(f):
 b=Path(f).read_bytes();tag=b.find(b'colrnclx')
 return None if tag<0 else struct.unpack_from('>HHHB',b,tag+8)
def jav(*args):
 subprocess.run(['java','com.hakunaalabs.screenrecorder.studio.Color240',*args],check=True)
with tempfile.TemporaryDirectory() as wd:
 os.chdir(wd)
 subprocess.run(['javac','-d','.',str(src),str(root/'Color240.java')],check=True)
 jav('map')
 for codec,enc in [('h264','libx264'),('hevc','libx265')]:
  for sound in (False,True):
   for color in (False,True):
    args=['-f','lavfi','-i','testsrc2=size=320x180:rate=60']
    if sound:args+=['-f','lavfi','-i','sine=frequency=1000:sample_rate=48000:duration=3']
    extra=['-x264-params','colorprim=bt709:transfer=bt709:colormatrix=bt709'] if color and codec=='h264' else []
    if codec=='hevc':extra=['-x265-params','pools=1:frame-threads=2:bframes=0:log-level=error'+(':colorprim=bt709:transfer=bt709:colormatrix=bt709' if color else '')]
    args+=['-t','3','-c:v',enc,'-preset','medium','-threads','2','-bf','0','-g','60','-pix_fmt','yuv420p',*extra]
    if color:args+=['-movflags','+write_colr','-color_primaries','bt709','-color_trc','bt709','-colorspace','bt709','-color_range','tv']
    args+=['-c:a','aac','-ac','2','-b:a','192k'] if sound else ['-an']
    ff(*args,'-y','reference.mp4')
    ff('-i','reference.mp4','-map','0:v:0','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'-y','input.annex')
    inp=[p for p in packets('reference.mp4') if p['stream_index']==0 or pts(p)>=0]
    with open('samples.tsv','w') as f:
     for p in inp:f.write(f"{p['pos']}\t{p['size']}\t{pts(p)}\t{int('K' in p['flags'])}\t{p['stream_index']}\t{round(float(p['dts_time'])*1000)}\n")
    vp=timestamps(inp,0)
    assert len(vp)==180 and all(a<b for a,b in zip(vp,vp[1:])), (codec,sound,color)
    jav(codec,str(int(sound)),str(int(color)))
    out=packets('generated.mp4')
    # Exact microsecond presentation times, including stream start and offsets.
    for i in (0,1):
     assert ([((t+5)//10)*10 for t in timestamps(inp,i)] if i==0 else timestamps(inp,i))==timestamps(out,i), (codec,sound,color,i)
    reference=framehash('reference.mp4')
    assert reference==framehash('generated.mp4'),(codec,sound,color,'decoded frame mismatch')
    assert abs(duration('generated.mp4')-duration('reference.mp4'))<.05
    assert framehash('generated.mp4',vp[-1])==reference[-1:],(codec,sound,color,'last-frame seek')
    assert colr('generated.mp4')==((1,1,1,0) if color else None)
    if color:
     info=json.loads(run('ffprobe','-v','error','-select_streams','v:0','-show_entries','stream=color_space,color_primaries,color_transfer,color_range','-of','json','generated.mp4'))['streams'][0]
     assert info==dict(color_space='bt709',color_primaries='bt709',color_transfer='bt709',color_range='tv'),info
    original=Path('generated.mp4').read_bytes()
    shutil.copyfile('generated.mp4','repaired.mp4');jav('repair','repaired.mp4')
    assert Path('repaired.mp4').read_bytes()==original
    # Remove 1 byte of the last mdat and trailer. Recover the preceding fragments.
    Path('cut.mp4').write_bytes(original[:-9]);jav('repair','cut.mp4')
    recovered=packets('cut.mp4')
    for i in (0,1):
     rs=timestamps(recovered,i);assert rs==timestamps(out,i)[:len(rs)] and (i!=0 or len(rs)>0)
    assert colr('cut.mp4')==colr('generated.mp4')
    recovered_video=timestamps(recovered,0)
    recovered_hash=framehash('cut.mp4')
    assert recovered_hash==reference[:len(recovered_hash)]
    assert framehash('cut.mp4',recovered_video[-1])==recovered_hash[-1:]
    assert abs(duration('cut.mp4')-(max(recovered_video)+1e6/60)/1e6)<.1
    ff('-i','cut.mp4','-map','0:v:0','-f','null','-')
    print(f'PASS {codec} color and no-B PTS, AAC={sound}, color metadata={color}; exact PTS, duration, final-frame seeks, decoded frames, idempotent and torn-tail repair')
 print('PASS 8 codec/audio/color combinations')
