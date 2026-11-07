# RemoPad Helper（Windows 10 / 11）

托盘程序。手机用蓝牙 SPP 或同一 Wi-Fi 的 TCP 把键鼠和麦克风 PCM 发过来，本机用 `SendInput` 注入。语音用本机离线 Vosk，不在手机上识别。

需要 [.NET 8 SDK](https://dotnet.microsoft.com/download/dotnet/8.0)。在这台目录的上一级打开终端：

```powershell
cd desktop\windows
dotnet publish RemoPad.Helper\RemoPad.Helper.csproj -c Release -r win-x64 --self-contained false
```

运行：

```powershell
.\RemoPad.Helper\bin\Release\net8.0-windows\win-x64\publish\RemoPad.Helper.exe
```

托盘图标出现后：

1. 若 Windows 防火墙询问，允许专用网络。TCP 端口是 **47321**。
2. 蓝牙：先在 Windows 设置里把手机配对成普通蓝牙设备。助手会监听标准 SPP（串口 UUID `00001101-0000-1000-8000-00805F9B34FB`）。手机选「电脑」，点已配对的这台电脑的名称。
3. 局域网备用：手机和电脑同一 Wi-Fi。手机「详情」里填电脑的局域网 IP，端口 47321，点「局域网」。二维码还没有做。
4. 打开记事本并点一下它。手机键盘按键应出现在记事本里；触控板移动鼠标。按住说话时，PCM 流到这台助手，由 Vosk 识别后打进当前焦点。
5. 语音模型不要放进 git。下载后放到 `%LOCALAPPDATA%\RemoPad\models\`（或 exe 旁的 `models\`）：
   - 中文：`vosk-model-small-cn-0.22`（或 `vosk-model-cn-0.22`、`vosk-model-cn-kaldi-multicn-0.15`）
   - 英文可选：`vosk-model-small-en-us-0.15`
   官方包：https://alphacephei.com/vosk/models 。解压后目录名要和上面一致。没有模型时键鼠仍可用，语音会提示未找到模型。

高权限窗口（管理员）可能收不到模拟按键。先对普通窗口（记事本）测试。

这个仓库在 Linux 上编不出 Windows exe。请在 Windows 上按上面的命令发布。
