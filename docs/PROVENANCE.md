# Provenance, Authorship & Compliance / 来源、原创与合规说明

## English

### 1. Repository Contents & Scope
- **Java source code** (`src/io/github/fhldall/blueslate/*.java`), **offline build & test scripts** (`build.py`, `ReportTest.java`, `qa/*`), and the **offline host typing verifier** (`蓝触板-电脑收字测试.html`) shipped in this repository were written for this project with zero third-party runtime libraries. The repository does not copy, include, or bundle code, binaries, or visual assets from any third-party application.
- This repository was published from a cleaned snapshot commit; this document describes the composition and public technical references of the shipped files rather than a full commit-by-commit development audit trail.
- All code and documentation in this repository are released under the [MIT License](../LICENSE).

### 2. Public Standards & Platform APIs
- **Classic Bluetooth HID** (`Link.java`, `ConnectionService.java`): Uses Android's public [`BluetoothHidDevice`](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice) API (`API 28+`). The host identifies the phone through the Android OS Bluetooth stack; BlueSlate does not declare any custom or third-party Vendor ID.
- **HID Report Descriptors & Keycodes** (`Reports.java`, `Typing.java`): Constructed directly from the public USB-IF specifications:
  - [Device Class Definition for Human Interface Devices (HID) 1.11](https://www.usb.org/sites/default/files/hid1_11.pdf)
  - [HID Usage Tables for USB 1.5](https://www.usb.org/sites/default/files/hut1_5.pdf)
  - Report IDs used: `1` (Keyboard), `2` (Relative Mouse/Pointer), `3` (Consumer Control).
- **BLE HID (`BleLink.java`) — Disabled in `v2.7.2`**:
  - Retained in source form for future compliant revision, disabled at runtime (`Link.BLE_ENABLED = false`).
  - Contains **no** BLE PnP ID (`0x2A50`) characteristic and **no** Bluetooth SIG Company ID / USB-IF Vendor ID (including `0x0000`, which belongs to Ericsson AB and was removed prior to public `v2.7.2`). BLE HID will only be re-enabled if a legitimately assigned, verified identifier and applicable distribution requirements are satisfied.

### 3. Original Icons & Visual Assets
- `res/drawable/icon.xml`, `res/drawable/pad_mark.xml`, `docs/icon.png`, and the inline header SVG in `蓝触板-电脑收字测试.html` are original minimalist geometric graphics (a rounded touchpad outline with bottom buttons and pointer arrow) drawn specifically for BlueSlate.
- The optional foreground-service notification uses Android's built-in system drawable `android.R.drawable.stat_sys_data_bluetooth` provided by the Android SDK.
- No third-party icon packs, brand logos, or Bluetooth SIG trademarked figure marks are bundled in this repository.

### 4. Trademarks & Disclaimer
- Names such as Android, Windows, macOS, Linux, ChromeOS, SteamOS, iOS, iPadOS, USB, and Bluetooth are trademarks of their respective owners and are used solely for factual compatibility descriptions.
- No formal trademark or patent search has been performed. This software is provided "AS IS" without warranty of any kind, per the [MIT License](../LICENSE).

---

## 简体中文

### 1. 仓库内容与声明范围
- 本仓库发布的全部 **Java 源代码**（`src/io/github/fhldall/blueslate/*.java`）、**离线构建与自动化测试脚本**（`build.py`、`ReportTest.java`、`qa/*`）以及**离线电脑收字测试页**（`蓝触板-电脑收字测试.html`）均为本项目编写，零第三方运行时依赖；仓库本身不包含、未复制也未打包任何第三方应用的源代码、二进制组件或视觉素材。
- 本仓库以整理后的单一初始提交公开发布；本文档说明的是当前公开仓库所含文件本身的构成与公开规范依据，不作为完整逐次开发过程的历史证明。
- 仓库内全部代码与文档均基于 [MIT 许可证](../LICENSE) 开源。

### 2. 公开规范与系统接口依据
- **经典蓝牙 HID**（`Link.java`、`ConnectionService.java`）：仅调用 Android 官方公开接口 [`BluetoothHidDevice`](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice)（API 28+）。设备底层蓝牙身份由手机操作系统协议栈提供，应用本身不声明任何第三方厂商编号。
- **HID 报告描述符与键码映射**（`Reports.java`、`Typing.java`）：依据 USB-IF 公开技术规范手工构造的标准字节序列：
  - [USB HID 1.11 规范](https://www.usb.org/sites/default/files/hid1_11.pdf)
  - [HID Usage Tables 1.5 规范](https://www.usb.org/sites/default/files/hut1_5.pdf)
  - 使用的报告编号：`1`（键盘）、`2`（相对位移指针/鼠标）、`3`（媒体消费控制）。
- **BLE HID（`BleLink.java`）—— `v2.7.2` 已关闭**：
  - 仅保留源码结构供后续合规修正，运行时通过 `Link.BLE_ENABLED = false` 彻底拦截，不会启动 BLE 广播或 GATT 服务。
  - 源码中**不含** PnP ID（`0x2A50`）特征及任何 Bluetooth SIG 厂商编号 / USB-IF VID（已清除先前误填的 `0x0000`）。仅在取得合规、已核实的自有标识并满足相应发行要求后才会重新考虑启用 BLE。

### 3. 原创图标与界面素材
- `res/drawable/icon.xml`、`res/drawable/pad_mark.xml`、`docs/icon.png` 以及 `蓝触板-电脑收字测试.html` 顶部的内联 SVG 均为蓝触板原创绘制的极简几何矢量图（圆角触控板外框、左右键分隔线与指针箭头），未引入任何第三方图标包或品牌图形商标。
- 可选后台保活通知栏小图标调用 Android SDK 系统内置资源 `android.R.drawable.stat_sys_data_bluetooth`。

### 4. 商标与免责说明
- 文档中提及的 Android、Windows、macOS、Linux、ChromeOS、SteamOS、iOS、iPadOS、USB、Bluetooth 等名称均归各自权利人所有，仅用于客观说明设备兼容范围。
- 本项目未进行专门的商标或专利检索，软件按 [MIT 许可证](../LICENSE) “按现状（AS IS）”提供。
