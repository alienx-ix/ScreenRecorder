from pathlib import Path
import tempfile, subprocess, re
root=Path(__file__).resolve().parents[1]
src=next((root/'app/src/main').rglob('MainActivity.java'));s=src.read_text()
def method(name):
    a=s.index(name+'(')
    # match the declaration, not first call
    pat=re.compile(r'^    (?:static )?(?:int|String|void) '+name+r'\(',re.M)
    hit=pat.search(s);assert hit,name
    i=hit.start();brace=s.index('{',i);depth=0
    for j in range(brace,len(s)):
        if s[j]=='{':depth+=1
        elif s[j]=='}':
            depth-=1
            if not depth:return s[i:j+1]
tap=method('tap')
assert 'customFallbackSheet259' not in tap,'record tap must never ask for fallback choice'
assert 'if(customFallback259()==1){beginCompatible256();return;}' in tap
assert tap.index('if(heat>=5)')<tap.index('beginCompatible256()'),'preserve emergency safety'
assert tap.index('if(heat>=3||Policy.emergencyGate.pending())')<tap.index('beginCompatible256()'),'preserve severe/critical confirmation'
assert s.count('option(content,"Encoder fallback"')==1,'no stray duplicate options'
assert 'customFallbackSheet259' in method('settingsSheet')
assert 'io.execute(()->ui.post(()->{' in method('beginCompatible256'),'background probe release barrier'
assert 'createScreenCaptureIntent()' in method('ask'),'Android consent remains mandatory'
helper=method('customFallback259')+'\n'+method('customStatus260')
code='''public class AutoFallback260 {
 int value=-999;
 AutoFallback260 prefs(AutoFallback260 ignored){return this;}
 int getInt(String k,int def){if(!k.equals("customFallback259"))throw new AssertionError(k);return value==-999?def:value;}
 int n; void ck(boolean yes){n++;if(!yes)throw new AssertionError("assertion "+n);}
 '''+helper+'''
 void run(){
 ck(customFallback259()==1);
 for(int p:new int[]{-99,-1,1,2,99}){value=p;ck(customFallback259()==1);}
 value=0;ck(customFallback259()==0);
 for(String text:new String[]{"Setup checked","Not confirmed","Unavailable","Recorded well"})
  for(boolean hot:new boolean[]{false,true})for(boolean emergency:new boolean[]{false,true})
  for(boolean failed:new boolean[]{false,true})for(boolean auto:new boolean[]{false,true}){
   String status=customStatus260(text,hot,emergency,failed,auto);
   if(hot)ck(status.equals(emergency?"Too hot":"Phone hot"));
   else if(failed)ck(status.equals(auto?"Automatic fallback":"Review settings"));
   else if(text.equals("Unavailable"))ck(status.equals(auto?"Automatic fallback":"Review settings"));
   else ck(status.equals(text));
  }
 System.out.println("PASS "+n+" compiled preference migration and status-label assertions");
 }
 public static void main(String[]a){new AutoFallback260().run();}
}'''
with tempfile.TemporaryDirectory() as tmp:
 f=Path(tmp)/'AutoFallback260.java';f.write_text(code)
 subprocess.run(['javac','-d',tmp,f],check=True)
 subprocess.run(['java','-cp',tmp,'AutoFallback260'],check=True)
print('PASS record-entry, Settings, Android consent and thermal safety source guards')
