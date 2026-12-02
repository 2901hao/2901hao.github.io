package com.ssy2901.hao;

import org.json.JSONArray;
import org.json.JSONObject;

/** 活动记录（只存在本机）：注册、登录、退出、打开页面、切到后台、回到应用。内置网页里的记录也汇总到这里 */
final class ActivityLog {
    private ActivityLog() { }
    private static final int MAX = 400;
    private static String lastKind = "", lastWhere = "";
    private static long lastAt;

    static synchronized void add(String kind, String where, String user) {
        long now = System.currentTimeMillis();
        if (kind.equals(lastKind) && where.equals(lastWhere) && now - lastAt < 800) return;
        lastKind = kind; lastWhere = where; lastAt = now;
        try {
            JSONArray list = new JSONArray(App.get().prefs.getString("activity", "[]"));
            JSONArray out = new JSONArray();
            for (int i = Math.max(0, list.length() - MAX + 1); i < list.length(); i++) out.put(list.get(i));
            out.put(new JSONObject().put("t", now).put("u", user).put("k", kind).put("p", where));
            App.get().prefs.edit().putString("activity", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    static void add(String kind, String where) { add(kind, where, App.get().user()); }

    static JSONArray list() {
        try { return new JSONArray(App.get().prefs.getString("activity", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static void clear() { App.get().prefs.edit().remove("activity").apply(); }

    static String kindName(String k) {
        switch (k) {
            case "open": return "打开页面";
            case "view": return "浏览";
            case "hide": return "切到后台 / 离开应用";
            case "show": return "回到应用";
            case "close": return "关闭页面";
            case "login": return "登录";
            case "loginFail": return "登录失败";
            case "register": return "注册";
            case "registerFail": return "注册失败";
            case "logout": return "退出登录";
            default: return k;
        }
    }
}
