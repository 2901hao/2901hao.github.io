package com.ssy2901.hao;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/** 我 → 活动记录 */
public class ActivityLogActivity extends BaseActivity {
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        title("活动记录");
        action(R.drawable.i_delete_outline, "清空记录", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(ActivityLogActivity.this, "清空记录", "清空后无法恢复。", new Runnable() {
                    @Override public void run() { ActivityLog.clear(); draw(); }
                });
            }
        });
        draw();
    }

    private void draw() {
        LinearLayout box = Ui.col(this);
        box.addView(Ui.section(this, "只保存在本机，最近 400 条"));
        JSONArray all = ActivityLog.list();
        String me = app.user();
        int shown = 0;
        LinearLayout group = Ui.group(this);
        for (int i = all.length() - 1; i >= 0; i--) {
            JSONObject e = all.optJSONObject(i);
            if (e == null) continue;
            String u = e.optString("u");
            if (u.length() > 0 && !u.equals(me)) continue;
            String k = e.optString("k");
            int icon = k.equals("login") ? R.drawable.i_login : k.equals("register") ? R.drawable.i_person_add : k.equals("logout") ? R.drawable.i_logout
                    : k.equals("hide") ? R.drawable.i_visibility_off : k.equals("show") ? R.drawable.i_visibility : k.equals("close") ? R.drawable.i_close : R.drawable.i_history;
            String when = new java.text.SimpleDateFormat("M/d HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date(e.optLong("t")));
            Ui.add(group, Ui.cell(this, Ui.icon(this, icon), ActivityLog.kindName(k), e.optString("p") + "\n" + when, null, null));
            if (++shown >= 200) break;
        }
        if (shown == 0) box.addView(Ui.empty(this, "还没有记录"));
        else box.addView(group, Ui.fill());
        show(Ui.scroll(this, box));
    }
}
