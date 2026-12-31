"""Replay an external HEVC screen recording. No user video is bundled."""
import subprocess as sp, json, tempfile, sys, os, struct, shutil
from pathlib import Path
root=Path(__file__).resolve().parents[1]
path=Path(sys.argv[1]).resolve()
def run(*a):return sp.check_output(list(map(str,a)))
def packets(p):return json.loads(run('ffprobe','-v','error','-show_packets','-select_streams','v','-of','json',p))['packets']
def frames(p):return [r.split(',')[-1] for r in run('ffmpeg','-v','error','-xerror','-i',p,'-fps_mode','passthrough','-f','framemd5','-').decode().splitlines() if not r.startswith('#')]
def payload(p,rows):
 b=Path(p).read_bytes()
 return [b[int(x['pos']):int(x['pos'])+int(x['size'])] for x in rows]
def chunks(b):
 i=0
 while i+8<=len(b):
  n,t=struct.unpack_from('>I4s',b,i)
  assert n>=8
  if t==b'moof':
   assert b[i+72:i+76]==b'trun'
   count=struct.unpack_from('>I',b,i+80)[0]
   for j in range(count):yield i+88+16*j
  i+=n
def durations(p):
 b=Path(p).read_bytes()
 return [struct.unpack_from('>I',b,i)[0] for i in chunks(b)]
def java(*args):run('java','-cp','.', 'com.hakunaalabs.screenrecorder.studio.Reorder241',*args)
with tempfile.TemporaryDirectory() as d:
 os.chdir(d)
 src=next((root/'app/src/main').rglob('Fragments.java'))
 test=(root/'tools/Reorder241.java').read_text().replace('c.w=320;c.h=180','c.w=640;c.h=1422')
 test=test.replace('f.finish(end);','if(arg[4].equals("idle-all")) f.idle(end/1000+4000); f.finish(end);')
 Path('Reorder241.java').write_text(test)
 run('javac','-d','.',src,'Reorder241.java')
 shutil.copyfile(path,'reference.mp4')
 run('ffmpeg','-v','error','-i',path,'-map','0:v:0','-c','copy','-bsf:v','hevc_mp4toannexb','-f','hevc','input.annex')
 rows=packets(path);original=frames(path)
 print('Original samples',len(rows),'sum us',sum(durations(path)),flush=True)
 for mode,count,end in [('normal',len(rows),57650009),('idle-all',len(rows),57650009),('idle-all',1,600000000),('idle-all',4,600000000),('idle-all',1,4800000000),('idle-all',4,4800000000)]:
  expected=rows[:count];pts=[round(float(x['pts_time'])*1000000) for x in expected]
  with open('samples.tsv','w') as f:
   for x,t in zip(expected,pts): print(x['pos'],x['size'],t,int('K' in x['flags']),0,t//1000,sep='\t',file=f)
  java('hevc',120,0,end,mode)
  out=Path('generated.mp4')
  actual=packets(out)
  ticks=[(t+5)//10 for t in pts]
  assert [int(x['pts']) for x in actual]==ticks
  assert max(abs(round(float(x['pts_time'])*1000000)-p) for x,p in zip(actual,pts))<=5
  assert payload(out,actual)==payload(path,expected)
  assert durations(out)==[v-u for u,v in zip(ticks,ticks[1:]+[(end+5)//10])],(mode,count,sum(durations(out))*10,end)
  assert frames(out)==original[:count]
  if count==len(rows):
   for sec in [1,10,30,55,57]:
    result=run('ffmpeg','-v','error','-ss',sec,'-i',out,'-frames:v','1','-f','md5','-')
    assert b'd41d8cd9' not in result
  before=out.read_bytes()
  java('repair',out)
  assert out.read_bytes()==before,'non-idempotent'
  if mode=='idle-all':
   # Simulate an interrupted four-byte update at every sample boundary.
   damaged=bytearray(before)
   for i in chunks(damaged):struct.pack_into('>I',damaged,i,0xdead0000)
   out.write_bytes(damaged);java('repair',out)
   assert out.read_bytes()==before
  print('PASS',mode,count,'first PTS',pts[0],'sum us',sum(durations(out))*10,'end us',end,'bytes, decode, timeline and repair',flush=True)
