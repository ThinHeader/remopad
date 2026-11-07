# RemoPad Companion frames

Phone and `desktop/windows` both speak this. Classic Bluetooth SPP (UUID `00001101-0000-1000-8000-00805F9B34FB`) is the primary transport. TCP port **47321** is the same-Wi-Fi fallback. QR pairing is not in this slice.

```
[uint32 big-endian length][utf-8 JSON object]
```

Every object includes:

| Field | Meaning |
| --- | --- |
| `v` | `1` |
| `t` | `hello`, `ack`, `err`, `hb`, `mode`, `key`, `mouse`, `text`, `voice` |
| `id` | decimal string, unique per sender |
| `ts` | unix milliseconds |

`key`: `action` `down` or `up`, `code` (`up`, `enter`, `shift`, `usage:30`, …), `mods` HID modifier bits.

`mouse`: `action` `move`, `down`, `up`, or `wheel`; `dx`, `dy`, `btn` (`left`/`right`/`middle`), `wheel`.

`voice`: `phase` `start`, `pcm`, or `stop`. PCM is 16 kHz mono signed 16-bit little-endian, base64 in `b64`. The helper runs Windows speech and injects text. The phone does not run SpeechRecognizer.

`mode`: `remote`, `keyboard`, or `trackpad`. Does not reconnect.

A binary mouse frame is intentionally not in this slice.
