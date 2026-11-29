package com.ssy2901.hao;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.List;

/**
 * 后台接收新消息。国内手机大多没有 Google 推送，所以用前台服务定时向后端查询：
 * 亮屏时按设定的频率，锁屏时放慢；系统休眠或杀掉进程后靠闹钟和开机广播拉起来。
 */
public class NotifyService extends Service {
    static final String POLL = "com.ssy2901.hao.POLL";

    private boolean polling, stopped;
    private long lastPoll;
    private int round;
    private PowerManager power;

    private final Runnable next = new Runnable() {
        @Override public void run() { poll(); }
    };
    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { poll(); }
    };

    private static boolean wanted(App app) {
        return app.loggedIn() && (app.prefs.getBoolean("notify_msg", true) || app.prefs.getBoolean("notify_social", true));
    }

    /** 按当前设置启动或停掉后台服务（登录、打开 App、开机、改设置时调用） */
    public static void sync(Context c) {
        App app = App.get();
        Intent i = new Intent(c, NotifyService.class);
        if (!wanted(app)) {
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(alarm(c));
            c.stopService(i);
            return;
        }
        schedule(c, app);
        try {
            if (Build.VERSION.SDK_INT >= 26) Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            else c.startService(i);
        } catch (Exception e) {
            // Android 12 起后台状态下可能不允许启动，下次打开 App 时再启动
            android.util.Log.w("2901", "start service", e);
        }
    }

    private static PendingIntent alarm(Context c) {
        return PendingIntent.getBroadcast(c, 1, new Intent(c, BootReceiver.class).setAction(POLL),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 备用闹钟：服务被系统停掉后把它叫起来 */
    private static void schedule(Context c, App app) {
        long delay = Math.max(5 * 60000L, app.prefs.getInt("interval", 60) * 2000L);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE))
                .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delay, alarm(c));
    }

    @Override public void onCreate() {
        super.onCreate();
        power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_USER_PRESENT));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        try { startForeground(100, Notifier.foreground(this)); }
        catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        if (!wanted(App.get())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (lastPoll == 0 || SystemClock.elapsedRealtime() - lastPoll > 10000) poll();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        stopped = true;
        App.get().main.removeCallbacks(next);
        unregisterReceiver(screenOn);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void poll() {
        final App app = App.get();
        app.main.removeCallbacks(next);
        if (polling || stopped) return;
        if (!wanted(app)) { stopSelf(); return; }
        polling = true;
        lastPoll = SystemClock.elapsedRealtime();
        final PowerManager.WakeLock lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "2901:poll");
        lock.acquire(30000);
        final int n = round++;
        app.pool.execute(new Runnable() {
            @Override public void run() {
                try { check(app, n); }
                catch (Exception e) { android.util.Log.w("2901", "poll", e); }
                finally {
                    if (lock.isHeld()) lock.release();
                    app.main.post(new Runnable() {
                        @Override public void run() {
                            polling = false;
                            if (stopped) return;
                            int s = app.prefs.getInt("interval", 60);
                            if (!power.isInteractive()) s = Math.max(s * 3, 180);
                            app.main.removeCallbacks(next);
                            app.main.postDelayed(next, s * 1000L);
                            schedule(NotifyService.this, app);
                        }
                    });
                }
            }
        });
    }

    /** 查一次新消息（后台线程） */
    private void check(App app, int n) {
        String token = app.token();
        SharedPreferences p = app.prefs;
        boolean messages = p.getBoolean("notify_msg", true), social = p.getBoolean("notify_social", true), preview = p.getBoolean("notify_preview", true);
        // 后端没部署 sync 时每 10 轮才重试一次，省请求
        if (!Boolean.FALSE.equals(app.social) || n % 10 == 0) {
            Net.Res r = app.call("/api/social/sync", App.json("since", p.getLong("since", 0)));
            if (r.ok()) {
                if (!token.equals(app.token())) return;
                Inbox.Seen seen = new Inbox.Seen(p.getString("seen", ""));
                List<Inbox.Alert> alerts = Inbox.fromSync(r.body, seen, app.openChat, messages, social, preview);
                p.edit().putLong("since", r.body.optLong("now")).putString("seen", seen.save()).apply();
                for (Inbox.Alert a : alerts) Notifier.show(this, a);
                return;
            }
            if (!"nosocial".equals(r.code())) return;
        }
        if (!messages) return;
        Net.Res r = app.call("/api/forum/dm_list", null);
        if (!r.ok() || !token.equals(app.token())) return;
        long since = p.getLong("since_dm", 0);
        List<Inbox.Alert> alerts = Inbox.fromDmList(r.body, since, app.openChat, true, preview);
        p.edit().putLong("since_dm", Inbox.newest(r.body, since)).apply();
        for (Inbox.Alert a : alerts) Notifier.show(this, a);
    }
}
