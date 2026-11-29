# onn. TV Stick Clean Launcher (`TV Home`)

A fast, ad-free, Apple TV & Material You-inspired replacement launcher and Quick Settings control center tailored for the **onn. Full HD Streaming Device (Android 14 / Google TV)** — and compatible with onn. 4K / 4K Pro and other Android TV 11+ / Google TV devices.

Install everything over Wi-Fi in **one command** on **Windows, macOS, or Linux** — no Android Studio, no Gradle, no JDK, and no `adb` binary required. 100% reversible and designed with strict **Android 14 bootloop safety guards**.

![Clean Home Screen with Favorites Dock and Nature Wallpaper](docs/images/home_screen.jpg)

<p align="center">
  <a href="docs/GALLERY.md">
    <img src="https://img.shields.io/badge/%F0%9F%93%B8_Open_App_Gallery-View_All_20_Feature_Screenshots-2563EB?style=for-the-badge" alt="Open App Gallery — View All 20 Feature Screenshots" />
  </a>
</p>

---

## Showcase

| Quick Settings + Floating Material You Player | Embedded Compact Player Inside Quick Settings |
|---|---|
| ![Quick Settings and Media Player](docs/images/quick_settings.jpg) | ![Embedded Compact Media Player](docs/images/music_embedded_qs.jpg) |

| Static Wallpaper Live 16:9 Home Preview | BitChord TV in Google TV Ambient Mode |
|---|---|
| ![Static Wallpaper Live Preview](docs/images/wallpaper_static_preview.jpg) | ![BitChord TV in Ambient Mode](docs/images/ambient_mode_bitchord.jpg) |

| Bluetooth Panel (Device Icons & Remote Setup) | Home Settings Slide-Over Drawer |
|---|---|
| ![Bluetooth Panel](docs/images/bluetooth_panel.jpg) | ![Home Settings Drawer](docs/images/home_settings.jpg) |

| Dual-Pane 9-Button Remote Customizer | All Apps Grid (Boost RAM, Google TV Home & Archived Badge) |
|---|---|
| ![Remote Button Customizer](docs/images/remote_actions.jpg) | ![All Apps Grid](docs/images/all_apps_grid.jpg) |

<p align="center">
  <a href="docs/GALLERY.md">
    <img src="https://img.shields.io/badge/%F0%9F%96%BC%EF%B8%8F_Browse_Full_App_Gallery-All_20_Launcher_%26_Feature_Screenshots-0F766E?style=for-the-badge" alt="Browse Full App Gallery — All 20 Launcher and Feature Screenshots" />
  </a>
</p>

---

## Features

### Minimal, Fast Home Screen
- **Zero ads & zero recommendations** — clean clock, greeting, date, transparent **Now Playing** media widget (album art with soft drop shadow, track title, artist, source app icon & name) tucked cleanly below Date & Time with unclipped text & art shadows, top-right status pills (Wi-Fi, Screensaver, Settings), and a 5-slot **Favorites Bar** dock.
- **Flexible Wallpapers & Solid Colors (with Live Home Preview)** — choose between **Nature Carousel** (12 curated 1080p nature wallpapers crossfading every 10 minutes), **Static Nature Wallpaper** (pick any single photo), **Custom Local Photo / Folder** (`/sdcard/Pictures/TVHome`, disabled automatically when empty with Solid Color fallback, or system file picker), or **Solid Color** (8 dark & OLED shades using zero wallpaper bitmap RAM). Static Wallpaper and Solid Color pickers show a live left-side 16:9 Home screen preview with your real Favorites dock, clock, and pills as you browse.
- **Inline Favorites Bar Editor, Hold-OK App Menu, Archived Indicator, Boost RAM & Google TV Home** — archived Play Store apps display a bottom-right cloud-download badge on their tile and `(Archived)` label in the Hold-OK menu. Hold `OK` on any app card to **Move / Add to Favorites**, **Open**, jump to **View in Play Store** (or **More Info** in Android TV App Settings for sideloaded apps), or **Uninstall** directly. Built-in **Boost RAM** tile in All Apps frees background memory while keeping active/paused music players alive, and a **Google TV Home** banner tile opens the stock Google TV Home screen (`launcherx`) with session protection so you can browse freely until pressing `HOME` returns cleanly to TV Home (both toggleable in Home Settings).
- **Unified dual-ring focus highlight** — deep obsidian inner border with a crisp white outer border on every app card (Favorites and All Apps), ensuring high contrast across both dark and bright banners with zero double-highlight artifacts.
- **Hardened Launcher & Custom Quick Settings Guard** — `KeyInterceptorService` actively intercepts unintended `launcherx` Home returns and stock Google TV Quick Settings popups (`DashboardHandler`) while honoring explicit **Google TV Home** and **Google TV Panel** launches, alongside Doze battery-optimization whitelisting and `RUN_IN_BACKGROUND ignore` on stock `launcherx`, remaining 100% bootloop-safe.
- **Built-in Auto Screensaver & Ambient Mode Media Bridge** — configurable Home idle timeout (`Off`, `1`, `2`, `5`, `10`, `15` minutes) with instant wake on any remote button and `D-Pad Down` quick access to Screensaver settings. **Ambient Mode Media Bridge** (toggleable in Home Settings) natively bridges **BitChord TV** (`com.music.bitchord.tv`) and other non-allowlisted music apps into Google TV Ambient Mode (`dreamx`) with app badge, track title, artist, artwork, and animated equalizer.

### Quick Settings Control Center & Material You Media Player
- **Compact floating Control Center** (`Wi-Fi`, `Bluetooth`, `Sleep Timer`, `Screensaver`, `Audio Output`, `Home Settings`) plus quick header shortcuts for **Google TV Quick Settings** (optionally hideable in Home Settings) and **All Settings** with clean borderless highlight labels.
- **Live Material You Media Player (Standard & Compact Modes)** — shows real-time album art (blurred full-bleed backdrop OR tile-matched solid card with left-side album thumbnail), song/video title, artist, app badge, audio output pill (optionally hidden in Compact Mode), previous/play-pause/next transport buttons (with reliable 3-tier `MediaController` / Media3 dispatch), and an animated squiggly progress bar (with timestamps below the bar in Standard mode, inline on left/right in Compact mode, or progress bar & timestamps hidden), plus **Hide When Nothing Playing** via the gated **Home Settings → Customize Music Player** submenu with function-matched icons and visual layout position diagrams. Placeable **Left of Quick Panel (Default)**, **Top of Quick Settings** (between Date & Time and Wi-Fi/Bluetooth), or **Between Tiles & Notifications** — moving the player inside Quick Settings automatically enables Compact Mode, hides App & Output chips, switches to the tile-matched solid card without progress bar/time, and enables **Hide When Nothing Playing**, while returning to **Left of Quick Panel** automatically restores full-size Standard mode with chips, album art backdrop, and progress bar/time.
- **Embedded TV Notifications & Unified Scrolling** — displays TV-relevant system, Play Store, and remote firmware alerts inside Quick Settings while filtering out Google Account sign-in noise; can be toggled ON/OFF in Home Settings, and when the Music Player is placed inside Quick Settings with Notifications enabled, the entire Quick Settings card scrolls smoothly as one container.
- **Auto-scaled to system font size & Smooth Adaptive Scroll** — cleanly adapts across Small, Default, Large, and Largest (`1.3×`) Android TV display/font scales with automatic horizontal marquee on focused truncated titles, plus smooth vertical menu scrolling that auto-switches to instant jump on fast D-Pad repeats (or toggle **Disable Page Transitions** in Home Settings).

### Native Floating Sub-Panels
- **Wi-Fi Panel:** Live status toggle, inline **Wi-Fi Details** inside the floating card (Forget, Signal strength, 2.4/5 GHz frequency, link speed, IP, MAC — no centered popup), top-3 available networks cap with **`Show all` / `See fewer`**, **`Quick Connect`** launching Google TV's native Easy Connect QR code screen, and native Google TV Wi-Fi connection screen when connecting to new networks.
- **Bluetooth Panel:** Device-specific hardware icons (**D-Pad** for remotes/gamepads, **Headphones** for speakers/earbuds, **Keyboard & Mouse** for HID input devices, Bluetooth icon only for unknown devices), matching right-side **`DETAILS`** pill, **`Set up remote buttons`** launching Google TV's official IR/CEC setup, live BLE GATT battery % and firmware version readout, **Remote software (`Up to date` / `Update available`)** status, and automatic hiding of **`Disconnect`** on remotes so you never accidentally disconnect your remote.
- **Sleep Timer:** Material Radio Buttons with `Off`, `15m`, `30m`, `45m`, `1h`, `1h 30m`, and `2h` presets.
- **Audio Output:** Instant switching between **TV Speakers (HDMI)** and paired Bluetooth headphones/speakers with Material Radio Buttons.

### Home Settings Drawer & 9-Button Visual Remote Customizer
- Authentic Android TV right-side slide-over drawer with **Auto Screensaver**, **Wallpaper & Background** (`Carousel`, `Static Nature`, `Solid Color`, `Local Photo`), **Show "Boost RAM" in Apps**, **Show "Google TV" in Apps**, **Ambient Mode Media Bridge**, **Compact Music Player**, and the **Customize Remote Buttons** setup experience.
- **Dual-Pane onn. Remote Setup UI:** Features a live interactive silhouette of the onn. remote on the left that highlights whichever button you focus on the right — supporting **Google Assistant**, **Settings (Gear)**, **Home (Long Press)**, **Profile**, **Live TV** (with real broadcast TV icon), and all **4 bottom App Shortcut buttons** (`YouTube`, `Netflix`, `Disney+`, `Paramount+`).
- **18 built-in TV actions** separated clearly from **Installed Apps**, with dedicated vector icons for every action and real full-color launcher icons for every app:
  - `Quick Settings`, `Google TV Panel`, `Google TV Home`, `Wi-Fi Panel`, `Bluetooth Panel`, `Audio Output`, `Sleep Timer`, `Screensaver`, `Boost RAM`, `Play / Pause Media`, `Next Track`, `Previous Track`, `Mute / Unmute Audio`, `Next Wallpaper`, `Accounts & Profiles`, `All TV Settings`, `Sleep TV (Standby)`, `Disabled (None)`, plus `System Default` (where supported) or any installed TV app.

---

## Tested Hardware & Compatibility

| Device | Android Version | Status |
|---|---|---|
| **onn. Full HD Streaming Device (`XNA`, 2023/2024/2025)** | Android 14 (API 34, build `URO4.260304.092`) | Primary target — thoroughly tested including cold reboots |
| **onn. 4K / 4K Plus / 4K Pro** | Android TV 12 / 14 | Compatible (uses standard Android TV APIs & roles) |
| **Other Google TV / Android TV devices** (Chromecast, Shield, TCL, Sony, Hisense, Xiaomi) | Android 11+ (API 30+) | Compatible (`python install.py` prompts before proceeding on non-onn models) |

> Not compatible with Samsung Tizen, LG webOS, Roku, or Fire OS devices that block Accessibility Services.

---

## Quick Start (One-Command Setup)

### Prerequisites
- A computer running **Windows, macOS, or Linux** on the **same Wi-Fi network** as your TV stick.
- **Python 3.8+** installed:
  - **Windows:** `winget install Python.Python.3` (or download from [python.org](https://www.python.org/downloads/) — check *"Add python.exe to PATH"*).
  - **macOS:** `brew install python3` (or Xcode Command Line Tools).
  - **Linux:** `sudo apt install python3 python3-venv` (or your distro's equivalent).

> You do **NOT** need Android Studio, Gradle, Java, or the `adb` command-line tool. The installer uses the pre-built open-source APK in `releases/` and auto-installs the pure-Python `adb-shell` client into a local `tools/venv/` folder on first run.

---

### Step 1 — Enable USB Debugging on Your onn. TV Stick
1. On your TV, go to **Settings → System → About**.
2. Scroll down to **Android TV OS build** and press **OK** **7 times** until it says *"You are now a developer!"*.
3. Press **Back**, open **Developer options**, and turn **USB debugging** **ON**.
4. *(Optional)* Note your TV's IP address under **Settings → Network & Internet → your Wi-Fi network** (the installer can also auto-scan your Wi-Fi to find it!).

### Step 2 — Download This Repository
```bash
git clone https://github.com/Cedrickylo/onn-tvstick-cleanlauncher.git
cd onn-tvstick-cleanlauncher
```
*(Or click **Code → Download ZIP** on GitHub and extract it.)*

### Step 3 — Run the Installer
**Windows (PowerShell / Command Prompt — or double-click `install.bat`):**
```powershell
python install.py
```
**macOS / Linux:**
```bash
./install.sh
# or:
python3 install.py
```

If you already know your TV's IP address, pass it directly:
```bash
python install.py --ip 192.168.1.50
```

### Step 4 — Approve Debugging on Your TV Screen
When the script connects, watch your TV for the **"Allow USB debugging?"** popup:
1. Check **"Always allow from this computer"**.
2. Press **OK**.

The script will automatically install TV Home, grant all required permissions, activate the Home role, enable remote remapping & media monitoring, apply the 3 safe disables, and launch your clean new Home screen!

---

## Installer Options

| Flag | Description |
|---|---|
| `--ip 192.168.x.y` | Connect directly to a specific TV IP (skips Wi-Fi scan). |
| `--port 5555` | Custom ADB TCP port (default: `5555`). |
| `--skip-debloat` | Install and configure the launcher without disabling any system packages. |
| `--sideload-dir ./my-apks` | Also batch-install any `.apk` files from a local folder alongside TV Home. |
| `--reboot-verify` | Cold-reboot the TV after setup and verify clean boot back into TV Home. |
| `--build` | Compile a fresh APK from `launcher/` source before installing (requires Android SDK + JDK 11+). |
| `--apk path/to/file.apk` | Install a specific APK file instead of `releases/tvhome-*.apk`. |
| `--dry-run` | Probe the TV and preview planned steps without making any changes. |
| `-y`, `--yes` | Skip confirmation prompts. |

---

## Remote Control Shortcuts

| Remote Button | Behavior |
|---|---|
| **Home (Short press)** | Returns cleanly to TV Home (or wakes Ambient Mode without losing your place). |
| **Google Assistant button** | Customizable in **Home Settings → Customize Remote Buttons** (default: Google Assistant). |
| **Home (Hold ~0.5s)** | Customizable in **Home Settings → Customize Remote Buttons** (default: Quick Settings). |
| **Settings (Gear button)** | Customizable in **Home Settings → Customize Remote Buttons** (default: Quick Settings). |
| **Profile button** | Customizable in **Home Settings → Customize Remote Buttons** (default: Accounts & Profiles). |
| **Live TV / Guide button** | Customizable in **Home Settings → Customize Remote Buttons** (default: YouTube Music). |
| **App Shortcut buttons (4×)** | All 4 dedicated streaming buttons (`YouTube`, `Netflix`, `Disney+`, `Paramount+`) are individually remappable. |
| **OK (Hold on any Home tile)** | Opens app options (Move, Add/Remove from Favorites, App Info, Uninstall). |
| **Back / D-Pad Left** | Steps smoothly back from inline Wi-Fi/Bluetooth details → sub-panel → Quick Settings → underlying app. |

---

## Bootloop Safety & What This Script Changes

Android 14 Google TV sticks (including the onn. Full HD `XNA`) have strict boot-time service dependencies. Many generic "debloat lists" cause an unrecoverable **RescueParty bootloop (`Can't load Android system`)** by disabling `/apex/` Mainline packages or persistent UID-1000 packages.

This installer is engineered to be **100% bootloop-safe**:
- **Never disables `/apex/` Mainline packages** (`adservices.api`, `sdksandbox`, `ondevicepersonalization`, `federatedcompute`, `hotspot2.osulogin`) — enforced by an explicit runtime path check.
- **Never disables `com.google.android.apps.tv.launcherx` or `com.google.android.tungsten.setupwraith`** — instead, `KeyInterceptorService` redirects stock home windows cleanly while keeping Google TV Quick Settings, Cast, OTA updates, and recovery intact.
- **Never disables persistent system packages** (`com.onn.updatenotification`, `com.gretzky.hwinfo`, `com.gretzky.GlobalKey`, `com.google.android.gms`, Play Store, Bluetooth services, or Ambient Mode).
- **Never runs `am force-stop com.mihir.tvhome`** after enabling Accessibility (which would clear `enabled_accessibility_services` on Android 14).
- **Only 3 non-critical packages are disabled** (reversibly for user 0, never uninstalled; skippable with `--skip-debloat`):
  - `com.google.android.feedback`
  - `com.android.tv.feedbackconsent`
  - `com.android.printspooler`

---

## Undo Everything (Restore Stock Google TV)

Every change is 100% reversible in one command:

```bash
# Restore stock Google TV launcher & re-enable all packages (keeps TV Home installed)
python restore.py

# Restore stock Google TV launcher AND completely uninstall TV Home
python restore.py --uninstall

# Specify IP explicitly if needed
python restore.py --ip 192.168.1.50 --uninstall
```

---

## Customizing & Building from Source

Want to swap wallpapers, change the default Favorites dock, or tweak the UI?

1. **Change wallpapers:** Replace any `1920×1080` JPEG in `launcher/assets/wallpapers/` (`01.jpg`–`12.jpg`).
2. **Edit source or default dock:** Modify `launcher/res/values/config.xml` or Java files under `launcher/src/com/mihir/tvhome/`.
3. **Build without Gradle** (requires JDK 11+ and Android SDK with `build-tools` >= 34 and `platforms;android-34`):
   ```bash
   python launcher/build.py
   ```
   Or build and deploy to your TV in one step:
   ```bash
   python install.py --build --ip 192.168.1.50
   ```

---

## Repository Structure

```text
onn-tvstick-cleanlauncher/
├── install.py                        # One-command cross-platform Wi-Fi ADB installer
├── install.bat / install.sh          # Convenience launchers for Windows / macOS & Linux
├── restore.py                        # One-command revert back to stock Google TV
├── releases/
│   └── tvhome-v2.5.1.apk             # Pre-built signed APK (no SDK required to install)
├── examples/
│   └── onn-google-tv-xna/debloat.txt # Verified Android 14 bootloop-safe disable list
├── tools/
│   ├── tv.py                         # Pure-Python Wi-Fi ADB CLI helper
│   └── requirements.txt              # adb-shell, rsa, cryptography
├── docs/
│   ├── GALLERY.md                    # Full 20-screenshot visual feature tour
│   └── images/                       # Updated 1080p launcher screenshots
└── launcher/
    ├── AndroidManifest.xml
    ├── build.py                      # Cross-platform Gradle-free APK builder
    ├── WALLPAPER-CREDITS.md          # Wikimedia Commons wallpaper licenses
    ├── assets/wallpapers/            # 12 bundled 1080p nature wallpapers
    ├── res/                          # Vector drawables, styles, config.xml
    └── src/com/mihir/tvhome/         # Complete Java source code
```

---

## Troubleshooting

- **"Could not connect to `<IP>:5555`"**
  - Confirm **Settings → System → Developer options → USB debugging** is **ON** and both devices are on the same Wi-Fi (not Guest Wi-Fi with AP isolation).
  - If your TV rebooted or changed IP, run `python install.py` without `--ip` to re-scan.
- **Nearby Wi-Fi networks don't appear in the Wi-Fi floating panel**
  - Android 14 hides Wi-Fi scan results from third-party launchers while Location is off. Open **Settings → Privacy → Location → Use Wi-Fi to estimate location** once, or use the **"Enable Location for Wi-Fi Scan"** button inside the Wi-Fi panel.
- **Home button or Settings button stopped opening Clean Launcher after an Android system update**
  - Re-run `python install.py --ip <TV_IP>` — it safely re-applies the HOME role, `ACCESS_RESTRICTED_SETTINGS`, Accessibility Service, and Notification Listener in ~10 seconds without wiping your Favorites layout or remote button settings.
- **Optional recommended onn. TV tweaks (for 1.5 GB RAM smoothness)**
  - In **Google Play Store → Settings → Auto-update apps**, choose **Don't auto-update apps** so background updates don't cause stutter while streaming.

---

## Credits & License

- Built on top of the original lightweight [tv-home](https://github.com/mihirgupta/tv-home) launcher by **Mihir Gupta** (MIT License — see [LICENSE](LICENSE)).
- Curated nature wallpapers are from **Wikimedia Commons Featured Pictures** under their respective Creative Commons licenses — see [launcher/WALLPAPER-CREDITS.md](launcher/WALLPAPER-CREDITS.md).
- Extended and refined specifically for the **onn. Google TV Stick (Android 14)** with a full Quick Settings Control Center, Material You Media Player, Embedded TV Notifications, Inline Wi-Fi & Bluetooth panels, Hardware Device Icons, Remote Button Remapping, Auto Screensaver, and Android 14 bootloop-safe automation.
