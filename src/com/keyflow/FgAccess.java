package com.keyflow;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Process;

/* loaded from: classes.dex */
public final class FgAccess {
    private FgAccess() {
    }

    public static boolean usageAccess(Context context) {
        try {
            AppOpsManager appOpsManager = (AppOpsManager) context.getSystemService("appops");
            if (appOpsManager == null) {
                return false;
            }
            return appOpsManager.checkOpNoThrow("android:get_usage_stats", Process.myUid(), context.getPackageName()) == 0;
        } catch (Throwable th) {
            return false;
        }
    }

    public static Intent usageSettingsIntent(Context context) {
        Intent intent = new Intent("android.settings.USAGE_ACCESS_SETTINGS");
        try {
            intent.setData(Uri.parse("package:" + context.getPackageName()));
        } catch (Throwable th) {
        }
        return intent;
    }
}
