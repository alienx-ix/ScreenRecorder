"""Verify actual display-label helper and idle-only activity integration."""
from pathlib import Path
import subprocess,tempfile
root=Path(__file__).resolve().parent.parent
src=next(root.rglob("DisplayStatus948.java")).parent
with tempfile.TemporaryDirectory() as tmp:
    subprocess.run(["javac","-encoding","UTF-8","-d",tmp,src/"DisplayStatus948.java",root/"tools/replay948/DisplayStatusTest.java"],check=True)
    subprocess.run(["java","-cp",tmp,"com.hakunaalabs.screenrecorder.prototype.DisplayStatusTest"],check=True)
ui=(src/"MainActivity.java").read_text()
status=ui.split("void refreshDisplayStatus(){",1)[1].split("\n    }",1)[0]
assert "RecorderService.current!=null" in status and "!active" in status
assert "contentEquals" in status and "liveRefresh(screen)" in status
assert "settings.mode==MAX&&settings.nativeFirst&&snapshot.load()==3&&current.hz!=screen.hz" in ui
assert '"Active refresh rate"' in ui and '"Maximum refresh rate"' in ui
assert "Display Hz and recording FPS are different." in ui
assert "refresh();checkDevice();refreshDisplayStatus();" in ui
print("PASS 6 UI integration checks (no actual Android UI rendering)")
