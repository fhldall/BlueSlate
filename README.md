<div align="center">

<img src="docs/icon.png" alt="BlueSlate icon" width="96">

# BlueSlate · 蓝触板

**Turn your Android phone into a pure Bluetooth HID touchpad & keyboard — no desktop app, no Wi-Fi, no `INTERNET` permission.**

[![Release](https://img.shields.io/github/v/release/fhldall/BlueSlate?style=flat-square&color=496856)](https://github.com/fhldall/BlueSlate/releases/latest)
![Android](https://img.shields.io/badge/Android-9%2B-496856?style=flat-square)
![APK Size](https://img.shields.io/badge/APK-~95%20KB-496856?style=flat-square)
![Bluetooth](https://img.shields.io/badge/Bluetooth-Classic%20HID-496856?style=flat-square)
![No Internet](https://img.shields.io/badge/Internet%20Permission-None-496856?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-496856?style=flat-square)

**English** | [简体中文](README_ZH.md)

**[⬇ Download APK (Releases)](https://github.com/fhldall/BlueSlate/releases/latest)** · [Why BlueSlate](#why-blueslate) · [Supported Hosts](#supported-hosts) · [Controls](#features--controls) · [Build](#build-from-source) · [Issues](https://github.com/fhldall/BlueSlate/issues)

</div>

---

**BlueSlate** emulates a standard hardware Bluetooth keyboard, touchpad/mouse, and media controller directly from your Android phone. Pair once in your host's system Bluetooth settings — no companion software, no driver, no shared Wi-Fi network, and no Android Accessibility service required.

## Why BlueSlate

- **Ultra-lightweight (~95 KB APK)**: Pure Java + Android SDK with zero third-party dependencies and no Gradle required. Builds offline in seconds.
- **Zero companion software**: Presents itself as a standard Bluetooth HID peripheral (Keyboard + Mouse + Consumer Control).
- **Classic Bluetooth HID (`v2.7.4`)**: Uses Android's standard `BluetoothHidDevice` profile with automatic foreground keepalive during pairing (prevents Android 14/15 from dropping `0x1124` when system passkey dialogs appear). **BLE HID mode is temporarily disabled** while BLE Device Information (PnP ID) metadata is being reviewed (source code is retained for a future fix). Same-package upgrades from a previous BLE setting fall back to Classic Bluetooth automatically; if you previously installed an older build with a different package name, it will not upgrade in place — stop (or uninstall) the old app first to avoid service conflicts, and re-pair on both devices if it cannot connect.
- **Host input switching**. In Shortcuts → Common, tap the language toggle to send Left Shift once. Enable Shift switching in the host IME. Win + Space cycles system input methods or keyboard layouts. Custom shortcuts can use modifiers alone.
- **Key haptics**. The separate setting defaults to on and follows system touch feedback for BlueSlate keys and shortcuts. Your phone IME controls its own haptics.
- **Touchpad haptics**. Click and drag feedback defaults to on. Motion and scroll feedback defaults to off. Both can be set independently of key haptics. All three require system touch feedback.
- **Privacy by design**: Declares **no `INTERNET`**, **no Location**, **no Storage**, and **no Accessibility** permissions. Zero ads, zero accounts, zero analytics.
- **Polished daily typing UX**:
  - Uses your phone's normal IME without triggering OEM "secure/password keyboard" hijacks.
  - Fixes empty-box `Enter` on mobile keyboards and auto-hides bottom navigation while the soft keyboard is open to prevent accidental taps.
  - **Auto-morphing Host IME Picker (`1–9`)**: Because pure Bluetooth HID keyboards send hardware keycodes rather than composed Unicode text, non-Latin typing (e.g. Chinese/Japanese) uses your **host computer's IME** while keeping the phone keyboard in English — BlueSlate optionally transforms the bottom deck into a `1–9` candidate selector + page turner (`-` / `=`) while typing letters, then restores automatically.
  - Clean secondary popup menu for special/programming symbols (`{ } [ ] ~ \` ^ && || -> ::`) instead of cluttering the screen.
- **Bilingual UI**: Automatically follows system locale (English / 简体中文) with instant in-app switching (`Settings → Language / 语言`).
- **Offline test suite included**: Ships with 1,046+ unit checks and 2,447+ queue, recovery, and BLE simulations.

## Supported Hosts

**Controller (Phone)**: Android 9.0 (API 28) or newer with Bluetooth and system support for Android's standard `BluetoothHidDevice` profile (some OEM ROMs may restrict or omit this API).

**Host (Target)**: Systems supporting standard Classic Bluetooth HID keyboards and mice are expected to work without companion software (platforms other than Windows 11 are pending community hardware verification):

| Host Platform | Companion App | Protocol | Status & Notes |
| --- | --- | --- | --- |
| **Windows 11** | None | Classic BT HID | **Hardware verified on `v2.7.2`** (Android 15 + Windows 11: pairing, mouse, scroll rail, 38/38 burst keys, restart auto-reconnect) |
| **Windows 10** | None | Standard Classic BT HID | Expected compatible, pending community hardware feedback; standard HID |
| **macOS** | None | Standard Classic BT HID | Expected compatible, pending community hardware feedback; standard HID (`Win` key sends `GUI / Command ⌘`) |
| **Linux / SteamOS / ChromeOS** | None | Standard Classic BT HID | Expected compatible, pending community hardware feedback; standard HID |
| **iPadOS / iOS** | None | Standard Classic BT HID | Expected compatible, pending community hardware feedback; standard HID (`Win` → `⌘`; BLE is temporarily disabled in `v2.7.4`) |
| **Android / Android TV / TV Box** | None | Standard Classic BT HID | Expected compatible, pending community hardware feedback; standard HID, handy for couch navigation, search, and general typing (do not send passwords, 2FA codes, or secrets) |

## Transports

| Mode | Underlying API | Status in v2.7.4 | Notes |
| --- | --- | --- | --- |
| **Classic Bluetooth HID** | `BluetoothHidDevice` | **Enabled** | Supports 8-byte & 9-byte keyboard report formats and Mouse-Only mode; requires a phone ROM that exposes Android's `BluetoothHidDevice` profile. |
| **BLE HID** | `BluetoothGattServer` (`0x1812`) | **Temporarily disabled** | Source retained in `BleLink.java`, disabled at runtime pending BLE PnP ID verification. Same-package upgrades from old BLE settings fall back to Classic Bluetooth; older builds with a different package name do not upgrade in place — stop (or uninstall) the old app first. |

## Features & Controls

### Touchpad & Gestures

| Action | Gesture / Control |
| --- | --- |
| Move & Click | 1-finger move, tap to left-click, 2-finger tap to right-click, dedicated Left / Middle / Right buttons (hold-capable) |
| Drag & Drop | Double-tap and hold on the second tap, then slide; or hold the Left button |
| Two-Finger Scroll | 2-finger slide (natural direction by default; reversible in Settings) |
| Independent Scroll Bar | Right-edge 1-finger scroll bar (drag down to scroll down, independent of 2-finger reverse setting) |
| Zoom & Window Switch | 2-finger pinch to zoom (`Ctrl +/-`), 3-finger left/right swipe to switch windows (`Alt+Tab`) |
| Tuning & Feedback | Per-host pointer speed, scroll speed, scroll inertia, click/move haptics, full-screen pad mode, Cream / Sage themes |

### Keyboard, Shortcuts & Media

- **Portrait Keyboard**: Use your own phone keyboard alongside PC modifiers (`Ctrl` / `Alt` / `Shift` / `Win`), `Fn` (`F1–F12`, `Home/End/PgUp/PgDn/Ins/Caps`), arrows, `Esc/Tab/Bksp/Del/Enter`, a popup **Special Symbols** grid, and a **Paste** button to type phone clipboard text.
- **Landscape Keyboard**: Full desktop-style keyboard with `F1–F12`, Shift-aware keycaps, modifiers, and navigation cluster.
- **Quick Deck**: Desktop shortcuts, dedicated Numpad, Media controls (Play/Pause, Prev/Next, Volume, Mute, Rewind/Forward), and a **Custom Shortcut** editor (long-press to reorder, resize width, or edit).
- **Typing Non-Latin / CJK Text**: Because Bluetooth HID sends hardware keycodes rather than Unicode characters:
  1. Keep your **phone keyboard in English**.
  2. Switch your **host computer/tablet** to your target IME (Pinyin, Wubi, Shuangpin, Japanese Romaji, etc.).
  3. Enable **Auto host IME picker (1–9)** in Settings (on by default in Chinese UI, off by default in English UI) to select candidates directly above your phone keyboard.

## Quick Start

> [!IMPORTANT]
> **Keep BlueSlate open in the foreground during pairing.** Windows only scans a phone's Bluetooth HID service at the moment of pairing. If your phone was already paired with your PC previously, remove the old pairing on both devices first, keep BlueSlate open on screen, and pair again.

1. Install the APK (from **Releases** or built from source), enable Bluetooth, launch **BlueSlate**, and allow **Nearby Devices** permission. Pair only with hosts you trust.
2. Tap **Connect → Pair New Device** (keep BlueSlate in the foreground), then add this phone from your computer or tablet's Bluetooth settings.
3. Open a blank document on the host and test pointer movement and typing.
4. **Migrating from an older build or BLE mode**: Older builds using a different package name are treated by Android as a separate app and **will not upgrade in place** — stop (or optionally uninstall) the old app first to avoid two apps competing for the Bluetooth HID service; if it cannot connect, manually remove the old pairing on both phone and host and re-pair over Classic Bluetooth. Same-package upgrades automatically fall back to Classic Bluetooth and never auto-delete system pairings.

## Permissions & Privacy

| Permission | Purpose |
| --- | --- |
| `BLUETOOTH_CONNECT` / `BLUETOOTH_ADVERTISE` *(or `BLUETOOTH` / `BLUETOOTH_ADMIN` on Android 9–11)* | Connect to paired hosts and advertise HID services |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Optional background keep-alive while connected |
| `POST_NOTIFICATIONS` *(Android 13+, optional)* | Status notification when background keep-alive is enabled |

**Not requested**: `INTERNET`, `ACCESS_FINE_LOCATION`, `READ/WRITE_EXTERNAL_STORAGE`, `AccessibilityService`. See [docs/PRIVACY.md](docs/PRIVACY.md).

## Build from Source

Requires **Python 3.10+**, **JDK 17 or 21**, **Android SDK Platform 35**, and **Build Tools 35.0.0**. Set `ANDROID_HOME` (or `BLUESLATE_ANDROID_JAR` & `BLUESLATE_BUILD_TOOLS`) and ensure `java`, `javac`, `jar`, and `keytool` are on `PATH`. No Gradle or internet download is needed.

~~~sh
# Run all 1,046+ unit tests & 2,447+ simulations
python build.py --test-only

# Test, build, and sign a disposable test APK -> build/BlueSlate-test.apk
python build.py --test-apk

# Build with your own PKCS12 keystore outside the repository
python build.py --keystore /path/to/key.p12
~~~

See [docs/BUILD.md](docs/BUILD.md) for signing details and PowerShell examples.

## Troubleshooting & FAQ

- **Dropped or swapped letters while typing fast**: Classic BT defaults to **Safe typing pace** (`50 ms` interval, saved per host & mode). Re-enable it if characters drop, or open [the offline host typing test page](蓝触板-电脑收字测试.html) locally in your host browser and run **Settings → Burst Typing Test** (`38` ASCII chars) to verify.
- **Touchpad works, keyboard does not**: Try toggling **8-byte / 9-byte keyboard report** in Settings, then remove old pairings on both sides and re-pair.
- **Migrated from an older build / BLE mode and cannot reconnect**: BLE mode is temporarily disabled in `v2.7.4`. Stop (or uninstall) any older build using a different package name first; if it still cannot connect, remove the previous pairing manually in both the phone and host Bluetooth settings, then tap **Connect → Pair New Device** to pair over Classic Bluetooth.
- **Stop queued text immediately**: Tap the top status bar to abort queued typing at once.

## Documentation & License

- [简体中文说明](README_ZH.md)
- [Build & Test Guide](docs/BUILD.md)
- [Privacy & Permissions](docs/PRIVACY.md)
- [Architecture & Compatibility](docs/DESIGN.md)
- [Provenance & Compliance](docs/PROVENANCE.md)
- [MIT License](LICENSE)

When opening an issue, please include your phone model, Android version, host OS, and test results. Never post Bluetooth MAC addresses, pairing codes, clipboard contents, or private keystores.
