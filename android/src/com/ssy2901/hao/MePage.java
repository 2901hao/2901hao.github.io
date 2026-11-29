package com.ssy2901.hao;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;

/** “我”：资料、收藏和其它功能入口、通知设置、线路、更新、退出 */
class MePage extends MainActivity.Page {
    private static final int[] SECONDS = {30, 60, 300};
    private static final String[] SECOND_NAMES = {"30 秒（更及时，更费电）", "1 分钟（推荐）", "5 分钟（省电）"};

    private final ScrollView scroll;
    private final LinearLayout box;
    private String bio = "";
    private String stats = "";

    MePage(MainActivity a) {
        super(a);
        box = Ui.col(a);
        scroll = Ui.scroll(a, box);
    }

    @Override View view() { return scroll; }

    @Override void refresh() {
        draw();
        final String me = a.app.user();
        a.app.api("/api/forum/profile", App.json("name", me), new App.Callback() {
            @Override public void done(Net.Res r) {
                if (!r.ok() || !a.alive() || !me.equals(a.app.user())) return;
                JSONObject p = r.body.optJSONObject("profile");
                bio = p.optString("bio");
                stats = "关注 " + p.optInt("following") + " · 粉丝 " + p.optInt("followers") + " · 获赞 " + p.optInt("likes_received");
                a.app.prefs.edit().putString("av", p.isNull("av") ? "" : p.optString("av")).apply();
                draw();
            }
        });
    }

    private void header(String s) {
        TextView t = Ui.soft(a, s);
        Ui.pad(t, 14, 9);
        box.addView(t);
    }

    private void row(String icon, String title, String sub, View.OnClickListener on) {
        TextView arrow = Ui.soft(a, "›");
        box.addView(Ui.cell(a, Ui.icon(a, icon), title, sub, arrow, on), Ui.fill());
    }

    private View.OnClickListener web(final String path) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.web(a, path); }
        };
    }

    private View.OnClickListener toggle(final String key) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.app.prefs.edit().putBoolean(key, !a.app.prefs.getBoolean(key, true)).apply();
                NotifyService.sync(a);
                draw();
            }
        };
    }

    private String onOff(String key) { return a.app.prefs.getBoolean(key, true) ? "已开启" : "已关闭"; }

    private void draw() {
        final String me = a.app.user();
        box.removeAllViews();
        LinearLayout card = Ui.cell(a, Ui.avatar(a, me, a.app.prefs.getString("av", ""), 60), me,
                (bio.length() > 0 ? bio : "点这里查看个人主页") + (stats.length() > 0 ? "\n" + stats : ""), Ui.soft(a, "›"), new View.OnClickListener() {
                    @Override public void onClick(View v) { a.openUser(me); }
                });
        box.addView(card, Ui.fill());

        header("资料");
        row("🖼️", "更换头像", null, new View.OnClickListener() {
            @Override public void onClick(View v) { avatarMenu(); }
        });
        row("✏️", "修改简介", null, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.prompt(a, "个人简介", bio, true, new Ui.Text() {
                    @Override public void ok(final String s) {
                        a.api("/api/forum/profile_set", App.json("bio", s), new App.Callback() {
                            @Override public void done(Net.Res r) { Ui.toast("已保存"); refresh(); }
                        });
                    }
                });
            }
        });
        row("🔑", "修改密码", null, new View.OnClickListener() {
            @Override public void onClick(View v) { password(); }
        });

        header("功能");
        row("⭐", "我的收藏", "网页版", web("forum/#/marks"));
        row("📁", "网盘", "网页版", web("forum/#/drive"));
        row("📊", "问卷", "网页版", web("forum/#/surveys"));
        row("🎮", "游戏", "网页版", web("school/"));
        row("🏅", "运动", "网页版", web("sports/"));
        row("🏠", "网站首页", null, web(""));

        header("通知");
        row("💬", "新消息提醒", onOff("notify_msg"), toggle("notify_msg"));
        row("🔔", "互动提醒", onOff("notify_social") + " · 回复、赞、关注、@我", toggle("notify_social"));
        row("👁️", "通知里显示消息内容", onOff("notify_preview"), toggle("notify_preview"));
        final int seconds = a.app.prefs.getInt("interval", 60);
        row("⏱️", "检查频率", seconds < 60 ? seconds + " 秒" : (seconds / 60) + " 分钟" + "（锁屏时会放慢）", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.menu(a, "检查新消息的频率", Arrays.asList(SECOND_NAMES), new Ui.Pick() {
                    @Override public void pick(int w) {
                        a.app.prefs.edit().putInt("interval", SECONDS[w]).apply();
                        NotifyService.sync(a);
                        draw();
                    }
                });
            }
        });
        row("⚙️", "系统通知设置", "声音、横幅等在这里调整", new View.OnClickListener() {
            @Override public void onClick(View v) { notificationSettings(); }
        });
        PowerManager pm = (PowerManager) a.getSystemService(android.content.Context.POWER_SERVICE);
        boolean free = pm.isIgnoringBatteryOptimizations(a.getPackageName());
        row("🔋", "后台运行", free ? "已不受电池优化限制" : "收不到后台通知时：把本应用设为“不优化”，并允许自启动", new View.OnClickListener() {
            @Override public void onClick(View v) { batterySettings(); }
        });

        header("应用");
        row("📡", "服务器线路", a.app.net.servers().manual() == null ? "自动选择" : "手动固定", new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new Intent(a, ServerActivity.class)); }
        });
        row("⬆️", "检查更新", "当前版本 " + version(), new View.OnClickListener() {
            @Override public void onClick(View v) { a.checkUpdate(true); }
        });
        box.addView(Ui.button(a, "退出登录", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(a, "退出登录", me, new Runnable() {
                    @Override public void run() {
                        // 先带着令牌通知服务器，再清掉本机登录状态
                        final JSONObject p = App.json("token", a.app.token());
                        a.app.pool.execute(new Runnable() {
                            @Override public void run() { a.app.net.post("/api/logout", p); }
                        });
                        a.app.signOut(true);
                    }
                });
            }
        }), Ui.margin(a, Ui.fill(), 16, 20, 16, 28));
    }

    private String version() {
        try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    private void avatarMenu() {
        Ui.menu(a, "头像", Arrays.asList("从相册选择", "移除头像"), new Ui.Pick() {
            @Override public void pick(int w) {
                if (w == 1) {
                    a.api("/api/avatar_remove", null, new App.Callback() {
                        @Override public void done(Net.Res r) { a.app.prefs.edit().remove("av").apply(); refresh(); }
                    });
                    return;
                }
                a.pickImages(false, new BaseActivity.PickImages() {
                    @Override public void picked(final List<Uri> uris) { uploadAvatar(uris.get(0)); }
                });
            }
        });
    }

    private void uploadAvatar(final Uri uri) {
        Ui.toast("头像上传中…");
        a.app.pool.execute(new Runnable() {
            @Override public void run() {
                Net.Res r = null;
                String problem = "读不出这张图片";
                try { r = a.app.call("/api/avatar_set", App.json("data", Images.avatarData(a, uri))); }
                catch (Exception e) { if (e.getMessage() != null) problem = e.getMessage(); }
                final Net.Res res = r;
                final String err = problem;
                a.app.main.post(new Runnable() {
                    @Override public void run() {
                        if (res != null && res.ok()) {
                            a.app.prefs.edit().putString("av", res.body.optString("v")).apply();
                            Ui.toast("头像已更新");
                            if (a.alive()) refresh();
                        } else Ui.toast(res != null ? App.error(res) : err);
                    }
                });
            }
        });
    }

    private void password() {
        LinearLayout f = Ui.col(a);
        Ui.pad(f, 18, 8);
        final EditText old = Ui.input(a, "当前密码", false), fresh = Ui.input(a, "新密码（至少 6 位）", false), again = Ui.input(a, "再输入一次新密码", false);
        for (EditText e : new EditText[]{old, fresh, again}) {
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            f.addView(e, Ui.margin(a, Ui.fill(), 0, 0, 0, 8));
        }
        new android.app.AlertDialog.Builder(a).setTitle("修改密码").setView(f).setNegativeButton("取消", null)
                .setPositiveButton("确定", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String o = old.getText().toString(), n = fresh.getText().toString();
                        if (o.length() == 0 || n.length() == 0) { Ui.toast("请填写完整"); return; }
                        if (!n.equals(again.getText().toString())) { Ui.toast("两次输入的新密码不一致"); return; }
                        a.api("/api/change_password", App.json("old", o, "new", n), new App.Callback() {
                            @Override public void done(Net.Res r) { Ui.toast("密码已修改，其它设备需要重新登录"); }
                        });
                    }
                }).show();
    }

    private void notificationSettings() {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                a.startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", a.getPackageName()));
                return;
            } catch (Exception ignored) { }
        }
        appDetails();
    }

    private void batterySettings() {
        Ui.menu(a, "后台运行设置", Arrays.asList("电池优化列表", "应用信息（自启动、耗电管理）"), new Ui.Pick() {
            @Override public void pick(int w) {
                if (w == 0) {
                    try { a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); return; }
                    catch (Exception ignored) { }
                }
                appDetails();
            }
        });
    }

    private void appDetails() {
        try { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); }
        catch (Exception e) { Ui.toast("请在系统设置里打开本应用的信息页"); }
    }
}
