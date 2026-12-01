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
    private int sort, seq;
    private long topic;
    private boolean following;

    ForumPage(final MainActivity a) {
        super(a);
        LinearLayout box = Ui.col(a);
        search = Ui.search(a, "搜索帖子");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) refresh();
                return true;
            }
        });
        box.addView(search, Ui.margin(a, Ui.fill(), 12, 10, 12, 6));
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
        HorizontalScrollView chips = new HorizontalScrollView(a);
        chips.setHorizontalScrollBarEnabled(false);
        chips.addView(bar);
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
        sortButton.setText(SORT_NAMES[sort] + " ▾");
        Ui.paintChip(feedButton, following);
        Ui.paintChip(topicButton, topic > 0);
        if (list.getChildCount() == 0) list.addView(Ui.empty(a, "加载中…"));
        load(seq, 0);
    }

    private void load(final int n, final int offset) {
        JSONObject p = App.json("sort", SORTS[sort], "offset", offset, "topic", topic, "q", search.getText().toString().trim(), "feed", following ? "following" : "");
        a.app.api("/api/forum/list", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (n != seq || !a.alive()) return;
                if (offset == 0) list.removeAllViews();
                if (!r.ok()) { list.addView(Ui.empty(a, App.error(r))); return; }
                JSONArray pinned = offset == 0 ? r.body.optJSONArray("pinned") : null, posts = r.body.optJSONArray("posts");
                for (int i = 0; pinned != null && i < pinned.length(); i++) Ui.add(list, item(pinned.optJSONObject(i), true));
                for (int i = 0; i < posts.length(); i++) Ui.add(list, item(posts.optJSONObject(i), false));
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

    private View item(final JSONObject p, boolean pinned) {
        String sub = p.optString("snippet").replace('\n', ' ') + "\n" + p.optString("author") + " · " + Ui.when(p.optLong("last_at"))
                + " · 赞 " + p.optInt("like_count") + " · 评论 " + p.optInt("reply_count") + (p.optBoolean("has_poll") ? " · 投票" : "");
        return Ui.cell(a, Ui.avatar(a, p.optString("author"), p.optString("av"), 40), p.optString("title"), sub,
                pinned ? Ui.glyph(a, R.drawable.i_push_pin, Ui.blue(a), 18) : null, new View.OnClickListener() {
                    @Override public void onClick(View v) { a.startActivity(new Intent(a, PostActivity.class).putExtra("id", p.optLong("id"))); }
                });
    }
}
