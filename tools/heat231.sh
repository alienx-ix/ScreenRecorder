#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/com/hakunaalabs/screenrecorder/studio/Policy.java tools/Heat231.java
java -cp "$out" com.hakunaalabs.screenrecorder.studio.Heat231
