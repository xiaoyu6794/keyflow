package com.keyflow;

import android.app.Activity;

/** 二级页面转场：可在设置里选叠化（交叉溶解）/ 滑入。 */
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
        // 叠化：进来的页面在上面渐显，被盖住的页面原地不动 —— 不像 fade_in/out 那样两边
        // 同时变淡、中间露出一帧底色。
        a.overridePendingTransition(or(a, "cross_in", android.R.anim.fade_in),
                or(a, "cross_hold", 0));
    }

    public static void exit(Activity a) {
        if (slide(a)) return;   // v6.3 样式
        a.overridePendingTransition(or(a, "cross_hold", 0),
                or(a, "cross_out", android.R.anim.fade_out));
    }

    /** 工程没有 R（aapt2 只链接），按资源名取 id；取不到就退回系统动画。 */
    private static int or(Activity a, String name, int fallback) {
        int id = id(a, name);
        return id != 0 ? id : fallback;
    }
}
