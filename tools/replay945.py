"""Replay the actual Max 640p report's capability and load envelope using mock Android APIs."""
import os,subprocess,tempfile,sys
from pathlib import Path
base=Path(__file__).resolve().parent
root=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else base.parent
src=next((root/'app/src/main').rglob('Profiles.java')).parent
cp=os.environ.get('ANDROID_PLATFORM_JAR',os.environ.get('ANDROID_HOME','')+'/platforms/android-36/android.jar')
with tempfile.TemporaryDirectory() as tmp:
 s=(src/'Profiles.java').read_text()
 start=s.index('Screen(Context c) {');end=s.index('String key(Settings s)',start)
 s=s[:start]+'Screen(Context c){width=1080;height=2400;dpi=440;hz=60;maxHz=120;panel=null;}\n        '+s[end:]
 file=Path(tmp)/'Profiles.java';file.write_text(s)
 subprocess.run(['javac','-cp',cp,'-d',tmp,file,src/'Policy.java',*([src/'CustomCheck947.java'] if (src/'CustomCheck947.java').exists() else []),*sorted((base/'model943').glob('*.java')),base/'replay945/MaxReport945.java'],check=True)
 subprocess.run(['java','-Dold='+str(len(sys.argv)>1).lower(),'-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.prototype.MaxReport945'],check=True)
