"""Run production option-check state with injected setup outcomes (no physical codec)."""
import os,subprocess,tempfile
from pathlib import Path
base=Path(__file__).resolve().parent;root=base.parent
src=next((root/'app/src/main').rglob('Profiles.java')).parent
cp=os.environ.get('ANDROID_PLATFORM_JAR',os.environ.get('ANDROID_HOME','')+'/platforms/android-36/android.jar')
with tempfile.TemporaryDirectory() as tmp:
 s=(src/'Profiles.java').read_text();i=s.index('Screen(Context c) {');j=s.index('String key(Settings s)',i)
 s=s[:i]+'Screen(Context c){width=1080;height=2400;dpi=440;hz=60;maxHz=120;panel=null;}\n        '+s[j:]
 f=Path(tmp)/'Profiles.java';f.write_text(s)
 subprocess.run(['javac','-cp',cp,'-d',tmp,f,src/'Policy.java',src/'CustomCheck947.java',src/'CustomOptions949.java',src/'CustomMatrix950.java',src/'CustomGate951.java',src/'CustomGuide954.java',src/'CustomEditor955.java',src/'CustomScan958.java',base/'replay947/Editor955Test.java',src/'ThermalWait952.java',*sorted((base/'model943').glob('*.java')),base/'replay947/AutoOptions947.java',base/'replay947/Guide954Test.java',base/'replay947/Recovery949.java',base/'replay947/Matrix950Test.java',base/'replay947/Gate951Test.java',base/'replay947/ThermalWait952Test.java',*sorted((base/'replay953').glob('*.java'))],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.AutoOptions947'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.Recovery949'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.Matrix950Test'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.Gate951Test'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.ThermalWait952Test'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.RawInput953'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.Guide954Test'],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.Editor955Test'],check=True)
