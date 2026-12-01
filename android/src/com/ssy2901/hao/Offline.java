package com.ssy2901.hao;

/** 内置网页的网址处理（纯 Java，可以在电脑上单独测试） */
final class Offline {
    private Offline() { }

    /** 内置网页用的虚拟域名（安卓保留给应用自带内容的域名，不会真的联网） */
    static final String HOST = "appassets.androidplatform.net";
    static final String ROOT = "https://" + HOST + "/";
    private static final String SITE_HOST = "2901hao.github.io";

    /** 网页里打开一个链接时怎么处理 */
    enum Kind { PAGE, NATIVE, BROWSER }

    static Kind kind(String url) {
        String path = local(url);
        if (path == null) return Kind.BROWSER;
        // “打开 App”就是回到应用本身；安装包只有网上有
        if (path.equals("app") || path.startsWith("app/") && !path.startsWith("app/icons/")) return Kind.NATIVE;
        if (path.startsWith("download/") || path.startsWith("music/") || path.startsWith("view/")) return Kind.BROWSER;
        return Kind.PAGE;
    }

    /** 本站网址（虚拟域名或网站域名）对应的站内路径（不带开头的 /、问号和井号部分）；别的网站返回 null */
    static String local(String url) {
        if (url == null || !url.startsWith("https://")) return null;
        int slash = url.indexOf('/', 8);
        int end = slash < 0 ? url.length() : slash;
        String host = url.substring(8, end);
        if (!host.equalsIgnoreCase(HOST) && !host.equalsIgnoreCase(SITE_HOST)) return null;
        String path = slash < 0 ? "" : url.substring(slash + 1);
        int cut = path.length();
        for (char c : new char[]{'?', '#'}) {
            int i = path.indexOf(c);
            if (i >= 0 && i < cut) cut = i;
        }
        return path.substring(0, cut);
    }

    /** 把网站域名换成内置的虚拟域名；目录补上结尾的 / */
    static String rewrite(String url) {
        String path = local(url);
        if (path == null) return url;
        int slash = url.indexOf('/', 8);
        String rest = slash < 0 ? "" : url.substring(slash + 1 + path.length());
        if (path.length() > 0 && !path.endsWith("/") && path.substring(path.lastIndexOf('/') + 1).indexOf('.') < 0) path += "/";
        return ROOT + path + rest;
    }

    /** 站内路径 → assets 里的文件；路径不合法返回 null */
    static String asset(String path) {
        if (path == null) return null;
        while (path.startsWith("/")) path = path.substring(1);
        if (path.length() == 0 || path.endsWith("/")) path += "index.html";
        for (String part : path.split("/", -1)) if (part.length() == 0 || part.equals(".") || part.equals("..") || part.indexOf('\\') >= 0) return null;
        return path.startsWith("_fonts/") ? "fonts/" + path.substring(7) : "web/" + path;
    }

    static String mime(String path) {
        String ext = path.substring(path.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
        String[][] types = {{"html", "text/html"}, {"js", "text/javascript"}, {"css", "text/css"}, {"json", "application/json"}, {"png", "image/png"},
                {"jpg", "image/jpeg"}, {"webp", "image/webp"}, {"gif", "image/gif"}, {"svg", "image/svg+xml"}, {"ico", "image/x-icon"},
                {"woff2", "font/woff2"}, {"ttf", "font/ttf"}, {"otf", "font/otf"}, {"txt", "text/plain"}, {"webmanifest", "application/manifest+json"}};
        for (String[] t : types) if (t[0].equals(ext)) return t[1];
        return "application/octet-stream";
    }

    /** 把衔接脚本插到页面最前面（<head> 后面） */
    static String inject(String html, String script) {
        String tag = "<script>" + script + "</script>";
        String lower = html.toLowerCase(java.util.Locale.ROOT);
        int i = lower.indexOf("<head>");
        if (i >= 0) return html.substring(0, i + 6) + tag + html.substring(i + 6);
        i = lower.indexOf("<head ");
        if (i >= 0) {
            int close = html.indexOf('>', i);
            if (close >= 0) return html.substring(0, close + 1) + tag + html.substring(close + 1);
        }
        return tag + html;
    }
}
