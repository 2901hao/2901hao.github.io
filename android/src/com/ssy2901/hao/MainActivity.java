package com.ssy2901.hao;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 主页：底部导航，默认是聊天 */
public class MainActivity extends BaseActivity {
    private static final String[] NAMES = {"聊天", "通讯录", "论坛", "我"};
    private static final int[] ICONS = {R.drawable.i_chat_bubble_o, R.drawable.i_people_o, R.drawable.i_forum_o, R.drawable.i_person_o};
    private static final int[] ICONS_ON = {R.drawable.i_chat_bubble, R.drawable.i_people, R.drawable.i_forum, R.drawable.i_person};

    private final Page[] pages = new Page[4];
    private final TextView[] labels = new TextView[4];
    private final ImageView[] icons = new ImageView[4];
    private final View[] pills = new View[4];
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
        Skin s = Skin.of(this);
        systemBars(s, s.glass() ? s.bg : s.bar, s.glass() ? s.bg : s.nav);
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(s.nav);
        for (int i = 0; i < 4; i++) {
            final int n = i;
            FrameLayout cell = new FrameLayout(this);
            LinearLayout col = Ui.col(this);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            // 图标背后的胶囊指示器（Material）
            FrameLayout pill = new FrameLayout(this);
            View indicator = new View(this);
            indicator.setBackground(Ui.round(s.tonal, Ui.dp(this, 16)));
            pills[i] = indicator;
            pill.addView(indicator, new FrameLayout.LayoutParams(-1, -1));
            icons[i] = new ImageView(this);
            icons[i].setScaleType(ImageView.ScaleType.CENTER);
            pill.addView(icons[i], new FrameLayout.LayoutParams(-1, -1));
            col.addView(pill, Ui.size(this, 60, 32));
            labels[i] = Ui.one(Ui.text(this, NAMES[i], 12, s.soft));
            col.addView(labels[i], Ui.margin(this, Ui.wrap(), 0, 3, 0, 0));
            col.setPadding(0, Ui.dp(this, s.material() ? 10 : 7), 0, Ui.dp(this, s.material() ? 11 : 7));
            cell.addView(col, new FrameLayout.LayoutParams(-1, -2));
            if (i == 0) {
                chatBadge = Ui.badge(this, 0);
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, Ui.dp(this, 18), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                p.leftMargin = Ui.dp(this, 30);
                p.topMargin = Ui.dp(this, 6);
                cell.addView(chatBadge, p);
            }
            cell.setContentDescription(NAMES[i]);
            Ui.clickable(cell, null, 0, new View.OnClickListener() {
                @Override public void onClick(View v) { select(n); }
            });
            bar.addView(cell, Ui.grow());
        }
        if (!s.material()) root.addView(Ui.divider(this));
        root.addView(bar, Ui.fill());
        Fonts.apply(bar);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        NotifyService.sync(this);
        select(saved != null ? saved.getInt("tab", 0) : 0);
        if (saved != null) {
            final int y = saved.getInt("scroll", 0);
            final View v = pages[tab].view();
            v.post(new Runnable() {
                @Override public void run() { v.scrollTo(0, y); }
            });
        } else Updater.check(this, false);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        if (pages[tab] != null) out.putInt("scroll", pages[tab].view().getScrollY());
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        NotifyService.sync(this);
    }

    private void select(int n) {
        tab = n;
        Skin s = Skin.of(this);
        for (int i = 0; i < 4; i++) {
            boolean on = i == n;
            pills[i].setVisibility(on && s.material() ? View.VISIBLE : View.INVISIBLE);
            icons[i].setImageDrawable(Ui.tinted(this, on ? ICONS_ON[i] : ICONS[i], on ? (s.material() ? s.tonalFg : s.primary) : s.soft));
            labels[i].setTextColor(on ? (s.material() ? s.ink : s.primary) : s.soft);
            labels[i].setTypeface(on ? Fonts.bold(this) : Fonts.body(this));
        }
        if (pages[n] == null) {
            pages[n] = n == 0 ? new ChatsPage(this) : n == 1 ? new ContactsPage(this) : n == 2 ? new ForumPage(this) : new MePage(this);
        }
        final Page p = pages[n];
        title(n == 0 ? "2901班" : NAMES[n]);
        clearActions();
        if (n == 2) action(R.drawable.i_local_fire_department, "热搜", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, MomentsActivity.class).putExtra("hot", true)); }
        });
        action(R.drawable.i_notifications_o, "通知", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, NotificationsActivity.class)); }
        });
        ViewGroup page = (ViewGroup) p.view();
        boolean hasFab = n == 0 || n == 2;
        page.setPadding(0, 0, 0, Ui.dp(this, hasFab ? 88 : 12));
        page.setClipToPadding(false);
        show(page);
        if (n == 0) fab(R.drawable.i_add, "发起聊天", new View.OnClickListener() {
            @Override public void onClick(View v) { ((ChatsPage) p).add(); }
        });
        if (n == 2) fab(R.drawable.i_edit, "发布", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.menu(MainActivity.this, "发布", java.util.Arrays.asList("发帖子", "发动态"), new Ui.Pick() {
                    @Override public void pick(int w) {
                        startActivity(new Intent(MainActivity.this, ComposeActivity.class).putExtra("forum", w == 0));
                    }
                });
            }
        });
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
        if (!first && pages[tab] != null && (tab == 0 || tab == 3)) pages[tab].refresh();
        first = false;
        Updater.resume(this);
    }
}
