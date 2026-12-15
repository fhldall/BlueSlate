# 构建与测试

在项目根目录运行命令。已在 Windows、JDK 21、Android 35 工具链验证构建。其他平台尚未实测。Python 仅使用标准库。安装好 SDK 和 JDK 后，构建脚本无需下载依赖。

## 工具位置

ANDROID_HOME 应指向包含 platforms 和 build-tools 的 SDK 根目录，也可以使用 ANDROID_SDK_ROOT。若 SDK 分开安装，可设置两个覆盖路径。

| 环境变量 | 指向 |
| --- | --- |
| BLUESLATE_ANDROID_JAR | Platform 35 的 android.jar 文件 |
| BLUESLATE_BUILD_TOOLS | 包含 aapt2、zipalign 和 lib 目录的 Build Tools 35.0.0 目录 |

## 构建方式

| 命令 | 结果 |
| --- | --- |
| python build.py --test-only | 编译应用并执行 JVM 回归测试 |
| python build.py | 运行测试后生成 build/BlueSlate-unsigned.apk，未签名，不能直接安装 |
| python build.py --test-apk | 用一次性测试证书生成 build/BlueSlate-test.apk |
| python build.py --keystore PATH | 用仓库外的密钥生成 build/BlueSlate-signed.apk |

正式构建使用仅含一个私钥的 PKCS12 文件。密钥与存储库使用同一密码。通过本地安全输入或 CI 密钥管理将密码注入 BLUESLATE_STORE_PASS，勿写进代码、命令历史、配置文件或提交记录。脚本调用 apksigner 读取该环境变量。请自行保管密钥和离线备份。

在 PowerShell 7 中使用已有密钥的示例：

~~~powershell
$keyPath = Read-Host '仓库外的 PKCS12 文件路径'
$env:BLUESLATE_STORE_PASS = Read-Host '密钥密码' -MaskInput
try {
    python build.py --keystore $keyPath
    if ($LASTEXITCODE) { throw '构建失败' }
} finally {
    Remove-Item Env:BLUESLATE_STORE_PASS -ErrorAction SilentlyContinue
}
~~~

项目使用应用 ID io.github.fhldall.blueslate。覆盖升级需要匹配原安装包签名并使用合适的版本号。仓库不含维护者的签名材料。公开分发自己的分支时，建议使用独立的应用 ID 和名称，并检查清单中的组件类名。

## 测试范围

ReportTest 和 qa/DescriptorTest 检查描述符、报告、按键状态和手势。qa 下的 Python 脚本提取部分生产 Java 代码，结合模拟时钟与蓝牙对象运行队列、取消、切换设备、生命周期和超时测试。生成的模拟文件位于 build/generated，改动方法签名后应同步更新提取规则。模拟器件不代表物理蓝牙延迟。

可选网页测试需要本地 Node.js、Playwright 和 Chrome。运行 node qa/browser-case.cjs，或通过 BLUESLATE_LOCAL_PLAYWRIGHT 指定 Playwright 模块位置。截图放在 build/browser。它只测试离线收字页。

## 真机验收

1. 分别测试首次配对、已配对重连、手动断开与关闭自动重连，确认切换设备后不会向新设备发送旧输入。
2. 在英文布局试用重复字母、按住 Shift、Ctrl 组合键、Del 和释放。连续执行三轮 38 字符测试，分别记录接收结果和耗时。
3. 验证单指移动、双指右击、左右键长按、拖拽、滚动、缩放、震动和媒体键。
4. 有条件时分别验证经典 8 字节/9 字节键盘格式与仅鼠标模式。切换报告格式后可能需要两端删旧配对并重新配对。

## Windows 显示已配对但无法输入

`v2.7.2` 仅启用经典蓝牙 HID（`0x1124`）。Windows 仅在配对瞬间扫描手机的蓝牙键鼠服务：若手机与电脑此前已作为普通设备配对过，或之前曾通过 BLE 配对，请先在**手机和 Windows 两端**的系统蓝牙设置中手动删除旧配对，关闭其他蓝牙键鼠应用，保持蓝触板停留在前台并点击「连接 → ＋ 配对新设备」，再在 Windows 蓝牙设置中添加此手机。切换 8/9 字节或仅鼠标格式后同样可能需要重新配对。
