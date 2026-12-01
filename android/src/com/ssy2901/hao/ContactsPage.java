package com.ssy2901.hao;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

/** 通讯录：关注 / 粉丝 / 群聊，支持搜索同学 */
class ContactsPage extends MainActivity.Page {
    private static final String[] KINDS = {"following", "followers", "groups"};
    private final ScrollView scroll;
    private final LinearLayout list;
    private final EditText search;
    private final Ui.Segments tabs;
    private int kind;
    private int seq;
    private final Runnable searchNow = new Runnable() {
        @Override public void run() { refresh(); }
    };

    ContactsPage(final MainActivity a) {
        super(a);
        LinearLayout box = Ui.col(a);
        search = Ui.search(a, "搜索同学");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                a.app.main.removeCallbacks(searchNow);
                a.app.main.postDelayed(searchNow, 350);
            }
        });
        box.addView(search, Ui.margin(a, Ui.fill(), 12, 8, 12, 4));
        tabs = new Ui.Segments(a, new String[]{"关注", "粉丝", "群聊"}, 0, new Ui.Pick() {
            @Override public void pick(int n) { kind = n; search.setText(""); refresh(); }
        });
        box.addView(tabs.view, Ui.margin(a, Ui.fill(), 9, 4, 9, 6));
        list = Ui.col(a);
        box.addView(list, Ui.fill());
        scroll = Ui.scroll(a, box);
    }

    @Override View view() { return scroll; }

    @Override void refresh() {
        final int n = ++seq;
        final String q = search.getText().toString().trim();
        tabs.select(q.length() == 0 ? kind : -1);
        list.removeAllViews();
        list.addView(Ui.empty(a, "加载中…"));
        if (q.length() == 0 && kind == 2) {
            a.app.api("/api/social/group_list", null, new App.Callback() {
                @Override public void done(Net.Res r) {
                    if (n != seq || !a.alive()) return;
                    list.removeAllViews();
                    if (!r.ok()) { list.addView(Ui.empty(a, App.error(r))); return; }
                    JSONArray g = r.body.optJSONArray("groups");
                    for (int i = 0; i < g.length(); i++) {
                        final JSONObject o = g.optJSONObject(i);
                        Ui.add(list, Ui.cell(a, Ui.icon(a, R.drawable.i_group), o.optString("name"), o.optInt("members") + " 人", null, new View.OnClickListener() {
                            @Override public void onClick(View v) { a.openGroup(o.optLong("id")); }
                        }));
                    }
                    if (g.length() == 0) list.addView(Ui.empty(a, "还没有加入群聊"));
                }
            });
            return;
        }
        load(n, q, 0);
    }

    private void load(final int n, final String q, final int offset) {
        JSONObject p = q.length() > 0 ? App.json("q", q) : App.json("name", a.app.user(), "kind", KINDS[kind], "offset", offset);
        a.app.api(q.length() > 0 ? "/api/forum/user_search" : "/api/forum/follow_list", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (n != seq || !a.alive()) return;
                if (offset == 0) list.removeAllViews();
                if (!r.ok()) { list.addView(Ui.empty(a, App.error(r))); return; }
                JSONArray u = r.body.optJSONArray("users");
                for (int i = 0; u != null && i < u.length(); i++) {
                    final String name = u.optJSONObject(i).optString("username");
                    Ui.add(list, Ui.cell(a, Ui.avatar(a, name, u.optJSONObject(i).optString("av"), 40), name, null, null, new View.OnClickListener() {
                        @Override public void onClick(View v) { a.openUser(name); }
                    }));
                }
                if (list.getChildCount() == 0) list.addView(Ui.empty(a, q.length() > 0 ? "没有找到" : "这里还没有人"));
                if (r.body.optBoolean("hasMore")) {
                    final int next = offset + u.length();
                    list.addView(Ui.link(a, "加载更多", new View.OnClickListener() {
                        @Override public void onClick(View v) { list.removeView(v); load(n, q, next); }
                    }));
                }
            }
        });
    }
}
