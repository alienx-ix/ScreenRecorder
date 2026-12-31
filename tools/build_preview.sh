#!/usr/bin/env bash
# Dependency-free, unsigned preview using installed Android SDK 36 + Java JDK.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
PLATFORM="${ANDROID_PLATFORM_JAR:-$SDK/platforms/android-36/android.jar}"
TOOLS="${ANDROID_BUILD_TOOLS:-$SDK/build-tools/36.0.0}"
OUT="${1:-$ROOT/app/build/manual-preview}"
mkdir -p "$OUT"; OUT=$(cd "$OUT" && pwd)
mkdir -p "$OUT"/{classes,generated,dex}
SRC="$ROOT/app/src/main"
# Same package, target and resources as Gradle preview; no signing secret here.
python3 - "$SRC/AndroidManifest.xml" "$OUT/AndroidManifest.xml" "${RECORDER_PREVIEW_PACKAGE:-com.hakunaalabs.screenrecorder.prototype.thermaltest}" <<'PY'
import sys
from pathlib import Path
s=Path(sys.argv[1]).read_text()
s=s.replace('<manifest ', '<manifest package="'+sys.argv[3]+'" ',1)
s=s.replace('${recorderLabel}', '1MB Recorder 0.2.33 Test')
# Gradle manifest merger qualifies relative class names against namespace.
s=s.replace('android:name=".DeviceBenchmark"', 'android:name="com.hakunaalabs.screenrecorder.prototype.DeviceBenchmark"')
s=s.replace('android:name=".RecorderApp"', 'android:name="com.hakunaalabs.screenrecorder.prototype.RecorderApp"')
s=s.replace('android:name=".MainActivity"', 'android:name="com.hakunaalabs.screenrecorder.prototype.MainActivity"')
s=s.replace('android:name=".RecorderService"', 'android:name="com.hakunaalabs.screenrecorder.prototype.RecorderService"')
Path(sys.argv[2]).write_text(s)
PY
"$TOOLS/aapt2" compile --dir "$SRC/res" -o "$OUT/resources.zip"
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest "$OUT/AndroidManifest.xml" \
    --custom-package com.hakunaalabs.screenrecorder.prototype --java "$OUT/generated" \
    --min-sdk-version 24 --target-sdk-version 36 --version-code 37 --version-name 0.2.33 \
    -o "$OUT/resources.apk" "$OUT/resources.zip"
find "$SRC/java" "$OUT/generated" -name '*.java' > "$OUT/sources.txt"
# Use Android's boot classes plus the Java 8 compile-time lambda bootstrap.
# No Java runtime or bootstrap classes are packaged in the APK.
python3 - "$JAVA_HOME/lib/ct.sym" "$OUT/lambda.jar" <<'BOOT'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as src,zipfile.ZipFile(sys.argv[2],"w") as dst:
    for name in src.namelist():
        if "8" in name.split("/")[0] and name.endswith("/java/lang/invoke/LambdaMetafactory.sig"):
            dst.writestr("java/lang/invoke/LambdaMetafactory.class",src.read(name))
BOOT
javac -source 8 -target 8 -bootclasspath "$OUT/lambda.jar:$PLATFORM" -encoding UTF-8 -cp "$PLATFORM" -d "$OUT/classes" @"$OUT/sources.txt"
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --release --min-api 24 --lib "$PLATFORM" --output "$OUT/dex" "$OUT/classes.jar"
python3 - "$OUT" <<'PY'
import sys,zipfile,shutil
from pathlib import Path
p=Path(sys.argv[1])
shutil.copyfile(p/'resources.apk',p/'unaligned.apk')
with zipfile.ZipFile(p/'unaligned.apk','a',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    for d in sorted((p/'dex').glob('classes*.dex')): z.write(d,d.name)
PY
"$TOOLS/zipalign" -f 4 "$OUT/unaligned.apk" "$OUT/app-preview-unsigned.apk"
echo "$OUT/app-preview-unsigned.apk"
