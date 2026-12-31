#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")";pwd)
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
cd "$out";d=$(dirname "$(find "$root/../app/src/main" -name Writer.java)")
javac -d . "$d"/{Policy,Fragments}.java "$root"/Route234.java
java com.hakunaalabs.screenrecorder.prototype.Route234
