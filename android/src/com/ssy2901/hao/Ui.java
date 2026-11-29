package com.ssy2901.hao;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 用代码搭界面的小工具（不依赖任何第三方库） */
public final class Ui {
    private Ui() { }

    public static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
    private static int pick(Context c, String light, String night) { return Color.parseColor(dark(c) ? night : light); }
    public static int bg(Context c) { return pick(c, "#F2F0EA", "#0A1226"); }
    public static int card(Context c) { return pick(c, "#FFFFFF", "#121D3A"); }
    public static int ink(Context c) { return pick(c, "#0B1F44", "#EEF0F6"); }
    public static int soft(Context c) { return pick(c, "#65708A", "#98A4C0"); }
    public static int line(Context c) { return pick(c, "#E4DFD3", "#233157"); }
    public static int blue(Context c) { return pick(c, "#024FA2", "#5A9BEB"); }
    public static int red(Context c) { return pick(c, "#E5222C", "#FF4F59"); }
    public static int mine(Context c) { return pick(c, "#CFE3FF", "#1F4A85"); }

    public static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    public static LinearLayout.LayoutParams fill() { return new LinearLayout.LayoutParams(-1, -2); }
    public static LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-2, -2); }
    public static LinearLayout.LayoutParams grow() { return new LinearLayout.LayoutParams(0, -2, 1); }
    public static LinearLayout.LayoutParams size(Context c, int w, int h) { return new LinearLayout.LayoutParams(dp(c, w), dp(c, h)); }
    public static LinearLayout.LayoutParams margin(Context c, LinearLayout.LayoutParams p, int l, int t, int r, int b) {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }
    public static void pad(View v, int h, int vv) {
        Context c = v.getContext();
        v.setPadding(dp(c, h), dp(c, vv), dp(c, h), dp(c, vv));
    }

    public static TextView text(Context c, CharSequence s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }
    public static TextView title(Context c, CharSequence s) {
        TextView t = text(c, s, 16, ink(c));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    public static TextView soft(Context c, CharSequence s) { return text(c, s, 13, soft(c)); }
    /** 单行省略：长名字放在列表里不能把别的内容挤没 */
    public static TextView one(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    public static GradientDrawable round(int color, int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static TextView button(Context c, String label, boolean primary, final View.OnClickListener on) {
        TextView b = text(c, label, 15, primary ? Color.WHITE : blue(c));
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 42));
        pad(b, 16, 8);
        GradientDrawable g = round(primary ? Color.parseColor("#024FA2") : card(c), dp(c, 10));
        if (!primary) g.setStroke(dp(c, 1), line(c));
        b.setBackground(g);
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(on);
        return b;
    }

    public static TextView link(Context c, String label, View.OnClickListener on) {
        TextView b = soft(c, label);
        pad(b, 6, 8);
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(on);
        return b;
    }

    public static EditText input(Context c, String hint, boolean multi) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(ink(c));
        e.setHintTextColor(soft(c));
        GradientDrawable g = round(card(c), dp(c, 10));
        g.setStroke(dp(c, 1), line(c));
        e.setBackground(g);
        pad(e, 12, 10);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setGravity(Gravity.TOP);
        } else e.setSingleLine(true);
        return e;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(line(c));
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    /** 通用列表行：左侧图标 / 头像，两行文字，右侧内容 */
    public static LinearLayout cell(Context c, View left, CharSequence title, CharSequence sub, View right, View.OnClickListener on) {
        LinearLayout box = col(c);
        box.setBackgroundColor(card(c));
        LinearLayout r = row(c);
        pad(r, 14, 11);
        if (left != null) {
            LinearLayout.LayoutParams p = left.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) left.getLayoutParams() : wrap();
            p.setMargins(0, 0, dp(c, 12), 0);
            r.addView(left, p);
        }
        LinearLayout mid = col(c);
        mid.addView(title(c, title));
        if (sub != null && sub.length() > 0) {
            TextView s = soft(c, sub);
            s.setMaxLines(3);
            s.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(s);
        }
        r.addView(mid, grow());
        if (right != null) r.addView(right, margin(c, wrap(), 8, 0, 0, 0));
        box.addView(r, fill());
        box.addView(divider(c));
        if (on != null) {
            r.setClickable(true);
            r.setFocusable(true);
            android.util.TypedValue tv = new android.util.TypedValue();
            c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            r.setBackgroundResource(tv.resourceId);
            pad(r, 14, 11);
            r.setOnClickListener(on);
        }
        return box;
    }

    public static TextView icon(Context c, String emoji) {
        TextView t = text(c, emoji, 20, ink(c));
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(bg(c), dp(c, 9)));
        t.setLayoutParams(size(c, 40, 40));
        return t;
    }

    public static TextView badge(Context c, int n) {
        TextView t = text(c, n > 99 ? "99+" : String.valueOf(n), 11, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(c, 18));
        t.setPadding(dp(c, 5), 0, dp(c, 5), 0);
        t.setBackground(round(red(c), dp(c, 9)));
        t.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
        return t;
    }

    public static TextView empty(Context c, String s) {
        TextView t = soft(c, s);
        t.setGravity(Gravity.CENTER);
        pad(t, 24, 48);
        t.setLayoutParams(fill());
        return t;
    }

    public static ScrollView scroll(Context c, View child) {
        ScrollView s = new ScrollView(c);
        s.setFillViewport(true);
        s.addView(child, new FrameLayout.LayoutParams(-1, -2));
        return s;
    }

    /** 圆角头像：先画首字母，有头像再盖上图片 */
    public static FrameLayout avatar(Context c, String name, String version, int dps) {
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(size(c, dps, dps));
        String[] colors = {"#2D9CDB", "#3FB27F", "#E8A200", "#FF6B5E", "#8E6BD8", "#E0509A", "#12A3BF", "#7FA31F"};
        int h = 0;
        for (int i = 0; i < name.length(); i++) h = h * 31 + name.charAt(i);
        TextView t = text(c, name.length() > 0 ? new String(Character.toChars(name.codePointAt(0))).toUpperCase(Locale.ROOT) : "?", Math.max(11, dps * 2 / 5), Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        t.setBackground(round(Color.parseColor(colors[(int) ((h & 0xffffffffL) % colors.length)]), dp(c, dps / 5f)));
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        if (version != null && version.length() > 0 && !version.equals("0") && !version.equals("null")) {
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(img, new FrameLayout.LayoutParams(-1, -1));
            Images.avatar(img, name, version, dp(c, dps / 5f));
        }
        f.setContentDescription(name);
        return f;
    }

    public static String when(long ts) {
        Calendar d = Calendar.getInstance(), n = Calendar.getInstance();
        d.setTimeInMillis(ts);
        if (System.currentTimeMillis() - ts < 60000) return "刚刚";
        String hm = new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(ts));
        if (d.get(Calendar.YEAR) == n.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)) return hm;
        n.add(Calendar.DAY_OF_YEAR, -1);
        if (d.get(Calendar.YEAR) == n.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)) return "昨天 " + hm;
        String fmt = d.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR) ? "M-d HH:mm" : "yyyy-M-d";
        return new SimpleDateFormat(fmt, Locale.ROOT).format(new Date(ts));
    }

    public static void toast(String s) { Toast.makeText(App.get(), s, Toast.LENGTH_SHORT).show(); }

    public static void copy(Context c, String s) {
        ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("text", s));
        toast("已复制");
    }

    public static void web(Context c, String path) {
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(path.startsWith("https://") ? path : App.SITE + path))); }
        catch (Exception e) { toast("没有可以打开网页的应用"); }
    }

    public interface Pick { void pick(int which); }
    public static void menu(Context c, String title, List<String> items, final Pick on) {
        AlertDialog.Builder b = new AlertDialog.Builder(c);
        if (title != null) b.setTitle(title);
        b.setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) { on.pick(which); }
        }).show();
    }

    public static void confirm(Context c, String title, String msg, final Runnable yes) {
        new AlertDialog.Builder(c).setTitle(title).setMessage(msg).setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { yes.run(); }
                }).show();
    }

    public interface Text { void ok(String s); }
    public static void prompt(Context c, String title, String value, boolean multi, final Text on) {
        final EditText e = input(c, "", multi);
        e.setText(value);
        e.setSelection(e.length());
        if (multi) e.setMinLines(3);
        FrameLayout f = new FrameLayout(c);
        pad(f, 18, 8);
        f.addView(e, new ViewGroup.LayoutParams(-1, -2));
        new AlertDialog.Builder(c).setTitle(title).setView(f).setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { on.ok(e.getText().toString().trim()); }
                }).show();
    }
}
