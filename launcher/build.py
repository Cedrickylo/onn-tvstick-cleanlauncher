#!/usr/bin/env python3
"""
Build tvhome.apk without Gradle on Windows, macOS, and Linux.
Automatically locates your Android SDK (build-tools >= 34, platform >= 34) and JDK (javac/keytool).

Usage:
    python launcher/build.py
    python launcher/build.py --out releases/tvhome.apk
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))


def version_key(name):
    parts = []
    for tok in name.replace("android-", "").replace("-", ".").split("."):
        try:
            parts.append(int(tok))
        except ValueError:
            parts.append(0)
    return tuple(parts)


def find_android_sdk():
    candidates = [
        os.environ.get("ANDROID_HOME"),
        os.environ.get("ANDROID_SDK_ROOT"),
        os.path.expanduser(r"~\AppData\Local\Android\Sdk"),
        os.path.expanduser("~/Library/Android/sdk"),
        os.path.expanduser("~/Android/Sdk"),
        "/opt/homebrew/share/android-commandlinetools",
        "/usr/local/share/android-commandlinetools",
    ]
    for path in candidates:
        if path and os.path.isdir(path) and os.path.isdir(os.path.join(path, "build-tools")):
            return path
    sys.exit(
        "ERROR: Android SDK not found.\n"
        "Set ANDROID_HOME (or install Android SDK with build-tools >= 34 and platforms;android-34).\n"
        "Tip: You do NOT need the Android SDK to install the pre-built APK — just run 'python install.py'!"
    )


def find_build_tools(sdk):
    bt_root = os.path.join(sdk, "build-tools")
    versions = [d for d in os.listdir(bt_root) if os.path.isdir(os.path.join(bt_root, d))]
    if not versions:
        sys.exit(f"ERROR: No build-tools found under {bt_root}")
    versions.sort(key=version_key, reverse=True)
    # Prefer 35.x or 34.x if available, otherwise highest installed
    for pref in ("35.", "34."):
        for v in versions:
            if v.startswith(pref):
                return os.path.join(bt_root, v)
    return os.path.join(bt_root, versions[0])


def find_platform_jar(sdk):
    plat_root = os.path.join(sdk, "platforms")
    if not os.path.isdir(plat_root):
        sys.exit(f"ERROR: No platforms directory found under {sdk}")
    candidates = []
    for d in os.listdir(plat_root):
        jar = os.path.join(plat_root, d, "android.jar")
        if os.path.isfile(jar):
            candidates.append((version_key(d), d, jar))
    if not candidates:
        sys.exit(f"ERROR: No android.jar found under {plat_root}")
    # Prefer android-34, else highest >= 34
    for _, name, jar in candidates:
        if name == "android-34":
            return jar
    candidates.sort(key=lambda x: x[0], reverse=True)
    return candidates[0][2]


def find_java_tool(tool_name):
    exe = tool_name + (".exe" if os.name == "nt" else "")
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        p = os.path.join(java_home, "bin", exe)
        if os.path.isfile(p):
            return p
    found = shutil.which(tool_name)
    if found:
        return found
    if os.name == "nt":
        for pat in (r"C:\Program Files\Java\jdk*\bin", r"C:\Program Files\Eclipse Adoptium\jdk*\bin",
                    r"C:\Program Files\Microsoft\jdk*\bin"):
            for d in sorted(glob.glob(pat), reverse=True):
                p = os.path.join(d, exe)
                if os.path.isfile(p):
                    return p
    sys.exit(f"ERROR: '{tool_name}' not found. Install JDK 11+ (e.g., OpenJDK 17/21) or set JAVA_HOME.")


def run(cmd, cwd=HERE):
    print(">", " ".join(cmd) if isinstance(cmd, list) else cmd)
    return subprocess.run(
        cmd,
        cwd=cwd,
        shell=(isinstance(cmd, str) or (os.name == "nt" and cmd[0].lower().endswith(".bat"))),
        check=True,
    )


def main():
    ap = argparse.ArgumentParser(description="Build tvhome.apk without Gradle.")
    ap.add_argument("--out", default=None, help="Optional extra path to copy the signed APK (e.g. releases/tvhome.apk)")
    args = ap.parse_args()

    sdk = find_android_sdk()
    bt = find_build_tools(sdk)
    jar = find_platform_jar(sdk)
    javac = find_java_tool("javac")
    keytool = find_java_tool("keytool")

    aapt2 = os.path.join(bt, "aapt2.exe" if os.name == "nt" else "aapt2")
    d8 = os.path.join(bt, "d8.bat" if os.name == "nt" else "d8")
    zipalign = os.path.join(bt, "zipalign.exe" if os.name == "nt" else "zipalign")
    apksigner = os.path.join(bt, "apksigner.bat" if os.name == "nt" else "apksigner")

    build_dir = os.path.join(HERE, "build")
    if os.path.exists(build_dir):
        shutil.rmtree(build_dir)
    os.makedirs(os.path.join(build_dir, "gen"), exist_ok=True)
    os.makedirs(os.path.join(build_dir, "classes"), exist_ok=True)
    os.makedirs(os.path.join(build_dir, "dex"), exist_ok=True)

    print(f"Using SDK: {sdk}")
    print(f"Using build-tools: {os.path.basename(bt)} | platform: {os.path.basename(os.path.dirname(jar))}")

    print("1. Compiling resources...")
    run([aapt2, "compile", "--dir", "res", "-o", os.path.join(build_dir, "res.zip")])

    print("2. Linking resources...")
    run([
        aapt2, "link",
        "-o", os.path.join(build_dir, "base.apk"),
        "-I", jar,
        "--manifest", "AndroidManifest.xml",
        "--java", os.path.join(build_dir, "gen"),
        "-A", "assets",
        "--min-sdk-version", "30",
        "--target-sdk-version", "30",
        os.path.join(build_dir, "res.zip"),
    ])

    print("3. Compiling Java sources...")
    java_files = []
    for src_root in (os.path.join(HERE, "src"), os.path.join(build_dir, "gen")):
        for root, _, files in os.walk(src_root):
            for f in files:
                if f.endswith(".java"):
                    java_files.append(os.path.join(root, f))

    run([
        javac, "-nowarn", "-Xlint:-options", "--release", "11",
        "-classpath", jar,
        "-d", os.path.join(build_dir, "classes"),
    ] + java_files)

    print("4. Dexing classes...")
    class_files = []
    for root, _, files in os.walk(os.path.join(build_dir, "classes")):
        for f in files:
            if f.endswith(".class"):
                class_files.append(os.path.join(root, f))

    run([d8, "--min-api", "30", "--lib", jar, "--output", os.path.join(build_dir, "dex")] + class_files)

    print("5. Packaging APK...")
    unsigned_apk = os.path.join(build_dir, "unsigned.apk")
    shutil.copyfile(os.path.join(build_dir, "base.apk"), unsigned_apk)
    with zipfile.ZipFile(unsigned_apk, "a", compression=zipfile.ZIP_DEFLATED) as z:
        z.write(os.path.join(build_dir, "dex", "classes.dex"), "classes.dex")

    print("6. Zipaligning APK...")
    aligned_apk = os.path.join(build_dir, "aligned.apk")
    run([zipalign, "-f", "4", unsigned_apk, aligned_apk])

    print("7. Signing APK...")
    keystore = os.path.join(HERE, "debug.keystore")
    if not os.path.exists(keystore):
        run([
            keytool, "-genkeypair",
            "-keystore", keystore,
            "-storepass", "android",
            "-keypass", "android",
            "-alias", "tvhome",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "10000",
            "-dname", "CN=tvhome",
        ])

    out_apk = os.path.join(build_dir, "tvhome.apk")
    run([apksigner, "sign", "--ks", keystore, "--ks-pass", "pass:android", "--out", out_apk, aligned_apk])

    if args.out:
        dest = os.path.abspath(args.out)
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        shutil.copy2(out_apk, dest)
        print(f"Copied APK -> {dest}")

    print(f"SUCCESS: Built {out_apk} ({os.path.getsize(out_apk):,} bytes)")


if __name__ == "__main__":
    main()
