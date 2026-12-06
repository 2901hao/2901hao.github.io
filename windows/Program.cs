using System;
using System.IO;
using System.Threading;
using System.Windows.Forms;

namespace Ssy2901
{
    static class Program
    {
        public const string MutexName = "Ssy2901.Hao.Windows";
        public const string ShowEvent = "Ssy2901.Hao.Windows.Show";

        [STAThread]
        static void Main(string[] args)
        {
            // 只开一个：再次打开时通知已有的窗口显示出来，然后退出
            bool first;
            using (var mutex = new Mutex(true, MutexName, out first))
            {
                if (!first)
                {
                    try { EventWaitHandle.OpenExisting(ShowEvent).Set(); } catch { }
                    return;
                }
                Application.ThreadException += (s, e) => Log.Error("界面线程异常", e.Exception);
                AppDomain.CurrentDomain.UnhandledException += (s, e) => Log.Error("未处理的异常", e.ExceptionObject as Exception);
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                bool hidden = Array.IndexOf(args, "--minimized") >= 0;
                try { Application.Run(new MainForm(hidden)); }
                catch (Exception ex)
                {
                    Log.Error("启动失败", ex);
                    MessageBox.Show("程序出错了：\n" + ex.Message + "\n\n详细信息已写入：\n" + Log.Path, "2901班", MessageBoxButtons.OK, MessageBoxIcon.Error);
                }
            }
        }
    }

    /// <summary>出错时写日志，方便排查：%LOCALAPPDATA%\2901班\error.log</summary>
    static class Log
    {
        public static readonly string Dir = System.IO.Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "2901班");
        public static readonly string Path = System.IO.Path.Combine(Dir, "error.log");

        public static void Error(string what, Exception ex)
        {
            try
            {
                Directory.CreateDirectory(Dir);
                File.AppendAllText(Path, DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + "  " + what + "\r\n"
                    + (ex == null ? "" : ex.GetType().FullName + " (0x" + ex.HResult.ToString("X8") + "): " + ex.Message + "\r\n" + ex.StackTrace + "\r\n")
                    + "系统：" + Environment.OSVersion + "  64位进程：" + Environment.Is64BitProcess + "\r\n\r\n");
            }
            catch { }
        }
    }
}
