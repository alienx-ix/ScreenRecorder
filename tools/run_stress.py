"""Run deterministic expanded regression checks against the production policy and writer."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
root = Path(__file__).resolve().parent.parent
main = root / "app/src/main/java/com/hakunaalabs/screenrecorder/studio"
sources = [main / "Policy.java", main / "Writer.java", main / "ReplayLog.java"]
sources.extend(sorted((root / "tools/writer-tests").rglob("*.java")))
sources.append(root / "tools/verification-tests/Stress.java")
with TemporaryDirectory() as out:
    run(["javac", "-encoding", "UTF-8", "-d", out, *map(str, sources)], check=True)
    run(["java", "-cp", out, "com.hakunaalabs.screenrecorder.studio.Stress"], check=True)
