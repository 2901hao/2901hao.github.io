package com.ssy2901.hao;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 选同学：mode = chat（点一个直接聊）/ group（建群）/ invite（邀请进群） */
public class PickUsersActivity extends BaseActivity {
    private String mode;
    private final Map<String, String> chosen = new LinkedHashMap<String, String>();   // 名字 → 头像版本
    private List<String> exclude;
    private LinearLayout list;
    private EditText search;
    private int seq;
    private boolean busy;
    private final Runnable searchNow = new Runnable() {
        @Override public void run() { load(); }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        mode = getIntent().getStringExtra("mode");
        if (mode == null) { finish(); return; }
        exclude = getIntent().getStringArrayListExtra("exclude");
        if (exclude == null) exclude = new ArrayList<String>();
        title(mode.equals("chat") ? "发起私聊" : mode.equals("group") ? "发起群聊" : "邀请同学");
        final EditText name = Ui.input(this, "群名称（可不填）", false);
        if (!mode.equals("chat")) action("完成", new View.OnClickListener() {
            @Override public void onClick(View v) { done(name.getText().toString().trim()); }
        });
        LinearLayout box = Ui.col(this);
        if (mode.equals("group")) box.addView(name, Ui.margin(this, Ui.fill(), 12, 10, 12, 0));
        search = Ui.search(this, "搜索同学（默认显示关注的人）");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                app.main.removeCallbacks(searchNow);
                app.main.postDelayed(searchNow, 350);
            }
        });
        box.addView(search, Ui.margin(this, Ui.fill(), 12, 10, 12, 8));
        list = Ui.col(this);
        box.addView(list, Ui.fill());
        show(Ui.scroll(this, box));
        load();
    }

    private void load() {
        final int n = ++seq;
        String q = search.getText().toString().trim();
        JSONObject p = q.length() > 0 ? App.json("q", q) : App.json("name", app.user(), "kind", "following");
        api(q.length() > 0 ? "/api/forum/user_search" : "/api/forum/follow_list", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (n == seq) draw(r.body.optJSONArray("users"));
            }
        });
    }

    private void draw(JSONArray users) {
        list.removeAllViews();
        for (int i = 0; users != null && i < users.length(); i++) {
            JSONObject u = users.optJSONObject(i);
            final String n = u.optString("username"), av = u.optString("av");
            if (n.equals(app.user()) || exclude.contains(n)) continue;
            final CheckBox c = new CheckBox(this);
            c.setChecked(chosen.containsKey(n));
            c.setClickable(false);
            c.setFocusable(false);
            Ui.add(list, Ui.cell(this, Ui.avatar(this, n, av, 40), n, null, mode.equals("chat") ? null : c, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mode.equals("chat")) { openChat(n); finish(); return; }
                    if (chosen.remove(n) == null) chosen.put(n, av);
                    c.setChecked(chosen.containsKey(n));
                    title("已选 " + chosen.size() + " 人");
                }
            }));
        }
        if (list.getChildCount() == 0) list.addView(Ui.empty(this, "没有找到同学，试试搜索名字"));
        Fonts.apply(list);
    }

    private void done(String name) {
        if (chosen.isEmpty()) { Ui.toast("请至少选择一位同学"); return; }
        if (busy) return;
        busy = true;
        List<String> members = new ArrayList<String>(chosen.keySet());
        final boolean create = mode.equals("group");
        if (create && name.length() == 0) {
            StringBuilder sb = new StringBuilder(app.user());
            for (int i = 0; i < members.size() && i < 2; i++) sb.append('、').append(members.get(i));
            name = sb.substring(0, Math.min(30, sb.length()));
        }
        JSONObject p = create ? App.json("name", name, "members", members) : App.json("id", getIntent().getLongExtra("group", 0), "users", members);
        app.api(create ? "/api/social/group_create" : "/api/social/group_invite", p, new App.Callback() {
            @Override public void done(Net.Res r) {
                busy = false;
                if (!alive()) return;
                if (!r.ok()) { Ui.toast(App.error(r)); return; }
                if (create) openGroup(r.body.optLong("id"));
                finish();
            }
        });
    }
}
