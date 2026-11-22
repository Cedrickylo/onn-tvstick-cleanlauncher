#!/usr/bin/env python3
"""
One-command rollback script: restores stock Google TV launcher, re-enables any
disabled packages, clears Accessibility/Notification Listener hooks, and
optionally uninstalls Clean Launcher (TV Home).

Usage:
    python restore.py
    python restore.py --ip 192.168.1.50
    python restore.py --ip 192.168.1.50 --uninstall
"""
import argparse
import os
import subprocess
import sys

REPO_DIR = os.path.dirname(os.path.abspath(__file__))
TOOLS_DIR = os.path.join(REPO_DIR, "tools")
VENV_DIR = os.path.join(TOOLS_DIR, "venv")
REQ_FILE = os.path.join(TOOLS_DIR, "requirements.txt")
DEBLOAT_FILE = os.path.join(REPO_DIR, "examples", "onn-google-tv-xna", "debloat.txt")

LAUNCHER_PKG = "com.mihir.tvhome"
STOCK_LAUNCHER = "com.google.android.apps.tv.launcherx/.home.HomeActivity"
STOCK_PKG = "com.google.android.apps.tv.launcherx"


def venv_python_path():
    if os.name == "nt":
        return os.path.join(VENV_DIR, "Scripts", "python.exe")
    return os.path.join(VENV_DIR, "bin", "python")


def ensure_venv_and_reexec():
    if any(a in ("-h", "--help") for a in sys.argv[1:]):
        return
    try:
        import adb_shell  # noqa: F401
        return
    except ImportError:
        pass
    vpy = venv_python_path()
    if os.path.abspath(sys.executable).lower() == os.path.abspath(vpy).lower():
        subprocess.run([vpy, "-m", "pip", "install", "--quiet", "-r", REQ_FILE], check=True)
        return
    if not os.path.isfile(vpy):
        subprocess.run([sys.executable, "-m", "venv", VENV_DIR], check=True)
    check = subprocess.run([vpy, "-c", "import adb_shell"], capture_output=True)
    if check.returncode != 0:
        subprocess.run([vpy, "-m", "pip", "install", "--quiet", "-r", REQ_FILE], check=True)
    res = subprocess.run([vpy] + sys.argv)
    sys.exit(res.returncode)


def main():
    ensure_venv_and_reexec()

    ap = argparse.ArgumentParser(description="Restore stock Google TV launcher and undo all changes.")
    ap.add_argument("--ip", help="TV IP address (uses saved tools/.tv_host if omitted)")
    ap.add_argument("--port", type=int, default=5555, help="ADB TCP port (default: 5555)")
    ap.add_argument("--uninstall", action="store_true", help="Also uninstall com.mihir.tvhome completely")
    args = ap.parse_args()

    host = args.ip
    if not host:
        saved = os.path.join(TOOLS_DIR, ".tv_host")
        if os.path.isfile(saved):
            host = open(saved, "r", encoding="utf-8").read().strip()
    if not host:
        host = input("Enter your TV's IP address: ").strip()
    if not host:
        sys.exit("ERROR: No TV IP provided.")

    from adb_shell.adb_device import AdbDeviceTcp
    from adb_shell.auth.keygen import keygen
    from adb_shell.auth.sign_pythonrsa import PythonRSASigner

    key_dir = os.path.join(TOOLS_DIR, "adbkey")
    key_path = os.path.join(key_dir, "adbkey")
    os.makedirs(key_dir, exist_ok=True)
    if not os.path.isfile(key_path):
        keygen(key_path)
    signer = PythonRSASigner(open(key_path + ".pub").read(), open(key_path).read())

    print(f"Connecting to {host}:{args.port}...")
    dev = AdbDeviceTcp(host, args.port, default_transport_timeout_s=60.0)
    dev.connect(rsa_keys=[signer], auth_timeout_s=120.0)

    packages = ["com.google.android.feedback", "com.android.tv.feedbackconsent", "com.android.printspooler"]
    if os.path.isfile(DEBLOAT_FILE):
        with open(DEBLOAT_FILE, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if line and not line.startswith("#"):
                    pkg = line.split()[0]
                    if pkg not in packages:
                        packages.append(pkg)

    cmds = [f"pm enable {pkg}" for pkg in packages]
    cmds += [
        "pm enable com.google.android.tungsten.setupwraith",
        f"pm enable {STOCK_PKG}",
        f"cmd appops set {STOCK_PKG} RUN_ANY_IN_BACKGROUND default",
        f"cmd role remove-role-holder --user 0 android.app.role.HOME {LAUNCHER_PKG}",
        f"cmd role add-role-holder --user 0 android.app.role.HOME {STOCK_PKG}",
        f"cmd package set-home-activity --user 0 {STOCK_LAUNCHER}",
        "settings put secure enabled_accessibility_services null",
        "settings put secure accessibility_enabled 0",
        f"cmd notification disallow_listener {LAUNCHER_PKG}/{LAUNCHER_PKG}.MediaMonitorService",
        f"am force-stop {LAUNCHER_PKG}",
    ]
    if args.uninstall:
        cmds.append(f"pm uninstall {LAUNCHER_PKG}")
    cmds.append("input keyevent KEYCODE_HOME")

    for cmd in cmds:
        print(f"  $ {cmd}")
        res = dev.shell(cmd, read_timeout_s=30).strip()
        if res:
            print(f"    {res}")

    dev.close()
    print("\n[SUCCESS] Stock Google TV launcher has been fully restored!")


if __name__ == "__main__":
    main()
