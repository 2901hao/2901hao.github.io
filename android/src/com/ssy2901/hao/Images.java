package com.ssy2901.hao;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.OutputStream;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Base64;
import android.util.LruCache;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;

/** 图片：头像和网盘图片的加载缓存、选图后压缩上传 */
public final class Images {
    private Images() { }

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 1024 / 8)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
    };

    public static void clear() { CACHE.evictAll(); }

    private static void clip(ImageView v, final int radius) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) { o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius); }
        });
        v.setClipToOutline(true);
    }

    public static void avatar(ImageView v, final String name, final String version, int radius) {
        clip(v, radius);
        load(v, "av:" + name + ":" + version, new Source() {
            @Override public byte[] bytes() {
                try {
                    return Net.fetch(App.get().net.servers().get() + "/api/avatar/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20") + "?v=" + URLEncoder.encode(version, "UTF-8"));
                } catch (Exception e) { return null; }
            }
        }, 256);
    }

    /** 动态 / 聊天里的图片（需要登录才能下载） */
    public static void drive(final ImageView v, final String id) {
        clip(v, Ui.dp(v.getContext(), 8));
        v.setBackgroundColor(Ui.line(v.getContext()));
        v.setContentDescription("图片");
        load(v, "d:" + id, new Source() {
            @Override public byte[] bytes() { return App.get().net.download(id, App.get().token()); }
        }, 1280);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { zoom(v.getContext(), id, CACHE.get("d:" + id)); }
        });
    }

    /** 全屏看图，右下角「保存」把原图存进相册 */
    private static void zoom(final Context c, final String id, Bitmap b) {
        if (b == null) return;
        final Dialog d = new Dialog(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout box = new FrameLayout(c);
        box.setBackgroundColor(Color.BLACK);
        ImageView full = new ImageView(c);
        full.setImageBitmap(b);
        full.setContentDescription("图片，点一下关闭");
        full.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        box.addView(full, new FrameLayout.LayoutParams(-1, -1));
        TextView save = Ui.button(c, "保存图片", true, null);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(c, id); }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, Ui.dp(c, 18), Ui.dp(c, 28));
        box.addView(save, lp);
        d.setContentView(box);
        d.show();
    }

    private static String ext(byte[] d) {
        if (d.length > 3 && (d[0] & 0xFF) == 0x89 && d[1] == 'P') return "png";
        if (d.length > 3 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F') return "gif";
        if (d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[8] == 'W' && d[9] == 'E') return "webp";
        return "jpg";
    }

    /** 下载原图并存到「图片/2901」。Android 10+ 走媒体库不需要权限，更低版本需要存储权限 */
    private static void save(final Context c, final String id) {
        if (Build.VERSION.SDK_INT < 29 && c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            if (c instanceof Activity) ((Activity) c).requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
            Ui.toast("请先允许存储权限，然后再点一次保存");
            return;
        }
        Ui.toast("正在保存…");
        App.get().images.execute(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    byte[] data = App.get().net.download(id, App.get().token());
                    if (data == null || data.length == 0) throw new Exception("下载失败");
                    String name = "2901_" + System.currentTimeMillis() + "." + ext(data);
                    String mime = "image/" + (ext(data).equals("jpg") ? "jpeg" : ext(data));
                    OutputStream out;
                    Uri item = null;
                    ContentResolver cr = c.getContentResolver();
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues v = new ContentValues();
                        v.put("_display_name", name);
                        v.put("mime_type", mime);
                        v.put("relative_path", "Pictures/2901");
                        v.put("is_pending", 1);
                        item = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                        if (item == null) throw new Exception("无法写入相册");
                        out = cr.openOutputStream(item);
                    } else {
                        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "2901");
                        dir.mkdirs();
                        File f = new File(dir, name);
                        out = new FileOutputStream(f);
                        MediaScannerConnection.scanFile(c, new String[]{f.getPath()}, new String[]{mime}, null);
                    }
                    out.write(data);
                    out.close();
                    if (item != null) {
                        ContentValues v = new ContentValues();
                        v.put("is_pending", 0);
                        cr.update(item, v, null, null);
                    }
                    msg = "已保存到 图片/2901";
                } catch (Exception e) {
                    msg = "保存失败：" + e.getMessage();
                }
                final String m = msg;
                App.get().main.post(new Runnable() {
                    @Override public void run() { Ui.toast(m); }
                });
            }
        });
    }

    private interface Source { byte[] bytes(); }

    private static void load(final ImageView v, final String key, final Source src, final int maxSide) {
        v.setTag(key);
        Bitmap hit = CACHE.get(key);
        if (hit != null) { v.setImageBitmap(hit); return; }
        App.get().images.execute(new Runnable() {
            @Override public void run() {
                byte[] data = src.bytes();
                if (data == null) return;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                o.inSampleSize = 1;
                while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > maxSide * 3 / 2) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                final Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (b == null) return;
                CACHE.put(key, b);
                App.get().main.post(new Runnable() {
                    @Override public void run() { if (key.equals(v.getTag())) v.setImageBitmap(b); }
                });
            }
        });
    }

    /** 读取选中的图片并缩小到最长边 maxSide（处理相机照片的旋转方向） */
    private static Bitmap decode(Context c, Uri uri, int maxSide) throws Exception {
        File tmp = File.createTempFile("pick", ".img", c.getCacheDir());
        try {
            InputStream in = c.getContentResolver().openInputStream(uri);
            FileOutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 40 * 1024 * 1024) throw new Exception("图片太大");
                out.write(buf, 0, n);
            }
            out.close();
            in.close();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(tmp.getPath(), o);
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= maxSide) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            Bitmap b = BitmapFactory.decodeFile(tmp.getPath(), o);
            if (b == null) throw new Exception("读不出这张图片");
            int turn = 0;
            try {
                int r = new ExifInterface(tmp.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                turn = r == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : r == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : r == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
            } catch (Exception ignored) { }
            float k = Math.min(1f, maxSide / (float) Math.max(b.getWidth(), b.getHeight()));
            Matrix m = new Matrix();
            m.postScale(k, k);
            m.postRotate(turn);
            b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            // 透明背景铺白（JPEG 没有透明）
            Bitmap white = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(white);
            cv.drawColor(Color.WHITE);
            cv.drawBitmap(b, 0, 0, null);
            return white;
        } finally {
            tmp.delete();
        }
    }

    private static byte[] jpeg(Bitmap b, int maxBytes) {
        int q = 86;
        for (;;) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, q, out);
            if (out.size() <= maxBytes || q <= 40) return out.toByteArray();
            q -= 15;
        }
    }

    /** 上传一张图片，返回网盘 id（后台线程里调用） */
    public static String upload(Context c, Uri uri) throws Exception {
        byte[] data = jpeg(decode(c, uri, 1600), 2 * 1024 * 1024);
        JSONObject meta = App.json("token", App.get().token(), "size", data.length, "mime", "image/jpeg", "kind", "img");
        Net.Res r = App.get().net.upload(meta, Base64.encode(data, Base64.NO_WRAP));
        if (!r.ok()) throw new Exception(App.error(r));
        return r.body.getString("id");
    }

    /** 头像：居中裁成 256×256，返回 data URL */
    public static String avatarData(Context c, Uri uri) throws Exception {
        Bitmap b = decode(c, uri, 1024);
        int side = Math.min(b.getWidth(), b.getHeight());
        Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
        Bitmap small = Bitmap.createScaledBitmap(sq, Math.min(256, side), Math.min(256, side), true);
        return "data:image/jpeg;base64," + Base64.encodeToString(jpeg(small, 70000), Base64.NO_WRAP);
    }
}
