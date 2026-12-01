package com.ssy2901.hao;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.reflect.Array;
import java.util.HashMap;
import java.util.Map;

/**
 * 内置字体（assets/fonts，由 tools/fonts.py 生成）：思源黑体 / 思源宋体 / Roboto / 站酷快乐体。
 * 不依赖手机厂商的系统字体；字库里没有的生僻字和表情仍由系统显示。
 */
final class Fonts {
    private Fonts() { }

    private static final Map<String, Typeface> CACHE = new HashMap<String, Typeface>();

    /** 正文 */
    static Typeface body(Context c) {
        return Skin.id().equals("paper") ? asset(c, "serif-600.otf") : sans(c, 400);
    }

    /** 按钮等需要加粗的地方 */
    static Typeface bold(Context c) {
        return Skin.id().equals("paper") ? asset(c, "serif-600.otf") : sans(c, 700);
    }

    /** 列表里的名字、标题：Material 用常规字重（靠颜色和字号区分） */
    static Typeface strong(Context c) {
        String id = Skin.id();
        return id.equals("paper") ? asset(c, "serif-600.otf") : id.equals("glass") ? sans(c, 700) : sans(c, 400);
    }

    /** 顶栏和大标题 */
    static Typeface display(Context c) {
        String id = Skin.id();
        return id.equals("paper") ? asset(c, "serif-600.otf") : id.equals("glass") ? asset(c, "kuaile.ttf") : sans(c, 400);
    }

    private static synchronized Typeface asset(Context c, String file) {
        Typeface t = CACHE.get(file);
        if (t == null) {
            try { t = Typeface.createFromAsset(c.getApplicationContext().getAssets(), "fonts/" + file); }
            catch (Exception e) {
                android.util.Log.w("2901", "font " + file, e);
                t = Typeface.DEFAULT;
            }
            CACHE.put(file, t);
        }
        return t;
    }

    /** Android 10 起可以组合字体：拉丁字母用 Roboto，汉字用思源黑体。更旧的系统整段用思源黑体 */
    private static synchronized Typeface sans(Context c, int weight) {
        String key = "sans" + weight;
        Typeface t = CACHE.get(key);
        if (t != null) return t;
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                AssetManager a = c.getApplicationContext().getAssets();
                Object latin = family(a, "fonts/roboto-" + weight + ".ttf"), han = family(a, "fonts/sans-" + weight + ".otf");
                Class<?> family = Class.forName("android.graphics.fonts.FontFamily");
                Class<?> builder = Class.forName("android.graphics.Typeface$CustomFallbackBuilder");
                Object b = builder.getConstructor(family).newInstance(latin);
                builder.getMethod("addCustomFallback", family).invoke(b, han);
                builder.getMethod("setSystemFallback", String.class).invoke(b, "sans-serif");
                if (weight >= 600) {
                    Class<?> style = Class.forName("android.graphics.fonts.FontStyle");
                    builder.getMethod("setStyle", style).invoke(b, style.getConstructor(int.class, int.class).newInstance(weight, 0));
                }
                t = (Typeface) builder.getMethod("build").invoke(b);
            } catch (Exception e) {
                android.util.Log.w("2901", "font fallback", e);
            }
        }
        if (t == null) t = asset(c, "sans-" + weight + ".otf");
        CACHE.put(key, t);
        return t;
    }

    private static Object family(AssetManager a, String path) throws Exception {
        Class<?> font = Class.forName("android.graphics.fonts.Font");
        Class<?> fb = Class.forName("android.graphics.fonts.Font$Builder");
        Object f = fb.getMethod("build").invoke(fb.getConstructor(AssetManager.class, String.class).newInstance(a, path));
        Class<?> mb = Class.forName("android.graphics.fonts.FontFamily$Builder");
        Object m = mb.getConstructor(font).newInstance(f);
        return mb.getMethod("build").invoke(m);
    }

    private static synchronized boolean ours(Typeface t) { return t != null && CACHE.containsValue(t); }

    /** 把还没换过字体的控件（复选框、密码框等）也换成内置字体 */
    static void apply(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Typeface now = t.getTypeface();
            if (!ours(now)) t.setTypeface(now != null && now.isBold() ? bold(v.getContext()) : body(v.getContext()));
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }
}
