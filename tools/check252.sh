#!/usr/bin/env bash
set -eu
root=$(cd "$(dirname "$0")";pwd)
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
d=$(dirname "$(find "$root/../app/src/main" -name Policy.java)")
javac -d "$out" "$d/Policy.java" "$root/Jitter252.java"
java -cp "$out" com.hakunaalabs.screenrecorder.studio.Jitter252
python3 "$root/hot252.py"
