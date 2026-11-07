using System.Runtime.InteropServices;

namespace RemoPad.Helper;

static class InputInjector
{
    public static void Key(string code, bool down)
    {
        if (!TryVk(code, out var vk)) return;
        SendKey(vk, down);
    }

    public static void Mouse(string action, int dx, int dy, string btn, int wheel)
    {
        var flags = 0u;
        var data = 0u;
        if (action == "move") flags |= 0x0001;
        if (action == "wheel")
        {
            flags |= 0x0800;
            data = (uint)(wheel * 120);
        }
        if (action is "down" or "up")
        {
            flags |= btn switch
            {
                "right" => action == "down" ? 0x0008u : 0x0010u,
                "middle" => action == "down" ? 0x0020u : 0x0040u,
                _ => action == "down" ? 0x0002u : 0x0004u,
            };
        }
        SendMouse(dx, dy, data, flags);
    }

    public static void Text(string text)
    {
        foreach (var ch in text)
        {
            SendUnicode(ch, down: true);
            SendUnicode(ch, down: false);
        }
    }

    /// <summary>
    /// Replace previously typed UTF-16 units with <paramref name="next"/> using
    /// a common-prefix optimization (backspace the tail, then type the suffix).
    /// </summary>
    public static (int backspaces, int typed) Replace(string previous, string next)
    {
        previous ??= "";
        next ??= "";
        if (previous == next)
            return (0, 0);

        var common = 0;
        var limit = Math.Min(previous.Length, next.Length);
        while (common < limit && previous[common] == next[common])
            common++;

        var backspaces = previous.Length - common;
        for (var i = 0; i < backspaces; i++)
        {
            SendKey(0x08, down: true);
            SendKey(0x08, down: false);
        }

        var suffix = next[common..];
        Text(suffix);
        return (backspaces, suffix.Length);
    }

    static bool TryVk(string code, out ushort vk)
    {
        vk = code switch
        {
            "up" => 0x26,
            "down" => 0x28,
            "left" => 0x25,
            "right" => 0x27,
            "enter" => 0x0D,
            "esc" or "back" => 0x1B,
            "home" => 0x24,
            "menu" => 0x5D,
            "volup" => 0xAF,
            "voldown" => 0xAE,
            "power" => 0x5B,
            "shift" => 0x10,
            "ctrl" => 0x11,
            "alt" => 0x12,
            "win" => 0x5B,
            "space" => 0x20,
            "tab" => 0x09,
            "backspace" => 0x08,
            _ => 0,
        };
        if (vk != 0) return true;
        if (!code.StartsWith("usage:", StringComparison.Ordinal)) return false;
        if (!int.TryParse(code["usage:".Length..], out var usage)) return false;
        vk = UsageToVk(usage);
        return vk != 0;
    }

    static ushort UsageToVk(int usage) => usage switch
    {
        >= 0x04 and <= 0x1D => (ushort)('A' + (usage - 0x04)),
        >= 0x1E and <= 0x26 => (ushort)('1' + (usage - 0x1E)),
        0x27 => 0x30,
        0x28 or 0x58 => 0x0D,
        0x29 => 0x1B,
        0x2A => 0x08,
        0x2B => 0x09,
        0x2C => 0x20,
        0x2D => 0xBD,
        0x2E => 0xBB,
        0x2F => 0xDB,
        0x30 => 0xDD,
        0x31 => 0xDC,
        0x33 => 0xBA,
        0x34 => 0xDE,
        0x35 => 0xC0,
        0x36 => 0xBC,
        0x37 => 0xBE,
        0x38 => 0xBF,
        0x39 => 0x14,
        >= 0x3A and <= 0x45 => (ushort)(0x70 + (usage - 0x3A)),
        0x46 => 0x2C,
        0x47 => 0x91,
        0x48 => 0x13,
        0x49 => 0x2D,
        0x4A => 0x24,
        0x4B => 0x21,
        0x4C => 0x2E,
        0x4D => 0x23,
        0x4E => 0x22,
        0x4F => 0x27,
        0x50 => 0x25,
        0x51 => 0x28,
        0x52 => 0x26,
        _ => 0,
    };

    static void SendKey(ushort vk, bool down)
    {
        var input = new INPUT { type = 1, U = new INPUTUNION { ki = new KEYBDINPUT { wVk = vk, dwFlags = down ? 0u : 2u } } };
        SendInput(1, new[] { input }, Marshal.SizeOf<INPUT>());
    }

    static void SendUnicode(char ch, bool down)
    {
        var input = new INPUT
        {
            type = 1,
            U = new INPUTUNION { ki = new KEYBDINPUT { wScan = ch, dwFlags = (down ? 0u : 2u) | 4u } },
        };
        SendInput(1, new[] { input }, Marshal.SizeOf<INPUT>());
    }

    static void SendMouse(int dx, int dy, uint data, uint flags)
    {
        var input = new INPUT
        {
            type = 0,
            U = new INPUTUNION { mi = new MOUSEINPUT { dx = dx, dy = dy, mouseData = data, dwFlags = flags } },
        };
        SendInput(1, new[] { input }, Marshal.SizeOf<INPUT>());
    }

    [DllImport("user32.dll", SetLastError = true)]
    static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

    [StructLayout(LayoutKind.Sequential)]
    struct INPUT
    {
        public uint type;
        public INPUTUNION U;
    }

    [StructLayout(LayoutKind.Explicit)]
    struct INPUTUNION
    {
        [FieldOffset(0)] public MOUSEINPUT mi;
        [FieldOffset(0)] public KEYBDINPUT ki;
    }

    [StructLayout(LayoutKind.Sequential)]
    struct MOUSEINPUT
    {
        public int dx;
        public int dy;
        public uint mouseData;
        public uint dwFlags;
        public uint time;
        public nint dwExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    struct KEYBDINPUT
    {
        public ushort wVk;
        public ushort wScan;
        public uint dwFlags;
        public uint time;
        public nint dwExtraInfo;
    }
}
