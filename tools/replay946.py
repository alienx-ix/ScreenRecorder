"""Use actual Profiles.list and Choice.format with mock Android codec/format tables."""
import os,subprocess,tempfile
from pathlib import Path
base=Path(__file__).resolve().parent;root=base.parent
src=next((root/'app/src/main').rglob('Profiles.java')).parent
cp=os.environ.get('ANDROID_PLATFORM_JAR',os.environ.get('ANDROID_HOME','')+'/platforms/android-36/android.jar')
with tempfile.TemporaryDirectory() as tmp:
 s=(src/'Profiles.java').read_text();i=s.index('Screen(Context c) {');j=s.index('String key(Settings s)',i)
 s=s[:i]+'Screen(Context c){width=1080;height=2400;dpi=440;hz=60;maxHz=120;panel=null;}\n        '+s[j:]
 f=Path(tmp)/'Profiles.java';f.write_text(s)
 subprocess.run(['javac','-cp',cp,'-d',tmp,f,src/'Policy.java',*([src/'CustomCheck947.java'] if (src/'CustomCheck947.java').exists() else []),*sorted((base/'model943').glob('*.java')),*sorted((base/'replay946').glob('*.java'))],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.prototype.Custom946'],check=True)
