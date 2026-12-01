package com.ssy2901.hao;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;

/** 群资料：群名、公告、成员、免打扰、邀请、退出 */
public class GroupActivity extends BaseActivity {
    private long id;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        id = getIntent().getLongExtra("id", 0);
        title("群资料");
        show(Ui.empty(this, "加载中…"));
    }

    @Override protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        app.api("/api/social/group_info", App.json("id", id), new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                if (r.ok()) draw(r.body);
                else show(Ui.empty(GroupActivity.this, App.error(r)));
            }
        });
    }

    private void act(String name, Object... extra) {
        JSONObject p = App.json(extra);
        try { p.put("id", id); } catch (Exception ignored) { }
        final boolean leaving = name.equals("group_leave") || name.equals("group_dissolve");
        api("/api/social/" + name, p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (leaving) startActivity(new Intent(GroupActivity.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                else load();
            }
        });
    }

    private void draw(JSONObject body) {
        final JSONObject g = body.optJSONObject("group");
        final boolean owner = g.optString("owner").equals(app.user());
        final boolean muted = g.optBoolean("muted");
        LinearLayout box = Ui.col(this);
        LinearLayout info = Ui.group(this);
        Ui.into(info, Ui.cell(this, null, "群名称", g.optString("name"), null, !owner ? null : new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.prompt(GroupActivity.this, "修改群名称", g.optString("name"), false, new Ui.Text() {
                    @Override public void ok(String s) { act("group_update", "name", s); }
                });
            }
        }));
        String notice = g.optString("notice");
        Ui.into(info, Ui.cell(this, null, "群公告", notice.length() > 0 ? notice : "暂无公告", null, !owner ? null : new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.prompt(GroupActivity.this, "群公告", g.optString("notice"), true, new Ui.Text() {
                    @Override public void ok(String s) { act("group_update", "notice", s); }
                });
            }
        }));
        Ui.into(info, Ui.cell(this, null, "消息免打扰", muted ? "已开启" : "未开启", null, new View.OnClickListener() {
            @Override public void onClick(View v) { act("group_mute", "on", !muted); }
        }));
        final ArrayList<String> names = new ArrayList<String>();
        JSONArray m = body.optJSONArray("members");
        for (int i = 0; i < m.length(); i++) names.add(m.optJSONObject(i).optString("username"));
        Ui.into(info, Ui.cell(this, Ui.icon(this, R.drawable.i_person_add), "邀请同学", null, null, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(GroupActivity.this, PickUsersActivity.class).putExtra("mode", "invite").putExtra("group", id).putStringArrayListExtra("exclude", names));
            }
        }));
        box.addView(info);
        box.addView(Ui.section(this, "成员（" + m.length() + "）"));
        LinearLayout members = Ui.group(this);
        for (int i = 0; i < m.length(); i++) {
            JSONObject u = m.optJSONObject(i);
            final String n = u.optString("username");
            View right = null;
            if (n.equals(g.optString("owner"))) right = Ui.soft(this, "群主");
            else if (owner) right = Ui.button(this, "移出", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.confirm(GroupActivity.this, "移出群聊", n, new Runnable() {
                        @Override public void run() { act("group_kick", "user", n); }
                    });
                }
            });
            Ui.into(members, Ui.cell(this, Ui.avatar(this, n, u.optString("av"), 40), n, null, right, new View.OnClickListener() {
                @Override public void onClick(View v) { openUser(n); }
            }));
        }
        box.addView(members);
        for (final String[] x : owner ? Arrays.asList(new String[]{"退出群聊", "group_leave"}, new String[]{"解散群聊", "group_dissolve"}) : Arrays.<String[]>asList(new String[][]{{"退出群聊", "group_leave"}})) {
            TextView b = Ui.button(this, x[0], false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.confirm(GroupActivity.this, x[0], "确定要这样做吗？", new Runnable() {
                        @Override public void run() { act(x[1]); }
                    });
                }
            });
            b.setTextColor(Ui.red(this));
            box.addView(b, Ui.margin(this, Ui.fill(), 14, 12, 14, 0));
        }
        show(Ui.scroll(this, box));
    }
}
