using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace Ssy2901
{
    /// <summary>主窗口：整个窗口就是一个 WebView2，打开 2901班 的网页 App。网页更新后不用重新安装。</summary>
    class MainForm : Form
    {
        const string Home = "https://2901hao.github.io/app/";
        static readonly string DataDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "2901班");
        readonly WebView2 web = new WebView2 { Dock = DockStyle.Fill };
        FormWindowState lastState = FormWindowState.Normal;
        bool fullscreen;
        Rectangle normalBounds;

        public MainForm()
        {
            Text = "2901班";
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(1100, 760);
            MinimumSize = new Size(420, 520);
            KeyPreview = true;
            try { using (var s = Assembly.GetExecutingAssembly().GetManifestResourceStream("icon.ico")) Icon = new Icon(s); } catch { }
            RestoreWindow();
            Controls.Add(web);
            Load += async (s, e) => await Start();
            FormClosing += (s, e) => SaveWindow();
            KeyDown += (s, e) =>
            {
                if (e.KeyCode == Keys.F11) { ToggleFullscreen(); e.Handled = true; }
            };
        }

        async Task Start()
        {
            try
            {
                Directory.CreateDirectory(DataDir);
                var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(DataDir, "WebView2"));
                await web.EnsureCoreWebView2Async(env);
            }
            catch (Exception ex)
            {
                var r = MessageBox.Show(
                    "无法启动 WebView2（Edge 内核）。\n\n" + ex.Message + "\n\n点「是」打开 WebView2 运行时下载页，安装后再打开本程序。",
                    "2901班", MessageBoxButtons.YesNo, MessageBoxIcon.Warning);
                if (r == DialogResult.Yes) Process.Start(new ProcessStartInfo("https://developer.microsoft.com/microsoft-edge/webview2/") { UseShellExecute = true });
                Close();
                return;
            }
            var c = web.CoreWebView2;
            c.Settings.AreDevToolsEnabled = false;
            c.Settings.UserAgent = c.Settings.UserAgent + " 2901Windows/1.0";   // 网页据此隐藏「下载 Windows 版」「安装到手机」这类入口
            c.Settings.IsStatusBarEnabled = false;
            c.Settings.IsZoomControlEnabled = true;
            c.DocumentTitleChanged += (s, e) =>
            {
                var t = c.DocumentTitle;
                Text = string.IsNullOrEmpty(t) || t.StartsWith("data:") ? "2901班" : t;
            };
            // 本站的链接在本窗口里打开；别的网站交给系统浏览器
            c.NewWindowRequested += (s, e) =>
            {
                e.Handled = true;
                Open(e.Uri);
            };
            c.NavigationStarting += (s, e) =>
            {
                if (!IsInternal(e.Uri) && !e.Uri.StartsWith("data:") && e.IsUserInitiated)
                {
                    e.Cancel = true;
                    Open(e.Uri);
                }
            };
            c.NavigationCompleted += (s, e) =>
            {
                if (!e.IsSuccess && e.WebErrorStatus != CoreWebView2WebErrorStatus.OperationCanceled && web.Source != null && !web.Source.ToString().StartsWith("data:"))
                    ShowOffline();
            };
            c.Navigate(Home);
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

        string StateFile { get { return Path.Combine(DataDir, "window.txt"); } }

        void RestoreWindow()
        {
            try
            {
                var p = File.ReadAllText(StateFile).Split(',');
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
                Directory.CreateDirectory(DataDir);
                var b = WindowState == FormWindowState.Normal && !fullscreen ? Bounds : (fullscreen ? normalBounds : RestoreBounds);
                File.WriteAllText(StateFile, string.Join(",", b.X, b.Y, b.Width, b.Height, WindowState == FormWindowState.Maximized ? "max" : "normal"));
            }
            catch { }
        }
    }
}
