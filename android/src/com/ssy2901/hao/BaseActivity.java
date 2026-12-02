package com.ssy2901.hao;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 所有页面的底子：风格和深浅色、顶栏（返回 / 标题 / 按钮）、内容区、定时刷新、选图片 */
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
    private String stamp;
    private static int started;
    private TextView strip;

    /** 手动选了浅色 / 深色时，覆盖系统的深色模式设置 */
    @Override protected void attachBaseContext(Context base) {
        String theme = Skin.theme();
        if (!theme.equals("auto")) {
            Configuration c = new Configuration(base.getResources().getConfiguration());
            c.uiMode = (c.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | (theme.equals("dark") ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
            base = base.createConfigurationContext(c);
        }
        super.attachBaseContext(base);
    }

    @Override protected void onCreate(Bundle saved) {
        stamp = currentStamp();
        setTheme(Skin.windowTheme(Skin.id()));
        super.onCreate(saved);
        app = App.get();
        Skin s = Skin.of(this);
        getWindow().setBackgroundDrawable(Ui.window(this));
        systemBars(s, s.glass() ? s.bg : s.bar, s.glass() ? s.bg : s.bar);

        root = Ui.col(this);
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(s.bar);
        bar.setMinimumHeight(Ui.dp(this, 58));
        bar.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        boolean back = !isTaskRoot();
        if (back) bar.addView(Ui.iconButton(this, R.drawable.i_arrow_back, s.ink, "返回", new View.OnClickListener() {
            @Override public void onClick(View v) { onBackPressed(); }
        }));
        titleView = Ui.one(Ui.headline(this, "", 21));
        titleView.setPadding(Ui.dp(this, back ? 6 : 16), 0, Ui.dp(this, 8), 0);
        bar.addView(titleView, Ui.grow());
        actions = Ui.row(this);
        bar.addView(actions);
        root.addView(bar, Ui.fill());
        if (s.paper()) {
            View line = new View(this);
            line.setBackgroundColor(s.ink);
            root.addView(line, new LinearLayout.LayoutParams(-1, Ui.dp(this, 2)));
        }
        strip = Ui.text(this, "", 14, s.tonalFg);
        strip.setSingleLine(true);
        strip.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        strip.setMarqueeRepeatLimit(-1);
        strip.setHorizontallyScrolling(true);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setCompoundDrawablesWithIntrinsicBounds(Ui.tinted(this, R.drawable.i_campaign, s.tonalFg), null, null, null);
        strip.setCompoundDrawablePadding(Ui.dp(this, 8));
        strip.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        strip.setBackgroundColor(s.tonal);
        strip.setVisibility(View.GONE);
        root.addView(strip, new LinearLayout.LayoutParams(-1, Ui.dp(this, 34)));
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    /** 风格、深浅色、登录的账号 */
    private String currentStamp() { return Skin.stamp() + "/" + App.get().user(); }
    protected void refreshStamp() { stamp = currentStamp(); }

    /** 状态栏和导航栏的颜色；浅色背景用深色图标 */
    protected void systemBars(Skin s, int status, int navigation) {
        Window w = getWindow();
        w.setStatusBarColor(status | 0xFF000000);
        int flags = w.getDecorView().getSystemUiVisibility();
        if (s.dark) flags &= ~0x2000;
        else flags |= 0x2000;   // SYSTEM_UI_FLAG_LIGHT_STATUS_BAR（API 23）
        if (Build.VERSION.SDK_INT >= 26) {
            w.setNavigationBarColor(navigation | 0xFF000000);
            if (s.dark) flags &= ~0x10;
            else flags |= 0x10;   // SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else w.setNavigationBarColor(Color.BLACK);
        w.getDecorView().setSystemUiVisibility(flags);
    }

    protected void title(String s) { titleView.setText(s); }
    protected void clearActions() { actions.removeAllViews(); }
    /** 顶栏图标按钮；返回的外层可以再叠角标 */
    protected FrameLayout action(int icon, String desc, View.OnClickListener on) {
        FrameLayout f = new FrameLayout(this);
        ImageView b = Ui.iconButton(this, icon, Ui.ink(this), desc, on);
        f.addView(b, new FrameLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        actions.addView(f);
        return f;
    }
    /** 顶栏文字按钮（发布、完成……） */
    protected void action(String label, View.OnClickListener on) {
        TextView t = Ui.textButton(this, label, on);
        t.setContentDescription(label);
        actions.addView(t);
    }

    /** 右下角的悬浮按钮。要在 show() 之后调用 */
    protected void fab(int icon, String desc, View.OnClickListener on) {
        Skin s = Skin.of(this);
        int r = Ui.dp(this, s.paper() ? 2 : s.glass() ? 28 : 16);
        ImageView b = new ImageView(this);
        b.setImageDrawable(Ui.tinted(this, icon, s.fabFg));
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setContentDescription(desc);
        Ui.clickable(b, Ui.round(s.fab, r), r, on);
        b.setElevation(Ui.dp(this, 5));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56), Gravity.BOTTOM | Gravity.END);
        p.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 16));
        content.addView(b, p);
    }

    protected void show(View v) {
        content.removeAllViews();
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        Fonts.apply(v);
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
        // 在别的页面换过风格、深浅色或账号：重建本页
        if (!stamp.equals(currentStamp())) { recreate(); return; }
        // 登录在后台失效时（别处改了密码等），回到任何页面都转到登录页
        if (needsLogin() && !app.loggedIn()) {
            startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        }
        resumed = true;
        app.main.removeCallbacks(bulletinLoop);
        app.main.post(bulletinLoop);
        if (app.loggedIn()) ActivityLog.add("open", getClass().getSimpleName().replace("Activity", "").replace("Main", "主页（聊天/论坛）"));
        if (ticker != null) { app.main.removeCallbacks(loop); app.main.postDelayed(loop, tickEvery); }
    }
    @Override protected void onStart() {
        super.onStart();
        if (started++ == 0 && App.get().loggedIn()) ActivityLog.add("show", "应用");
    }
    @Override protected void onStop() {
        if (--started == 0 && !isChangingConfigurations() && App.get().loggedIn()) ActivityLog.add("hide", "应用");
        super.onStop();
    }
    private final Runnable bulletinLoop = new Runnable() {
        @Override public void run() { updateStrip(false); app.main.postDelayed(this, 60000); }
    };
    private void updateStrip(boolean force) {
        Bulletins.load(force, new Runnable() {
            @Override public void run() {
                if (!alive() || strip == null) return;
                String t = Bulletins.text();
                if (t.length() == 0) { strip.setVisibility(View.GONE); strip.setSelected(false); return; }
                if (!t.contentEquals(strip.getText())) strip.setText(t);
                strip.setVisibility(View.VISIBLE);
                strip.setSelected(true);
            }
        });
    }
    @Override protected void onPause() {
        app.main.removeCallbacks(bulletinLoop);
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
