package com.keyflow;

import android.R;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/* loaded from: classes.dex */
public final class Notif {
    public static final String GUIDE_CHANNEL = "guide";
    public static final String RUN_CHANNEL = "run";
    private static Toast shared;
    private static long lastToast = 0;
    private static long lastSvcLost = 0;
    private static String lastText = "";

    private Notif() {
    }

    public static NotificationManager nm(Context context) {
        return (NotificationManager) context.getSystemService("notification");
    }

    public static void ensureChannels(Context context) {
        NotificationManager nm = nm(context);
        if (nm == null) {
            return;
        }
        NotificationChannel notificationChannel = new NotificationChannel(RUN_CHANNEL, "悬浮窗", 2);
        notificationChannel.setShowBadge(false);
        notificationChannel.setDescription("悬浮定位球常驻通知");
        nm.createNotificationChannel(notificationChannel);
        NotificationChannel notificationChannel2 = new NotificationChannel(GUIDE_CHANNEL, "服务引导", 4);
        notificationChannel2.setDescription("无障碍服务未开启时的提醒");
        nm.createNotificationChannel(notificationChannel2);
    }

    public static Notification build(Context context, String str, String str2, String str3, PendingIntent pendingIntent) {
        Notification.Builder builder = new Notification.Builder(context, str);
        builder.setSmallIcon(R.drawable.ic_menu_mylocation).setContentTitle(str2).setContentText(str3).setShowWhen(false);
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent);
        }
        return builder.build();
    }

    public static void guideA11y(Context context) {
        ensureChannels(context);
        Intent intent = new Intent("android.settings.ACCESSIBILITY_SETTINGS");
        intent.addFlags(268435456);
        try {
            nm(context).notify(31, build(context, GUIDE_CHANNEL, "键流需要无障碍服务", "点这条通知去打开「键流」，之后在游戏里按住按键就能映射触摸。", PendingIntent.getActivity(context, 21, intent, 201326592)));
        } catch (Throwable th) {
            Diag.add("通知失败 " + th);
        }
    }

    public static void svcLost(Context context) {
        long currentTimeMillis = System.currentTimeMillis();
        if (currentTimeMillis - lastSvcLost < 60000) {
            return;
        }
        lastSvcLost = currentTimeMillis;
        ensureChannels(context);
        Intent intent = new Intent("android.settings.ACCESSIBILITY_SETTINGS");
        intent.addFlags(268435456);
        Notification build = build(context, GUIDE_CHANNEL, "键流的无障碍服务被关掉了", "键位映射已经失效，点这条通知去重新开启「键流」。", PendingIntent.getActivity(context, 22, intent, 201326592));
        build.flags |= 16;
        try {
            nm(context).notify(32, build);
        } catch (Throwable th) {
            Diag.add("通知失败 " + th);
        }
    }

    public static void toast(Context context, final String str) {
        final Context applicationContext = context.getApplicationContext();
        if (str == null || !str.equals(lastText) || System.currentTimeMillis() - lastToast >= 600) {
            lastToast = System.currentTimeMillis();
            lastText = str;
            new Handler(Looper.getMainLooper()).post(new Runnable() { // from class: com.keyflow.Notif.1
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        if (Notif.shared != null) {
                            Notif.shared.cancel();
                        }
                        Toast unused = Notif.shared = Toast.makeText(applicationContext, str, 0);
                        Notif.shared.show();
                    } catch (Throwable th) {
                    }
                }
            });
        }
    }

    public static Intent overlayPermissionIntent(Context context) {
        Intent intent = new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION", Uri.parse("package:" + context.getPackageName()));
        intent.addFlags(268435456);
        return intent;
    }
}
