# Architecture

Phase 1 is a single Android app with a pure Kotlin core. Remote Control is the primary HID profile for a Xiaomi or Redmi television or set-top box. The exact model is TBD and is not a blocker; `LabDefaults` holds that assumption and the pairing note, and `HidIdentity` holds the SDP names. Keyboard is a second registration of the same `BluetoothHidDevice` proxy for any host that expects a plain keyboard: a television, a set-top box, or a Windows or Mac computer. Infrared is out of scope.

## Modules

`hid-core` has no Android imports. It holds usage IDs (USB HID Usage Tables 1.22), both report descriptors, the encoders, and the local latency math. Unit tests run on a JVM.

`app` binds `BluetoothHidDevice`, shows the pad, and keeps a foreground service.

## Register, then connect, then send

1. `BluetoothAdapter.getProfileProxy(..., HID_DEVICE)`. If this never arrives, the phone likely has no HID Device profile.
2. `registerApp` with the SDP record for the selected mode.
   - Remote: name `RemoPad`, subclass `SUBCLASS2_REMOTE_CONTROL`, keyboard report id 1 plus consumer report id 2.
   - Keyboard: name `RemoPad Keyboard`, subclass `SUBCLASS1_KEYBOARD`, one keyboard collection, report id 0 because the descriptor has no Report ID item.
3. The host pairs while the phone is discoverable, or the user taps Connect on an already bonded host.
4. A press calls `sendReport`. A release sends the same report id with every byte zero. The status line is the time from the finger-down timestamp to that call returning.

QoS pointers are left null. A bad token rate can make registration fail, and the number on screen is the local call, not an L2CAP promise.

Switching modes releases any held report, unregisters, and registers the other descriptor. Android will not publish both at once. Hosts cache descriptors, so they must forget the bond after a switch.

## Why the service stays in the foreground

The platform unregisters a HID device app that is not in the foreground, and it disables the system HID host role for as long as this app is registered. `HidForegroundService` is a `connectedDevice` foreground service so leaving the activity does not drop the profile. The notification is the user-visible reason that is allowed.

## What is intentionally unfinished

- Power is Consumer `0x30` and marked TBD until a Xiaomi or Redmi set is observed.
- Back can be switched from AC Back `0x0224` to Keyboard Escape `0x29` in one constant. The lab does not send both.
- If a TV ignores the consumer array report, the next experiment is a bitmap consumer collection, then a retest. That is a descriptor change, not a private protocol.
- Keyboard mode is an 87-key TKL (no numpad) and locks the activity to landscape. Remote mode locks portrait. Consumer volume and power stay on the remote profile.
- No voice, no ATVV, no infrared, no VID/PID. The test phone is any Android 9+ handset that still exposes the HID Device profile.

## Next step

After a television, a box, and a computer have each accepted the reports, extract `hid-core` and the `BluetoothHidDevice` runtime into a Flutter plugin `remopad_hid`. The plugin surface is `setMode`, `register`, `connect`, `sendKey`, and `stop`. Keep the press-to-`sendReport` path on the Android side so a Dart hop is not added to the hot path. Flutter UI comes after that, not before.
