package com.ssy2901.hao;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 内置网页。页面文件全部来自安装包里的 assets/web（离线打开，不从网上加载页面），
 * 页面里的数据仍然通过后端接口读写，和网页版是同一套逻辑（管理后台、登录记录、问卷、网盘……）。
 */
public class WebActivity extends BaseActivity {
    private static final int PICK_FILE = 21, SAVE_FILE = 22;

    private WebView web;
    private ProgressBar progress;
    private ValueCallback<Uri[]> chooser;
    private String fallbackTitle = "2901班";

    /** 网页传过来、等待保存的文件 */
    private static final class Download {
        File file;
        OutputStream out;
        String name, mime;
    }
    private final Map<String, Download> downloads = new HashMap<String, Download>();
    private Download saving;
    private int downloadSeq;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (!app.loggedIn()) { finish(); return; }
        String given = getIntent().getStringExtra("title");
        if (given != null) fallbackTitle = given;
        title(fallbackTitle);
        action(R.drawable.i_refresh, "刷新", new View.OnClickListener() {
            @Override public void onClick(View v) { web.reload(); }
        });
        action(R.drawable.i_close, "关闭", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        try { web = new WebView(this); }
        catch (Exception e) {
            // 系统的 WebView 组件被停用或正在更新
            content.addView(Ui.empty(this, "这台手机的网页组件（Android System WebView）不可用，请在系统设置里启用或更新它。"));
            return;
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        web.setBackgroundColor(Ui.bg(this));
        web.addJavascriptInterface(new Bridge(), "App2901");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String agent, String disposition, String mime, long length) {
                String path = Offline.local(url);
                if (path != null) saveAsset(path);
                else if (url.startsWith("http")) Ui.browser(WebActivity.this, url);
            }
        });

        FrameLayout box = new FrameLayout(this);
        box.addView(web, new FrameLayout.LayoutParams(-1, -1));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        box.addView(progress, new FrameLayout.LayoutParams(-1, Ui.dp(this, 3)));
        show(box);

        if (saved == null || web.restoreState(saved) == null) {
            String path = getIntent().getStringExtra("path");
            web.loadUrl(Offline.ROOT + (path == null ? "" : path));
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else finish();
    }

    @Override protected void onDestroy() {
        for (Download d : downloads.values()) discard(d);
        if (saving != null) discard(saving);
        if (web != null) {
            ((FrameLayout) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }

    // ---------- 页面从安装包里读 ----------
    private final class Client extends WebViewClient {
        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri u = request.getUrl();
            if (!Offline.HOST.equalsIgnoreCase(u.getHost())) return null;   // 后端接口、头像照常联网
            return serve(u.getPath() == null ? "" : u.getPath().replaceFirst("^/", ""));
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            Offline.Kind kind = Offline.kind(url);
            if (kind == Offline.Kind.NATIVE) {
                startActivity(new Intent(WebActivity.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                finish();
                return true;
            }
            if (kind == Offline.Kind.BROWSER) {
                String path = Offline.local(url);
                Ui.browser(WebActivity.this, path != null ? App.SITE + path : url);
                return true;
            }
            String to = Offline.rewrite(url);
            if (to.equals(url)) return false;
            view.loadUrl(to);
            return true;
        }

        @Override public void onPageStarted(WebView view, String url, Bitmap icon) { progress.setVisibility(View.VISIBLE); }
        @Override public void onPageFinished(WebView view, String url) { progress.setVisibility(View.GONE); }
    }

    private WebResourceResponse serve(String path) {
        // 后端地址列表用应用里最新的那份
        if (path.equals("shared/api-config.json")) {
            JSONObject o = App.json("bases", app.net.servers().bases());
            return response("application/json", o.toString().getBytes(Net.UTF8));
        }
        String asset = Offline.asset(path);
        if (asset != null) {
            try {
                InputStream in = getAssets().open(asset);
                String mime = Offline.mime(asset);
                if (!mime.equals("text/html")) return new WebResourceResponse(mime, mime.startsWith("text/") || mime.endsWith("json") ? "utf-8" : null, in);
                String html = new String(read(in), Net.UTF8);
                return response(mime, Offline.inject(html, script()).getBytes(Net.UTF8));
            } catch (java.io.IOException missing) { /* 下面按 404 处理，绝不改从网上取 */ }
        }
        Map<String, String> headers = new HashMap<String, String>();
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", headers, new ByteArrayInputStream(new byte[0]));
    }

    private static WebResourceResponse response(String mime, byte[] data) {
        Map<String, String> headers = new HashMap<String, String>();
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse(mime, "utf-8", 200, "OK", headers, new ByteArrayInputStream(data));
    }

    private static byte[] read(InputStream in) throws java.io.IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private String template;
    private synchronized String script() throws java.io.IOException {
        if (template == null) template = new String(read(getAssets().open("bridge.js")), Net.UTF8);
        String theme = Skin.theme();
        String base = app.net.servers().peek();
        JSONObject state = App.json("user", app.user(), "token", app.token(), "av", app.prefs.getString("av", ""),
                "skin", Skin.id(), "theme", theme, "lang", Skin.lang(), "api", base == null ? "" : base);
        return template.replace("__APP__", state.toString().replace("<", "\\u003c"));
    }

    // ---------- 弹窗、选文件 ----------
    private final class Chrome extends WebChromeClient {
        @Override public void onProgressChanged(WebView view, int p) { progress.setProgress(p); }

        @Override public void onReceivedTitle(WebView view, String t) {
            if (t != null && t.length() > 0 && !t.startsWith("http") && !t.contains(Offline.HOST)) WebActivity.this.title(t);
        }

        @Override public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
            popup(message, null, result);
            return true;
        }
        @Override public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
            popup(message, new Runnable() {
                @Override public void run() { result.confirm(); }
            }, result);
            return true;
        }
        @Override public boolean onJsPrompt(WebView view, String url, String message, String value, final JsPromptResult result) {
            final EditText input = Ui.input(WebActivity.this, "", false);
            input.setText(value);
            final boolean[] ok = {false};
            Ui.ask(WebActivity.this, message, input, "确定", new Runnable() {
                @Override public void run() { ok[0] = true; result.confirm(input.getText().toString()); }
            }).setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                @Override public void onDismiss(android.content.DialogInterface d) {
                    // “确定”会先关弹窗再执行，所以等一下再判断是不是取消
                    app.main.post(new Runnable() {
                        @Override public void run() { if (!ok[0]) result.cancel(); }
                    });
                }
            });
            return true;
        }

        @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (chooser != null) chooser.onReceiveValue(null);
            chooser = callback;
            Intent i = params.createIntent();
            if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(i, PICK_FILE); }
            catch (ActivityNotFoundException e) {
                chooser = null;
                Ui.toast("没有可以选文件的应用");
                return false;
            }
            return true;
        }
    }

    /** 网页的 alert / confirm 换成应用风格的弹窗；ok 为 null 表示只是提示 */
    private void popup(String message, final Runnable ok, final JsResult result) {
        final boolean[] done = {false};
        android.app.Dialog d = Ui.ask(this, "提示", Ui.text(this, message, 15, Ui.ink(this)), "确定", ok == null ? null : new Runnable() {
            @Override public void run() { done[0] = true; ok.run(); }
        });
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface x) {
                app.main.post(new Runnable() {
                    @Override public void run() {
                        if (done[0]) return;
                        if (ok == null) result.confirm(); else result.cancel();
                    }
                });
            }
        });
    }

    // ---------- 网页 → 应用 ----------
    /** 只有安装包里的页面能调用：外部链接一律用浏览器打开 */
    private final class Bridge {
        private void ui(Runnable r) { app.main.post(r); }

        @JavascriptInterface public void auth(final String user, final String token, final String av) {
            ui(new Runnable() {
                @Override public void run() {
                    if (user.length() == 0 || token.length() == 0) {
                        // 在网页里退出了登录，或登录已失效
                        if (app.loggedIn() && token.length() == 0) app.signOut(true);
                        return;
                    }
                    if (!token.equals(app.token())) {
                        app.signOut(false);
                        app.signIn(user, token);
                        NotifyService.sync(app);
                    } else if (!user.equals(app.user())) app.prefs.edit().putString("user", user).apply();   // 改了用户名
                    app.prefs.edit().putString("av", av).apply();
                    accept();
                }
            });
        }

        /** 网页里点「私信」：交给原生聊天界面（peer 为空就回到聊天列表） */
        @JavascriptInterface public void openChat(final String peer) {
            ui(new Runnable() {
                @Override public void run() {
                    if (peer.length() == 0) startActivity(new Intent(WebActivity.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    else openChat(peer);
                }
            });
        }
        @JavascriptInterface public void activity(String kind, String where, String user) {
            if (kind.length() > 0 && kind.length() < 24 && user.equals(App.get().user())) ActivityLog.add(kind, "内置网页 · " + where, user);
        }
        @JavascriptInterface public void pref(final String key, final String value) {
            ui(new Runnable() {
                @Override public void run() {
                    boolean skin = key.equals("skin") && java.util.Arrays.asList(Skin.IDS).contains(value);
                    boolean theme = key.equals("theme") && java.util.Arrays.asList(Skin.THEMES).contains(value);
                    boolean lang = key.equals("lang") && java.util.Arrays.asList(Skin.LANG_IDS).contains(value);
                    if (skin || theme || lang) { Skin.set(key, value); accept(); }
                }
            });
        }

        @JavascriptInterface public synchronized String saveBegin(String name, String mime) {
            String id = String.valueOf(++downloadSeq);
            try {
                Download d = new Download();
                d.name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
                d.mime = mime.length() > 0 ? mime : "application/octet-stream";
                d.file = File.createTempFile("save", ".tmp", getCacheDir());
                d.out = new FileOutputStream(d.file);
                downloads.put(id, d);
            } catch (Exception e) { toast("下载失败"); }
            return id;
        }
        @JavascriptInterface public synchronized void saveChunk(String id, String base64) {
            Download d = downloads.get(id);
            if (d == null) return;
            try { d.out.write(android.util.Base64.decode(base64, android.util.Base64.DEFAULT)); }
            catch (Exception e) { saveFail(id); }
        }
        @JavascriptInterface public synchronized void saveEnd(String id) {
            final Download d = downloads.remove(id);
            if (d == null) return;
            try { d.out.close(); } catch (Exception ignored) { }
            ui(new Runnable() {
                @Override public void run() { askWhere(d); }
            });
        }
        @JavascriptInterface public synchronized void saveFail(String id) {
            Download d = downloads.remove(id);
            if (d != null) discard(d);
            toast("下载失败");
        }

        @JavascriptInterface public void copy(final String text) {
            ui(new Runnable() {
                @Override public void run() { Ui.copy(WebActivity.this, text); }
            });
        }
        @JavascriptInterface public void toast(final String text) {
            ui(new Runnable() {
                @Override public void run() { Ui.toast(text); }
            });
        }
    }

    /** 这次变化是本页引起的，不用为它重建本页（回到原生页面时它们会自己换） */
    private void accept() { refreshStamp(); }

    // ---------- 保存文件 ----------
    private static void discard(Download d) {
        try { d.out.close(); } catch (Exception ignored) { }
        d.file.delete();
    }

    private void saveAsset(String path) {
        String asset = Offline.asset(path);
        if (asset == null) return;
        try {
            Download d = new Download();
            d.name = path.substring(path.lastIndexOf('/') + 1);
            d.mime = Offline.mime(asset);
            d.file = File.createTempFile("save", ".tmp", getCacheDir());
            d.out = new FileOutputStream(d.file);
            d.out.write(read(getAssets().open(asset)));
            d.out.close();
            askWhere(d);
        } catch (Exception e) { Ui.toast("下载失败"); }
    }

    private void askWhere(Download d) {
        if (!alive()) { discard(d); return; }
        if (saving != null) discard(saving);
        saving = d;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(d.mime).putExtra(Intent.EXTRA_TITLE, d.name);
        try { startActivityForResult(i, SAVE_FILE); }
        catch (ActivityNotFoundException e) { Ui.toast("这台手机没有文件保存界面"); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == PICK_FILE && chooser != null) {
            Uri[] picked = null;
            if (result == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    picked = new Uri[data.getClipData().getItemCount()];
                    for (int i = 0; i < picked.length; i++) picked[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) picked = new Uri[]{data.getData()};
            }
            chooser.onReceiveValue(picked);
            chooser = null;
        }
        if (req == SAVE_FILE && saving != null) {
            final Download d = saving;
            saving = null;
            if (result != RESULT_OK || data == null || data.getData() == null) { discard(d); return; }
            final Uri to = data.getData();
            app.pool.execute(new Runnable() {
                @Override public void run() {
                    String message = "已保存 " + d.name;
                    try {
                        InputStream in = new FileInputStream(d.file);
                        OutputStream out = getContentResolver().openOutputStream(to);
                        try {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        } finally {
                            out.close();
                            in.close();
                        }
                    } catch (Exception e) { message = "保存失败"; }
                    d.file.delete();
                    final String m = message;
                    app.main.post(new Runnable() {
                        @Override public void run() { Ui.toast(m); }
                    });
                }
            });
        }
    }
}
