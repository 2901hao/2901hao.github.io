package com.ssy2901.hao;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

/** 系统通知。通知渠道是 Android 8 的接口，编译环境只到 API 23，所以用反射调用 */
public final class Notifier {
    private Notifier() { }

    private static final String MESSAGES = "msg", SOCIAL = "social", KEEP = "keep";

    private static NotificationManager manager(Context c) {
        return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    public static void createChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        // 重要程度：4 = 横幅和声音，3 = 声音，1 = 静默且不占状态栏
        channel(c, MESSAGES, "新消息", 4);
        channel(c, SOCIAL, "互动通知", 3);
        channel(c, KEEP, "后台接收消息", 1);
    }

    private static void channel(Context c, String id, String name, int importance) {
        try {
            Class<?> k = Class.forName("android.app.NotificationChannel");
            Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, importance);
            NotificationManager.class.getMethod("createNotificationChannel", k).invoke(manager(c), ch);
        } catch (Exception e) {
            android.util.Log.w("2901", "channel " + id, e);
        }
    }

    private static Notification.Builder builder(Context c, String channel) {
        Notification.Builder b = new Notification.Builder(c).setSmallIcon(R.drawable.ic_stat).setColor(0xFF024FA2)
                .setLargeIcon(android.graphics.BitmapFactory.decodeResource(c.getResources(), R.mipmap.ic_launcher));
        if (Build.VERSION.SDK_INT >= 26) {
            try { Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, channel); }
            catch (Exception e) { android.util.Log.w("2901", "setChannelId", e); }
        }
        return b;
    }

    /** 点通知后打开目标页面，按返回回到主页 */
    private static PendingIntent open(Context c, String key, Intent target) {
        Intent home = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (target == null) return PendingIntent.getActivity(c, key.hashCode(), home, flags);
        target.setData(Uri.parse("ssy2901://open/" + Uri.encode(key)));   // 让不同聊天的跳转互不覆盖
        return PendingIntent.getActivities(c, key.hashCode(), new Intent[]{home, target}, flags);
    }

    static void show(Context c, Inbox.Alert a) {
        boolean bulletin = a.key.equals("bulletin");
        boolean social = a.key.equals("social") || bulletin;
        Intent target;
        if (bulletin) target = new Intent(c, MainActivity.class);
        else if (social) target = new Intent(c, NotificationsActivity.class);
        else if (a.key.startsWith("g:")) target = new Intent(c, ChatActivity.class).putExtra("group", Long.parseLong(a.key.substring(2)));
        else target = new Intent(c, ChatActivity.class).putExtra("user", a.key.substring(2));
        Notification.Builder b = builder(c, social ? SOCIAL : MESSAGES)
                .setContentTitle(a.title)
                .setContentText(a.text)
                .setStyle(new Notification.BigTextStyle().bigText(a.text))
                .setAutoCancel(true)
                .setShowWhen(true)
                .setCategory(social ? Notification.CATEGORY_SOCIAL : Notification.CATEGORY_MESSAGE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPriority(social ? Notification.PRIORITY_DEFAULT : Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL)
                .setContentIntent(open(c, a.key, target));
        manager(c).notify(a.key, 1, b.build());
    }

    /** 后台服务必须挂着的常驻通知 */
    static Notification foreground(Context c) {
        return builder(c, KEEP)
                .setContentTitle("2901班")
                .setContentText("正在接收新消息")
                .setOngoing(true)
                .setShowWhen(false)
                .setPriority(Notification.PRIORITY_MIN)
                .setContentIntent(open(c, "keep", null))
                .build();
    }

    public static void cancel(Context c, String key) { manager(c).cancel(key, 1); }
    public static void cancelSocial(Context c) { cancel(c, "social"); }
    public static void cancelAll(Context c) { manager(c).cancelAll(); }
}
