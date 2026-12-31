"""Production source with a simulated Android encoder registry/prefs only."""
import os,subprocess,tempfile
from pathlib import Path
base=Path(__file__).resolve().parent; root=base.parent
src=next((root/'app/src/main').rglob('Profiles.java')).parent
cp=os.environ.get('ANDROID_PLATFORM_JAR',os.environ.get('ANDROID_HOME','')+'/platforms/android-36/android.jar')
with tempfile.TemporaryDirectory() as tmp:
 s=(src/'Profiles.java').read_text(); i=s.index('Screen(Context c) {'); j=s.index('String key(Settings s)',i)
 f=Path(tmp)/'Profiles.java'; f.write_text(s[:i]+'Screen(Context c){width=1080;height=2400;dpi=440;hz=120;maxHz=120;panel=null;}\n        '+s[j:])
 subprocess.run(['javac','-cp',cp,'-d',tmp,f,*[src/x for x in ['Policy.java','CustomCheck947.java','CustomOptions949.java','CustomMatrix950.java','CustomGate951.java','CustomGuide954.java','CustomEditor955.java','CustomScan958.java','ThermalWait952.java']],*sorted((base/'model943').glob('*.java')),base/'replay947/AutoOptions947.java',base/'Diagnostics253.java',base/'Checks254.java',base/'Runtime254.java',base/'History253.java',base/'Profiles255.java',base/'FormatKeys256.java',base/'MaxPlan256.java',base/'MaxPlan260.java',base/'MaxPlan261.java',*sorted((base/'replay953').glob('*.java'))],check=True)
 for cls in ['Diagnostics253','Checks254','History253','Runtime254','Profiles255','FormatKeys256','MaxPlan256','MaxPlan260','MaxPlan261']:
  subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.'+cls],check=True)
