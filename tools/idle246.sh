#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")";pwd)
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
cd "$out";d=$(dirname "$(find "$root/../app/src/main" -name Writer.java)")
ffmpeg -v error -y -f lavfi -i testsrc2=size=320x180:rate=1 -frames:v 1 -c:v libx264 -bf 0 -threads 1 -f h264 single.h264
javac -d . "$d"/{Fragments,Policy}.java "$root/Idle246.java"
java com.hakunaalabs.screenrecorder.studio.Idle246
for f in "long.mp4" "long crash.mp4" "crash.mp4"; do
 ffprobe -v error -show_entries stream=duration,nb_read_frames -count_frames -of csv=p=0 "$f"
done
