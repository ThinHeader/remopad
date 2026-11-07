using System.Text.Json;
using Vosk;

namespace RemoPad.Helper;

interface IVoiceAsr
{
    void Start();
    (string committed, string partial) PushPcm(byte[] pcm);
    string? Stop();
}

/// <summary>
/// Offline streaming dictation via Vosk. Prefer zh-CN; fall back to en-US.
/// PCM is 16 kHz mono s16le, recognized live as chunks arrive.
/// </summary>
sealed class VoskSpeechAsr : IVoiceAsr
{
    readonly Action<string> _log;
    readonly object _gate = new();
    readonly Model? _zh;
    readonly Model? _en;
    readonly string _readyDetail;
    VoskRecognizer? _zhRec;
    VoskRecognizer? _enRec;
    int _bytes;
    int _chunks;
    string _committed = "";
    string _partial = "";
    string _lastPartialLog = "";
    bool _loggedClean;

    public VoskSpeechAsr(Action<string> log)
    {
        _log = log;
        Vosk.Vosk.SetLogLevel(-1);
        var root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "RemoPad", "models");
        var zhPath = FirstExisting(
            Path.Combine(root, "vosk-model-cn-0.22"),
            Path.Combine(root, "vosk-model-cn-kaldi-multicn-0.15"),
            Path.Combine(root, "vosk-model-small-cn-0.22"),
            Path.Combine(AppContext.BaseDirectory, "models", "vosk-model-cn-0.22"),
            Path.Combine(AppContext.BaseDirectory, "models", "vosk-model-cn-kaldi-multicn-0.15"),
            Path.Combine(AppContext.BaseDirectory, "models", "vosk-model-small-cn-0.22"));
        var enPath = FirstExisting(
            Path.Combine(root, "vosk-model-small-en-us-0.15"),
            Path.Combine(AppContext.BaseDirectory, "models", "vosk-model-small-en-us-0.15"));

        try
        {
            if (zhPath != null)
            {
                _zh = new Model(zhPath);
                _log("已加载 Vosk 中文模型 " + zhPath);
            }
            else
            {
                _log("未找到中文 Vosk 模型（vosk-model-small-cn-0.22）");
            }

            if (enPath != null)
            {
                _en = new Model(enPath);
                _log("已加载 Vosk 英文模型 " + enPath);
            }
            else
            {
                _log("未找到英文 Vosk 模型（vosk-model-small-en-us-0.15）");
            }

            if (_zh == null && _en == null)
            {
                _readyDetail = "";
                _log("识别引擎未就绪：未找到离线语音模型");
                return;
            }

            _readyDetail = "Vosk 离线 " +
                (_zh != null ? "zh-CN" : "") +
                (_zh != null && _en != null ? "+" : "") +
                (_en != null ? "en-US" : "");
            _log("识别引擎就绪 " + _readyDetail);
        }
        catch (Exception error)
        {
            _readyDetail = "";
            _log("Vosk 引擎未能加载：" + error.Message);
        }
    }

    public void Start()
    {
        lock (_gate)
        {
            ResetRecognizers();
            if (_zh != null)
            {
                _zhRec = new VoskRecognizer(_zh, 16000.0f);
                _zhRec.SetWords(true);
            }
            if (_en != null)
            {
                _enRec = new VoskRecognizer(_en, 16000.0f);
                _enRec.SetWords(true);
            }
            _bytes = 0;
            _chunks = 0;
            _committed = "";
            _partial = "";
            _lastPartialLog = "";
            _loggedClean = false;
        }
        _log("voice start");
    }

    public (string committed, string partial) PushPcm(byte[] pcm)
    {
        lock (_gate)
        {
            if (_zhRec == null && _enRec == null)
                return (_committed, _partial);

            _bytes += pcm.Length;
            if (_chunks++ == 0)
                _log($"pcm start bytes={pcm.Length}");

            var zhDone = _zhRec != null && _zhRec.AcceptWaveform(pcm, pcm.Length);
            var enDone = _enRec != null && _enRec.AcceptWaveform(pcm, pcm.Length);

            var zhRaw = _zhRec == null ? "" : zhDone ? ReadText(_zhRec.Result()) : ReadPartial(_zhRec.PartialResult());
            var enRaw = _enRec == null ? "" : enDone ? ReadText(_enRec.Result()) : ReadPartial(_enRec.PartialResult());
            var lang = PickLang(zhRaw, enRaw);
            var raw = lang == "en-US" ? enRaw : zhRaw;
            var text = NormalizeAsrText(raw);
            LogCleanOnce(raw, text);
            var isFinal = lang == "en-US" ? enDone : zhDone;

            if (isFinal && !string.IsNullOrWhiteSpace(text))
            {
                _committed = Join(_committed, text);
                _partial = "";
                _lastPartialLog = "";
                _log($"vosk final {lang} => {text}");
            }
            else
            {
                _partial = text;
                if (text != _lastPartialLog)
                {
                    _lastPartialLog = text;
                    _log($"vosk partial {lang} => {text}");
                }
            }

            return (_committed, _partial);
        }
    }

    public string? Stop()
    {
        string committed;
        string leftoverZh;
        string leftoverEn;
        int bytes;
        lock (_gate)
        {
            bytes = _bytes;
            leftoverZh = _zhRec != null ? ReadText(_zhRec.FinalResult()) : "";
            leftoverEn = _enRec != null ? ReadText(_enRec.FinalResult()) : "";
            committed = _committed;
            ResetRecognizers();
            _partial = "";
            _bytes = 0;
        }
        _log($"stop samples={bytes}");
        if (bytes < 3200)
            throw new InvalidOperationException("录音太短");
        if (_zh == null && _en == null)
            throw new InvalidOperationException("离线识别引擎未就绪");

        var leftoverLang = PickLang(leftoverZh, leftoverEn);
        var leftoverRaw = leftoverLang == "en-US" ? leftoverEn : leftoverZh;
        var leftover = NormalizeAsrText(leftoverRaw);
        LogCleanOnce(leftoverRaw, leftover);
        if (!string.IsNullOrWhiteSpace(leftover))
            committed = Join(committed, leftover);

        if (string.IsNullOrWhiteSpace(committed))
            throw new InvalidOperationException("未能识别出文字");

        _log("vosk final => " + committed);
        _log("识别结果：" + committed);
        lock (_gate)
            _committed = committed;
        return committed;
    }

    void ResetRecognizers()
    {
        _zhRec?.Dispose();
        _enRec?.Dispose();
        _zhRec = null;
        _enRec = null;
    }

    static string Join(string left, string right)
    {
        if (string.IsNullOrEmpty(left)) return right;
        if (string.IsNullOrEmpty(right)) return left;
        if (char.IsWhiteSpace(left[^1]) || char.IsWhiteSpace(right[0]))
            return left + right;
        if (IsAsciiLetter(left[^1]) && IsAsciiLetter(right[0]))
            return left + " " + right;
        return left + right;
    }

    static bool IsAsciiLetter(char ch) => char.IsLetter(ch) && ch < 128;

    static string ReadPartial(string json)
    {
        if (string.IsNullOrWhiteSpace(json))
            return "";
        try
        {
            using var doc = JsonDocument.Parse(json);
            if (doc.RootElement.TryGetProperty("partial", out var value))
                return (value.GetString() ?? "").Trim();
        }
        catch
        {
            // fall through
        }
        return "";
    }

    static string ReadText(string json)
    {
        if (string.IsNullOrWhiteSpace(json))
            return "";
        try
        {
            using var doc = JsonDocument.Parse(json);
            if (doc.RootElement.TryGetProperty("text", out var value))
                return (value.GetString() ?? "").Trim();
        }
        catch
        {
            // fall through
        }
        return "";
    }

    static string PickLang(string zh, string en)
    {
        var zhHasCjk = HasCjk(zh);
        var enHasCjk = HasCjk(en);
        if (zhHasCjk)
            return "zh-CN";
        if (enHasCjk)
            return "en-US";
        if (!string.IsNullOrWhiteSpace(en) && LooksEnglish(en))
            return "en-US";
        if (!string.IsNullOrWhiteSpace(zh))
            return "zh-CN";
        if (!string.IsNullOrWhiteSpace(en))
            return "en-US";
        return "zh-CN";
    }

    static bool LooksEnglish(string text)
    {
        var letters = 0;
        foreach (var ch in text)
        {
            if (char.IsLetter(ch) && ch < 128)
                letters++;
        }
        return letters >= 2;
    }

    void LogCleanOnce(string raw, string cleaned)
    {
        if (_loggedClean || string.IsNullOrEmpty(raw) || raw == cleaned)
            return;
        _loggedClean = true;
        _log($"vosk clean raw=`{raw}` => `{cleaned}`");
    }

    /// <summary>
    /// Vosk Chinese models emit spaces between words; strip them for injection.
    /// Pure English keeps spaces but collapses runs.
    /// </summary>
    static string NormalizeAsrText(string text)
    {
        if (string.IsNullOrEmpty(text))
            return text;
        if (HasCjk(text))
        {
            var chars = new char[text.Length];
            var n = 0;
            foreach (var ch in text)
            {
                if (ch == ' ' || ch == '\u3000' || ch == '\t' || ch == '\r' || ch == '\n')
                    continue;
                chars[n++] = ch;
            }
            return new string(chars, 0, n);
        }

        var parts = text.Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries);
        return parts.Length == 0 ? "" : string.Join(' ', parts);
    }

    static bool HasCjk(string text)
    {
        foreach (var ch in text)
        {
            if (ch >= 0x4E00 && ch <= 0x9FFF)
                return true;
        }
        return false;
    }

    static string? FirstExisting(params string[] paths)
    {
        foreach (var path in paths)
        {
            if (string.IsNullOrWhiteSpace(path))
                continue;
            if (Directory.Exists(Path.Combine(path, "am")) || File.Exists(Path.Combine(path, "am", "final.mdl")) || Directory.Exists(path) && File.Exists(Path.Combine(path, "conf", "model.conf")))
                return path;
            if (Directory.Exists(path) && Directory.GetDirectories(path).Length > 0 && File.Exists(Path.Combine(path, "ivector", "final.dubm")))
                return path;
        }
        return null;
    }
}
