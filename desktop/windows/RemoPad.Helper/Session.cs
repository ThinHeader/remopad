using System.Net;
using System.Net.Sockets;
using System.Text.Json;
using InTheHand.Net.Bluetooth;
using InTheHand.Net.Sockets;

namespace RemoPad.Helper;

sealed class CompanionHost
{
    readonly Action<string> _log;
    readonly IVoiceAsr _voice;
    readonly SynchronizationContext? _ui;
    TcpListener? _tcp;
    BluetoothListener? _spp;
    int _seq = 1;
    string _voiceDisplay = "";
    long _voiceInjectAt;

    public CompanionHost(Action<string> log)
    {
        _log = log;
        _ui = SynchronizationContext.Current;
        _voice = new VoskSpeechAsr(log);
    }

    public void Start()
    {
        _tcp = new TcpListener(IPAddress.Any, Protocol.TcpPort);
        _tcp.Start();
        _log($"局域网已监听 0.0.0.0:{Protocol.TcpPort}");
        Task.Run(AcceptTcp);
        try
        {
            _spp = new BluetoothListener(BluetoothService.SerialPort);
            _spp.Start();
            _log("蓝牙 SPP 已监听（标准串口 UUID）");
            Task.Run(AcceptSpp);
        }
        catch (Exception error)
        {
            _log("蓝牙 SPP 未能启动，仍可用局域网。" + error.Message);
        }
    }

    async Task AcceptTcp()
    {
        while (_tcp != null)
        {
            TcpClient client;
            try { client = await _tcp.AcceptTcpClientAsync(); }
            catch { return; }
            _ = Task.Run(() => Serve(client.GetStream(), "TCP " + client.Client.RemoteEndPoint));
        }
    }

    void AcceptSpp()
    {
        while (_spp != null)
        {
            BluetoothClient client;
            try { client = _spp.AcceptBluetoothClient(); }
            catch { return; }
            _ = Task.Run(() => Serve(client.GetStream(), "SPP"));
        }
    }

    void Serve(Stream stream, string label)
    {
        _log("已连接 " + label);
        var buffer = new FrameBuffer();
        var chunk = new byte[8192];
        try
        {
            int n;
            while ((n = stream.Read(chunk, 0, chunk.Length)) > 0)
            {
                foreach (var json in buffer.Append(chunk, n))
                    Handle(stream, Protocol.Parse(json));
            }
        }
        catch (Exception error)
        {
            _log("连接结束：" + error.Message);
        }
        _log("已断开 " + label);
    }

    void Handle(Stream stream, Dictionary<string, JsonElement> msg)
    {
        var type = Str(msg, "t");
        switch (type)
        {
            case "hello":
                Reply(stream, new { v = 1, t = "hello", id = Next(), ts = Now(), role = "helper", appVer = "0.1.0", caps = "key,mouse,text,voice-pcm,voice-pcm-stream" });
                break;
            case "hb":
                Reply(stream, new { v = 1, t = "hb", id = Next(), ts = Now(), @ref = Str(msg, "id") });
                break;
            case "mode":
                _log("模式 " + Str(msg, "mode"));
                break;
            case "key":
                InputInjector.Key(Str(msg, "code"), Str(msg, "action") != "up");
                break;
            case "mouse":
                InputInjector.Mouse(Str(msg, "action"), Num(msg, "dx"), Num(msg, "dy"), Str(msg, "btn"), Num(msg, "wheel"));
                break;
            case "text":
                InputInjector.Text(Str(msg, "text"));
                break;
            case "voice":
                Voice(stream, msg);
                break;
        }
    }

    void Voice(Stream stream, Dictionary<string, JsonElement> msg)
    {
        var phase = Str(msg, "phase");
        try
        {
            if (phase == "start")
            {
                _voiceDisplay = "";
                _voiceInjectAt = 0;
                _voice.Start();
            }
            else if (phase == "pcm" && msg.TryGetValue("b64", out var b64))
            {
                var (committed, partial) = _voice.PushPcm(Convert.FromBase64String(b64.GetString() ?? ""));
                InjectHypothesis(committed + partial, immediate: false);
            }
            else if (phase == "stop")
            {
                var text = _voice.Stop();
                if (string.IsNullOrWhiteSpace(text))
                    throw new InvalidOperationException("未能识别出文字");
                InjectHypothesis(text, immediate: true);
                Reply(stream, new { v = 1, t = "voice", id = Next(), ts = Now(), phase = "final", text });
            }
        }
        catch (Exception error)
        {
            try { InjectHypothesis("", immediate: true); } catch { /* ignore inject rollback */ }
            _log("voice 失败：" + error.Message);
            Reply(stream, new
            {
                v = 1,
                t = "err",
                id = Next(),
                ts = Now(),
                code = "asr",
                msg = error.Message,
            });
        }
    }

    void InjectHypothesis(string next, bool immediate)
    {
        next ??= "";
        if (next == _voiceDisplay)
            return;
        var now = Environment.TickCount64;
        if (!immediate && now - _voiceInjectAt < 60)
            return;

        void Apply()
        {
            var (backspaces, typed) = InputInjector.Replace(_voiceDisplay, next);
            if (backspaces > 0 || typed > 0)
                _log($"inject replace backspace={backspaces} typed={typed}");
            _voiceDisplay = next;
            _voiceInjectAt = Environment.TickCount64;
        }

        if (_ui == null || SynchronizationContext.Current == _ui)
            Apply();
        else
            _ui.Send(_ => Apply(), null);
    }

    void Reply(Stream stream, object body)
    {
        var bytes = Protocol.Encode(body);
        lock (stream) stream.Write(bytes);
    }

    static string Str(Dictionary<string, JsonElement> msg, string key) =>
        msg.TryGetValue(key, out var value) ? value.ToString().Trim('"') : "";

    static int Num(Dictionary<string, JsonElement> msg, string key) =>
        msg.TryGetValue(key, out var value) && value.TryGetInt32(out var n) ? n : 0;

    string Next() => Interlocked.Increment(ref _seq).ToString();
    static long Now() => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
}
