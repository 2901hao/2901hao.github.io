package com.ssy2901.hao;

import android.content.Intent;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 动态列表和单条动态卡片（动态页、个人主页、话题页共用） */
class MomentList {
    private final BaseActivity a;
    private final JSONObject query;
    final LinearLayout view;
    private int seq;

    MomentList(BaseActivity a, JSONObject query) {
        this.a = a;
        this.query = query;
        view = Ui.col(a);
    }

    void reload() {
        if (view.getChildCount() == 0) view.addView(Ui.empty(a, "加载中…"));
        load(++seq, 0);
    }

    private void load(final int n, final long before) {
        JSONObject p;
        try { p = new JSONObject(query.toString()).put("before", before); } catch (Exception e) { return; }
        a.app.api("/api/social/moment_list", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (n != seq || !a.alive()) return;
                if (before == 0) view.removeAllViews();
                if (!r.ok()) { view.addView(Ui.empty(a, App.error(r))); return; }
                JSONArray m = r.body.optJSONArray("moments");
                long last = 0;
                for (int i = 0; i < m.length(); i++) {
                    view.addView(card(m.optJSONObject(i), false), Ui.fill());
                    last = m.optJSONObject(i).optLong("id");
                }
                if (view.getChildCount() == 0) view.addView(Ui.empty(a, "还没有动态，发第一条吧"));
                if (r.body.optBoolean("hasMore")) {
                    final long next = last;
                    TextView more = Ui.link(a, "加载更多", new View.OnClickListener() {
                        @Override public void onClick(View v) { view.removeView(v); load(n, next); }
                    });
                    more.setGravity(android.view.Gravity.CENTER);
                    view.addView(more, Ui.fill());
                }
            }
        });
    }

    private View images(JSONArray atts) {
        if (atts == null || atts.length() == 0) return null;
        GridLayout g = new GridLayout(a);
        g.setColumnCount(atts.length() == 1 ? 1 : 3);
        int side = atts.length() == 1 ? 180 : Math.min(100, (int) ((a.getResources().getDisplayMetrics().widthPixels / a.getResources().getDisplayMetrics().density - 90) / 3));
        for (int i = 0; i < atts.length(); i++) {
            ImageView v = new ImageView(a);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Images.drive(v, atts.optJSONObject(i).optString("id"));
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = Ui.dp(a, side);
            p.height = Ui.dp(a, side);
            p.setMargins(0, Ui.dp(a, 4), Ui.dp(a, 4), 0);
            g.addView(v, p);
        }
        return g;
    }

    private TextView author(final String name) {
        TextView t = Ui.title(a, name);
        t.setTextColor(Ui.blue(a));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.openUser(name); }
        });
        return t;
    }

    private TextView body(String s) {
        TextView t = Ui.text(a, s, 15, Ui.ink(a));
        Ui.pad(t, 0, 3);
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { Ui.copy(a, ((TextView) v).getText().toString()); return true; }
        });
        return t;
    }

    View card(final JSONObject m, final boolean detail) {
        final LinearLayout outer = Ui.col(a);
        fillCard(outer, m, detail);
        return outer;
    }

    private void fillCard(final LinearLayout outer, final JSONObject m, final boolean detail) {
        outer.removeAllViews();
        final long id = m.optLong("id");
        final String who = m.optString("author");
        LinearLayout r = Ui.row(a);
        r.setGravity(android.view.Gravity.TOP);
        r.setBackgroundColor(Ui.card(a));
        Ui.pad(r, 14, 12);
        View av = Ui.avatar(a, who, m.optString("av"), 42);
        av.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.openUser(who); }
        });
        r.addView(av, Ui.margin(a, Ui.size(a, 42, 42), 0, 0, 10, 0));
        LinearLayout c = Ui.col(a);
        c.addView(author(who));
        String vis = m.optString("vis");
        TextView time = Ui.soft(a, Ui.when(m.optLong("created_at")) + (vis.equals("friends") ? " · 仅好友" : vis.equals("self") ? " · 仅自己" : ""));
        if (!detail) time.setOnClickListener(open(id));
        c.addView(time);
        JSONObject rp = m.optJSONObject("repost");
        if (m.optString("body").length() > 0) c.addView(body(m.optString("body")));
        else if (rp != null) c.addView(body("转发动态"));
        View imgs = images(m.optJSONArray("atts"));
        if (imgs != null) c.addView(imgs);
        if (rp != null) {
            LinearLayout q = Ui.col(a);
            q.setBackground(Ui.round(Ui.bg(a), Ui.dp(a, 8)));
            Ui.pad(q, 10, 8);
            if (rp.optBoolean("gone")) q.addView(Ui.soft(a, "原动态已删除或不可见"));
            else {
                q.addView(author(rp.optString("author")));
                q.addView(body(rp.optString("body")));
                View qi = images(rp.optJSONArray("atts"));
                if (qi != null) q.addView(qi);
                q.addView(Ui.link(a, "查看原文 ›", open(rp.optLong("id"))));
            }
            c.addView(q, Ui.margin(a, Ui.fill(), 0, 6, 0, 0));
        }
        final boolean liked = m.optBoolean("liked");
        int likes = m.optInt("like_count"), comments = m.optInt("comment_count"), reposts = m.optInt("repost_count");
        LinearLayout acts = Ui.row(a);
        TextView like = Ui.link(a, (liked ? "♥ " : "♡ ") + (likes > 0 ? String.valueOf(likes) : "赞"), new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.api("/api/social/moment_like", App.json("id", id, "on", !liked), refresh(outer, id, detail));
            }
        });
        if (liked) like.setTextColor(Ui.red(a));
        acts.addView(like, Ui.grow());
        acts.addView(Ui.link(a, "💬 " + (comments > 0 ? String.valueOf(comments) : "评论"), new View.OnClickListener() {
            @Override public void onClick(View v) { comment(outer, id, detail, 0, null); }
        }), Ui.grow());
        if (vis.equals("public")) acts.addView(Ui.link(a, "🔁 " + (reposts > 0 ? String.valueOf(reposts) : "转发"), new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new Intent(a, ComposeActivity.class).putExtra("repost", id)); }
        }), Ui.grow());
        if (m.optBoolean("can_delete")) acts.addView(Ui.link(a, "删除", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(a, "删除动态", "删除后无法恢复。", new Runnable() {
                    @Override public void run() {
                        a.api("/api/social/moment_delete", App.json("id", id), new App.Callback() {
                            @Override public void done(Net.Res r) { if (detail) a.finish(); else outer.setVisibility(View.GONE); }
                        });
                    }
                });
            }
        }), Ui.grow());
        c.addView(acts, Ui.fill());
        JSONArray likers = m.optJSONArray("likers"), cm = m.optJSONArray("comments");
        if ((likers != null && likers.length() > 0) || (cm != null && cm.length() > 0)) {
            LinearLayout box = Ui.col(a);
            box.setBackground(Ui.round(Ui.bg(a), Ui.dp(a, 8)));
            Ui.pad(box, 10, 6);
            if (likers != null && likers.length() > 0) {
                StringBuilder sb = new StringBuilder("♥ ");
                for (int i = 0; i < likers.length(); i++) sb.append(i > 0 ? "，" : "").append(likers.optString(i));
                box.addView(Ui.text(a, sb, 13, Ui.blue(a)));
            }
            for (int i = 0; cm != null && i < cm.length(); i++) {
                final JSONObject k = cm.optJSONObject(i);
                final String by = k.optString("author"), text = k.optString("body");
                String to = k.isNull("reply_to") ? "" : " 回复 " + k.optString("reply_to");
                TextView line = Ui.text(a, by + to + "：" + text, 14, Ui.ink(a));
                Ui.pad(line, 0, 3);
                line.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        final List<String> items = new ArrayList<String>();
                        items.add("回复 " + by);
                        items.add("复制");
                        items.add("查看 " + by + " 的资料");
                        if (k.optBoolean("can_delete")) items.add("删除评论");
                        Ui.menu(a, null, items, new Ui.Pick() {
                            @Override public void pick(int w) {
                                if (w == 0) comment(outer, id, detail, k.optLong("id"), by);
                                else if (w == 1) Ui.copy(a, text);
                                else if (w == 2) a.openUser(by);
                                else a.api("/api/social/moment_comment_delete", App.json("id", k.optLong("id")), refresh(outer, id, detail));
                            }
                        });
                    }
                });
                box.addView(line);
            }
            if (cm != null && comments > cm.length()) box.addView(Ui.link(a, "查看全部 " + comments + " 条评论", open(id)));
            c.addView(box, Ui.fill());
        }
        r.addView(c, Ui.grow());
        outer.addView(r, Ui.fill());
        outer.addView(Ui.divider(a));
    }

    private View.OnClickListener open(final long id) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new Intent(a, MomentsActivity.class).putExtra("id", id)); }
        };
    }

    private void comment(final LinearLayout outer, final long id, final boolean detail, final long replyTo, String name) {
        Ui.prompt(a, name == null ? "评论" : "回复 " + name, "", true, new Ui.Text() {
            @Override public void ok(String s) {
                if (s.length() > 0) a.api("/api/social/moment_comment", App.json("id", id, "body", s, "reply_to", replyTo), refresh(outer, id, detail));
            }
        });
    }

    private App.Callback refresh(final LinearLayout outer, final long id, final boolean detail) {
        return new App.Callback() {
            @Override public void done(Net.Res ignored) {
                a.api("/api/social/moment_get", App.json("id", id), new App.Callback() {
                    @Override public void done(Net.Res r) {
                        JSONObject m = r.body.optJSONObject("moment");
                        if (m == null) return;
                        JSONArray all = m.optJSONArray("comments");
                        if (!detail && all != null && all.length() > 3) {
                            JSONArray tail = new JSONArray();
                            for (int i = all.length() - 3; i < all.length(); i++) tail.put(all.opt(i));
                            try { m.put("comments", tail); } catch (Exception e) { return; }
                        }
                        fillCard(outer, m, detail);
                    }
                });
            }
        };
    }
}
