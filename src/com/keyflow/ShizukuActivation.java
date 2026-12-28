package com.keyflow;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

/* loaded from: classes.dex */
public final class ShizukuActivation {
    public static final String PACKAGE = "moe.shizuku.privileged.api";
    public static final int REQUEST_CODE = 45;

    public enum State {
        NOT_INSTALLED,
        NOT_RUNNING,
        VERSION_TOO_LOW,
        NO_PERMISSION,
        READY
    }

    private ShizukuActivation() {
    }

    public static boolean installed(Context context) {
        try {
            context.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    public static State state(Context context) {
        boolean z;
        if (!installed(context)) {
            return State.NOT_INSTALLED;
        }
        try {
            z = Shizuku.pingBinder();
        } catch (Throwable th) {
            z = false;
        }
        if (!z) {
            return State.NOT_RUNNING;
        }
        try {
            if (!Shizuku.isPreV11() && Shizuku.getVersion() >= 11) {
                return Shizuku.checkSelfPermission() == 0 ? State.READY : State.NO_PERMISSION;
            }
            return State.VERSION_TOO_LOW;
        } catch (Throwable th2) {
            return State.NO_PERMISSION;
        }
    }

    public static String enableAccessibility(Context context) {
        State state = state(context);
        if (state != State.READY) {
            return state == State.NOT_INSTALLED ? "未安装 Shizuku" : state == State.NOT_RUNNING ? "Shizuku 未运行" : state == State.VERSION_TOO_LOW ? "Shizuku 版本过低" : "Shizuku 未授权";
        }
        try {
            Process newProcess = newProcess(new String[]{"sh", "-c", "ME=" + ("'" + (context.getPackageName() + "/" + MapService.class.getName()).replace("'", "'\\''") + "'") + "; CUR=$(settings get secure enabled_accessibility_services 2>/dev/null); case \"$CUR\" in *\"$ME\"*) ;; *) if [ -z \"$CUR\" ] || [ \"$CUR\" = \"null\" ]; then CUR=\"$ME\"; else CUR=\"$CUR:$ME\"; fi; settings put secure enabled_accessibility_services \"$CUR\" || exit 3; esac; settings put secure accessibility_enabled 1 || exit 4; echo OK"});
            String read = read(newProcess.getInputStream());
            String read2 = read(newProcess.getErrorStream());
            int waitFor = newProcess.waitFor();
            if (waitFor == 0) {
                return null;
            }
            String trim = read2 == null ? "" : read2.trim();
            if (trim.length() == 0) {
                trim = read == null ? "" : read.trim();
            }
            return "exit " + waitFor + (trim.length() == 0 ? "" : " · " + trim);
        } catch (Throwable th) {
            String message = th.getMessage();
            return th.getClass().getSimpleName() + (message != null ? ": " + message : "");
        }
    }

    private static Process newProcess(String[] strArr) throws Exception {
        if (!Shizuku.pingBinder()) {
            throw new IllegalStateException("Shizuku 未运行");
        }
        Method declaredMethod = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
        declaredMethod.setAccessible(true);
        try {
            return (Process) declaredMethod.invoke(null, strArr, null, null);
        } catch (IllegalArgumentException e) {
            Field declaredField = Shizuku.class.getDeclaredField("INSTANCE");
            declaredField.setAccessible(true);
            return (Process) declaredMethod.invoke(declaredField.get(null), strArr, null, null);
        }
    }

    public static String runShell(String str, long j) throws Exception {
        Process newProcess = newProcess(new String[]{"sh", "-c", str});
        boolean z = false;
        try {
            if (j > 0) {
                z = newProcess.waitFor(j, TimeUnit.MILLISECONDS);
                if (!z) {
                    if (!z) {
                        try {
                            newProcess.destroy();
                        } catch (Throwable th) {
                        }
                        try {
                            newProcess.waitFor(200L, TimeUnit.MILLISECONDS);
                        } catch (Throwable th2) {
                        }
                    } else {
                        try {
                            newProcess.destroy();
                        } catch (Throwable th3) {
                        }
                    }
                    return "";
                }
            } else {
                newProcess.waitFor();
                z = true;
            }
            String read = read(newProcess.getInputStream());
            if (!z) {
                try {
                    newProcess.destroy();
                } catch (Throwable th4) {
                }
                try {
                    newProcess.waitFor(200L, TimeUnit.MILLISECONDS);
                } catch (Throwable th5) {
                }
            } else {
                try {
                    newProcess.destroy();
                } catch (Throwable th6) {
                }
            }
            return read;
        } catch (Throwable th7) {
            if (!z) {
                try {
                    newProcess.destroy();
                } catch (Throwable th8) {
                }
                try {
                    newProcess.waitFor(200L, TimeUnit.MILLISECONDS);
                } catch (Throwable th9) {
                }
            } else {
                try {
                    newProcess.destroy();
                } catch (Throwable th10) {
                }
            }
            throw th7;
        }
    }

    private static String read(InputStream inputStream) {
        if (inputStream == null) {
            return "";
        }
        try {
            byte[] bArr = new byte[512];
            StringBuilder sb = new StringBuilder();
            while (true) {
                int read = inputStream.read(bArr);
                if (read <= 0) {
                    break;
                }
                sb.append(new String(bArr, 0, read, StandardCharsets.UTF_8));
            }
            String sb2 = sb.toString();
            try {
                inputStream.close();
            } catch (Throwable th) {
            }
            return sb2;
        } catch (Throwable th2) {
            try {
                inputStream.close();
            } catch (Throwable th3) {
            }
            return "";
        }
    }

    public static boolean openShizuku(Context context) {
        try {
            Intent launchIntentForPackage = context.getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (launchIntentForPackage == null) {
                return false;
            }
            launchIntentForPackage.addFlags(268435456);
            context.startActivity(launchIntentForPackage);
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    public static boolean openDownload(Context context) {
        try {
            Intent intent = new Intent("android.intent.action.VIEW", Uri.parse("https://shizuku.rikka.app/download/"));
            intent.addFlags(268435456);
            context.startActivity(intent);
            return true;
        } catch (Throwable th) {
            return false;
        }
    }
}
