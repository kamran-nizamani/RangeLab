# RangeLab v0.4.0 — Bluetooth listening and data-link research

Developer: Kamran Khan. Android 8.0 (API 26) or newer. Target Android 15 (API 35).
[Download RangeLab-v0.4.0.apk](releases/RangeLab-v0.4.0.apk) · [Verify SHA-256](releases/SHA256SUMS)

The target of 500 m is experimental and there is no measured range gain yet.

Adaptive BLE now restarts its signal count after a gap over six seconds or a change in transmit or receive PHY. The published APK uses the same development certificate as v0.3.1. Export your test results before uninstalling a previous version if Android refuses the update.

## Pairing and range

On Android 12 or newer, tap **Find & pair**, allow Nearby devices and select your device in pairing mode. Confirm Android's pairing prompt. Already paired? Use Bluetooth settings to connect it for media. Android 8–11 use system pairing. There is no background scan. Some accessories are discoverable only through manufacturer apps or system settings.

Select **Audio walk** for headsets or speakers. In BLE lab, devices reporting an audio class or a common audio name now get a choice of audio testing or an explicit data connection. This is a hint, not proof of a device's capabilities.

Use measured markers starting near the phone. Logbook separates audio observations by output name and phone position. It displays the farthest user-reported clear marker and nearest interruption. A repeatable observation needs at least three clear results at a marker closer than any recorded loss in the same group. Repeat mixed results, and avoid comparing different environments or devices with the same name. No range is inferred from signal strength or an empty log.

## Connection fixes

Audio walk refreshes the output list after pairing and waits up to six seconds for the selected Bluetooth route. If explicit output selection fails, playback stays muted until Android reports that exact device. In BLE lab, distance is optional. A missing PHY readback allows signal monitoring with mode unknown. Transient RSSI rejections get two retries. Logbook shows the latest BLE sample.

## Phone test — Roman Urdu

1. APK apne Android phone mein download karke open karein. Android ki installation permission sirf apne trusted file manager/browser ke liye allow karein. Test ke baad use off kar sakte hain. APK ka SHA-256 QA.md mein diya gaya hai.
2. Bluetooth settings se earbuds/speaker pair karein. Internet aur Wi-Fi ki zaroorat nahi. RangeLab kholein, Audio walk mein Refresh outputs dabayein aur apna device select karein.
3. Volume low rakhein. Mehfooz aur clear jagah mein 5, 10, 20 m ke distance pehle naap lein. Phone table par rakh kar 2 minute ya 5 minute ka test start karein.
4. Paas se confirm karein ke awaaz earbuds mein hai. Har 4 second mein aik double chime hogi. Pehle marker tak jayein, 20 seconds sunain, phir wapas aaein. Jahan pehli baar awaaz skip ho, woh distance note karein.
5. Stop and record karein. Listening result aur measured distance enter karein. Har marker par teen dafa repeat karein. Jahan repeatable failure ho wahan ruk jaein. Usi position ki jagah phone thora uncha karke experiment repeat karein.
6. Logbook se Export CSV karein. Data research ke liye istemal hoga. Test ke dauran app foreground mein rakhna zaroori hai.

## Adaptive BLE optimization (v0.4.0)

A new opt-in controller policy operates only on the paired BLE GATT data link of compatible devices.

| Observed signal | Action |
|---|---|
| Three consecutive valid readings at or below −80 dBm | Request Coded PHY, then verify actual TX/RX |
| Five consecutive valid readings at or above −62 dBm with Coded in both directions | Request 1M |
| Missing readings or unknown PHY | Reset consecutive evidence; send no request |
| After a mode request | Wait at least 30 seconds before another automatic request |

Turn adaptive mode off to run controlled fixed-mode experiments. These are initial research thresholds, not calibrated guarantees. Repeated Coded requests still depend on both controllers; failure does not change the claim. CSV records adaptive decisions, requested and observed PHY, and valid/missing readings. **This policy does not change A2DP or LE Audio radio settings.** Reconnecting requires another deliberate user action.

## BLE experiment

This is separate from the music link. Use a paired peripheral that exposes a BLE GATT connection. A dual-mode earbud may expose a data connection unrelated to its audio transport.

- Grant Nearby devices permission if needed and select a listed peer. Enter the measured distance and a label for the pair. Do not move the devices during a recorded fixed-distance session.
- Press Connect data link, read its current PHY, then request 1M. Collect at least 30 valid samples. Request Coded and wait for both TX and RX to display Coded. Collect a comparable interval.
- Alternate the order during different trials. If the request is unmet or readings fail, record the actual result. Disconnect to end the session. Export before comparing distances.
- Reconnect at a nearer marker if the link fails. Keep the same device pair, orientation, distance, surroundings and battery conditions during the comparison.
- The displayed RSSI is a measured link property. It is not a distance estimate. The app requests S=8 but Android PHY readback cannot prove the coding factor. Data connection improvement cannot establish audio improvement.

Run `python3 analyze.py RangeLab-results.csv` to print grouped audio results and median valid BLE RSSI by actual/requested mode. This does not infer range from signal. A marker with three clear trials is preliminary evidence only. The offline analyzer requires the RangeLab export columns, finite measured distances from 0 through 10,000 m (a blank BLE marker is allowed), known outcomes, and one audio record per session. Malformed or repeated audio-session records cause a nonzero exit without a partial report. BLE sample identity is the session ID plus elapsed milliseconds, not the wall clock; repeated or conflicting samples, invalid identity fields, or a changed device label or measured marker within one session are rejected. Different sessions may share elapsed values, negotiated PHY can change within a session, and well-formed sample rows may record missing RSSI. Keep original CSVs unchanged and resolve duplicate or conflicting rows before analysis. Three clear observations qualify only below every recorded skip or cut for the same device and position; this is not a range estimate or proof of independent field trials.

## Why the 500 m target is challenging

At the same radio frequency with ideal free-space propagation, increasing separation from 10 m to 500 m adds 20 log10(500/10) = 33.98 dB of path loss (approximately 1/2500 received power). Real obstacles, reflections, transmit/receive capability and antenna orientation change the link budget. Some compatible LE radios can gain robustness using coded transmission, at a cost in data rate. Existing Classic Bluetooth media devices have independent hardware and audio profiles. RangeLab cannot alter their transmitter power or force Coded PHY on their audio stream.

Read the primary references:
- https://www.bluetooth.com/learn-about-bluetooth/key-attributes/range/
- https://www.bluetooth.com/learn-about-bluetooth/feature-enhancements/le-audio/
- https://developer.android.com/reference/android/bluetooth/BluetoothGatt#setPreferredPhy(int,int,int)
- https://developer.android.com/reference/android/bluetooth/BluetoothGatt#readPhy()
- https://developer.android.com/reference/android/media/AudioTrack#getRoutedDevice()
- https://www.itu.int/rec/R-REC-P.525/en

## Implementation

Java, Android SDK, native Activity and views. AudioProbe uses AudioTrack and periodically confirms the selected output. After confirmation, a route change can cause a brief period of phone-speaker fallback before the next check. The user must listen and can discard invalid runs. Scope is foreground-only; a call or leaving the app stops the experiment. The foreground pairing screen uses Bluetooth discovery after a tap. A short address suffix helps distinguish similar nearby devices and is not logged. No microphone, network or location permissions are requested.

BLE uses public GATT APIs only. It serializes requests and reads, closes on timed-out operations and ignores stale callbacks. It does not modify GATT characteristics. The CSV log contains local timestamps, test group labels (audio output product name or user-entered BLE label), manually measured distance, end reason, outcomes and observed PHY/RSSI. Names are local and included in the exported CSV; no Bluetooth MAC addresses are recorded. Choose a local file destination in the Android document picker to keep the export offline.

## Reproduce the APK

On Linux, `bash tools/bootstrap-linux.sh && source .toolchain/env.sh` prepares the pinned official artifacts (checksums verified). CI runs the same scripts and uploads a development-signed APK artifact.

The cloud build used official Android SDK Platform 35 revision 2 and Build Tools 34.0.0 for Linux, Eclipse ECJ 3.37.0, OpenJDK 21 and Python 3. Tool archives were verified against the publisher checksum metadata. Install equivalent tools, then in a bash shell set:
```sh
export ANDROID_JAR=/path/to/android-35/android.jar
export BUILD_TOOLS=/path/to/build-tools/34.0.0
export ECJ_JAR=/path/to/ecj-3.37.0.jar
./test.sh
./build.sh
python3 tests/test_analyze.py
```
The APK is created at build/RangeLab-v0.4.0.apk. The build uses AAPT2, ECJ, D8, zipalign and apksigner, with no Gradle dependencies. The script creates a local development keystore when absent. The v0.4.0 APK was built on Windows with the v0.3.1 development certificate. Android requires the same signing key for an in-place update. Fresh CI builds generate separate certificates. Export your results before uninstalling a build with a different signature. Keep your own signing key private for subsequent builds. The included source omits private keys and generated intermediates.

## Verification extent

The v0.4.0 build passed 70 simulated checks. APK signature, alignment and permissions were verified. Physical Bluetooth behavior still needs handset testing. See [QA.md](QA.md).
