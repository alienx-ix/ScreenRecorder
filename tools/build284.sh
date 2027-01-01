#!/usr/bin/env bash
# Build original-package unsigned APK by default. No signing key is auto-generated.
# Isolated test: RECORDER_TEST_PACKAGE=com.hakunaalabs.screenrecorder.prototype.test285
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
PLATFORM="${ANDROID_PLATFORM_JAR:?Set ANDROID_PLATFORM_JAR to SDK 36 android.jar}"
TOOLS="${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS}"
OUT="${1:?Supply a fresh output directory}"
mkdir -p "$OUT"; OUT=$(cd "$OUT" && pwd)
mkdir -p "$OUT"/{classes,gen,dex}
version="${RECORDER_VERSION_NAME:-0.2.85}"; code="${RECORDER_VERSION_CODE:-89}"
manifest="$ROOT/AndroidManifest.xml"
if [ -n "${RECORDER_TEST_PACKAGE:-}" ]; then
  python3 - "$manifest" "$OUT/AndroidManifest.xml" "$RECORDER_TEST_PACKAGE" <<'PY'
from pathlib import Path
import sys
s=Path(sys.argv[1]).read_text().replace('package="com.hakunaalabs.screenrecorder.prototype"', 'package="'+sys.argv[3]+'"')
s=s.replace('android:name=".', 'android:name="com.hakunaalabs.screenrecorder.prototype.')
s=s.replace('android:label="1MB Recorder"', 'android:label="1MB Recorder 0.2.85 Test"')
Path(sys.argv[2]).write_text(s)
PY
  manifest="$OUT/AndroidManifest.xml"
fi
"$TOOLS/aapt2" compile --dir "$ROOT/res" -o "$OUT/flat.zip"
"$TOOLS/aapt2" link -o "$OUT/linked.apk" --manifest "$manifest" --custom-package com.hakunaalabs.screenrecorder.prototype --java "$OUT/gen" -I "$PLATFORM" --min-sdk-version 24 --target-sdk-version 36 --version-code "$code" --version-name "$version" "$OUT/flat.zip"
find "$ROOT/src" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 11 -target 11 -nowarn -cp "$PLATFORM" -d "$OUT/classes" @"$OUT/sources.txt"
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --min-api 24 --lib "$PLATFORM" --output "$OUT/dex" "$OUT/classes.jar"
python3 - "$OUT" <<'PY'
from pathlib import Path
import shutil,zipfile,sys
p=Path(sys.argv[1]);shutil.copyfile(p/'linked.apk',p/'unsigned.apk')
with zipfile.ZipFile(p/'unsigned.apk','a',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
 for d in sorted((p/'dex').glob('classes*.dex')):z.write(d,d.name)
PY
"$TOOLS/zipalign" -f -P 16 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$TOOLS/zipalign" -c -P 16 4 "$OUT/aligned.apk"
echo "$OUT/aligned.apk"
