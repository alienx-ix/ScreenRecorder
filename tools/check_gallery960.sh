#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" src/com/onemb/screenrecorder/ClipPage960.java tools/ClipPage960Test.java
java -cp "$out" com.onemb.screenrecorder.ClipPage960Test
