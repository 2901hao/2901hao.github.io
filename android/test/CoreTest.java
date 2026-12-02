package com.ssy2901.hao;

import org.json.JSONObject;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 不依赖 Android 的部分在电脑上测试：线路自动选择、请求、提醒整理。
 * 运行：./test.sh            （只测线路和提醒）
 *       ./test.sh http://127.0.0.1:8788   （另外对着本地模拟后端测请求）
 */
public final class CoreTest {
    private static int total, failed;
    private static void ok(boolean c, String name) {
        total++;
        if (!c) { failed++; System.out.println("FAIL " + name); }
    }

    private static final class Mem implements ServerSelector.Memory {
        final Map<String, String> m = new HashMap<String, String>();
        public String get(String k) { String v = m.get(k); return v == null ? "" : v; }
        public void put(String k, String v) { m.put(k, v); }
    }

    private static final String A = "https://a.example", B = "https://b.example", C = "https://c.example/functions/v1/api-proxy";

    private static final class Fake implements ServerSelector.Pinger {
        final Map<String, Long> ms = new HashMap<String, Long>();
        final List<String> asked = new ArrayList<String>();
        public synchronized long ping(String base) { asked.add(base); Long v = ms.get(base); return v == null ? -1 : v; }
    }

    private static ServerSelector selector(Mem mem, Fake f) {
        ServerSelector s = new ServerSelector(mem, f);
        s.setBases(Arrays.asList(A + "/", B, C));
        return s;
    }

    private static void servers() {
        Fake f = new Fake();
        f.ms.put(A, 200L); f.ms.put(B, 50L); f.ms.put(C, 30L);
        ServerSelector s = selector(new Mem(), f);
        ok(s.get().equals(A), "first server fast enough wins");
        ok(f.asked.equals(Arrays.asList(A)), "backups not probed when first is fast");

        f = new Fake(); f.ms.put(B, 300L); f.ms.put(C, 100L);
        s = selector(new Mem(), f);
        ok(s.get().equals(B), "first down: earliest good one");

        f = new Fake(); f.ms.put(A, 5000L); f.ms.put(B, 4000L); f.ms.put(C, 200L);
        s = selector(new Mem(), f);
        ok(s.get().equals(C), "much faster server wins over slow ones");

        f = new Fake();
        s = selector(new Mem(), f);
        ok(s.get().equals(A) && s.peek() == null, "all down: use first, probe again later");

        f = new Fake(); f.ms.put(A, 10L); f.ms.put(B, 10L);
        Mem mem = new Mem();
        s = selector(mem, f);
        s.get();
        f.ms.remove(A);
        ok(B.equals(s.failover(A)), "failover");
        ok(B.equals(s.failover(A)), "second failure of same server reuses the new one");
        ok(new ServerSelector(mem, f).get().equals(B), "choice remembered");

        s.setManual(C);
        ok(s.get().equals(C) && s.failover(C) == null, "manual choice is fixed");
        s.setManual(null);
        ok(s.get().equals(B), "back to automatic");

        ok(ServerSelector.clean("http://x.com") == null, "http rejected");
        ok(ServerSelector.clean("https://u@x.com") == null, "userinfo rejected");
        ok(ServerSelector.clean("https://x.com/?q") == null, "query rejected");
        ok("https://x.com/p".equals(ServerSelector.clean(" https://x.com/p// ")), "trim slash");
        s.setBases(Arrays.asList("http://bad", ""));
        ok(s.bases().size() == 3, "invalid list ignored");
    }

    private static void inbox() throws Exception {
        JSONObject r = new JSONObject("{\"dm\":[{\"id\":1,\"from\":\"bob\",\"body\":\"hi\",\"at\":1},{\"id\":2,\"from\":\"bob\",\"body\":\"\",\"at\":2}],"
                + "\"groups\":[{\"id\":7,\"group_id\":3,\"group\":\"G\",\"from\":\"amy\",\"body\":\"yo\",\"at\":3}],"
                + "\"notifs\":[{\"type\":\"post_like\",\"actor\":\"amy\",\"at\":4,\"ref\":9,\"sub\":0,\"excerpt\":\"T\"},{\"type\":\"follow\",\"actor\":\"cat\",\"at\":5,\"ref\":0,\"sub\":0,\"excerpt\":\"\"}]}");
        Inbox.Seen seen = new Inbox.Seen("");
        List<Inbox.Alert> a = Inbox.fromSync(r, seen, null, true, true, true);
        ok(a.size() == 3, "three alerts");
        ok(a.get(0).key.equals("u:bob") && a.get(0).title.equals("bob（2 条）") && a.get(0).text.equals("[图片或附件]"), "dm grouped");
        ok(a.get(1).key.equals("g:3") && a.get(1).text.equals("amy：yo"), "group alert");
        ok(a.get(2).key.equals("social") && a.get(2).text.startsWith("cat 关注了你"), "social newest");
        ok(Inbox.fromSync(r, new Inbox.Seen(seen.save()), null, true, true, true).isEmpty(), "no duplicates after restart");
        a = Inbox.fromSync(r, new Inbox.Seen(""), "u:bob", true, false, false);
        ok(a.size() == 1 && a.get(0).title.equals("2901班") && a.get(0).text.equals("收到新消息"), "open chat skipped, preview off, social off");

        JSONObject l = new JSONObject("{\"convs\":[{\"peer\":\"bob\",\"unread\":1,\"last\":{\"mine\":false,\"body\":\"x\",\"created_at\":100}},"
                + "{\"peer\":\"amy\",\"unread\":0,\"last\":{\"mine\":true,\"body\":\"y\",\"created_at\":200}}]}");
        ok(Inbox.fromDmList(l, 0, null, true, true).isEmpty(), "first look is silent");
        ok(Inbox.newest(l, 0) == 200, "newest");
        ok(Inbox.fromDmList(l, 50, null, true, true).size() == 1, "new dm");
        ok(Inbox.fromDmList(l, 100, null, true, true).isEmpty(), "already seen");
        ok(Inbox.newest(new JSONObject(), 0) == 1, "empty list marks as seen");
    }

    /** 对着本地模拟后端：第一条线路是坏的，应自动换到好的那条 */
    private static void network(String local) throws Exception {
        ServerSelector s = new ServerSelector(new Mem(), ServerSelector.HTTP);
        Field f = ServerSelector.class.getDeclaredField("bases");   // 本地测试用 http 地址，绕过 https 检查
        f.setAccessible(true);
        f.set(s, new ArrayList<String>(Arrays.asList("http://127.0.0.1:1", local)));
        Net net = new Net(s);
        String user = "java" + (System.currentTimeMillis() % 1000000);
        ok(net.post("/api/register", new JSONObject().put("username", user).put("password", "secret123")).ok(), "register");
        Net.Res r = net.post("/api/login", new JSONObject().put("username", user).put("password", "secret123"));
        ok(r.ok() && r.body.optString("token").length() > 0, "login");
        ok(local.equals(s.peek()), "picked the working server");
        String token = r.body.optString("token");
        ok(net.post("/api/forum/dm_list", new JSONObject().put("token", token)).ok(), "dm_list");
        r = net.post("/api/social/sync", new JSONObject().put("token", token).put("since", 0));
        ok(r.ok() && r.body.optLong("now") > 0 && r.body.has("unread"), "sync");
        ok(net.post("/api/forum/dm_list", new JSONObject().put("token", "bad")).status == 401, "401");
        r = net.post("/api/forum/create", new JSONObject().put("token", token).put("title", "标题").put("body", "正文"));
        ok(r.ok(), "create post");
        r = net.post("/api/forum/post", new JSONObject().put("token", token).put("id", r.body.optLong("id")));
        ok(r.ok() && r.body.getJSONObject("post").getString("body").equals("正文"), "read post, utf-8");
        // 运行中当前线路断掉
        f.set(s, new ArrayList<String>(Arrays.asList("http://127.0.0.1:1", local)));
        Field cur = ServerSelector.class.getDeclaredField("current");
        cur.setAccessible(true);
        cur.set(s, "http://127.0.0.1:1");
        ok(net.post("/api/forum/dm_list", new JSONObject().put("token", token)).ok(), "failover on connect error");
        ok(local.equals(s.peek()), "switched");
    }

    static void offline() {
        ok(Offline.kind("https://2901hao.github.io/forum/").equals(Offline.Kind.PAGE), "site page is local");
        ok(Offline.kind("https://2901hao.github.io/music/").equals(Offline.Kind.BROWSER), "music stays online");
        ok(Offline.kind("https://example.com/").equals(Offline.Kind.BROWSER), "external goes to browser");
        ok(Offline.asset("forum/index.html").equals("web/forum/index.html"), "asset path");
        ok(Offline.asset("_fonts/sans-400.otf").equals("fonts/sans-400.otf"), "font path");
        ok(Offline.asset("../secret") == null, "rejects ..");
        ok(Offline.inject("<html><head></head></html>", "var a=1;").contains("var a=1;"), "inject");
        ok(Offline.mime("a.js").contains("javascript") && Offline.mime("a.css").equals("text/css"), "mime");
    }

    static void bulletin() throws Exception {
        long now = System.currentTimeMillis();
        org.json.JSONObject r = new org.json.JSONObject().put("bulletins", new org.json.JSONArray().put(new org.json.JSONObject().put("id", 7).put("body", "周五开班会").put("created_at", now - 1000).put("expires_at", now + 100000)));
        Inbox.Seen seen = new Inbox.Seen("");
        List<Inbox.Alert> a = Inbox.fromSync(r, seen, null, true, true, true);
        ok(a.size() == 1 && a.get(0).key.equals("bulletin") && a.get(0).text.equals("周五开班会"), "bulletin alert");
        ok(Inbox.fromSync(r, seen, null, true, true, true).isEmpty(), "bulletin not repeated");
    }

    public static void main(String[] args) throws Exception {
        bulletin();
        offline();
        servers();
        inbox();
        if (args.length > 0) network(args[0]);
        System.out.println((total - failed) + "/" + total + " passed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
