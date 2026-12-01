package com.ssy2901.hao;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/** 通知中心：回复、赞、关注、评论、转发、@我 */
public class NotificationsActivity extends BaseActivity {
    private LinearLayout list;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (!app.loggedIn()) { finish(); return; }
        title("通知");
        list = Ui.col(this);
        list.addView(Ui.empty(this, "加载中…"));
        show(Ui.scroll(this, list));
    }

    @Override protected void onResume() {
        super.onResume();
        if (list == null) return;
        Notifier.cancelSocial(this);
        app.api("/api/social/notif_list", null, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                list.removeAllViews();
                if (!r.ok()) { list.addView(Ui.empty(NotificationsActivity.this, App.error(r))); return; }
                JSONArray items = r.body.optJSONArray("items");
                boolean unread = false;
                for (int i = 0; items != null && i < items.length(); i++) {
                    unread |= items.optJSONObject(i).optBoolean("unread");
                    Ui.add(list, item(items.optJSONObject(i)));
                }
                if (list.getChildCount() == 0) list.addView(Ui.empty(NotificationsActivity.this, "还没有通知"));
                if (unread) app.api("/api/social/notif_read", null, null);
            }
        });
    }

    private View item(final JSONObject n) {
        final String actor = n.optString("actor"), type = n.optString("type"), excerpt = n.optString("excerpt");
        View dot = null;
        if (n.optBoolean("unread")) {
            dot = new View(this);
            dot.setBackground(Ui.round(Ui.red(this), Ui.dp(this, 5)));
            dot.setLayoutParams(Ui.size(this, 10, 10));
        }
        String sub = (excerpt.length() > 0 ? excerpt.replace('\n', ' ') + "\n" : "") + Ui.when(n.optLong("at"));
        return Ui.cell(this, Ui.avatar(this, actor, n.optString("av"), 40), actor + " " + Inbox.describe(type), sub, dot, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (type.equals("follow")) openUser(actor);
                else if (type.startsWith("post_") || type.startsWith("comment_"))
                    startActivity(new Intent(NotificationsActivity.this, PostActivity.class).putExtra("id", n.optLong("ref")));
                else startActivity(new Intent(NotificationsActivity.this, MomentsActivity.class).putExtra("id", n.optLong("ref")));
            }
        });
    }
}
