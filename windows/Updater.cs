using System;
using System.Diagnostics;
using System.IO;
using System.Net;
using System.Reflection;
using System.Text.RegularExpressions;
using System.Threading.Tasks;

namespace Ssy2901
{
    /// <summary>检查更新：读 GitHub Releases 里最新的 Windows 版，比当前版本新就下载 2901-Setup.exe 静默安装</summary>
    static class Updater
    {
        const string Api = "https://api.github.com/repos/2901hao/2901hao.github.io/releases/latest";

        public class Info { public Version Version; public string Url; public string Notes; }

        public static Version Current { get { return Assembly.GetExecutingAssembly().GetName().Version; } }

        static WebClient Client()
        {
            ServicePointManager.SecurityProtocol |= (SecurityProtocolType)3072;   // TLS 1.2
            var c = new WebClient { Encoding = System.Text.Encoding.UTF8 };
            c.Headers[HttpRequestHeader.UserAgent] = "2901-Windows/" + Current;
            return c;
        }

        /// <summary>有新版本返回信息，没有（或网络不通）返回 null</summary>
        public static async Task<Info> Check()
        {
            try
            {
                string json = await Client().DownloadStringTaskAsync(Api);
                var tag = Regex.Match(json, "\"tag_name\"\\s*:\\s*\"win-v([0-9.]+)\"");
                var url = Regex.Match(json, "\"browser_download_url\"\\s*:\\s*\"([^\"]*2901-Setup\\.exe)\"");
                if (!tag.Success || !url.Success) return null;
                Version v = new Version(tag.Groups[1].Value);
                if (v <= new Version(Current.Major, Current.Minor, Math.Max(0, Current.Build))) return null;
                return new Info { Version = v, Url = url.Groups[1].Value };
            }
            catch (Exception ex) { Log.Error("检查更新失败", ex); return null; }
        }

        /// <summary>下载安装包并静默安装（安装器会自己关掉正在运行的 2901班，装完重新打开）</summary>
        public static async Task<bool> Install(Info info)
        {
            try
            {
                string file = Path.Combine(Path.GetTempPath(), "2901-Setup-" + info.Version + ".exe");
                await Client().DownloadFileTaskAsync(info.Url, file);
                Process.Start(new ProcessStartInfo(file, "/SILENT /CLOSEAPPLICATIONS /RESTARTAPPLICATIONS /NOCANCEL") { UseShellExecute = true });
                return true;
            }
            catch (Exception ex) { Log.Error("下载更新失败", ex); return false; }
        }
    }
}
