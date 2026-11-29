package com.ssy2901.hao;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 主页：底部导航，默认是聊天 */
public class MainActivity extends BaseActivity {
    private static final String[] NAMES = {"聊天", "通讯录", "动态", "论坛", "我"};
    private static final String[] ICONS = {"💬", "👥", "🌅", "📋", "👤"};

    private final Page[] pages = new Page[5];
    private final TextView[] labels = new TextView[5];
    private TextView chatBadge;
    private int tab;

    /** 一个标签页 */
    public abstract static class Page {
        protected final MainActivity a;
        Page(MainActivity a) { this.a = a; }
        abstract View view();
        /** 切换到这一页或从别的页面返回时调用 */
        abstract void refresh();
        /** 自动刷新间隔，0 表示不自动刷新 */
        long interval() { return 0; }
        void tick() { }
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (!app.loggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.card(this));
        for (int i = 0; i < 5; i++) {
            final int n = i;
            FrameLayout cell = new FrameLayout(this);
            LinearLayout col = Ui.col(this);
            col.setGravity(Gravity.CENTER);
            col.addView(Ui.text(this, ICONS[i], 20, Ui.ink(this)), Ui.wrap());
            labels[i] = Ui.one(Ui.text(this, NAMES[i], 11, Ui.soft(this)));
            col.addView(labels[i], Ui.wrap());
            Ui.pad(col, 0, 6);
            cell.addView(col, new FrameLayout.LayoutParams(-1, -2));
            if (i == 0) {
                chatBadge = Ui.badge(this, 0);
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, Ui.dp(this, 18), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                p.leftMargin = Ui.dp(this, 34);
                p.topMargin = Ui.dp(this, 3);
                cell.addView(chatBadge, p);
            }
            cell.setContentDescription(NAMES[i]);
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(n); }
            });
            bar.addView(cell, Ui.grow());
        }
        root.addView(Ui.divider(this));
        root.addView(bar, Ui.fill());
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        NotifyService.sync(this);
        select(saved != null ? saved.getInt("tab", 0) : 0);
        checkUpdate(false);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        NotifyService.sync(this);
    }

    private void select(int n) {
        tab = n;
        for (int i = 0; i < 5; i++) labels[i].setTextColor(i == n ? Ui.blue(this) : Ui.soft(this));
        if (pages[n] == null) {
            pages[n] = n == 0 ? new ChatsPage(this) : n == 1 ? new ContactsPage(this) : n == 2 ? new MomentsPage(this) : n == 3 ? new ForumPage(this) : new MePage(this);
        }
        final Page p = pages[n];
        title(NAMES[n]);
        clearActions();
        if (n == 0) action("＋", "发起聊天", new View.OnClickListener() {
            @Override public void onClick(View v) { ((ChatsPage) p).add(); }
        });
        if (n == 2) {
            action("热搜", "热搜", new View.OnClickListener() {
                @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, MomentsActivity.class).putExtra("hot", true)); }
            });
            action("＋", "发动态", new View.OnClickListener() {
                @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, ComposeActivity.class)); }
            });
        }
        if (n == 3) action("＋", "发帖", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, ComposeActivity.class).putExtra("forum", true)); }
        });
        action("🔔", "通知", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, NotificationsActivity.class)); }
        });
        show(p.view());
        p.refresh();
        if (p.interval() > 0) every(p.interval(), new Runnable() {
            @Override public void run() { p.tick(); }
        });
        else stopTicking();
    }

    void setChatUnread(int n) {
        chatBadge.setText(n > 99 ? "99+" : String.valueOf(n));
        chatBadge.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
    }

    private boolean first = true;
    @Override protected void onResume() {
        super.onResume();
        if (!first && pages[tab] != null && (tab == 0 || tab == 4)) pages[tab].refresh();
        first = false;
    }

    /** 网站上有新版本时提示下载；verbose 时没有新版本也给个提示 */
    void checkUpdate(final boolean verbose) {
        app.pool.execute(new Runnable() {
            @Override public void run() {
                try {
                    byte[] data = Net.fetch(App.SITE + "download/version.json");
                    if (data == null) { if (verbose) tell("暂时查不到版本信息"); return; }
                    final org.json.JSONObject v = new org.json.JSONObject(new String(data, "UTF-8"));
                    int mine = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
                    if (v.optInt("versionCode") <= mine) { if (verbose) tell("已经是最新版本"); return; }
                    app.main.post(new Runnable() {
                        @Override public void run() {
                            if (alive()) Ui.confirm(MainActivity.this, "发现新版本 " + v.optString("versionName"), v.optString("notes") + "\n现在去下载吗？", new Runnable() {
                                @Override public void run() { Ui.web(MainActivity.this, "download/2901.apk"); }
                            });
                        }
                    });
                } catch (Exception e) { if (verbose) tell("暂时查不到版本信息"); }
            }
        });
    }

    private void tell(final String s) {
        app.main.post(new Runnable() {
            @Override public void run() { Ui.toast(s); }
        });
    }
}
