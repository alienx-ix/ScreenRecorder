#!/usr/bin/env python3
"""Manual build for 1MB Screen Recorder.
Pipeline: aapt2 link -> javac -> d8 -> zipalign -P16 -> apksigner v2+v3.
Always a FULL clean of out/ first (Femilaa lesson: stale markers /
flat zips ship broken APKs). No Gradle, no libraries, Java only.
"""
import os
import shutil
import subprocess
import sys
import zipfile

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "out")
SDK = "/home/hatch/android-sdk"
BT = os.path.join(SDK, "build-tools", "35.0.0")
ANDROID_JAR = os.path.join(SDK, "platforms", "android-36", "android.jar")
JAVA_HOME = "/home/hatch/jdk-17"
JAVAC = os.path.join(JAVA_HOME, "bin", "javac")
KEYTOOL = os.path.join(JAVA_HOME, "bin", "keytool")
VERSION_CODE = "114"
VERSION_NAME = "0.2.110"
FINAL_APK = os.path.expanduser(
    "~/workspace/your_files/ScreenRecorder-v0.2.110.apk")


def run(cmd, **kw):
    print("+", " ".join(str(c) for c in cmd), flush=True)
    r = subprocess.run(cmd, **kw)
    if r.returncode != 0:
        sys.exit(f"FAILED ({r.returncode}): {' '.join(str(c) for c in cmd)}")
    return r


def main():
    # FULL clean every build: no stale flat/marker/linked APK can survive.
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    os.makedirs(os.path.join(OUT, "classes"))
    os.makedirs(os.path.join(OUT, "dex"))

    java_env = {**os.environ, "JAVA_HOME": JAVA_HOME,
                "PATH": os.path.join(JAVA_HOME, "bin") + ":"
                        + os.environ.get("PATH", "")}

    # aapt2 compile resources + link (ChatGPT res: theme/icon/strings)
    flat = os.path.join(OUT, "flat.zip")
    run([os.path.join(BT, "aapt2"), "compile", "--dir",
         os.path.join(BASE, "res"), "-o", flat])
    gen = os.path.join(OUT, "gen")
    os.makedirs(gen, exist_ok=True)
    linked = os.path.join(OUT, "app-linked.apk")
    run([os.path.join(BT, "aapt2"), "link",
         "-o", linked,
         "--manifest", os.path.join(BASE, "AndroidManifest.xml"),
         "--java", gen,
         "-I", ANDROID_JAR,
         "--min-sdk-version", "24",
         "--target-sdk-version", "36",
         "--version-code", VERSION_CODE,
         "--version-name", VERSION_NAME, flat])

    # javac
    sources = []
    for root, _dirs, files in os.walk(os.path.join(BASE, "src")):
        sources += [os.path.join(root, f) for f in files if f.endswith(".java")]
    for root, _dirs, files in os.walk(gen):
        sources += [os.path.join(root, f) for f in files if f.endswith(".java")]
    print("sources:", sources)
    run([JAVAC, "-encoding", "UTF-8", "-source", "11", "-target", "11",
         "-nowarn", "-d", os.path.join(OUT, "classes"),
         "-cp", ANDROID_JAR] + sources, env=java_env)

    # jar classes for d8
    classes_jar = os.path.join(OUT, "classes.jar")
    with zipfile.ZipFile(classes_jar, "w", zipfile.ZIP_DEFLATED) as z:
        classes_dir = os.path.join(OUT, "classes")
        for root, _dirs, files in os.walk(classes_dir):
            for fn in files:
                if fn.endswith(".class"):
                    full = os.path.join(root, fn)
                    z.write(full, os.path.relpath(full, classes_dir))

    # d8
    run([os.path.join(BT, "d8"),
         "--min-api", "24",
         "--lib", ANDROID_JAR,
         "--output", os.path.join(OUT, "dex"),
         classes_jar], env=java_env)

    # package dex into linked apk
    unsigned = os.path.join(OUT, "app-unsigned.apk")
    shutil.copyfile(linked, unsigned)
    dex_dir = os.path.join(OUT, "dex")
    dex_files = sorted(f for f in os.listdir(dex_dir) if f.endswith(".dex"))
    if not dex_files:
        sys.exit("FAILED: d8 produced no dex")
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED,
                         compresslevel=9) as z:
        for dex in dex_files:
            z.write(os.path.join(dex_dir, dex), dex,
                    compress_type=zipfile.ZIP_DEFLATED)

    # zipalign -P 16 (16 KB page alignment, Android 15)
    aligned = os.path.join(OUT, "app-aligned.apk")
    run([os.path.join(BT, "zipalign"), "-f", "-P", "16", "4",
         unsigned, aligned], env=java_env)
    run([os.path.join(BT, "zipalign"), "-c", "-P", "16", "4", aligned],
        env=java_env)

    # debug keystore (prototype only, its own key)
    keystore = os.path.join(BASE, "debug.keystore")
    if not os.path.exists(keystore):
        run([KEYTOOL, "-genkeypair", "-keystore", keystore,
             "-alias", "androiddebugkey", "-storepass", "android",
             "-keypass", "android", "-dname", "CN=Android Debug",
             "-validity", "10000", "-keyalg", "RSA", "-keysize", "2048"],
            env=java_env)

    signed = os.path.join(OUT, "app-debug.apk")
    run([os.path.join(BT, "apksigner"), "sign",
         "--ks", keystore, "--ks-pass", "pass:android",
         "--key-pass", "pass:android",
         "--v1-signing-enabled", "false",
         "--v2-signing-enabled", "true",
         "--v3-signing-enabled", "true",
         "--out", signed, aligned], env=java_env)
    run([os.path.join(BT, "apksigner"), "verify", "--verbose", signed],
        env=java_env)

    # badging check
    r = run([os.path.join(BT, "aapt2"), "dump", "badging", signed],
            capture_output=True, text=True, env=java_env)
    print(r.stdout)

    shutil.copyfile(signed, FINAL_APK)
    print("BUILT:", FINAL_APK, os.path.getsize(FINAL_APK), "bytes")


if __name__ == "__main__":
    main()
