# 0.1.0.663 — Jiuyin discovery-first experiment

Base: local 0.1.0.662; no upstream merge. Only the selected Jiuyin profile
changes its manual discoverability preparation. Keep secure RFCOMM, target
filter, 662 ACL cycles, bounded candidate attempts, 90 s quiet window and 12 s
protocol probe. Keep all original authentication checks.

Evidence: 661 A-group full HCI capture shows repeated incoming 111f/1132 SDP
searches but no observed cafe, phone marker or SPP 1101 search in the decoded
target traffic. 661 starts in scan mode 23. 662's existing manual discoverability
preparation waits for an already bonded target. This release lets a valid explicit
MAC request the existing bounded lease before bonding, only after both primary
Wireless iAP and PHONE marker are locally registered. It does not force a scan
mode change if the system is already discoverable; it does not pair or dial an
unbonded target, customize SDP attributes or prove remote recognition.

References (other receiver implementations, not Jiuyin specifications):
- https://jishuzhan.net/article/1929114235602251777
- https://jishuzhan.net/article/1929114969471234050
- https://github.com/ezn24/DroidCar/blob/main/docs/PROTOCOL-NOTES.md
- https://developer.android.com/reference/android/bluetooth/BluetoothAdapter

Test: enable full HCI and continuous logcat before clearing old target pairing.
Keep a valid target MAC, launch HyperCar first, observe LOCAL_DISCOVERY_READINESS
primary_and_phone_marker=true and BT-DISCOVERY. If a system discoverability
confirmation appears, consent. Enter the receiver's CarPlay page / connect-phone
option if available and then pair through normal system Bluetooth. Mark each
manual action. Leave 90 s quiet window intact and observe the full candidate
probe. If it fails, reboot only the receiver, keep HyperCar running, reconnect
ordinary Bluetooth and allow the 662 second probe. Collect an app log, raw logcat
and bugreport. If the receiver does not query cafe, obtain a successful genuine
iPhone reference capture before attempting custom SDP attributes. Do not add a
separate SPP listener as a substitute for a compound SDP record.
