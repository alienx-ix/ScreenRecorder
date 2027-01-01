"""Exact decoded RGB and VUI tests for 2 s motion + 55.65 s idle, using actual PCM generator and mux code."""
from pathlib import Path
import tempfile,subprocess as sp,os,json,hashlib
root=Path(__file__).resolve().parents[1];src=next((root/'app/src/main').rglob('Fragments.java')).parent
def run(*a):return sp.check_output(list(map(str,a)))
def ff(*a):return run('ffmpeg','-v','error','-y',*a)
def frames(path,seek=None):
    opts=[] if seek is None else ['-ss',str(seek)]
    tail=[] if seek is None else ['-frames:v','1']
    return [x.rsplit(',',1)[-1].strip() for x in run('ffmpeg','-v','error','-xerror',*opts,'-i',path,'-map','0:v','-vf','format=rgb24','-fps_mode','passthrough',*tail,'-f','framemd5','-').decode().splitlines() if not x.startswith('#')]
def col(path):
    return json.loads(run('ffprobe','-v','error','-show_frames','-select_streams','v','-show_entries','frame=color_range,color_space,color_primaries,color_transfer','-of','json',path))['frames'][-1]
with tempfile.TemporaryDirectory() as t:
    d=Path(t);run('javac','-d',d,src/'Fragments.java',src/'FileSeal269.java',src/'Still266.java',src/'ColorSps268.java',src/'FlatTag267.java',root/'tools/StillTest266.java',root/'tools/TailFile264Test.java',root/'tools/FlatTagTest267.java')
    count=0
    for codec,encoder in [('h264','libx264'),('hevc','libx265')]:
        for r,range_name,pix in [(1,'pc','yuvj420p'),(2,'tv','yuv420p')]:
            for std,space,iso in [(1,'bt709',1),(4,'smpte170m',6)]:
                w=d/(codec+range_name+space);w.mkdir();os.chdir(w)
                extra=['-x264-params',f'fullrange={"on" if r==1 else "off"}:colorprim={space}:transfer=bt709:colormatrix={space}'] if codec=='h264' else ['-x265-params',f'pools=none:log-level=error:range={"full" if r==1 else "limited"}:colorprim={space}:transfer=bt709:colormatrix={space}']
                ff('-f','lavfi','-i','testsrc2=size=320x180:rate=30:duration=2','-c:v',encoder,'-threads',1,'-bf',0,'-g',30,'-color_range',range_name,'-colorspace',space,'-color_primaries',space,'-color_trc','bt709',*extra,'reference.mp4')
                ff('-i','reference.mp4','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'input.annex')
                ff('-i','reference.mp4','-vf','select=eq(n\\,59)','-frames:v',1,'-pix_fmt',pix,'-f','rawvideo','last.yuv')
                run('java','-cp',d,'com.hakunaalabs.screenrecorder.studio.StillTest266',320,180,r,iso,1,iso)
                source=Path('reference.mp4');rows=json.loads(run('ffprobe','-v','error','-show_packets','-of','json',source))['packets']
                packet=Path(codec+'.packet').read_bytes();offset=source.stat().st_size
                with source.open('ab') as f:f.write(packet)
                with open('samples.tsv','w') as f:
                    for x in rows:
                        p=round(float(x['pts_time'])*1e6);print(x['pos'],x['size'],p,int('K'in x['flags']),0,p//1000,sep='\t',file=f)
                    print(offset,len(packet),57649000,1,0,57649,sep='\t',file=f)
                run('java',f'-Dstandard={std}',f'-Drange={r}','-cp',d,'com.hakunaalabs.screenrecorder.studio.TailFile264Test',codec)
                orig=frames('original.mp4');assert len(orig)==60
                assert frames('candidate.mp4')==orig+[orig[-1]],(codec,range_name,space,'RGB frames')
                assert col('candidate.mp4')==col('original.mp4'),(codec,range_name,space,'VUI')
                for sec in [10,30,55,57]:
                    assert frames('candidate.mp4',sec)==[orig[-1]],(codec,range_name,space,sec)
                # Host remux (not Android MediaMuxer) plus exact production tag patch:
                # prove the same PCM still survives a conventional MP4 container.
                ff('-i','candidate.mp4','-c','copy','-tag:v','hvc1' if codec=='hevc' else 'avc1','flat.mp4')
                run('java','-cp',d,'com.hakunaalabs.screenrecorder.studio.FlatTagTest267','flat.mp4',str(codec=='hevc').lower(),'true')
                assert frames('flat.mp4')==orig+[orig[-1]]
                assert col('flat.mp4')==col('original.mp4')
                for sec in [10,30,55,57]:
                    assert frames('flat.mp4',sec)==[orig[-1]],(codec,range_name,space,sec,'flat')
                count+=1
                print('PASS',codec,range_name,space,'all 60 RGB frames, 8 late RGB seeks across fragmented + host-remuxed flat MP4, exact color metadata',flush=True)
    print('PASS',count,'real file color cases, 64 late seeks')
