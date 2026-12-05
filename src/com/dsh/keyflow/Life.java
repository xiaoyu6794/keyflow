package com.dsh.keyflow;

import android.app.Activity;
import android.content.Context;
import android.provider.Settings;

/** 记一下 App 有没有在前台：切到后台时按设置自动开悬浮窗，回来再收起来。 */
public final class Life {
    private static int started = 0;
    private static boolean booted = false;

    private Life() {}

    public static synchronized void onStart(Activity a) {
        started++;
        if (started == 1 && booted) {
            // 回到前台：把自己自动开的悬浮窗收掉，手动开的不管
            if (Cfg.sp(a).getBoolean("overlay_auto", false)) {
                OverlayService.stop(a);
                Cfg.setBool(a, "overlay_on", false);
                Cfg.setBool(a, "overlay_auto", false);
            }
        }
        booted = true;
    }

    /** 按 Home / 最近任务离开时调用：这时还在前台，起前台服务不会被系统拒。 */
    public static synchronized void leaving(Context c) {
        if (!Cfg.autoBgOverlay(c)) return;
        if (Cfg.overlayOn(c) && OverlayService.I != null) return;
        if (!Settings.canDrawOverlays(c)) return;
        try {
            OverlayService.start(c);
            Cfg.setBool(c, "overlay_on", true);
            Cfg.setBool(c, "overlay_auto", true);
        } catch (Throwable t) {
            Diag.add("自动开启悬浮窗失败 " + t);
        }
    }

    public static synchronized void onStop(Context c) {
        if (started > 0) started--;
        if (started > 0) return;
        if (!Cfg.autoBgOverlay(c)) return;
        if (Cfg.overlayOn(c) && OverlayService.I != null) return;
        if (!Settings.canDrawOverlays(c)) return;
        try {
            OverlayService.start(c);
            Cfg.setBool(c, "overlay_on", true);
            Cfg.setBool(c, "overlay_auto", true);
        } catch (Throwable t) {
            Diag.add("切后台自动开悬浮窗失败 " + t);
        }
    }
}
