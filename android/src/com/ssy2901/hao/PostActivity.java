package com.ssy2901.hao;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 帖子详情：正文、附件、投票、评论（最多三层）、点赞、收藏 */
public class PostActivity extends BaseActivity {
    private long id;
    private ScrollView scroll;
    private LinearLayout box, replyBar;
    private TextView replyTo;
    private EditText input;
    private long parent;
    private boolean sending;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        id = getIntent().getLongExtra("id", 0);
        if (!app.loggedIn() || id <= 0) { finish(); return; }
        title("帖子");
        action(R.drawable.i_open_in_new, "完整页面", new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.page(PostActivity.this, "forum/#/p/" + id, "帖子"); }
        });
        action(R.drawable.i_refresh, "刷新", new View.OnClickListener() {
            @Override public void onClick(View v) { load(false); }
        });
        LinearLayout page = Ui.col(this);
        box = Ui.col(this);
        box.addView(Ui.empty(this, "加载中…"));
        scroll = Ui.scroll(this, box);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(Ui.divider(this));

        replyBar = Ui.col(this);
        replyBar.setBackgroundColor(Skin.of(this).nav);
        Ui.pad(replyBar, 8, 6);
        replyTo = Ui.link(this, "", new View.OnClickListener() {
            @Override public void onClick(View v) { target(0, null); }
        });
        replyTo.setVisibility(View.GONE);
        replyBar.addView(replyTo);
        LinearLayout r = Ui.row(this);
        input = Ui.input(this, "写评论", true);
        input.setMaxLines(5);
        input.setText(app.prefs.getString(draftKey(), ""));
        r.setGravity(Gravity.BOTTOM);
        r.addView(input, Ui.grow());
        Skin skin = Skin.of(this);
        int radius = Ui.dp(this, skin.paper() ? 2 : 23);
        ImageView sendButton = Ui.iconButton(this, R.drawable.i_send, skin.onPrimary, "发送", null);
        Ui.clickable(sendButton, Ui.round(skin.primary, radius), radius, new View.OnClickListener() {
            @Override public void onClick(View v) { send(); }
        });
        r.addView(sendButton, Ui.margin(this, Ui.size(this, 46, 46), 8, 0, 0, 0));
        replyBar.addView(r, Ui.fill());
        replyBar.setVisibility(View.GONE);
        page.addView(replyBar, Ui.fill());
        show(page);
        load(false);
    }

    private String draftKey() { return "draft_" + app.user() + "_p:" + id; }

    @Override protected void onPause() {
        if (input != null) app.prefs.edit().putString(draftKey(), input.getText().toString()).apply();
        super.onPause();
    }

    private void target(long replyId, String name) {
        parent = replyId;
        replyTo.setText("回复 " + name + "  ✕");
        replyTo.setVisibility(replyId > 0 ? View.VISIBLE : View.GONE);
        if (replyId > 0) {
            input.requestFocus();
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input, 0);
        }
    }

    private void load(final boolean toEnd) {
        app.api("/api/forum/post", App.json("id", id), new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                if (!r.ok()) {
                    if (box.getChildCount() <= 1) { box.removeAllViews(); box.addView(Ui.empty(PostActivity.this, App.error(r))); }
                    else Ui.toast(App.error(r));
                    return;
                }
                int y = scroll.getScrollY();
                draw(r.body);
                final int to = toEnd ? Integer.MAX_VALUE / 2 : y;
                scroll.post(new Runnable() {
                    @Override public void run() { scroll.scrollTo(0, to); }
                });
            }
        });
    }

    private void send() {
        final String t = input.getText().toString().trim();
        if (t.length() == 0 || sending) return;
        sending = true;
        final JSONObject p = App.json("post_id", id, "body", t);
        if (parent > 0) { try { p.put("parent_id", parent); } catch (Exception ignored) { } }
        app.api("/api/forum/reply", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                sending = false;
                if (!alive()) return;
                if (!r.ok()) { if (r.status != 401) Ui.toast(App.error(r)); return; }
                boolean top = parent == 0;
                input.setText("");
                app.prefs.edit().remove(draftKey()).apply();
                target(0, null);
                load(top);
            }
        });
    }

    private View.OnClickListener user(final String name) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { openUser(name); }
        };
    }

    private TextView content(final String s, int sp) {
        TextView t = Ui.text(this, s, sp, Ui.ink(this));
        t.setLineSpacing(0, 1.2f);
        t.setTextIsSelectable(true);
        android.text.util.Linkify.addLinks(t, android.text.util.Linkify.WEB_URLS);
        t.setLinkTextColor(Ui.blue(this));
        return t;
    }

    /** 头像 + 名字 + 时间一行；名字过长时省略，不挤掉别的内容 */
    private View byline(String name, String av, String sub, int size) {
        LinearLayout r = Ui.row(this);
        View a = Ui.avatar(this, name, av, size);
        a.setOnClickListener(user(name));
        r.addView(a);
        LinearLayout c = Ui.col(this);
        TextView n = Ui.one(Ui.title(this, name));
        n.setTextSize(15);
        n.setTextColor(Ui.blue(this));
        n.setOnClickListener(user(name));
        c.addView(n, Ui.wrap());
        c.addView(Ui.soft(this, sub));
        r.addView(c, Ui.margin(this, Ui.grow(), 9, 0, 0, 0));
        return r;
    }

    private void draw(JSONObject data) {
        final JSONObject p = data.optJSONObject("post");
        final boolean admin = data.optBoolean("admin");
        final String me = app.user();
        box.removeAllViews();
        replyBar.setVisibility(View.VISIBLE);

        LinearLayout head = Ui.col(this);
        Ui.pad(head, 16, 14);
        TextView h = Ui.headline(this, p.optString("title"), 21);
        h.setTextIsSelectable(true);
        head.addView(h);
        head.addView(byline(p.optString("author"), p.optString("av"),
                Ui.when(p.optLong("created_at")) + (p.optLong("edited_at") > 0 ? " · 已编辑" : ""), 40), Ui.margin(this, Ui.fill(), 0, 10, 0, 10));
        String labels = labels(p.optJSONArray("topics"), p.optJSONArray("tags"));
        if (labels.length() > 0) head.addView(Ui.soft(this, labels));
        head.addView(content(p.optString("body"), 16), Ui.margin(this, Ui.fill(), 0, 4, 0, 4));
        attachments(head, p.optJSONArray("atts"));
        JSONObject poll = data.optJSONObject("poll");
        if (poll != null) head.addView(poll(poll), Ui.margin(this, Ui.fill(), 0, 10, 0, 0));

        LinearLayout acts = Ui.row(this);
        final boolean liked = p.optBoolean("liked"), marked = p.optBoolean("marked");
        acts.addView(Ui.action(this, liked ? R.drawable.i_favorite : R.drawable.i_favorite_o, "赞 " + p.optInt("like_count"), liked ? Ui.red(this) : Ui.soft(this), new View.OnClickListener() {
            @Override public void onClick(View v) { act("/api/forum/like", App.json("post_id", id)); }
        }), Ui.grow());
        acts.addView(Ui.action(this, marked ? R.drawable.i_star : R.drawable.i_star_o, (marked ? "已收藏 " : "收藏 ") + p.optInt("mark_count"), marked ? Ui.blue(this) : Ui.soft(this), new View.OnClickListener() {
            @Override public void onClick(View v) { act("/api/forum/bookmark", App.json("post_id", id, "on", !marked)); }
        }), Ui.grow());
        if (p.optBoolean("can_manage")) acts.addView(Ui.action(this, R.drawable.i_delete_outline, "删除", Ui.soft(this), new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(PostActivity.this, "删除帖子", "帖子和全部评论会一起删除，无法恢复。", new Runnable() {
                    @Override public void run() {
                        api("/api/forum/delete", App.json("type", "post", "id", id), new App.Callback() {
                            @Override public void done(Net.Res r) { Ui.toast("已删除"); finish(); }
                        });
                    }
                });
            }
        }), Ui.grow());
        head.addView(acts, Ui.margin(this, Ui.fill(), 0, 10, 0, 0));
        box.addView(Ui.card(this, head));

        JSONArray rs = data.optJSONArray("replies");
        int n = rs == null ? 0 : rs.length();
        box.addView(Ui.section(this, n > 0 ? "评论 " + n : "还没有评论"));
        for (int i = 0; i < n; i++) box.addView(reply(rs.optJSONObject(i), me, admin), Ui.fill());
        // 按楼层排：子评论跟在父评论后面
        if (n > 1) reorder(rs, n);
        Fonts.apply(box);
    }

    private void reorder(JSONArray rs, int n) {
        List<View> views = new ArrayList<View>();
        int first = box.getChildCount() - n;
        for (int i = 0; i < n; i++) views.add(box.getChildAt(first + i));
        box.removeViews(first, n);
        java.util.Set<Long> ids = new java.util.HashSet<Long>();
        for (int i = 0; i < n; i++) ids.add(rs.optJSONObject(i).optLong("id"));
        boolean[] used = new boolean[n];
        for (int i = 0; i < n; i++) {
            long up = rs.optJSONObject(i).optLong("parent_id");
            if (up == 0 || !ids.contains(up)) thread(rs, views, used, i);
        }
        for (int i = 0; i < n; i++) if (!used[i]) thread(rs, views, used, i);
    }

    private void thread(JSONArray rs, List<View> views, boolean[] used, int i) {
        if (used[i]) return;
        used[i] = true;
        box.addView(views.get(i));
        long my = rs.optJSONObject(i).optLong("id");
        for (int k = i + 1; k < views.size(); k++) if (rs.optJSONObject(k).optLong("parent_id") == my) thread(rs, views, used, k);
    }

    private static String labels(JSONArray topics, JSONArray tags) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; topics != null && i < topics.length(); i++) {
            JSONObject o = topics.optJSONObject(i);
            sb.append("【").append(o != null ? o.optString("name") : topics.optString(i)).append("】");
        }
        for (int i = 0; tags != null && i < tags.length(); i++) sb.append(" #").append(tags.optString(i));
        return sb.toString().trim();
    }

    private void attachments(LinearLayout into, JSONArray atts) {
        for (int i = 0; atts != null && i < atts.length(); i++) {
            JSONObject a = atts.optJSONObject(i);
            if ("img".equals(a.optString("kind")) || a.optString("mime").matches("image/(jpeg|png|gif|webp)")) {
                ImageView img = new ImageView(this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Images.drive(img, a.optString("id"));
                into.addView(img, Ui.margin(this, new LinearLayout.LayoutParams(-1, Ui.dp(this, 220)), 0, 8, 0, 0));
            } else {
                TextView file = Ui.link(this, a.optString("name") + "（打开下载）", new View.OnClickListener() {
                    @Override public void onClick(View v) { Ui.page(PostActivity.this, "forum/#/p/" + id, "帖子附件"); }
                });
                Ui.leading(file, R.drawable.i_attach_file, Ui.soft(this), 16);
                into.addView(file);
            }
        }
    }

    private View poll(final JSONObject p) {
        LinearLayout c = Ui.inset(this);
        final boolean multi = p.optBoolean("multi"), closed = p.optBoolean("closed");
        JSONArray options = p.optJSONArray("options"), counts = p.optJSONArray("counts"), mine = p.optJSONArray("mine"), names = p.optJSONArray("names");
        final boolean voted = mine != null && mine.length() > 0;
        int voters = p.optInt("voters");
        c.addView(Ui.title(this, (multi ? "多选投票" : "单选投票") + (p.optBoolean("anon") ? "（匿名）" : "")));
        c.addView(Ui.soft(this, voters + " 人参与" + (closed ? " · 已截止" : p.optLong("closes_at") > 0 ? " · 截止 " + Ui.when(p.optLong("closes_at")) : "")
                + (!p.optBoolean("can_see") ? " · 结果暂不可见" : "")));
        final List<Integer> picked = new ArrayList<Integer>();
        final List<CheckBox> checks = new ArrayList<CheckBox>();
        for (int i = 0; options != null && i < options.length(); i++) {
            final int n = i;
            boolean chosen = false;
            for (int k = 0; mine != null && k < mine.length(); k++) if (mine.optInt(k) == i) chosen = true;
            if (!voted && !closed) {
                CheckBox b = new CheckBox(this);
                b.setText(options.optString(i));
                b.setTextColor(Ui.ink(this));
                b.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                        if (on) {
                            if (!multi) {
                                for (CheckBox other : checks) if (other != v) other.setChecked(false);
                                picked.clear();
                            }
                            picked.add(n);
                        } else picked.remove(Integer.valueOf(n));
                    }
                });
                checks.add(b);
                c.addView(b);
            }
            if (counts != null) {
                int k = counts.optInt(i), percent = voters > 0 ? Math.round(k * 100f / voters) : 0;
                TextView label = Ui.text(this, (chosen ? "✓ " : "") + (!voted && !closed ? "" : options.optString(i) + "  ") + k + " 票 · " + percent + "%", 14, chosen ? Ui.blue(this) : Ui.ink(this));
                c.addView(label, Ui.margin(this, Ui.fill(), 0, 6, 0, 0));
                ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgress(percent);
                c.addView(bar, Ui.fill());
                final JSONArray who = names == null ? null : names.optJSONArray(i);
                if (who != null && who.length() > 0) {
                    StringBuilder sb = new StringBuilder();
                    for (int w = 0; w < who.length(); w++) sb.append(w > 0 ? "、" : "").append(who.optString(w));
                    TextView t = Ui.soft(this, sb.toString());
                    t.setMaxLines(2);
                    c.addView(t);
                }
            } else if (voted || closed) {
                c.addView(Ui.text(this, (chosen ? "✓ " : "· ") + options.optString(i), 14, chosen ? Ui.blue(this) : Ui.ink(this)), Ui.margin(this, Ui.fill(), 0, 6, 0, 0));
            }
        }
        if (!voted && !closed) {
            c.addView(Ui.button(this, "投票（投后不能修改）", true, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (picked.isEmpty()) { Ui.toast("请至少选一项"); return; }
                    act("/api/forum/poll_vote", App.json("post_id", id, "options", new ArrayList<Integer>(picked)));
                }
            }), Ui.margin(this, Ui.fill(), 0, 8, 0, 0));
        }
        return c;
    }

    /** 执行一个操作，成功后重新载入帖子 */
    private void act(String path, JSONObject p) {
        api(path, p, new App.Callback() {
            @Override public void done(Net.Res r) { load(false); }
        });
    }

    private View reply(final JSONObject k, String me, boolean admin) {
        final long rid = k.optLong("id");
        final String who = k.optString("author"), text = k.optString("body");
        final boolean deleted = k.optBoolean("deleted");
        LinearLayout outer = Ui.col(this);
        if (Skin.of(this).paper()) outer.setBackgroundColor(Ui.card(this));
        LinearLayout c = Ui.col(this);
        int depth = Math.max(0, Math.min(2, k.optInt("depth", 1) - 1));
        c.setPadding(Ui.dp(this, 14 + depth * 28), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 4));
        if (deleted) {
            c.addView(Ui.soft(this, "该评论已删除"));
            c.setPadding(c.getPaddingLeft(), Ui.dp(this, 10), c.getPaddingRight(), Ui.dp(this, 10));
        } else {
            String to = k.isNull("reply_to") || k.optString("reply_to").length() == 0 ? "" : " · 回复 " + k.optString("reply_to");
            c.addView(byline(who, k.optString("av"), Ui.when(k.optLong("created_at")) + to, depth > 0 ? 30 : 36), Ui.fill());
            c.addView(content(text, 15), Ui.margin(this, Ui.fill(), 0, 5, 0, 0));
            LinearLayout acts = Ui.row(this);
            acts.setGravity(Gravity.END);
            final boolean liked = k.optBoolean("liked");
            int likes = k.optInt("like_count");
            acts.addView(Ui.action(this, liked ? R.drawable.i_favorite : R.drawable.i_favorite_o, likes > 0 ? String.valueOf(likes) : "赞", liked ? Ui.red(this) : Ui.soft(this), new View.OnClickListener() {
                @Override public void onClick(View v) { act("/api/forum/reply_like", App.json("id", rid)); }
            }));
            acts.addView(Ui.link(this, "回复", new View.OnClickListener() {
                @Override public void onClick(View v) { target(rid, who); }
            }), Ui.margin(this, Ui.wrap(), 14, 0, 0, 0));
            if (admin || who.equals(me)) acts.addView(Ui.link(this, "删除", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.confirm(PostActivity.this, "删除评论", "删除后无法恢复。", new Runnable() {
                        @Override public void run() { act("/api/forum/delete", App.json("type", "reply", "id", rid)); }
                    });
                }
            }), Ui.margin(this, Ui.wrap(), 14, 0, 0, 0));
            c.addView(acts, Ui.fill());
        }
        outer.addView(c, Ui.fill());
        outer.addView(Ui.divider(this));
        return outer;
    }
}
