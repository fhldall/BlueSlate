# 实现和兼容性

应用使用 Android 的公开蓝牙接口。经典蓝牙通过 BluetoothHidDevice 注册键鼠服务，BLE 通过 BluetoothGattServer 提供特征值和通知。`v2.7.2` 通过 `Link.BLE_ENABLED = false` 暂时关闭 BLE 键鼠模式（保留 `BleLink.java` 源码供后续核实 BLE PnP ID 规范后再启用），运行时仅使用经典蓝牙且不会自动回退到 BLE；配对流程中短时拉起 `ConnectionService` 前台保活，防止 Android 14/15 弹出系统配对框时注销 `0x1124` 服务；同包名覆盖升级时若旧配置为 BLE 会自动切回经典蓝牙并提示用户必要时手动重新配对（不自动删除系统配对）；旧包名版本会被系统视为独立应用、不会原地升级，使用新版前需先停用旧版（或卸载），连不上时再在两端删除旧配对后重配。

## 数据路径

- Main、Actions 和 PhoneInput 管理交互、组合键与输入法。按键报告交给 Link.TextRun，单个写入线程维护发送顺序。StrokeQueue 在出队时展开一对按下与松开报告，完整的多键状态则作为一个快照入队。断线时取消旧连接的任务。
- 稳妥档在两次键盘报告之间留出 50 毫秒。快打档经典蓝牙等待 22 毫秒，BLE 依赖通知回调。连续字母一般各需两份报告。这些是调度参数，实际接收时间取决于系统与链路。
- Pad、Motion 和 Gestures 将触摸事件转为位移、点击、滚动和组合键。PointerQueue 聚合相对移动，按钮变化保留顺序。新的手势算法可能与旧版本手感不同。
- Reports 构造 HID 描述符及载荷。键盘、指针和消费控制的报告编号分别为 1、2、3。紧凑键盘与标准键盘的载荷分别为 7、8 字节，另计一个报告编号。仅鼠标模式不带报告编号。BLE 单通道是可选兼容布局，能否识别取决于主机。
- 2.6.1 直接根据系统 HID 代理的申请结果和超时进行回退，不读取厂商系统属性，不按品牌设置特例，经典连接使用系统默认 QoS。此变化需要在不同厂商手机上分别验证。

## 公开技术参考

- [Android BluetoothHidDevice](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice)
- [Android BluetoothGattServer](https://developer.android.com/reference/android/bluetooth/BluetoothGattServer)
- [USB HID 1.11](https://www.usb.org/sites/default/files/hid1_11.pdf)
- [HID Usage Tables 1.5](https://www.usb.org/sites/default/files/hut1_5.pdf)

仓库包含应用源代码、资源和测试，不附带 Android SDK、JDK 或其他应用的安装包。可选浏览器测试使用另行安装的 Playwright 和 Chrome。各工具和技术文档的权利归其各自权利人所有。关于代码原创性、HID 描述符依据、矢量图标来源及 BLE 厂商标识处理，另见 [docs/PROVENANCE.md](PROVENANCE.md)。
