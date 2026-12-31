#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/com/hakunaalabs/screenrecorder/prototype/ClipPage960.java tools/ClipPage960Test.java
java -cp "$out" com.hakunaalabs.screenrecorder.prototype.ClipPage960Test
