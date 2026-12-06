# 2901班 Windows 版

一个窗口里装 WebView2（Edge 内核），打开 https://2901hao.github.io/app/ 。网页更新后不用重新安装。

## 安装
下载 `2901-Setup.exe`（安装页或 Releases），双击。安装器会：
- 没有 WebView2 运行时就自动装（需要联网）
- 可选：桌面快捷方式、开始菜单、开机自启（后台托盘运行）
- 默认只装给当前用户，不需要管理员；也可选「所有用户」
- 卸载时可选是否同时删除登录状态和缓存

另有绿色版 `2901-windows.zip`（解压即用，需要电脑已有 WebView2 运行时）。

## 程序功能
托盘图标（左键打开，右键菜单：刷新、全屏、开机自启开关、关闭时最小化到托盘开关、检查更新、打开数据文件夹、关于、退出）；单实例（再次双击会把已有窗口调出来）；记住窗口大小位置；F11 全屏；本站通知和剪贴板自动允许；断网时显示提示页并每 5 秒重试；外站链接交给系统浏览器；自动检查更新并静默安装；出错写日志 `%LOCALAPPDATA%\2901班\error.log`。

## 生成
GitHub → Actions → 「Windows 版」→ Run workflow（在 main 上运行会发布到 Releases）。需要代码签名时，在仓库 Secrets 里加 `WINDOWS_CERT_PFX_BASE64` 和 `WINDOWS_CERT_PASSWORD`。
