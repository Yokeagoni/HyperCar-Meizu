# HyperCar 0.1.0.665 — 九音 M752 / Flyme 融合测试

## 1. 基线与范围

本地显示版本 0.1.0.665，安装编号 10768。使用 10768 是为了高于引入的官方 0.1.0.671 (10767) 且满足新版内置档案的 minVersionCode；显示编号仍沿本地序列。以实际 664 Enhanced ZIP 为本地基线，以用户上传 `hypercar-main.zip`（483496ef5a7f4cebd3d57d81fd4662fb2045f31c）为官方 671 基线，使用共同祖先 656 进行三方合并。保留官方工作流、原包名、签名配置读取方式；不含签名材料、不改变既有配对文件、不提交到用户的远端仓库。

## 2. 合并决策

- 九音档案 `jiuyin_m752` 保留为本地档案，不允许远端同 ID 覆盖。协议映射仍为 generic，独立 `jiuyin_wire_compat` 从 Kotlin 配置传入 Rust，保留 HFP/A2DP。CAFF 兼容功能保留给官方允许的档案，九音不启用普通出站及 CAFF/iphone 候选主动拨号。
- 保留 CAFE、CarPlay Discovery、CarPlay Phone 三项本地注册。官方 RecoveringListener 的注册/accept 失败重试与 generation 资源隔离生效。九音可发现准备、ACL 唤醒及网络准备窗口均要求三个本地服务就绪；未配对仅允许用户显式目标下的手动准备，不以此作为远端识别证明。
- 官方选车增强发现授权、可发现窗口看门狗、回连 ACL ticket、Wi-Fi 监听与恢复和旧任务清理一并引入。首次未配对可手输并保存目标而不触发关联；已配对手输或从列表选择可走官方授权入口。部分官方 Wi-Fi 快速路径明确针对 BMW ID8.5，未将其信任条件扩展到九音。
- 保留官方 MFi2/MFi3 验证、认证日志、接收端公钥 pin 与会话验证；九音 Pair Setup/Verify 使用不同 Header，要求有效 Pair Verify、严格 MFi-SAP；失败不跳过认证、不复制原厂密钥，不将同名/同 IP 的其他车机认作可信目标。九音不使用 legacy 明文媒体兜底。
- 保留九音 H.264/30 FPS 上限、VideoConfig 的 16/01 与三组实际尺寸、首 IDR 时间戳和首帧标志、最终头部作为 AAD、0x05 统计保活及 UDP 10 秒空闲保活策略。端口来自协商，不硬编码抓包里的动态端口。屏幕标志/统计字段/UDP payload 完整语义尚未证实，属于兼容实验，未保证黑屏或断连解决。
- 保留 JY-DIAG、JY_SUMMARY、JIUYIN-NET、JIUYIN-VIDEO 等诊断。阶段证据不等于实际车机画面/出声。旧候选探测代码和历史测试保留但不在九音正常策略调用；官方 671 其他车型和仪表相关变更也随合并进入本地版。上游移除的 DLT viewer 功能随上游更新移除。

## 3. 测试前准备与命令

同一签名覆盖安装；如果签名不同不要卸载以强行安装。先检查本地源码干净，选择与实际 664 基线匹配的补丁。增强版使用 `HyperCar-665-from-664-enhanced.patch`，普通版使用 `HyperCar-665-from-664.patch`，二者不能叠加。若补丁检查失败，保留现场并提交 `git status` 与报错。

```powershell
git status --short
Get-Content version.properties
git apply --check "D:\HyperCar-665-from-664-enhanced.patch"
```

检查无报错才执行（普通版替换补丁文件名）：

```powershell
git apply "D:\HyperCar-665-from-664-enhanced.patch"
git diff --check
Get-Content version.properties
git add -A
git commit -m "fix: merge upstream 671 with local Jiuyin 665 compatibility"
git push origin main
```

在原有 Fork 的 Actions 下载正式签名 Artifacts。普通提交不加 `[release]`，避免与官方同名 665 tag 冲突。未检查远端的标签/签名/分支实际状态。

```powershell
cd D:\platform-tools
.\adb.exe devices -l
.\adb.exe install -r "D:\HyperCar-665.apk"
.\adb.exe shell dumpsys package io.github.hypercar | Select-String "versionName|versionCode"
New-Item -ItemType Directory -Force -Path "D:\HyperCar-Test\665\A","D:\HyperCar-Test\665\B","D:\HyperCar-Test\665\C","D:\HyperCar-Test\665\D","D:\HyperCar-Test\665\HCI","D:\HyperCar-Test\665\HyperCar"
```

全程停车，USB ADB，开发者选项开启完整蓝牙 HCI 后重启蓝牙，Shizuku 就绪，Wi-Fi 与蓝牙开启。初始 A/B 对照关闭自动连接，九音档案目标设置 `00:88:21:04:58:04`（以实机为准）。A 清除双方对应的旧配对（若需要真正重做 AirPlay 认证，使用 App 的单车配对清理，不清除全部应用数据）；B 保留 A 配对。先启动日志再开始手机/车机操作。

终端 A：

```powershell
cd D:\platform-tools
.\adb.exe logcat -c
.\adb.exe logcat -b all -v threadtime > "D:\HyperCar-Test\665\A\logcat.txt"
```

终端 B：

```powershell
cd D:\platform-tools
.\adb.exe shell log -t JYTEST A_START
.\adb.exe shell dumpsys bluetooth_manager > "D:\HyperCar-Test\665\A\bluetooth_before.txt"
.\adb.exe shell dumpsys wifi > "D:\HyperCar-Test\665\A\wifi_before.txt"
```

A：九音关机，显式目标，HyperCar 启动，允许正常可发现请求。待注册后打开九音 Apple CarPlay；先观察30–60秒，必要时手机系统蓝牙手动连接（记录操作点），等待约120–180秒。若出现画面、黑屏或断连，立即在终端 B 保存实际状态；不要先停止会话。记录实际操作时间与车机画面。日志标记需按实际发生时刻写入，不要将未发生的事件标为已发生。

```powershell
.\adb.exe shell log -t JYTEST A_STATUS_SNAPSHOT
.\adb.exe shell dumpsys bluetooth_manager > "D:\HyperCar-Test\665\A\bluetooth_during.txt"
.\adb.exe shell dumpsys wifi > "D:\HyperCar-Test\665\A\wifi_during.txt"
.\adb.exe shell dumpsys connectivity > "D:\HyperCar-Test\665\A\connectivity.txt"
.\adb.exe shell ip addr > "D:\HyperCar-Test\665\A\ip_addr.txt"
.\adb.exe shell ip -6 route show table all > "D:\HyperCar-Test\665\A\ipv6_route.txt"
.\adb.exe shell ss -tunap > "D:\HyperCar-Test\665\A\sockets.txt"
.\adb.exe shell dumpsys media.codec > "D:\HyperCar-Test\665\A\codec.txt"
.\adb.exe shell dumpsys media.audio_flinger > "D:\HyperCar-Test\665\A\audio.txt"
.\adb.exe shell log -t JYTEST A_END
.\adb.exe bugreport "D:\HyperCar-Test\665\A\bugreport.zip"
```

Bugreport 结束后终端 A Ctrl+C。B 组保留配对；在关机前启动第二组日志（把终端 A 输出改为 B），终端 B 先写 `B_START` 再关/开九音，保持 HyperCar 监听，不点系统蓝牙。复用 A 的状态保存命令，将 A 路径/标记替换为 B。B 若从未成功建立 AirPlay，只能称蓝牙回连实验，不能称已配对 CarPlay 回连成功。

C/D：若 A/B 至少进入网络/CarPlay，执行空闲2分钟、画面切换3分钟、音频3分钟、再次空闲2分钟；记录故障并保存同样快照。D 保留已建立的会话并记录关机、再次开机的时间，观察旧会话退出与自动恢复。启用官方增强发现的额外对照建议在 A/B 之后单独做，避免改变对照条件。

## 4. 日志及判断

- `BT: SDP 监听已注册`、`BT-MARKER`、`LOCAL_DISCOVERY_READINESS`：仅本地注册；必须用 HCI 确认实际 EIR、SDP CAFE 查询和 RFCOMM 发起方向。
- `BT-DISCOVERY`、`LISTENER_FAILURE`、`INVITE-WAKE`、`WIFI-RESUME`：官方可发现窗口及恢复机制。
- `INBOUND_SOCKET`、`SESSION_ADMITTED`、`LINK_START mode=passive`、`LINK_READY`：入站和 Link 协商。
- `JY-S4` / `JY-DIAG`、`JIUYIN-NET`、`AUTH-SETUP`：iAP2/网络认证证据。验证失败需定位并修复真实原因。
- `eventPort`、`keepAlivePort`、`dataPort`、`JIUYIN-VIDEO`、`KEEPALIVE`、`SCREEN`：动态通道及屏幕。车机画面和声音以实际观察为准。

每次独立保留完整 Logcat，HyperCar 导出 TXT，Bugreport 解压后保存 `btsnoop_hci.log` 及 `.last`；未取得的 Android HCI/Socket 权限需如实记录。完整系统报告和日志可能包含私人信息，留存本地，提交前检查并按需选取，勿上传签名/密钥/账号资料。测试后关闭完整 HCI 日志并重启蓝牙。

## 5. 验证边界

三方合并的 13 个冲突文件已消解；236 个改动 Kotlin 文件通过 Kotlin PSI 语法检查。实际源代码的可独立运行 JVM 断言 29 项通过（10 RecoveringListener、11 历史九音策略、3 三 UUID 准备、5 Link，包括 capturedM752Syn）。本地 Kotlin 1.9/JDK21 不是项目要求的 Kotlin 2.0.21/Android SDK 环境；Link 测试使用 K2 语言 2.0、JDK17 API 目标，独立提取原始 Iap2MessageIds 常量并使用最小断言适配器执行测试，不能等同完整 Gradle JUnit。完整 Iap2SynchronizationTest 未在独立环境运行。Rust/Android 完整编译、完整 Gradle 单元测试及真实九音验证未完成。以 CI 的 assembleRelease/testDebugUnitTest 和实车 HCI 结果为准。
