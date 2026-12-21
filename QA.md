# RangeLab v0.4.0 on Windows

70 checks passed (simulated Bluetooth and audio callbacks, output selection and range aggregation). The APK uses the same development certificate as v0.3.2. Signature schemes v2 and v3 and alignment verified. No measurement on a physical headset or sensor.

SHA-256 9156e9983e9d75743248ac96af39725c2d304bd5456880c91f31e536e2a735f6

# RangeLab v0.3.2 on Windows

58 simulated checks passed. Development APK signed with the v0.3.1 key. No physical Android or range test yet.

SHA-256 200af194314658dff70fb7b095c6ef775abb0adac6b800885f881244bd564b63

# RangeLab v0.3.1 on Windows

53 simulated checks passed. APK signature and alignment verified. Radio and audio behavior on a physical phone remain untested.

SHA-256 55c47c92711fce726b1e8ee30f5fafdbb6a1d266f2e886c68deb589d0bb32550

# RangeLab v0.3 QA record

## Verified in the cloud build environment

- Official Android SDK Platform 35 revision 2 and Build Tools 34.0.0 archive SHA-1 matched the publisher repository metadata. ECJ 3.37.0 SHA-1 matched its Maven metadata.
- All production Android Java files compiled against the API 35 SDK, Android resources linked and D8 produced valid classes.dex.
- APK alignment check passed. apksigner verify reported genuine v2 and v3 package signatures from a development certificate.
- Android package inspector confirmed name me.kamrandev.rangelab, version 0.3.0, minimum API 26, target API 35, and launchable MainActivity.
- Manifest permissions: BLUETOOTH (through API 30) and BLUETOOTH_CONNECT. No network permission.
- 50 core checks passed using actual Core, AudioProbe and BleProbe code with local simulated callback implementations. Tests include wrong-route mute, route-change stop, focus loss, timer expiry, timeout, stale callback exclusion, requested versus actual PHY, unsupported Coded mode, missing RSSI, disconnection cleanup CSV validation, and adaptive hysteresis, cooldown, missing readings, unsupported radios, mode readback, and reset after disconnect.
- 2 analysis tests passed. The original test WAV was checked as 24 kHz, mono, PCM16, 120 seconds.
- APK SHA-256: 613433a8568fd224e94b231a279bfca40f93e7c1d0bba1f0a206fbf6b5c0e1ad

- The pinned toolchain bootstrap and fresh staged build scripts ran locally. GitHub Actions configuration is ready; hosted CI has not been executed.

## Pending

- Install and cold launch on an Android phone, then validate native layout across real screen sizes. No Android emulator or handset was available in the cloud build environment.
- Verify actual routing on an A2DP accessory and, if available, an LE Audio accessory. Test play/stop, timer, focus interruption, rerouting and foreground exit. Verify CSV persistence and file picker.
- On a compatible paired GATT device, compare 1M and Coded with real TX/RX readbacks. Repeat with an unsupported device.
- Run the measured field test with repeated trials. There are no actual 500 m results or guaranteed range extensions.
