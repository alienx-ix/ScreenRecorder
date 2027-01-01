"""Independent real media stress of exactly delivered code: 120 fps, B pictures, and color VUI aliases."""
from pathlib import Path
import subprocess as sp, tempfile, os, json, hashlib
root=Path(__file__).resolve().parents[1];src=next((root/'src').rglob('Fragments.java')).parent
def run(*a):return sp.check_output(list(map(str,a)),stderr=None)
def ff(*a):return run('ffmpeg','-v','error','-y',*a)
def frames(p,seek=None,fmt='rgb24'):
    opts=[] if seek is None else ['-ss',str(seek)]
    tail=[] if seek is None else ['-frames:v','1']
    return [x.rsplit(',',1)[-1].strip() for x in run('ffmpeg','-v','error','-xerror','-noautorotate',*opts,'-i',p,'-map','0:v','-vf','format='+fmt,'-fps_mode','passthrough',*tail,'-f','framemd5','-').decode().splitlines() if not x.startswith('#')]
def inspect(p):
    b=Path(p).read_bytes();rows=json.loads(run('ffprobe','-v','error','-show_packets','-of','json',p))['packets']
    return {i:[(x['pts'],x['flags'],b[int(x['pos']):int(x['pos'])+int(x['size'])]) for x in rows if x['stream_index']==i] for i in (0,1)}
def color(p):
    return json.loads(run('ffprobe','-v','error','-show_frames','-select_streams','v','-show_entries','frame=color_range,color_space,color_primaries,color_transfer','-of','json',p))['frames'][-1]
with tempfile.TemporaryDirectory() as tmp:
    d=Path(tmp); j=d/'TailFile264Test.java'
    s=(root/'tools/TailFile264Test.java').read_text().replace('c.w=320;c.h=180;c.fps=30;','c.w=Integer.getInteger("w",320);c.h=Integer.getInteger("h",180);c.fps=Integer.getInteger("fps",30);')
    # The tool uses an existing Fragments muxer & app's real PCM encoder.
    j.write_text(s.replace('screenrecorder.studio','screenrecorder.prototype'))
    (d/'StillTest268.java').write_text((root/'tools/StillTest268.java').read_text().replace('screenrecorder.studio','screenrecorder.prototype'))
    run('javac','-d',d,src/'Fragments.java',src/'FileSeal269.java',src/'Still266.java',src/'ColorSps268.java',d/'StillTest268.java',j)
    def trial(codec,rate,bframes,w,h,standard,rangeval,space,source_transfer,expect):
        folder=d/(codec+str(rate)+str(bframes)+str(w)+space+source_transfer);folder.mkdir();os.chdir(folder)
        hevc=codec=='hevc'; enc='libx265' if hevc else 'libx264'
        extra=['-x265-params',f'pools=none:log-level=error:range={"full" if rangeval==1 else "limited"}:colorprim={space}:transfer={source_transfer}:colormatrix={"bt2020nc" if space=="bt2020" else space}:bframes={bframes}'] if hevc else ['-x264-params',f'fullrange={"on" if rangeval==1 else "off"}:colorprim={space}:transfer={source_transfer}:colormatrix={"bt2020nc" if space=="bt2020" else space}']
        rangename='pc' if rangeval==1 else 'tv'; pix='yuvj420p' if rangeval==1 else 'yuv420p'
        ff('-f','lavfi','-i',f'testsrc2=size={w}x{h}:rate={rate}:duration=2','-f','lavfi','-i','sine=frequency=880:sample_rate=48000:duration=57.65','-ac','2','-c:a','aac','-c:v',enc,'-threads',1,'-preset','ultrafast','-bf',bframes,'-g',rate,'-color_range',rangename,'-colorspace',("bt2020nc" if space=="bt2020" else space),'-color_primaries',space,'-color_trc',source_transfer,*extra,'reference.mp4')
        types=json.loads(run('ffprobe','-v','error','-select_streams','v','-show_frames','-show_entries','frame=pict_type','-of','json','reference.mp4'))['frames']
        if bframes: assert any(v.get('pict_type')=='B' for v in types),(codec,rate,bframes,'no B-pictures')
        ff('-i','reference.mp4','-map','0:v','-c','copy','-bsf:v',codec+'_mp4toannexb','-f',codec,'input.annex')
        ff('-i','reference.mp4','-map','0:v','-vf',f'select=eq(n\\,{2*rate-1})','-frames:v',1,'-pix_fmt',pix,'-f','rawvideo','last.yuv')
        # Exact production Color267.iso maps Android SDR-video (3) to ISO transfer 1.
        iso={1:1,4:6,6:9}[standard]
        print(run('java','-cp',d,'com.hakunaalabs.screenrecorder.prototype.StillTest268',w,h,codec,rangeval,iso).decode().strip())
        source=Path('reference.mp4'); rows=json.loads(run('ffprobe','-v','error','-show_packets','-of','json',source))['packets'];packet=Path(codec+'.packet').read_bytes();offset=source.stat().st_size
        with source.open('ab') as f:f.write(packet)
        with open('samples.tsv','w') as f:
            for x in rows:
                p=round(float(x['pts_time'])*1e6)
                if p>=0: print(x['pos'],x['size'],p,int('K'in x['flags']),x['stream_index'],p//1000,sep='\t',file=f)
            print(offset,len(packet),57649000,1,0,57649,sep='\t',file=f)
        try:
            run('java',f'-Dw={w}',f'-Dh={h}',f'-Dfps={rate}',f'-Dstandard={standard}',f'-Drange={rangeval}','-cp',d,'com.hakunaalabs.screenrecorder.prototype.TailFile264Test',codec,'audio')
        except sp.CalledProcessError:
            raise
        orig,cand=inspect('original.mp4'),inspect('candidate.mp4');assert len(orig[0])==2*rate and orig[0]==cand[0][:-1] and orig[1]==cand[1]
        f=frames('original.mp4');g=frames('candidate.mp4')
        assert len(f)==2*rate and g[:-1]==f
        co,cc=color('original.mp4'),color('candidate.mp4')
        late=[frames('candidate.mp4',sec) for sec in [10,30,55,57]]
        exact=all(z==[f[-1]] for z in late) and g[-1]==f[-1]
        print('RESULT',codec,rate,bframes,w,h,rangename,space,source_transfer,'RGB',exact,'metadata',co,'=>',cc,'original packets',len(orig[0]),'audio',len(orig[1]),flush=True)
        if expect:assert exact and co==cc
    for codec in ('h264','hevc'):
        trial(codec,120,0,320,180,1,2,'bt709','bt709',True)
        trial(codec,120,2,320,180,1,1,'bt709','bt709',True)
        trial(codec,30,4,320,180,1,2,'bt709','bt709',True)
        trial(codec,60,4,320,180,1,1,'bt709','bt709',True)
        trial(codec,144,4,320,180,1,2,'bt709','bt709',True)
        trial(codec,30,0,320,180,4,2,'smpte170m','smpte170m',True)
        trial(codec,30,0,320,180,6,2,'bt2020','bt709',True)
