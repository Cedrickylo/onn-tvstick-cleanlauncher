#!/usr/bin/env python3
"""
One-command installer for Clean Launcher (TV Home) on onn. Google TV Sticks
and compatible Android TV / Google TV devices (Windows, macOS & Linux).

No Android Studio, Gradle, JDK, or adb binary required — just Python 3!
Automatically bootstraps a local Python venv with pure-Python Wi-Fi ADB (`adb-shell`),
discovers your TV on Wi-Fi (or accepts --ip), installs TV Home safely without
bootloop risk, enables Home/Settings/Profile/Live TV remote remapping and the
Material You media player + Quick Settings overlay.

Usage:
    python install.py
    python install.py --ip 192.168.1.50
    python install.py --ip 192.168.1.50 --reboot-verify
    python install.py --ip 192.168.1.50 --skip-debloat
    python install.py --ip 192.168.1.50 --sideload-dir ./my-apks
    python install.py --ip 192.168.1.50 --build
"""
import argparse
import concurrent.futures
import glob
import hashlib
import os
import re
import socket
import subprocess
import sys
import time

REPO_DIR = os.path.dirname(os.path.abspath(__file__))
TOOLS_DIR = os.path.join(REPO_DIR, "tools")
VENV_DIR = os.path.join(TOOLS_DIR, "venv")
REQ_FILE = os.path.join(TOOLS_DIR, "requirements.txt")
RELEASES_DIR = os.path.join(REPO_DIR, "releases")
DEBLOAT_FILE = os.path.join(REPO_DIR, "examples", "onn-google-tv-xna", "debloat.txt")

LAUNCHER_PKG = "com.mihir.tvhome"
HOME_COMPONENT = "com.mihir.tvhome/.MainActivity"
A11Y_SERVICE = "com.mihir.tvhome/com.mihir.tvhome.KeyInterceptorService"
NOTIF_LISTENER = "com.mihir.tvhome/com.mihir.tvhome.MediaMonitorService"

REQUIRED_PERMISSIONS = [
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.WRITE_SECURE_SETTINGS",
    "android.permission.BLUETOOTH_CONNECT",
    "android.permission.BLUETOOTH_SCAN",
    "android.permission.KILL_BACKGROUND_PROCESSES",
    "android.permission.READ_MEDIA_IMAGES",
]

SAFE_DEFAULT_DEBLOAT = [
    "com.google.android.feedback",
    "com.android.tv.feedbackconsent",
    "com.android.printspooler",
]

# Bootloop safety blocklist — NEVER disabled on Android 14 Google TV!
NEVER_DISABLE_PACKAGES = {
    "com.google.android.apps.tv.launcherx",
    "com.google.android.tungsten.setupwraith",
    "com.onn.updatenotification",
    "com.gretzky.hwinfo",
    "com.google.android.gms",
    "com.google.android.gsf",
    "com.android.vending",
    "com.google.android.apps.tv.dreamx",
    "com.droidlogic.android.tv.connecteddevices",
    "com.onn.bluetoothconnect",
    "com.android.bluetooth",
    "com.gretzky.GlobalKey",
}


def venv_python_path():
    if os.name == "nt":
        return os.path.join(VENV_DIR, "Scripts", "python.exe")
    return os.path.join(VENV_DIR, "bin", "python")


def ensure_venv_and_reexec():
    """Creates tools/venv and installs adb-shell automatically if not already available."""
    if any(a in ("-h", "--help") for a in sys.argv[1:]):
        return
    try:
        import adb_shell  # noqa: F401
        return
    except ImportError:
        pass

    vpy = venv_python_path()
    # Avoid infinite re-exec loop if already inside venv
    if os.path.abspath(sys.executable).lower() == os.path.abspath(vpy).lower():
        print("Installing Python ADB dependencies (adb-shell, rsa, cryptography)...")
        subprocess.run([vpy, "-m", "pip", "install", "--quiet", "-r", REQ_FILE], check=True)
        return

    if not os.path.isfile(vpy):
        print(f"Creating local Python environment in {VENV_DIR} (first run only)...")
        subprocess.run([sys.executable, "-m", "venv", VENV_DIR], check=True)

    # Check if adb_shell is installed in venv
    check = subprocess.run([vpy, "-c", "import adb_shell"], capture_output=True)
    if check.returncode != 0:
        print("Installing Python ADB dependencies (adb-shell, rsa, cryptography)...")
        subprocess.run([vpy, "-m", "pip", "install", "--quiet", "--upgrade", "pip"], check=False)
        subprocess.run([vpy, "-m", "pip", "install", "--quiet", "-r", REQ_FILE], check=True)

    # Re-run inside venv with the exact same CLI arguments (subprocess.run preserves TTY/stdin/stdout on Windows!)
    res = subprocess.run([vpy] + sys.argv)
    sys.exit(res.returncode)


def file_md5(path):
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def sh(dev, cmd, timeout=90):
    return dev.shell(cmd, read_timeout_s=timeout, transport_timeout_s=timeout).strip()


def get_local_subnet_prefix():
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        parts = ip.split(".")
        if len(parts) == 4:
            return ".".join(parts[:3])
    except Exception:
        pass
    return None


def scan_adb_devices(port=5555):
    prefix = get_local_subnet_prefix()
    if not prefix:
        return []
    print(f"Scanning {prefix}.1-254 on port {port} for Android TVs with USB/Network Debugging enabled...")

    def probe(host):
        s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        s.settimeout(0.35)
        try:
            if s.connect_ex((host, port)) == 0:
                return host
        except Exception:
            pass
        finally:
            s.close()
        return None

    hosts = [f"{prefix}.{i}" for i in range(1, 255)]
    found = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=64) as ex:
        for res in ex.map(probe, hosts):
            if res:
                found.append(res)
    found.sort(key=lambda ip: int(ip.split(".")[-1]))
    return found


def resolve_target_ip(cli_ip, port):
    if cli_ip:
        return cli_ip.strip()

    saved_file = os.path.join(TOOLS_DIR, ".tv_host")
    found = scan_adb_devices(port)
    if found:
        print("\nFound device(s) with ADB port 5555 open:")
        for idx, ip in enumerate(found, 1):
            print(f"  [{idx}] {ip}")
        if len(found) == 1:
            ans = input(f"\nUse {found[0]}? [Y/n] (or type another IP): ").strip()
            if ans == "" or ans.lower() in ("y", "yes"):
                return found[0]
            if ans.count(".") == 3:
                return ans
        else:
            ans = input("\nSelect device number or type IP address: ").strip()
            if ans.isdigit() and 1 <= int(ans) <= len(found):
                return found[int(ans) - 1]
            if ans.count(".") == 3:
                return ans

    default_hint = ""
    if os.path.isfile(saved_file):
        prev = open(saved_file, "r", encoding="utf-8").read().strip()
        if prev:
            default_hint = f" [{prev}]"

    ip = input(f"\nEnter your TV's IP address (Settings -> Network & Internet){default_hint}: ").strip()
    if not ip and default_hint:
        return open(saved_file, "r", encoding="utf-8").read().strip()
    if not ip:
        sys.exit("ERROR: No TV IP provided.")
    return ip


def find_default_apk():
    built = os.path.join(REPO_DIR, "launcher", "build", "tvhome.apk")
    candidates = sorted(
        glob.glob(os.path.join(RELEASES_DIR, "tvhome*.apk")),
        key=lambda p: [int(x) for x in re.findall(r"\d+", os.path.basename(p))],
        reverse=True,
    )
    if candidates:
        return candidates[0]
    if os.path.isfile(built):
        return built
    sys.exit(
        "ERROR: Pre-built tvhome APK not found in releases/ or launcher/build/.\n"
        "Run with --build (requires Android SDK + JDK) or pass --apk <path>."
    )


def load_debloat_packages():
    if not os.path.isfile(DEBLOAT_FILE):
        return list(SAFE_DEFAULT_DEBLOAT)
    pkgs = []
    with open(DEBLOAT_FILE, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#"):
                pkgs.append(line.split()[0])
    return pkgs or list(SAFE_DEFAULT_DEBLOAT)


def push_and_install(dev, local_apk, grant_all=False, label="APK"):
    if not os.path.isfile(local_apk):
        sys.exit(f"ERROR: APK file not found: {local_apk}")

    actual_md5 = file_md5(local_apk)
    size = os.path.getsize(local_apk)
    remote = "/data/local/tmp/_tvhome_install.apk"

    print(f"  Pushing {label} ({size:,} bytes)...")
    sh(dev, f"rm -f {remote}")
    dev.push(local_apk, remote, transport_timeout_s=180.0, read_timeout_s=180.0)
    remote_md5 = sh(dev, f"md5sum {remote}", timeout=60).split()[0]
    if remote_md5 != actual_md5:
        sh(dev, f"rm -f {remote}")
        sys.exit(f"ERROR: MD5 mismatch after upload ({remote_md5} != {actual_md5}). Try again.")

    flags = "-r -g" if grant_all else "-r"
    res = sh(dev, f"pm install {flags} {remote}", timeout=180)
    sh(dev, f"rm -f {remote}")
    print(f"  Install result ({label}): {res}")
    if "Success" not in res:
        sys.exit(f"ERROR: Failed to install {label}: {res}")


def connect_adb(host, port):
    from adb_shell.adb_device import AdbDeviceTcp
    from adb_shell.auth.keygen import keygen
    from adb_shell.auth.sign_pythonrsa import PythonRSASigner

    key_dir = os.path.join(TOOLS_DIR, "adbkey")
    key_path = os.path.join(key_dir, "adbkey")
    os.makedirs(key_dir, exist_ok=True)
    if not os.path.isfile(key_path):
        keygen(key_path)
    signer = PythonRSASigner(open(key_path + ".pub").read(), open(key_path).read())

    print(f"\nConnecting to {host}:{port} over Wi-Fi ADB...")
    print("  -> Look at your TV! If an 'Allow USB debugging?' dialog appears,")
    print("     check 'Always allow from this computer' and press OK.")
    dev = AdbDeviceTcp(host, port, default_transport_timeout_s=120.0)
    try:
        dev.connect(rsa_keys=[signer], auth_timeout_s=120.0)
    except Exception as e:
        sys.exit(
            f"\nERROR: Could not connect to {host}:{port}: {e}\n"
            "Make sure:\n"
            "  1. TV and computer are on the same Wi-Fi network.\n"
            "  2. Settings -> System -> About -> click Build 7 times -> Developer options -> USB debugging is ON.\n"
            "  3. You clicked 'Allow' on the TV prompt."
        )
    return dev


def main():
    ensure_venv_and_reexec()

    ap = argparse.ArgumentParser(
        description="Install & configure Clean Launcher (TV Home) safely on onn. Google TV sticks."
    )
    ap.add_argument("--ip", help="TV IP address (auto-scans Wi-Fi if omitted)")
    ap.add_argument("--port", type=int, default=5555, help="ADB TCP port (default: 5555)")
    ap.add_argument("--apk", help="Path to custom tvhome.apk (defaults to releases/tvhome-*.apk)")
    ap.add_argument("--build", action="store_true", help="Build tvhome.apk from launcher/ source before installing")
    ap.add_argument("--sideload-dir", help="Optional folder of extra .apk files to sideload alongside TV Home")
    ap.add_argument("--skip-debloat", action="store_true", help="Skip disabling the 3 safe telemetry/print packages")
    ap.add_argument("--reboot-verify", action="store_true", help="Reboot TV after install and verify clean startup")
    ap.add_argument("--dry-run", action="store_true", help="Probe device and print planned actions without changing anything")
    ap.add_argument("-y", "--yes", action="store_true", help="Skip confirmation prompts")
    args = ap.parse_args()

    print("============================================================")
    print("  onn. TV Stick Clean Launcher (TV Home) — Safe Installer")
    print("============================================================")

    if args.build:
        print("\n=== BUILDING LAUNCHER FROM SOURCE ===")
        subprocess.run([sys.executable, os.path.join(REPO_DIR, "launcher", "build.py")], check=True)
        apk_path = os.path.join(REPO_DIR, "launcher", "build", "tvhome.apk")
    else:
        apk_path = os.path.abspath(args.apk) if args.apk else find_default_apk()

    host = resolve_target_ip(args.ip, args.port)
    # Remember host locally (gitignored) for restore.py convenience
    try:
        with open(os.path.join(TOOLS_DIR, ".tv_host"), "w", encoding="utf-8") as f:
            f.write(host + "\n")
    except Exception:
        pass

    dev = connect_adb(host, args.port)

    model = sh(dev, "getprop ro.product.model")
    brand = sh(dev, "getprop ro.product.brand")
    device = sh(dev, "getprop ro.product.device")
    rel = sh(dev, "getprop ro.build.version.release")
    sdk = sh(dev, "getprop ro.build.version.sdk")
    abi = sh(dev, "getprop ro.product.cpu.abi")
    build_id = sh(dev, "getprop ro.build.display.id")

    print("\n=== 1. TARGET DEVICE DETECTED ===")
    print(f"  Brand / Model : {brand} / {model}")
    print(f"  Device / ABI  : {device} ({abi})")
    print(f"  Android / API : Android {rel} (SDK {sdk})")
    print(f"  Build ID      : {build_id}")
    print(f"  Launcher APK  : {os.path.relpath(apk_path, REPO_DIR)}")

    try:
        sdk_int = int(sdk)
    except ValueError:
        sdk_int = 0
    if sdk_int < 30:
        dev.close()
        sys.exit(f"ERROR: TV Home requires Android 11 (API 30) or newer; device reports API {sdk}.")

    is_onn = "onn" in (brand + " " + model).lower()
    if not is_onn and not args.yes and not args.dry_run:
        ans = input("\nThis device is not an onn. TV stick (still compatible with Android TV 11+). Continue? [Y/n]: ").strip()
        if ans.lower() in ("n", "no"):
            dev.close()
            print("Cancelled.")
            return

    debloat_pkgs = [] if args.skip_debloat else load_debloat_packages()
    extra_apks = []
    if args.sideload_dir:
        sdir = os.path.abspath(args.sideload_dir)
        if not os.path.isdir(sdir):
            dev.close()
            sys.exit(f"ERROR: --sideload-dir not found: {sdir}")
        extra_apks = sorted(glob.glob(os.path.join(sdir, "*.apk")))

    if args.dry_run:
        print("\n[DRY-RUN] Planned actions (nothing modified):")
        print(f"  1. Install {os.path.basename(apk_path)} with runtime permissions")
        print(f"  2. Set default HOME role -> {LAUNCHER_PKG} (leaving stock launcherx intact for boot safety)")
        print(f"  3. Grant ACCESS_RESTRICTED_SETTINGS + enable KeyInterceptorService & MediaMonitorService")
        if debloat_pkgs:
            print(f"  4. Safely disable (user 0, reversible): {', '.join(debloat_pkgs)}")
        if extra_apks:
            print(f"  5. Sideload {len(extra_apks)} extra APK(s) from {args.sideload_dir}")
        dev.close()
        return

    # Optional sideloads first so Favorites Bar picks them up on first launch
    if extra_apks:
        print(f"\n=== 2. SIDELOADING {len(extra_apks)} EXTRA APK(S) ===")
        for ap_file in extra_apks:
            push_and_install(dev, ap_file, grant_all=False, label=os.path.basename(ap_file))

    print("\n=== 3. INSTALLING CLEAN LAUNCHER (TV HOME) ===")
    push_and_install(dev, apk_path, grant_all=True, label=os.path.basename(apk_path))

    print("\n=== 4. CONFIGURING PERMISSIONS, HOME ROLE & SERVICES ===")
    for perm in REQUIRED_PERMISSIONS:
        sh(dev, f"pm grant {LAUNCHER_PKG} {perm}")
    sh(dev, f"cmd appops set {LAUNCHER_PKG} ACCESS_RESTRICTED_SETTINGS allow")
    sh(dev, "settings put global wifi_scan_always_enabled 1")

    # Set default HOME role cleanly WITHOUT disabling launcherx or setupwraith (bootloop-safe!)
    sh(dev, f"cmd package set-home-activity {HOME_COMPONENT}")
    sh(dev, f"cmd role add-role-holder android.app.role.HOME {LAUNCHER_PKG}")
    # Keep TV Home exempt from Doze/App Standby & throttle stock launcherx background execution
    sh(dev, f"dumpsys deviceidle whitelist +{LAUNCHER_PKG}")
    sh(dev, "cmd appops set com.google.android.apps.tv.launcherx RUN_IN_BACKGROUND ignore")

    # Enable Accessibility (remote key remapping + stock home redirection) and Notification Listener (media + TV alerts)
    # CRITICAL: Never run 'am force-stop com.mihir.tvhome' after enabling Accessibility!
    sh(dev, f"settings put secure enabled_accessibility_services {A11Y_SERVICE}")
    sh(dev, "settings put secure accessibility_enabled 1")
    sh(dev, f"cmd notification allow_listener {NOTIF_LISTENER}")

    if debloat_pkgs:
        print("\n=== 5. APPLYING BOOTLOOP-SAFE DEBLOAT (REVERSIBLE) ===")
        for pkg in debloat_pkgs:
            if pkg in NEVER_DISABLE_PACKAGES:
                print(f"  [SAFETY SKIP] {pkg} is boot-critical")
                continue
            pkg_path = sh(dev, f"pm path {pkg}")
            if "/apex/" in pkg_path:
                print(f"  [SAFETY SKIP] {pkg} is an /apex/ Mainline module (never disable on Android 14!)")
                continue
            if pkg_path:
                res = sh(dev, f"pm disable-user --user 0 {pkg}")
                print(f"  {pkg}: {res}")
            else:
                print(f"  [SKIP] {pkg} not installed on this device")
    else:
        print("\n=== 5. SKIPPING DEBLOAT (--skip-debloat) ===")

    print("\n=== 6. LAUNCHING & VERIFYING ===")
    time.sleep(1.5)
    sh(dev, f"am start -n {HOME_COMPONENT}")
    time.sleep(2.0)

    ver = sh(dev, f"dumpsys package {LAUNCHER_PKG} | grep -E 'versionCode|versionName' | head -n 2")
    role = sh(dev, "cmd role get-role-holders android.app.role.HOME")
    a11y = sh(dev, "settings get secure enabled_accessibility_services")
    crashes = sh(dev, "logcat -d -s AndroidRuntime:E | grep -A 5 'com.mihir.tvhome' | head -n 15")

    print(f"  Installed     : {ver.replace(chr(10), ' ')}")
    print(f"  HOME role     : {role}")
    print(f"  Accessibility : {a11y}")
    print(f"  Crashes       : {'NONE' if not crashes else crashes}")

    if args.reboot_verify:
        print("\n=== 7. COLD REBOOT VERIFICATION ===")
        t0 = time.time()
        try:
            dev.shell("reboot")
        except Exception:
            pass
        try:
            dev.close()
        except Exception:
            pass

        time.sleep(15)
        dev2 = None
        while time.time() - t0 < 150:
            try:
                cand = connect_adb(host, args.port)
                if sh(cand, "getprop sys.boot_completed", timeout=15) == "1":
                    print(f"  Rebooted cleanly in {time.time() - t0:.1f}s!")
                    dev2 = cand
                    break
                cand.close()
            except Exception:
                pass
            time.sleep(4)

        if dev2 is None:
            sys.exit("WARNING: TV did not reconnect within 150s after reboot (check TV screen/Wi-Fi).")

        time.sleep(8)
        print("  Post-reboot HOME role     :", sh(dev2, "cmd role get-role-holders android.app.role.HOME"))
        print("  Post-reboot Accessibility :", sh(dev2, "settings get secure enabled_accessibility_services"))
        dev2.close()
    else:
        dev.close()

    print("\n============================================================")
    print("  ALL DONE! Your onn. TV Stick is now running Clean Launcher.")
    print("  Tips:")
    print("   - Press Settings (gear) or Hold Home -> Quick Settings + Media Player")
    print("   - Hold OK on any app tile -> Move / Add / Remove Favorites")
    print("   - Open Quick Settings -> Home Settings -> Customize remote buttons")
    print("   - To revert back to stock Google TV anytime: python restore.py")
    print("============================================================")


if __name__ == "__main__":
    main()
