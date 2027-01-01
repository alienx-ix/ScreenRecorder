"""Source-level Custom gate and navigation checks; physical UI not simulated."""
from pathlib import Path
import re
src=Path(__file__).resolve().parents[1]/"app/src/main/java/com/hakunaalabs/screenrecorder/studio"
ui=(src/"MainActivity.java").read_text()
def method(name):
    if name=="scheduleSetup":return ui.split("void scheduleSetup(boolean cooled)",1)[1].split("\n    }",1)[0]
    return ui.split(('LinearLayout ' if name=='chooseTestedAlternative' else 'void ')+name+"(",1)[1].split("\n    }",1)[0]
def entries(name):
    return re.findall(r'option[(]content,"([^"]*)"',method(name))
assert entries("settingsSheet")==["Max priority","Encoder fallback","Advanced","Diagnostics","About"]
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
assert "CustomMatrix950.key(latest,candidate)" in v and "nowHeat>=5" in v and "nowHeat>=3" in v and "heatPrompt(false)" in v
assert "customProbe.cancelled=true" in method("onPause")
assert "customTooHot()" in method("refresh")
assert 'key.startsWith("customMatrix950.")' in method('resetSheet')
assert 'this::resetSheet' in method('diagnosticsSheet')
assert 'v->countdownSheet()' in ui and 'v->soundSheet()' in ui
assert '0.2.73 / 77' in (src/'RecorderService.java').read_text()
print("PASS source checks for inline controls and recovery, heat, cancellation, scope and capture gate")
assert 'ui.postDelayed(pendingScan,450)' in method('scheduleSetup')
assert 'scan(d,queue,owner,labels,progress,retry)' in method('chooseField')
assert 'ticket!=scanGeneration' in method('scan')
assert 'RecorderService.current!=null' in method('scan')
assert 'cancelScan()' in method('onPause') and 'cancelScan()' in method('tap')
assert 'paintSetup(setupState)' in method('refresh')
print("PASS Custom live checks, scan cancellation, and setup status source checks")
assert 'CustomScan958.homeQueue' in method('scheduleSetup')
assert 'r.setEnabled(available)' in method('renderOption')
assert 'CustomScan958.delay' in method('scan') and 'CustomScan958.delay' in method('verifyCustom')
assert 'CustomScan958.cached' in method('tap')
print("PASS automatic checks, bounded retry and disabled option wiring")
service=(src/"RecorderService.java").read_text()
assert "heatPrompt(false)" in method("tap") and "heatPrompt(true)" in method("launch")
assert "lightOnce=false" in method("launch") and "startHeat()>=3" in method("beginTune")
assert "watchHeat();checkStartHeat();" in service and "if(n!=countdown){checkStartHeat();" in service
assert "observeVirtualRefresh();checkStartHeat();" in service and "thermalTrip||Policy.stop232(status,criticalOnce)" in service
assert "Profiles.lightCopy232" in service and "attemptCount>=2" in service
print("PASS thermal source guards")
assert method("advancedSheet").index("recoveryControl(content)")<method("advancedSheet").index("if(settings.mode")
assert "putBoolean(MovieSink.PREF,on)" in method("recoveryControl")
assert "if(!canChangeRecovery())" in method("recoveryControl")
assert "RecorderService.current==null&&!requesting&&waiting==0" in ui
assert "Crash Recovery off" in service and "Crash Recovery on" in service
print("PASS Advanced toggle placement, preference, capture lock and report wiring")
assert "monitor.check()" in method("reviewHeat") and "ui.removeCallbacks(monitor)" in method("reviewHeat")
assert "go.setEnabled(ready)" in method("reviewHeat") and "permission[0]=null" in method("reviewHeat")
assert "lightOnce&&live<0" in service and "lightOnce&&(live<0||listener==null)" not in service
assert "lightOnce&&listener==null?500" in service and "heatDetails()" in service
assert "lightVariant231" in service and "(!s.lightOnce||s.running)" in ui
print("PASS live thermal sheet, retry, session approval, polling and startup report source checks")
assert 'criticalOnce=monitor.previous==4' in method('reviewHeat') and 'ready&&!changedOffer' in ui
assert 'heat==4&&!criticalOnce' in method('launch') and 'criticalOnce=false' in method('launch')
assert 'criticalOnce=lightOnce&&intent.getBooleanExtra("critical232",false)' in service
assert 'if(running)requestStop(heatStopReason())' in service and 'Policy.stop232(thermal,criticalOnce)' in service
assert 'criticalOnce?250' in service and 'thermalGuard944.stop' not in service
print('PASS explicit critical confirmation, consent recheck, callback stop and fallback polling wiring')
assert 'owner==null&&id.equals(selected)&&CustomOptions949.confirmed(result)' in method('scan')
assert 'remaining=owner==null?24:48' in method('scan')
assert 'new CustomCheck947.Budget(8000,load==2?0:30)' in method('verifyCustom')
assert 'writer.mux.movie!=null&&writer.mux.movie.negativeVideoOffsets>0' in (src/'RecorderService.java').read_text()
print("PASS selected-first scan budget, exact record recheck and report-only timing notice")

assert "RecorderService.savingLate()" in method("tap") and "RecorderService.savingLate()" in method("launch")
assert "RecorderService.savingLate()" in method("refresh")
print("PASS late-save UI and launch guards")

assert "PresetPreview249.summary" in method("preparePreset")
assert "CustomScan958.continuePicker" in method("scan")
assert "CustomMatrix950.read(app,d,base)" in method("scan")
assert "Continue checking" in method("chooseField") and "retry.setVisibility" in method("scan")
assert "heatBlocked||customTooHot()" in method("scan")
assert "result==CustomCheck947.UNCHECKED&&!attempted" in method("scan")
assert "if(cleanEnd&&!lightOnce&&settings.mode!=Profiles.CUSTOM" in service
print("PASS estimated vs saved target, same-sheet continuation, exact status and heat guards")

assert "CustomScan958.samePicker" in method("scheduleSetup")
assert method("scheduleSetup").index("CustomScan958.samePicker")<method("scheduleSetup").index("cancelScan()")
print("PASS first-open picker ownership guard")

finish=service.split("void finish(String result)",1)[1].split("private void notifyIssue",1)[0]
assert finish.index("if(watch){protectLateForeground();watchLateSave(late);return;}")<finish.index("stopForeground(STOP_FOREGROUND_REMOVE)")
assert "if(lateForeground)return START_NOT_STICKY" in service
assert "FOREGROUND_SERVICE_TYPE_SHORT_SERVICE" in service and "Build.VERSION.SDK_INT>=34" in service
assert "FOREGROUND_GRACE_MS" in service and "onTimeout(int startId)" in service and "onTimeout(int startId,int fgsType)" in service
late=service.split("private void endLateForeground",1)[1].split("void finish",1)[0]
assert "lateSave.release" not in late and "captureInProgress" not in late and "stopSelf()" in late
assert "Fragments.nearHoldLimit(activeUs(),writer.lastVideo)" in service
assert "Policy.STATIC_LIMIT_STOP" in service
print("PASS isolated protected-finalization, timeout, ownership and extreme-static safety integration checks")

assert "Policy.cadenceStability252(stability,motion)" in service
assert "Policy.ambiguousLongGap252(motion,pacing)" in service
assert "Profiles.deferDetailTrial252" in service
assert "hotAuto||!autoEvidence&&!heavy?choice.liveFactor" in service
assert "if(!hotAuto&&settings.mode==Profiles.AUTO" in service
assert "if(!hotAuto&&settings.autoOptimize&&factor<.85" in service
print("PASS cadence score shared with promotion, hot evidence preservation and isolated gap guard")
