# HyperCar 0.1.0.666 (10769) — 九音蓝牙发现状态专项

基线：665 `HyperCar-665-profile-regression-fixed-source.zip`，保留该版本中英文资源及档案继承回归修复。
不更改 MFi/Pairing、Rust、媒体、认证、应用签名或其他车机的连接策略。九音仍然只监听入站，不启用 CAFF/ec884348 主动拨号。

## 1. 实机证据与边界

2026-12-07 三份 iPhone sysdiagnose 的 `logs/Bluetooth/bluetoothd-hci-latest.pklg`：
- 19:30:50：10991 条 PacketLogger 记录，1296 个重组 L2CAP PDU，4 轮 CAFE ServiceSearchRequest。
- 19:38:53：13749 条记录，1580 个 L2CAP PDU，含上述历史及 B 组新增 19:37:36 查询。
- 19:44:27：16735 条记录，1909 个 L2CAP PDU，含上述历史及第二次 A 组新增 19:41:45 查询。
- 6 轮独立查询均由车机发起（19:14:29、19:19:21、19:24:57、19:25:54、19:37:36、19:41:45）。
- 19:25:54：ServiceSearch 0x02 CAFE → 0x03 1 条服务 → 0x04/0x05 属性 0x0001、0x0004；RFCOMM channel=1 是该次样本，不硬编码。
- iPhone EIR HCI 0x0C52：完整 128 位 UUID 列表 48 B（CAFE、Discovery、Phone）；完整 16 位列表 14 B；存在厂商数据；最终观察到 CoD 0x7A020C。

665 Android A/B/E HCI：
- A current 20441 条，B current 20485 条，E current 363 条；A/B 有重叠，E last 包含 20549 条历史。B current 重组出 2269 个 L2CAP PDU（含测试前历史）。
- A 23:31:49 Create Connection → 23:31:54 Page Timeout (0x04)，23:32:07 第二次请求 → 23:32:10 ACL 成功，随后 SSP/HFP/A2DP。
- A 23:32:11–12 九音查询手机 HFP AG (0x111F)、MAP MAS (0x1132) 及对应 SDP 属性，手机正常响应；未发现 CAFE 查询。
- A/B current 的 HCI Write Scan Enable 只有早于本轮的 07:00:01 两条；最终值 03。E 重启在 23:48:22 再次写入 01、03。不能仅凭应用 SKIP 推断系统不可发现。
- A 23:28:41 和 E 重注册时三项 UUID 写入控制器；A 的 EIR 0x07 列表长度 128 B，3 个有效 UUID + 5 个全零槽，非列表外零填充；16 位 UUID 列表 24 B，未见 Apple 厂商字段，设备名 Xiaomi15，CoD 0x5A020C。
- iPhone/Android 的 EIR、CoD、设备名称、系统服务存在差异；不能据此断言车机按厂商身份筛选，亦不能证明零槽是根因。普通应用不能通过标准 ServerSocket API控制系统 EIR 完整内容。不要伪造厂商数据、修改配对密钥、关闭安全验证或未经验证刷蓝牙固件。
- PacketLogger 和 Android btsnoop 的时间字段按 UTC 直接显示时与人工记录/应用本地时间吻合，本报告使用这一对齐方式；不是把本地时间再 +8 小时。
- 本次重组重点为经典 ACL/L2CAP/SDP；不将 HCI 下发 EIR 命令等同于车机空口收到 EIR。Android 没有被查询的 CAFE 记录属性，无法从抓包取得，需独立查询验证。

## 2. 源码行为

仅九音显式目标的手动连接轮次启用 `JiuyinDiscoveryWindowPolicy`。自动模式、其他档案保留原版逻辑。
- 三项服务全部注册、实际扫描模式 21、无正在进行的系统 inquiry、未处于 BOND_BONDING，且已有正常 shell/前台确认路径，才允许请求。
- mode 23 只记录 `OBSERVE_SYSTEM_WINDOW`，不占用请求额度、不接管用户窗口。
- 初次就绪、服务恢复（含注册计数变化）、目标配对完成、目标真实 ACL 建立/重连，分别作为有限触发边沿；重复状态不会自动重试。
- 事件有效期 120 秒、请求间隔至少 5 秒、每轮最多 3 次请求；现有 30 秒 watchdog 及共享 reservation 不变，本轮共享最多 1 次续租。前台系统授权路径每轮最多请求一次。没有新事件不继续开启。
- 蓝牙关闭/服务失效、目标改变、会话开始、用户停止时不再启动新窗口，已有本轮 shell 窗口按 watchdog 清理。
- 日志：`JY_DISCOVERY_V2`、`TARGET_BOND`、`SCAN_MODE_CHANGED`。所有本地就绪数据标记 `peer_sdp_eir=unverified`，不把注册当作车机识别。

## 3. 测试建议

停车测试。先确认编译及全量单元测试通过，版本 0.1.0.666 / 10769。
目录 D:\\HyperCar-Test\\666，沿用 665 A/B/E 日志和 Bugreport 流程。先记录当前真实蓝牙设备名，不要伪装 iPhone；可在单独控制实验中恢复手机原生名称并在车机忘记旧记录，保持其他条件一致。
- A：车机准备好 CarPlay 页面、手机 HyperCar 完成三服务注册，记录 scan_mode，普通配对；不要反复点击开始。
- B：保留普通配对，车机断电重开，保持应用运行。只观察目标 ACL，不能把未建立过 CarPlay 的设备说成已有 CarPlay 配对。
- E：保持应用运行，关闭/开启蓝牙，观察三服务注册计数及新 `LISTENER_RECOVERED`。
- 若系统始终为 23，666 不应强制切换为 21 或重复开窗；这属于预期行为。若需要验证实际开窗分支，在独立试验中使用正常系统 UI 退出设备可发现页面，确认实际模式 21 后启动一次手动连接。
- 若依旧没有 CAFE 查询，不再增加主动拨号：使用另一台受控蓝牙主机对手机发起标准 SDP ServiceSearch/ServiceAttribute 查询，核对 CAFE 0x0001 / 0x0004 的真实记录。可使用支持经典 SDP 的 Linux/Windows 工具，查询前记录测试条件，避免干扰九音连接。
- A/B/E 未进入 iAP2 不做 C/D 视频/保活测试。

重点筛选：JY_DISCOVERY_V2|TARGET_BOND|SCAN_MODE_CHANGED|TARGET_ACL|LOCAL_DISCOVERY_READINESS|LOCAL_SDP_REGISTERED|LISTENER_FAILURE|INBOUND_SOCKET|SESSION_ADMITTED|LINK_READY|JY_SUMMARY。
HCI 判据：实际 EIR UUID 列表及 CoD、目标 ACL、车机 CAFE 查询、动态 RFCOMM channel、DETECT/SYN。保存 current 和 last。

## 4. 验证边界

本轮新增纯 Kotlin 状态策略及 11 项测试（10 项新类测试、1 项共享窗口所有权测试）。
当前执行环境未提供可用 Kotlin/Android Gradle 编译工具链；不能声称单元测试已通过。需要 CI 实际运行 `:app:testDebugUnitTest`、`:app:assembleRelease`。应用层修改不会改变已观察到的 Flyme EIR 零槽格式，也不能保证九音发起 CAFE 查询。若状态正常但九音仍无 CAFE 查询，应转向独立 SDP/EIR 空口验证或原厂固件识别逻辑，避免继续在应用层盲目调整。
