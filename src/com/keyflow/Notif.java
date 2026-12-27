package com.keyflow;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

public final class Notif {
    public static final String RUN_CHANNEL = "run";
    public static final String GUIDE_CHANNEL = "guide";
    private static long lastToast = 0;

    private Notif() {}

    public static NotificationManager nm(Context c) {
        return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager m = nm(c);
        if (m == null) return;
        NotificationChannel run = new NotificationChannel(RUN_CHANNEL, "悬浮窗", NotificationManager.IMPORTANCE_LOW);
        run.setShowBadge(false);
        run.setDescription("悬浮定位球常驻通知");
        m.createNotificationChannel(run);
        NotificationChannel guide = new NotificationChannel(GUIDE_CHANNEL, "服务引导", NotificationManager.IMPORTANCE_HIGH);
        guide.setDescription("无障碍服务未开启时的提醒");
        m.createNotificationChannel(guide);
    }

    public static Notification build(Context c, String channel, String title, String text, PendingIntent content) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(c, channel);
        else b = new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(title)
                .setContentText(text)
                .setShowWhen(false);
        if (content != null) b.setContentIntent(content);
        return b.build();
    }

    /** 无障碍无法程序化开启，用一条通知把用户带到设置页。 */
    public static void guideA11y(Context c) {
        ensureChannels(c);
        Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 21, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = build(c, GUIDE_CHANNEL, "键流需要无障碍服务",
                "点这条通知去打开「键流」，之后在游戏里按住按键就能映射触摸。", pi);
        try {
            nm(c).notify(31, n);
        } catch (Throwable t) {
            Diag.add("通知失败 " + t);
        }
    }

    /**
     * 无障碍被系统关掉：发一条系统通知（应用外提醒），点进去直开系统无障碍页。
     * 60 秒内只发一次 —— 服务被 ROM 反复重启/回收时别刷屏。
     */
    public static void svcLost(Context c) {
        long now = System.currentTimeMillis();
        if (now - lastSvcLost < 60000L) return;
        lastSvcLost = now;
        ensureChannels(c);
        Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 22, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = build(c, GUIDE_CHANNEL, "键流的无障碍服务被关掉了",
                "键位映射已经失效，点这条通知去重新开启「键流」。", pi);
        n.flags |= Notification.FLAG_AUTO_CANCEL;
        try {
            nm(c).notify(32, n);
        } catch (Throwable t) {
            Diag.add("通知失败 " + t);
        }
    }

    private static long lastSvcLost = 0;

    private static Toast shared;
    private static String lastText = "";

    /** 一条提示都没漏过：上一条还在屏幕上时再来提示，直接换成新的继续显示。 */
    public static void toast(Context c, final String s) {
        final Context app = c.getApplicationContext();
        if (s != null && s.equals(lastText) && System.currentTimeMillis() - lastToast < 600) return;
        lastToast = System.currentTimeMillis();
        lastText = s;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                try {
                    if (shared != null) shared.cancel();
                    shared = Toast.makeText(app, s, Toast.LENGTH_SHORT);
                    shared.show();
                } catch (Throwable ignored) {}
            }
        });
    }

    public static Intent overlayPermissionIntent(Context c) {
        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + c.getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }
}
