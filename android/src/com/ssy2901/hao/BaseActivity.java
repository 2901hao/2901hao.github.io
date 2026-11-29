package com.ssy2901.hao;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 所有页面的底子：顶栏（返回 / 标题 / 按钮）、内容区、定时刷新、选图片 */
public abstract class BaseActivity extends Activity {
    protected App app;
    protected LinearLayout root;
    protected FrameLayout content;
    private TextView titleView;
    private LinearLayout actions;
    private Runnable ticker;
    private long tickEvery;
    private boolean resumed;
    private PickImages picking;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        app = App.get();
        root = Ui.col(this);
        root.setBackgroundColor(Ui.bg(this));
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.parseColor(Ui.dark(this) ? "#14264D" : "#024FA2"));
        bar.setMinimumHeight(Ui.dp(this, 54));
        if (!isTaskRoot()) bar.addView(barButton("‹", "返回", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
        titleView = Ui.one(Ui.text(this, "", 18, Color.WHITE));
        titleView.getPaint().setFakeBoldText(true);
        Ui.pad(titleView, 14, 0);
        bar.addView(titleView, Ui.grow());
        actions = Ui.row(this);
        bar.addView(actions);
        root.addView(bar, Ui.fill());
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private TextView barButton(String label, String desc, View.OnClickListener on) {
        TextView t = Ui.text(this, label, label.equals("‹") ? 30 : label.length() > 2 ? 15 : 20, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(Ui.dp(this, 46));
        t.setMinHeight(Ui.dp(this, 54));
        Ui.pad(t, 8, 0);
        t.setContentDescription(desc);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(on);
        return t;
    }

    protected void title(String s) { titleView.setText(s); }
    protected void clearActions() { actions.removeAllViews(); }
    protected void action(String label, String desc, View.OnClickListener on) { actions.addView(barButton(label, desc, on)); }

    protected void show(View v) {
        content.removeAllViews();
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    protected boolean needsLogin() { return true; }

    protected boolean alive() { return !isFinishing() && !isDestroyed(); }

    /** 页面在前台时每隔 ms 毫秒执行一次 */
    protected void every(long ms, Runnable r) {
        stopTicking();
        ticker = r;
        tickEvery = ms;
        if (resumed) app.main.postDelayed(loop, ms);
    }
    protected void stopTicking() { app.main.removeCallbacks(loop); ticker = null; }
    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (ticker == null || !resumed) return;
            ticker.run();
            app.main.removeCallbacks(this);
            app.main.postDelayed(this, tickEvery);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        // 登录在后台失效时（别处改了密码等），回到任何页面都转到登录页
        if (needsLogin() && !app.loggedIn()) {
            startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        }
        resumed = true;
        if (ticker != null) { app.main.removeCallbacks(loop); app.main.postDelayed(loop, tickEvery); }
    }
    @Override protected void onPause() {
        resumed = false;
        app.main.removeCallbacks(loop);
        super.onPause();
    }

    /** 请求后端，页面还在就回调；失败自动提示 */
    protected void api(String path, JSONObject p, final App.Callback ok) {
        app.api(path, p, new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!alive()) return;
                if (r.ok()) { if (ok != null) ok.done(r); }
                else if (r.status != 401) Ui.toast(App.error(r));
            }
        });
    }

    public interface PickImages { void picked(List<Uri> uris); }

    protected void pickImages(boolean multiple, PickImages cb) {
        picking = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        if (multiple) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(Intent.createChooser(i, "选择图片"), 7); }
        catch (Exception e) { Ui.toast("没有可以选图片的应用"); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != 7 || result != RESULT_OK || data == null || picking == null) return;
        List<Uri> out = new ArrayList<Uri>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) out.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) out.add(data.getData());
        if (!out.isEmpty()) picking.picked(out);
    }

    protected void openUser(String name) { startActivity(new Intent(this, UserActivity.class).putExtra("name", name)); }
    protected void openChat(String peer) { startActivity(new Intent(this, ChatActivity.class).putExtra("user", peer)); }
    protected void openGroup(long id) { startActivity(new Intent(this, ChatActivity.class).putExtra("group", id)); }
}
