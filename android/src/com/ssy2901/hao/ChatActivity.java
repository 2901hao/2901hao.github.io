package com.ssy2901.hao;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 聊天窗口：私信（user）或群聊（group） */
public class ChatActivity extends BaseActivity {
    private static final String[] EMOJI = ("😀 😄 😁 😂 🤣 😊 😇 🙂 😉 😍 🥰 😘 😋 😜 😎 🤓 🥳 😏 😒 😞 😢 😭 😤 😡 🤯 😳 😱 🤗 🤔 🤭 😶 🙄 😴 👍 👎 👌 ✌️ 👏 🙏 💪 ❤️ 💔 🔥 ✨ 🎉 🎂 🌹 ⚽ 🏀 🏆 📚 🍔 🍉").split(" ");

    private String peer;
    private long group;
    private String key, peerAv = "";
    private final TreeMap<Long, JSONObject> msgs = new TreeMap<Long, JSONObject>();
    private long peerRead;
    private boolean polling, sending, loaded;
    private LinearLayout list;
    private ScrollView scroll;
    private EditText input;
    private TextView older;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        load(getIntent());
    }

    private void load(Intent intent) {
        peer = intent.getStringExtra("user");
        group = intent.getLongExtra("group", 0);
        if (!app.loggedIn() || (peer == null && group == 0)) { finish(); return; }
        key = group > 0 ? "g:" + group : "u:" + peer;
        title(group > 0 ? "群聊" : peer);
        clearActions();
        action(R.drawable.i_more_vert, "更多", new View.OnClickListener() {
            @Override public void onClick(View v) { more(); }
        });
        LinearLayout box = Ui.col(this);
        LinearLayout history = Ui.col(this);
        older = Ui.link(this, "查看更早的消息", new View.OnClickListener() {
            @Override public void onClick(View v) { older(); }
        });
        older.setGravity(Gravity.CENTER);
        older.setVisibility(View.GONE);
        history.addView(older, Ui.fill());
        list = Ui.col(this);
        Ui.pad(list, 12, 8);
        list.addView(Ui.empty(this, "加载中…"));
        history.addView(list, Ui.fill());
        scroll = new ScrollView(this);
        scroll.addView(history);
        // 键盘弹出导致高度变小时，保持停在最新消息
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (ob > 0 && b - t < ob - ot) bottom();
            }
        });
        box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        final Skin skin = Skin.of(this);
        if (!skin.material()) box.addView(Ui.divider(this));
        LinearLayout composer = Ui.row(this);
        composer.setGravity(Gravity.BOTTOM);
        composer.setBackgroundColor(skin.material() ? skin.bg : skin.nav);
        Ui.pad(composer, 4, 6);
        final GridLayout emoji = new GridLayout(this);
        final ScrollView emojiScroll = new ScrollView(this);
        composer.addView(Ui.iconButton(this, R.drawable.i_mood, skin.soft, "表情", new View.OnClickListener() {
            @Override public void onClick(View v) { emojiScroll.setVisibility(emojiScroll.getVisibility() == View.GONE ? View.VISIBLE : View.GONE); }
        }));
        input = Ui.input(this, "输入消息", true);
        if (!skin.paper()) input.setBackground(Ui.round(skin.material() ? skin.bgAlt : skin.card, Ui.dp(this, 23)));
        input.setMinHeight(Ui.dp(this, 46));
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setMaxLines(5);
        input.setText(app.prefs.getString("draft_" + app.user() + "_" + key, ""));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { app.prefs.edit().putString("draft_" + app.user() + "_" + key, e.toString()).apply(); }
        });
        composer.addView(input, Ui.grow());
        composer.addView(Ui.iconButton(this, R.drawable.i_image, skin.soft, "发图片", new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickImages(false, new PickImages() {
                    @Override public void picked(List<Uri> uris) { send("", uris.get(0)); }
                });
            }
        }));
        ImageView sendButton = Ui.iconButton(this, R.drawable.i_send, skin.onPrimary, "发送", null);
        Ui.clickable(sendButton, Ui.round(skin.primary, Ui.dp(this, skin.paper() ? 2 : 23)), Ui.dp(this, skin.paper() ? 2 : 23), new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = input.getText().toString().trim();
                if (t.length() == 0) return;
                if (t.codePointCount(0, t.length()) > 500) { Ui.toast("消息最多 500 字"); return; }
                send(t, null);
            }
        });
        composer.addView(sendButton);
        box.addView(composer, Ui.fill());
        emoji.setColumnCount(8);
        int cell = getResources().getDisplayMetrics().widthPixels / 8;
        for (final String e : EMOJI) {
            TextView t = Ui.text(this, e, 24, Ui.ink(this));
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int s = Math.max(0, input.getSelectionStart()), n = Math.max(s, input.getSelectionEnd());
                    input.getText().replace(s, n, e);
                }
            });
            emoji.addView(t, new android.view.ViewGroup.LayoutParams(cell, Ui.dp(this, 44)));
        }
        emojiScroll.addView(emoji);
        emojiScroll.setBackgroundColor(skin.material() ? skin.bg : skin.nav);
        emojiScroll.setVisibility(View.GONE);
        box.addView(emojiScroll, new LinearLayout.LayoutParams(-1, Ui.dp(this, 180)));
        show(box);
        poll();
        every(4000, new Runnable() {
            @Override public void run() { poll(); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        app.openChat = key;
        if (key != null) Notifier.cancel(this, key);
    }
    @Override protected void onPause() {
        app.openChat = null;
        super.onPause();
    }

    private String path(String dm, String grp) { return group > 0 ? "/api/social/" + grp : "/api/forum/" + dm; }
    private JSONObject params(Object... extra) {
        JSONObject o = App.json(extra);
        try { if (group > 0) o.put("id", group); else o.put("with", peer); } catch (Exception ignored) { }
        return o;
    }

    private void poll() {
        if (polling) return;
        polling = true;
        final long after = msgs.isEmpty() ? 0 : msgs.lastKey();
        app.api(path("dm_messages", "group_messages"), params("after", after), new App.Callback() {
            @Override public void done(Net.Res r) {
                polling = false;
                if (!alive()) return;
                if (!r.ok()) {
                    if (!loaded) { list.removeAllViews(); list.addView(Ui.empty(ChatActivity.this, App.error(r))); }
                    return;
                }
                boolean changed = !loaded;
                if (!loaded) older.setVisibility(r.body.optBoolean("hasMore") ? View.VISIBLE : View.GONE);
                loaded = true;
                changed |= merge(r.body.optJSONArray("messages"));
                if (group > 0) {
                    JSONObject g = r.body.optJSONObject("group");
                    if (g != null) title(g.optString("name"));
                    JSONArray rc = r.body.optJSONArray("recalled");
                    for (int i = 0; rc != null && i < rc.length(); i++) {
                        JSONObject m = msgs.get(rc.optLong(i));
                        if (m != null && !m.optBoolean("recalled")) { try { m.put("recalled", true); } catch (Exception ignored) { } changed = true; }
                    }
                } else {
                    JSONObject p = r.body.optJSONObject("peer");
                    if (p != null) peerAv = p.optString("av");
                    long pr = r.body.optLong("peer_read");
                    if (pr != peerRead) { peerRead = pr; changed = true; }
                }
                if (changed) {
                    boolean stick = after == 0 || atBottom();
                    draw();
                    if (stick) bottom();
                }
            }
        });
    }

    private boolean merge(JSONArray a) {
        boolean added = false;
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject m = a.optJSONObject(i);
            if (msgs.put(m.optLong("id"), m) == null) added = true;
        }
        return added;
    }

    private boolean atBottom() {
        View child = scroll.getChildAt(0);
        return child.getHeight() - scroll.getHeight() - scroll.getScrollY() < Ui.dp(this, 100);
    }
    private void bottom() {
        scroll.post(new Runnable() {
            @Override public void run() { scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); }
        });
    }

    private void older() {
        if (msgs.isEmpty()) return;
        api(path("dm_messages", "group_messages"), params("before", msgs.firstKey()), new App.Callback() {
            @Override public void done(Net.Res r) {
                final int from = scroll.getChildAt(0).getHeight() - scroll.getScrollY();
                merge(r.body.optJSONArray("messages"));
                older.setVisibility(r.body.optBoolean("hasMore") ? View.VISIBLE : View.GONE);
                draw();
                scroll.post(new Runnable() {
                    @Override public void run() { scroll.scrollTo(0, scroll.getChildAt(0).getHeight() - from); }
                });
            }
        });
    }

    static String sysText(JSONObject d) {
        if (d == null) return "";
        StringBuilder users = new StringBuilder();
        JSONArray u = d.optJSONArray("users");
        for (int i = 0; u != null && i < u.length(); i++) users.append(i > 0 ? "、" : "").append(u.optString(i));
        String by = d.optString("by"), name = d.optString("name"), t = d.optString("t");
        if (t.equals("create")) return by + " 发起了群聊，成员：" + users;
        if (t.equals("invite")) return by + " 邀请 " + users + " 加入群聊";
        if (t.equals("leave")) return by + " 退出了群聊";
        if (t.equals("kick")) return by + " 将 " + users + " 移出群聊";
        if (t.equals("rename")) return by + " 将群名改为“" + name + "”";
        if (t.equals("notice")) return by + " 更新了群公告：" + name;
        return "";
    }

    private TextView center(String s) {
        TextView t = Ui.text(this, s, 12, Ui.soft(this));
        t.setGravity(Gravity.CENTER);
        Ui.pad(t, 20, 6);
        return t;
    }

    private void draw() {
        list.removeAllViews();
        long last = 0;
        final String me = app.user();
        int maxBubble = getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 120);
        Skin skin = Skin.of(this);
        for (Map.Entry<Long, JSONObject> e : msgs.entrySet()) {
            final long id = e.getKey();
            final JSONObject m = e.getValue();
            long at = m.optLong("created_at");
            if (at - last > 5 * 60000) list.addView(center(Ui.when(at)), Ui.fill());
            last = at;
            if ("sys".equals(m.optString("kind"))) { list.addView(center(sysText(m.optJSONObject("sys"))), Ui.fill()); continue; }
            final boolean mine = m.optBoolean("mine");
            final String sender = group > 0 ? m.optString("sender") : (mine ? me : peer);
            if (m.optBoolean("recalled")) { list.addView(center((mine ? "你" : sender) + " 撤回了一条消息"), Ui.fill()); continue; }
            final String body = m.optString("body");
            View.OnLongClickListener actions = new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { messageMenu(id, m, mine, body); return true; }
            };
            LinearLayout col = Ui.col(this);
            col.setGravity(mine ? Gravity.END : Gravity.START);
            if (group > 0 && !mine) col.addView(Ui.text(this, sender, 12, Ui.soft(this)));
            if (body.length() > 0) {
                TextView b = Ui.text(this, body, 16, Ui.ink(this));
                b.setTextColor(mine ? skin.mineFg : skin.ink);
                b.setMaxWidth(maxBubble);
                Ui.pad(b, 14, 9);
                b.setBackground(bubble(skin, mine));
                b.setOnLongClickListener(actions);
                col.addView(b, Ui.wrap());
            }
            JSONArray atts = m.optJSONArray("atts");
            for (int i = 0; atts != null && i < atts.length(); i++) {
                JSONObject a = atts.optJSONObject(i);
                if ("img".equals(a.optString("kind"))) {
                    ImageView img = new ImageView(this);
                    img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    Images.drive(img, a.optString("id"));
                    img.setOnLongClickListener(actions);
                    col.addView(img, Ui.margin(this, Ui.size(this, 180, 180), 0, 2, 0, 0));
                } else {
                    TextView file = Ui.link(this, a.optString("name") + (group > 0 ? "" : "（打开下载）"), new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (group == 0) Ui.page(ChatActivity.this, "forum/#/dm/" + Uri.encode(peer) + "?raw", "私信附件");
                        }
                    });
                    Ui.leading(file, R.drawable.i_attach_file, Ui.soft(this), 16);
                    col.addView(file);
                }
            }
            if (group == 0 && mine && id <= peerRead) col.addView(Ui.text(this, "已读", 11, Ui.soft(this)));
            View av = Ui.avatar(this, sender, mine ? app.prefs.getString("av", "") : (group > 0 ? m.optString("av") : peerAv), 38);
            av.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openUser(sender); }
            });
            LinearLayout line = Ui.row(this);
            line.setGravity(Gravity.TOP | (mine ? Gravity.END : Gravity.START));
            if (mine) {
                line.addView(col, Ui.margin(this, Ui.wrap(), 0, 0, 8, 0));
                line.addView(av);
            } else {
                line.addView(av);
                line.addView(col, Ui.margin(this, Ui.wrap(), 8, 0, 0, 0));
            }
            list.addView(line, Ui.margin(this, Ui.fill(), 0, 0, 0, 10));
        }
        if (list.getChildCount() == 0) list.addView(Ui.empty(this, "还没有消息，打个招呼吧"));
    }

    /** 气泡：靠头像一侧的上角收小（纸白风统一方角带细线） */
    private Drawable bubble(Skin s, boolean mine) {
        int r = Ui.dp(this, s.bubbleRadius), small = Ui.dp(this, s.paper() ? 2 : 4);
        GradientDrawable g = Ui.round(mine ? s.mine : s.their, r);
        g.setCornerRadii(new float[]{mine ? r : small, mine ? r : small, mine ? small : r, mine ? small : r, r, r, r, r});
        if (s.paper() || (!mine && s.material() && !s.dark)) g.setStroke(1, s.line);
        return g;
    }

    private void messageMenu(final long id, final JSONObject m, boolean mine, final String body) {
        final List<String> items = new ArrayList<String>();
        if (body.length() > 0) items.add("复制");
        long limit = group > 0 ? 120000 : 600000;
        if (mine && System.currentTimeMillis() - m.optLong("created_at") < limit) items.add("撤回");
        if (group == 0 && !mine) items.add("举报这条消息");
        if (items.isEmpty()) return;
        Ui.menu(this, null, items, new Ui.Pick() {
            @Override public void pick(int w) {
                String c = items.get(w);
                if (c.equals("复制")) Ui.copy(ChatActivity.this, body);
                else if (c.equals("撤回")) api(path("dm_recall", "group_recall"), App.json("id", id), new App.Callback() {
                    @Override public void done(Net.Res r) {
                        try { m.put("recalled", true); } catch (Exception ignored) { }
                        draw();
                    }
                });
                else Ui.prompt(ChatActivity.this, "举报原因（只有这条消息会交给管理员）", "", true, new Ui.Text() {
                    @Override public void ok(String reason) {
                        api("/api/forum/dm_report", App.json("with", peer, "ids", Arrays.asList(id), "reason", reason), new App.Callback() {
                            @Override public void done(Net.Res r) { Ui.toast("已提交举报"); }
                        });
                    }
                });
            }
        });
    }

    private void send(final String body, final Uri image) {
        if (sending) return;
        sending = true;
        if (image != null) Ui.toast("图片上传中…");
        app.pool.execute(new Runnable() {
            @Override public void run() {
                Net.Res r = null;
                String problem = null;
                try {
                    List<String> att = new ArrayList<String>();
                    if (image != null) att.add(Images.upload(ChatActivity.this, image));
                    JSONObject p = App.json("body", body, "att", att);
                    if (group > 0) p.put("id", group); else p.put("to", peer);
                    r = app.call(path("dm_send", "group_send"), p);
                } catch (Exception e) { problem = e.getMessage(); }
                final Net.Res res = r;
                final String err = problem;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        sending = false;
                        if (!alive()) return;
                        if (res != null && res.ok()) {
                            if (image == null && input.getText().toString().trim().equals(body)) input.setText("");
                            polling = false;
                            poll();
                            bottom();
                        } else if (res == null) Ui.toast(err == null ? "发送失败" : err);
                        else if (res.status != 401) Ui.toast(App.error(res));
                    }
                });
            }
        });
    }

    private void more() {
        if (group > 0) { startActivity(new Intent(this, GroupActivity.class).putExtra("id", group)); return; }
        final Set<String> pins = new HashSet<String>(app.prefs.getStringSet("pins_" + app.user(), new HashSet<String>()));
        Ui.menu(this, peer, Arrays.asList("查看资料", pins.contains(key) ? "取消置顶" : "置顶聊天", "清空聊天记录"), new Ui.Pick() {
            @Override public void pick(int w) {
                if (w == 0) openUser(peer);
                else if (w == 1) {
                    if (!pins.remove(key)) pins.add(key);
                    app.prefs.edit().putStringSet("pins_" + app.user(), pins).apply();
                } else Ui.confirm(ChatActivity.this, "清空聊天记录", "只清空你这边的记录，对方不受影响。", new Runnable() {
                    @Override public void run() {
                        api("/api/forum/dm_clear", App.json("with", peer), new App.Callback() {
                            @Override public void done(Net.Res r) { msgs.clear(); older.setVisibility(View.GONE); draw(); }
                        });
                    }
                });
            }
        });
    }
}
