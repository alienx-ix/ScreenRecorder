"""Actual flat MP4 sample-entry patch. The codec bytes, timestamps and sample table are identical."""
from pathlib import Path
import tempfile,subprocess as sp,json,shutil,os
root=Path(__file__).resolve().parents[1];src=next((root/'app/src/main').rglob('FlatTag267.java'))
def run(*a):return sp.check_output(list(map(str,a)))
def ff(*a):return run('ffmpeg','-v','error','-y',*a)
def packet_list(path):
    b=Path(path).read_bytes()
    return [(p['stream_index'],p['pts'],p['dts'],p['duration'],p['flags'],b[int(p['pos']):int(p['pos'])+int(p['size'])]) for p in json.loads(run('ffprobe','-v','error','-show_packets','-of','json',path))['packets']]
def frames(path):
    return run('ffmpeg','-v','error','-xerror','-i',path,'-map','0:v','-f','framemd5','-')
with tempfile.TemporaryDirectory() as t:
    d=Path(t);os.chdir(d);run('javac','-d',d,src,root/'tools/FlatTagTest267.java')
    for codec,enc,old,new in [('h264','libx264','avc1','avc3'),('hevc','libx265','hvc1','hev1')]:
        extra=[] if codec=='h264' else ['-x265-params','pools=none:log-level=error']
        for fast in (False,True):
            ff('-f','lavfi','-i','testsrc2=size=320x180:rate=30:duration=1','-f','lavfi','-i','sine=frequency=1000:sample_rate=48000:duration=1','-c:v',enc,'-threads',1,'-bf',0,*extra,'-tag:v',old,'-c:a','aac',*(['-movflags','+faststart'] if fast else []),'original.mp4')
            before=Path('original.mp4').read_bytes();shutil.copyfile('original.mp4','candidate.mp4')
            java=['java','-cp',d,'com.hakunaalabs.screenrecorder.studio.FlatTagTest267']
            run(*java,'candidate.mp4',str(codec=='hevc').lower(),'true')
            assert Path('original.mp4').read_bytes()==before
            assert packet_list('original.mp4')==packet_list('candidate.mp4')
            assert frames('original.mp4')==frames('candidate.mp4')
            assert run('ffprobe','-v','error','-select_streams','v','-show_entries','stream=codec_tag_string','-of','csv=p=0','candidate.mp4').decode().strip()==new
            shutil.copyfile('original.mp4','wrong.mp4');run(*java,'wrong.mp4',str(codec!='hevc').lower(),'false')
            Path('short.mp4').write_bytes(before[:23]);run(*java,'short.mp4',str(codec=='hevc').lower(),'false')
            print('PASS',codec,'faststart',fast,'exact compressed packets, PTS, decoded frames, wrong codec and truncated file rejected',flush=True)
