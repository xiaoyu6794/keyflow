package com.dsh.keyflow;

import android.app.Activity;

/** 二级页面转场：淡入淡出。 */
public final class Nav {
    private Nav() {}

    public static void enter(Activity a) {
        a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    public static void exit(Activity a) {
        a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
