import os,subprocess,tempfile
from pathlib import Path
base=Path(__file__).resolve().parent;root=base.parent
src=next((root/'app/src/main').rglob('Profiles.java')).parent
cp=os.environ['ANDROID_PLATFORM_JAR']
with tempfile.TemporaryDirectory() as tmp:
 s=(src/'Profiles.java').read_text(); i=s.index('Screen(Context c) {'); j=s.index('String key(Settings s)',i)
 f=Path(tmp)/'Profiles.java'
 f.write_text(s[:i]+'Screen(Context c){width=GlobalProfiles259.width;height=GlobalProfiles259.height;dpi=440;hz=GlobalProfiles259.active;maxHz=GlobalProfiles259.hz;panel=null;}\n        '+s[j:])
 subprocess.run(['javac','-cp',cp,'-d',tmp,f,*[src/x for x in ['Policy.java','CustomCheck947.java','CustomOptions949.java','CustomMatrix950.java','CustomGate951.java','CustomGuide954.java','CustomEditor955.java','CustomScan958.java','ThermalWait952.java']],*sorted((base/'model943').glob('*.java')),base/'replay947/AutoOptions947.java',base/'GlobalProfiles259.java',*sorted((base/'replay953').glob('*.java'))],check=True)
 subprocess.run(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.GlobalProfiles259'],check=True)
