# 九音 M752 五阶段诊断版（0.1.0.657）

> 本文保留为基线记录。0.1.0.659 测试流程见 [手动蓝牙优先实验版](JIUYIN_0659_TEST.md)。

## 版本与范围

- 基线：用户提供的 `HyperCar-Meizu-main.zip`，0.1.0.656 / 10752。
- 当前：0.1.0.657 / 10753；`applicationId` 和 `namespace` 均保留 `io.github.hypercar`。
- 新增内置档案 `jiuyin_m752`，显示名「九音 M752（五阶段诊断）」，位于摩托车分类，未实测。M752BT 是蓝牙设备名，不代表已确认主板型号。
- 此档案沿用原通用协议配置（包括原有认证检查），保留 HFP/A2DP、允许主动与被动 iAP2、保留 AirPlay 音频能力，必须指定已配对目标；不受远程同 ID 档案覆盖。
- SDP 针对所选设备，即使显式指定也查询；首次及缓存过期后最多等待 8 秒，结果缓存 30 秒，取消时提前结束。未确认服务不阻止对选定设备按原有安全 RFCOMM 路径试连。不新增私有通道扫描、伪造认证或降低安全校验。
- 原有其他档案、Rust 核心、签名 Secrets、CI、编码器、包名和应用名称不变。原版的通知、音频及电话功能没有在此次改造中扩展。

## 测试流程（停车状态）

1. 先下载 Actions 生成的 0.1.0.657 APK，确认与已装自编译版使用同一 JKS。保持原包名可直接覆盖安装；不同签名不能覆盖，切勿为测试随意清除数据。
2. 关闭 iPhone 自动连接及其他车联发送端。手机和九音在系统蓝牙设置中配对。
3. HyperCar 设置 → 我的车机 → 摩托车 → 九音 M752（五阶段诊断）。目标车机选 `M752BT_206e238b`（或设备实际名称），不得选自动/其他蓝牙设备。自绘 UI；Shizuku 正常；暂时关闭自动连接。
4. 开启诊断页日志记录；导出旧日志备份后清空显示日志（原落盘历史可能仍存在，按 attempt、时间和 profile 区分）。车机保持 CarPlay 标签。开始连接；一次观察约 2–3 分钟。若成功，先测试画面和声音，记录真实车机状态。若出现配对请求，仅确认自己的设备。
5. 停止后在诊断页导出完整 TXT，核对 `profile=jiuyin_m752 remote=false`、`JY-DIAG`、`JY_SUMMARY`。尽量提供同一轮车机显示照片。不得将签名、证书私钥、密码或原始个人信息公开。

## 结构化日志判读

所有新增事件形如 `JY-DIAG attempt=12 phase=2 event=SDP_RESULT ...`，原有日志保留。`attempt=0` 表示待机或未归属当前测试轮，不计入本轮摘要。摘要为轮内曾观察到的证据，不代表此刻仍连接；false 表示未记录该证据，不一定意味着该能力不存在。

| 阶段 | 新增事件（举例） | 判读 |
| --- | --- | --- |
| 1 车机识别手机服务 | PREFLIGHT / LOCAL_ADAPTER / LOCAL_SDP_REGISTERED / MARKER / LISTENER_HEALTH / INBOUND_OBSERVED | 本地 SDP/EIR 注册不等于九音发现；目标入站是对端实际建立 Socket 的证据，但不能证明其查询顺序。必要时采集自有设备 HCI 日志。 |
| 2 手机发现车机 iAP2 | TARGET_NOT_BONDED / UUID_CACHE / SDP_QUERY / SDP_RESULT / SDP_EVIDENCE / CACHED_PROBE / TARGET_PROBE | 区分 present、absent、unknown、timeout、not-started、cancelled，区分缓存与本次 Android ACTION_UUID 回调。回调不保证是实时对端广播，缺失不能证明车机无服务。 |
| 3 RFCOMM | SOCKET_CREATE / CONNECT_START / CREATE_FAILED / CONNECT_FAILED / CONNECT_CANCELLED / CONNECT_OK / INBOUND_SOCKET / INBOUND_REJECTED / SESSION_ADMITTED | 安全 Socket 创建与 connect() 分开记录；异常类型、可取得的 BluetoothSocketException.errorCode、错误消息、耗时，入站与出站分开。Socket 成功不等于 iAP2 认证。 |
| 4 iAP2 | SESSION_BEGIN / PHASE / LINK_READY / IDENTIFICATION_ACCEPTED_LOCAL / CERT_CHAIN_VERIFIED / ACCESSORY_SIGNATURE_VERIFIED / AUTH_LOCAL_COMPLETE / SESSION_EXCEPTION / SESSION_END | 原有 HS#、LINK、TX、RX、MFi 日志继续记录；新日志记录本地认证结果和协商阶段，不伪造对端确认。 |
| 5 Wi-Fi/AirPlay/视频音频 | ENDPOINT_REPORT / WAIT_STATUS / WIFI_JOIN_BEGIN / WIFI_JOIN_RESULT / MDNS_INITIAL / MDNS_REDISCOVERY / AIRPLAY_TCP_BEGIN / AIRPLAY_TCP_RESULT / AIRPLAY_SOCKET_HANDOFF / AIRPLAY_PAIR_SETUP_OK / AIRPLAY_PAIR_VERIFY_OK / AIRPLAY_SESSION_SETUP_OK / AIRPLAY_RECORD_OK / RTSP_ERROR / ACTIVATION / PIPELINE / UI_SOURCE / AUDIO_STATE / ENGINE_STATE | 区分凭据存在、IP/端口、Wi-Fi 绑定、发现、TCP、配对验证、RECORD、屏幕资源、视频帧写出、音频通道及包数。视频写出/音频包存在不等于车机实际显示/出声。 |

新增事件不记录 Wi-Fi 密码、公钥内容或原始音视频数据。原有日志包含设备名、MAC、SSID、IP 等诊断信息，请勿公开传播原始导出。媒体状态按变化和既有上限记录，不逐帧写日志。系统蓝牙栈未上报的 SDP/EIR 行为不能由应用日志确认。

## 编译与验证

本地可独立编译诊断汇总类和 ConnectionDiagnostics（用最小 RfcommStamp 声明隔离 Android 依赖），已运行断言验证旧轮隔离、停止后拒绝事件、无证据不推断成功、媒体状态及非九音档案不加摘要。新增 JUnit 测试用于 GitHub Actions；原有两个测试的预期仅因新增本地档案调整。全部改动 Kotlin 文件已通过 PSI 语法解析。当前环境缺少 Android SDK/NDK/Rust/Gradle，Gradle Wrapper 下载因 services.gradle.org DNS 失败，故**未完成 APK 构建、完整单元测试或真机测试**。

在已有 Fork 的 0.1.0.656 干净工作树应用配套补丁，或用完整源码包中的对应文件覆盖；原有签名 Secrets 和 `.github/workflows/android-ci.yml` 不变。推送一个普通提交（不要加 `[skip ci]` 或 `[release]`）触发 Build Release APK。需要确认 assembleRelease、testDebugUnitTest 均成功后下载 Artifacts。
