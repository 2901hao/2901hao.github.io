package com.ssy2901.hao;

import org.json.JSONArray;
import org.json.JSONObject;

/** 小喇叭：管理员发布的广播，各页面顶部滚动显示，到截止时间自动消失 */
final class Bulletins {
    private Bulletins() { }
    private static JSONArray items = new JSONArray();
    private static long skew, fetched;

    /** 还没到截止时间的广播，连成一行滚动的文字；没有则返回空串 */
    static String text() {
        StringBuilder sb = new StringBuilder();
        long now = System.currentTimeMillis() + skew;
        for (int i = 0; i < items.length(); i++) {
            JSONObject b = items.optJSONObject(i);
            if (b == null || b.optLong("expires_at") <= now) continue;
            if (sb.length() > 0) sb.append("　　•　　");
            sb.append(b.optString("body").replaceAll("\\s+", " "));
        }
        return sb.toString();
    }

    /** 从后端刷新（20 秒内不重复请求）；完成后在主线程执行 after */
    static void load(boolean force, final Runnable after) {
        final App app = App.get();
        if (!app.loggedIn()) { items = new JSONArray(); if (after != null) after.run(); return; }
        if (!force && System.currentTimeMillis() - fetched < 20000) { if (after != null) after.run(); return; }
        fetched = System.currentTimeMillis();
        app.api("/api/social/bulletin_list", null, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (r.ok()) {
                    items = r.body.optJSONArray("items") == null ? new JSONArray() : r.body.optJSONArray("items");
                    skew = r.body.optLong("now", System.currentTimeMillis()) - System.currentTimeMillis();
                }
                if (after != null) after.run();
            }
        });
    }

    static void clear() { items = new JSONArray(); fetched = 0; }
}
