"""Byte-compare production planner output against prior source. Host models only."""
import os,subprocess,tempfile,sys
from pathlib import Path
base=Path(__file__).resolve().parent; new=base.parent; old=Path(sys.argv[1]).resolve()
cp=os.environ['ANDROID_PLATFORM_JAR']
def snapshot(root):
 src=next((root/'app/src/main').rglob('Profiles.java')).parent; b=root/'tools'
 with tempfile.TemporaryDirectory() as tmp:
  s=(src/'Profiles.java').read_text(); i=s.index('Screen(Context c) {'); j=s.index('String key(Settings s)',i)
  f=Path(tmp)/'Profiles.java'
  f.write_text(s[:i]+'Screen(Context c){width=GlobalProfiles259.width;height=GlobalProfiles259.height;dpi=440;hz=GlobalProfiles259.active;maxHz=GlobalProfiles259.hz;panel=null;}\n        '+s[j:])
  subprocess.run(['javac','-cp',cp,'-d',tmp,f,*[src/x for x in ['Policy.java','CustomCheck947.java','CustomOptions949.java','CustomMatrix950.java','CustomGate951.java','CustomGuide954.java','CustomEditor955.java','CustomScan958.java','ThermalWait952.java']],*sorted((b/'model943').glob('*.java')),b/'replay947/AutoOptions947.java',b/'GlobalProfiles259.java',base/'PlanSnapshot260.java',*sorted((b/'replay953').glob('*.java'))],check=True)
  return subprocess.check_output(['java','-cp',tmp+':'+cp,'com.hakunaalabs.screenrecorder.studio.PlanSnapshot260'])
a=snapshot(old); b=snapshot(new)
assert a==b, 'Unrelated mode planner outputs differ: '+str(next(((x,y) for x,y in zip(a.decode().splitlines(),b.decode().splitlines()) if x!=y),None))
print('PASS '+a.decode().splitlines()[-1].split()[-1]+' identical Auto, Quality, Balanced Max and Custom planner outputs (including seed, load, codec and route cases)')
