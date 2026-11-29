package com.ssy2901.hao;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 发动态（可带图、可转发）或发论坛帖子 */
public class ComposeActivity extends BaseActivity {
    private static final String[] VIS = {"public", "friends", "self"};
    private final List<Uri> images = new ArrayList<Uri>();
    private final List<String> uploaded = new ArrayList<String>();
    private boolean busy;
    private Runnable keep;

    @Override protected void onPause() {
        if (keep != null) keep.run();
        super.onPause();
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        final boolean forum = getIntent().getBooleanExtra("forum", false);
        final long repost = getIntent().getLongExtra("repost", 0);
        title(forum ? "发帖" : repost > 0 ? "转发" : "发动态");
        LinearLayout box = Ui.col(this);
        Ui.pad(box, 14, 14);
        final EditText head = Ui.input(this, "标题（60 字以内）", false);
        final EditText body = Ui.input(this, forum ? "正文（2000 字以内）" : "这一刻的想法… 用 #话题# 和 @同学", true);
        body.setMinLines(6);
        final String draft = "draft_" + app.user() + (forum ? "_post" : "_moment");
        if (repost == 0) body.setText(app.prefs.getString(draft, ""));
        if (forum) {
            head.setText(app.prefs.getString(draft + "_title", ""));
            box.addView(head, Ui.margin(this, Ui.fill(), 0, 0, 0, 10));
        }
        box.addView(body, Ui.fill());
        final Spinner vis = new Spinner(this);
        final TextView picked = Ui.soft(this, "");
        if (!forum) {
            LinearLayout r = Ui.row(this);
            r.addView(Ui.button(this, "🖼️ 添加图片", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pickImages(true, new PickImages() {
                        @Override public void picked(List<Uri> uris) {
                            for (Uri u : uris) if (images.size() < 9) images.add(u);
                            picked.setText("已选 " + images.size() + " 张");
                        }
                    });
                }
            }));
            r.addView(picked, Ui.margin(this, Ui.grow(), 10, 0, 0, 0));
            r.addView(Ui.link(this, "清除图片", new View.OnClickListener() {
                @Override public void onClick(View v) { images.clear(); uploaded.clear(); picked.setText(""); }
            }));
            box.addView(r, Ui.margin(this, Ui.fill(), 0, 10, 0, 6));
            ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, new String[]{"所有同学可见", "仅好友（互相关注）", "仅自己"});
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            vis.setAdapter(ad);
            box.addView(vis, Ui.fill());
        }
        final android.content.SharedPreferences.Editor ed = app.prefs.edit();
        keep = new Runnable() {
            @Override public void run() {
                if (repost == 0) ed.putString(draft, body.getText().toString()).putString(draft + "_title", head.getText().toString()).apply();
            }
        };
        every(2000, keep);
        action("发布", "发布", new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String text = body.getText().toString().trim(), t = head.getText().toString().trim();
                if (forum && (t.length() == 0 || text.length() == 0)) { Ui.toast("标题和正文都不能为空"); return; }
                if (!forum && repost == 0 && text.length() == 0 && images.isEmpty()) { Ui.toast("写点什么再发吧"); return; }
                if (busy) return;
                busy = true;
                keep.run();
                if (!images.isEmpty()) Ui.toast("图片上传中…");
                final String visibility = VIS[Math.max(0, vis.getSelectedItemPosition())];
                final List<Uri> toSend = new ArrayList<Uri>(images);
                app.pool.execute(new Runnable() {
                    @Override public void run() {
                        Net.Res r = null;
                        String problem = null;
                        try {
                            while (uploaded.size() < toSend.size()) uploaded.add(Images.upload(ComposeActivity.this, toSend.get(uploaded.size())));
                            JSONObject p = forum ? App.json("title", t, "body", text) : App.json("body", text, "vis", visibility, "att", new ArrayList<String>(uploaded), "repost_of", repost);
                            r = app.call(forum ? "/api/forum/create" : "/api/social/moment_create", p);
                        } catch (Exception e) { problem = e.getMessage(); }
                        final Net.Res res = r;
                        final String err = problem;
                        app.main.post(new Runnable() {
                            @Override public void run() {
                                busy = false;
                                if (res != null && res.ok()) {
                                    stopTicking();
                                    keep = null;   // 发出去了，离开时不要再存草稿
                                    if (repost == 0) app.prefs.edit().remove(draft).remove(draft + "_title").apply();
                                    Ui.toast("已发布");
                                    if (forum) startActivity(new Intent(ComposeActivity.this, PostActivity.class).putExtra("id", res.body.optLong("id")));
                                    finish();
                                } else if (alive()) Ui.toast(res != null ? App.error(res) : err == null ? "发布失败" : err);
                            }
                        });
                    }
                });
            }
        });
        show(Ui.scroll(this, box));
    }
}
