# 2901班 Windows 版

一个窗口里装 WebView2（Edge 内核），打开 https://2901hao.github.io/app/ 。网页更新后不用重新安装。

- 需要：Windows 10/11（自带 .NET Framework 4.8）。WebView2 运行时在 Win11 和较新的 Win10 上已自带，没有的话启动时会提示下载。
- 单窗口运行；记住窗口大小和位置；F11 全屏；断网时显示提示页并每 5 秒自动重试；外站链接交给系统浏览器。
- 登录状态、缓存放在 `%LOCALAPPDATA%\2901班\`；删除这个文件夹就等于退出登录并清缓存。

## 生成
GitHub → Actions → 「Windows 版」→ Run workflow，完成后在运行页面底部 Artifacts 下载 `2901-windows.zip`，解压后双击 `2901班.exe`。
本地生成（Windows，装了 .NET SDK）：`dotnet publish windows/2901.csproj -c Release -o out`

在 main 分支上生成时会自动发布到 Releases，安装页的「下载 Windows 版」按钮指向最新一个。
