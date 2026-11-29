package com.ssy2901.hao;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** 热搜 / 话题 / 搜索结果 / 单条动态 */
public class MomentsActivity extends BaseActivity {
    private MomentList list;
    private long id;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Intent in = getIntent();
        id = in.getLongExtra("id", 0);
        String tag = in.getStringExtra("tag"), q = in.getStringExtra("q");
        if (in.getBooleanExtra("hot", false)) { title("热搜"); hot(); }
        else if (id > 0) { title("动态详情"); }
        else {
            title(tag != null ? "#" + tag + "#" : "搜索：" + q);
            list = new MomentList(this, tag != null ? App.json("tag", tag) : App.json("q", q));
            show(Ui.scroll(this, list.view));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (list != null) list.reload();
        if (id > 0) detail();
    }

    private void detail() {
        app.api("/api/social/moment_get", App.json("id", id), new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                if (!r.ok()) { show(Ui.empty(MomentsActivity.this, App.error(r))); return; }
                show(Ui.scroll(MomentsActivity.this, new MomentList(MomentsActivity.this, new JSONObject()).card(r.body.optJSONObject("moment"), true)));
            }
        });
    }

    private TextView head(String s) {
        TextView t = Ui.soft(this, s);
        Ui.pad(t, 14, 10);
        return t;
    }

    private void hot() {
        show(Ui.empty(this, "加载中…"));
        app.api("/api/social/hot", null, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                if (!r.ok()) { show(Ui.empty(MomentsActivity.this, App.error(r))); return; }
                LinearLayout box = Ui.col(MomentsActivity.this);
                box.addView(head("热门话题（7 天）"));
                JSONArray t = r.body.optJSONArray("tags");
                for (int i = 0; i < t.length(); i++) {
                    final String tag = t.optJSONObject(i).optString("tag");
                    box.addView(Ui.cell(MomentsActivity.this, Ui.icon(MomentsActivity.this, String.valueOf(i + 1)), "#" + tag + "#", t.optJSONObject(i).optInt("count") + " 条动态", null, new View.OnClickListener() {
                        @Override public void onClick(View v) { startActivity(new Intent(MomentsActivity.this, MomentsActivity.class).putExtra("tag", tag)); }
                    }));
                }
                if (t.length() == 0) box.addView(Ui.empty(MomentsActivity.this, "还没有热门话题。发动态时用 #话题# 就能上榜。"));
                box.addView(head("论坛热帖"));
                JSONArray p = r.body.optJSONArray("posts");
                for (int i = 0; i < p.length(); i++) {
                    final JSONObject o = p.optJSONObject(i);
                    box.addView(Ui.cell(MomentsActivity.this, Ui.icon(MomentsActivity.this, String.valueOf(i + 1)), o.optString("title"),
                            o.optString("author") + " · ♥ " + o.optInt("like_count") + " · 💬 " + o.optInt("reply_count"), null, new View.OnClickListener() {
                                @Override public void onClick(View v) { startActivity(new Intent(MomentsActivity.this, PostActivity.class).putExtra("id", o.optLong("id"))); }
                            }));
                }
                show(Ui.scroll(MomentsActivity.this, box));
            }
        });
    }
}
