package com.ssy2901.hao;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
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

/** 用代码搭界面的小工具（不依赖任何第三方库）。颜色、圆角、字体跟着当前风格走 */
public final class Ui {
    private Ui() { }

    public static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
    public static int bg(Context c) { return Skin.of(c).bg; }
    public static int card(Context c) { return Skin.of(c).card; }
    public static int ink(Context c) { return Skin.of(c).ink; }
    public static int soft(Context c) { return Skin.of(c).soft; }
    public static int line(Context c) { return Skin.of(c).line; }
    /** 强调色 */
    public static int blue(Context c) { return Skin.of(c).primary; }
    public static int red(Context c) { return Skin.of(c).red; }

    /** 同一个颜色换一个透明度（0–255） */
    static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    public static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    // ---------- 布局 ----------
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

    // ---------- 文字 ----------
    public static TextView text(Context c, CharSequence s, int sp, int color) {
        TextView t = new TextView(c);
        t.setTypeface(Fonts.body(c));
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }
    /** 列表里的名字、小标题 */
    public static TextView title(Context c, CharSequence s) {
        TextView t = text(c, s, 16, ink(c));
        t.setTypeface(Fonts.strong(c));
        return t;
    }
    /** 大标题 */
    public static TextView headline(Context c, CharSequence s, int sp) {
        TextView t = text(c, s, sp, ink(c));
        t.setTypeface(Fonts.display(c));
        return t;
    }
    public static TextView soft(Context c, CharSequence s) { return text(c, s, 13, soft(c)); }
    /** 分组上面的小标题 */
    public static TextView section(Context c, String s) {
        TextView t = text(c, s, 13, Skin.of(c).paper() ? soft(c) : blue(c));
        t.setTypeface(Fonts.bold(c));
        t.setPadding(dp(c, 20), dp(c, 16), dp(c, 20), dp(c, 6));
        return t;
    }
    /** 单行省略：长名字放在列表里不能把别的内容挤没 */
    public static TextView one(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // ---------- 背景 ----------
    public static GradientDrawable round(int color, int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }
    public static GradientDrawable stroke(Context c, int color, int radiusPx, int strokeColor) {
        GradientDrawable g = round(color, radiusPx);
        g.setStroke(Math.max(1, dp(c, 1)), strokeColor);
        return g;
    }
    /** 点按时的水波纹；content 为 null 表示只有水波纹 */
    static Drawable ripple(Context c, Drawable content, int radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(ink(c), 0x24)), content, round(Color.WHITE, radiusPx));
    }
    public static void clickable(View v, Drawable content, int radiusPx, View.OnClickListener on) {
        v.setBackground(ripple(v.getContext(), content, radiusPx));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(on);
    }
    static void clip(View v, final int radiusPx) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) { o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx); }
        });
        v.setClipToOutline(true);
    }

    /** 整个窗口的底色；玻璃风带几团柔和的光斑 */
    static Drawable window(Context c) {
        final Skin s = Skin.of(c);
        if (!s.glass()) return new ColorDrawable(s.bg);
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private void blob(Canvas cv, float x, float y, float r, int color) {
                paint.setShader(new RadialGradient(x, y, r, alpha(color, s.dark ? 0x40 : 0x4D), alpha(color, 0), Shader.TileMode.CLAMP));
                cv.drawCircle(x, y, r, paint);
            }
            @Override public void draw(Canvas cv) {
                int w = getBounds().width(), h = getBounds().height();
                cv.drawColor(s.bg);
                blob(cv, 0, 0, w * 0.9f, 0xFFFDBA2D);
                blob(cv, w, h * 0.28f, w * 0.85f, 0xFF2D9CDB);
                blob(cv, w * 0.35f, h, w * 0.95f, 0xFFFF6B5E);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(ColorFilter f) { }
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }

    // ---------- 图标 ----------
    static Drawable tinted(Context c, int res, int color) {
        Drawable d = c.getResources().getDrawable(res).mutate();
        d.setTint(color);
        return d;
    }
    public static ImageView glyph(Context c, int res, int color, int dps) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(tinted(c, res, color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(size(c, dps, dps));
        return v;
    }
    /** 只有图标的圆形按钮 */
    public static ImageView iconButton(Context c, int res, int color, String desc, View.OnClickListener on) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(tinted(c, res, color));
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(desc);
        v.setLayoutParams(size(c, 46, 46));
        clickable(v, null, dp(c, 23), on);
        return v;
    }
    /** 列表左侧的圆形（纸白风是方形）图标 */
    public static FrameLayout icon(Context c, int res) {
        Skin s = Skin.of(c);
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(size(c, 40, 40));
        f.setBackground(round(s.tonal, dp(c, 40 * s.avatarRadius)));
        ImageView v = new ImageView(c);
        v.setImageDrawable(tinted(c, res, s.tonalFg));
        f.addView(v, new FrameLayout.LayoutParams(dp(c, 22), dp(c, 22), Gravity.CENTER));
        return f;
    }
    /** 同样样式，里面是一两个字（排行序号等） */
    public static TextView icon(Context c, String label) {
        Skin s = Skin.of(c);
        TextView t = text(c, label, 16, s.tonalFg);
        t.setTypeface(Fonts.bold(c));
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(s.tonal, dp(c, 40 * s.avatarRadius)));
        t.setLayoutParams(size(c, 40, 40));
        return t;
    }
    /** 在文字前面放一个小图标 */
    static void leading(TextView t, int res, int color, int dps) {
        Context c = t.getContext();
        Drawable d = tinted(c, res, color);
        d.setBounds(0, 0, dp(c, dps), dp(c, dps));
        t.setCompoundDrawablesRelative(d, null, null, null);
        t.setCompoundDrawablePadding(dp(c, 5));
    }
    /** 图标 + 文字的小操作按钮（赞、评论、转发、收藏） */
    public static TextView action(Context c, int res, String label, int color, View.OnClickListener on) {
        TextView t = one(text(c, label, 13, color));
        leading(t, res, color, 18);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(c, 40));
        pad(t, 8, 4);
        t.setContentDescription(label);
        clickable(t, null, dp(c, 20), on);
        return t;
    }

    // ---------- 按钮 ----------
    public static TextView button(Context c, String label, boolean primary, View.OnClickListener on) {
        Skin s = Skin.of(c);
        TextView b = text(c, label, 14, primary ? s.onPrimary : s.primary);
        b.setTypeface(Fonts.bold(c));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 42));
        pad(b, 20, 8);
        int r = dp(c, s.buttonRadius);
        clickable(b, primary ? round(s.primary, r) : stroke(c, s.glass() ? s.card : Color.TRANSPARENT, r, s.outline), r, on);
        return b;
    }

    public static TextView link(Context c, String label, View.OnClickListener on) {
        TextView b = soft(c, label);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setMinHeight(dp(c, 36));
        pad(b, 10, 6);
        clickable(b, null, dp(c, 18), on);
        return b;
    }

    /** 筛选用的小标签 */
    public static TextView chip(Context c, String label, boolean on, View.OnClickListener click) {
        Skin s = Skin.of(c);
        TextView t = one(text(c, label, 13, on ? s.tonalFg : s.ink));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 34));
        pad(t, 12, 5);
        paintChip(t, on);
        t.setOnClickListener(click);
        return t;
    }
    static void paintChip(TextView t, boolean on) {
        Context c = t.getContext();
        Skin s = Skin.of(c);
        int r = dp(c, s.paper() ? 2 : s.glass() ? 17 : 8);
        t.setTextColor(on ? s.tonalFg : s.ink);
        t.setBackground(ripple(c, on ? round(s.tonal, r) : stroke(c, s.glass() ? s.card : Color.TRANSPARENT, r, s.line), r));
        t.setClickable(true);
        t.setFocusable(true);
        t.setSelected(on);
    }

    /** 一排互斥选项（广场 / 关注、风格选择……） */
    public static final class Segments {
        final LinearLayout view;
        private final TextView[] items;
        int selected;

        Segments(Context c, String[] names, int selected, final Pick on) {
            view = row(c);
            items = new TextView[names.length];
            for (int i = 0; i < names.length; i++) {
                final int n = i;
                items[i] = one(text(c, names[i], 14, Ui.soft(c)));
                items[i].setGravity(Gravity.CENTER);
                items[i].setMinHeight(dp(c, 38));
                pad(items[i], 6, 6);
                items[i].setClickable(true);
                items[i].setFocusable(true);
                items[i].setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { select(n); on.pick(n); }
                });
                view.addView(items[i], margin(c, grow(), 3, 0, 3, 0));
            }
            select(selected);
        }

        /** n 为 -1 时全部不选中 */
        void select(int n) {
            selected = n;
            Context c = view.getContext();
            Skin s = Skin.of(c);
            int r = dp(c, s.paper() ? 2 : 19);
            for (int i = 0; i < items.length; i++) {
                boolean on = i == n;
                items[i].setTextColor(on ? s.tonalFg : s.soft);
                items[i].setTypeface(on ? Fonts.bold(c) : Fonts.body(c));
                items[i].setBackground(ripple(c, on ? round(s.tonal, r) : stroke(c, Color.TRANSPARENT, r, s.line), r));
                items[i].setSelected(on);
            }
        }
    }

    // ---------- 输入框 ----------
    private static Drawable field(Context c) {
        Skin s = Skin.of(c);
        int r = dp(c, s.fieldRadius);
        int fill = s.glass() ? s.card : s.paper() ? s.surface : Color.TRANSPARENT;
        GradientDrawable focused = round(fill, r), normal = stroke(c, fill, r, s.outline);
        focused.setStroke(dp(c, 2), s.primary);
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, focused);
        d.addState(new int[0], normal);
        return d;
    }

    public static EditText input(Context c, String hint, boolean multi) {
        EditText e = new EditText(c);
        e.setTypeface(Fonts.body(c));
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(ink(c));
        e.setHintTextColor(soft(c));
        e.setBackground(field(c));
        pad(e, 14, 11);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setGravity(Gravity.TOP);
        } else e.setSingleLine(true);
        return e;
    }

    /** 胶囊形搜索框 */
    public static EditText search(Context c, String hint) {
        EditText e = input(c, hint, false);
        Skin s = Skin.of(c);
        int r = dp(c, s.paper() ? 2 : 24);
        e.setBackground(s.paper() ? stroke(c, s.surface, r, s.line) : round(s.glass() ? s.card : s.bgAlt, r));
        e.setPadding(dp(c, 16), dp(c, 11), dp(c, 16), dp(c, 11));
        leading(e, R.drawable.i_search, s.soft, 20);
        e.setCompoundDrawablePadding(dp(c, 10));
        return e;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(line(c));
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    // ---------- 列表和卡片 ----------
    /**
     * 通用列表行：左侧图标 / 头像，两行文字，右侧内容。
     * 结构固定为 box → [row → [left, 文字列, right], 分隔线?]
     */
    public static LinearLayout cell(Context c, View left, CharSequence title, CharSequence sub, View right, View.OnClickListener on) {
        Skin s = Skin.of(c);
        LinearLayout box = col(c);
        LinearLayout r = row(c);
        r.setMinimumHeight(dp(c, 60));
        pad(r, 16, 10);
        if (left != null) {
            LinearLayout.LayoutParams p = left.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) left.getLayoutParams() : wrap();
            p.setMargins(0, 0, dp(c, 14), 0);
            r.addView(left, p);
        }
        LinearLayout mid = col(c);
        mid.addView(title(c, title));
        if (sub != null && sub.length() > 0) {
            TextView t = soft(c, sub);
            t.setMaxLines(3);
            t.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(t);
        }
        r.addView(mid, grow());
        if (right != null) r.addView(right, margin(c, wrap(), 8, 0, 0, 0));
        box.addView(r, fill());
        if (s.paper()) {
            box.setBackgroundColor(s.card);
            box.addView(divider(c));
        }
        if (s.glass()) {
            int rad = dp(c, 18);
            box.setBackground(stroke(c, s.card, rad, s.line));
            clip(box, rad);
            box.setLayoutParams(margin(c, fill(), 12, 4, 12, 4));
        }
        if (on != null) clickable(r, null, 0, on);
        return box;
    }

    /** 把 cell 放进列表（用 cell 自带的外边距） */
    public static void add(LinearLayout list, View cell) {
        list.addView(cell, cell.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) cell.getLayoutParams() : fill());
    }

    /** 设置页里的一组行：Material / 玻璃是圆角卡片，纸白是带上下线的通栏 */
    public static LinearLayout group(Context c) {
        Skin s = Skin.of(c);
        LinearLayout g = col(c);
        int r = dp(c, s.cardRadius);
        if (s.paper()) g.setBackgroundColor(s.card);
        else {
            g.setBackground(stroke(c, s.card, r, s.material() ? s.line : s.line));
            clip(g, r);
        }
        g.setLayoutParams(margin(c, fill(), s.paper() ? 0 : 12, 4, s.paper() ? 0 : 12, 4));
        return g;
    }

    /** 往组里加一行 */
    public static void into(LinearLayout group, LinearLayout cell) {
        Context c = group.getContext();
        cell.setBackground(null);
        cell.setClipToOutline(false);
        while (cell.getChildCount() > 1) cell.removeViewAt(1);
        if (group.getChildCount() > 0) group.addView(divider(c));
        group.addView(cell, fill());
    }

    /** 一张内容卡片（动态、帖子正文、个人资料） */
    public static LinearLayout card(Context c, View content) {
        Skin s = Skin.of(c);
        LinearLayout outer = col(c);
        outer.addView(content, fill());
        if (s.paper()) {
            outer.setBackgroundColor(s.card);
            outer.addView(divider(c));
            outer.setLayoutParams(fill());
        } else {
            int r = dp(c, s.cardRadius);
            outer.setBackground(stroke(c, s.card, r, s.line));
            clip(outer, r);
            outer.setLayoutParams(margin(c, fill(), 12, 5, 12, 5));
        }
        return outer;
    }

    /** 引用、投票、评论区这类卡片里的浅色块 */
    public static LinearLayout inset(Context c) {
        Skin s = Skin.of(c);
        LinearLayout l = col(c);
        l.setBackground(round(s.paper() ? s.bg : s.bgAlt, dp(c, s.paper() ? 2 : 12)));
        pad(l, 12, 8);
        return l;
    }

    public static TextView badge(Context c, int n) {
        TextView t = text(c, n > 99 ? "99+" : String.valueOf(n), 11, Skin.of(c).dark ? 0xFF202124 : Color.WHITE);
        t.setTypeface(Fonts.bold(c));
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(c, 18));
        t.setMinHeight(dp(c, 18));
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

    /** 头像：先画首字母，有头像再盖上图片 */
    public static FrameLayout avatar(Context c, String name, String version, int dps) {
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(size(c, dps, dps));
        String[] colors = {"#2D9CDB", "#3FB27F", "#E8A200", "#FF6B5E", "#8E6BD8", "#E0509A", "#12A3BF", "#7FA31F"};
        int h = 0;
        for (int i = 0; i < name.length(); i++) h = h * 31 + name.charAt(i);
        float radius = dp(c, dps * Skin.of(c).avatarRadius);
        TextView t = text(c, name.length() > 0 ? new String(Character.toChars(name.codePointAt(0))).toUpperCase(Locale.ROOT) : "?", Math.max(11, dps * 2 / 5), Color.WHITE);
        t.setTypeface(Fonts.bold(c));
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setBackground(round(Color.parseColor(colors[(int) ((h & 0xffffffffL) % colors.length)]), (int) radius));
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        if (version != null && version.length() > 0 && !version.equals("0") && !version.equals("null")) {
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(img, new FrameLayout.LayoutParams(-1, -1));
            Images.avatar(img, name, version, (int) radius);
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

    /** 用浏览器打开外部网址 */
    public static void browser(Context c, String url) {
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { toast("没有可以打开网页的应用"); }
    }

    /** 打开内置的离线网页，path 相对网站根目录，如 "forum/#/marks" */
    public static void page(Context c, String path, String title) {
        c.startActivity(new Intent(c, WebActivity.class).putExtra("path", path).putExtra("title", title));
    }

    // ---------- 弹窗 ----------
    public interface Pick { void pick(int which); }

    /** sheet 为 true 时从底部弹出，否则居中 */
    private static Dialog dialog(Context c, LinearLayout box, boolean sheet) {
        Skin s = Skin.of(c);
        Dialog d = new Dialog(c, Skin.dialogTheme(s.id));
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int r = dp(c, s.dialogRadius);
        GradientDrawable g = round(s.surface, r);
        if (sheet) g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        if (s.paper()) g.setStroke(dp(c, 1), s.outline);
        box.setBackground(g);
        clip(box, sheet ? 0 : r);
        d.setContentView(box);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int screen = c.getResources().getDisplayMetrics().widthPixels;
        w.setLayout(sheet ? Math.min(screen, dp(c, 640)) : Math.min(screen - dp(c, 48), dp(c, 420)), WindowManager.LayoutParams.WRAP_CONTENT);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setDimAmount(0.45f);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if (sheet) {
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
        }
        return d;
    }

    /** 底部菜单 */
    public static void menu(Context c, String title, List<String> items, final Pick on) {
        LinearLayout box = col(c);
        box.setPadding(0, dp(c, 10), 0, dp(c, 10));
        if (title != null) {
            TextView t = one(headline(c, title, 17));
            t.setGravity(Gravity.CENTER);
            pad(t, 24, 10);
            box.addView(t, fill());
        }
        LinearLayout list = col(c);
        final Dialog[] d = new Dialog[1];
        for (int i = 0; i < items.size(); i++) {
            final int n = i;
            TextView t = text(c, items.get(i), 16, ink(c));
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setMinHeight(dp(c, 52));
            pad(t, 24, 10);
            clickable(t, null, 0, new View.OnClickListener() {
                @Override public void onClick(View v) { d[0].dismiss(); on.pick(n); }
            });
            list.addView(t, fill());
        }
        ScrollView sc = new ScrollView(c);
        sc.addView(list);
        box.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        // 选项很多时限制高度
        int max = c.getResources().getDisplayMetrics().heightPixels * 3 / 4;
        sc.setLayoutParams(items.size() * dp(c, 52) > max ? new LinearLayout.LayoutParams(-1, max) : fill());
        d[0] = dialog(c, box, true);
        d[0].show();
    }

    /** 标题 + 内容 + 取消 / 确定。ok 为 null 时只有一个“知道了” */
    public static Dialog ask(Context c, String title, View content, String okLabel, final Runnable ok) {
        LinearLayout box = col(c);
        box.setPadding(dp(c, 24), dp(c, 20), dp(c, 24), dp(c, 14));
        box.addView(headline(c, title, 20), fill());
        ScrollView sc = new ScrollView(c);
        if (content != null) sc.addView(content);
        int max = c.getResources().getDisplayMetrics().heightPixels / 2;
        box.addView(new Capped(c, sc, max), margin(c, fill(), 0, 12, 0, 12));
        LinearLayout acts = row(c);
        acts.setGravity(Gravity.END);
        final Dialog[] d = new Dialog[1];
        if (ok != null) acts.addView(textButton(c, "取消", new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); }
        }));
        acts.addView(textButton(c, ok != null ? okLabel : "知道了", new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                if (ok != null) ok.run();
            }
        }));
        box.addView(acts, fill());
        d[0] = dialog(c, box, false);
        Fonts.apply(box);
        d[0].show();
        return d[0];
    }

    /** 高度不超过 max 的容器 */
    private static final class Capped extends FrameLayout {
        private final int max;
        Capped(Context c, View child, int max) {
            super(c);
            this.max = max;
            addView(child, new FrameLayout.LayoutParams(-1, -2));
        }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST)); }
    }

    static TextView textButton(Context c, String label, View.OnClickListener on) {
        TextView t = text(c, label, 14, blue(c));
        t.setTypeface(Fonts.bold(c));
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(c, 64));
        t.setMinHeight(dp(c, 40));
        pad(t, 14, 8);
        clickable(t, null, dp(c, 20), on);
        return t;
    }

    public static void confirm(Context c, String title, String msg, Runnable yes) {
        ask(c, title, text(c, msg, 15, soft(c)), "确定", yes);
    }

    public interface Text { void ok(String s); }
    public static void prompt(Context c, String title, String value, boolean multi, final Text on) {
        final EditText e = input(c, "", multi);
        e.setText(value);
        e.setSelection(e.length());
        if (multi) e.setMinLines(3);
        FrameLayout f = new FrameLayout(c);
        f.setPadding(0, dp(c, 4), 0, dp(c, 4));
        f.addView(e, new ViewGroup.LayoutParams(-1, -2));
        Dialog d = ask(c, title, f, "确定", new Runnable() {
            @Override public void run() { on.ok(e.getText().toString().trim()); }
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        e.requestFocus();
    }
}
