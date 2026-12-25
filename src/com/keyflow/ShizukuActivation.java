package com.keyflow;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import rikka.shizuku.Shizuku;

/** Shizuku 激活：借 shell 权限把键流的无障碍服务写进系统设置。 */
public final class ShizukuActivation {
    public static final String PACKAGE = "moe.shizuku.privileged.api";
    public static final int REQUEST_CODE = 45;

    public enum State { NOT_INSTALLED, NOT_RUNNING, VERSION_TOO_LOW, NO_PERMISSION, READY }

    private ShizukuActivation() {}

    public static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(PACKAGE, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static State state(Context c) {
        if (!installed(c)) return State.NOT_INSTALLED;
        boolean running;
        try {
            running = Shizuku.pingBinder();
        } catch (Throwable t) {
            running = false;
        }
        if (!running) return State.NOT_RUNNING;
        try {
            if (Shizuku.isPreV11() || Shizuku.getVersion() < 11) return State.VERSION_TOO_LOW;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                    ? State.READY : State.NO_PERMISSION;
        } catch (Throwable t) {
            return State.NO_PERMISSION;
        }
    }

    /** 用 Shizuku 的 shell 身份执行 settings，把 MapService 加入已启用的无障碍服务。 */
    public static String enableAccessibility(Context c) {
        State st = state(c);
        if (st != State.READY) {
            return st == State.NOT_INSTALLED ? "未安装 Shizuku"
                    : st == State.NOT_RUNNING ? "Shizuku 未运行"
                    : st == State.VERSION_TOO_LOW ? "Shizuku 版本过低" : "Shizuku 未授权";
        }
        String me = c.getPackageName() + "/" + MapService.class.getName();
        String q = "'" + me.replace("'", "'\\''") + "'";
        String script = "ME=" + q + "; "
                + "CUR=$(settings get secure enabled_accessibility_services 2>/dev/null); "
                + "case \"$CUR\" in *\"$ME\"*) ;; *) "
                + "if [ -z \"$CUR\" ] || [ \"$CUR\" = \"null\" ]; then CUR=\"$ME\"; "
                + "else CUR=\"$CUR:$ME\"; fi; "
                + "settings put secure enabled_accessibility_services \"$CUR\" || exit 3; "
                + "esac; "
                + "settings put secure accessibility_enabled 1 || exit 4; "
                + "echo OK";
        try {
            Process p = newProcess(new String[]{"sh", "-c", script});
            String out = read(p.getInputStream());
            String err = read(p.getErrorStream());
            int code = p.waitFor();
            if (code == 0) return null;
            String msg = (err == null ? "" : err.trim());
            if (msg.length() == 0) msg = out == null ? "" : out.trim();
            return "exit " + code + (msg.length() == 0 ? "" : " · " + msg);
        } catch (Throwable t) {
            String m = t.getMessage();
            return t.getClass().getSimpleName() + (m == null ? "" : ": " + m);
        }
    }

    /**
     * Shizuku API 13 的 newProcess 是私有静态方法，只能反射调用。
     * 兼容个别版本把它做成实例方法的实现。
     */
    private static Process newProcess(String[] cmd) throws Exception {
        if (!Shizuku.pingBinder()) throw new IllegalStateException("Shizuku 未运行");
        Method m = Shizuku.class.getDeclaredMethod(
                "newProcess", String[].class, String[].class, String.class);
        m.setAccessible(true);
        try {
            return (Process) m.invoke(null, cmd, null, null);
        } catch (IllegalArgumentException e) {
            Field inst = Shizuku.class.getDeclaredField("INSTANCE");
            inst.setAccessible(true);
            return (Process) m.invoke(inst.get(null), cmd, null, null);
        }
    }

    /** 用 Shizuku 的 shell 身份执行一条只读命令，超时则销毁子进程。 */
    public static String runShell(String script, long timeoutMs) throws Exception {
        Process p = newProcess(new String[]{"sh", "-c", script});
        boolean done = false;
        try {
            if (timeoutMs > 0) {
                done = p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (!done) return "";
            } else {
                p.waitFor();
                done = true;
            }
            return read(p.getInputStream());
        } finally {
            if (!done) {
                // 超时的进程必须收干净：立刻再复用它读流会抛 "process hasn't exited"
                try { p.destroy(); } catch (Throwable ignored) {}
                try { p.waitFor(200, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (Throwable ignored) {}
            } else {
                try { p.destroy(); } catch (Throwable ignored) {}
            }
        }
    }

    private static String read(InputStream in) {
        if (in == null) return "";
        try {
            byte[] buf = new byte[512];
            StringBuilder b = new StringBuilder();
            int n;
            while ((n = in.read(buf)) > 0) {
                b.append(new String(buf, 0, n, StandardCharsets.UTF_8));
            }
            return b.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            try { in.close(); } catch (Throwable ignored) {}
        }
    }

    public static boolean openShizuku(Context c) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(PACKAGE);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean openDownload(Context c) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
