using System.Text;
using System.Text.Json;

namespace RemoPad.Helper;

static class Protocol
{
    public const int Version = 1;
    public const int TcpPort = 47321;
    public const int MaxBody = 1_000_000;

    public static byte[] Encode(object body)
    {
        var json = JsonSerializer.SerializeToUtf8Bytes(body);
        if (json.Length > MaxBody) throw new InvalidOperationException("frame too large");
        var frame = new byte[4 + json.Length];
        frame[0] = (byte)(json.Length >> 24);
        frame[1] = (byte)(json.Length >> 16);
        frame[2] = (byte)(json.Length >> 8);
        frame[3] = (byte)json.Length;
        json.CopyTo(frame, 4);
        return frame;
    }

    public static Dictionary<string, JsonElement> Parse(string json)
    {
        using var doc = JsonDocument.Parse(json);
        var map = new Dictionary<string, JsonElement>();
        foreach (var prop in doc.RootElement.EnumerateObject())
            map[prop.Name] = prop.Value.Clone();
        return map;
    }
}

sealed class FrameBuffer
{
    readonly MemoryStream _buf = new();

    public List<string> Append(byte[] chunk, int count)
    {
        _buf.Write(chunk, 0, count);
        var frames = new List<string>();
        var data = _buf.ToArray();
        var offset = 0;
        while (data.Length - offset >= 4)
        {
            int length = (data[offset] << 24) | (data[offset + 1] << 16) | (data[offset + 2] << 8) | data[offset + 3];
            if (length < 2 || length > Protocol.MaxBody)
            {
                _buf.SetLength(0);
                throw new InvalidOperationException("bad frame length");
            }
            if (data.Length - offset < 4 + length) break;
            frames.Add(Encoding.UTF8.GetString(data, offset + 4, length));
            offset += 4 + length;
        }
        _buf.SetLength(0);
        if (offset < data.Length) _buf.Write(data, offset, data.Length - offset);
        return frames;
    }
}
