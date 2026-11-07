# RemoPad

PC input uses Companion: the phone sends keys, mouse, and microphone PCM to RemoPad Helper on Windows. The helper injects input and runs Windows speech. Bluetooth SPP is the main link; TCP port 47321 is the same-Wi-Fi fallback. HID stays available for a TV and is not registered while Companion is selected. See `protocol/README.md` and `desktop/windows/README.md`.

Android lab that turns a phone into a Bluetooth HID peripheral. Phase 1 is this native Kotlin app. Remote Control is the primary profile, aimed at Xiaomi and Redmi TVs. Keyboard is a second profile: a standard HID keyboard any host can pair, including a television, a set-top box, or a Windows or Mac computer.

This is interoperability with the public Bluetooth HID and USB HID usage tables. It is not an official Xiaomi remote, and it does not set a vendor id or a product id. `BluetoothHidDeviceAppSdpSettings` has no field for either.

## Defaults

No exact television, box, or handset model is required. The lab builds and pairs with these assumptions. Edit them in place; do not wait for a model number.

| | Default | Where to change it |
| --- | --- | --- |
| Remote host | Xiaomi or Redmi TV or set-top box. Model: **TBD** | `LabDefaults.HOST_FAMILY`, `LabDefaults.HOST_MODEL` |
| Remote pairing note | Home+Menu for about 5 seconds, then follow the TV | `LabDefaults.REMOTE_HOST_NOTE` |
| Keyboard hosts | Any HID keyboard host: TV, set-top box, Windows, Mac | `LabDefaults.KEYBOARD_HOST_NOTE` |
| Trackpad | Standard HID mouse, landscape pad, left/right click, scroll. Same hosts. | `HidIdentity.TRACKPAD_SDP_NAME` |
| SDP name | `RemoPad` for remote, keyboard, and trackpad | `HidIdentity.SDP_NAME` |
| Test phone | Android 9 or newer (minSdk 28), mainstream | `app/build.gradle.kts` `minSdk` |
| Infrared | Out of scope. Bluetooth HID only | — |

The pairing card reads the two notes from `LabDefaults`, so a different set's menu text is a one-line edit and a rebuild. SDP names stay neutral unless a pairing experiment needs another label.

## Profiles

| | Remote (primary) | Keyboard |
| --- | --- | --- |
| SDP name | `RemoPad Remote` | `RemoPad` |
| Subclass | `SUBCLASS2_REMOTE_CONTROL` | `SUBCLASS1_KEYBOARD` |
| Descriptor | Keyboard page `0x07` (report id 1) and Consumer page `0x0C` (report id 2) | Keyboard page `0x07` only, no report id |
| Hosts | Xiaomi / Redmi TV or box that accepts a HID remote | Any host that accepts a Bluetooth keyboard: TV, set-top box, Windows, Mac |
| Keys | D-pad, OK, Back, Home, Menu, volume, Power (unconfirmed). Voice and Custom are on the pad and do not send HID. Scene chips: 电视 / 抖音 / AI share one map in this lab. | Landscape 87-key TKL, no numpad |

Android allows one HID device registration at a time, and it cannot swap the report descriptor on a live session. RemoPad therefore publishes one record named `RemoPad` that already contains the keyboard, consumer, and mouse reports. Switching the on-screen mode does not unregister. A computer paired with an older build, when each mode had its own name, must be forgotten once and paired again as `RemoPad`. After that, mode switches stay on the same bond.

Usage IDs are documented in `hid-core` from USB HID Usage Tables 1.22 (Keyboard/Keypad page 0x07, Consumer page 0x0C). Power uses Consumer Power `0x30` and is marked unconfirmed. Back defaults to AC Back `0x0224`; `HidKeyMap.DEFAULT_BACK` can be switched to Keyboard Escape `0x29` if a set ignores AC Back. Do not send both in one tap.

## Open and build

Requirements: Android Studio current stable (AGP 9.5), JDK 17 or newer, Android SDK Platform 37.

1. Open the repository root. This root is the Android Studio project.
2. Let Gradle sync. Install Android SDK Platform 37 and build-tools if Studio asks.
3. Run the `app` configuration, or from the root:

```bash
./gradlew :hid-core:test :app:assembleDebug
```

Debug APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

A smaller debug build for installing on an arm64 phone (minified, resources shrunk, `arm64-v8a` only):

```bash
./gradlew :app:assembleSlim
```

```text
app/build/outputs/apk/slim/app-slim.apk
```

`hid-core` is plain Kotlin. Its tests do not need the Android SDK. The `app` module does.

## Install

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

An emulator without the HID Device profile can install the UI and will show the missing-profile error. Pairing has to be done on a phone whose stack exposes `BluetoothHidDevice`.

## Permissions

On first launch the app explains the permissions, then opens the system dialog.

- Bluetooth connect and advertise are required (API 31+). Android 9–11 uses the older install-time Bluetooth permissions.
- Nearby-device scan is requested and declared with `neverForLocation`. The app does not scan and does not read location. Declining scan does not block registration.
- Notifications keep the foreground-service notice visible on API 33+.
- The microphone is requested when you hold 按住说话. Dictation uses the system recognizer (offline first, then the system speech sheet). RemoPad does not add an INTERNET permission and does not implement Xiaomi's private remote microphone protocol.

There is no `INTERNET` permission. Reports stay on the phone.

## Why the foreground service exists

`BluetoothHidDevice.registerApp` drops the registration when Android treats the app as background, and while this app is registered the system HID host role on this phone is disabled. The connected-device foreground service holds a notification so the process is not cached the moment the activity is covered. Leave the notification up while you use the phone as a remote or keyboard. Stop ends the registration.

## Pair and test: Remote (primary)

1. Grant permissions. Wait until the status line says `Registered`.
2. On the TV, open Bluetooth pairing. On many Xiaomi and Redmi sets the physical remote enters that mode if you hold Home and Menu together for about 5 seconds. The on-screen steps win if they differ.
3. Accept the discoverable prompt and choose **RemoPad Remote** on the TV. Remove an older bond of this phone first; the host otherwise keeps the previous descriptor and the phone's own Bluetooth name.
4. If the TV does not connect by itself, tap **Connect** next to it under Paired hosts.
5. Check D-pad, OK, Back, Home, volume up, and volume down against a focused screen on the TV.
6. Press Power only as a probe. Record whether the TV does anything. The mapping is unconfirmed.
7. Read the status line. The third field is local milliseconds from the press until `sendReport` returns. The target is under 100 ms. It is not the delay you see on the TV.
8. Leave the app. The notification should stay, and the status should still be registered when you come back.
9. Confirm logcat in a release build does not include the key name. Debug builds log the key locally only.

## Pair and test: Keyboard

Keyboard mode locks the phone to landscape and shows an 87-key tenkeyless board: Escape, F1–F12, the navigation cluster, and the full typing block with Ctrl, Shift, Alt, and Win. There is no number pad. Modifiers are held, not latched. Switching back to Remote returns the phone to portrait. The profile is still a standard HID keyboard for a television, a set-top box, or a Windows or Mac computer.

Run it against each host you care about. The steps are the same; only the host's Bluetooth menu changes.

1. On the host, remove the phone if it was paired before HID registration. Windows lists the phone's own Bluetooth name (a smartphone icon), not the HID service name.
2. Switch to **Keyboard**. Status should say `HID 已注册，等待主机`. Android then shows the system discoverable dialog. **Allow it.** Duration is capped at 300 seconds. If a second dialog appears, allow that too: on Redmi, changing the Bluetooth name drops discoverable mode, so the app asks again after the rename.
3. Read the card. It shows the exact name Windows Add Device can list (the adapter name). That is **RemoPad** only if the rename stuck. The HID service name is not what Windows searches for.
4. On the host, add a Bluetooth device. If **RemoPad** is listed, pick it. If only the phone name is listed, pair that entry while the phone still says HID registered, then check that the phone becomes `HID 已连接`. If the list is empty, the phone is not discoverable: tap **刷新可发现** and allow the dialog. A phone that is already paired does not show up under Add Device; remove it in Windows first.
5. Tap **Connect** here if the host pairs but keys do not arrive.
6. Focus a text field (TV search, box search, or a document on a computer). Type letters, Shift for a capital, Space, Enter, and Backspace. Arrows should move a caret or a focus ring when the host treats them as keyboard arrows.
7. Read the same latency field. Target remains under 100 ms on the phone side.

If Windows never shows RemoPad: remove any existing phone bond, tap **刷新可发现**, accept the system dialog, and pair whatever name the in-app card prints. Stay on the HID registered screen while pairing. HyperOS often blocks `BluetoothAdapter.setName` or turns discoverable mode back off when the name changes (seen on Redmi). Many other Xiaomi builds remove the HID Device profile entirely; those never reach HID registered. This phone reached registered, so the profile is present and the gap is the inquiry name or discoverable mode. The card turns red when the rename failed or the scan mode stayed hidden after you allowed the dialog.

Host menus:

- **Television.** Bluetooth or accessories, then add a keyboard. The Home+Menu gesture on a Xiaomi remote is how that remote enters pairing; it is not required for a keyboard the TV is adding itself. Some TVs only navigate their launcher from consumer-control usages. Use Remote mode for that. Keyboard mode is for hosts that accept a keyboard, including text fields.
- **Set-top box.** Same Bluetooth add-a-keyboard flow as the television. Forget an older RemoPad bond first if you switched profiles.
- **Windows.** Settings → Bluetooth & devices → Add device → Bluetooth → RemoPad. Remove the phone name first if it is already listed as a smartphone. Type into Notepad. Switching 遥控 / 键盘 / 触控板 does not require deleting that bond.
- **Mac.** System Settings → Bluetooth → RemoPad. Type into TextEdit.

Hold **按住说话** and release to end. A short tap only shows that hint. Speech is the phone's system recognizer, not Xiaomi's private remote microphone link. Recognized text is always shown. It is typed as HID keys only while the status is HID connected; otherwise the line says the text is waiting for HID. Latin is typed directly. Chinese is sent as a Windows Alt+hex sequence and is also shown on the phone. Trackpad has no keyboard report, so dictation asks you to switch mode.

Keyboard and trackpad are landscape. The “请横持手机” badge appears only when the phone is not landscape. The top bar is one row: mode, HID status, and hold-to-talk.

While RemoPad is registered, Android turns off the HID host role on this phone. The host has to be another device.

## Checklist

Remote, on a Xiaomi or Redmi TV or box (exact model not required):

- [ ] Status reaches Registered, then Connected
- [ ] The TV lists the name RemoPad
- [ ] Up, down, left, right, OK, Back, Home, volume up, volume down
- [ ] Power result written down (expected to be unconfirmed)
- [ ] Local latency shown, and under 100 ms for a successful send
- [ ] Notification remains after leaving the app, and registration survives
- [ ] Bluetooth off, permission denied, and a phone with no HID Device profile each show a readable error

Keyboard, one pass per host category:

- [ ] Television: pair as RemoPad, type into a text field, Enter, Backspace, arrows
- [ ] Set-top box: the same
- [ ] Windows or Mac: the same, into a text document
- [ ] After switching from Remote, the host was forgotten and paired again
- [ ] Shift sends a capital (Left Shift modifier, same letter usage)
- [ ] Local latency shown on the same status line

## OEM caveats

The test phone is any mainstream handset on Android 9 or newer. `minSdk` is 28. A specific phone model is not required.

- Some builders remove the HID Device profile. That includes some Xiaomi, Redmi, Huawei, and other skins, not only one brand. If `getProfileProxy(HID_DEVICE)` never connects, the screen says the profile is missing. Try a second phone, preferably a different brand.
- An emulator can install the APK and show that error. Pairing needs a phone whose stack still exposes `BluetoothHidDevice`.
- Only one app can be the HID device. While it is, this phone's HID host service is off, so a keyboard dongle on the same phone will not attach.
- Only one app can be the HID device. While it is, this phone's HID host service is off, so a keyboard dongle on the same phone will not attach.
- A host that stored the remote descriptor will not suddenly speak the keyboard descriptor. Forget and pair.
- The public API cannot spoof a vendor id or product id. A TV may show a generic device. That is expected.
- Consumer Power and any "select" usage other than Keyboard Enter are not promised. Enter is usage `0x28`.
- The local latency target is not glass-to-glass. Airtime and the host's frame time are extra. A camera is the way to measure that.
- Infrared is out of scope. This lab is Xiaomi and Redmi Bluetooth HID only, plus the standard keyboard profile for a TV, box, or computer. There is no IR blaster path and no all-brand code library.
- This build does not speak Xiaomi's private voice path and does not claim certification.

## Layout

```text
hid-core/     usages, both descriptors, report encoder, latency math
app/          BluetoothHidDevice service, foreground notification, UI
docs/phase0-hid-mvp.md
ARCHITECTURE.md
```

Phase 0 is the feasibility note. This tree is the native lab that note called `android_lab`, placed at the repository root so Android Studio opens it directly.

## License

Apache 2.0. See [LICENSE](LICENSE).
