package com.dsh.keyflow;

import android.app.Activity;

/** 二级页面转场：从右侧滑入 / 滑出。 */
public final class Nav {
    private Nav() {}

    private static int id(Activity a, String name) {
        return a.getResources().getIdentifier(name, "anim", a.getPackageName());
    }

    public static void enter(Activity a) {
        int in = id(a, "slide_in_right");
        int out = id(a, "slide_out_left");
        if (in != 0 && out != 0) a.overridePendingTransition(in, out);
    }

    public static void exit(Activity a) {
        int in = id(a, "slide_in_left");
        int out = id(a, "slide_out_right");
        if (in != 0 && out != 0) a.overridePendingTransition(in, out);
    }
}
