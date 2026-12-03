package com.ssy2901.hao;

import android.content.Intent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 论坛帖子列表：排序、话题、搜索、关注动态 */
class ForumPage extends MainActivity.Page {
    private static final String[] SORTS = {"active", "new", "likes", "replies", "marks"};
    private static final String[] SORT_NAMES = {"最近活动", "最新发布", "最多赞", "最多回复", "最多收藏"};

    private final ScrollView scroll;
    private final LinearLayout list;
    private final EditText search;
    private final TextView sortButton, topicButton, feedButton;
    private int sort, seq, kind;   // kind: 0 全部（帖子和动态按时间混排）1 帖子 2 动态
    private long topic;
    private boolean following;
    private int poff;
    private long before;
    private final Ui.Segments seg;
    private final LinearLayout tagRow;

    ForumPage(final MainActivity a) {
        super(a);
        LinearLayout box = Ui.col(a);
        search = Ui.search(a, "搜索帖子和动态");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) refresh();
                return true;
            }
        });
        box.addView(search, Ui.margin(a, Ui.fill(), 12, 10, 12, 6));
        seg = new Ui.Segments(a, new String[]{"全部", "帖子", "动态"}, 0, new Ui.Pick() {
            @Override public void pick(int n) { kind = n; refresh(); }
        });
        box.addView(seg.view, Ui.margin(a, Ui.fill(), 9, 0, 9, 4));
        LinearLayout bar = Ui.row(a);
        bar.setPadding(Ui.dp(a, 9), 0, Ui.dp(a, 9), Ui.dp(a, 4));
        sortButton = Ui.chip(a, "", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.menu(a, "排序", Arrays.asList(SORT_NAMES), new Ui.Pick() {
                    @Override public void pick(int w) { sort = w; refresh(); }
                });
            }
        });
        topicButton = Ui.chip(a, "全部话题 ▾", false, new View.OnClickListener() {
            @Override public void onClick(View v) { topics(); }
        });
        feedButton = Ui.chip(a, "只看关注", false, new View.OnClickListener() {
            @Override public void onClick(View v) { following = !following; refresh(); }
        });
        TextView surveys = Ui.chip(a, "问卷", false, new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.page(a, "forum/#/surveys", "问卷"); }
        });
        TextView full = Ui.chip(a, "完整论坛", false, new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.page(a, "forum/", "论坛"); }
        });
        for (TextView t : new TextView[]{sortButton, topicButton, feedButton, surveys, full}) bar.addView(t, Ui.margin(a, Ui.wrap(), 3, 0, 3, 0));
        tagRow = Ui.row(a);
        tagRow.setPadding(Ui.dp(a, 9), 0, Ui.dp(a, 9), Ui.dp(a, 4));
        HorizontalScrollView tagScroll = new HorizontalScrollView(a);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagScroll.addView(tagRow);
        HorizontalScrollView chips = new HorizontalScrollView(a);
        chips.setHorizontalScrollBarEnabled(false);
        chips.addView(bar);
        box.addView(tagScroll, Ui.fill());
        box.addView(chips, Ui.fill());
        list = Ui.col(a);
        box.addView(list, Ui.fill());
        scroll = Ui.scroll(a, box);
    }

    @Override View view() { return scroll; }

    private void topics() {
        a.api("/api/forum/topic_list", null, new App.Callback() {
            @Override public void done(Net.Res r) {
                final JSONArray t = r.body.optJSONArray("topics");
                List<String> names = new ArrayList<String>();
                names.add("全部话题");
                for (int i = 0; t != null && i < t.length(); i++) names.add(t.optJSONObject(i).optString("name"));
                final List<String> all = names;
                Ui.menu(a, "话题", names, new Ui.Pick() {
                    @Override public void pick(int w) {
                        topic = w == 0 ? 0 : t.optJSONObject(w - 1).optLong("id");
                        topicButton.setText(all.get(w) + " ▾");
                        refresh();
                    }
                });
            }
        });
    }

    @Override void refresh() {
        ++seq;
        seg.select(kind);
        sortButton.setText(SORT_NAMES[sort] + " ▾");
        sortButton.setVisibility(kind == 1 ? View.VISIBLE : View.GONE);
        topicButton.setVisibility(kind == 1 ? View.VISIBLE : View.GONE);
        Ui.paintChip(feedButton, following);
        Ui.paintChip(topicButton, topic > 0);
        tagRow.removeAllViews();
        if (kind != 1) hotTags(seq);
        list.removeAllViews();
        list.addView(Ui.empty(a, "加载中…"));
        poff = 0;
        before = 0;
        String q = search.getText().toString().trim();
        if (kind == 1) load(seq, 0);
        else if (kind == 2) {
            MomentList l = new MomentList(a, App.json("feed", following ? "following" : "all", "q", q));
            list.removeAllViews();
            list.addView(l.view, Ui.fill());
            l.reload();
        } else loadAll(seq, true);
    }

    private void hotTags(final int n) {
        a.app.api("/api/social/hot", null, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (n != seq || !a.alive() || !r.ok()) return;
                JSONArray t = r.body.optJSONArray("tags");
                for (int i = 0; t != null && i < t.length() && i < 6; i++) {
                    final String tag = t.optJSONObject(i).optString("tag");
                    tagRow.addView(Ui.chip(a, "#" + tag + "#", false, new View.OnClickListener() {
                        @Override public void onClick(View v) { a.startActivity(new Intent(a, MomentsActivity.class).putExtra("tag", tag)); }
                    }), Ui.margin(a, Ui.wrap(), 3, 0, 3, 0));
                }
                Fonts.apply(tagRow);
            }
        });
    }

    /** 全部：同时取帖子和动态，按发布时间从新到旧混排 */
    private void loadAll(final int n, final boolean first) {
        String q = search.getText().toString().trim();
        final Net.Res[] got = new Net.Res[2];
        final int[] left = {2};
        final Runnable merge = new Runnable() {
            @Override public void run() {
                if (n != seq || !a.alive()) return;
                if (first) list.removeAllViews();
                Net.Res pr = got[0], mr = got[1];
                boolean pok = pr != null && pr.ok(), mok = mr != null && mr.ok();
                if (!pok && !mok) { list.addView(Ui.empty(a, App.error(pr))); return; }
                List<Object[]> rows = new ArrayList<Object[]>();
                boolean more = false;
                if (pok) {
                    JSONArray pin = first ? pr.body.optJSONArray("pinned") : null, posts = pr.body.optJSONArray("posts");
                    for (int i = 0; pin != null && i < pin.length(); i++) rows.add(new Object[]{Long.MAX_VALUE, pin.optJSONObject(i), Boolean.TRUE});
                    for (int i = 0; i < posts.length(); i++) {
                        JSONObject p = posts.optJSONObject(i);
                        rows.add(new Object[]{p.optLong("created_at", p.optLong("last_at")), p, Boolean.FALSE});
                    }
                    poff += posts.length();
                    more |= pr.body.optBoolean("hasMore");
                }
                if (mok) {
                    JSONArray ms = mr.body.optJSONArray("moments");
                    for (int i = 0; i < ms.length(); i++) {
                        JSONObject m = ms.optJSONObject(i);
                        rows.add(new Object[]{m.optLong("created_at"), m, null});
                        before = m.optLong("id");
                    }
                    more |= mr.body.optBoolean("hasMore");
                }
                java.util.Collections.sort(rows, new java.util.Comparator<Object[]>() {
                    @Override public int compare(Object[] x, Object[] y) { return Long.valueOf((Long) y[0]).compareTo((Long) x[0]); }
                });
                for (Object[] x : rows) {
                    if (x[2] == null) list.addView(new MomentList(a, App.json()).card((JSONObject) x[1], false), Ui.fill());
                    else list.addView(item((JSONObject) x[1], (Boolean) x[2]), Ui.fill());
                }
                if (list.getChildCount() == 0) list.addView(Ui.empty(a, "还没有帖子和动态"));
                if (more) {
                    TextView m = Ui.link(a, "加载更多", new View.OnClickListener() {
                        @Override public void onClick(View v) { list.removeView(v); loadAll(n, false); }
                    });
                    m.setGravity(Gravity.CENTER);
                    list.addView(m, Ui.fill());
                }
                Fonts.apply(list);
            }
        };
        a.app.api("/api/forum/list", App.json("sort", "new", "offset", poff, "topic", 0, "q", q, "feed", following ? "following" : ""), new App.Callback() {
            @Override public void done(Net.Res r) { got[0] = r; if (--left[0] == 0) merge.run(); }
        });
        a.app.api("/api/social/moment_list", App.json("before", before, "q", q, "feed", following ? "following" : "all"), new App.Callback() {
            @Override public void done(Net.Res r) { got[1] = r; if (--left[0] == 0) merge.run(); }
        });
    }

    private void load(final int n, final int offset) {
        JSONObject p = App.json("sort", SORTS[sort], "offset", offset, "topic", topic, "q", search.getText().toString().trim(), "feed", following ? "following" : "");
        a.app.api("/api/forum/list", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (n != seq || !a.alive()) return;
                if (offset == 0) list.removeAllViews();
                if (!r.ok()) { list.addView(Ui.empty(a, App.error(r))); return; }
                JSONArray pinned = offset == 0 ? r.body.optJSONArray("pinned") : null, posts = r.body.optJSONArray("posts");
                for (int i = 0; pinned != null && i < pinned.length(); i++) list.addView(item(pinned.optJSONObject(i), true), Ui.fill());
                for (int i = 0; i < posts.length(); i++) list.addView(item(posts.optJSONObject(i), false), Ui.fill());
                if (list.getChildCount() == 0) list.addView(Ui.empty(a, "还没有帖子"));
                if (r.body.optBoolean("hasMore")) {
                    final int next = offset + posts.length();
                    TextView m = Ui.link(a, "加载更多", new View.OnClickListener() {
                        @Override public void onClick(View v) { list.removeView(v); load(n, next); }
                    });
                    m.setGravity(Gravity.CENTER);
                    list.addView(m, Ui.fill());
                }
            }
        });
    }

    /** 帖子卡片：和动态卡片同一个版式（头像｜作者、发布时间、内容、互动数），整张卡点开帖子 */
    private View item(final JSONObject p, boolean pinned) {
        final String who = p.optString("author");
        LinearLayout r = Ui.row(a);
        r.setGravity(Gravity.TOP);
        Ui.pad(r, 14, 12);
        View av = Ui.avatar(a, who, p.optString("av"), 42);
        av.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.openUser(who); }
        });
        r.addView(av, Ui.margin(a, Ui.size(a, 42, 42), 0, 0, 10, 0));
        LinearLayout c = Ui.col(a);
        LinearLayout head = Ui.row(a);
        TextView name = Ui.title(a, who);
        name.setTextColor(Ui.blue(a));
        head.addView(name, Ui.grow());
        if (pinned) head.addView(Ui.glyph(a, R.drawable.i_push_pin, Ui.blue(a), 18));
        c.addView(head, Ui.fill());
        c.addView(Ui.soft(a, Ui.when(p.optLong("created_at", p.optLong("last_at")))));
        TextView title = Ui.text(a, p.optString("title"), 15, Ui.ink(a));
        title.setTypeface(Fonts.bold(a));
        Ui.pad(title, 0, 3);
        c.addView(title);
        String snip = p.optString("snippet").replace('\n', ' ');
        if (snip.length() > 0) c.addView(Ui.soft(a, snip));
        c.addView(Ui.soft(a, "赞 " + p.optInt("like_count") + " · 评论 " + p.optInt("reply_count") + (p.optBoolean("has_poll") ? " · 投票" : "")));
        r.addView(c, Ui.grow());
        final long id = p.optLong("id");
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new Intent(a, PostActivity.class).putExtra("id", id)); }
        });
        LinearLayout outer = Ui.col(a);
        outer.addView(Ui.card(a, r));
        Fonts.apply(outer);
        return outer;
    }
}
