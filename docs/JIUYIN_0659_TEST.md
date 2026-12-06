# 九音 M752 手动蓝牙优先实验版（0.1.0.659）

## 来源与边界

从已实测的自建 0.1.0.657 五阶段诊断版增量修改。未取得官方 0.1.0.658 实际源码，因此未合并该版本 MFi 2 修复。保持 `io.github.hypercar`、签名配置、`jiuyin_m752` ID、原有 CarPlay SDP/Phone 标记、MFi 认证及媒体实现不变。

九音 2024-10-01 教程截图：车机选择 Apple CarPlay → 手机开启 Wi-Fi/蓝牙 → 手机主动手动连接车机蓝牙 → 等待手机 CarPlay 确认 → 投屏。教程不能证明 RFCOMM 由哪一端发起，也不能证明任何私有 UUID 的用途。

上一轮日志：Android 回调没有 …decacaff，Socket 失败，系统层出现 SDP_SUCCESS / FAILURE / scn:0。由此改变出站调度而不修改认证。首轮以连接顺序和重试频率为主要实验变量，不加入新的服务标记或任意未知 UUID 拨号。

## 策略

- 目标设备必须手动指定，只处理该设备，不自动遍历其他设备。
- 主监听就绪且目标已配对后，先静默等待 90 秒；如果收到目标经典 ACL 连入或 HFP/A2DP 已连接广播，按新事件重新留出 90 秒。该窗口内 **HyperCar 出站循环**不主动发起 SDP 或 RFCOMM；Android 系统自身的配对/服务发现仍可发生。
- 无配对或监听未就绪时不查询；系统蓝牙正在扫描时让路。之后每次 SDP 查询至少间隔 30 秒，超时 8 秒。
- 仅 Android UUID 回调包含 …decacaff 且会话仍有效时尝试一次标准安全 RFCOMM；缓存仅用于诊断。回调并不保证实际对端记录完整，需结合 HCI。
- 保留被动 iAP2 监听与普通蓝牙 HFP/A2DP，不主动断开配置文件。新连接事件可能延长静默窗，尤其反复断连时。

## 测试 A（首次配对）

1. 停车测试。关闭无关手机的蓝牙/Wi-Fi。开启完整蓝牙 HCI 记录并重启蓝牙，检查实际生效；USB ADB 开始记录。
2. 停止 HyperCar 会话，删除手机/九音旧配对记录（车机支持时）；清除该车机的 HyperCar 旧配对身份（仅本车，不清除所有设备）。
3. 九音进入 Apple CarPlay。HyperCar 选择「九音 M752（手动蓝牙优先）」，关闭上车自动连接，保持 Shizuku。目标车机手动保存实机地址 `00:88:21:04:58:04`（若设备地址有变化，以实机为准）；如果无法预填，先进行系统配对再明确选择目标，并在启动后手动重连。记录实际顺序，勿把两种顺序视为同一实验。
4. 启动 HyperCar，确认监听就绪；立即在系统蓝牙页点击九音，确认配对/连接。不要等四分钟再点击。遇到正常系统连接提示按提示操作，不强制连接未知 Wi-Fi，不另行伪造设备身份。
5. 保持车机 CarPlay 页，从最后一次普通蓝牙连接成功起等待至少 3 分钟，观察车机、手机和诊断日志。若不断重连，记录时间与现象，结束并导出。

## 测试 B（保留配对）

停止 A、保留双方配对记录，重启车机。使用相同九音档案和目标，先启动 HyperCar 监听，再从手机蓝牙设置立即手动连接九音（已连接则记录该状态）。至少等待 3 分钟。不要同时运行原版或另一个发送端，不切换车机档案。导出完整日志。

### ADB 时间标记（PowerShell，USB）

```powershell
cd E:\platform-tools
.\adb.exe shell log -t JYTEST V659_A_START
.\adb.exe shell log -t JYTEST V659_A_MANUAL_BT_CLICK
.\adb.exe shell log -t JYTEST V659_A_BT_CONNECTED
.\adb.exe shell log -t JYTEST V659_A_END
.\adb.exe shell log -t JYTEST V659_B_START
.\adb.exe shell log -t JYTEST V659_B_MANUAL_BT_CLICK
.\adb.exe shell log -t JYTEST V659_B_BT_CONNECTED
.\adb.exe shell log -t JYTEST V659_B_END
```

分别在对应操作时执行，不要一次运行全部标记；继续使用此前 ADB/HCI 手册，保存至 `E:\HyperCar-Test\659`，不要覆盖 657 基线。优先在等待/故障状态时采集 dumpsys bluetooth_manager，再停止；测试后导出 HyperCar TXT、Logcat、HCI 文件及必要系统状态。完整 HCI 包可能含私人数据，不公开传播。

## 判据

- `PROFILE: jiuyin_m752`、`remote=false`，版本 0.1.0.659。
- S1: `TARGET_ACL`、`TARGET_PROFILE` 普通蓝牙证据，`DISCOVERY_POLICY state=passive_window`；不能等同于 CarPlay 识别。`INBOUND_OBSERVED` 才是入站证据。
- S2: `SDP_RESULT result=present/absent/timeout/...`；无目标 UUID 时不拨号。
- S3: `OUTBOUND_DEFERRED` 表示刻意未拨号，并非新连接失败；`CONNECT_OK`/`SESSION_ADMITTED` 才代表通道/会话进一步建立。
- S4/S5: 沿用 657 全部原有诊断。不降低认证要求，不推断实际车机显示或出声。

若仍失败：优先比较完整 HCI 中九音是否请求本机服务，及手机主动查到哪些完整服务记录；不能凭普通蓝牙设备名称或 UUID 字符串猜测私有协议。下一轮才考虑独立对照已存在的其他发现标记。官方 658 需另外取得并审查实际 Git 差异。
