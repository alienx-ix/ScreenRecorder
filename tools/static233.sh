#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")";pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
sed 's/f.finish(time+1000000L\/fps);/f.idle(2000);f.finish(10000000);/' "$root/Fragment229Test.java" > Fragment229Test.java
javac -d . "$(find "$root/../app/src/main" -name Fragments.java)" Fragment229Test.java
touch audio.aac
for fmt in h264 hevc;do
 if [ "$fmt" = h264 ];then enc=libx264;else enc=libx265;fi
 ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=480x1066:rate=30 -frames:v 31 -threads 2 -c:v "$enc" -preset ultrafast -bf 0 -x265-params pools=none:log-level=error -f "$fmt" input
 ffprobe -v error -f "$fmt" -show_entries packet=size,flags -of csv=p=0 input > sizes
 java com.hakunaalabs.screenrecorder.prototype.Fragment229Test "$fmt" 30 0 0
 echo "Testing $fmt"; ffprobe -v error -count_frames -show_entries format=duration:stream=duration,nb_read_frames test.mp4 > measured; cat measured; grep -q "^nb_read_frames=31$" measured; test "$(grep -c "^duration=10.000000$" measured)" -eq 2
done
