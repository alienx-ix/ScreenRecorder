"""Run inherited policy/writer stress harness against this source layout."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
root=Path(__file__).resolve().parent.parent
main=root/'src/com/hakunaalabs/screenrecorder/prototype'
tests=list((root/'tools/writer-tests').rglob('*.java'))+[root/'tools/verification-tests/Stress.java']
with TemporaryDirectory() as t:
    tmp=Path(t);files=[main/n for n in ('Policy.java','Writer.java','ReplayLog.java')]
    for i,p in enumerate(tests):
        dst=tmp/str(i)/p.name;dst.parent.mkdir()
        dst.write_text(p.read_text().replace('com.hakunaalabs.screenrecorder.studio','com.hakunaalabs.screenrecorder.prototype'))
        files.append(dst)
    run(['javac','-encoding','UTF-8','-d',t,*map(str,files)],check=True)
    run(['java','-cp',t,'com.hakunaalabs.screenrecorder.prototype.Stress'],check=True)
