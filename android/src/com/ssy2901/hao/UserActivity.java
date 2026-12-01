package com.ssy2901.hao;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.Arrays;

/** 个人主页：资料、关注、发消息、TA 的动态 */
public class UserActivity extends BaseActivity {
    private String name;
    private LinearLayout head;
    private MomentList moments;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        name = getIntent().getStringExtra("name");
        if (!app.loggedIn() || name == null) { finish(); return; }
        title("个人主页");
        LinearLayout box = Ui.col(this);
        head = Ui.col(this);
        head.addView(Ui.empty(this, "加载中…"));
        box.addView(head, Ui.fill());
        moments = new MomentList(this, App.json("feed", "user", "name", name));
        box.addView(moments.view, Ui.fill());
        show(Ui.scroll(this, box));
    }

    @Override protected void onResume() {
        super.onResume();
        if (moments == null) return;
        load();
        moments.reload();
    }

    private void load() {
        app.api("/api/forum/profile", App.json("name", name), new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                if (!r.ok()) { head.removeAllViews(); head.addView(Ui.empty(UserActivity.this, App.error(r))); return; }
                draw(r.body.optJSONObject("profile"));
            }
        });
    }

    private void draw(final JSONObject p) {
        head.removeAllViews();
        final boolean me = p.optBoolean("is_me"), followed = p.optBoolean("followed_by_me"), blocked = p.optBoolean("i_blocked");
        final String user = p.optString("username");
        LinearLayout c = Ui.col(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(c, 18, 18);
        c.addView(Ui.avatar(this, user, p.optString("av"), 80), Ui.size(this, 80, 80));
        // 名字单独占一整行，长名字换行显示，不和按钮抢宽度
        TextView n = Ui.headline(this, user, 22);
        n.setGravity(Gravity.CENTER);
        n.setTextIsSelectable(true);
        c.addView(n, Ui.margin(this, Ui.fill(), 0, 10, 0, 2));
        String tag = p.optBoolean("is_admin") ? "管理员" : p.optBoolean("is_mod") ? "版主" : "";
        if (p.optBoolean("follows_me")) tag += (tag.length() > 0 ? " · " : "") + (followed ? "互相关注" : "关注了你");
        if (tag.length() > 0) c.addView(Ui.soft(this, tag));
        String bio = p.optString("bio");
        TextView b = Ui.text(this, bio.length() > 0 ? bio : "这个人还没有写简介", 14, bio.length() > 0 ? Ui.ink(this) : Ui.soft(this));
        b.setGravity(Gravity.CENTER);
        c.addView(b, Ui.margin(this, Ui.fill(), 0, 8, 0, 10));
        LinearLayout stats = Ui.row(this);
        stats.addView(stat(p.optInt("following"), "关注"), Ui.grow());
        stats.addView(stat(p.optInt("followers"), "粉丝"), Ui.grow());
        stats.addView(stat(p.optInt("post_count"), "帖子"), Ui.grow());
        stats.addView(stat(p.optInt("likes_received"), "获赞"), Ui.grow());
        c.addView(stats, Ui.fill());
        if (!me) {
            LinearLayout acts = Ui.row(this);
            acts.addView(Ui.button(this, followed ? "已关注" : "关注", !followed, new View.OnClickListener() {
                @Override public void onClick(View v) { act("/api/forum/follow", App.json("name", user, "on", !followed)); }
            }), Ui.grow());
            acts.addView(Ui.button(this, "发消息", false, new View.OnClickListener() {
                @Override public void onClick(View v) { openChat(user); }
            }), Ui.margin(this, Ui.grow(), 10, 0, 0, 0));
            acts.addView(Ui.iconButton(this, R.drawable.i_more_vert, Ui.ink(this), "更多", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.menu(UserActivity.this, user, Arrays.asList(blocked ? "取消拉黑" : "拉黑"), new Ui.Pick() {
                        @Override public void pick(int w) {
                            if (blocked) act("/api/forum/block", App.json("name", user, "on", false));
                            else Ui.confirm(UserActivity.this, "拉黑 " + user, "拉黑后互相取消关注，对方不能给你发私信。", new Runnable() {
                                @Override public void run() { act("/api/forum/block", App.json("name", user, "on", true)); }
                            });
                        }
                    });
                }
            }), Ui.margin(this, Ui.size(this, 46, 46), 6, 0, 0, 0));
            c.addView(acts, Ui.margin(this, Ui.fill(), 0, 14, 0, 0));
        }
        head.addView(Ui.card(this, c));
        LinearLayout more = Ui.group(this);
        Ui.into(more, Ui.cell(this, Ui.icon(this, R.drawable.i_forum_o), me ? "我的论坛主页" : "TA 的论坛主页", "帖子、评论、收藏", Ui.glyph(this, R.drawable.i_chevron_right, Ui.soft(this), 20), new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.page(UserActivity.this, "forum/#/u/" + Uri.encode(user), "论坛主页"); }
        }));
        head.addView(more);
        head.addView(Ui.section(this, "动态"));
        Fonts.apply(head);
    }

    private View stat(int n, String label) {
        LinearLayout c = Ui.col(this);
        c.setGravity(Gravity.CENTER);
        TextView v = Ui.headline(this, String.valueOf(n), 19);
        c.addView(v, Ui.wrap());
        c.addView(Ui.soft(this, label), Ui.wrap());
        return c;
    }

    private void act(String path, JSONObject p) {
        api(path, p, new App.Callback() {
            @Override public void done(Net.Res r) { load(); }
        });
    }
}
