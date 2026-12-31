#!/bin/bash
set -eu
base=$(cd "$(dirname "$0")";pwd)
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
cd "$out"
sed 's/f.finish(time+1000000L\/fps);/f.idle(2000);f.finish(10000000);/' "$base/Fragment229Test.java" > Fragment229Test.java
javac -d . "$(find "$base/../app/src/main" -name Fragments.java)" Fragment229Test.java
ffmpeg -v error -f lavfi -i anullsrc=r=48000:cl=stereo -t 1 -c:a aac -f adts audio.aac
for fmt in h264 hevc; do
 enc=libx264; if [ "$fmt" = hevc ]; then enc=libx265; fi
 ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=60 -frames:v 61 -threads 2 -c:v "$enc" -preset ultrafast -bf 0 -x265-params pools=none:log-level=error -f "$fmt" input
 ffprobe -v error -f "$fmt" -show_entries packet=size,flags -of csv=p=0 input > sizes
 for audio in 0 1; do
  java com.hakunaalabs.screenrecorder.studio.Fragment229Test "$fmt" 60 "$audio" 0
  cp test.mp4 cut.mp4
  java com.hakunaalabs.screenrecorder.studio.Fragment229Test repair
  cmp test.mp4 cut.mp4
  ffprobe -v error -select_streams v -count_frames -show_entries format=duration:stream=duration,nb_read_frames cut.mp4 >out
  grep -q '^nb_read_frames=61$' out
  test "$(grep -c '^duration=10.000000$' out)" -eq 2
  echo "PASS $fmt audio=$audio 10 seconds and 61 frames, exact bytes after two repairs"
 done
done
