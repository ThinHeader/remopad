namespace RemoPad.Helper;

static class Program
{
    [STAThread]
    static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new TrayApp());
    }
}

sealed class TrayApp : ApplicationContext
{
    readonly NotifyIcon _icon;
    readonly CompanionHost _host;
    readonly object _logGate = new();
    readonly string _logPath;

    public TrayApp()
    {
        var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "RemoPad");
        Directory.CreateDirectory(dir);
        _logPath = Path.Combine(dir, "helper.log");

        _icon = new NotifyIcon
        {
            Icon = SystemIcons.Application,
            Visible = true,
            Text = "RemoPad Helper",
        };
        _host = new CompanionHost(Log);
        var menu = new ContextMenuStrip();
        menu.Items.Add("RemoPad Helper  TCP " + Protocol.TcpPort);
        menu.Items.Add("退出", null, (_, _) => ExitThread());
        _icon.ContextMenuStrip = menu;
        _icon.ShowBalloonTip(3000, "RemoPad Helper", "正在监听蓝牙 SPP 和 TCP " + Protocol.TcpPort, ToolTipIcon.Info);
        Log("助手启动，日志 " + _logPath);
        try
        {
            _host.Start();
        }
        catch (Exception error)
        {
            Log("启动失败：" + error.Message);
        }
    }

    void Log(string line)
    {
        var stamped = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss.fff") + " " + line;
        try
        {
            lock (_logGate)
            {
                File.AppendAllText(_logPath, stamped + Environment.NewLine);
            }
        }
        catch
        {
            // 文件日志失败时仍更新托盘
        }
        if (_icon != null)
            _icon.Text = line.Length > 60 ? line[..60] : line;
    }

    protected override void ExitThreadCore()
    {
        _icon.Visible = false;
        _icon.Dispose();
        base.ExitThreadCore();
    }
}
