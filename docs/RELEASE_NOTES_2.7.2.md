# BlueSlate v2.7.2 (Classic Bluetooth Release)

> **Notice**: This release supports **Classic Bluetooth HID only**. BLE HID mode is **temporarily disabled** while BLE Device Information (PnP ID) metadata is being reviewed.

## What Changed

- **BLE HID mode temporarily disabled (`Link.BLE_ENABLED = false`)**:
  - Removed the BLE switch and BLE channel layout entries from Settings (replaced with a status note).
  - Blocked automatic fallback to BLE when Classic HID is unavailable, and guarded `Link.init()`, `ConnectionService.LocalBinder.attach()`, and `BleLink` (`start()`, `advertise()`, `broadcast()`, `connect()`) so neither BLE advertising nor a BLE GATT server can start.
  - Removed the unverified BLE PnP ID (`0x2A50` / `0x0000`) literal from `BleLink.java` and retained the disabled BLE skeleton for a future compliant revision.
- **Privacy & Provenance Improvements**:
  - Updated the clipboard paste confirmation dialog to warn explicitly when text exceeds 140 characters (previewing only the first 140 chars while confirming sends the full string).
  - Replaced the offline typing test page's header SVG with BlueSlate's original minimalist touchpad graphic and added [docs/PROVENANCE.md](PROVENANCE.md) documenting original authorship, public HID specifications, and asset provenance.
- **Android 14/15 First-Time Pairing Fix & Guided Troubleshooting**:
  - Added a 130-second temporary foreground service keepalive (`Link.beginPairing()`) during pairing so Android 14/15 `HidDeviceService` no longer unregisters `0x1124` when system discoverable or pairing passkey dialogs appear over the app.
  - Added a guided **Pair New Device** prompt and a one-time connection timeout troubleshooting dialog with a 1-tap shortcut to system Bluetooth settings.
- **Migration from older builds / previous BLE settings**:
  - For **same-package upgrades** where BLE was previously enabled, `v2.7.2` automatically falls back to Classic Bluetooth (`ble=false`) with a clear one-time notice.
  - For **older builds using a different package name**, Android treats them as separate apps and **will not upgrade in place**: uninstall the older app first (to avoid two apps competing for the HID service), then install `v2.7.2`.
  - System Bluetooth pairings are **never deleted automatically**. If a previous BLE-only pairing cannot be reused over Classic Bluetooth, remove the old pairing manually in system Bluetooth settings on both devices and pair again.
- **Unchanged Classic Bluetooth behavior**:
  - Classic Bluetooth touchpad, mouse, keyboard (8-byte / 9-byte), media keys, portrait phone input + `1–9` host IME picker, secondary symbols popup, burst typing pace, and bilingual UI remain unchanged from `v2.7.1`.

---

# 蓝触板 v2.7.2（纯经典蓝牙版）

> **版本说明**：本版**仅支持经典蓝牙 HID**，**BLE 键鼠模式暂未启用**（等待核实 BLE 设备信息 PnP ID 规范后再恢复）。

## 本次变更

- **暂时关闭 BLE 键鼠模式（`Link.BLE_ENABLED = false`）**：
  - 隐藏设置页中的 BLE 模式切换与 BLE 单/分通道入口，改为状态说明。
  - 阻断经典蓝牙不可用时的自动切 BLE 逻辑，并在 `ConnectionService`、`Link` 及 `BleLink` 入口层双重拦截，确保全新安装、旧配置升级和后台服务重启均不会启动 BLE 广播或 GATT 服务。
  - 清除 `BleLink.java` 中未核实的 BLE PnP ID（`0x2A50` / `0x0000`）字面量，仅保留禁用状态的 BLE 源码框架供后续合规修正。
- **隐私与合规增强**：
  - 剪贴板粘贴超过 140 字时，确认弹窗明确提示“仅预览前 140 字，点发送将逐键输入全部 N 个字符”。
  - 将电脑端离线收字测试页顶部 SVG 替换为蓝触板原创极简触控板图形，并新增 [docs/PROVENANCE.md](PROVENANCE.md) 写明代码、HID 描述符及图标素材的原创与公开规范来源。
- **修复 Android 14/15 首次配对掉服务 + 引导弹窗**：
  - 点击「＋ 配对新设备」时自动拉起 130 秒临时前台保活（`Link.beginPairing()`），防止 Android 14/15 弹出可被发现框或配对码框时系统注销 `0x1124` 键鼠服务，连接成功后自动结束。
  - 新增配对引导与连接超时排查弹窗，提供一键直达手机系统蓝牙设置的快捷按钮。
- **旧版本与 BLE 配置迁移说明**：
  - **同包名覆盖升级**且此前曾选择 BLE 模式的用户，升级后会自动切回经典蓝牙并弹出一次说明提示。
  - 若此前安装过**旧包名版本**，Android 会将其视为独立应用、**不会原地覆盖升级**：请先手动卸载旧版（避免同时运行争用键鼠服务），再安装 `v2.7.2`。
  - 应用**不会自动删除系统蓝牙配对**；如果旧的仅 BLE 配对无法在经典模式下复用，请在手机和电脑/平板的系统蓝牙设置中手动取消旧配对后重新配对。
- **经典蓝牙体验保持不变**：
  - 经典蓝牙下的键鼠、媒体键、竖屏输入法与 `1~9` 电脑选词、二级特殊符号、连打节奏与中英双语界面均与 `v2.7.1` 一致。
