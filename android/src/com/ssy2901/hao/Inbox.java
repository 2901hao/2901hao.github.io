package com.ssy2901.hao;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** 把后端返回的内容整理成要弹的提醒（纯 Java + org.json，可以在电脑上单独测试） */
final class Inbox {
    private Inbox() { }

    private static final int SEEN_MAX = 300;

    static final class Alert {
        /** 聊天：u:名字 / g:编号；互动通知：social */
        String key;
        String title, text;
    }

    /** 已经提醒过的条目。后端查询会向前多看几秒，靠它避免重复提醒 */
    static final class Seen {
        private final LinkedHashSet<String> set = new LinkedHashSet<String>();
        Seen(String saved) {
            if (saved != null) for (String s : saved.split("\n")) if (s.length() > 0) set.add(s);
        }
        boolean add(String id) {
            if (!set.add(id)) return false;
            Iterator<String> it = set.iterator();
            while (set.size() > SEEN_MAX) { it.next(); it.remove(); }
            return true;
        }
        String save() {
            StringBuilder sb = new StringBuilder();
            for (String s : set) sb.append(s).append('\n');
            return sb.toString();
        }
    }

    private static final class Chat {
        String title, last;
        int n;
    }

    private static void collect(Map<String, Chat> chats, String key, String title, String line) {
        Chat c = chats.get(key);
        if (c == null) { c = new Chat(); chats.put(key, c); }
        c.title = title;
        c.last = line;
        c.n++;
    }

    private static List<Alert> chatAlerts(Map<String, Chat> chats, boolean preview) {
        List<Alert> out = new ArrayList<Alert>();
        for (Map.Entry<String, Chat> e : chats.entrySet()) {
            Chat c = e.getValue();
            Alert a = new Alert();
            a.key = e.getKey();
            a.title = preview ? c.title + (c.n > 1 ? "（" + c.n + " 条）" : "") : "2901班";
            a.text = preview ? c.last : "收到新消息";
            out.add(a);
        }
        return out;
    }

    /** 通知的一句话说明（通知页和后台提醒共用） */
    static String describe(String type) {
        if ("post_reply".equals(type)) return "回复了你的帖子";
        if ("comment_reply".equals(type)) return "回复了你的评论";
        if ("post_like".equals(type)) return "赞了你的帖子";
        if ("comment_like".equals(type)) return "赞了你的评论";
        if ("follow".equals(type)) return "关注了你";
        if ("moment_like".equals(type)) return "赞了你的动态";
        if ("moment_comment".equals(type)) return "评论了动态";
        if ("repost".equals(type)) return "转发了你的动态";
        if ("mention".equals(type)) return "在动态里提到了你";
        return "和你互动了";
    }

    private static String body(String s) { return s.length() > 0 ? s : "[图片或附件]"; }

    /** /api/social/sync 的返回 */
    static List<Alert> fromSync(JSONObject r, Seen seen, String openChat, boolean messages, boolean social, boolean preview) {
        Map<String, Chat> chats = new LinkedHashMap<String, Chat>();
        JSONArray dm = r.optJSONArray("dm");
        for (int i = 0; dm != null && i < dm.length(); i++) {
            JSONObject m = dm.optJSONObject(i);
            String from = m.optString("from"), key = "u:" + from;
            if (seen.add("d" + m.optLong("id")) && messages && !key.equals(openChat)) collect(chats, key, from, body(m.optString("body")));
        }
        JSONArray groups = r.optJSONArray("groups");
        for (int i = 0; groups != null && i < groups.length(); i++) {
            JSONObject m = groups.optJSONObject(i);
            String key = "g:" + m.optLong("group_id");
            if (seen.add("g" + m.optLong("id")) && messages && !key.equals(openChat))
                collect(chats, key, m.optString("group"), m.optString("from") + "：" + body(m.optString("body")));
        }
        List<Alert> out = chatAlerts(chats, preview);

        JSONArray notifs = r.optJSONArray("notifs");
        JSONObject newest = null;
        int fresh = 0;
        for (int i = 0; notifs != null && i < notifs.length(); i++) {
            JSONObject n = notifs.optJSONObject(i);
            String id = "n" + n.optString("type") + "|" + n.optString("actor") + "|" + n.optLong("at") + "|" + n.optLong("ref") + "|" + n.optLong("sub");
            if (!seen.add(id)) continue;
            fresh++;
            if (newest == null || n.optLong("at") > newest.optLong("at")) newest = n;
        }
        if (social && newest != null) {
            Alert a = new Alert();
            a.key = "social";
            a.title = fresh > 1 ? "有 " + fresh + " 条新通知" : "新通知";
            String excerpt = newest.optString("excerpt").replace('\n', ' ');
            a.text = preview ? newest.optString("actor") + " " + describe(newest.optString("type"))
                    + (excerpt.length() > 0 ? "：" + excerpt : "") : "点开查看";
            out.add(a);
        }
        // 小喇叭：6 小时内发布的新广播弹一条通知
        JSONArray bl = r.optJSONArray("bulletins");
        String latest = null;
        for (int i = 0; bl != null && i < bl.length(); i++) {
            JSONObject b = bl.optJSONObject(i);
            boolean isNew = seen.add("b" + b.optLong("id"));
            if (isNew && social && latest == null && System.currentTimeMillis() - b.optLong("created_at") < 6 * 3600 * 1000L) latest = b.optString("body");
        }
        if (latest != null) {
            Alert a = new Alert();
            a.key = "bulletin";
            a.title = "小喇叭";
            a.text = latest;
            out.add(a);
        }
        return out;
    }

    /** 后端还没部署 sync 时，用私信会话列表代替。since 是上次见过的最新消息时间 */
    static List<Alert> fromDmList(JSONObject r, long since, String openChat, boolean messages, boolean preview) {
        Map<String, Chat> chats = new LinkedHashMap<String, Chat>();
        JSONArray convs = r.optJSONArray("convs");
        for (int i = 0; convs != null && i < convs.length(); i++) {
            JSONObject c = convs.optJSONObject(i), last = c.optJSONObject("last");
            if (last == null || last.optBoolean("mine") || last.optBoolean("recalled") || c.optInt("unread") <= 0) continue;
            String peer = c.optString("peer"), key = "u:" + peer;
            if (since > 0 && last.optLong("created_at") > since && messages && !key.equals(openChat))
                collect(chats, key, peer, body(last.optString("body")));
        }
        return chatAlerts(chats, preview);
    }

    /** 会话列表里最新的消息时间；至少为 1，表示“已经看过一次” */
    static long newest(JSONObject r, long since) {
        long max = Math.max(1, since);
        JSONArray convs = r.optJSONArray("convs");
        for (int i = 0; convs != null && i < convs.length(); i++) {
            JSONObject last = convs.optJSONObject(i).optJSONObject("last");
            if (last != null) max = Math.max(max, last.optLong("created_at"));
        }
        return max;
    }
}
