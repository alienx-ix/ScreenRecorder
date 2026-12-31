#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
javac -d "$T" app/src/main/java/com/hakunaalabs/screenrecorder/studio/LateSave241.java tools/LateSave241Test.java
java -cp "$T" com.hakunaalabs.screenrecorder.studio.LateSave241Test
python3 tools/check_ui940.py
