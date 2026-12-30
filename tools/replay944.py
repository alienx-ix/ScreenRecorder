"""Exercise production Profiles.list with the existing mock Android codec tables.
No MediaCodec instance, encoder throughput, phone or emulator involved."""
import os,subprocess,tempfile
from pathlib import Path
base=Path(__file__).resolve().parent
root=base.parent
src=next((root/'app/src/main').rglob('Profiles.java')).parent
cp=os.environ.get('ANDROID_PLATFORM_JAR',os.environ.get('ANDROID_HOME','')+'/platforms/android-36/android.jar')
with tempfile.TemporaryDirectory() as tmp:
 s=(src/'Profiles.java').read_text()
 start=s.index('Screen(Context c) {')
 end=s.index('String key(Settings s)',start)
 s=s[:start]+'Screen(Context c){width=1080;height=2400;dpi=440;hz=maxHz=Integer.getInteger("modelHz",120);panel=null;}\n        '+s[end:]
 file=Path(tmp)/'Profiles.java';file.write_text(s)
 subprocess.run(['javac','-cp',cp,'-d',tmp,file,src/'Policy.java',*([src/'CustomCheck947.java'] if (src/'CustomCheck947.java').exists() else []),*sorted((base/'model943').glob('*.java')),base/'replay944/Replay944.java'],check=True)
 for hz in [120,144]:
  subprocess.run(['java','-DmodelHz='+str(hz),'-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.prototype.Replay944'],check=True)
