# HyperCar 666 HFP/SDP 专项复核（同版本第二修订）
版本号 0.1.0.666 / 10769。基线：此前生成的 HyperCar-666-source.zip（665 档案回归修复版之后）。
本次仅修改发现状态机、HFP 观察与窗口生命周期，不修改认证、Rust、视频、网络或档案。

## 原始记录
重新读取三个苹果 sysdiagnose 的 bluetoothd-hci-latest.pklg，记录数依次 10991、13749、16735。
第三份包含前两份的历史记录，按其六轮独立 CAFE 查询计数。Android A、B、E bugreport
当前 HCI 记录数 20441、20485、363；B 与 E 的 last 含 A 历史。
解析方式：PacketLogger / btsnoop H4 记录；按 ACL 连接句柄和方向重组 L2CAP；
跟踪信令 CID 与 PSM 1/3；SDP 请求按完整 PDU 匹配 UUID，HFP 在 RFCOMM 负载中
识别 AT 与响应。时间按用户人工记录对齐。未解析全部 RFCOMM 的 FCS、跨 UIH 帧的 AT
文本、Unified Logging tracev3。三份 tar 流完整遍历均在尾部报告 unexpected end of data，
但上述 HCI 文件与 accessoryd-packets 文件均先于该错误成功读取，不能声称全包无损。

## 关键证据
| 第三份诊断包时间 | CGMI 响应帧 | CGMM 响应帧 | CCLK 响应帧 | CAFE 查询帧 | 型号响应到查询 ms |
|---|---:|---:|---:|---:|---:|
|19:14:29.636|3037|3046|3053|3065|29|
|19:19:21.436|5091|5109|5118|5146|68|
|19:24:57.632|7745|7749|7754|7854|142|
|19:25:54.620|8857|8863|8871|8888|412|
|19:37:36.880|12230|12235|12242|12261|51|
|19:41:45.992|14849|14857|14869|14883|476|

六轮 CGMI 均为 Apple Inc.、CGMM 均为 iPhone15,3。
Android A 组（B 当前 HCI 同样含这些帧）：
18967 AT+BRSF=127；18969 +BRSF:879；19013 AT+CGMI；19024 +CGMI: "meizu"；
19037 AT+CGMM；19039 +CGMM: MEIZU 20 Pro；19046 AT+CCLK?；19050 ERROR。
此前 iPhone BRSF=495，CIND 指标顺序与 Android 不同；HFP SDP 0x111F、0x0311=0x002F、
HFP profile version 0x0106 两端一致。Android HFP 与 MAP 的 SDP 查询成功，
但未见九音查询 CAFE。该时序支持设备识别分支假设，不能证明哪个 AT 响应是判据。

AOSP: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/main/android/app/src/com/android/bluetooth/hfp/HeadsetStateMachine.java
processAtCgmi / processAtCgmm 使用 Build.MANUFACTURER / Build.MODEL。
Flyme 的实际响应已由抓包确认；未取得九音接收端程序，未确认其条件分支。
不修改系统属性、不改身份、不跳过认证、不新增主动拨号。

## 修订
- 仅目标真实 HFP_CONNECTED 事件，每个观测 ACL 周期最多增加一次发现重评估；仍受三次请求总额、冷却和有效期限制。
- JY_RECOGNITION: WAIT_TARGET_ACL / WAIT_HFP / HFP_RECENT / HFP_WITHOUT_SESSION。
  10 秒为诊断阈值，不是九音协议超时，不等于证实远端没有 SDP 查询。
- HFP_SYSTEM_IDENTITY 记录本地 Build 字段；实际 AT 响应需 HCI 验证。
- ACL 断开时清除待处理 ACL/HFP 开窗事件；旧窗口在会话开始/停止时结束。
- 将 detached shell 窗口额度扣除延后至确实尝试 start；不把调度期间出现的系统窗口计成请求。
- 新增 3 项回归测试。未运行 Gradle/Kotlin/Android 全量测试（当前环境无工具链）。
