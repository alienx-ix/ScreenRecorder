"""Exercise the real writer with real x264/x265 packets and Android storage doubles."""
import json,hashlib,subprocess as sp,os
from pathlib import Path
runner=Path(__file__).with_name('integration229.py')
setup=runner.read_text().split(" sp.run(['javac'")[0]
setup=setup.replace('720:1600','320:180').replace('return "video/avc";','return System.getProperty("mime");')
setup=setup.replace('return k.equals("csd-0")?java.nio.ByteBuffer.wrap(new byte[]{0,0,0,1,103,66,0,31,11,0,0,0,1,104,12}):null;', 'try{return k.equals("csd-0")?java.nio.ByteBuffer.wrap(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("config"))):null;}catch(Exception e){throw new RuntimeException(e);}')
setup=setup[:setup.index(' Context c=new Context();Writer')]+'''
 Context c=new Context();Writer w=new Writer(c,false);w.frameRate=120;w.videoFormat=new MediaFormat();
 w.idleTail264=(original,mux,last,end,samples)->null;w.start();
 int n=0;
 try(DataInputStream f=new DataInputStream(new FileInputStream("packets"))){
 while(f.available()>0){
 int size=f.readInt(),key=f.readInt();long pts=f.readLong();byte[] data=new byte[size];f.readFully(data);
 MediaCodec.BufferInfo i=new MediaCodec.BufferInfo();i.set(0,size,pts,key);w.put(false,ByteBuffer.wrap(data),i,pts);n++;
 }}
 if(args[1].equals("idle"))Thread.sleep(350);
 test(w.finishWithin(Long.parseLong(args[0]),5000)&&w.saved&&w.videoCount==n&&w.active==0);
 test(!w.idleAnchor264);
 try(RandomAccessFile file=new RandomAccessFile("sample.mp4","rw")){
 byte[] original=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("sample.mp4"));
 test(Fragments.repair(file.getChannel(),file.getChannel(),w.mux.token)>0);
 test(java.util.Arrays.equals(original,java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("sample.mp4"))));}
 }}""")
 sp.run(['javac','-d','.',*map(str,d.glob('*.java'))],check=True,cwd=wd)
 exercise(d)
'''
def exercise(d):
 import struct
 os.chdir(d)
 def run(*args):return sp.check_output(list(map(str,args)))
 def packets(path):return json.loads(run('ffprobe','-v','error','-show_packets','-of','json',path))['packets']
 def raw(path,rows):
  data=Path(path).read_bytes()
  return [data[int(p['pos']):int(p['pos'])+int(p['size'])] for p in rows]
 def decoded(path):
  return [r.split(',')[-1].strip() for r in run('ffmpeg','-v','error','-xerror','-i',path,'-fps_mode','passthrough','-f','framemd5','-').decode().splitlines() if not r.startswith('#')]
 for codec,mime,enc in [('h264','avc','264'),('hevc','hevc','265')]:
  run('ffmpeg','-y','-v','error','-f','lavfi','-i','testsrc2=s=320x180:r=2','-frames:v',5,'-c:v','libx'+enc,'-threads',1,'-preset','ultrafast','-x'+enc+'-params','keyint=4:bframes=0:scenecut=0:open-gop=0'+(':pools=none:log-level=error' if enc=='265' else ''),'ref.mp4')
  run('ffmpeg','-v','error','-y','-i','ref.mp4','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'config')
  rows=packets('ref.mp4');src=raw('ref.mp4',rows);orig=decoded('ref.mp4')
  assert 'K' in rows[4]['flags']
  for n,end,mode,anchor in [(5,57650000,'idle',True),(5,57650000,'normal',True),(1,600000000,'idle',True),(4,57650000,'idle',False),(5,2020000,'normal',False)]:
   anchor=False # original stays unchanged when candidate unavailable
   with open('packets','wb') as f:
    for i,p in enumerate(rows[:n]):f.write(struct.pack('>iiq',len(src[i]),int('K' in p['flags']),i*500000)+src[i])
   run('java','-Dmime=video/'+mime,'com.hakunaalabs.screenrecorder.studio.Integration',end,mode,str(anchor).lower())
   out='sample.mp4';actual=packets(out)
   assert raw(out,actual)==src[:n]+([src[n-1]] if anchor else [])
   assert decoded(out)==orig[:n]+([orig[n-1]] if anchor else [])
   assert [round(float(p['pts_time'])*1e6) for p in actual]==[i*500000 for i in range(n)]+([end-1000] if anchor else [])
   duration=float(run('ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',out))
   assert abs(duration-end/1e6)<.001,(duration,end)
   if anchor:
    for sec in [10,30,55,57,end/1e6-.01]:
     md=run('ffmpeg','-v','error','-ss',sec,'-i',out,'-frames:v','1','-f','md5','-').decode().strip()
     assert md=='MD5='+orig[n-1],(codec,sec,md,orig[n-1])
   print('PASS',codec,n,mode,duration,'anchor',anchor,'original bytes, PTS, hashes, FPS count, repair',flush=True)
exec(setup)
