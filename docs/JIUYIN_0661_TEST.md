# HyperCar 0.1.0.661 — 九音 M752 主动握手实验

基于自建 0.1.0.660（10756），包名、签名配置、目标 MAC、双 UUID 策略不变。

## 实机证据（2026-12-06）

- 18:31:26 / 18:38:35 / 18:49:34 三次候选 RFCOMM 连接均成功（95/98/262ms）。
- 后两次完整候选探测持续约 12 秒，应用日志 `read_bytes=0 socket_write_bytes=0`。
- 原始 HCI 显示 channel 4 (DLCI 8) SABM/UA 正常，探测期间无非空 RFCOMM 应用载荷。抓包 A/B 分别 6663/7283 包，有历史重叠，均无截短记录。
- 首次配对时已能在 target_bonded=false 下注册监听；双服务发现有效，未收到有效 iAP2 控制会话。
- 660 的 RfcommLinkChannel.runReader 始终 passive=true：出站实验 Socket 也等待对方先发。九音是否期待主动 iAP2 是待验证假设，不能据此认定候选服务一定承载 iAP2。

## 661 变更

- 仅九音目标、明确发现 `ec884348-cd41-40a2-9727-575d50bf1fd3` 后发起的候选会话启用现有引擎的主动初始化，并在初始读取前实际写出 Detect/SYN；原有入站和标准服务行为保持被动。
- 匹配本方 SYN 的有效经典 RFCOMM SYN|ACK 立即排队裸 ACK，不等待保活或业务控制帧。其余解析、同步参数和认证机制不改。
- 记录 `PROTOCOL_PROBE_BEGIN initial_mode=active` 及 `LINK_START mode=active`，原有首读/首写及最终字节数继续保留。12秒探测限制、每轮候选一次、入站让位逻辑保持不变；只在有效控制链路确认后进入业务/认证。
- 四个独立链路测试：被动静默、主动初始输出、双引擎三次握手、无有效应答不提升就绪状态。用 Kotlin/JVM（本机 1.9 编译器 K2/语言2.0，JDK release17）及独立入口执行通过；并非完整 Android Gradle 测试。

## 实机测试（复用660手册）

使用 `D:\platform-tools\adb.exe`，保存路径改为 `D:\HyperCar-Test\661`，标记使用 V661 前缀。先验证 versionName=0.1.0.661/versionCode=10757 和 FULL HCI。档案为「九音 M752（主动握手实验）」。保持车机静止，进入 Apple CarPlay。

优先保留现有配对进行 B 测试：启动监听，然后立即手动连接普通蓝牙；已经连接则标记实际状态。90 秒被动窗结束后等候候选探测实际发生，直到探测结束再观察约 30 秒；连接成功则继续采集后续阶段。不要在 CONNECT_OK 后立刻停止。需要时再重复 A：双方解除配对，未配对时保存目标 MAC 00:88:21:04:58:04，先注册本地服务再手动配对。全部采集完整 Logcat、应用导出日志及各轮独立 Bugreport/HCI。

结果判断：`LINK_START mode=active` + `RFCOMM-IO: first-write-returned` 表示已尝试真实写入；HCI 中非空 UIH 可交叉确认。`first-read` 表示收到数据，但不自动证明 iAP2。`PROTOCOL_CONFIRMED` 才表示控制链路已确认，仍不是 MFi 完成。若 `PROTOCOL_UNCONFIRMED` 且已写入未读到数据，下一轮应研究候选服务实际协议/正常 iPhone 连接基准，而非盲目增加等待或降低认证校验。
