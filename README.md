# RemoPad

手机端遥控器 / 87 键键盘 / 触控板。连电脑走 Companion（手机采集，Windows 助手注入并做离线语音）。连电视可选用蓝牙 HID。不是官方小米遥控，不做 ATVV 私有协议。

Phone remote, 87-key keyboard, and trackpad. PCs use Companion: the phone captures input and microphone PCM; the Windows helper injects keys and runs offline speech. A TV can still use Bluetooth HID. This is not an official Xiaomi remote and does not implement ATVV.

## 构建 Android APK / Build the APK

需要 JDK 17 与 Android SDK Platform 37。

```bash
./gradlew :hid-core:test :app:assembleSlim
```

输出：`app/build/outputs/apk/slim/app-slim.apk`（arm64，可调试）。不要把 APK 提交进 git。

## 构建并运行 Windows 助手 / Build the helper

在 Windows 10/11 上安装 [.NET 8 SDK](https://dotnet.microsoft.com/download/dotnet/8.0)：

```powershell
cd desktop\windows
dotnet publish RemoPad.Helper\RemoPad.Helper.csproj -c Release -r win-x64 --self-contained false
.\RemoPad.Helper\bin\Release\net8.0-windows\win-x64\publish\RemoPad.Helper.exe
```

细节见 [desktop/windows/README.md](desktop/windows/README.md)。

## Companion 协议 / Protocol

长度前缀 JSON：`[uint32 大端长度][UTF-8 JSON]`，公共字段 `v` `t` `id` `ts`。类型包括 `hello` `ack` `err` `hb` `mode` `key` `mouse` `text` `voice`。语音帧为 `start` / `pcm` / `stop`，PCM 为 16 kHz 单声道 s16le。主通道是经典蓝牙 SPP，同一 Wi-Fi 的 TCP **47321** 为备用。说明见 [protocol/README.md](protocol/README.md)。

## Vosk 模型 / Vosk models

模型体积大，**不要提交**。在 Windows 本机另下，放到 `%LOCALAPPDATA%\RemoPad\models\`。推荐 `vosk-model-small-cn-0.22`，英文可选 `vosk-model-small-en-us-0.15`。下载页：https://alphacephei.com/vosk/models

## 更多文档 / More docs

| 路径 | 内容 |
| --- | --- |
| [docs/companion-architecture.md](docs/companion-architecture.md) | Companion 架构 |
| [docs/android-lab.md](docs/android-lab.md) | HID 实验说明与配对步骤 |
| [prototype/](prototype/) | 早期 UI 原型（无真实连接） |

---

## 打赏

如果这个项目帮到了你，欢迎请作者喝杯咖啡：

<p align="center"><img src="docs/donate.jpg" alt="微信打赏码" width="280"></p>

## 许可协议

源码公开，禁止商业使用：[CC BY-NC-SA 4.0](LICENSE)（署名-非商业性使用-相同方式共享）。如需商业授权请提 Issue 联系。
