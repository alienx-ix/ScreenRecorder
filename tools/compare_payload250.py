"""Compare the normal no-reorder fMP4 path to the prior source (BASELINE_ROOT)."""
import hashlib,json,os,subprocess,tempfile,struct
from pathlib import Path
root=Path(__file__).resolve().parent
old=Path(os.environ['BASELINE_ROOT']).resolve()
new=root.parent
def run(*a):return subprocess.check_output(a,stderr=subprocess.DEVNULL)
with tempfile.TemporaryDirectory() as td:
 p=Path(td);os.chdir(td)
 for tag,s in [('old',old),('new',new)]:
  d=p/tag;d.mkdir();loc=next((s/'app/src/main').rglob('Fragments.java'))
  subprocess.run(['javac','-d',str(d),str(loc),str(root/'Color240.java')],check=True)
 for codec,enc in [('h264','libx264'),('hevc','libx265')]:
  extra=['-x265-params','pools=1:frame-threads=1:bframes=0:log-level=error'] if codec=='hevc' else []
  subprocess.run(['ffmpeg','-v','error','-f','lavfi','-i','testsrc2=size=320x180:rate=60','-f','lavfi','-i','sine=frequency=1000:sample_rate=48000:duration=3','-t','3','-c:v',enc,'-threads','1','-bf','0','-g','60',*extra,'-c:a','aac','-ac','2','-y','reference.mp4'],check=True)
  subprocess.run(['ffmpeg','-v','error','-i','reference.mp4','-map','0:v:0','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'-y','input.annex'],check=True)
  inp=json.loads(run('ffprobe','-v','error','-show_packets','-show_entries','packet=stream_index,pts_time,dts_time,size,pos,flags','-of','json','reference.mp4'))['packets']
  with open('samples.tsv','w') as f:
   for v in inp:
    t=round(float(v['pts_time'])*1e6)
    if v['stream_index']==1 and t<0:continue
    f.write(f"{v['pos']}\t{v['size']}\t{t}\t{int('K' in v['flags'])}\t{v['stream_index']}\t{round(float(v['dts_time'])*1000)}\n")
  for color in ('0','1'):
   b=[]
   for tag in ['old','new']:
    subprocess.run(['java','-cp',str(p/tag),'com.hakunaalabs.screenrecorder.studio.Color240',codec,'1',color],check=True)
    b.append(Path('generated.mp4').read_bytes())
   assert len(b[0])==len(b[1]),(codec,color,len(b[0]),len(b[1]))
   at=struct.unpack_from('>I',b[1],56)[0];base=at-65536;allowed=set(range(40,48))|set(range(68,72))|set(range(base+112,base+124))
   differences={i for i,(x,y) in enumerate(zip(b[0],b[1])) if x!=y}
   assert differences<=allowed,(codec,color,sorted(differences-allowed)[:10])
   assert b[0][at:]==b[1][at:]
   Path('legacy-with-audio.mp4').write_bytes(b[0])
   subprocess.run(['java','-cp',str(p/'new'),'com.hakunaalabs.screenrecorder.studio.Color240','repair','legacy-with-audio.mp4'],check=True)
   assert Path('legacy-with-audio.mp4').read_bytes()==b[0]
   print('PASS valid legacy',codec,'AAC, color',color,'repair byte-identical',flush=True)
   print('PASS payload and all fragments byte-identical vs v0.2.49',codec,'color',color,'only initialization guard differs',len(differences),'bytes',flush=True)
