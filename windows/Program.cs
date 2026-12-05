using System;
using System.Threading;
using System.Windows.Forms;

namespace Ssy2901
{
    static class Program
    {
        [STAThread]
        static void Main()
        {
            // 只允许开一个窗口：再次打开时直接退出（已有的窗口还在）
            bool first;
            using (var mutex = new Mutex(true, "Ssy2901.Hao.Windows", out first))
            {
                if (!first) return;
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.Run(new MainForm());
            }
        }
    }
}
