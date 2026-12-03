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
import android.widget.Switch;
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

    private LinearLayout group;

    private void header(String s) {
        box.addView(Ui.section(a, s));
        group = Ui.group(a);
        box.addView(group);
    }

    private void row(int icon, String title, String sub, View.OnClickListener on) {
        Ui.into(group, Ui.cell(a, Ui.icon(a, icon), title, sub, Ui.glyph(a, R.drawable.i_chevron_right, Ui.soft(a), 20), on));
    }

    /** 内置的离线网页 */
    private View.OnClickListener page(final String path, final String title) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.page(a, path, title); }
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

    private void check(int icon, String title, final String key, String extra) {
        boolean on = a.app.prefs.getBoolean(key, true);
        Switch s = new Switch(a);
        s.setChecked(on);
        s.setClickable(false);
        s.setFocusable(false);
        s.setContentDescription(title);
        Ui.into(group, Ui.cell(a, Ui.icon(a, icon), title, extra, s, toggle(key)));
    }

    /** 标题 + 一排可选项 */
    private void choose(int icon, String title, String[] names, int selected, Ui.Pick on) {
        LinearLayout c = Ui.col(a);
        LinearLayout head = Ui.row(a);
        head.addView(Ui.icon(a, icon));
        head.addView(Ui.title(a, title), Ui.margin(a, Ui.grow(), 14, 0, 0, 0));
        c.addView(head, Ui.fill());
        c.addView(new Ui.Segments(a, names, selected, on).view, Ui.margin(a, Ui.fill(), 0, 10, 0, 0));
        Ui.pad(c, 16, 12);
        if (group.getChildCount() > 0) group.addView(Ui.divider(a));
        group.addView(c, Ui.fill());
    }

    private void draw() {
        final String me = a.app.user();
        box.removeAllViews();
        LinearLayout profile = Ui.group(a);
        Ui.into(profile, Ui.cell(a, Ui.avatar(a, me, a.app.prefs.getString("av", ""), 60), me,
                (bio.length() > 0 ? bio : "点这里查看个人主页") + (stats.length() > 0 ? "\n" + stats : ""), Ui.glyph(a, R.drawable.i_chevron_right, Ui.soft(a), 20), new View.OnClickListener() {
                    @Override public void onClick(View v) { a.openUser(me); }
                }));
        box.addView(profile, Ui.margin(a, Ui.fill(), Skin.of(a).paper() ? 0 : 12, 10, Skin.of(a).paper() ? 0 : 12, 0));

        if (a.app.isAdmin()) {
            header("管理（仅 admin / root）");
            row(R.drawable.i_campaign, "小喇叭（广播）", "发布滚动公告，到期自动消失", new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new android.content.Intent(a, BulletinActivity.class)); }
        });
        row(R.drawable.i_admin_panel_settings, "管理后台", "用户、版主和密码管理", page("forum/#/admin", "管理后台"));
            row(R.drawable.i_history, "登录记录", "全部账号的登录记录和风险提醒", page("forum/#/logins", "登录记录"));
            row(R.drawable.i_flag, "举报处理", "同学提交的举报", page("forum/#/reports", "举报处理"));
        }

        header("资料");
        row(R.drawable.i_account_circle, "更换头像", null, new View.OnClickListener() {
            @Override public void onClick(View v) { avatarMenu(); }
        });
        row(R.drawable.i_edit, "修改简介", null, new View.OnClickListener() {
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
        row(R.drawable.i_vpn_key, "修改密码", null, new View.OnClickListener() {
            @Override public void onClick(View v) { password(); }
        });

        row(R.drawable.i_history, "活动记录", "注册、登录、浏览、关闭的记录", new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new android.content.Intent(a, ActivityLogActivity.class)); }
        });

        header("功能");
        row(R.drawable.i_star_o, "我的收藏", null, page("forum/#/marks", "我的收藏"));
        row(R.drawable.i_folder, "网盘", null, page("forum/#/drive", "网盘"));
        row(R.drawable.i_poll, "问卷", null, page("forum/#/surveys", "问卷"));
        row(R.drawable.i_bookmark_border, "话题管理", null, page("forum/#/topics", "话题"));
        row(R.drawable.i_mail, "网页私信", null, page("forum/#/dm", "网页私信"));
        row(R.drawable.i_block, "黑名单", null, page("forum/#/blocks", "黑名单"));
        row(R.drawable.i_file_download, "软件下载", null, page("software/", "软件下载"));
        row(R.drawable.i_sports_esports, "游戏", null, page("school/", "游戏"));
        row(R.drawable.i_emoji_events, "运动会", null, page("sports/", "运动会"));
        row(R.drawable.i_home, "网站首页", null, page("", "2901班"));

        header("外观");
        choose(R.drawable.i_palette, "界面风格", Skin.NAMES, Arrays.asList(Skin.IDS).indexOf(Skin.id()), new Ui.Pick() {
            @Override public void pick(int w) { restyle("skin", Skin.IDS[w]); }
        });
        choose(R.drawable.i_dark_mode, "深浅色", Skin.THEME_NAMES, Arrays.asList(Skin.THEMES).indexOf(Skin.theme()), new Ui.Pick() {
            @Override public void pick(int w) { restyle("theme", Skin.THEMES[w]); }
        });

        row(R.drawable.i_language, "语言", Skin.LANG_NAMES[Arrays.asList(Skin.LANG_IDS).indexOf(Skin.lang())] + "（用于内置网页：论坛、管理后台等）", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.menu(a, "语言", Arrays.asList(Skin.LANG_NAMES), new Ui.Pick() {
                    @Override public void pick(int w) { Skin.set("lang", Skin.LANG_IDS[w]); draw(); }
                });
            }
        });

        header("通知");
        check(R.drawable.i_chat_bubble_o, "新消息提醒", "notify_msg", null);
        check(R.drawable.i_notifications_o, "互动提醒", "notify_social", "回复、赞、关注、@我");
        check(R.drawable.i_visibility, "通知里显示消息内容", "notify_preview", null);
        final int seconds = a.app.prefs.getInt("interval", 60);
        row(R.drawable.i_schedule, "检查频率", (seconds < 60 ? seconds + " 秒" : (seconds / 60) + " 分钟") + "（锁屏时会放慢）", new View.OnClickListener() {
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
        row(R.drawable.i_tune, "系统通知设置", "声音、横幅等在这里调整", new View.OnClickListener() {
            @Override public void onClick(View v) { notificationSettings(); }
        });
        PowerManager pm = (PowerManager) a.getSystemService(android.content.Context.POWER_SERVICE);
        boolean free = pm.isIgnoringBatteryOptimizations(a.getPackageName());
        row(R.drawable.i_battery_charging_full, "后台运行", free ? "已不受电池优化限制" : "收不到后台通知时：把本应用设为“不优化”，并允许自启动", new View.OnClickListener() {
            @Override public void onClick(View v) { batterySettings(); }
        });

        header("应用");
        row(R.drawable.i_dns, "服务器线路", a.app.net.servers().manual() == null ? "自动选择" : "手动固定", new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new Intent(a, ServerActivity.class)); }
        });
        choose(R.drawable.i_system_update, "自动更新", Updater.MODE_NAMES, Updater.modeIndex(), new Ui.Pick() {
            @Override public void pick(int w) {
                a.app.prefs.edit().putString("update_mode", Updater.MODES[w]).apply();
                NotifyService.sync(a);
                draw();
            }
        });
        TextView hint = Ui.soft(a, Updater.hint(a));
        hint.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), Ui.dp(a, 12));
        group.addView(hint);
        row(R.drawable.i_refresh, "检查更新", "当前版本 " + version(), new View.OnClickListener() {
            @Override public void onClick(View v) { Updater.check(a, true); }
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
        Fonts.apply(box);
    }

    private void restyle(String key, String value) {
        Skin.set(key, value);
        // 稍等一下让选中状态显示出来，再用新风格重建页面
        a.app.main.postDelayed(new Runnable() {
            @Override public void run() { if (a.alive()) a.recreate(); }
        }, 120);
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
        final EditText old = Ui.input(a, "当前密码", false), fresh = Ui.input(a, "新密码（至少 6 位）", false), again = Ui.input(a, "再输入一次新密码", false);
        for (EditText e : new EditText[]{old, fresh, again}) {
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            f.addView(e, Ui.margin(a, Ui.fill(), 0, 0, 0, 8));
        }
        Ui.ask(a, "修改密码", f, "确定", new Runnable() {
            @Override public void run() {
                String o = old.getText().toString(), n = fresh.getText().toString();
                if (o.length() == 0 || n.length() == 0) { Ui.toast("请填写完整"); return; }
                if (!n.equals(again.getText().toString())) { Ui.toast("两次输入的新密码不一致"); return; }
                a.api("/api/change_password", App.json("old", o, "new", n), new App.Callback() {
                    @Override public void done(Net.Res r) { Ui.toast("密码已修改，其它设备需要重新登录"); }
                });
            }
        });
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
