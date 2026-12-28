"""Run the policy checks and simulated writer tests with an installed JDK."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

root = Path(__file__).resolve().parent.parent
package = "com.hakunaalabs.screenrecorder.prototype"
relative = Path(*package.split("."))
main = root / "app/src/main/java" / relative
test = root / "app/src/test/java" / relative
sources = [main / "Policy.java", main / "Writer.java", test / "PolicyTest.java"]
sources.extend(sorted((root / "tools/writer-tests").rglob("*.java")))
with TemporaryDirectory() as out:
    run(["javac", "-encoding", "UTF-8", "-d", out, *map(str, sources)], check=True)
    for name in ["PolicyTest", "Check"]:
        run(["java", "-cp", out, package + "." + name], check=True)
