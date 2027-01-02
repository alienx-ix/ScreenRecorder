#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")"/.. && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
cd "$out"
javac -d . "$root/src/com/onemb/screenrecorder/Fragments.java" "$root/tools/Stress229.java"
java com.onemb.screenrecorder.Stress229
