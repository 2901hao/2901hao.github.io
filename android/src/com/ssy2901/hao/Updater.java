package com.ssy2901.hao;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** 自动更新：从网站读 version.json，有新版就下载 APK、校验后交给系统安装器 */
final class Updater {
    private Updater() { }

    static final String[] MODES = {"auto", "notify", "off"};
    static final String[] MODE_NAMES = {"自动更新", "仅提醒", "关闭"};
    private static final String[] BASES = {
        "https://2901hao.github.io/download/",
        "https://cdn.jsdelivr.net/gh/2901hao/2901hao.github.io@main/download/"
    };
    private static final String ACTION = "com.ssy2901.hao.INSTALL_RESULT";
    private static boolean busy;
    private static boolean registered;

    static int modeIndex() {
        String m = App.get().prefs.getString("update_mode", "auto");
        for (int i = 0; i < MODES.length; i++) if (MODES[i].equals(m)) return i;
        return 0;
    }

    static String hint(Context c) {
        int m = modeIndex();
        return m == 0 ? "有新版本时自动下载，下载完成后系统会让你确认安装（第一次需要允许“安装未知应用”）。"
                : m == 1 ? "有新版本时只提醒，由你决定是否更新。" : "不会自动检查，需要时可以点下面的“检查更新”。";
    }

    static int installed(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; }
        catch (Exception e) { return 0; }
    }

    /** 启动时静默检查（每 6 小时最多一次）；manual 为 true 时总会给出结果 */
    static void check(final Activity a, final boolean manual) {
        final App app = App.get();
        if (!manual) {
            if (modeIndex() == 2) return;
            long last = app.prefs.getLong("update_last", 0);
            if (System.currentTimeMillis() - last < 6 * 3600 * 1000L) return;
        }
        if (busy) { if (manual) Ui.toast("正在更新，请稍候"); return; }
        if (manual) Ui.toast("正在检查更新…");
        app.pool.execute(new Runnable() {
            @Override public void run() {
                JSONObject info = null;
                String base = null;
                for (String b : BASES) {
                    try {
                        info = new JSONObject(new String(read(b + "version.json?t=" + System.currentTimeMillis(), null, 0), "UTF-8"));
                        base = b;
                        break;
                    } catch (Exception ignored) { }
                }
                final JSONObject fi = info;
                final String fb = base;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        if (fi != null) app.prefs.edit().putLong("update_last", System.currentTimeMillis()).apply();
                        if (!(a instanceof BaseActivity) || !((BaseActivity) a).alive()) return;
                        if (fi == null) { if (manual) Ui.toast("检查失败，请稍后再试"); return; }
                        found(a, fi, fb, manual);
                    }
                });
            }
        });
    }

    private static void found(final Activity a, final JSONObject info, final String base, boolean manual) {
        if (info.optInt("versionCode") <= installed(a)) { if (manual) Ui.toast("已经是最新版本"); return; }
        final String name = info.optString("versionName");
        if (!manual && modeIndex() == 0) { download(a, info, base); return; }
        String notes = info.optString("notes");
        Ui.ask(a, "发现新版本 " + name, Ui.text(a, notes.length() > 0 ? notes : "有新版本可以更新。", 15, Ui.soft(a)), "更新", new Runnable() {
            @Override public void run() { download(a, info, base); }
        });
    }

    private static void download(final Activity a, final JSONObject info, final String base) {
        if (busy) return;
        busy = true;
        final App app = App.get();
        final TextView state = Ui.text(a, "准备下载…", 15, Ui.soft(a));
        final android.app.Dialog d = Ui.ask(a, "正在下载更新", state, "后台下载", new Runnable() { @Override public void run() { } });
        app.pool.execute(new Runnable() {
            @Override public void run() {
                String problem = null;
                final File f = new File(a.getCacheDir(), "update.apk");
                try {
                    String[] urls = {info.optString("url").length() > 0 ? info.optString("url") : base + "2901.apk", BASES[0] + "2901.apk", BASES[1] + "2901.apk"};
                    boolean ok = false;
                    for (String u : urls) {
                        try { fetch(u, f, state, app); ok = true; break; } catch (Exception e) { problem = e.getMessage(); }
                    }
                    if (!ok) throw new Exception(problem == null ? "下载失败" : problem);
                    String want = info.optString("sha256");
                    if (want.length() > 0 && !want.equalsIgnoreCase(sha256(f))) throw new Exception("文件校验失败，已放弃更新");
                    PackageManager pm = a.getPackageManager();
                    android.content.pm.PackageInfo pi = pm.getPackageArchiveInfo(f.getPath(), 0);
                    if (pi == null || !a.getPackageName().equals(pi.packageName) || pi.versionCode <= installed(a)) throw new Exception("安装包不正确，已放弃更新");
                    problem = null;
                } catch (Exception e) { problem = e.getMessage() == null ? "下载失败" : e.getMessage(); }
                final String err = problem;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        try { d.dismiss(); } catch (Exception ignored) { }
                        if (err != null) { f.delete(); Ui.toast("更新失败：" + err); return; }
                        install(a, f);
                    }
                });
            }
        });
    }

    private static void fetch(String url, File to, final TextView state, final App app) throws Exception {
        InputStream in = null;
        OutputStream out = null;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            if (c.getResponseCode() != 200) throw new Exception("服务器返回 " + c.getResponseCode());
            final long total = c.getContentLength();
            in = c.getInputStream();
            out = new FileOutputStream(to);
            byte[] buf = new byte[32768];
            long got = 0, shown = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                if (got - shown > 262144) {
                    shown = got;
                    final String s = total > 0 ? "已下载 " + (got * 100 / total) + "%（" + got / 1048576 + " / " + total / 1048576 + " MB）" : "已下载 " + got / 1048576 + " MB";
                    app.main.post(new Runnable() { @Override public void run() { state.setText(s); } });
                }
            }
            if (total > 0 && got != total) throw new Exception("下载不完整");
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) { }
            try { if (out != null) out.close(); } catch (Exception ignored) { }
            if (c != null) c.disconnect();
        }
    }

    private static byte[] read(String url, File ignored, long unused) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > 65536) throw new Exception("too big"); }
            return b.toByteArray();
        } finally { c.disconnect(); }
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        } finally { in.close(); }
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private static boolean canInstall(Context c) {
        try { return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager()); }
        catch (Exception e) { return true; }
    }

    /** 回到前台时：如果刚才去系统设置里允许了“安装未知应用”，继续安装 */
    static void resume(Activity a) {
        File f = new File(a.getCacheDir(), "update.apk");
        if (!f.exists() || busy || !App.get().prefs.getBoolean("update_wait", false)) return;
        if (Build.VERSION.SDK_INT >= 26 && !canInstall(a)) return;
        App.get().prefs.edit().putBoolean("update_wait", false).apply();
        install(a, f);
    }

    private static void install(final Activity a, File f) {
        final App app = App.get();
        if (Build.VERSION.SDK_INT >= 26 && !canInstall(a)) {
            app.prefs.edit().putBoolean("update_wait", true).apply();
            Ui.ask(a, "需要允许安装", Ui.text(a, "更新已下载好。请在接下来的设置页允许“2901班”安装应用，然后返回即可继续。", 15, Ui.soft(a)), "去设置", new Runnable() {
                @Override public void run() {
                    try { a.startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + a.getPackageName()))); }
                    catch (Exception e) { Ui.toast("请在系统设置里允许本应用安装未知应用"); }
                }
            });
            return;
        }
        final Context c = a.getApplicationContext();
        try {
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            if (Build.VERSION.SDK_INT >= 31) {
                try {   // 同一个应用更新时尽量不再弹确认
                    Class<?> k = PackageInstaller.SessionParams.class;
                    k.getMethod("setRequireUserAction", int.class).invoke(p, 2);
                } catch (Exception ignored) { }
            }
            int id = pi.createSession(p);
            PackageInstaller.Session s = pi.openSession(id);
            InputStream in = new FileInputStream(f);
            OutputStream out = s.openWrite("update", 0, f.length());
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            s.fsync(out);
            in.close();
            out.close();
            if (!registered) {
                registered = true;
                c.registerReceiver(new BroadcastReceiver() {
                    @Override public void onReceive(Context ctx, Intent i) {
                        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1);
                        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                            Intent ask = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
                            if (ask != null) {
                                ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                try { ctx.startActivity(ask); } catch (Exception e) { Ui.toast("请在通知栏点击继续安装"); }
                            }
                        } else if (status != PackageInstaller.STATUS_SUCCESS) {
                            Ui.toast("安装没有完成：" + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                        }
                    }
                }, new IntentFilter(ACTION));
            }
            Intent cb = new Intent(ACTION).setPackage(c.getPackageName());
            PendingIntent pend = PendingIntent.getBroadcast(c, id, cb, PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000);
            s.commit(pend.getIntentSender());
            Ui.toast("正在安装…");
        } catch (Exception e) {
            Ui.toast("无法安装：" + e.getMessage());
        }
    }
}
