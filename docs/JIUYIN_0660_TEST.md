# HyperCar 0.1.0.660 — 九音 M752 双服务实验

## 1. 实验依据与边界

基于自建 0.1.0.659（10755）源码增量修改，版本 0.1.0.660 / 10756。保留 `io.github.hypercar`、签名、原有档案 ID `jiuyin_m752`、五阶段诊断、手机端 Wireless iAP/CarPlay Phone 标记、认证、Rust 及媒体实现。未合并官方 0.1.0.658 MFi 2 修复。

659 的完整 HCI 文件 `659.zip` → `06_Bugreport/A_extracted/FS/data/misc/bluetooth/logs/btsnoop_hci.log` 中，SDP 记录 0x00010005（UUID 附近文件偏移 39149）包括：ServiceClassID `ec884348-cd41-40a2-9727-575d50bf1fd3`、RFCOMM channel 4、ServiceName `iphone`。这是车机实际声明的服务，不代表已经确认它承载 iAP2。保留标准配件端 UUID `00000000-deca-fade-deca-deafdecacaff`，不硬编码通道4、不遍历其他服务，不更改认证。

## 2. 660 策略

- 手动保存有效的目标 MAC，不必已有系统配对。九音档案的手动保存不自动发起 Companion 增强发现申请；已配对设备的正常选择方式仍保留。单车配对身份重置保留九音目标；全部身份重置仍清除目标。
- 目标明确且本地监听就绪后，未配对只监听；配对成功及新的目标 ACL/HFP/A2DP 已连接事件后保留至少90秒安静观察窗。保留普通蓝牙音频，不遍历无关设备。
- 之后每30秒或更长时间查询一次 SDP，超时8秒。当前回调有标准 UUID 时优先标准；只有 iphone 候选时尝试候选；两者均有时先标准，之后若仍未建立会话再允许一次候选。每个客户端监听世代/会话票据/目标组合最多一次 iphone 实验尝试；旧 UUID 缓存不能授权拨号。
- 通过 UUID 创建 Android 正常安全 RFCOMM Socket，系统自行解析服务通道。连接成功不等于 iAP2。候选 Socket 连通后最多等待12秒确认原有 iAP2 引擎进入 NORMAL 且有有效控制通道，未确认就结束候选。12秒不包含 Android Socket connect 自身耗时。
- 同一目标车机的真正入站连接可以接替未确认的实验 Socket（沿用原有关闭及入站移交逻辑），防止仅作发现触发的候选入口挡住入站。确认链路后仍执行原有识别和 MFi 认证要求，不能凭 Socket 或 LINK_READY 判定认证成功。

## 3. Git 更新（Windows PowerShell）

将补丁保存至 `E:\HyperCar-Jiuyin-0.1.0.660.patch`。本地仓库 `E:\HyperCar-Meizu` 必须为自建659版，工作区干净。先检查再应用，若任何命令报错则停止，不要强制合并。

```powershell
Set-Location "E:\HyperCar-Meizu"
git status
Get-Content "E:\HyperCar-Meizu\version.properties"
git apply --check "E:\HyperCar-Jiuyin-0.1.0.660.patch"
```

检查成功后：

```powershell
git apply "E:\HyperCar-Jiuyin-0.1.0.660.patch"
git status
Get-Content "E:\HyperCar-Meizu\version.properties"
git add app docs version.properties
git diff --cached --stat
git commit -m "feat: add Jiuyin dual-service RFCOMM experiment"
git push origin main
```

GitHub Actions 编译通过后下载正式签名 APK。签名与659一致时可覆盖安装。

## 4. ADB 准备（绝对路径）

停车后测试。手机开启完整 HCI 日志，关闭再开启手机蓝牙，USB ADB 保持连接，其他手机关闭蓝牙/Wi-Fi。检查 Shizuku 已启动，Wi-Fi 开启。新建独立目录，不覆盖659测试结果。

```powershell
New-Item -ItemType Directory -Force "D:\HyperCar-Test\660"
New-Item -ItemType Directory -Force "D:\HyperCar-Test\660\A"
New-Item -ItemType Directory -Force "D:\HyperCar-Test\660\B"
& "E:\platform-tools\adb.exe" devices -l
& "E:\platform-tools\adb.exe" shell dumpsys package io.github.hypercar | Select-String "versionName|versionCode"
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager | Select-String "SnoopLogSetting|Snoop"
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\bluetooth_before.txt"
& "E:\platform-tools\adb.exe" shell dumpsys wifi > "D:\HyperCar-Test\660\wifi_before.txt"
```

预期版本 0.1.0.660、10756，HCI `sSnoopLogSettingAtEnable = FULL`。终端A持续采集（不关闭，不清空日志）：

```powershell
& "E:\platform-tools\adb.exe" logcat -b all -v threadtime -T 1 > "D:\HyperCar-Test\660\logcat_full.txt"
```

## 5. 测试 A：真正首次配对（本轮核心）

在终端B写入每个时间标记后立即做对应操作，勿一次运行全部标记。

1. 停止 HyperCar，关闭上车自动连接，选择「九音 M752（双服务实验）」。删除双方旧蓝牙配对（车机支持时）；如需清理应用配对身份仅清理本车，不清理所有设备。九音重启进入 Apple CarPlay。
2. 在 HyperCar 设置 → 目标车机 → 手动输入 MAC，保存 `00:88:21:04:58:04`、名称 `M752BT_206e238b`（实际地址变化则用实机值）。**不要先在手机系统设置完成配对。**
3. 写入开始标记后点击 HyperCar 开始连接，确认诊断日志已经有 `LOCAL_SDP_REGISTERED` 和 `MARKER`（PHONE 注册成功），如果启动阻止或注册失败先截图及记录，不误称已就绪。

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_START_UNBONDED
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\A\bluetooth_listener_unbonded.txt"
```

4. 在系统蓝牙页点击九音前写入 `MANUAL_BT_CLICK`，随后立即配对。连接成功才写 `BT_CONNECTED`。

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_MANUAL_BT_CLICK
```

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_BT_CONNECTED
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\A\bluetooth_connected.txt"
```

5. 连接后观察约90秒，保存状态；之后关注首次候选 SDP 查询及 Socket 结果，不要重复点击连接。若出现协议确认/媒体进展，立即记录。至少观察到最后一次连接成功后180秒；若仍在延长被动等待窗口，可延长到240秒并注明原因。

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_CONNECTED_90S
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\A\bluetooth_90s.txt"
```

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_CONNECTED_180S
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\A\bluetooth_180s.txt"
& "E:\platform-tools\adb.exe" shell dumpsys wifi > "D:\HyperCar-Test\660\A\wifi_180s.txt"
& "E:\platform-tools\adb.exe" shell dumpsys connectivity > "D:\HyperCar-Test\660\A\connectivity_180s.txt"
```

6. 停止前保存故障现场截图，标记并停止 HyperCar、导出应用日志，然后生成 A Bugreport。

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_STOP_CLICK
```

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_A_END
& "E:\platform-tools\adb.exe" bugreport "D:\HyperCar-Test\660\A\A_bugreport.zip"
```

## 6. 测试 B：保留配对重连

保留配对，重启九音，保持 CarPlay 页面。先启动 HyperCar 后立即手动连接九音（已自动连接则标记已连接）。在对应操作发生时逐条执行：

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_B_START
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\B\bluetooth_before.txt"
```

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_B_MANUAL_BT_CLICK
```

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_B_BT_CONNECTED
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\B\bluetooth_connected.txt"
```

若已经自动连接，用 `V660_B_BT_ALREADY_CONNECTED` 代替。90秒和180秒观察采集：

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_B_CONNECTED_90S
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\B\bluetooth_90s.txt"
```

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_B_CONNECTED_180S
& "E:\platform-tools\adb.exe" shell dumpsys bluetooth_manager > "D:\HyperCar-Test\660\B\bluetooth_180s.txt"
& "E:\platform-tools\adb.exe" shell dumpsys wifi > "D:\HyperCar-Test\660\B\wifi_180s.txt"
& "E:\platform-tools\adb.exe" shell dumpsys connectivity > "D:\HyperCar-Test\660\B\connectivity_180s.txt"
& "E:\platform-tools\adb.exe" shell ip addr > "D:\HyperCar-Test\660\B\ip_180s.txt"
& "E:\platform-tools\adb.exe" shell ip route show table all > "D:\HyperCar-Test\660\B\route_180s.txt"
```

结束前先标记 `V660_B_STOP_CLICK`，停止并导出应用日志，再执行：

```powershell
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_B_END
& "E:\platform-tools\adb.exe" bugreport "D:\HyperCar-Test\660\B\B_bugreport.zip"
& "E:\platform-tools\adb.exe" shell log -t JYTEST V660_ALL_END
```

然后在终端A按 Ctrl+C。若连接成功，沿用659手册的 Wi-Fi、视频、音频、触控专项采集命令，将目录调整为660；先标记实际现象，不因写出帧或音频包就声称接收端正常显示/出声。

## 7. HCI 文件提取与日志提交

```powershell
Expand-Archive -LiteralPath "D:\HyperCar-Test\660\A\A_bugreport.zip" -DestinationPath "D:\HyperCar-Test\660\A\extracted" -Force
Expand-Archive -LiteralPath "D:\HyperCar-Test\660\B\B_bugreport.zip" -DestinationPath "D:\HyperCar-Test\660\B\extracted" -Force
Get-ChildItem "D:\HyperCar-Test\660\A\extracted","D:\HyperCar-Test\660\B\extracted" -Recurse -File | Where-Object { $_.Name -match "btsnoop|btsnooz" } | Select-Object FullName,Length
```

完整抓包（及 `.last`）原样保留，不需要 Wireshark。A/B 抓包可能包含重复历史，分析时按时间去重。HyperCar 诊断页导出 TXT 后，若在 Download/HyperCar 则执行（若路径不同，按实际分享导出路径复制）：

```powershell
& "E:\platform-tools\adb.exe" shell ls -lt /sdcard/Download/HyperCar/
& "E:\platform-tools\adb.exe" pull "/sdcard/Download/HyperCar/" "D:\HyperCar-Test\660\HyperCar"
```

优先上传本次 HyperCar TXT、完整 Logcat、A/B 的 HCI 原始文件及蓝牙状态。系统报告可能含私人数据，留存本机，不公开分享；需要时另行提供经过检查的文件。测试完成后关闭完整 HCI 模式。

## 8. 新日志判据

- `LOCAL_ADAPTER target_bonded=false` + `LOCAL_SDP_REGISTERED` + `MARKER`：证明先启动监听（不证明车机已发现）。
- `SDP_RESULT result=iphone_present standard=false iphone=true`：Android 新回调包含候选；HCI 可验证实际查询/属性。
- `DIAL_PATH path=iphone_experiment`、`SOCKET_CREATE uuid=ec884348...`：准备候选连接，`CONNECT_OK` 证明 Socket 建立；`CONNECT_FAILED` 提供异常。
- `PROTOCOL_PROBE_BEGIN` → `PROTOCOL_CONFIRMED` 或 `PROTOCOL_UNCONFIRMED` / `PROTOCOL_CANCELLED`：只有确认有效 iAP2 控制链路才执行原认证。
- `CANDIDATE_YIELD_INBOUND`：同一目标车机新的入站接替未确认候选；继续检查 `INBOUND_SOCKET` / `SESSION_ADMITTED`。
- `OUTBOUND_DEFERRED reason=iphone_experiment_already_attempted`：候选已经尝试过，本轮不连续重复拨号。
- `LINK_READY` / `AUTH_LOCAL_COMPLETE`、原有 S5：继续按五阶段判据分析。

## 9. 验证边界

源码增量基于实际659 ZIP；修改后的 Kotlin 文件语法检查、独立 Kotlin/JVM 策略和诊断测试已执行。完整 Android/Compose 编译与全部 Gradle 单元测试需 GitHub Actions（当前环境 Gradle 下载 DNS 失败）。新实验入口的真实用途、候选协议、九音兼容性均待实机验证。
