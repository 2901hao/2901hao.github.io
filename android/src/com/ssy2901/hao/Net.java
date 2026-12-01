package com.ssy2901.hao;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** 后端请求（纯 Java + org.json，阻塞调用）。连不上时按 ServerSelector 换线路。 */
public final class Net {
    static final java.nio.charset.Charset UTF8 = java.nio.charset.Charset.forName("UTF-8");

    /** 一次请求的结果。status = 0 表示网络错误 */
    public static final class Res {
        public final int status;
        public final JSONObject body;
        Res(int status, JSONObject body) { this.status = status; this.body = body == null ? new JSONObject() : body; }
        public boolean ok() { return status >= 200 && status < 300 && body.optBoolean("ok"); }
        public String code() { return body.optString("code"); }
    }

    /** 只读接口：响应丢失时可以放心重发。发消息这类接口只有在“还没连上”时才重发，避免发两遍 */
    private static final Set<String> READ_ONLY = new HashSet<String>(Arrays.asList(
            "list", "post", "profile", "profile_posts", "follow_list", "user_search", "dm_list", "dm_unread", "dm_messages",
            "topic_list", "bookmark_list", "block_list", "drive_get",
            "group_list", "group_info", "group_messages", "moment_list", "moment_get", "hot", "notif_list", "unread", "sync"));

    private final ServerSelector servers;

    public Net(ServerSelector servers) { this.servers = servers; }

    public ServerSelector servers() { return servers; }

    private static final class ConnectFailed extends IOException {
        ConnectFailed(Throwable cause) { super(cause); }
    }

    /** path 形如 /api/forum/list */
    public Res post(String path, JSONObject payload) {
        byte[] data;
        try { data = payload.toString().getBytes("UTF-8"); } catch (IOException e) { return new Res(0, null); }
        String action = path.substring(path.lastIndexOf('/') + 1);
        String base = servers.get();
        try {
            return once(base, path, data, "application/json", null);
        } catch (IOException e) {
            String next = servers.failover(base);
            if (next != null && (e instanceof ConnectFailed || READ_ONLY.contains(action))) {
                try { return once(next, path, data, "application/json", null); } catch (IOException again) { return new Res(0, null); }
            }
            return new Res(0, null);
        }
    }

    /** 上传图片：正文是 base64 文本，元数据放在 X-Drive 头里 */
    public Res upload(JSONObject meta, byte[] base64) {
        try {
            String header = URLEncoder.encode(meta.toString(), "UTF-8").replace("+", "%20");
            return once(servers.get(), "/api/forum/drive_upload", base64, "text/plain", header);
        } catch (IOException e) {
            return new Res(0, null);
        }
    }

    /** 下载图片 / 文件内容；没权限或失败返回 null */
    public byte[] download(String id, String token) {
        HttpURLConnection c = null;
        try {
            byte[] data = new JSONObject().put("id", id).put("token", token).toString().getBytes("UTF-8");
            c = open(servers.get() + "/api/forum/drive_get", data, "application/json", null);
            if (c.getResponseCode() != 200) return null;
            return readAll(c.getInputStream(), 8 * 1024 * 1024);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** GET 一段内容（头像、配置文件）；失败返回 null */
    public static byte[] fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(10000);
            if (c.getResponseCode() != 200) return null;
            return readAll(c.getInputStream(), 2 * 1024 * 1024);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static HttpURLConnection open(String url, byte[] data, String type, String drive) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(drive != null ? 60000 : 15000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setInstanceFollowRedirects(false);   // 登录令牌在请求体里，不跟随跳转
            c.setRequestProperty("Content-Type", type);
            if (drive != null) c.setRequestProperty("X-Drive", drive);
            c.setFixedLengthStreamingMode(data.length);
            c.connect();
        } catch (IOException e) {
            c.disconnect();
            throw new ConnectFailed(e);
        }
        OutputStream out = c.getOutputStream();
        out.write(data);
        out.close();
        return c;
    }

    private static Res once(String base, String path, byte[] data, String type, String drive) throws IOException {
        HttpURLConnection c = open(base + path, data, type, drive);
        try {
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            JSONObject body = null;
            if (in != null) {
                String text = new String(readAll(in, 4 * 1024 * 1024), "UTF-8");
                try { body = new JSONObject(text); } catch (Exception notJson) { body = null; }
            }
            // 网关错误（线路本身坏了）按网络错误处理，换线路
            if (body == null && (status == 502 || status == 503 || status == 504 || (status >= 520 && status <= 530)))
                throw new IOException("gateway " + status);
            if (body == null && status >= 200 && status < 300) throw new IOException("not json");
            return new Res(status, body);
        } finally {
            c.disconnect();
        }
    }

    static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > max) throw new IOException("too large");
        }
        in.close();
        return out.toByteArray();
    }
}
