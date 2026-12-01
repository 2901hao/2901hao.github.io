package com.ssy2901.hao;

import android.content.Context;
import android.graphics.Color;

import java.util.HashMap;
import java.util.Map;

/** 界面风格（material 默认 / paper / glass）和深浅色。配色和网页版 shared/skins.css 保持一致 */
final class Skin {
    static final String[] IDS = {"material", "paper", "glass"};
    static final String[] NAMES = {"Material", "纸白宋体", "玻璃"};
    /** 内置网页的语言（和网站 shared/i18n.js 的语言代码一致）；"" 表示由网页自己决定 */
    static final String[] LANG_IDS = {"", "zh-CN", "zh-TW", "en", "yue", "nan", "de", "ko", "ja", "ru"};
    static final String[] LANG_NAMES = {"自动", "简体中文", "正體中文", "English", "粵語", "台語", "Deutsch", "한국어", "日本語", "Русский"};
    static String lang() {
        String v = App.get().prefs.getString("lang", "");
        for (String s : LANG_IDS) if (s.equals(v)) return v;
        return "";
    }
    static final String[] THEMES = {"auto", "light", "dark"};
    static final String[] THEME_NAMES = {"跟随系统", "浅色", "深色"};

    final String id;
    final boolean dark;
    /** surface 是弹窗等需要不透明的底色 */
    final int bg, bgAlt, card, surface, ink, soft, line, outline, primary, onPrimary, red, tonal, tonalFg, fab, fabFg, bar, nav, mine, mineFg, their;
    /** 圆角，单位 dp */
    final int cardRadius, buttonRadius, fieldRadius, bubbleRadius, dialogRadius;
    /** 头像圆角占边长的比例 */
    final float avatarRadius;

    private Skin(String id, boolean dark, String colors) {
        this.id = id;
        this.dark = dark;
        String[] s = colors.split(" ");
        int[] c = new int[s.length];
        for (int i = 0; i < s.length; i++) c[i] = Color.parseColor("#" + s[i]);
        bg = c[0]; bgAlt = c[1]; card = c[2]; surface = c[3]; ink = c[4]; soft = c[5]; line = c[6]; outline = c[7];
        primary = c[8]; onPrimary = c[9]; red = c[10]; tonal = c[11]; tonalFg = c[12]; fab = c[13]; fabFg = c[14];
        bar = c[15]; nav = c[16]; mine = c[17]; mineFg = c[18]; their = c[19];
        boolean paper = id.equals("paper"), glass = id.equals("glass");
        cardRadius = paper ? 2 : glass ? 20 : 16;
        buttonRadius = paper ? 2 : 22;
        fieldRadius = paper ? 2 : glass ? 14 : 8;
        bubbleRadius = paper ? 2 : 18;
        dialogRadius = paper ? 3 : glass ? 24 : 28;
        avatarRadius = paper ? 0.07f : 0.5f;
    }

    boolean material() { return id.equals("material"); }
    boolean paper() { return id.equals("paper"); }
    boolean glass() { return id.equals("glass"); }

    //                                    bg     alt    card     surface ink    soft   line   outline primary onPri  red    tonal  tonalFg fab   fabFg  bar      nav      mine   mineFg their
    private static final String M_LIGHT = "F8F9FA F1F3F4 FFFFFF FFFFFF 202124 5F6368 DADCE0 80868B 1A73E8 FFFFFF D93025 E8F0FE 1967D2 C2E7FF 001D35 F3F6FC F3F6FC D3E3FD 041E49 FFFFFF";
    private static final String M_DARK = "202124 35363A 2D2E31 2D2E31 E8EAED 9AA0A6 3C4043 80868B 8AB4F8 202124 F28B82 394457 D2E3FC 004A77 C2E7FF 2B2D30 2B2D30 0842A0 D3E3FD 3C4043";
    private static final String P_LIGHT = "FAF8F3 F1EDE4 FFFFFF FFFFFF 0B1F44 55627D D9D3C4 B9B2A0 024FA2 FFFFFF ED1C27 F1EDE4 024FA2 024FA2 FFFFFF FAF8F3 FAF8F3 CFE3FF 0B1F44 FFFFFF";
    private static final String P_DARK = "08122A 16264C 0E1B3B 0E1B3B F3EFE6 A5B1CB 24345C 3A4D7A 3B82DB FFFFFF FF4650 16264C 8FC0FF 3B82DB FFFFFF 08122A 0E1B3B 1F4A85 F3EFE6 0E1B3B";
    private static final String G_LIGHT = "FFFDF6 FFF1D9 C7FFFFFF FFFDF6 1B2A4A 5B6B8C F0E6D2 D8CDB4 2D9CDB FFFFFF E4503F DDF1FC 1673AB 2D9CDB FFFFFF 66FFFFFF 99FFFFFF CDEBFB 1B2A4A D9FFFFFF";
    private static final String G_DARK = "14192B 252E55 B8202748 202748 F1F3FA A7B0CC 313B63 4C5A8F 5CB6F5 0E1424 FF8479 233A5E BFE3FC 5CB6F5 0E1424 66202748 99202748 1D5C86 F1F3FA D9202748";

    private static final Map<String, Skin> CACHE = new HashMap<String, Skin>();

    static String id() {
        String v = App.get().prefs.getString("skin", "");
        for (String s : IDS) if (s.equals(v)) return v;
        return IDS[0];
    }

    static String theme() {
        String v = App.get().prefs.getString("theme", "");
        return v.equals("light") || v.equals("dark") ? v : "auto";
    }

    static void set(String key, String value) { App.get().prefs.edit().putString(key, value).apply(); }

    /** 页面记下创建时的值（BaseActivity 里还加上账号名），回到前台时发现变了就重建 */
    static String stamp() { return id() + "/" + theme(); }

    static synchronized Skin of(Context c) {
        String id = id();
        boolean dark = Ui.dark(c);
        String key = id + dark;
        Skin s = CACHE.get(key);
        if (s == null) {
            String colors = id.equals("paper") ? (dark ? P_DARK : P_LIGHT) : id.equals("glass") ? (dark ? G_DARK : G_LIGHT) : (dark ? M_DARK : M_LIGHT);
            CACHE.put(key, s = new Skin(id, dark, colors));
        }
        return s;
    }

    static int windowTheme(String id) {
        return id.equals("paper") ? R.style.App_Paper : id.equals("glass") ? R.style.App_Glass : R.style.App_Material;
    }

    static int dialogTheme(String id) {
        return id.equals("paper") ? R.style.App_Dialog_Paper : id.equals("glass") ? R.style.App_Dialog_Glass : R.style.App_Dialog_Material;
    }
}
