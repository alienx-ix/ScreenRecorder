#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")"/.. && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
cd "$out"
javac -d . "$root/app/src/main/java/com/hakunaalabs/screenrecorder/prototype/Fragments.java" "$root/tools/Stress229.java"
java com.hakunaalabs.screenrecorder.prototype.Stress229
