package com.ssy2901.hao;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 全局状态：登录信息、后端线路、后台线程 */
public class App extends Application {
    public static final String SITE = "https://2901hao.github.io/";

    private static App self;
    public SharedPreferences prefs;
    public Net net;
    public final Handler main = new Handler(Looper.getMainLooper());
    public final ExecutorService pool = Executors.newFixedThreadPool(5);
    /** 图片单独排队，一屏头像不会把接口请求堵在后面 */
    public final ExecutorService images = Executors.newFixedThreadPool(3);
    /** null = 还不知道；false = 后端还没部署群聊 / 动态 */
    public volatile Boolean social;
    /** 正在前台打开的聊天（u:名字 / g:编号），它的新消息不弹通知 */
    public volatile String openChat;

    public interface Callback { void done(Net.Res r); }

    public static App get() { return self; }

    @Override public void onCreate() {
        super.onCreate();
        self = this;
        prefs = getSharedPreferences("app", Context.MODE_PRIVATE);
        net = new Net(new ServerSelector(new ServerSelector.Memory() {
            @Override public String get(String k) { return prefs.getString("srv_" + k, ""); }
            @Override public void put(String k, String v) { prefs.edit().putString("srv_" + k, v).apply(); }
        }, ServerSelector.HTTP));
        Notifier.createChannels(this);
        refreshConfig();
    }

    /** 从网站读最新的后端地址列表（和网页版用同一个文件） */
    public void refreshConfig() {
        pool.execute(new Runnable() {
            @Override public void run() {
                try {
                    byte[] data = Net.fetch(SITE + "shared/api-config.json");
                    if (data == null) return;
                    JSONArray a = new JSONObject(new String(data, "UTF-8")).getJSONArray("bases");
                    List<String> list = new ArrayList<String>();
                    for (int i = 0; i < a.length(); i++) list.add(a.getString(i));
                    net.servers().setBases(list);
                } catch (Exception ignored) { /* 读不到就用上次的 / 内置的 */ }
            }
        });
    }

    public String user() { return prefs.getString("user", ""); }
    public String token() { return prefs.getString("token", ""); }
    /** 和网页版 shared/auth.js 的 isAdmin 一致；真正的权限由后端按登录令牌判断 */
    public boolean isAdmin() {
        String u = user().trim().toLowerCase(java.util.Locale.ROOT);
        return u.equals("admin") || u.equals("root");
    }
    public boolean loggedIn() { return user().length() > 0 && token().length() > 0; }

    public void signIn(String user, String token) {
        prefs.edit().putString("user", user).putString("token", token).remove("since").remove("since_dm").remove("seen").apply();
    }

    /** 清掉登录状态，停掉后台提醒，回到登录页 */
    public void signOut(boolean showLogin) {
        if (loggedIn()) ActivityLog.add("logout", "应用");
        Bulletins.clear();
        prefs.edit().remove("user").remove("token").remove("since").remove("since_dm").remove("seen").remove("av").apply();
        stopService(new Intent(this, NotifyService.class));
        Notifier.cancelAll(this);
        Images.clear();
        if (showLogin) startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    /** 带登录令牌的阻塞请求（后台线程里用） */
    public Net.Res call(String path, JSONObject p) {
        final String token = token();
        if (p == null) p = new JSONObject();
        try { p.put("token", token); } catch (Exception ignored) { }
        boolean isSocial = path.startsWith("/api/social/");
        Net.Res r = net.post(path, p);
        if (isSocial) {
            // 没部署时，这个地址会返回不带错误码的 404 / 405
            if ((r.status == 404 || r.status == 405) && r.code().length() == 0) {
                social = Boolean.FALSE;
                try { r = new Net.Res(404, new JSONObject().put("code", "nosocial").put("error", "后端还没有更新，群聊、动态和通知暂时不能用")); } catch (Exception ignored) { }
            } else if (r.status > 0) social = Boolean.TRUE;
        }
        if (r.status == 401 && token.length() > 0) {
            main.post(new Runnable() {
                @Override public void run() { if (token.equals(token())) signOut(true); }
            });
        }
        return r;
    }

    /** 异步请求，结果回到主线程 */
    public void api(final String path, final JSONObject p, final Callback cb) {
        pool.execute(new Runnable() {
            @Override public void run() {
                final Net.Res r = call(path, p);
                if (cb != null) main.post(new Runnable() {
                    @Override public void run() { cb.done(r); }
                });
            }
        });
    }

    public static String error(Net.Res r) {
        if (r.status == 0) return "连不上服务器，请检查网络";
        String e = r.body.optString("error");
        if (r.status == 404 && e.equals("not found")) return "服务器还没有更新到支持这个功能的版本（需要合并并部署 2901hao/api 的 claude/announcements 分支）";
        return e.length() > 0 ? e + r.body.optString("nouser") : "操作失败（" + r.status + "）";
    }

    /** 拼请求参数：json("id", 1, "body", "x") */
    public static JSONObject json(Object... kv) {
        JSONObject o = new JSONObject();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1] instanceof List ? new JSONArray((List<?>) kv[i + 1]) : kv[i + 1]);
        } catch (Exception ignored) { }
        return o;
    }
}
