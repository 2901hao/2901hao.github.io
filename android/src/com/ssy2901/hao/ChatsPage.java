package com.ssy2901.hao;

import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 聊天列表：私信和群聊合在一起，置顶的排前面 */
class ChatsPage extends MainActivity.Page {
    private static final class Item {
        String key, title, av, preview;
        long at, group;
        int unread;
        boolean muted;
    }

    private final ScrollView scroll;
    private final LinearLayout list;
    private final TextView notice;
    private final EditText search;
    private List<Item> items = new ArrayList<Item>();
    private boolean loading;

    ChatsPage(MainActivity a) {
        super(a);
        LinearLayout box = Ui.col(a);
        notice = Ui.soft(a, "");
        notice.setBackground(Ui.round(0x33FFC107, Ui.dp(a, 8)));
        Ui.pad(notice, 14, 8);
        notice.setVisibility(View.GONE);
        box.addView(notice, Ui.margin(a, Ui.fill(), 12, 8, 12, 0));
        search = Ui.search(a, "搜索聊天");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { draw(); }
        });
        box.addView(search, Ui.margin(a, Ui.fill(), 12, 10, 12, 8));
        list = Ui.col(a);
        list.addView(Ui.empty(a, "加载中…"));
        box.addView(list, Ui.fill());
        scroll = Ui.scroll(a, box);
    }

    @Override View view() { return scroll; }
    @Override long interval() { return 6000; }
    @Override void tick() { refresh(); }

    private Set<String> pins() {
        return new HashSet<String>(a.app.prefs.getStringSet("pins_" + a.app.user(), new HashSet<String>()));
    }

    @Override void refresh() {
        if (loading) return;
        loading = true;
        a.app.pool.execute(new Runnable() {
            @Override public void run() {
                final Net.Res dm = a.app.call("/api/forum/dm_list", null);
                final Net.Res gr = Boolean.FALSE.equals(a.app.social) ? null : a.app.call("/api/social/group_list", null);
                a.app.main.post(new Runnable() {
                    @Override public void run() {
                        loading = false;
                        apply(dm, gr);
                    }
                });
            }
        });
    }

    private void apply(Net.Res dm, Net.Res gr) {
        String warn = dm.status == 0 ? "连不上服务器，稍后自动重试" : Boolean.FALSE.equals(a.app.social) ? "后端还没有更新：群聊、动态和通知暂时不能用，私信和论坛正常" : "";
        notice.setText(warn);
        notice.setVisibility(warn.length() > 0 ? View.VISIBLE : View.GONE);
        if (!dm.ok()) {
            if (items.isEmpty()) { list.removeAllViews(); list.addView(Ui.empty(a, App.error(dm))); }
            return;
        }
        List<Item> out = new ArrayList<Item>();
        int unread = 0;
        JSONArray c = dm.body.optJSONArray("convs");
        for (int i = 0; c != null && i < c.length(); i++) {
            JSONObject o = c.optJSONObject(i), last = o.optJSONObject("last");
            Item it = new Item();
            it.title = o.optString("peer");
            it.key = "u:" + it.title;
            it.av = o.optString("av");
            it.at = last.optLong("created_at");
            it.unread = o.optInt("unread");
            String body = last.optString("body");
            it.preview = last.optBoolean("recalled") ? (last.optBoolean("mine") ? "你撤回了一条消息" : "对方撤回了一条消息")
                    : (last.optBoolean("mine") ? "我：" : "") + (body.length() > 0 ? body : "[附件]");
            unread += it.unread;
            out.add(it);
        }
        JSONArray g = gr != null && gr.ok() ? gr.body.optJSONArray("groups") : null;
        for (int i = 0; g != null && i < g.length(); i++) {
            JSONObject o = g.optJSONObject(i), m = o.optJSONObject("last");
            Item it = new Item();
            it.group = o.optLong("id");
            it.key = "g:" + it.group;
            it.title = o.optString("name");
            it.at = o.optLong("last_at");
            it.unread = o.optInt("unread");
            it.muted = o.optBoolean("muted");
            it.preview = "";
            if (m != null) {
                String body = m.optString("body");
                it.preview = "sys".equals(m.optString("kind")) ? ChatActivity.sysText(m.optJSONObject("sys"))
                        : m.optBoolean("recalled") ? m.optString("sender") + " 撤回了一条消息" : m.optString("sender") + "：" + (body.length() > 0 ? body : "[图片]");
            }
            if (!it.muted) unread += it.unread;
            out.add(it);
        }
        items = out;
        a.setChatUnread(unread);
        draw();
    }

    private void draw() {
        final Set<String> pins = pins();
        Collections.sort(items, new Comparator<Item>() {
            @Override public int compare(Item x, Item y) {
                int p = (pins.contains(y.key) ? 1 : 0) - (pins.contains(x.key) ? 1 : 0);
                return p != 0 ? p : Long.compare(y.at, x.at);
            }
        });
        String q = search.getText().toString().trim().toLowerCase();
        list.removeAllViews();
        for (final Item it : items) {
            if (q.length() > 0 && !it.title.toLowerCase().contains(q)) continue;
            View left = it.group > 0 ? Ui.icon(a, R.drawable.i_group) : Ui.avatar(a, it.title, it.av, 48);
            if (it.group > 0) {
                left.setLayoutParams(Ui.size(a, 48, 48));
                left.setBackground(Ui.round(Skin.of(a).tonal, Ui.dp(a, 48 * Skin.of(a).avatarRadius)));
            }
            LinearLayout right = Ui.col(a);
            right.setGravity(Gravity.END);
            right.addView(Ui.text(a, Ui.when(it.at), 11, Ui.soft(a)));
            LinearLayout marks = Ui.row(a);
            if (it.muted) marks.addView(Ui.glyph(a, R.drawable.i_notifications_off, Ui.soft(a), 15), Ui.margin(a, Ui.size(a, 15, 15), 0, 0, 5, 0));
            if (pins.contains(it.key)) marks.addView(Ui.glyph(a, R.drawable.i_push_pin, Ui.blue(a), 15), Ui.margin(a, Ui.size(a, 15, 15), 0, 0, 5, 0));
            marks.addView(Ui.badge(a, it.unread), new LinearLayout.LayoutParams(-2, Ui.dp(a, 18)));
            right.addView(marks, Ui.margin(a, Ui.wrap(), 0, 4, 0, 0));
            String draft = a.app.prefs.getString("draft_" + a.app.user() + "_" + it.key, "");
            LinearLayout cell = Ui.cell(a, left, it.title,
                    draft.length() > 0 ? "[草稿] " + draft : it.preview, right, new View.OnClickListener() {
                        @Override public void onClick(View v) { if (it.group > 0) a.openGroup(it.group); else a.openChat(it.title); }
                    });
            // 名字和预览各占一行，过长用省略号
            LinearLayout line = (LinearLayout) cell.getChildAt(0);
            LinearLayout mid = (LinearLayout) line.getChildAt(1);
            for (int i = 0; i < mid.getChildCount(); i++) Ui.one((TextView) mid.getChildAt(i));
            line.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    Ui.menu(a, it.title, Arrays.asList(pins.contains(it.key) ? "取消置顶" : "置顶聊天"), new Ui.Pick() {
                        @Override public void pick(int w) {
                            Set<String> p = pins();
                            if (!p.remove(it.key)) p.add(it.key);
                            a.app.prefs.edit().putStringSet("pins_" + a.app.user(), p).apply();
                            draw();
                        }
                    });
                    return true;
                }
            });
            Ui.add(list, cell);
        }
        if (list.getChildCount() == 0) list.addView(Ui.empty(a, "还没有聊天。点右下角 ＋ 找同学聊聊。"));
    }

    void add() {
        List<String> m = new ArrayList<String>();
        m.add("发起私聊");
        if (!Boolean.FALSE.equals(a.app.social)) m.add("发起群聊");
        Ui.menu(a, null, m, new Ui.Pick() {
            @Override public void pick(int w) {
                a.startActivity(new Intent(a, PickUsersActivity.class).putExtra("mode", w == 0 ? "chat" : "group"));
            }
        });
    }
}
