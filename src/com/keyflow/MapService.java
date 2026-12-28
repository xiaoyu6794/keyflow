package com.keyflow;

import android.accessibilityservice.AccessibilityService;
import android.app.ActivityManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserManager;
import android.util.DisplayMetrics;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import com.keyflow.Hotkeys;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/* loaded from: classes.dex */
public class MapService extends AccessibilityService {
    private static final long FG_DEBOUNCE_MS = 150;
    private static final int FG_KNOWN_WINDOWS_MAX = 64;
    private static final long FG_UNKNOWN_AFTER_MS = 1500;
    private static final long FG_UNKNOWN_LOG_MS = 8000;
    private static final String FG_UNKNOWN_MAP = "\u0000unknown";
    private static final long FG_USAGE_HOME_MAX_AGE_MS = 3000;
    private static final long FG_USAGE_LOOKBACK_MS = 300000;
    private static final long FG_USAGE_MAX_AGE_MS = 60000;
    public static volatile MapService I = null;
    private static final int JOY_TOUCH_ID = -3;
    private static final int MOUSE_ID = -2;
    private static final int MOUSE_IDLE_MS = 250;
    private static final int VIEW_ID = -4;
    private static final int VIEW_TICK_MS = 20;
    public static volatile KeyCapture capture;
    public static volatile KeyCapture liveCapture;
    private Handler fgHandler;
    private HandlerThread fgThread;
    private volatile UserManager fgUserManager;
    private Runnable hkHoldRun;
    private TouchInjector inj;
    private int mouseX;
    private int mouseY;
    private Object shFgAm;
    private Method shFgGetTasks;
    private static final int JOY_ID = -1;
    public static volatile int lastKeyDeviceId = JOY_ID;
    public static volatile String lastKeyDeviceName = "";
    public static volatile boolean lastKeyDeviceIsMouse = false;
    public static volatile boolean mouseLeftDown = false;
    public static volatile int lastMouseCode = 0;
    public static volatile long lastMouseAt = 0;
    public static volatile int mousePressCount = 0;
    private static final String[] DIR_NAME = {"", "上", "下", "左", "右"};
    private static final long FG_SHIZUKU_CACHE_MS = 500;
    private static final long FG_STALE_MS = 5000;
    private static final long[] FG_RETRY_DELAYS = {FG_SHIZUKU_CACHE_MS, 1000, 2000, 4000, FG_STALE_MS};
    private static final Pattern SHIZUKU_PKG_ACT = Pattern.compile("\\b([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+)/");
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Integer, MapItem> down = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, MapItem> comboHeld = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, Integer> comboTrigger = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, Integer> seqStep = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, Long> seqAt = new LinkedHashMap<>();
    private boolean mouseHeld = false;
    private int joyCx = Integer.MIN_VALUE;
    private int joyCy = Integer.MIN_VALUE;
    private final Runnable modeReapply = new Runnable() { // from class: com.keyflow.MapService.1
        @Override // java.lang.Runnable
        public void run() {
            if (MapService.this.anyDirKeyDown()) {
                MapService.this.applyDirs();
            }
        }
    };
    private int joyMode = JOY_ID;
    private boolean zeroPending = false;
    private String lastDirSig = "";
    private final boolean[] dirPhys = new boolean[5];
    private final int[] pressedKeys = new int[5];
    private int dirGen = 0;
    private long joyStuckAt = 0;
    private final Runnable zeroRelease = new Runnable() { // from class: com.keyflow.MapService.2
        @Override // java.lang.Runnable
        public void run() {
            if (MapService.this.inj == null || !MapService.this.joyDown) {
                MapService.this.zeroPending = false;
                return;
            }
            MapItem[] mapItemArr = MapService.this.dirItems;
            int i = (mapItemArr[4] != null ? 1 : 0) - (mapItemArr[3] != null ? 1 : 0);
            int i2 = (mapItemArr[2] != null ? 1 : 0) - (mapItemArr[1] != null ? 1 : 0);
            if ((Cfg.antiOn(MapService.this) && MapService.this.activeSrc == 1) || (i == 0 && i2 == 0)) {
                MapService.this.zeroPending = false;
                MapService.this.joyDown = false;
                int[] wheelCenter = MapService.this.wheelCenter();
                int i3 = wheelCenter != null ? wheelCenter[0] : MapService.this.joyCx;
                int i4 = wheelCenter != null ? wheelCenter[1] : MapService.this.joyCy;
                if (i3 != Integer.MIN_VALUE) {
                    MapService.this.inj.releaseAt(MapService.JOY_ID, i3, i4, 30);
                } else {
                    MapService.this.inj.release(MapService.JOY_ID);
                }
                MapService.this.inj.clearPivot();
                MapService.this.lastJoyX = Integer.MIN_VALUE;
                return;
            }
            MapService.this.zeroPending = false;
        }
    };
    public volatile boolean joyTouching = false;
    private final MapItem[] dirItems = new MapItem[5];
    private final MapItem[] vDirItems = new MapItem[5];
    private final LinkedHashMap<Integer, Integer> dirSrcOf = new LinkedHashMap<>();
    private int activeSrc = 0;
    private boolean joyDown = false;
    private int lastJoyX = Integer.MIN_VALUE;
    private int lastJoyY = Integer.MIN_VALUE;
    private String curFg = "";
    private final LinkedHashMap<Integer, Runnable> repeaters = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, Long> keyDown = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, Runnable> trigs = new LinkedHashMap<>();
    private boolean injShizuku = false;
    private volatile List<MapItem> items = new ArrayList();
    private long lastKeyAt = 0;
    private volatile String lastPkg = "";
    private long lastToastAt = 0;
    private boolean registered = false;
    private final BroadcastReceiver powerReceiver = new BroadcastReceiver() { // from class: com.keyflow.MapService.3
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            String action = intent == null ? null : intent.getAction();
            if ("android.intent.action.SCREEN_OFF".equals(action)) {
                Diag.add("屏幕关闭，松开全部");
                MapService.this.resetFgRetry();
                MapService.this.applyForegroundUnknown("screen-off", 0L);
                MapService.this.releaseAll();
                return;
            }
            if ("android.intent.action.SCREEN_ON".equals(action) || "android.intent.action.USER_PRESENT".equals(action)) {
                MapService.this.startForegroundTracking();
            }
        }
    };
    private int lastGhostId = Integer.MIN_VALUE;
    private long lastGhostAt = 0;
    private long lastGhostLogAt = 0;
    private final Runnable sweeper = new Runnable() { // from class: com.keyflow.MapService.4
        @Override // java.lang.Runnable
        public void run() {
            MapService.this.checkJoyStuck();
            if (Cfg.timeoutOn(MapService.this)) {
                MapService.this.timeoutScan();
            }
            if (Cfg.scanOn(MapService.this)) {
                MapService.this.reconcile();
            }
            MapService.this.h.postDelayed(this, Cfg.scanMs(MapService.this));
        }
    };
    private final Runnable watchdog = new Runnable() { // from class: com.keyflow.MapService.5
        @Override // java.lang.Runnable
        public void run() {
            if (!MapService.this.down.isEmpty()) {
                if (SystemClock.uptimeMillis() - MapService.this.lastKeyAt > Cfg.watchdogSec(MapService.this) * 1000) {
                    Diag.add("看门狗：" + Cfg.watchdogSec(MapService.this) + " 秒无按键，自动全部松开");
                    Diag.lastError = "丢键看门狗触发";
                    MapService.this.releaseAll();
                }
            }
            try {
                MapService.this.dropOrphanCapture();
            } catch (Throwable th) {
            }
            MapService.this.h.postDelayed(this, MapService.FG_STALE_MS);
        }
    };
    private int hkHoldCode = JOY_ID;
    private String hkSeqId = "";
    private int hkSeqAt = 0;
    private long hkSeqAtMs = 0;
    private volatile String fgEventPkg = "";
    private volatile String fgEventClass = "";
    private volatile long fgEventAt = 0;
    private volatile int fgEventKind = 0;
    private volatile int fgEventWinId = JOY_ID;
    private final LinkedHashMap<Integer, String> fgKnownWindows = new LinkedHashMap<Integer, String>(16, 0.75f, true) { // from class: com.keyflow.MapService.7
        @Override // java.util.LinkedHashMap
        protected boolean removeEldestEntry(Map.Entry<Integer, String> entry) {
            return size() > MapService.FG_KNOWN_WINDOWS_MAX;
        }
    };
    private volatile long fgProbeAt = 0;
    private volatile long fgScheduledAt = 0;
    private volatile long fgProbeMs = 0;
    private volatile String fgSource = "";
    private volatile int fgWinCount = 0;
    private volatile int fgWinNullRoot = 0;
    private volatile long lastPkgWall = 0;
    private volatile boolean fgUnknown = true;
    private volatile long fgUnknownSince = 0;
    private long usageRevokedAt = 0;
    private volatile boolean fgRefreshPending = false;
    private volatile boolean fgPending = false;
    private volatile long shizukuDumpsysAt = 0;
    private volatile String shizukuDumpsysPkg = "";
    private long fgUnknownLogAt = 0;
    private int fgRetryAttempt = 0;
    private volatile boolean destroyed = false;
    private volatile boolean fgRunning = false;
    private long shFgErrAt = 0;
    private boolean loggedShFgErr = false;
    private final Runnable fgRefresh = new Runnable() { // from class: com.keyflow.MapService.8
        @Override // java.lang.Runnable
        public void run() {
            synchronized (MapService.this) {
                MapService.this.fgRefreshPending = false;
                boolean z = true;
                if (MapService.this.fgRunning) {
                    MapService.this.fgPending = true;
                    return;
                }
                MapService.this.fgRunning = true;
                MapService.this.fgPending = false;
                try {
                    MapService.this.probeForeground();
                    synchronized (MapService.this) {
                        MapService.this.fgRunning = false;
                        if (!MapService.this.fgPending || MapService.this.destroyed) {
                            z = false;
                        }
                        MapService.this.fgPending = false;
                    }
                    if (!z) {
                        return;
                    }
                } catch (Throwable th) {
                    try {
                        Diag.add("[ForegroundResolve] 刷新异常 " + th);
                        synchronized (MapService.this) {
                            MapService.this.fgRunning = false;
                            if (!MapService.this.fgPending || MapService.this.destroyed) {
                                z = false;
                            }
                            MapService.this.fgPending = false;
                            if (!z) {
                                return;
                            }
                        }
                    } catch (Throwable th2) {
                        synchronized (MapService.this) {
                            MapService.this.fgRunning = false;
                            if (!MapService.this.fgPending || MapService.this.destroyed) {
                                z = false;
                            }
                            MapService.this.fgPending = false;
                            if (z) {
                                MapService.this.requestForegroundRefresh("pending", 0L);
                            }
                            throw th2;
                        }
                    }
                }
                MapService.this.requestForegroundRefresh("pending", 0L);
            }
        }
    };
    private final Runnable fgRetryTask = new Runnable() { // from class: com.keyflow.MapService.9
        @Override // java.lang.Runnable
        public void run() {
            if (MapService.this.destroyed) {
                return;
            }
            MapService.this.requestForegroundRefresh("retry", 0L);
        }
    };
    private String fgLoggedPkg = "";
    private volatile String homePkg = null;
    private volatile long homeResolvedAt = 0;
    private double viewUx = 0.0d;
    private double viewUy = 0.0d;
    private int viewCx = 0;
    private int viewCy = 0;
    private boolean viewDown = false;
    private int lastViewX = Integer.MIN_VALUE;
    private int lastViewY = Integer.MIN_VALUE;
    private final Runnable viewTick = new Runnable() { // from class: com.keyflow.MapService.12
        @Override // java.lang.Runnable
        public void run() {
            if (MapService.this.inj == null) {
                return;
            }
            MapItem viewItem = MapService.this.viewItem();
            int[] dir = (viewItem == null || viewItem.vinput == 1) ? null : MapService.this.viewKeysDir(viewItem);
            if (dir == null || (Cfg.antiOn(MapService.this) && MapService.this.activeSrc != 1)) {
                MapService.this.stopView();
                return;
            }
            int[] viewCenter = MapService.this.viewCenter(viewItem);
            MapService.this.viewCx = viewCenter[0];
            MapService.this.viewCy = viewCenter[1];
            double hypot = Math.hypot(dir[0], dir[1]);
            MapService.this.viewUx = dir[0] / hypot;
            MapService.this.viewUy = dir[1] / hypot;
            if (MapService.this.viewDown && !MapService.this.inj.heldIds().contains(Integer.valueOf(MapService.VIEW_ID))) {
                MapService.this.viewDown = false;
            }
            int viewStepPx = MapService.this.viewStepPx(viewItem);
            if (!MapService.this.viewDown) {
                double d = viewStepPx;
                int round = MapService.this.viewCx + ((int) Math.round(MapService.this.viewUx * d));
                int round2 = MapService.this.viewCy + ((int) Math.round(MapService.this.viewUy * d));
                if (MapService.this.inj.holdPath(MapService.VIEW_ID, MapService.this.viewCx, MapService.this.viewCy, round, round2, 18)) {
                    MapService.this.viewDown = true;
                    MapService.this.lastViewX = round;
                    MapService.this.lastViewY = round2;
                }
            } else {
                double d2 = viewStepPx;
                MapService.this.viewAdvance(MapService.this.lastViewX + ((int) Math.round(MapService.this.viewUx * d2)), MapService.this.lastViewY + ((int) Math.round(MapService.this.viewUy * d2)));
            }
            MapService.this.h.removeCallbacks(this);
            MapService.this.h.postDelayed(this, 20L);
        }
    };
    private float accX = 0.0f;
    private float accY = 0.0f;
    private boolean flushQueued = false;
    private boolean mouseFlushPending = false;
    private int idleRetry = 0;
    private long lastMouseEventAt = 0;
    private long lastWrapLog = 0;
    private final Runnable mouseIdle = new Runnable() { // from class: com.keyflow.MapService.13
        @Override // java.lang.Runnable
        public void run() {
            if (MapService.this.mouseHeld) {
                long uptimeMillis = SystemClock.uptimeMillis();
                if (MapService.this.mouseFlushPending) {
                    return;
                }
                long j = uptimeMillis - MapService.this.lastMouseEventAt;
                if (j >= 250) {
                    MapService.this.accX = 0.0f;
                    MapService.this.accY = 0.0f;
                    Diag.add("视角静止 " + (uptimeMillis - MapService.this.lastMouseEventAt) + "ms，松开 -2");
                    if (MapService.this.inj != null) {
                        MapService.this.inj.release(MapService.MOUSE_ID);
                        if (MapService.this.inj.heldIds().contains(Integer.valueOf(MapService.MOUSE_ID))) {
                            if (MapService.this.idleRetry < 2) {
                                MapService.access$5408(MapService.this);
                                Diag.add("松开 -2 未生效，250ms 后重试 " + MapService.this.idleRetry);
                                MapService.this.h.postDelayed(this, 250L);
                                return;
                            }
                            Diag.add("松开 -2 连续失败，放弃（下次移动会重新按下）");
                        }
                    }
                    MapService.this.mouseHeld = false;
                    MapService.this.idleRetry = 0;
                    return;
                }
                MapService.this.h.postDelayed(this, (250 - j) + 5);
            }
        }
    };
    private final Runnable mouseFlush = new Runnable() { // from class: com.keyflow.MapService.14
        @Override // java.lang.Runnable
        public void run() {
            int i;
            int i2;
            MapService.this.flushQueued = false;
            MapService.this.mouseFlushPending = false;
            if (MapService.this.inj == null) {
                return;
            }
            MapItem mouseView = MapService.this.mouseView();
            if (mouseView == null) {
                MapService.this.accX = 0.0f;
                MapService.this.accY = 0.0f;
                if (MapService.this.mouseHeld) {
                    MapService.this.mouseHeld = false;
                    MapService.this.inj.release(MapService.MOUSE_ID);
                    return;
                }
                return;
            }
            int mouseCx = Cfg.mouseCx(MapService.this);
            int mouseCy = Cfg.mouseCy(MapService.this);
            if (mouseCx < 0) {
                mouseCx = mouseView.positioned() ? mouseView.x + Cfg.offsetX(MapService.this) + mouseView.ox : MapService.this.getResources().getDisplayMetrics().widthPixels / 2;
            }
            if (mouseCy < 0) {
                mouseCy = mouseView.positioned() ? mouseView.y + Cfg.offsetY(MapService.this) + mouseView.oy : MapService.this.getResources().getDisplayMetrics().heightPixels / 2;
            }
            float max = Math.max(0.2f, mouseView.vsens / 100.0f);
            int max2 = (int) Math.max(-260.0f, Math.min(260.0f, MapService.this.accX * max * 2.2f));
            int max3 = (int) Math.max(-260.0f, Math.min(260.0f, MapService.this.accY * max * 2.2f));
            MapService.this.accX = 0.0f;
            MapService.this.accY = 0.0f;
            if (max2 == 0 && max3 == 0) {
                return;
            }
            int mouseRangePct = Cfg.mouseRangePct(MapService.this);
            int min = mouseRangePct <= 0 ? 0 : (Math.min(MapService.this.getResources().getDisplayMetrics().widthPixels, MapService.this.getResources().getDisplayMetrics().heightPixels) * mouseRangePct) / 100;
            if (MapService.this.mouseHeld) {
                int i3 = MapService.this.mouseX + max2;
                int i4 = MapService.this.mouseY + max3;
                boolean otherFingersHeld = MapService.this.otherFingersHeld();
                if (min > 0 && !otherFingersHeld) {
                    float f = i3 - mouseCx;
                    float f2 = i4 - mouseCy;
                    float hypot = (float) Math.hypot(f, f2);
                    float f3 = min;
                    if (hypot > f3) {
                        int round = Math.round(mouseCx - (((f / hypot) * f3) * 0.92f));
                        int round2 = Math.round(mouseCy - (((f2 / hypot) * f3) * 0.92f));
                        MapService.this.inj.rebase(MapService.MOUSE_ID, round, round2);
                        MapService.this.mouseX = round;
                        MapService.this.mouseY = round2;
                        long uptimeMillis = SystemClock.uptimeMillis();
                        if (uptimeMillis - MapService.this.lastWrapLog > 200) {
                            MapService.this.lastWrapLog = uptimeMillis;
                            Diag.add("视角越界，绕到对面 " + round + "," + round2);
                            return;
                        }
                        return;
                    }
                } else if (otherFingersHeld) {
                    int i5 = MapService.this.getResources().getDisplayMetrics().widthPixels;
                    int i6 = MapService.this.getResources().getDisplayMetrics().heightPixels;
                    i3 = Cfg.clamp(i3, MapService.FG_KNOWN_WINDOWS_MAX, Math.max(MapService.FG_KNOWN_WINDOWS_MAX, i5 - MapService.FG_KNOWN_WINDOWS_MAX));
                    i4 = Cfg.clamp(i4, MapService.FG_KNOWN_WINDOWS_MAX, Math.max(MapService.FG_KNOWN_WINDOWS_MAX, i6 - MapService.FG_KNOWN_WINDOWS_MAX));
                } else {
                    if (Math.hypot(i3 - mouseCx, i4 - mouseCy) > Math.max(120, (int) (Math.min(MapService.this.getResources().getDisplayMetrics().widthPixels, MapService.this.getResources().getDisplayMetrics().heightPixels) * 0.45f))) {
                        MapService.this.inj.release(MapService.MOUSE_ID);
                        MapService.this.mouseHeld = false;
                        int i7 = mouseCx + max2;
                        int i8 = max3 + mouseCy;
                        if (MapService.this.inj.holdPath(MapService.MOUSE_ID, mouseCx, mouseCy, i7, i8, 18)) {
                            MapService.this.mouseHeld = true;
                            MapService.this.mouseX = i7;
                            MapService.this.mouseY = i8;
                            return;
                        }
                        return;
                    }
                }
                MapService.this.inj.move(MapService.MOUSE_ID, i3, i4, 16);
                MapService.this.mouseX = i3;
                MapService.this.mouseY = i4;
                return;
            }
            int i9 = mouseCx + max2;
            int i10 = mouseCy + max3;
            if (min > 0) {
                int[] clampInCircle = MapService.this.clampInCircle(mouseCx, mouseCy, i9, i10, min);
                int i11 = clampInCircle[0];
                int i12 = clampInCircle[1];
                i = i11;
                i2 = i12;
            } else {
                i = i9;
                i2 = i10;
            }
            if (MapService.this.inj.holdPath(MapService.MOUSE_ID, mouseCx, mouseCy, i, i2, 18)) {
                MapService.this.mouseHeld = true;
                MapService.this.mouseX = i;
                MapService.this.mouseY = i2;
            }
        }
    };
    private int dirSrc = 0;
    private final Random rnd = new Random();

    public interface KeyCapture {
        void onCaptured(int i);
    }

    static /* synthetic */ int access$5408(MapService mapService) {
        int i = mapService.idleRetry;
        mapService.idleRetry = i + 1;
        return i;
    }

    public static void noteKeyDevice(KeyEvent keyEvent) {
        int deviceId;
        String str;
        if (keyEvent != null && (deviceId = keyEvent.getDeviceId()) > 0) {
            lastKeyDeviceId = deviceId;
            try {
                InputDevice device = InputDevice.getDevice(deviceId);
                str = device != null ? device.getName() : "";
            } catch (Throwable th) {
                str = "";
            }
            lastKeyDeviceName = str != null ? str : "";
            lastKeyDeviceIsMouse = false;
        }
    }

    public static void noteMouseDevice(int i, String str) {
        if (i <= 0) {
            i = JOY_ID;
        }
        lastKeyDeviceId = i;
        String trim = str == null ? "" : str.trim();
        if (trim.length() == 0) {
            trim = "鼠标";
        }
        lastKeyDeviceName = trim;
        lastKeyDeviceIsMouse = true;
    }

    public void onGestureCancelled() {
        boolean z = false;
        for (int i = 1; i <= 4; i++) {
            int i2 = this.pressedKeys[i];
            if (this.dirPhys[i] && (i2 == 0 || !this.keyDown.containsKey(Integer.valueOf(i2)))) {
                this.dirPhys[i] = false;
                this.pressedKeys[i] = 0;
                this.dirGen++;
                Diag.add("释放 " + DIR_NAME[i] + "(键" + i2 + ") refcount 1→0 gen=" + this.dirGen);
                z = true;
            }
        }
        if (z && this.joyDown && !anyDirKeyPressed() && !anyDirKeyDown()) {
            this.joyDown = false;
            this.zeroPending = false;
            this.h.removeCallbacks(this.zeroRelease);
            Diag.add("取消后方向已空，补松摇杆 gen=" + this.dirGen);
            if (this.inj != null) {
                this.inj.release(JOY_ID);
                this.inj.forceRelease(JOY_ID);
            }
            this.inj.clearPivot();
            this.lastJoyX = Integer.MIN_VALUE;
        }
    }

    private boolean anyDirKeyPressed() {
        for (int i = 1; i <= 4; i++) {
            if (this.pressedKeys[i] != 0) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void checkJoyStuck() {
        if (!this.joyDown || anyDirKeyPressed() || anyDirKeyDown()) {
            this.joyStuckAt = 0L;
            return;
        }
        long uptimeMillis = SystemClock.uptimeMillis();
        if (this.joyStuckAt == 0) {
            this.joyStuckAt = uptimeMillis;
            return;
        }
        if (uptimeMillis - this.joyStuckAt < 200) {
            return;
        }
        this.joyStuckAt = 0L;
        this.zeroPending = false;
        this.h.removeCallbacks(this.zeroRelease);
        Diag.add("看门狗：方向已全松但摇杆仍按着，强制松 gen=" + this.dirGen);
        this.joyDown = false;
        int[] wheelCenter = wheelCenter();
        int i = wheelCenter != null ? wheelCenter[0] : this.joyCx;
        int i2 = wheelCenter != null ? wheelCenter[1] : this.joyCy;
        if (i != Integer.MIN_VALUE) {
            this.inj.releaseAt(JOY_ID, i, i2, 30);
        } else {
            this.inj.release(JOY_ID);
        }
        this.inj.forceRelease(JOY_ID);
        this.inj.clearPivot();
        this.lastJoyX = Integer.MIN_VALUE;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void timeoutScan() {
        long uptimeMillis = SystemClock.uptimeMillis();
        long timeoutMs = Cfg.timeoutMs(this);
        ArrayList arrayList = new ArrayList();
        for (Map.Entry<Integer, Long> entry : this.keyDown.entrySet()) {
            Long value = entry.getValue();
            if (value != null && uptimeMillis - value.longValue() > timeoutMs) {
                arrayList.add(entry.getKey());
            }
        }
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            int intValue = ((Integer) it.next()).intValue();
            MapItem remove = this.down.remove(Integer.valueOf(intValue));
            this.keyDown.remove(Integer.valueOf(intValue));
            comboUp(intValue);
            Diag.add("兜底释放 " + Keys.name(intValue) + "（" + (timeoutMs / 1000) + " 秒没等到抬手）");
            if (remove != null) {
                if (remove.dir > 0) {
                    for (int i = 1; i < this.dirItems.length; i++) {
                        if (this.dirItems[i] == remove) {
                            this.dirItems[i] = null;
                        }
                    }
                    applyDirs();
                } else if (remove.mode == 1 && this.inj != null) {
                    this.inj.release(remove.id);
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reconcile() {
        boolean z;
        boolean z2;
        boolean z3;
        TouchInjector touchInjector = this.inj;
        if (touchInjector == null) {
            return;
        }
        Iterator<MapItem> it = this.down.values().iterator();
        while (true) {
            if (!it.hasNext()) {
                z = false;
                break;
            } else if (it.next().dir > 0) {
                z = true;
                break;
            }
        }
        if (!z && this.joyDown && !this.zeroPending && !anyDirKeyDown()) {
            touchInjector.release(JOY_ID);
            this.joyDown = false;
            this.lastJoyX = Integer.MIN_VALUE;
            Diag.add("守卫：方向键都已抬起，收回摇杆");
        }
        ArrayList arrayList = new ArrayList();
        for (Map.Entry<Integer, MapItem> entry : this.comboHeld.entrySet()) {
            MapItem value = entry.getValue();
            if (value.combo == 0) {
                z3 = !allDown(value.comboKeys);
            } else {
                Integer num = this.comboTrigger.get(Integer.valueOf(value.id));
                z3 = num == null || !this.keyDown.containsKey(num);
            }
            if (z3) {
                arrayList.add(entry.getKey());
            }
        }
        Iterator it2 = arrayList.iterator();
        while (it2.hasNext()) {
            int intValue = ((Integer) it2.next()).intValue();
            MapItem remove = this.comboHeld.remove(Integer.valueOf(intValue));
            this.comboTrigger.remove(Integer.valueOf(intValue));
            stopRepeat(intValue);
            if (remove != null && remove.mode == 1) {
                touchInjector.release(intValue);
            }
            Diag.add("守卫：组合键已松开，补松 " + (remove == null ? Integer.valueOf(intValue) : remove.title()));
        }
        List<Integer> heldIds = touchInjector.heldIds();
        for (MapItem mapItem : this.down.values()) {
            if (mapItem.mode == 1 && mapItem.dir <= 0 && mapItem.positioned() && !heldIds.contains(Integer.valueOf(mapItem.id))) {
                touchInjector.hold(mapItem.id, px(mapItem), py(mapItem));
                Diag.add("守卫：补按 " + mapItem.title());
            }
        }
        for (MapItem mapItem2 : this.comboHeld.values()) {
            if (mapItem2.mode == 1 && mapItem2.positioned() && !heldIds.contains(Integer.valueOf(mapItem2.id))) {
                touchInjector.hold(mapItem2.id, px(mapItem2), py(mapItem2));
                Diag.add("守卫：补按组合 " + mapItem2.title());
            }
        }
        if (heldIds.isEmpty()) {
            return;
        }
        Iterator<Integer> it3 = heldIds.iterator();
        while (it3.hasNext()) {
            int intValue2 = it3.next().intValue();
            if (intValue2 == JOY_ID) {
                if (!this.joyDown && !this.mouseHeld && !this.zeroPending) {
                    Diag.add("守卫：补松残留摇杆 · 期望=" + touchInjector.heldDump() + " joyDown=" + this.joyDown + " 鼠标=" + this.mouseHeld);
                    touchInjector.release(intValue2);
                }
            } else if (intValue2 == MOUSE_ID) {
                if (!this.mouseHeld) {
                    touchInjector.release(intValue2);
                }
            } else if (intValue2 == JOY_TOUCH_ID) {
                if (!this.joyTouching) {
                    touchInjector.release(intValue2);
                }
            } else if (intValue2 >= MOUSE_ID) {
                Iterator<MapItem> it4 = this.down.values().iterator();
                while (true) {
                    if (!it4.hasNext()) {
                        z2 = false;
                        break;
                    }
                    MapItem next = it4.next();
                    if (next.id == intValue2 && next.mode == 1 && next.dir == 0) {
                        z2 = true;
                        break;
                    }
                }
                if (!z2) {
                    Iterator<MapItem> it5 = this.comboHeld.values().iterator();
                    while (true) {
                        if (!it5.hasNext()) {
                            break;
                        }
                        MapItem next2 = it5.next();
                        if (next2.id == intValue2 && next2.mode == 1) {
                            z2 = true;
                            break;
                        }
                    }
                }
                if (!z2) {
                    long uptimeMillis = SystemClock.uptimeMillis();
                    boolean z4 = intValue2 == this.lastGhostId && uptimeMillis - this.lastGhostAt < FG_SHIZUKU_CACHE_MS;
                    if (z4) {
                        touchInjector.forceRelease(intValue2);
                    } else {
                        touchInjector.release(intValue2);
                    }
                    if (intValue2 != this.lastGhostId || uptimeMillis - this.lastGhostLogAt > FG_USAGE_HOME_MAX_AGE_MS) {
                        Diag.add("守卫：" + (z4 ? "强制重建松手 " : "补松残留按键 ") + intValue2);
                        this.lastGhostLogAt = uptimeMillis;
                    }
                    this.lastGhostId = intValue2;
                    this.lastGhostAt = uptimeMillis;
                }
            }
        }
    }

    private void checkUpgrade() {
        try {
            int i = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            int i2 = Cfg.sp(this).getInt("last_version_code", 0);
            if (i2 != i) {
                Cfg.setInt(this, "last_version_code", i);
                if (this.inj != null) {
                    this.inj.hardReset();
                }
                this.flushQueued = false;
                this.mouseFlushPending = false;
                this.mouseHeld = false;
                this.idleRetry = 0;
                this.h.removeCallbacks(this.mouseFlush);
                this.h.removeCallbacks(this.mouseIdle);
                Diag.add("版本变化 " + i2 + "->" + i + "，已重置注入状态");
            }
        } catch (Throwable th) {
            Diag.add("版本检查失败 " + th);
        }
    }

    @Override // android.accessibilityservice.AccessibilityService
    protected void onServiceConnected() {
        super.onServiceConnected();
        I = this;
        resetForegroundForReconnect();
        Diag.service = "已连接";
        Diag.add("触点分配 PIVOT_ID=-1 JOY_ID=-1 MOUSE_ID=-2 JOY_TOUCH_ID=-3 已生效");
        Diag.add("无障碍服务已连接 · 保持方式=" + Cfg.holdStyle(this) + " 重建=" + Cfg.rebuildMs(this) + "ms");
        capture = null;
        liveCapture = null;
        this.inj = null;
        syncInjectorMode();
        checkUpgrade();
        reload();
        try {
            IntentFilter intentFilter = new IntentFilter("android.intent.action.SCREEN_OFF");
            intentFilter.addAction("android.intent.action.SCREEN_ON");
            intentFilter.addAction("android.intent.action.USER_PRESENT");
            registerReceiver(this.powerReceiver, intentFilter);
            this.registered = true;
        } catch (Throwable th) {
        }
        this.h.removeCallbacks(this.watchdog);
        this.h.postDelayed(this.watchdog, FG_STALE_MS);
        this.h.removeCallbacks(this.sweeper);
        this.h.postDelayed(this.sweeper, 800L);
        try {
            Notif.ensureChannels(this);
        } catch (Throwable th2) {
            Diag.add("通知渠道初始化失败 " + th2);
        }
        try {
            startForegroundTracking();
        } catch (Throwable th3) {
            Diag.add("前台识别启动失败 " + th3);
        }
    }

    private boolean hotkeyDown(int i, String str, long j) {
        boolean z;
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            return false;
        }
        Map<String, Hotkeys.Hk> all = Hotkeys.all(this, str);
        if (all.isEmpty()) {
            return false;
        }
        for (Map.Entry<String, Hotkeys.Hk> entry : all.entrySet()) {
            final String key = entry.getKey();
            Hotkeys.Hk value = entry.getValue();
            if (value.valid()) {
                if (value.keys.length == 1) {
                    z = value.keys[0] == i;
                } else if (value.combo == 0) {
                    if (MapItem.has(value.keys, i)) {
                        int[] iArr = value.keys;
                        int length = iArr.length;
                        int i2 = 0;
                        while (true) {
                            if (i2 >= length) {
                                z = true;
                                break;
                            }
                            int i3 = iArr[i2];
                            if (i3 != i && !this.keyDown.containsKey(Integer.valueOf(i3))) {
                                z = false;
                                break;
                            }
                            i2++;
                        }
                    }
                    z = false;
                } else {
                    String str2 = str + "|" + key;
                    if (!str2.equals(this.hkSeqId) || j - this.hkSeqAtMs > 1200) {
                        this.hkSeqAt = 0;
                    }
                    this.hkSeqId = str2;
                    this.hkSeqAtMs = j;
                    if (i != value.keys[this.hkSeqAt]) {
                        this.hkSeqAt = i == value.keys[0] ? 1 : 0;
                        z = false;
                    } else {
                        this.hkSeqAt++;
                        z = this.hkSeqAt >= value.keys.length;
                        if (z) {
                            this.hkSeqAt = 0;
                        }
                    }
                }
                if (z) {
                    if (value.trig == 1) {
                        cancelHotkeyHold(i);
                        this.hkHoldCode = i;
                        this.hkHoldRun = new Runnable() { // from class: com.keyflow.MapService.6
                            @Override // java.lang.Runnable
                            public void run() {
                                MapService.this.hkHoldRun = null;
                                MapService.this.switchToLayout(key);
                            }
                        };
                        this.h.postDelayed(this.hkHoldRun, Math.max(150, value.holdMs));
                    } else {
                        switchToLayout(key);
                    }
                    return true;
                }
            }
        }
        return false;
    }

    private void cancelHotkeyHold(int i) {
        if (this.hkHoldRun != null && this.hkHoldCode == i) {
            this.h.removeCallbacks(this.hkHoldRun);
            this.hkHoldRun = null;
            this.hkHoldCode = JOY_ID;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void switchToLayout(String str) {
        String str2 = this.lastPkg;
        if (str2 == null || str2.length() == 0) {
            return;
        }
        if (str.equals(Cfg.activeLayout(this, str2))) {
            Notif.toast(this, "当前就是「" + str + "」");
            return;
        }
        Cfg.switchLayout(this, str2, str);
        Notif.toast(this, "已切到「" + str + "」");
        Diag.add("方案热键 → " + str);
    }

    public TouchInjector injector() {
        return this.inj;
    }

    public void reload() {
        syncInjectorMode();
        this.items = Cfg.items(this);
        if (OverlayService.I != null) {
            OverlayService.I.refreshAll();
        }
        Diag.add("已载入 " + this.items.size() + " 个键位");
    }

    public static void refreshInjectorBackend() {
        MapService mapService = I;
        if (mapService == null) {
            return;
        }
        try {
            mapService.syncInjectorMode();
        } catch (Throwable th) {
            Diag.add("切换注入后端失败 " + th);
        }
    }

    public void onActivationChanged() {
        syncInjectorMode();
        requestForegroundRefresh("activation", 0L);
    }

    private void syncInjectorMode() {
        boolean z = Cfg.injectMode(this) != 1 && Cfg.actShizuku(this);
        if (this.inj == null || z != this.injShizuku) {
            if (this.inj != null) {
                try {
                    this.inj.releaseAll();
                } catch (Throwable th) {
                }
                try {
                    this.inj.shutdown();
                } catch (Throwable th2) {
                }
            }
            this.injShizuku = z;
            this.inj = z ? new ShizukuTouchInjector(this) : new Injector(this);
            Diag.add("输入注入后端: " + (z ? "Shizuku IInputManager" : "无障碍 dispatchGesture"));
        }
    }

    public static String backendName() {
        MapService mapService = I;
        return mapService == null ? "无障碍服务未连接" : mapService.injShizuku ? "Shizuku 原生注入" : "无障碍注入";
    }

    @Override // android.app.Service
    public void onDestroy() {
        Diag.service = "未连接";
        Diag.add("无障碍服务断开");
        capture = null;
        liveCapture = null;
        stopForegroundTracking();
        releaseAll();
        if (this.inj != null) {
            this.inj.shutdown();
        }
        this.h.removeCallbacks(this.watchdog);
        this.h.removeCallbacks(this.sweeper);
        if (this.registered) {
            try {
                unregisterReceiver(this.powerReceiver);
            } catch (Throwable th) {
            }
            this.registered = false;
        }
        I = null;
        try {
            if (Cfg.sp(this).getBoolean("svc_warn", true)) {
                Cfg.setBool(this, "svc_last_ok", false);
                Notif.svcLost(getApplicationContext());
            }
        } catch (Throwable th2) {
        }
        super.onDestroy();
    }

    @Override // android.accessibilityservice.AccessibilityService
    public void onInterrupt() {
        releaseAll();
    }

    private Handler ensureFgHandler() {
        Handler handler;
        if (this.fgHandler != null) {
            return this.fgHandler;
        }
        synchronized (this) {
            if (this.fgHandler == null && !this.destroyed) {
                this.fgThread = new HandlerThread("kf-foreground");
                this.fgThread.start();
                this.fgHandler = new Handler(this.fgThread.getLooper());
            }
            handler = this.fgHandler;
        }
        return handler;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void requestForegroundRefresh(String str, long j) {
        Handler ensureFgHandler = ensureFgHandler();
        if (ensureFgHandler == null) {
            return;
        }
        synchronized (this) {
            this.fgScheduledAt = SystemClock.uptimeMillis();
            boolean z = true;
            if (this.fgRunning) {
                this.fgPending = true;
                return;
            }
            if (!this.fgRefreshPending) {
                this.fgRefreshPending = true;
            } else if (j > 0) {
                z = false;
            } else {
                ensureFgHandler.removeCallbacks(this.fgRefresh);
            }
            if (z) {
                if (j > 0) {
                    ensureFgHandler.postDelayed(this.fgRefresh, j);
                } else {
                    ensureFgHandler.post(this.fgRefresh);
                }
            }
        }
    }

    private boolean userUnlocked() {
        try {
            if (this.fgUserManager == null) {
                this.fgUserManager = (UserManager) getSystemService("user");
            }
            if (this.fgUserManager != null) {
                return this.fgUserManager.isUserUnlocked();
            }
            return true;
        } catch (Throwable th) {
            return true;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void resetFgRetry() {
        this.fgRetryAttempt = 0;
        try {
            this.h.removeCallbacks(this.fgRetryTask);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void scheduleFgRetry() {
        if (this.destroyed || !userUnlocked()) {
            return;
        }
        int min = Math.min(this.fgRetryAttempt, FG_RETRY_DELAYS.length + JOY_ID);
        if (this.fgRetryAttempt < FG_RETRY_DELAYS.length) {
            this.fgRetryAttempt++;
        }
        long j = FG_RETRY_DELAYS[min];
        this.h.removeCallbacks(this.fgRetryTask);
        this.h.postDelayed(this.fgRetryTask, j);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startForegroundTracking() {
        this.destroyed = false;
        resetFgRetry();
        checkUsageGrant();
        if (!userUnlocked()) {
            Diag.add("[ForegroundResolve] 等待解锁后开始");
        } else {
            ensureFgHandler();
            requestForegroundRefresh("service", 0L);
        }
    }

    private void resetForegroundForReconnect() {
        this.lastPkg = "";
        this.lastPkgWall = 0L;
        this.curFg = "";
        this.fgUnknown = true;
        this.fgUnknownSince = 0L;
        this.fgSource = "";
        this.fgProbeAt = 0L;
        this.fgWinCount = 0;
        this.fgWinNullRoot = 0;
        this.fgEventPkg = "";
        this.fgEventClass = "";
        this.fgEventAt = 0L;
        this.fgEventKind = 0;
        this.fgEventWinId = JOY_ID;
        this.shizukuDumpsysAt = 0L;
        this.shizukuDumpsysPkg = "";
        synchronized (this.fgKnownWindows) {
            this.fgKnownWindows.clear();
        }
    }

    private void checkUsageGrant() {
        if (FgAccess.usageAccess(this)) {
            if (!Cfg.sp(this).getBoolean("usage_granted", false)) {
                Cfg.setBool(this, "usage_granted", true);
            }
        } else if (Cfg.sp(this).getBoolean("usage_granted", false)) {
            long currentTimeMillis = System.currentTimeMillis();
            if (currentTimeMillis - this.usageRevokedAt < 86400000) {
                return;
            }
            this.usageRevokedAt = currentTimeMillis;
            Notif.toast(this, "使用情况访问权限被系统回收，前台识别可能不准；去 设置 → 更多 → 后台保活与前台识别 重新授权");
            Diag.add("[ForegroundResolve] 使用情况访问权限被回收");
        }
    }

    private void stopForegroundTracking() {
        this.destroyed = true;
        resetFgRetry();
        synchronized (this) {
            this.fgRefreshPending = false;
            this.fgPending = false;
            this.fgRunning = false;
        }
        Handler handler = this.fgHandler;
        this.fgHandler = null;
        if (handler != null) {
            try {
                handler.removeCallbacksAndMessages(null);
            } catch (Throwable th) {
            }
        }
        HandlerThread handlerThread = this.fgThread;
        this.fgThread = null;
        if (handlerThread != null) {
            try {
                handlerThread.quitSafely();
            } catch (Throwable th2) {
            }
        }
    }

    private boolean fgNoise(String str) {
        if (str == null || str.length() == 0 || isSelf(str) || isHome(str) || noisePkg(str) || str.equals("com.android.systemui") || str.startsWith("com.android.systemui.") || str.equals("com.android.permissioncontroller") || str.equals("com.google.android.permissioncontroller") || str.equals("com.android.packageinstaller") || str.equals("com.google.android.packageinstaller") || str.equals("com.android.certinstaller")) {
            return true;
        }
        String lowerCase = str.toLowerCase();
        return lowerCase.contains("inputmethod") || lowerCase.contains(".ime") || lowerCase.endsWith(".input") || lowerCase.startsWith("com.baidu.input") || lowerCase.startsWith("com.sohu.input") || lowerCase.startsWith("com.google.android.inputmethod");
    }

    private String winPkg(AccessibilityWindowInfo accessibilityWindowInfo) {
        CharSequence packageName;
        try {
            AccessibilityNodeInfo root = accessibilityWindowInfo.getRoot();
            if (root != null && (packageName = root.getPackageName()) != null) {
                return packageName.toString();
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }

    private String knownFgWindow(int i) {
        String str;
        if (i < 0) {
            return "";
        }
        synchronized (this.fgKnownWindows) {
            str = this.fgKnownWindows.get(Integer.valueOf(i));
            if (str == null) {
                str = "";
            }
        }
        return str;
    }

    private void rememberFgWindow(int i, String str) {
        if (i < 0 || str == null || str.length() == 0) {
            return;
        }
        synchronized (this.fgKnownWindows) {
            this.fgKnownWindows.put(Integer.valueOf(i), str);
        }
    }

    private static int fgWindowPriority(AccessibilityWindowInfo accessibilityWindowInfo) {
        try {
            if (accessibilityWindowInfo.isFocused()) {
                return 0;
            }
        } catch (Throwable th) {
        }
        try {
            return accessibilityWindowInfo.isActive() ? 1 : 2;
        } catch (Throwable th2) {
            return 2;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static int fgWindowLayer(AccessibilityWindowInfo accessibilityWindowInfo) {
        try {
            return accessibilityWindowInfo.getLayer();
        } catch (Throwable th) {
            return 0;
        }
    }

    private static final class FgUsage {
        int kind;
        String pkg;
        long ts;

        private FgUsage() {
            this.kind = 0;
            this.pkg = "";
            this.ts = -1L;
        }
    }

    private FgUsage usageFg() {
        FgUsage fgUsage = new FgUsage();
        if (!FgAccess.usageAccess(this)) {
            checkUsageGrant();
            return fgUsage;
        }
        try {
            UsageStatsManager usageStatsManager = (UsageStatsManager) getSystemService("usagestats");
            if (usageStatsManager == null) {
                return fgUsage;
            }
            long currentTimeMillis = System.currentTimeMillis();
            UsageEvents queryEvents = usageStatsManager.queryEvents(currentTimeMillis - FG_USAGE_LOOKBACK_MS, currentTimeMillis);
            if (queryEvents == null) {
                return fgUsage;
            }
            UsageEvents.Event event = new UsageEvents.Event();
            String str = "";
            long j = -1;
            int i = 0;
            long j2 = -1;
            long j3 = -1;
            while (queryEvents.hasNextEvent()) {
                queryEvents.getNextEvent(event);
                int eventType = event.getEventType();
                if (eventType == 1 || eventType == 1) {
                    String packageName = event.getPackageName();
                    if (packageName != null && packageName.length() != 0) {
                        long timeStamp = event.getTimeStamp();
                        if (isHome(packageName)) {
                            if (currentTimeMillis - timeStamp <= FG_USAGE_HOME_MAX_AGE_MS && timeStamp > j3) {
                                i = 2;
                                j3 = timeStamp;
                            }
                        } else if (isSelf(packageName)) {
                            if (currentTimeMillis - timeStamp <= FG_USAGE_HOME_MAX_AGE_MS && timeStamp > j3) {
                                i = 3;
                                j3 = timeStamp;
                            }
                        } else if (!fgNoise(packageName) && timeStamp >= j2) {
                            str = packageName;
                            j2 = timeStamp;
                        }
                    }
                }
            }
            if (j2 > 0 && currentTimeMillis - j2 > FG_USAGE_MAX_AGE_MS) {
                j2 = -1;
            }
            if (j3 <= 0 || currentTimeMillis - j3 <= FG_USAGE_MAX_AGE_MS) {
                j = j3;
            }
            if (j > j2 && j > 0) {
                fgUsage.kind = i;
                fgUsage.ts = j;
            } else if (j2 > 0) {
                fgUsage.kind = 1;
                fgUsage.pkg = str;
                fgUsage.ts = j2;
            }
            return fgUsage;
        } catch (Throwable th) {
            return fgUsage;
        }
    }

    private String shizukuDumpsysFg() {
        try {
            if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != 0) {
                return "";
            }
            long uptimeMillis = SystemClock.uptimeMillis();
            if (uptimeMillis - this.shizukuDumpsysAt < FG_SHIZUKU_CACHE_MS && this.shizukuDumpsysAt >= this.fgEventAt) {
                return this.shizukuDumpsysPkg;
            }
            this.shizukuDumpsysAt = uptimeMillis;
            String parseDumpsysWindow = parseDumpsysWindow(ShizukuActivation.runShell("dumpsys window windows 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp'", FG_UNKNOWN_AFTER_MS));
            this.shizukuDumpsysPkg = parseDumpsysWindow;
            return parseDumpsysWindow;
        } catch (Throwable th) {
            long uptimeMillis2 = SystemClock.uptimeMillis();
            if (!this.loggedShFgErr || uptimeMillis2 - this.shFgErrAt > 30000) {
                this.loggedShFgErr = true;
                this.shFgErrAt = uptimeMillis2;
                Diag.add("Shizuku dumpsys 前台查询失败 " + th.getClass().getSimpleName() + (th.getMessage() == null ? "" : ": " + th.getMessage()));
            }
            return "";
        }
    }

    private String parseDumpsysWindow(String str) {
        String str2 = "";
        if (str == null || str.length() == 0) {
            return "";
        }
        String str3 = "";
        for (String str4 : str.split("\\r?\\n")) {
            if (str4.contains("mCurrentFocus=")) {
                String pkgInDumpsysLine = pkgInDumpsysLine(str4);
                if (pkgInDumpsysLine.length() > 0) {
                    str2 = pkgInDumpsysLine;
                }
            } else if (str4.contains("mFocusedApp=")) {
                String pkgInDumpsysLine2 = pkgInDumpsysLine(str4);
                if (pkgInDumpsysLine2.length() > 0) {
                    str3 = pkgInDumpsysLine2;
                }
            }
        }
        return (str2.length() <= 0 || dumpsysNoise(str2)) ? (str3.length() <= 0 || dumpsysNoise(str3)) ? str2.length() > 0 ? str2 : str3 : str3 : str2;
    }

    private static String pkgInDumpsysLine(String str) {
        String str2 = "";
        if (str == null) {
            return "";
        }
        Matcher matcher = SHIZUKU_PKG_ACT.matcher(str);
        while (matcher.find()) {
            str2 = matcher.group(1);
        }
        return str2;
    }

    private boolean dumpsysNoise(String str) {
        if (str == null || str.length() == 0 || str.equals("android") || str.startsWith("com.android.systemui") || str.equals("com.android.permissioncontroller") || str.equals("com.google.android.permissioncontroller") || str.equals("com.android.packageinstaller") || str.equals("com.google.android.packageinstaller") || str.equals("com.android.certinstaller")) {
            return true;
        }
        String lowerCase = str.toLowerCase();
        return lowerCase.contains("inputmethod") || lowerCase.contains(".ime") || lowerCase.endsWith(".input") || lowerCase.startsWith("com.baidu.input") || lowerCase.startsWith("com.sohu.input") || lowerCase.startsWith("com.google.android.inputmethod");
    }

    private String shizukuFg() {
        try {
            if (!Shizuku.pingBinder()) return "";
            if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) return "";
            if (shFgGetTasks == null) {
                IBinder binder = SystemServiceHelper.getSystemService("activity");
                if (binder == null) return "";
                Class<?> stub = Class.forName("android.app.IActivityManager$Stub");
                Method asInterface = stub.getMethod("asInterface", IBinder.class);
                Object am = asInterface.invoke(null, new ShizukuBinderWrapper(binder));
                if (am == null) return "";
                Method m;
                try {
                    m = Class.forName("android.app.IActivityManager").getMethod("getTasks", int.class);
                } catch (Throwable t) {
                    m = am.getClass().getMethod("getTasks", int.class);
                }
                shFgAm = am;
                shFgGetTasks = m;
                Diag.add("Shizuku 前台查询已初始化");
            }
            Object raw = shFgGetTasks.invoke(shFgAm, 5);
            if (!(raw instanceof List)) return "";
            for (Object o : (List<?>) raw) {
                String pkg = null;
                try {
                    android.app.ActivityManager.RunningTaskInfo ti =
                            (android.app.ActivityManager.RunningTaskInfo) o;
                    if (ti.topActivity != null) pkg = ti.topActivity.getPackageName();
                } catch (Throwable ignored) {}
                if (pkg == null || pkg.length() == 0) continue;
                // 任务栈最上层是 SystemUI/系统界面时跳过；键流自己的任务则原样返回，
                // 让调用方按“键流主界面”处理，绝不再往下面翻到后台游戏。
                if (pkg.equals("android") || pkg.startsWith("com.android.systemui")) continue;
                return pkg;
            }
        } catch (Throwable t) {
            long now = SystemClock.uptimeMillis();
            if (!loggedShFgErr || now - shFgErrAt > 30000L) {
                loggedShFgErr = true;
                shFgErrAt = now;
                Diag.add("Shizuku 前台查询失败 " + t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : ": " + t.getMessage()));
            }
        }
        return "";
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Removed duplicated region for block: B:107:0x024b  */
    /* JADX WARN: Removed duplicated region for block: B:109:0x0254  */
    /* JADX WARN: Removed duplicated region for block: B:122:0x028d A[ADDED_TO_REGION] */
    /* JADX WARN: Removed duplicated region for block: B:124:0x0292  */
    /* JADX WARN: Removed duplicated region for block: B:169:0x0306  */
    /* JADX WARN: Removed duplicated region for block: B:189:0x031b  */
    /* JADX WARN: Removed duplicated region for block: B:217:0x0286  */
    /* JADX WARN: Removed duplicated region for block: B:218:0x01cf A[EXC_TOP_SPLITTER, SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:286:0x007e A[EXC_TOP_SPLITTER, SYNTHETIC] */
    /* JADX WARN: Unreachable blocks removed: 2, instructions: 3 */
    /* JADX WARN: Unreachable blocks removed: 2, instructions: 4 */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public void probeForeground() {
        if (destroyed || !userUnlocked()) return;
        refreshHomeIfStale();
        final long started = SystemClock.uptimeMillis();
        fgProbeAt = started;
        final String hint = fgEventPkg == null ? "" : fgEventPkg;
        final String hintClass = fgEventClass == null ? "" : fgEventClass;
        final int hintKind = fgEventKind;
        final int hintWin = fgEventWinId;
        final long hintAge = fgEventAt > 0 ? started - fgEventAt : -1L;

        String result = null;
        String source = "";
        String rootPkg = "";
        int rootWinId = -1;
        int totalApp = 0, nullRoot = 0;
        boolean sawSelf = false;

        // 1) Shizuku dumpsys window：已授权时作为最高优先级主通道。
        String sd = shizukuDumpsysFg();
        if (sd.length() > 0) {
            if (isHome(sd)) { result = ""; source = "shizuku-dumpsys-home"; }
            else if (isSelf(sd)) { sawSelf = true; result = ""; source = "shizuku-dumpsys-self"; }
            else if (!fgNoise(sd)) { result = sd; source = "shizuku-dumpsys"; }
        }

        List<AccessibilityWindowInfo> ws = null;
        if (result == null) {
            try { ws = getWindows(); } catch (Throwable ignored) {}
        }

        if (result == null && ws != null && !ws.isEmpty()) {
            List<AccessibilityWindowInfo> apps = new ArrayList<>();
            for (AccessibilityWindowInfo w : ws) {
                if (w == null) continue;
                int type;
                try { type = w.getType(); } catch (Throwable t) { continue; }
                if (type != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                totalApp++;
                apps.add(w);
            }
            if (!apps.isEmpty()) {
                int bestPrio = 2;
                for (AccessibilityWindowInfo w : apps) {
                    int p = fgWindowPriority(w);
                    if (p < bestPrio) bestPrio = p;
                }
                List<AccessibilityWindowInfo> tier = new ArrayList<>();
                for (AccessibilityWindowInfo w : apps) {
                    if (fgWindowPriority(w) == bestPrio) tier.add(w);
                }
                java.util.Collections.sort(tier, new java.util.Comparator<AccessibilityWindowInfo>() {
                    @Override public int compare(AccessibilityWindowInfo a, AccessibilityWindowInfo b) {
                        int la = fgWindowLayer(a), lb = fgWindowLayer(b);
                        return la == lb ? 0 : (la < lb ? 1 : -1);   // 图层高的在前
                    }
                });
                for (AccessibilityWindowInfo w : tier) {
                    int id;
                    try { id = w.getId(); } catch (Throwable t) { id = -1; }
                    String pkg = "";
                    // 事件线索只用于当前窗口列表里确实聚焦/活动的同一个窗口（窗口 ID 必须对得上）。
                    if (bestPrio <= 1 && hintKind == 1 && hintWin >= 0 && hintWin == id) {
                        pkg = hint;
                    }
                    if (pkg.length() == 0) pkg = knownFgWindow(id);
                    if (pkg.length() == 0) {
                        String rp = winPkg(w);
                        if (rp != null && rp.length() > 0) {
                            pkg = rp;
                        } else {
                            nullRoot++;
                        }
                    }
                    if (pkg.length() == 0) continue;
                    rememberFgWindow(id, pkg);
                    if (isHome(pkg)) {
                        result = "";
                        source = bestPrio == 0 ? "win-focused-home" : (bestPrio == 1 ? "win-active-home" : "win-home");
                        break;
                    }
                    if (isSelf(pkg)) {
                        sawSelf = true;
                        result = "";
                        source = bestPrio == 0 ? "win-focused-self" : "win-self";
                        break;
                    }
                    if (fgNoise(pkg)) continue;
                    result = pkg;
                    source = bestPrio == 0 ? "win-focused" : (bestPrio == 1 ? "win-active" : "win-top");
                    break;
                }
            }
        }

        // 2) 活动根节点兜底（窗口列表为空或拿不到时）。
        if (result == null) {
            try {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null) {
                    CharSequence p = root.getPackageName();
                    if (p != null) rootPkg = p.toString();
                    try { rootWinId = root.getWindowId(); } catch (Throwable ignored) {}
                    if (rootPkg.length() > 0) {
                        rememberFgWindow(rootWinId, rootPkg);
                        if (isHome(rootPkg)) { result = ""; source = "root-home"; }
                        else if (isSelf(rootPkg)) { sawSelf = true; result = ""; source = "root-self"; }
                        else if (!fgNoise(rootPkg)) { result = rootPkg; source = "root"; }
                    }
                }
            } catch (Throwable ignored) {}
        }

        // 3) Shizuku 任务栈：只在前面没有活动结果时调用；自己/桌面都算明确结果。
        if (result == null) {
            String s = shizukuFg();
            if (s.length() > 0) {
                if (isHome(s)) { result = ""; source = "shizuku-home"; }
                else if (isSelf(s)) { result = ""; source = "shizuku-self"; }
                else if (!fgNoise(s)) { result = s; source = "shizuku"; }
            }
        }

        // 4) 事件线索兜底：窗口必须还存在且聚焦/活动，或与活动根节点是同一个窗口。
        if (result == null && hintKind != 0) {
            boolean sameWindow = false, pos = false;
            if (ws != null) {
                for (AccessibilityWindowInfo w : ws) {
                    if (w == null) continue;
                    int id;
                    try { id = w.getId(); } catch (Throwable t) { continue; }
                    if (id != hintWin) continue;
                    try {
                        if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) break;
                        pos = w.isFocused() || w.isActive();
                        sameWindow = true;
                    } catch (Throwable ignored) {}
                    break;
                }
            }
            boolean valid = sameWindow && pos;
            boolean sameRoot = rootWinId >= 0 && rootWinId == hintWin;
            if (!valid && sameRoot) {
                if (hintKind == 1 && hint.length() > 0 && hint.equals(rootPkg)) valid = true;
                else if (hintKind == 2 && isHome(rootPkg)) valid = true;
                else if (hintKind == 3 && isSelf(rootPkg)) valid = true;
            }
            if (valid) {
                if (hintKind == 1) { result = hint; source = "hint"; }
                else if (hintKind == 2) { result = ""; source = "hint-home"; }
                else { result = ""; source = "hint-self"; }
            }
        }

        // 5) UsageStats：需授权；缓存为空或这条前台事件比当前结果更新时兜底。
        if (result == null) {
            FgUsage u = usageFg();
            if (u.kind != 0) {
                boolean cacheEmpty = lastPkg == null || lastPkg.length() == 0;
                if (cacheEmpty || u.ts > lastPkgWall) {
                    if (u.kind == 1 && u.pkg.length() > 0 && !fgNoise(u.pkg)) { result = u.pkg; source = "usage"; }
                    else if (u.kind == 2) { result = ""; source = "usage-home"; }
                    else if (u.kind == 3) { result = ""; source = "usage-self"; }
                }
            }
        }

        final long elapsed = SystemClock.uptimeMillis() - started;
        final String finalResult = result;
        final String finalSource = source;
        final String finalRoot = rootPkg;
        final String finalHint = hint;
        final String finalHintClass = hintClass;
        final int finalTotalApp = totalApp, finalNullRoot = nullRoot;
        final boolean finalSawSelf = sawSelf;
        final long finalEventAge = hintAge;
        fgProbeAt = SystemClock.uptimeMillis();
        fgProbeMs = elapsed;
        fgWinCount = finalTotalApp;
        fgWinNullRoot = finalNullRoot;
        fgSource = finalSource;

        h.post(new Runnable() {
            @Override public void run() {
                if (destroyed || I != MapService.this) return;
                if (finalResult == null) {
                    scheduleFgRetry();
                    long now = SystemClock.uptimeMillis();
                    if (fgUnknownSince == 0) fgUnknownSince = now;
                    if (now - fgUnknownSince >= FG_UNKNOWN_AFTER_MS) {
                        applyForegroundUnknown("resolve", elapsed);
                    } else if (now - fgUnknownLogAt > FG_UNKNOWN_LOG_MS) {
                        fgUnknownLogAt = now;
                        Diag.add("[ForegroundResolve] 暂未取到，抖动窗口内保留 "
                                + (lastPkg == null || lastPkg.length() == 0 ? "空" : lastPkg)
                                + "（" + elapsed + "ms · 窗口 " + finalTotalApp + "/空根 " + finalNullRoot
                                + " · 根=" + (finalRoot.length() == 0 ? "空" : finalRoot)
                                + " · 自己=" + finalSawSelf
                                + (finalHint.length() > 0 ? " · 事件=" + finalHint + "/" + finalHintClass : "")
                                + (finalEventAge >= 0 ? "（" + finalEventAge + "ms前）" : "")
                                + " · Usage=" + (FgAccess.usageAccess(MapService.this) ? "可用" : "无")
                                + " · Shizuku=" + (Shizuku.pingBinder() ? "可用" : "无")
                                + "）");
                    }
                    return;
                }
                applyForegroundResult(finalResult, finalSource, elapsed);
            }
        });
    }

    @Override // android.accessibilityservice.AccessibilityService
    public void onAccessibilityEvent(AccessibilityEvent accessibilityEvent) {
        String charSequence;
        int i;
        int i2;
        if (accessibilityEvent == null) {
            return;
        }
        int eventType = accessibilityEvent.getEventType();
        if ((eventType == 32 || eventType == 4194304) && userUnlocked()) {
            resetFgRetry();
            if (eventType == 4194304) {
                this.shizukuDumpsysAt = 0L;
                requestForegroundRefresh("windows", FG_DEBOUNCE_MS);
                return;
            }
            CharSequence packageName = accessibilityEvent.getPackageName();
            if (packageName == null || (charSequence = packageName.toString()) == null || charSequence.length() == 0) {
                return;
            }
            CharSequence className = accessibilityEvent.getClassName();
            String str = "";
            String charSequence2 = className == null ? "" : className.toString();
            if (!charSequence.equals(this.fgLoggedPkg)) {
                this.fgLoggedPkg = charSequence;
                Diag.add("[FgEvent] " + charSequence + " · " + (charSequence2.length() > 44 ? charSequence2.substring(0, 44) : charSequence2));
            }
            try {
                i = accessibilityEvent.getWindowId();
            } catch (Throwable th) {
                i = JOY_ID;
            }
            long uptimeMillis = SystemClock.uptimeMillis();
            if (isHome(charSequence)) {
                i2 = 2;
            } else if (isSelf(charSequence)) {
                if (!charSequence2.contains("Activity")) {
                    requestForegroundRefresh("event-self", FG_DEBOUNCE_MS);
                    return;
                }
                i2 = 3;
            } else if (fgNoise(charSequence)) {
                requestForegroundRefresh("event-noise", FG_DEBOUNCE_MS);
                return;
            } else {
                str = charSequence;
                i2 = 1;
            }
            this.fgEventKind = i2;
            this.fgEventPkg = str;
            this.fgEventClass = charSequence2;
            this.fgEventWinId = i;
            this.fgEventAt = uptimeMillis;
            requestForegroundRefresh("event", FG_DEBOUNCE_MS);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyForegroundResult(String str, String str2, long j) {
        if (this.destroyed || I != this) {
            return;
        }
        this.fgUnknown = false;
        this.fgUnknownSince = 0L;
        if (str == null) {
            str = "";
        }
        boolean equals = str.equals(this.lastPkg != null ? this.lastPkg : "");
        this.lastPkg = str;
        this.lastPkgWall = System.currentTimeMillis();
        Diag.lastFg = str.length() == 0 ? "—" : str;
        resetFgRetry();
        if (equals) {
            return;
        }
        Diag.add("[ForegroundResolve] " + str2 + " → " + (str.length() == 0 ? "空" : str) + "（" + j + "ms）");
        if (str.length() > 0) {
            try {
                Life.targetForeground(this, str);
            } catch (Throwable th) {
            }
        }
        if (OverlayService.I != null) {
            try {
                OverlayService.I.onForegroundMaybeChanged(str);
            } catch (Throwable th2) {
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyForegroundUnknown(String str, long j) {
        if (this.destroyed || I != this) {
            return;
        }
        this.fgUnknown = true;
        if ((this.lastPkg == null ? "" : this.lastPkg).equals(FG_UNKNOWN_MAP)) {
            return;
        }
        this.lastPkg = FG_UNKNOWN_MAP;
        this.lastPkgWall = System.currentTimeMillis();
        Diag.lastFg = "?";
        Diag.add("[ForegroundResolve] UNKNOWN（" + str + "）→ 禁用前台映射，回退「全部应用」默认（" + j + "ms）");
        if (OverlayService.I != null) {
            try {
                OverlayService.I.onForegroundMaybeChanged("");
            } catch (Throwable th) {
            }
        }
    }

    boolean noisePkg(String str) {
        if (str == null || str.length() == 0 || str.equals(getPackageName()) || str.equals("android") || str.startsWith("com.android.systemui")) {
            return true;
        }
        return false;
    }

    private boolean hasConfig(String str) {
        if (str == null || str.length() == 0) {
            return false;
        }
        Iterator<MapItem> it = this.items.iterator();
        while (it.hasNext()) {
            if (it.next().matches(str)) {
                return true;
            }
        }
        return Cfg.knownPkgs(this).contains(str);
    }

    private String resolveHomePkg() {
        try {
            ResolveInfo resolveActivity = getPackageManager().resolveActivity(new Intent("android.intent.action.MAIN").addCategory("android.intent.category.HOME"), 65536);
            return (resolveActivity == null || resolveActivity.activityInfo == null) ? "" : resolveActivity.activityInfo.packageName;
        } catch (Throwable th) {
            return "";
        }
    }

    private String homePackage() {
        if (this.homePkg != null) {
            return this.homePkg;
        }
        this.homePkg = resolveHomePkg();
        this.homeResolvedAt = SystemClock.uptimeMillis();
        if (this.homePkg == null) {
            this.homePkg = "";
        }
        return this.homePkg;
    }

    private void refreshHomeIfStale() {
        long uptimeMillis = SystemClock.uptimeMillis();
        if (uptimeMillis - this.homeResolvedAt < FG_USAGE_MAX_AGE_MS) {
            return;
        }
        this.homeResolvedAt = uptimeMillis;
        String resolveHomePkg = resolveHomePkg();
        if (resolveHomePkg.length() > 0) {
            this.homePkg = resolveHomePkg;
        }
    }

    private boolean isSelf(String str) {
        return str != null && str.equals(getPackageName());
    }

    private boolean isHome(String str) {
        if (str == null || str.length() == 0) {
            return false;
        }
        String homePackage = homePackage();
        return homePackage.length() > 0 && homePackage.equals(str);
    }

    public String foreground() {
        long uptimeMillis = SystemClock.uptimeMillis();
        if (!this.fgRunning && uptimeMillis - this.fgProbeAt > FG_STALE_MS && uptimeMillis - this.fgScheduledAt > 1000) {
            requestForegroundRefresh("read-stale", 0L);
        }
        String str = this.lastPkg;
        return str == null ? "" : str;
    }

    public static void refreshForeground(String str) {
        MapService mapService = I;
        if (mapService == null) {
            return;
        }
        mapService.shizukuDumpsysAt = 0L;
        try {
            mapService.requestForegroundRefresh(str, 0L);
        } catch (Throwable th) {
        }
    }

    public static void refreshForegroundLater(String str, long j) {
        MapService mapService = I;
        if (mapService == null) {
            return;
        }
        mapService.shizukuDumpsysAt = 0L;
        try {
            mapService.requestForegroundRefresh(str, Math.max(0L, j));
        } catch (Throwable th) {
        }
    }

    public static String fgStatic() {
        MapService mapService = I;
        if (mapService == null) {
            return "";
        }
        try {
            String foreground = mapService.foreground();
            return FG_UNKNOWN_MAP.equals(foreground) ? "" : foreground;
        } catch (Throwable th) {
            return "";
        }
    }

    private MapItem resolve(int i, String str) {
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            return null;
        }
        for (MapItem mapItem : this.items) {
            if (!mapItem.hasCombo() && mapItem.keyCode == i && Cfg.active(mapItem, this, str)) {
                return mapItem;
            }
        }
        return null;
    }

    private boolean captureOwnerAlive() {
        if (getPackageName().equals(this.lastPkg == null ? "" : this.lastPkg)) {
            return true;
        }
        OverlayService overlayService = OverlayService.I;
        return overlayService != null && overlayService.uiShowing();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void dropOrphanCapture() {
        if ((capture != null || liveCapture != null) && !captureOwnerAlive()) {
            Diag.add("捕获来源界面已关闭，丢弃捕获状态，恢复正常按键映射");
            capture = null;
            liveCapture = null;
        }
    }

    @Override // android.accessibilityservice.AccessibilityService
    protected boolean onKeyEvent(KeyEvent keyEvent) {
        MapItem viewItem;
        int i;
        int i2;
        int dirFor;
        if (keyEvent == null) {
            return false;
        }
        if (keyEvent.getAction() == 0) {
            dropOrphanCapture();
        }
        if (keyEvent.getAction() == 0) {
            noteKeyDevice(keyEvent);
        }
        int keyCode = keyEvent.getKeyCode();
        int action = keyEvent.getAction();
        long uptimeMillis = SystemClock.uptimeMillis();
        MapItem mapItem = null;
        if (action == 0) {
            this.lastKeyAt = uptimeMillis;
            Long l = this.keyDown.get(Integer.valueOf(keyCode));
            this.keyDown.put(Integer.valueOf(keyCode), Long.valueOf(uptimeMillis));
            KeyCapture keyCapture = capture;
            if (keyCapture != null && keyEvent.getRepeatCount() == 0) {
                capture = null;
                try {
                    keyCapture.onCaptured(keyCode);
                } catch (Throwable th) {
                }
                return true;
            }
            KeyCapture keyCapture2 = liveCapture;
            if (keyCapture2 != null && keyEvent.getRepeatCount() == 0) {
                try {
                    keyCapture2.onCaptured(keyCode);
                } catch (Throwable th2) {
                }
                return true;
            }
            Diag.key(keyCode, "");
            if (keyCode == Cfg.resetKey(this) && keyEvent.getRepeatCount() == 0) {
                Diag.add("复位热键");
                releaseAll();
                Notif.toast(this, "已复位：松开全部");
                return true;
            }
            if (keyEvent.getRepeatCount() > 0) {
                return this.down.containsKey(Integer.valueOf(keyCode)) || resolve(keyCode, foreground()) != null;
            }
            String foreground = foreground();
            if (hotkeyDown(keyCode, foreground, uptimeMillis)) {
                return true;
            }
            this.curFg = foreground;
            if (comboDown(keyCode, foreground)) {
                return true;
            }
            MapItem resolve = resolve(keyCode, foreground);
            if (resolve != null && lastKeyDeviceName != null && lastKeyDeviceName.length() > 0 && (resolve.deviceName == null || resolve.deviceName.length() == 0 || (lastKeyDeviceIsMouse && !lastKeyDeviceName.equals(resolve.deviceName)))) {
                resolve.deviceId = lastKeyDeviceId;
                resolve.deviceName = lastKeyDeviceName;
                resolve.deviceIsMouse = lastKeyDeviceIsMouse;
                try {
                    Cfg.upsert(this, resolve);
                } catch (Throwable th3) {
                }
            }
            MapItem viewItem2 = viewItem();
            MapItem wheelItem = wheelItem();
            if (viewItem2 == null || (i = viewItem2.dirFor(keyCode)) <= 0) {
                i = 0;
                i2 = 0;
            } else {
                i2 = 1;
            }
            if (i == 0 && wheelItem != null && (dirFor = wheelItem.dirFor(keyCode)) > 0) {
                i2 = 0;
                i = dirFor;
            }
            if (i == 0 && resolve != null && resolve.dir > 0) {
                i = resolve.dir;
                i2 = 0;
            }
            if (i == 0 && resolve == null) {
                return false;
            }
            if (this.down.containsKey(Integer.valueOf(keyCode))) {
                if (Cfg.debounceOn(this) && l != null && uptimeMillis - l.longValue() < Cfg.debounceMs(this)) {
                    Diag.add("防抖：忽略重复按下 " + Keys.name(keyCode));
                    return true;
                }
                Diag.add("重复按下 " + Keys.name(keyCode) + "，上一步的抬手可能丢了");
            }
            if (i > 0) {
                if (resolve == null) {
                    resolve = new MapItem();
                    resolve.keyCode = keyCode;
                    resolve.dir = i;
                    resolve.enabled = true;
                }
                this.down.put(Integer.valueOf(keyCode), resolve);
                Diag.downs++;
                this.dirSrc = i2;
                (i2 == 1 ? this.vDirItems : this.dirItems)[i] = resolve;
                if (i2 == 1) {
                    for (int i3 = 1; i3 <= 4; i3++) {
                        if (this.dirItems[i3] != null && this.dirItems[i3].keyCode == keyCode) {
                            this.dirItems[i3] = null;
                        }
                    }
                }
                this.dirSrcOf.put(Integer.valueOf(keyCode), Integer.valueOf(i2));
                if (Cfg.antiOn(this)) {
                    this.activeSrc = i2;
                }
                applyDirs();
                return true;
            }
            this.down.put(Integer.valueOf(keyCode), resolve);
            Diag.downs++;
            if (resolve.trigHold > 0) {
                scheduleTrigger(keyCode, resolve);
            } else {
                fire(resolve);
            }
            return true;
        }
        if (action != 1) {
            return false;
        }
        this.keyDown.remove(Integer.valueOf(keyCode));
        cancelTrigger(keyCode);
        cancelHotkeyHold(keyCode);
        comboUp(keyCode);
        MapItem remove = this.down.remove(Integer.valueOf(keyCode));
        if (remove == null) {
            return false;
        }
        Diag.ups++;
        stopRepeat(remove.id);
        Integer remove2 = this.dirSrcOf.remove(Integer.valueOf(keyCode));
        int i4 = remove.dir;
        if (i4 == 0 && remove2 != null && (viewItem = viewItem()) != null) {
            i4 = viewItem.dirFor(keyCode);
        }
        if (i4 > 0) {
            MapItem[] mapItemArr = (remove2 == null || remove2.intValue() != 1) ? this.dirItems : this.vDirItems;
            MapItem[] mapItemArr2 = mapItemArr == this.vDirItems ? this.dirItems : this.vDirItems;
            for (MapItem mapItem2 : this.down.values()) {
                if (mapItem2.dir == i4) {
                    mapItem = mapItem2;
                }
            }
            mapItemArr[i4] = mapItem;
            if (Cfg.antiOn(this) && !hasDir(mapItemArr) && hasDir(mapItemArr2)) {
                this.activeSrc = mapItemArr != this.vDirItems ? 1 : 0;
            }
            applyDirs();
        } else if (remove.mode == 1 && this.inj != null) {
            this.inj.release(remove.id);
        }
        return true;
    }

    private int px(MapItem mapItem) {
        return mapItem.x + Cfg.offsetX(this) + mapItem.ox;
    }

    private int py(MapItem mapItem) {
        return mapItem.y + Cfg.offsetY(this) + mapItem.oy;
    }

    private MapItem usable(MapItem mapItem) {
        if (mapItem != null && mapItem.positioned() && mapItem.enabled) {
            return mapItem;
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int[] wheelCenter() {
        String str = this.curFg;
        if (str == null || str.length() == 0) {
            str = this.lastPkg;
        }
        if (str == null || str.length() == 0) {
            try {
                str = foreground();
            } catch (Throwable th) {
            }
        }
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            return null;
        }
        for (MapItem mapItem : this.items) {
            if (mapItem.kind == 2 && mapItem.positioned() && Cfg.active(mapItem, this, str)) {
                return new int[]{mapItem.x + Cfg.offsetX(this) + mapItem.ox, mapItem.y + Cfg.offsetY(this) + mapItem.oy};
            }
        }
        return null;
    }

    private int dirCenterX(MapItem mapItem, MapItem mapItem2, MapItem mapItem3, MapItem mapItem4) {
        int i;
        int i2;
        if (mapItem3 != null && mapItem4 != null) {
            return (px(mapItem3) + px(mapItem4)) / 2;
        }
        if (mapItem3 != null) {
            return px(mapItem3);
        }
        if (mapItem4 != null) {
            return px(mapItem4);
        }
        if (mapItem != null) {
            i = px(mapItem) + 0;
            i2 = 1;
        } else {
            i = 0;
            i2 = 0;
        }
        if (mapItem2 != null) {
            i += px(mapItem2);
            i2++;
        }
        if (i2 == 0) {
            return 0;
        }
        return i / i2;
    }

    private int dirCenterY(MapItem mapItem, MapItem mapItem2, MapItem mapItem3, MapItem mapItem4) {
        int i;
        int i2;
        if (mapItem != null && mapItem2 != null) {
            return (py(mapItem) + py(mapItem2)) / 2;
        }
        if (mapItem != null) {
            return py(mapItem);
        }
        if (mapItem2 != null) {
            return py(mapItem2);
        }
        if (mapItem3 != null) {
            i = py(mapItem3) + 0;
            i2 = 1;
        } else {
            i = 0;
            i2 = 0;
        }
        if (mapItem4 != null) {
            i += py(mapItem4);
            i2++;
        }
        if (i2 == 0) {
            return 0;
        }
        return i / i2;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int[] viewKeysDir(MapItem mapItem) {
        if (mapItem == null) {
            return null;
        }
        int i = mapItem.ku;
        int i2 = JOY_ID;
        int i3 = (i < 0 || !this.keyDown.containsKey(Integer.valueOf(mapItem.ku))) ? 0 : JOY_ID;
        if (mapItem.kd >= 0 && this.keyDown.containsKey(Integer.valueOf(mapItem.kd))) {
            i3++;
        }
        if (mapItem.kl < 0 || !this.keyDown.containsKey(Integer.valueOf(mapItem.kl))) {
            i2 = 0;
        }
        if (mapItem.kr >= 0 && this.keyDown.containsKey(Integer.valueOf(mapItem.kr))) {
            i2++;
        }
        if (i2 == 0 && i3 == 0) {
            return null;
        }
        return new int[]{i2, i3};
    }

    private void startViewLoop() {
        this.h.removeCallbacks(this.viewTick);
        this.h.post(this.viewTick);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int viewStepPx(MapItem mapItem) {
        return Math.max(3, Math.round((Math.max(1, mapItem.vspeed) * 20) / 1000.0f));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void stopView() {
        this.h.removeCallbacks(this.viewTick);
        if (this.viewDown && this.inj != null) {
            this.inj.release(VIEW_ID);
        }
        this.viewDown = false;
        this.lastViewX = Integer.MIN_VALUE;
        this.lastViewY = Integer.MIN_VALUE;
    }

    private MapItem wheelItem() {
        String str = this.curFg;
        if (str == null || str.length() == 0) {
            str = this.lastPkg;
        }
        if (str == null || str.length() == 0) {
            try {
                str = foreground();
            } catch (Throwable th) {
            }
        }
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            return null;
        }
        for (MapItem mapItem : this.items) {
            if (mapItem.kind == 2 && mapItem.enabled && mapItem.positioned() && Cfg.active(mapItem, this, str)) {
                return mapItem;
            }
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public MapItem viewItem() {
        String str = this.curFg;
        if (str == null || str.length() == 0) {
            str = this.lastPkg;
        }
        if (str == null || str.length() == 0) {
            try {
                str = foreground();
            } catch (Throwable th) {
            }
        }
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            return null;
        }
        for (MapItem mapItem : this.items) {
            if (mapItem.kind == 3 && mapItem.enabled && Cfg.active(mapItem, this, str)) {
                return mapItem;
            }
        }
        return null;
    }

    private boolean hasDir(MapItem[] mapItemArr) {
        for (int i = 1; i < mapItemArr.length; i++) {
            if (mapItemArr[i] != null) {
                return true;
            }
        }
        return false;
    }

    private boolean sourceHeld(MapItem mapItem) {
        if (mapItem == null) {
            return false;
        }
        for (int i = 1; i <= 4; i++) {
            int dirKey = mapItem.dirKey(i);
            if (dirKey >= 0 && this.down.containsKey(Integer.valueOf(dirKey))) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean otherFingersHeld() {
        if (this.inj == null) {
            return false;
        }
        List<Integer> heldIds = this.inj.heldIds();
        for (int i = 0; i < heldIds.size(); i++) {
            Integer num = heldIds.get(i);
            if (num != null && num.intValue() != MOUSE_ID) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int[] clampInCircle(int i, int i2, int i3, int i4, int i5) {
        float f = i3 - i;
        float f2 = i4 - i2;
        float hypot = (float) Math.hypot(f, f2);
        float f3 = i5;
        if (hypot <= f3 || hypot < 0.001f) {
            return new int[]{i3, i4};
        }
        float f4 = (f3 * 0.92f) / hypot;
        return new int[]{Math.round(i + (f * f4)), Math.round(i2 + (f2 * f4))};
    }

    public void mousePan(float f, float f2) {
        this.lastMouseEventAt = SystemClock.uptimeMillis();
        this.accX += f;
        this.accY += f2;
        this.idleRetry = 0;
        this.h.removeCallbacks(this.mouseIdle);
        this.h.postDelayed(this.mouseIdle, 250L);
        if (!this.flushQueued) {
            this.flushQueued = true;
            this.mouseFlushPending = true;
            this.h.postDelayed(this.mouseFlush, 16L);
        }
    }

    public MapItem mouseView() {
        String str = this.curFg;
        if (str == null || str.length() == 0) {
            str = this.lastPkg;
        }
        if (str == null || str.length() == 0) {
            try {
                str = foreground();
            } catch (Throwable th) {
            }
        }
        MapItem mapItem = null;
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            return null;
        }
        for (MapItem mapItem2 : this.items) {
            if (mapItem2.kind == 3 && mapItem2.enabled && mapItem2.vinput == 1 && mapItem2.matches(str)) {
                if (Cfg.active(mapItem2, this, str)) {
                    return mapItem2;
                }
                if (mapItem == null) {
                    mapItem = mapItem2;
                }
            }
        }
        return mapItem;
    }

    private boolean dirOn(int i) {
        MapItem mapItem = this.dirItems[i];
        return mapItem != null && mapItem.enabled;
    }

    private int[] viewWrap(int i, int i2) {
        if (this.inj == null) {
            return null;
        }
        int viewCx = Cfg.viewCx(this);
        int viewCy = Cfg.viewCy(this);
        if (viewCx < 0 || viewCy < 0) {
            viewCx = this.viewCx;
            viewCy = this.viewCy;
        }
        if (viewCx <= 0 && viewCy <= 0) {
            return null;
        }
        int min = Math.min(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        int vr = Cfg.viewRangePct(this);
        int i3 = (int) (vr > 0 ? ((float) (min * vr)) / 100.0f : ((float) min) * 0.45f);
        if (i3 <= 0) {
            return null;
        }
        float f = i - viewCx;
        float f2 = i2 - viewCy;
        float hypot = (float) Math.hypot(f, f2);
        float f3 = i3;
        if (hypot <= f3) {
            return null;
        }
        return new int[]{Math.round(viewCx - (((f / hypot) * f3) * 0.92f)), Math.round(viewCy - (((f2 / hypot) * f3) * 0.92f))};
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int[] viewCenter(MapItem mapItem) {
        int viewCx = Cfg.viewCx(this);
        int viewCy = Cfg.viewCy(this);
        if (viewCx >= 0 && viewCy >= 0) {
            return new int[]{viewCx, viewCy};
        }
        if (mapItem != null && mapItem.positioned()) {
            return new int[]{mapItem.x + Cfg.offsetX(this) + mapItem.ox, mapItem.y + Cfg.offsetY(this) + mapItem.oy};
        }
        return new int[]{getResources().getDisplayMetrics().widthPixels / 2, getResources().getDisplayMetrics().heightPixels / 2};
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void viewAdvance(int i, int i2) {
        if (this.inj == null || !this.viewDown) {
            return;
        }
        int[] viewWrap = viewWrap(i, i2);
        if (viewWrap != null) {
            this.inj.rebase(VIEW_ID, viewWrap[0], viewWrap[1]);
            this.lastViewX = viewWrap[0];
            this.lastViewY = viewWrap[1];
            Diag.add("键盘滑动越界，绕到对面 " + viewWrap[0] + "," + viewWrap[1]);
            return;
        }
        this.inj.move(VIEW_ID, i, i2, 20);
        this.lastViewX = i;
        this.lastViewY = i2;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean anyDirKeyDown() {
        for (int i = 1; i <= 4; i++) {
            MapItem mapItem = this.dirItems[i];
            if (mapItem != null && this.keyDown.containsKey(Integer.valueOf(mapItem.keyCode))) {
                return true;
            }
            MapItem mapItem2 = this.vDirItems[i];
            if (mapItem2 != null && this.keyDown.containsKey(Integer.valueOf(mapItem2.keyCode))) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyDirs() {
        int dirCenterY;
        int i;
        int i2;
        int i3;
        int i4;
        int i5;
        if (this.inj == null) {
            return;
        }
        boolean antiOn = Cfg.antiOn(this);
        MapItem viewItem = viewItem();
        if (viewItem != null && viewItem.vinput == 0 && viewKeysDir(viewItem) != null) {
            startViewLoop();
        }
        if (antiOn && this.activeSrc == 1) {
            if (this.joyDown && !this.zeroPending) {
                this.zeroPending = true;
                this.h.postDelayed(this.zeroRelease, 55L);
                return;
            }
            return;
        }
        MapItem[] mapItemArr = this.dirItems;
        int i6 = 1;
        while (true) {
            if (i6 > 4) {
                break;
            }
            MapItem mapItem = mapItemArr[i6];
            boolean z = mapItem != null && this.keyDown.containsKey(Integer.valueOf(mapItem.keyCode));
            if (z != this.dirPhys[i6]) {
                this.dirPhys[i6] = z;
                this.dirGen++;
                if (z) {
                    this.pressedKeys[i6] = mapItem.keyCode;
                    Diag.add("keyDown " + DIR_NAME[i6] + " gen=" + this.dirGen + " 键=" + mapItem.keyCode);
                } else {
                    int i7 = this.pressedKeys[i6];
                    this.pressedKeys[i6] = 0;
                    Diag.add("keyUp " + DIR_NAME[i6] + " gen=" + this.dirGen + " 键=" + i7);
                }
            }
            i6++;
        }
        MapItem usable = this.dirPhys[1] ? usable(mapItemArr[1]) : null;
        MapItem usable2 = this.dirPhys[2] ? usable(mapItemArr[2]) : null;
        MapItem usable3 = this.dirPhys[3] ? usable(mapItemArr[3]) : null;
        MapItem usable4 = this.dirPhys[4] ? usable(mapItemArr[4]) : null;
        int i8 = (this.dirPhys[4] ? 1 : 0) - (this.dirPhys[3] ? 1 : 0);
        int i9 = (this.dirPhys[2] ? 1 : 0) - (this.dirPhys[1] ? 1 : 0);
        String str = i8 + "," + i9 + "," + this.joyDown + "," + this.zeroPending + "," + this.dirGen + this.dirPhys[1] + this.dirPhys[2] + this.dirPhys[3] + this.dirPhys[4];
        if (!str.equals(this.lastDirSig)) {
            this.lastDirSig = str;
            Diag.add("方向 dx=" + i8 + " dy=" + i9 + " 上下左右=" + this.dirPhys[1] + this.dirPhys[2] + this.dirPhys[3] + this.dirPhys[4] + " gen=" + this.dirGen + " joyDown=" + this.joyDown + " 待松=" + this.zeroPending + " 按着=" + this.keyDown.keySet());
        }
        if (i8 == 0 && i9 == 0) {
            if (this.joyDown && anyDirKeyDown()) {
                this.zeroPending = false;
                this.h.removeCallbacks(this.zeroRelease);
                int[] wheelCenter = wheelCenter();
                int i10 = wheelCenter != null ? wheelCenter[0] : this.joyCx;
                int i11 = wheelCenter != null ? wheelCenter[1] : this.joyCy;
                if (i10 != Integer.MIN_VALUE) {
                    if (this.lastJoyX != i10 || this.lastJoyY != i11) {
                        this.inj.move(JOY_ID, i10, i11, 40);
                        this.lastJoyX = i10;
                        this.lastJoyY = i11;
                        return;
                    }
                    return;
                }
                return;
            }
            if (this.joyDown && !this.zeroPending) {
                this.zeroPending = true;
                this.h.postDelayed(this.zeroRelease, 55L);
                return;
            }
            return;
        }
        if (this.zeroPending) {
            this.zeroPending = false;
            this.h.removeCallbacks(this.zeroRelease);
        }
        int[] wheelCenter2 = wheelCenter();
        if (wheelCenter2 != null) {
            int i12 = wheelCenter2[0];
            dirCenterY = wheelCenter2[1];
            i = i12;
        } else {
            int dirCenterX = dirCenterX(usable, usable2, usable3, usable4);
            dirCenterY = dirCenterY(usable, usable2, usable3, usable4);
            i = dirCenterX;
        }
        MapItem wheelItem = wheelItem();
        int wheelRadiusPx = wheelItem != null ? wheelItem.wheelRadiusPx() : 170;
        int px = usable3 != null ? px(usable3) : i - wheelRadiusPx;
        int px2 = usable4 != null ? px(usable4) : i + wheelRadiusPx;
        int py = usable != null ? py(usable) : dirCenterY - wheelRadiusPx;
        int py2 = usable2 != null ? py(usable2) : wheelRadiusPx + dirCenterY;
        if (i8 != 0 && i9 != 0) {
            if (i8 >= 0) {
                px = px2;
            }
            if (i9 >= 0) {
                py = py2;
            }
            i3 = px;
            i2 = py;
        } else if (i8 != 0) {
            if (i8 >= 0) {
                px = px2;
            }
            i3 = px;
            i2 = dirCenterY;
        } else {
            if (i9 >= 0) {
                py = py2;
            }
            i2 = py;
            i3 = i;
        }
        if (!this.joyDown) {
            int i13 = i;
            int[] startPoint = startPoint(i3, i2, i, dirCenterY, i8, i9);
            this.inj.setPivot(i13, dirCenterY);
            if (this.inj.holdPath(JOY_ID, startPoint[0], startPoint[1], i3, i2, 24)) {
                this.joyDown = true;
                this.joyCx = i13;
                this.joyCy = dirCenterY;
                this.lastJoyX = i3;
                this.lastJoyY = i2;
                return;
            }
            if (this.inj.hold(JOY_ID, i3, i2)) {
                this.inj.setPivot(startPoint[0], startPoint[1]);
                this.joyDown = true;
                this.lastJoyX = i3;
                this.lastJoyY = i2;
                return;
            }
            this.inj.clearPivot();
            return;
        }
        int i14 = i;
        if (this.lastJoyX == Integer.MIN_VALUE) {
            this.inj.move(JOY_ID, i3, i2, 30);
            this.lastJoyX = i3;
            this.lastJoyY = i2;
            return;
        }
        if (i3 == this.lastJoyX && i2 == this.lastJoyY) {
            return;
        }
        double atan2 = Math.atan2(this.lastJoyY - dirCenterY, this.lastJoyX - i14);
        double d = i2 - dirCenterY;
        int i15 = i2;
        double d2 = i3 - i14;
        double atan22 = Math.atan2(d, d2) - atan2;
        while (atan22 > 3.141592653589793d) {
            atan22 -= 6.283185307179586d;
        }
        while (atan22 < -3.141592653589793d) {
            atan22 += 6.283185307179586d;
        }
        if (Math.abs(atan22) < 0.03d) {
            i4 = i3;
            i5 = i15;
        } else {
            if (Math.abs(atan22) <= Math.toRadians(140.0d)) {
                int i16 = i3;
                int ceil = (int) Math.ceil(Math.abs(atan22) / 0.12d);
                int i17 = ceil >= 4 ? ceil : 4;
                if (i17 > 18) {
                    i17 = 18;
                }
                int max = (int) Math.max(35.0d, Math.min(100.0d, Math.abs(atan22) * 60.0d));
                float hypot = (float) Math.hypot(this.lastJoyX - i14, this.lastJoyY - dirCenterY);
                float hypot2 = (float) Math.hypot(d2, d);
                int[] iArr = new int[i17];
                int[] iArr2 = new int[i17];
                int i18 = 1;
                while (i18 <= i17) {
                    int i19 = i18;
                    double d3 = atan2 + ((i18 * atan22) / i17);
                    float f = (((hypot2 - hypot) * i19) / i17) + hypot;
                    int i20 = i19 + JOY_ID;
                    iArr[i20] = Math.round(((float) Math.cos(d3)) * f) + i14;
                    iArr2[i20] = Math.round(((float) Math.sin(d3)) * f) + dirCenterY;
                    i18 = i19 + 1;
                    hypot = hypot;
                    hypot2 = hypot2;
                }
                int i21 = i17 - 1;
                iArr[i21] = i16;
                iArr2[i21] = i15;
                this.inj.movePath(JOY_ID, iArr, iArr2, max);
                this.lastJoyX = i16;
                this.lastJoyY = i15;
                return;
            }
            i4 = i3;
            i5 = i15;
        }
        this.inj.move(JOY_ID, i4, i5, Math.abs(atan22) > Math.toRadians(140.0d) ? 70 : 30);
        this.lastJoyX = i4;
        this.lastJoyY = i5;
    }

    private int[] startPoint(int i, int i2, int i3, int i4, int i5, int i6) {
        double hypot = Math.hypot(i - i3, i2 - i4);
        if (hypot >= 16.0d && hypot <= 220.0d) {
            return new int[]{i3, i4};
        }
        if (hypot <= 220.0d) {
            return i6 < 0 ? new int[]{i, i2 + 88} : i6 > 0 ? new int[]{i, i2 - 88} : i5 < 0 ? new int[]{i + 88, i2} : i5 > 0 ? new int[]{i - 88, i2} : new int[]{i, i2 + 88};
        }
        double d = 220.0d / hypot;
        return new int[]{(int) Math.round(i + ((i3 - i) * d)), (int) Math.round(i2 + ((i4 - i2) * d))};
    }

    private int effJitter(MapItem mapItem) {
        if (mapItem.jitter > 0) {
            return mapItem.jitter;
        }
        if (mapItem.jitter < 0) {
            return Math.max(6, mapItem.size > 0 ? mapItem.size : (int) (getResources().getDisplayMetrics().density * 18.0f));
        }
        return 0;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int[] jittered(int i, int i2, int i3) {
        if (i <= 0) {
            return new int[]{i2, i3};
        }
        double nextDouble = this.rnd.nextDouble() * 3.141592653589793d * 2.0d;
        double sqrt = Math.sqrt(this.rnd.nextDouble()) * i;
        int round = i2 + ((int) Math.round(Math.cos(nextDouble) * sqrt));
        int round2 = i3 + ((int) Math.round(Math.sin(nextDouble) * sqrt));
        DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
        return new int[]{Cfg.clamp(round, 2, displayMetrics.widthPixels - 2), Cfg.clamp(round2, 2, displayMetrics.heightPixels - 2)};
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fire(MapItem mapItem) {
        if (this.inj == null) {
            return;
        }
        if (this.zeroPending) {
            this.zeroPending = false;
            this.h.removeCallbacks(this.zeroRelease);
            Diag.add("加按前提交待松方向 gen=" + this.dirGen);
            this.zeroRelease.run();
        }
        if (!mapItem.positioned()) {
            Diag.add("键位「" + mapItem.title() + "」还没有定位");
            Diag.lastError = "键位未定位";
            toast("「" + mapItem.title() + "」还没定位，先在悬浮窗里定位");
            return;
        }
        int offsetX = mapItem.x + Cfg.offsetX(this) + mapItem.ox;
        int offsetY = mapItem.y + Cfg.offsetY(this) + mapItem.oy;
        if (!mapItem.isSwipe()) {
            int[] jittered = jittered(effJitter(mapItem), offsetX, offsetY);
            int i = jittered[0];
            offsetY = jittered[1];
            offsetX = i;
        }
        if (mapItem.isSwipe()) {
            final int offsetX2 = mapItem.sx + Cfg.offsetX(this) + mapItem.ox;
            final int offsetY2 = mapItem.sy + Cfg.offsetY(this) + mapItem.oy;
            if (mapItem.mode == 3) {
                final int max = Math.max(80, mapItem.dragMs);
                final int i2 = offsetX;
                final int i3 = offsetY;
                this.h.postDelayed(new Runnable() { // from class: com.keyflow.MapService.15
                    @Override // java.lang.Runnable
                    public void run() {
                        if (MapService.this.inj != null) {
                            MapService.this.inj.swipe(offsetX2, offsetY2, i2, i3, max);
                        }
                    }
                }, Math.max(0, mapItem.dragDelay));
                return;
            }
            this.inj.swipe(offsetX2, offsetY2, offsetX, offsetY, 130);
            return;
        }
        if (mapItem.mode == 0) {
            this.inj.tap(offsetX, offsetY, Cfg.tapMs(this));
        } else if (mapItem.mode == 2) {
            startRepeat(mapItem, offsetX, offsetY);
        } else {
            this.inj.hold(mapItem.id, offsetX, offsetY);
        }
    }

    private void scheduleTrigger(final int i, final MapItem mapItem) {
        cancelTrigger(i);
        Runnable runnable = new Runnable() { // from class: com.keyflow.MapService.16
            @Override // java.lang.Runnable
            public void run() {
                MapService.this.trigs.remove(Integer.valueOf(i));
                if (MapService.this.down.containsKey(Integer.valueOf(i))) {
                    MapService.this.fire(mapItem);
                }
            }
        };
        this.trigs.put(Integer.valueOf(i), runnable);
        this.h.postDelayed(runnable, Math.max(80, mapItem.trigHold));
    }

    private void cancelTrigger(int i) {
        Runnable remove = this.trigs.remove(Integer.valueOf(i));
        if (remove != null) {
            this.h.removeCallbacks(remove);
        }
    }

    private void startRepeat(final MapItem mapItem, final int i, final int i2) {
        stopRepeat(mapItem.id);
        final int repeatMs = mapItem.repeatMs > 0 ? mapItem.repeatMs : Cfg.repeatMs(this);
        final int effJitter = effJitter(mapItem);
        Runnable runnable = new Runnable() { // from class: com.keyflow.MapService.17
            @Override // java.lang.Runnable
            public void run() {
                if (MapService.this.activeItem(mapItem) && MapService.this.inj != null) {
                    int[] jittered = MapService.this.jittered(effJitter, i, i2);
                    MapService.this.inj.tap(jittered[0], jittered[1], Cfg.tapMs(MapService.this));
                    MapService.this.h.postDelayed(this, repeatMs);
                }
            }
        };
        this.repeaters.put(Integer.valueOf(mapItem.id), runnable);
        this.h.post(runnable);
    }

    private void stopRepeat(int i) {
        Runnable remove = this.repeaters.remove(Integer.valueOf(i));
        if (remove != null) {
            this.h.removeCallbacks(remove);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean activeItem(MapItem mapItem) {
        if (mapItem == null) {
            return false;
        }
        return mapItem.hasCombo() ? this.comboHeld.containsKey(Integer.valueOf(mapItem.id)) : this.down.containsKey(Integer.valueOf(mapItem.keyCode));
    }

    private boolean allDown(int[] iArr) {
        if (iArr == null) {
            return false;
        }
        for (int i : iArr) {
            if (!this.keyDown.containsKey(Integer.valueOf(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean comboDown(int i, String str) {
        if (str == null || str.length() == 0) {
            return false;
        }
        long uptimeMillis = SystemClock.uptimeMillis();
        boolean z = false;
        for (MapItem mapItem : this.items) {
            if (mapItem.kind == 0 && mapItem.hasCombo() && mapItem.enabled && MapItem.has(mapItem.comboKeys, i) && Cfg.active(mapItem, this, str)) {
                if (mapItem.combo == 0) {
                    if (!this.comboHeld.containsKey(Integer.valueOf(mapItem.id)) && allDown(mapItem.comboKeys)) {
                        fire(mapItem);
                        this.comboHeld.put(Integer.valueOf(mapItem.id), mapItem);
                        this.comboTrigger.put(Integer.valueOf(mapItem.id), Integer.valueOf(i));
                        z = true;
                    }
                } else {
                    int intValue = this.seqStep.containsKey(Integer.valueOf(mapItem.id)) ? this.seqStep.get(Integer.valueOf(mapItem.id)).intValue() : 0;
                    if (uptimeMillis - (this.seqAt.containsKey(Integer.valueOf(mapItem.id)) ? this.seqAt.get(Integer.valueOf(mapItem.id)).longValue() : 0L) > FG_UNKNOWN_AFTER_MS) {
                        intValue = 0;
                    }
                    if (i != mapItem.comboKeys[intValue]) {
                        if (i == mapItem.comboKeys[0]) {
                            this.seqStep.put(Integer.valueOf(mapItem.id), 1);
                            this.seqAt.put(Integer.valueOf(mapItem.id), Long.valueOf(uptimeMillis));
                        } else {
                            this.seqStep.put(Integer.valueOf(mapItem.id), 0);
                        }
                    } else {
                        int i2 = intValue + 1;
                        this.seqAt.put(Integer.valueOf(mapItem.id), Long.valueOf(uptimeMillis));
                        if (i2 < mapItem.comboKeys.length) {
                            this.seqStep.put(Integer.valueOf(mapItem.id), Integer.valueOf(i2));
                        } else {
                            this.seqStep.put(Integer.valueOf(mapItem.id), 0);
                            fire(mapItem);
                            if (!this.comboHeld.containsKey(Integer.valueOf(mapItem.id))) {
                                this.comboTrigger.put(Integer.valueOf(mapItem.id), Integer.valueOf(i));
                            }
                            this.comboHeld.put(Integer.valueOf(mapItem.id), mapItem);
                            z = true;
                        }
                    }
                }
            }
        }
        return z;
    }

    private void comboUp(int i) {
        if (this.comboHeld.isEmpty()) {
            return;
        }
        ArrayList arrayList = new ArrayList();
        Iterator<Map.Entry<Integer, MapItem>> it = this.comboHeld.entrySet().iterator();
        while (true) {
            boolean z = true;
            if (!it.hasNext()) {
                break;
            }
            Map.Entry<Integer, MapItem> next = it.next();
            MapItem value = next.getValue();
            if (value.combo == 0) {
                z = MapItem.has(value.comboKeys, i);
            } else {
                Integer num = this.comboTrigger.get(Integer.valueOf(value.id));
                if (num == null || num.intValue() != i) {
                    z = false;
                }
            }
            if (z) {
                arrayList.add(next.getKey());
            }
        }
        Iterator it2 = arrayList.iterator();
        while (it2.hasNext()) {
            int intValue = ((Integer) it2.next()).intValue();
            MapItem remove = this.comboHeld.remove(Integer.valueOf(intValue));
            this.comboTrigger.remove(Integer.valueOf(intValue));
            if (remove != null) {
                stopRepeat(intValue);
                if (remove.mode == 1 && this.inj != null) {
                    this.inj.release(intValue);
                }
            }
        }
    }

    public void releaseAll() {
        Iterator<Runnable> it = this.repeaters.values().iterator();
        while (it.hasNext()) {
            this.h.removeCallbacks(it.next());
        }
        this.repeaters.clear();
        Iterator<Runnable> it2 = this.trigs.values().iterator();
        while (it2.hasNext()) {
            this.h.removeCallbacks(it2.next());
        }
        this.trigs.clear();
        this.down.clear();
        this.comboHeld.clear();
        this.comboTrigger.clear();
        this.seqStep.clear();
        this.seqAt.clear();
        this.keyDown.clear();
        this.mouseHeld = false;
        this.h.removeCallbacks(this.mouseIdle);
        for (int i = 0; i < this.dirItems.length; i++) {
            this.dirItems[i] = null;
            this.vDirItems[i] = null;
        }
        this.dirSrcOf.clear();
        this.activeSrc = 0;
        this.joyDown = false;
        this.joyTouching = false;
        this.h.removeCallbacks(this.viewTick);
        this.lastJoyX = Integer.MIN_VALUE;
        this.viewDown = false;
        this.lastViewX = Integer.MIN_VALUE;
        this.lastViewY = Integer.MIN_VALUE;
        if (this.inj != null) {
            this.inj.clearPivot();
            this.inj.releaseAll();
        }
    }

    private void toast(String str) {
        long uptimeMillis = SystemClock.uptimeMillis();
        if (uptimeMillis - this.lastToastAt < 2500) {
            return;
        }
        this.lastToastAt = uptimeMillis;
        Notif.toast(this, str);
    }

    public void joyDown(int i, int i2) {
        if (this.inj == null) {
            return;
        }
        if (this.joyDown) {
            this.inj.release(JOY_ID);
            this.joyDown = false;
        }
        for (int i3 = 1; i3 < this.dirItems.length; i3++) {
            this.dirItems[i3] = null;
        }
        this.joyTouching = true;
        this.inj.hold(JOY_TOUCH_ID, i, i2);
    }

    public void joyMove(int i, int i2) {
        if (this.inj == null || !this.joyTouching) {
            return;
        }
        this.inj.move(JOY_TOUCH_ID, i, i2, 20);
    }

    public void joyUp() {
        this.joyTouching = false;
        if (this.inj != null) {
            this.inj.release(JOY_TOUCH_ID);
        }
    }

    public void mouseButton(int i, boolean z) {
        mouseButton(i, z, JOY_ID, "鼠标");
    }

    public void mouseButton(int i, boolean z, int i2, String str) {
        if (i == 0) {
            return;
        }
        if (z) {
            lastMouseCode = i;
            lastMouseAt = SystemClock.uptimeMillis();
            mousePressCount++;
            noteMouseDevice(i2, str);
        }
        try {
            onKeyEvent(new KeyEvent(z ? 0 : 1, i));
        } catch (Throwable th) {
            Diag.add("鼠标按键处理失败 " + th);
        }
    }

    public void testTap(int i, int i2) {
        if (this.inj == null) {
            Notif.toast(this, "无障碍未开启");
        } else {
            this.inj.tap(i, i2, Cfg.tapMs(this));
        }
    }

    public void testHold(int i, int i2, int i3) {
        if (this.inj == null) {
            Notif.toast(this, "无障碍未开启");
        } else {
            this.inj.hold(-999, i, i2);
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.MapService.18
                @Override // java.lang.Runnable
                public void run() {
                    if (MapService.this.inj != null) {
                        MapService.this.inj.release(-999);
                    }
                }
            }, Math.max(50, i3));
        }
    }

    public List<Integer> pressedKeys() {
        return new ArrayList(this.keyDown.keySet());
    }

    public String chain() {
        return this.inj == null ? "—" : this.inj.activeCount() + "  " + this.inj.chainInfo();
    }

    public String stateDump() {
        StringBuilder sb = new StringBuilder();
        long uptimeMillis = SystemClock.uptimeMillis();
        sb.append("按键表 ").append(this.keyDown.size()).append(" 个\n");
        for (Map.Entry<Integer, Long> entry : this.keyDown.entrySet()) {
            sb.append("  ").append(Keys.name(entry.getKey().intValue())).append("   已按 ").append((uptimeMillis - entry.getValue().longValue()) / 1000).append(" 秒\n");
        }
        sb.append("映射中 ").append(this.down.size()).append(" 个\n");
        for (MapItem mapItem : this.down.values()) {
            sb.append("  ").append(mapItem.title()).append("  id=").append(mapItem.id).append('\n');
        }
        sb.append("屏幕手指 ").append(this.inj == null ? "—" : this.inj.chainInfo()).append('\n');
        sb.append("摇杆     ").append(this.joyDown ? "按住 " + this.lastJoyX + "," + this.lastJoyY : "未按");
        return sb.toString();
    }

    public String diagText() {
        return "服务  " + (I == null ? "未连接" : "已连接") + "\n前台  " + (this.fgUnknown ? "unknown" : safe(foreground())) + "  [" + safe(this.fgSource) + " · " + this.fgProbeMs + "ms · 窗口 " + this.fgWinCount + "/空根 " + this.fgWinNullRoot + "]\n活动键  " + this.down.size() + "\n按住手指  " + (this.inj == null ? "—" : Integer.valueOf(this.inj.activeCount())) + "\n最近注入  " + Diag.lastInject;
    }

    private static String safe(String str) {
        return (str == null || str.length() == 0) ? "—" : str;
    }

    public static String describe(MapItem mapItem) {
        return mapItem.title() + " · " + Keys.modeName(mapItem.mode);
    }

    public static List<MapItem> all(Context context) {
        return Cfg.items(context);
    }
}
