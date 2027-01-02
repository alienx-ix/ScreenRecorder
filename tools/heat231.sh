#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" src/com/onemb/screenrecorder/Policy.java tools/Heat231.java
java -cp "$out" com.onemb.screenrecorder.Heat231
