package com.keyflow;

import android.R;
import android.app.Activity;

/* loaded from: classes.dex */
public final class Nav {
    private Nav() {
    }

    private static int id(Activity activity, String str) {
        return activity.getResources().getIdentifier(str, "anim", activity.getPackageName());
    }

    private static boolean slide(Activity activity) {
        return Cfg.ANIM_SLIDE.equals(Cfg.pageAnim(activity));
    }

    public static void enter(Activity activity) {
        if (slide(activity)) {
            return;
        }
        activity.overridePendingTransition(or(activity, "cross_in", R.anim.fade_in), or(activity, "cross_hold", 0));
    }

    public static void exit(Activity activity) {
        if (slide(activity)) {
            return;
        }
        activity.overridePendingTransition(or(activity, "cross_hold", 0), or(activity, "cross_out", R.anim.fade_out));
    }

    private static int or(Activity activity, String str, int i) {
        int id = id(activity, str);
        return id != 0 ? id : i;
    }
}
