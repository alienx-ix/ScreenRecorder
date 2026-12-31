import subprocess,tempfile,json,os,sys,struct,hashlib,random,collections,re
from pathlib import Path
source=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else Path(__file__).resolve().parents[1]
def run(*args):return subprocess.check_output(args,stderr=subprocess.DEVNULL)
def ff(*args):subprocess.run(['ffmpeg','-hide_banner','-loglevel','error',*args],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,check=True)
def packets(path):return json.loads(run('ffprobe','-v','error','-show_packets','-show_entries','packet=stream_index,pts_time,dts_time,size,pos,flags,duration_time','-of','json',path))['packets']
def us(v):return round(float(v)*1e6)
def times(p,i):return [us(v['pts_time']) for v in p if v['stream_index']==i]
def frames(path,seek=None):
 opts=[] if seek is None else ['-ss',f'{seek/1e6:.6f}']
 tail=[] if seek is None else ['-frames:v','1']
 lines=run('ffmpeg','-threads','2','-v','error',*opts,'-i',path,'-map','0:v:0','-fps_mode','passthrough',*tail,'-f','framemd5','-').decode().splitlines()
 return [x.split(',')[-1].strip() for x in lines if not x.startswith('#')]
def duration(path):return float(run('ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',path))
def boxes(data,start,end):
 while start+8<=end:
  n,t=struct.unpack_from('>I4s',data,start)
  if n<8 or start+n>end:break
  yield t,start+8,start+n
  start+=n
def decode_ranges(path):
 data=Path(path).read_bytes();prev={};overlap=collections.Counter();worst=collections.Counter();count=0
 for tag,a,b in boxes(data,0,len(data)):
  if tag!=b'moof':continue
  for t,c,d in boxes(data,a,b):
   if t!=b'traf':continue
   track=base=span=None
   for x,y,z in boxes(data,c,d):
    if x==b'tfhd':track=struct.unpack_from('>I',data,y+4)[0]
    if x==b'tfdt':base=struct.unpack_from('>Q',data,y+4)[0]
    if x==b'trun':
     n=struct.unpack_from('>I',data,y+4)[0];span=sum(struct.unpack_from('>I',data,y+12+16*i)[0] for i in range(n))
   if track is None or base is None or span is None:raise ValueError("missing tfdt/trun")
   if track in prev and base<prev[track]:
    overlap[track]+=1;worst[track]=max(worst[track],(prev[track]-base)*(10 if track==1 else 1))
   prev[track]=base+span
   count+=1
 return count,dict(overlap),dict(worst)
def jav(*args):subprocess.run(['java','-cp','classes','com.hakunaalabs.screenrecorder.studio.Reorder241',*args],check=True)
rng=random.Random(241)
failures=[]
with tempfile.TemporaryDirectory() as tmp:
 os.chdir(tmp)
 subprocess.run(['javac','-d','classes',str(next((source/'app/src/main').rglob('Fragments.java'))),str(source/'tools/Reorder241.java'),str(Path(__file__).resolve().parent/'ShortRepairAudit.java'),str(Path(__file__).resolve().parent/'Sps243.java')],check=True)
 cases=[
 ('hevc',120,8,4,True,'variable-normal',835000),
 ('hevc',120,8,4,True,'variable-idle-all',835000),
 ('h264',120,8,4,True,'variable-normal',835000),
 ('hevc',120,8,4,True,'variable-normal',500000),
 ('hevc',30,16,5,True,'variable-idle-all',2000000),
 ('hevc',60,3,4,True,'variable-normal',5000000),
 ('hevc',60,0,4,True,'variable-normal',835000),
 ]
 if '--continuous' in sys.argv:
  cases=[('hevc',120,8,4,True,'continuous',835000),('hevc',60,3,4,True,'continuous',499000)]
 if "--stress" in sys.argv:cases=[cases[4],("hevc",120,8,4,False,"variable-idle-all",4800000000)]
 if "--reverse" in sys.argv:cases.reverse()
 for codec,fps,bf,seconds,audio,mode,gap in cases:
  print("Gap us",gap,flush=True)
  enc='libx264' if codec=='h264' else 'libx265'
  args=['-f','lavfi','-i',f'testsrc2=size=320x180:rate={fps}']
  if audio:args+=['-f','lavfi','-i',f'sine=frequency=1000:sample_rate=48000:duration={seconds}']
  extra=['-x265-params',f'pools=1:frame-threads=2:bframes={bf}:log-level=error'] if codec=='hevc' else ['-x264-params',f'bframes={bf}:b-adapt=0']
  args+=['-t',str(seconds),'-c:v',enc,'-preset','medium','-threads','2','-bf',str(bf),'-g',str(fps),'-pix_fmt','yuv420p',*extra]
  args+=['-c:a','aac','-ac','2','-b:a','192k'] if audio else ['-an']
  if mode=='continuous':
   # Keep microphone samples flowing through a video-only stall.
   args[args.index('-t')+1]=str(seconds+gap/1e6)
   args[args.index('-i')+1]+=f':duration={seconds}'
   args[args.index('-t')-1]=f'sine=frequency=1000:sample_rate=48000:duration={seconds+gap/1e6}'
  ff(*args,'-y','reference.mp4')
  ff('-i','reference.mp4','-map','0:v:0','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'-y','input.annex')
  if mode.startswith('novui'):
   # Strip VUI from the SPS only in the codec configuration; keep all original
   # compressed video and audio packets. The syntax preceding VUI is unchanged.
   proc=subprocess.run(['ffmpeg','-v','info','-i','reference.mp4','-map','0:v:0','-c','copy','-bsf:v','trace_headers','-frames:v','1','-f','null','-'],capture_output=True,text=True,check=True)
   m=re.search(r'\]\s+(\d+)\s+vui_parameters_present_flag',proc.stderr)
   assert m
   bitpos=int(m.group(1))-8
   raw=Path('input.annex').read_bytes();marks=list(re.finditer(b'\x00\x00(?:\x00)?\x01',raw))
   out=bytearray()
   for i,mark in enumerate(marks):
    n=raw[mark.end():marks[i+1].start() if i+1<len(marks) else len(raw)]
    if n and n[0]&31==7:
     rb=bytearray();zeros=0
     for x in n[1:]:
      if zeros>=2 and x==3:zeros=0;continue
      rb.append(x);zeros=zeros+1 if x==0 else 0
     bits=''.join(f'{x:08b}' for x in rb)
     assert bits[bitpos]=='1'
     bits=bits[:bitpos]+'01';bits+='0'*((-len(bits))%8)
     rb=bytes(int(bits[j:j+8],2) for j in range(0,len(bits),8))
     esc=bytearray();zeros=0
     for x in rb:
      if zeros>=2 and x<=3:esc.append(3);zeros=0
      esc.append(x);zeros=zeros+1 if x==0 else 0
     n=n[:1]+esc
    out.extend(b'\x00\x00\x00\x01'+n)
   Path('input.annex').write_bytes(out)
  depth=int(run('java','-cp','classes','com.hakunaalabs.screenrecorder.studio.Sps243',codec,'input.annex').strip())
  print('SPS reorder capacity',codec,fps,bf,mode,depth,flush=True)
  assert depth>0 or bf==0, 'expected startup guard'
  inp=[p for p in packets('reference.mp4') if p['stream_index']==0 or us(p['pts_time'])>=0]
  expected={0:[],1:[]}
  def shift(t):return t+(gap if t>=3000000 else 0)
  def mapped(p,k):
   t=us(p[k])
   return t if mode=='continuous' and p['stream_index']==1 else shift(t)
  if mode=='continuous':inp.sort(key=lambda p:mapped(p,'dts_time'))
  with open('samples.tsv','w') as f:
   for p in inp:
    t=mapped(p,'pts_time');expected[p['stream_index']].append(t if p['stream_index'] else ((t+5)//10)*10)
    wall=mapped(p,'dts_time')//1000
    f.write(f"{p['pos']}\t{p['size']}\t{t}\t{int('K' in p['flags'])}\t{p['stream_index']}\t{wall}\n")
  end=shift(round(seconds*1e6))
  log=run('java','-cp','classes','com.hakunaalabs.screenrecorder.studio.Reorder241',codec,str(fps),str(int(audio)),str(end),mode).decode()
  print(log.strip(),flush=True)
  assert 'signed offsets 0' in log,log
  out=packets('generated.mp4');reference=frames('reference.mp4');actual=frames('generated.mp4');errors=[]
  if abs(float(duration('generated.mp4'))-end/1e6)>0.060:errors.append(('duration',duration('generated.mp4'),end))
  originalBytes=Path('reference.mp4').read_bytes();muxBytes=Path('generated.mp4').read_bytes()
  def payload(data,pkts,i):
   return [data[int(p['pos']):int(p['pos'])+int(p['size'])] for p in pkts if p['stream_index']==i]
  for i in (0,1):
   if payload(originalBytes,inp,i)!=payload(muxBytes,out,i):errors.append(('packet bytes',i))
  if reference!=actual:errors.append(('decode',len(reference),len(actual)))
  for i in (0,1):
   a,b=expected[i],times(out,i)
   if a!=b:errors.append(('PTS',i,len(a),len(b),collections.Counter(y-x for x,y in zip(a,b)).most_common(3)))
   dt=[us(p['dts_time']) for p in out if p['stream_index']==i]
   if any(x>=y for x,y in zip(dt,dt[1:])):errors.append(('nonmonotonic DTS',i))
  display=sorted(expected[0])
  # Select random actual presentation timestamps, including the final frame.
  chosen=sorted(set([0,len(display)-1]+[rng.randrange(len(display)) for _ in range(4)]+[max(0,i-d) for i in range(fps,len(display),fps) for d in (1,4,8)]))
  if codec=='hevc' and fps==30:chosen.append(24)
  original_display=sorted(times(inp,0))
  chosen=sorted(set([0,len(display)-1,3*fps-1,3*fps,3*fps+1]))
  for n in chosen:
   original=frames('reference.mp4',original_display[n])
   rendered=frames('generated.mp4',display[n])
   if rendered!=original:
    near=[frames('generated.mp4',display[n]+delta) for delta in (-2,-1,1,2)]
    if original not in near:errors.append(('seek vs reference',n,reference.index(rendered[0]) if rendered and rendered[0] in reference else None,reference.index(original[0]) if original and original[0] in reference else None))
  data=Path('generated.mp4').read_bytes()
  mdat_ends=[b for t,a,b in boxes(data,0,len(data)) if t==b'mdat']
  for ratio in (.25,.5,.75,.95):
   cut=int(len(data)*ratio);Path('cut.mp4').write_bytes(data[:cut])
   if cut<72:continue
   n=int(run('java','-cp','classes','com.hakunaalabs.screenrecorder.studio.ShortRepairAudit','cut.mp4').strip())
   expected_count=sum(x<=cut for x in mdat_ends)
   if n!=expected_count:errors.append(('recovery complete fragments',ratio,n,expected_count))
   if n==0:continue
   recovered=packets('cut.mp4')
   for i in (0,1):
    if times(recovered,i)!=times(out,i)[:len(times(recovered,i))]:errors.append(('repair PTS',ratio,i))
   ff('-i','cut.mp4','-map','0:v:0','-f','null','-')
  if decode_ranges('generated.mp4')[2].get(1,0)>100000:errors.append(('excess decode overlap',decode_ranges('generated.mp4')))
  print('RESULT',codec,fps,bf,seconds,audio,mode,'frames',len(actual),'duration',duration('generated.mp4'),'DTS ranges',decode_ranges('generated.mp4'),'errors',errors,flush=True)
  if errors:failures.append((codec,fps,bf,seconds,errors))
print('CASES',len(cases),'FAILURES',len(failures),flush=True)
sys.exit(bool(failures))
