package com.ssy2901.hao;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;

/** 管理员：发布 / 结束小喇叭广播 */
public class BulletinActivity extends BaseActivity {
    private static final String[] NAMES = {"1 小时", "6 小时", "1 天", "3 天", "7 天", "30 天"};
    private static final int[] HOURS = {1, 6, 24, 72, 168, 720};
    private int pick = 2;
    private LinearLayout list;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (!app.isAdmin()) { finish(); return; }
        title("小喇叭（广播）");
        LinearLayout box = Ui.col(this);
        box.addView(Ui.section(this, "发布新广播"));
        LinearLayout form = Ui.inset(this);
        final EditText text = Ui.input(this, "写给全班的话（最多 100 字）", true);
        form.addView(text, Ui.fill());
        final TextView dur = Ui.link(this, "持续到：" + NAMES[pick] + " ▾", null);
        dur.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.menu(BulletinActivity.this, "持续时间", Arrays.asList(NAMES), new Ui.Pick() {
                    @Override public void pick(int w) { pick = w; dur.setText("持续到：" + NAMES[w] + " ▾"); }
                });
            }
        });
        form.addView(dur, Ui.fill());
        form.addView(Ui.button(this, "发布", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = text.getText().toString().trim();
                if (s.length() == 0) { Ui.toast("请先写内容"); return; }
                api("/api/social/bulletin_add", App.json("body", s, "hours", HOURS[pick]), new App.Callback() {
                    @Override public void done(Net.Res r) { text.setText(""); Ui.toast("已发布"); Bulletins.load(true, null); draw(); }
                });
            }
        }), Ui.margin(this, Ui.fill(), 0, 8, 0, 0));
        box.addView(form, Ui.fill());
        box.addView(Ui.section(this, "正在生效"));
        list = Ui.col(this);
        box.addView(list, Ui.fill());
        show(Ui.scroll(this, box));
        draw();
    }

    private void draw() {
        list.removeAllViews();
        list.addView(Ui.empty(this, "加载中…"));
        api("/api/social/bulletin_list", null, new App.Callback() {
            @Override public void done(Net.Res r) {
                list.removeAllViews();
                JSONArray items = r.body.optJSONArray("items");
                if (items == null || items.length() == 0) { list.addView(Ui.empty(BulletinActivity.this, "没有正在生效的广播")); return; }
                LinearLayout g = Ui.group(BulletinActivity.this);
                for (int i = 0; i < items.length(); i++) {
                    final JSONObject b = items.optJSONObject(i);
                    String until = new java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.ROOT).format(new java.util.Date(b.optLong("expires_at")));
                    View del = Ui.iconButton(BulletinActivity.this, R.drawable.i_delete_outline, Ui.soft(BulletinActivity.this), "结束", new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Ui.confirm(BulletinActivity.this, "提前结束这条广播", b.optString("body"), new Runnable() {
                                @Override public void run() {
                                    api("/api/social/bulletin_delete", App.json("id", b.optLong("id")), new App.Callback() {
                                        @Override public void done(Net.Res x) { Bulletins.load(true, null); draw(); }
                                    });
                                }
                            });
                        }
                    });
                    Ui.add(g, Ui.cell(BulletinActivity.this, Ui.icon(BulletinActivity.this, R.drawable.i_campaign), b.optString("body"), b.optString("author") + " · 截止 " + until, del, null));
                }
                list.addView(g, Ui.fill());
            }
        });
    }
}
