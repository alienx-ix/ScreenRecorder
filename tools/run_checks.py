"""Run the policy checks and simulated writer tests with an installed JDK."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

root = Path(__file__).resolve().parent.parent
package = "com.hakunaalabs.screenrecorder.studio"
relative = Path(*package.split("."))
main = root / "app/src/main/java" / relative
test = root / "app/src/test/java" / relative
sources = [main / "Policy.java", main / "Writer.java", main / "ReplayLog.java", test / "PolicyTest.java"]
sources.append(root / "tools/verification-tests/HdMatrix.java")
sources.append(root / "tools/verification-tests/Smooth919.java")
sources.append(root / "tools/verification-tests/Smooth920.java")
sources.append(root / "tools/verification-tests/Smooth921.java")
sources.append(root / "tools/verification-tests/Detail931.java")
sources.append(root / "tools/verification-tests/Bridge932.java")
sources.append(root / "tools/verification-tests/Near933.java")
sources.append(root / "tools/verification-tests/Global934.java")
sources.append(root / "tools/verification-tests/Modes935.java")
sources.append(root / "tools/verification-tests/Max936.java")
sources.append(root / "tools/verification-tests/Native937.java")
sources.append(root / "tools/verification-tests/Backup938.java")
sources.append(root / "tools/verification-tests/Max939.java")
sources.append(root / "tools/verification-tests/Adaptive941.java")
sources.append(root / "tools/verification-tests/Recovery942.java")
sources.append(root / "tools/verification-tests/Floor943.java")
sources.append(root / "tools/verification-tests/Unified944.java")
sources.append(root / "tools/verification-tests/WarmMax945.java")
sources.extend(sorted((root / "tools/writer-tests").rglob("*.java")))
with TemporaryDirectory() as out:
    run(["javac", "-encoding", "UTF-8", "-d", out, *map(str, sources)], check=True)
    for name in ["PolicyTest", "Check", "TailTransaction264", "HdMatrix", "Smooth919", "Smooth920", "Smooth921", "Detail931", "Bridge932", "Near933", "Global934","Modes935","Max936","Native937","Backup938","Max939","Adaptive941","Recovery942","Floor943","Unified944","WarmMax945"]:
        run(["java", "-cp", out, package + "." + name], check=True)
