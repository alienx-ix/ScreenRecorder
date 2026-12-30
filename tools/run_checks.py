"""Run policy + verification + writer tests with JDK 17 (v0.2.26, ChatGPT v0.9.60 base)."""
import os
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
root = Path(__file__).resolve().parent.parent
package = "com.hakunaalabs.screenrecorder.prototype"
main = root / "src" / Path(*package.split("."))
names = ["PolicyTest","Check","HdMatrix","Smooth919","Smooth920","Smooth921","Detail931","Bridge932","Near933","Global934","Modes935","Max936","Native937","Backup938","Max939","Adaptive941","Recovery942","Floor943","Unified944","WarmMax945","ClipPage960Test"]
sources = [main/"Policy.java", main/"Writer.java", main/"ClipPage960.java", root/"tools/PolicyTest.java", root/"tools/ClipPage960Test.java"]
sources += [root/f"tools/verification-tests/{n}.java" for n in names[2:-1]]
sources.extend(sorted((root/"tools/writer-tests").rglob("*.java")))
javac = os.path.expanduser("~/jdk-17/bin/javac"); java = os.path.expanduser("~/jdk-17/bin/java")
with TemporaryDirectory() as out:
    run([javac,"-encoding","UTF-8","-d",out,*map(str,sources)],check=True)
    for name in names:
        run([java,"-cp",out,package+"."+name],check=True)
