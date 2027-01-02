#!/usr/bin/env python3
"""Manual build for 1MB Screen Recorder (no Gradle, no libraries).

Pipeline: restore images -> aapt2 link -> javac -> d8 -> zipalign -P16
-> apksigner v2+v3. Always a FULL clean of out/ first (stale markers /
flat zips ship broken APKs).

Portable paths (v0.2.111): nothing is hardcoded to one machine.
  JAVA_HOME          JDK 17 home (else javac/keytool from PATH)
  ANDROID_HOME / ANDROID_SDK_ROOT   Android SDK (else common locations)
  ANDROID_BUILD_TOOLS / ANDROID_PLATFORM_JAR   exact overrides
  OUTPUT_APK         where the signed APK is copied (else out/)
Signing: set KEYSTORE_PATH (+ KEYSTORE_PASS, KEY_ALIAS, KEY_PASS) for a
release key. Without it, an existing local debug.keystore is used, or a
throwaway debug key is generated under out/ — prototype only, never Play.
Image resources live as text in res-images/*.b64 (GitHub-safe) and are
restored byte-for-byte into res/ before compiling, so a fresh clone of
the public source builds directly with the exact approved icon/logo.
"""
import base64
import glob
import os
import shutil
import subprocess
import sys
import zipfile

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "out")
VERSION_CODE = "121"
VERSION_NAME = "0.2.117"
FINAL_APK = os.environ.get(
    "OUTPUT_APK",
    os.path.join(OUT, f"ScreenRecorder-v{VERSION_NAME}.apk"))


def find_sdk():
    for env in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(env) and os.path.isdir(os.environ[env]):
            return os.environ[env]
    for cand in ("~/Android/Sdk", "~/Library/Android/sdk",
                 "~/android-sdk", "/opt/android-sdk",
                 "/usr/lib/android-sdk"):
        path = os.path.expanduser(cand)
        if os.path.isdir(path):
            return path
    return None


def find_build_tools(sdk):
    if os.environ.get("ANDROID_BUILD_TOOLS"):
        return os.environ["ANDROID_BUILD_TOOLS"]
    if sdk:
        versions = sorted(glob.glob(os.path.join(sdk, "build-tools", "*")))
        if versions:
            return versions[-1]
    aapt2 = shutil.which("aapt2")
    return os.path.dirname(aapt2) if aapt2 else None


def find_android_jar(sdk):
    if os.environ.get("ANDROID_PLATFORM_JAR"):
        return os.environ["ANDROID_PLATFORM_JAR"]
    if sdk:
        for platform in ("android-36", "android-35", "android-34"):
            jar = os.path.join(sdk, "platforms", platform, "android.jar")
            if os.path.isfile(jar):
                return jar
        jars = sorted(glob.glob(os.path.join(
            sdk, "platforms", "android-*", "android.jar")))
        if jars:
            return jars[-1]
    return None


def java_tool(name):
    home = os.environ.get("JAVA_HOME")
    if home:
        tool = os.path.join(home, "bin", name)
        if os.path.isfile(tool):
            return tool
    return shutil.which(name)


SDK = find_sdk()
BT = find_build_tools(SDK)
ANDROID_JAR = find_android_jar(SDK)
JAVAC = java_tool("javac")
KEYTOOL = java_tool("keytool")


def run(cmd, **kw):
    safe = ["<redacted>" if str(c).startswith("pass:") else str(c) for c in cmd]
    print("+", " ".join(safe), flush=True)
    r = subprocess.run(cmd, **kw)
    if r.returncode != 0:
        sys.exit(f"FAILED ({r.returncode}): {' '.join(safe)}")
    return r


def restore_images():
    """Decode res-images/*.b64 back to their exact res/ paths."""
    src = os.path.join(BASE, "res-images")
    if not os.path.isdir(src):
        return
    for name in sorted(os.listdir(src)):
        if not name.endswith(".b64"):
            continue
        rel = name[:-4].replace("__", "/")
        dest = os.path.join(BASE, "res", rel)
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        with open(os.path.join(src, name), "rb") as f:
            data = base64.b64decode(f.read())
        if not os.path.isfile(dest) or open(dest, "rb").read() != data:
            with open(dest, "wb") as f:
                f.write(data)
            print("restored image:", rel, len(data), "bytes")


def signing():
    """(keystore, store_pass, alias, key_pass). Release key from env;
    otherwise local debug key (existing file kept so updates install)."""
    ks = os.environ.get("KEYSTORE_PATH")
    if ks:
        return (os.path.expanduser(ks),
                os.environ.get("KEYSTORE_PASS", ""),
                os.environ.get("KEY_ALIAS", ""),
                os.environ.get("KEY_PASS",
                               os.environ.get("KEYSTORE_PASS", "")))
    local = os.path.join(BASE, "debug.keystore")
    if os.path.isfile(local):
        print("signing: local debug.keystore (prototype only)")
        return local, "android", "androiddebugkey", "android"
    sys.exit("Original signing key unavailable. Set KEYSTORE_PATH or use RECORDER_UNSIGNED=1.")


def main():
    missing = [n for n, v in (("build-tools (aapt2/d8/zipalign/apksigner)", BT),
                              ("android.jar", ANDROID_JAR),
                              ("javac (JDK 17)", JAVAC),
                              ("keytool (JDK 17)", KEYTOOL)) if not v]
    if missing:
        sys.exit("FAILED: not found: " + ", ".join(missing) +
                 ". Set JAVA_HOME and ANDROID_HOME (or ANDROID_BUILD_TOOLS"
                 " / ANDROID_PLATFORM_JAR) and retry.")

    restore_images()

    # FULL clean every build: no stale flat/marker/linked APK can survive.
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    os.makedirs(os.path.join(OUT, "classes"))
    os.makedirs(os.path.join(OUT, "dex"))

    java_env = dict(os.environ)
    if os.environ.get("JAVA_HOME"):
        java_env["PATH"] = (os.path.join(os.environ["JAVA_HOME"], "bin")
                            + ":" + java_env.get("PATH", ""))

    # aapt2 compile resources + link
    flat = os.path.join(OUT, "flat.zip")
    run([os.path.join(BT, "aapt2"), "compile", "--dir",
         os.path.join(BASE, "res"), "-o", flat])
    gen = os.path.join(OUT, "gen")
    os.makedirs(gen, exist_ok=True)
    linked = os.path.join(OUT, "app-linked.apk")
    manifest = os.path.join(BASE, "AndroidManifest.xml")
    portable = os.environ.get("RECORDER_TEST_PACKAGE")
    if portable:
        from pathlib import Path
        text = Path(manifest).read_text()
        text = text.replace('package="com.onemb.screenrecorder"', 'package="' + portable + '"')
        text = text.replace('android:name=".', 'android:name="com.onemb.screenrecorder.')
        text = text.replace('android:label="1MB Recorder"', 'android:label="1MB Playback Test"')
        manifest = os.path.join(OUT, "AndroidManifest.xml")
        Path(manifest).write_text(text)
    run([os.path.join(BT, "aapt2"), "link",
         "-o", linked,
         "--manifest", manifest, "--custom-package", "com.onemb.screenrecorder",
         "--java", gen,
         "-I", ANDROID_JAR,
         "--min-sdk-version", "24",
         "--target-sdk-version", "36",
         "--version-code", VERSION_CODE,
         "--version-name", VERSION_NAME, flat])

    # javac
    sources = []
    for root, _dirs, files in os.walk(os.path.join(BASE, "src")):
        sources += [os.path.join(root, f) for f in files
                    if f.endswith(".java")]
    for root, _dirs, files in os.walk(gen):
        sources += [os.path.join(root, f) for f in files
                    if f.endswith(".java")]
    print("sources:", len(sources))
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
    dex_files = sorted(f for f in os.listdir(dex_dir)
                       if f.endswith(".dex"))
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

    if os.environ.get("RECORDER_UNSIGNED") == "1":
        os.makedirs(os.path.dirname(os.path.abspath(FINAL_APK)), exist_ok=True)
        shutil.copyfile(aligned, FINAL_APK)
        print("BUILT UNSIGNED:", FINAL_APK, os.path.getsize(FINAL_APK), "bytes")
        return
    keystore, store_pass, alias, key_pass = signing()
    signed = os.path.join(OUT, "app-signed.apk")
    sign_cmd = [os.path.join(BT, "apksigner"), "sign",
                "--ks", keystore, "--ks-pass", "pass:" + store_pass,
                "--key-pass", "pass:" + key_pass,
                "--v1-signing-enabled", "false",
                "--v2-signing-enabled", "true",
                "--v3-signing-enabled", "true",
                "--out", signed, aligned]
    if alias:
        sign_cmd[4:4] = ["--ks-key-alias", alias]
    run(sign_cmd, env=java_env)
    run([os.path.join(BT, "apksigner"), "verify", "--verbose", signed],
        env=java_env)

    # badging check
    r = run([os.path.join(BT, "aapt2"), "dump", "badging", signed],
            capture_output=True, text=True, env=java_env)
    print(r.stdout)

    os.makedirs(os.path.dirname(os.path.abspath(FINAL_APK)), exist_ok=True)
    shutil.copyfile(signed, FINAL_APK)
    print("BUILT:", FINAL_APK, os.path.getsize(FINAL_APK), "bytes")


if __name__ == "__main__":
    main()
