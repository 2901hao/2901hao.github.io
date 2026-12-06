using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Win32;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace Ssy2901
{
    /// <summary>主窗口：整个窗口就是一个 WebView2，打开 2901班 的网页 App。带托盘图标、开机自启、检查更新。</summary>
    class MainForm : Form
    {
        const string Home = "https://2901hao.github.io/app/";
        const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
        readonly WebView2 web = new WebView2 { Dock = DockStyle.Fill };
        readonly NotifyIcon tray = new NotifyIcon();
        readonly ToolStripMenuItem miAuto = new ToolStripMenuItem("开机自动启动") { CheckOnClick = true };
        readonly ToolStripMenuItem miTray = new ToolStripMenuItem("点关闭按钮时最小化到托盘") { CheckOnClick = true };
        readonly ToolStripMenuItem miUpdate = new ToolStripMenuItem("检查更新");
        readonly EventWaitHandle showEvent = new EventWaitHandle(false, EventResetMode.AutoReset, Program.ShowEvent);
        readonly bool startHidden;
        FormWindowState lastState = FormWindowState.Normal;
        bool fullscreen, exiting;
        Rectangle normalBounds;
        Updater.Info pending;

        public MainForm(bool hidden)
        {
            startHidden = hidden;
            Text = "2901班";
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(1100, 760);
            MinimumSize = new Size(420, 520);
            KeyPreview = true;
            Icon appIcon = null;
            try { using (var s = Assembly.GetExecutingAssembly().GetManifestResourceStream("icon.ico")) appIcon = new Icon(s); Icon = appIcon; } catch { }
            RestoreWindow();
            if (startHidden) { WindowState = FormWindowState.Minimized; ShowInTaskbar = false; }   // 开机自启：先最小化加载网页，加载完再藏进托盘
            Controls.Add(web);
            BuildTray(appIcon);
            Load += async (s, e) => await Start();
            FormClosing += OnClosing;
            KeyDown += (s, e) => { if (e.KeyCode == Keys.F11) { ToggleFullscreen(); e.Handled = true; } };
            // 再次双击图标时，由另一个进程通知这里显示窗口
            var t = new Thread(() => { while (true) { showEvent.WaitOne(); try { BeginInvoke(new Action(ShowWindow)); } catch { return; } } }) { IsBackground = true };
            t.Start();
        }

        // ---------- 托盘 ----------
        void BuildTray(Icon icon)
        {
            miAuto.Checked = AutoStart;
            miTray.Checked = Settings.GetBool("tray", true);
            miAuto.CheckedChanged += (s, e) => AutoStart = miAuto.Checked;
            miTray.CheckedChanged += (s, e) => Settings.SetBool("tray", miTray.Checked);
            miUpdate.Click += async (s, e) => await CheckUpdate(true);
            var menu = new ContextMenuStrip();
            menu.Items.Add("打开 2901班", null, (s, e) => ShowWindow());
            menu.Items.Add("刷新页面", null, (s, e) => { if (web.CoreWebView2 != null) web.CoreWebView2.Reload(); });
            menu.Items.Add("全屏 / 退出全屏 (F11)", null, (s, e) => { ShowWindow(); ToggleFullscreen(); });
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(miAuto);
            menu.Items.Add(miTray);
            menu.Items.Add(miUpdate);
            menu.Items.Add("打开数据文件夹", null, (s, e) => { try { Directory.CreateDirectory(Log.Dir); Process.Start("explorer.exe", Log.Dir); } catch { } });
            menu.Items.Add("关于 " + Updater.Current.ToString(3), null, (s, e) => MessageBox.Show("2901班 Windows 版 " + Updater.Current.ToString(3) + "\n\n窗口里就是网页版（" + Home + "），网页更新后不用重新安装。", "关于", MessageBoxButtons.OK, MessageBoxIcon.Information));
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("退出", null, (s, e) => { exiting = true; Close(); });
            tray.Icon = icon ?? SystemIcons.Application;
            tray.Text = "2901班";
            tray.ContextMenuStrip = menu;
            tray.Visible = true;
            tray.MouseClick += (s, e) => { if (e.Button == MouseButtons.Left) ShowWindow(); };
            tray.BalloonTipClicked += async (s, e) => { if (pending != null) await CheckUpdate(true); };
        }

        static bool AutoStartValue()
        {
            using (var k = Registry.CurrentUser.OpenSubKey(RunKey)) return k != null && k.GetValue("2901班") != null;
        }

        bool AutoStart
        {
            get { try { return AutoStartValue(); } catch { return false; } }
            set
            {
                try
                {
                    using (var k = Registry.CurrentUser.CreateSubKey(RunKey))
                    {
                        if (value) k.SetValue("2901班", "\"" + Application.ExecutablePath + "\" --minimized");
                        else k.DeleteValue("2901班", false);
                    }
                }
                catch (Exception ex) { Log.Error("设置开机自启失败", ex); }
            }
        }

        void ShowWindow()
        {
            Show();
            if (WindowState == FormWindowState.Minimized) WindowState = lastState == FormWindowState.Minimized ? FormWindowState.Normal : lastState;
            Activate();
            BringToFront();
        }

        void OnClosing(object sender, FormClosingEventArgs e)
        {
            if (!exiting && e.CloseReason == CloseReason.UserClosing && miTray.Checked)
            {
                e.Cancel = true;
                Hide();
                if (!Settings.GetBool("trayTipShown", false))
                {
                    Settings.SetBool("trayTipShown", true);
                    tray.ShowBalloonTip(3000, "2901班 还在后台运行", "点托盘图标可以重新打开；右键托盘图标选「退出」才会真正关闭。", ToolTipIcon.Info);
                }
                return;
            }
            SaveWindow();
            tray.Visible = false;
            tray.Dispose();
        }

        // ---------- 网页 ----------
        async Task Start()
        {
            try
            {
                Directory.CreateDirectory(Log.Dir);
                var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Log.Dir, "WebView2"));
                await web.EnsureCoreWebView2Async(env);
            }
            catch (Exception ex)
            {
                Log.Error("WebView2 初始化失败", ex);
                var r = MessageBox.Show(
                    "无法启动 WebView2（Edge 内核）。\n\n" + ex.GetType().Name + "（0x" + ex.HResult.ToString("X8") + "）\n" + ex.Message +
                    "\n\n详细信息已写入：\n" + Log.Path +
                    "\n\n是：打开 WebView2 运行时下载页（装好后重新打开本程序）\n否：改用系统浏览器打开网页版\n取消：退出",
                    "2901班", MessageBoxButtons.YesNoCancel, MessageBoxIcon.Warning);
                if (r == DialogResult.Yes) Process.Start(new ProcessStartInfo("https://developer.microsoft.com/microsoft-edge/webview2/") { UseShellExecute = true });
                else if (r == DialogResult.No) Process.Start(new ProcessStartInfo(Home) { UseShellExecute = true });
                exiting = true;
                Close();
                return;
            }
            var c = web.CoreWebView2;
            c.Settings.AreDevToolsEnabled = false;
            c.Settings.IsStatusBarEnabled = false;
            c.Settings.IsZoomControlEnabled = true;
            c.Settings.UserAgent = c.Settings.UserAgent + " 2901Windows/" + Updater.Current.ToString(3);   // 网页据此隐藏「下载 Windows 版」「安装」这类入口
            c.DocumentTitleChanged += (s, e) =>
            {
                var t = c.DocumentTitle;
                Text = string.IsNullOrEmpty(t) || t.StartsWith("data:") ? "2901班" : t;
            };
            // 通知和剪贴板直接允许（只对本站），其它权限照常询问
            c.PermissionRequested += (s, e) =>
            {
                if (IsInternal(e.Uri) && (e.PermissionKind == CoreWebView2PermissionKind.Notifications || e.PermissionKind == CoreWebView2PermissionKind.ClipboardRead))
                    e.State = CoreWebView2PermissionState.Allow;
            };
            // 本站的链接在本窗口里打开；别的网站交给系统浏览器
            c.NewWindowRequested += (s, e) => { e.Handled = true; Open(e.Uri); };
            c.NavigationStarting += (s, e) =>
            {
                if (!IsInternal(e.Uri) && !e.Uri.StartsWith("data:") && e.IsUserInitiated) { e.Cancel = true; Open(e.Uri); }
            };
            c.NavigationCompleted += (s, e) =>
            {
                if (!e.IsSuccess && e.WebErrorStatus != CoreWebView2WebErrorStatus.OperationCanceled && web.Source != null && !web.Source.ToString().StartsWith("data:"))
                    ShowOffline();
            };
            c.Navigate(Home);
            if (startHidden) { Hide(); ShowInTaskbar = true; }
            // 启动后过几秒检查一次更新
            var timer = new System.Windows.Forms.Timer { Interval = 8000 };
            timer.Tick += async (s, e) => { timer.Stop(); await CheckUpdate(false); };
            timer.Start();
        }

        async Task CheckUpdate(bool manual)
        {
            miUpdate.Enabled = false;
            try
            {
                var info = await Updater.Check();
                pending = info;
                if (info == null)
                {
                    if (manual) MessageBox.Show("已经是最新版本（" + Updater.Current.ToString(3) + "）。", "检查更新", MessageBoxButtons.OK, MessageBoxIcon.Information);
                    return;
                }
                miUpdate.Text = "有新版本 " + info.Version + "，点这里更新";
                if (!manual) { tray.ShowBalloonTip(5000, "2901班 有新版本", "新版本 " + info.Version + "，点击这里更新。", ToolTipIcon.Info); return; }
                var r = MessageBox.Show("发现新版本 " + info.Version + "（当前 " + Updater.Current.ToString(3) + "）。\n现在下载并安装吗？安装完会自动重新打开。", "检查更新", MessageBoxButtons.YesNo, MessageBoxIcon.Question);
                if (r != DialogResult.Yes) return;
                tray.ShowBalloonTip(3000, "2901班", "正在下载更新…", ToolTipIcon.Info);
                if (await Updater.Install(info)) { exiting = true; Close(); }
                else MessageBox.Show("下载失败，请稍后再试，或到安装页手动下载。", "检查更新", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
            finally { miUpdate.Enabled = true; }
        }

        static bool IsInternal(string uri)
        {
            try
            {
                var u = new Uri(uri);
                return u.Host == "2901hao.github.io" || u.Host == "localhost" || u.Scheme == "about" || u.Scheme == "blob";
            }
            catch { return false; }
        }

        void Open(string uri)
        {
            if (IsInternal(uri)) { web.CoreWebView2.Navigate(uri); return; }
            try
            {
                var u = new Uri(uri);
                if (u.Scheme == "http" || u.Scheme == "https" || u.Scheme == "mailto")
                    Process.Start(new ProcessStartInfo(uri) { UseShellExecute = true });
            }
            catch { }
        }

        /// <summary>网络不通：显示提示页，每 5 秒自动重试一次</summary>
        void ShowOffline()
        {
            const string html = "<meta charset=utf-8><title>2901班</title><style>body{font:16px 'Microsoft YaHei UI',sans-serif;display:flex;height:100vh;margin:0;align-items:center;justify-content:center;background:#f8f9fa;color:#202124;text-align:center}" +
                "button{margin-top:16px;padding:10px 26px;border:0;border-radius:20px;background:#0b57d0;color:#fff;font-size:15px;cursor:pointer}</style>" +
                "<div><h2>连不上网络</h2><p>检查网络后会自动重试，也可以点下面的按钮</p><button onclick=\"location.href='" + Home + "'\">重新加载</button></div>" +
                "<script>setTimeout(function(){location.href='" + Home + "'},5000)</script>";
            web.CoreWebView2.NavigateToString(html);
        }

        // ---------- 窗口 ----------
        void ToggleFullscreen()
        {
            if (!fullscreen)
            {
                normalBounds = Bounds; lastState = WindowState;
                FormBorderStyle = FormBorderStyle.None;
                WindowState = FormWindowState.Normal;
                Bounds = Screen.FromControl(this).Bounds;
            }
            else
            {
                FormBorderStyle = FormBorderStyle.Sizable;
                Bounds = normalBounds; WindowState = lastState;
            }
            fullscreen = !fullscreen;
        }

        void RestoreWindow()
        {
            try
            {
                var p = Settings.Get("window", "").Split(',');
                var r = new Rectangle(int.Parse(p[0]), int.Parse(p[1]), int.Parse(p[2]), int.Parse(p[3]));
                bool visible = false;
                foreach (var s in Screen.AllScreens) if (s.WorkingArea.IntersectsWith(r)) visible = true;
                if (visible && r.Width >= 420 && r.Height >= 520)
                {
                    StartPosition = FormStartPosition.Manual;
                    Bounds = r;
                    if (p.Length > 4 && p[4] == "max") WindowState = FormWindowState.Maximized;
                }
            }
            catch { }
        }

        void SaveWindow()
        {
            try
            {
                var b = WindowState == FormWindowState.Normal && !fullscreen ? Bounds : (fullscreen ? normalBounds : RestoreBounds);
                Settings.Set("window", string.Join(",", b.X, b.Y, b.Width, b.Height, WindowState == FormWindowState.Maximized ? "max" : "normal"));
            }
            catch { }
        }
    }
}
