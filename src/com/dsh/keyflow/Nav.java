package com.dsh.keyflow;

import android.app.Activity;

/** 二级页面转场：可在设置里选渐隐 / 滑入。 */
public final class Nav {
    private Nav() {}

    private static int id(Activity a, String name) {
        return a.getResources().getIdentifier(name, "anim", a.getPackageName());
    }

    private static boolean slide(Activity a) {
        return "slide".equals(Cfg.sp(a).getString("anim", "fade"));
    }

    public static void enter(Activity a) {
        if (slide(a)) return;   // v6.3 样式：交给系统默认动画
        a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    public static void exit(Activity a) {
        if (slide(a)) return;   // v6.3 样式
        a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
