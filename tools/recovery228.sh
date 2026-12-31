#!/bin/bash
set -eu
base="$(cd "$(dirname "$0")"/.. && pwd)"
src="$base/app/src/main/java/com/hakunaalabs/screenrecorder/prototype"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
javac -d . "$src/ReplayLog.java" "$src/Policy.java" "$base/tools/Replay228Test.java"
for type in h264 hevc;do
    enc=( -c:v libx264 )
    if [ "$type" = hevc ]; then enc=( -c:v libx265 -x265-params pools=none:frame-threads=1:log-level=error );fi
    ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=60 -frames:v 120 "${enc[@]}" -threads 2 -preset ultrafast -bf 0 -f "$type" input
    ffprobe -v error -f "$type" -show_entries packet=size -of csv=p=0 input > sizes
    rc=0
    java com.hakunaalabs.screenrecorder.prototype.Replay228Test crash || rc=$?
    test "$rc" = 19
    java com.hakunaalabs.screenrecorder.prototype.Replay228Test "$type"
    cmp input replayed
    ffmpeg -loglevel error -y -f "$type" -r 60 -i replayed -c copy output.mp4
    ffmpeg -loglevel error -xerror -i output.mp4 -f null -
    test "$(ffprobe -v error -show_entries stream=nb_frames -of csv=p=0 output.mp4)" = 120
    echo "PASS $type replay byte comparison and FFmpeg MP4 decode"
done
