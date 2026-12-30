"""Source-level Custom gate and navigation checks; physical UI not simulated."""
from pathlib import Path
import re
src=Path(__file__).resolve().parents[1]/"app/src/main/java/com/hakunaalabs/screenrecorder/studio"
ui=(src/"MainActivity.java").read_text()
def method(name):
    return ui.split(('LinearLayout ' if name=='chooseTestedAlternative' else 'void ')+name+"(",1)[1].split("\n    }",1)[0]
def entries(name):
    return re.findall(r'option[(]content,"([^"]*)"',method(name))
assert entries("settingsSheet")==["Max priority","Advanced","Diagnostics","About"]
tab=ui.split('tabs[i]=tab;click(tab,v->{',1)[1].split('});',1)[0]
assert "selectCustom()" in tab and "sheet(" not in method("selectCustom")
assert "settings.restoreCustom(this)" in method("selectCustom")
assert 'addField(0);addField(1);addField(2);' in ui
assert 'Check & save' not in ui and 'VideoEditor' not in ui
assert 'settings=next;changed()' in method("applyCustom")
assert 'CustomEditor955.alternative' in method("recover") and '()->applyCustom(offer,d)' in method("recover")
assert "bitrateSheet" not in ui and "FIELD_BITS" not in ui and "addField(3)" not in ui
assert 'FIELDS={"Resolution","Frame rate","Encoder"}' in ui
assert 'verifyCustom(new Settings(settings))' in method('tap')
v=method("verifyCustom")
assert v.index("CustomCheck947.complete")<v.index("CustomGate951.mayRecord")<v.index("ask()")
assert "test.cancelled||!dlg.isShowing()" in v and "panel!=dlg" in v
assert "CustomMatrix950.key(latest,candidate)" in v and "ReadyPlan.load(this)==2" in v
assert "customProbe.cancelled=true" in method("onPause")
assert "customTooHot()" in method("refresh")
assert 'key.startsWith("customMatrix950.")' in method('resetSheet')
assert 'this::resetSheet' in method('diagnosticsSheet')
assert 'v->countdownSheet()' in ui and 'v->soundSheet()' in ui
assert '0.9.60 / 160' in (src/'RecorderService.java').read_text()
print("PASS source checks for inline controls and recovery, heat, cancellation, scope and capture gate")
assert 'ui.postDelayed(pendingScan,450)' in method('scheduleSetup')
assert 'scan(d,queue,owner,labels,progress)' in method('chooseField')
assert 'ticket!=scanGeneration' in method('scan')
assert 'RecorderService.current!=null' in method('scan')
assert 'cancelScan()' in method('onPause') and 'cancelScan()' in method('tap')
assert 'paintSetup(setupState)' in method('refresh')
print("PASS Custom live checks, scan cancellation, and setup status source checks")
assert 'CustomScan958.queue' in method('scheduleSetup')
assert 'r.setEnabled(available)' in method('renderOption')
assert 'CustomScan958.delay' in method('scan') and 'CustomScan958.delay' in method('verifyCustom')
assert 'CustomScan958.cached' in method('tap')
print("PASS automatic checks, bounded retry and disabled option wiring")
