package com.dsh.keyflow;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/** App 前后台 + 「打开配置过的应用就自动开悬浮窗」。 */
public final class Life {
    private static int started = 0;
    private static boolean booted = false;

    private Life() {}

    public static synchronized void onStart(Activity a) {
        started++;
        if (started == 1 && booted) {
            // 回到键流：把自己自动开的悬浮窗收掉，手动开的不管
            if (Cfg.sp(a).getBoolean("overlay_auto", false)) {
                OverlayService.stop(a);
                Cfg.setBool(a, "overlay_on", false);
                Cfg.setBool(a, "overlay_auto", false);
            }
        }
        booted = true;
    }

    public static synchronized void onStop(Context c) {
        if (started > 0) started--;
        MapService.refreshForegroundLater("app-stop", 300);
    }

    /** 「隐藏后台」：把键流的任务从最近任务/系统后台列表里排除。 */
    public static void applyHideRecents(Context c) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return;
            boolean hide = Cfg.sp(c).getBoolean("hide_recents", false);
            for (ActivityManager.AppTask t : am.getAppTasks()) {
                try { t.setExcludeFromRecents(hide); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    /** 配置过的应用来到前台：按设置自动把悬浮定位球开起来。 */
    public static synchronized void targetForeground(Context c, String pkg) {
        if (Cfg.overlayOn(c) && OverlayService.I != null) return;
        if (!autoAssist(c, pkg)) return;
        try {
            OverlayService.start(c);
        } catch (Throwable t) {
            // Android 12+ 后台起前台服务可能被拒，退一步试普通 startService
            Diag.add("自动开启失败(前台服务) " + t);
            try {
                c.startService(new Intent(c, OverlayService.class)
                        .setAction(OverlayService.ACTION_START));
            } catch (Throwable t2) {
                Diag.add("自动开启失败(普通服务) " + t2);
                return;
            }
        }
        Cfg.setBool(c, "overlay_on", true);
        Cfg.setBool(c, "overlay_auto", true);
        Diag.add("打开已配置的应用，自动开启悬浮窗");
    }

    /** 这个包名有没有配置（登记过或已放键位）。 */
    public static boolean configured(Context c, String pkg) {
        return Cfg.hasConfig(c, pkg);
    }

    /** 能不能自动开：开关打开、有悬浮窗权限、这个应用确实配置过。 */
    public static boolean autoAssist(Context c, String pkg) {
        if (!Cfg.autoFgOverlay(c)) return false;
        if (!Settings.canDrawOverlays(c)) return false;
        return configured(c, pkg);
    }
}
