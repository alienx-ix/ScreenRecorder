"""Run policy checks + simulated writer tests with JDK 17."""
import os
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
root = Path(__file__).resolve().parent.parent
package = "com.hakunaalabs.screenrecorder.prototype"
main = root / "src" / Path(*package.split("."))
sources = [main / "Policy.java", main / "Writer.java", root / "tools/PolicyTest.java"]
sources.extend(sorted((root / "tools/writer-tests").rglob("*.java")))
javac = os.path.expanduser("~/jdk-17/bin/javac"); java = os.path.expanduser("~/jdk-17/bin/java")
with TemporaryDirectory() as out:
    run([javac, "-encoding", "UTF-8", "-d", out, *map(str, sources)], check=True)
    for name in ["PolicyTest", "Check"]:
        run([java, "-cp", out, package + "." + name], check=True)
