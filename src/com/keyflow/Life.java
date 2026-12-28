package com.keyflow;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import java.util.Iterator;

/* loaded from: classes.dex */
public final class Life {
    private static int started = 0;
    private static boolean booted = false;

    private Life() {
    }

    public static synchronized void onStart(Activity activity) {
        synchronized (Life.class) {
            started++;
            if (started == 1 && booted && Cfg.sp(activity).getBoolean("overlay_auto", false)) {
                OverlayService.stop(activity);
                Cfg.setBool(activity, "overlay_on", false);
                Cfg.setBool(activity, "overlay_auto", false);
            }
            booted = true;
        }
    }

    public static synchronized void onStop(Context context) {
        synchronized (Life.class) {
            if (started > 0) {
                started--;
            }
            MapService.refreshForegroundLater("app-stop", 300L);
        }
    }

    public static void applyHideRecents(Context context) {
        try {
            ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
            if (activityManager == null) {
                return;
            }
            boolean z = Cfg.sp(context).getBoolean("hide_recents", false);
            Iterator<ActivityManager.AppTask> it = activityManager.getAppTasks().iterator();
            while (it.hasNext()) {
                try {
                    it.next().setExcludeFromRecents(z);
                } catch (Throwable th) {
                }
            }
        } catch (Throwable th2) {
        }
    }

    public static synchronized void targetForeground(Context context, String str) {
        synchronized (Life.class) {
            if (!Cfg.overlayOn(context) || OverlayService.I == null) {
                if (autoAssist(context, str)) {
                    try {
                        OverlayService.start(context);
                    } catch (Throwable th) {
                        Diag.add("自动开启失败(前台服务) " + th);
                        try {
                            context.startService(new Intent(context, (Class<?>) OverlayService.class).setAction(OverlayService.ACTION_START));
                        } catch (Throwable th2) {
                            Diag.add("自动开启失败(普通服务) " + th2);
                            return;
                        }
                    }
                    Cfg.setBool(context, "overlay_on", true);
                    Cfg.setBool(context, "overlay_auto", true);
                    Diag.add("打开已配置的应用，自动开启悬浮窗");
                }
            }
        }
    }

    public static boolean configured(Context context, String str) {
        return Cfg.hasConfig(context, str);
    }

    public static boolean autoAssist(Context context, String str) {
        if (Cfg.autoFgOverlay(context) && Settings.canDrawOverlays(context)) {
            return configured(context, str);
        }
        return false;
    }
}
