package com.dsh.keyflow;

import android.app.AppOpsManager;
import android.content.Context;
import android.os.Process;

/** 前台识别的可选兜底权限：系统「使用情况访问」。 */
public final class FgAccess {
    private FgAccess() {}

    public static boolean usageAccess(Context c) {
        try {
            AppOpsManager am = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            if (am == null) return false;
            int mode = am.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }
}
