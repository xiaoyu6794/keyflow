package com.dsh.keyflow;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 无障碍服务：拦截物理按键 → 注入屏幕触摸。 */
public class MapService extends AccessibilityService {
    public interface KeyCapture { void onCaptured(int code); }

    public static volatile MapService I;
    public static volatile KeyCapture capture;
    /** 连续捕获：悬浮窗「连续配置」时，每按一个键都会回调，直到置空。 */
    public static volatile KeyCapture liveCapture;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Integer, MapItem> down = new LinkedHashMap<>();
    /** 组合键触发的条目：itemId -> item（屏幕上正按着）。 */
    private final LinkedHashMap<Integer, MapItem> comboHeld = new LinkedHashMap<>();
    /** 组合条目是靠哪个键触发的（顺序按时要等这个键松开）。 */
    private final LinkedHashMap<Integer, Integer> comboTrigger = new LinkedHashMap<>();
    /** 顺序按：itemId -> 已经按到第几个键。 */
    private final LinkedHashMap<Integer, Integer> seqStep = new LinkedHashMap<>();
    /** 顺序按：itemId -> 上一步的时间，隔太久就重新开始。 */
    private final LinkedHashMap<Integer, Long> seqAt = new LinkedHashMap<>();
    /** 鼠标左键是否按着（「必须按住左键才转视角」用）。 */
    public static volatile boolean mouseLeftDown = false;
    /** 诊断用：最近收到的鼠标按键 / 时间 / 次数。 */
    public static volatile int lastMouseCode = 0;
    public static volatile long lastMouseAt = 0;
    public static volatile int mousePressCount = 0;
    private boolean mouseHeld = false;
    private int mouseX, mouseY;
    private static final int JOY_ID = -1;
    /** 鼠标转视角专用的触点：和摇杆分开，才能一边走一边转视角。 */
    private static final int MOUSE_ID = -2;

    /** 本轮摇杆的圆心，松开时滑回这里。 */
    private int joyCx = Integer.MIN_VALUE, joyCy = Integer.MIN_VALUE;
    /** 方向短暂为零（滚键）时先挂起松开，等一小会儿再执行。 */
    /** 模式切换后的重新按下：方向键已经松开就不按。 */
    private final Runnable modeReapply = new Runnable() {
        @Override public void run() {
            if (!anyDirKeyDown()) return;
            applyDirs();
        }
    };
    private int joyMode = -1;   // 0=摇杆 1=视野：切换时先松开触点，避免瞬移
    private boolean zeroPending = false;
    private String lastDirSig = "";
    /** 方向键“物理按下”状态与代号，和手势代际解耦。 */
    private final boolean[] dirPhys = new boolean[5];
    /** 每个方向按下时记下的真实键码，抬起时用它打日志/登记，0 表示没按。 */
    private final int[] pressedKeys = new int[5];
    private int dirGen = 0;
    private long joyStuckAt = 0;
    private static final String[] DIR_NAME = {"", "上", "下", "左", "右"};

    private final Runnable zeroRelease = new Runnable() {
        @Override public void run() {
            if (inj == null || !joyDown) { zeroPending = false; return; }
            boolean anti = Cfg.antiOn(MapService.this);
            MapItem[] arr = (anti && activeSrc == 1) ? vDirItems : dirItems;
            int zdx = (arr[4] != null ? 1 : 0) - (arr[3] != null ? 1 : 0);
            int zdy = (arr[2] != null ? 1 : 0) - (arr[1] != null ? 1 : 0);
            if (zdx != 0 || zdy != 0) { zeroPending = false; return; }   // 又按上了
            zeroPending = false;
            joyDown = false;
            int[] zero = wheelCenter();
            int zx = zero != null ? zero[0] : joyCx;
            int zy = zero != null ? zero[1] : joyCy;
            if (zx != Integer.MIN_VALUE) inj.releaseAt(JOY_ID, zx, zy, 30);
            else inj.release(JOY_ID);
            inj.clearPivot();
            lastJoyX = Integer.MIN_VALUE;
        }
    };
    private static final int JOY_TOUCH_ID = -3;   // 触摸摇杆触点，必须和 MOUSE_ID(-2) 分开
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
    /** 长按触发的待触发任务：keyCode -> 任务。 */
    private final LinkedHashMap<Integer, Runnable> trigs = new LinkedHashMap<>();
    private Injector inj;
    private List<MapItem> items = new ArrayList<>();
    private long lastKeyAt = 0;
    private volatile String lastPkg = "";
    private long lastToastAt = 0;
    private boolean registered = false;

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            Diag.add("屏幕关闭，松开全部");
            releaseAll();
        }
    };

    private int lastGhostId = Integer.MIN_VALUE;
    private long lastGhostAt = 0;
    private long lastGhostLogAt = 0;

    /** 守卫：屏幕上还按着、但按键早就抬起的触点，每 250ms 补一次松开。 */
    /** 旧代手势被取消时调用：方向真值和 pressedKeys 对账，该松的立刻登记。 */
    public void onGestureCancelled() {
        boolean released = false;
        for (int d = 1; d <= 4; d++) {
            int k = pressedKeys[d];
            if (!dirPhys[d]) continue;
            if (k != 0 && keyDown.containsKey(k)) continue;   // 真的还按着
            dirPhys[d] = false;
            pressedKeys[d] = 0;
            dirGen++;
            Diag.add("释放 " + DIR_NAME[d] + "(键" + k + ") refcount 1→0 gen=" + dirGen);
            released = true;
        }
        if (released && joyDown && !anyDirKeyPressed() && !anyDirKeyDown()) {
            joyDown = false;
            zeroPending = false;
            h.removeCallbacks(zeroRelease);
            Diag.add("取消后方向已空，补松摇杆 gen=" + dirGen);
            if (inj != null) { inj.release(JOY_ID); inj.forceRelease(JOY_ID); }
            inj.clearPivot();
            lastJoyX = Integer.MIN_VALUE;
        }
    }

    /** 看门狗：方向键全抬起，但摇杆还记着按下超过 200ms → 强制回中松开。 */
    /** 是否还有方向键物理按着（左右/上下同时按也算按着，绝不能被看门狗误杀）。 */
    private boolean anyDirKeyPressed() {
        for (int d = 1; d <= 4; d++) if (pressedKeys[d] != 0) return true;
        return false;
    }

    private void checkJoyStuck() {
        if (!joyDown || anyDirKeyPressed() || anyDirKeyDown()) { joyStuckAt = 0; return; }
        long now = SystemClock.uptimeMillis();
        if (joyStuckAt == 0) { joyStuckAt = now; return; }
        if (now - joyStuckAt < 200) return;
        joyStuckAt = 0;
        zeroPending = false;
        h.removeCallbacks(zeroRelease);
        Diag.add("看门狗：方向已全松但摇杆仍按着，强制松 gen=" + dirGen);
        joyDown = false;
        int[] c = wheelCenter();
        int cx = c != null ? c[0] : joyCx;
        int cy = c != null ? c[1] : joyCy;
        if (cx != Integer.MIN_VALUE) inj.releaseAt(JOY_ID, cx, cy, 30);
        else inj.release(JOY_ID);
        inj.forceRelease(JOY_ID);
        inj.clearPivot();
        lastJoyX = Integer.MIN_VALUE;
    }

    private final Runnable sweeper = new Runnable() {
        @Override public void run() {
            checkJoyStuck();
            if (Cfg.timeoutOn(MapService.this)) timeoutScan();
            if (Cfg.scanOn(MapService.this)) reconcile();
            h.postDelayed(this, Cfg.scanMs(MapService.this));
        }
    };

    /** 策略二：按下超过设定时间还没收到抬手，兜底释放。 */
    private void timeoutScan() {
        long now = SystemClock.uptimeMillis();
        long limit = Cfg.timeoutMs(this);
        List<Integer> dead = new ArrayList<>();
        for (Map.Entry<Integer, Long> e : keyDown.entrySet()) {
            Long t = e.getValue();
            if (t != null && now - t > limit) dead.add(e.getKey());
        }
        for (int code : dead) {
            MapItem it = down.remove(code);
            keyDown.remove(code);
            comboUp(code);
            Diag.add("兜底释放 " + Keys.name(code) + "（" + (limit / 1000) + " 秒没等到抬手）");
            if (it == null) continue;
            if (it.dir > 0) {
                for (int i = 1; i < dirItems.length; i++) if (dirItems[i] == it) dirItems[i] = null;
                applyDirs();
            } else if (it.mode == MapItem.MODE_HOLD && inj != null) {
                inj.release(it.id);
            }
        }
    }

    private void reconcile() {
        Injector in = inj;
        if (in == null) return;
        boolean anyDir = false;
        for (MapItem m : down.values()) {
            if (m.dir > 0) { anyDir = true; break; }
        }
        if (!anyDir && joyDown && !zeroPending && !anyDirKeyDown()) {
            in.release(JOY_ID);
            joyDown = false;
            lastJoyX = Integer.MIN_VALUE;
            Diag.add("守卫：方向键都已抬起，收回摇杆");
        }
        // 组合键：物理键已经松开却还记着按着 → 先松开
        List<Integer> comboDead = new ArrayList<>();
        for (Map.Entry<Integer, MapItem> e : comboHeld.entrySet()) {
            MapItem it = e.getValue();
            boolean dead;
            if (it.combo == 0) {
                dead = !allDown(it.comboKeys);
            } else {
                Integer t = comboTrigger.get(it.id);
                dead = t == null || !keyDown.containsKey(t);
            }
            if (dead) comboDead.add(e.getKey());
        }
        for (int id : comboDead) {
            MapItem it = comboHeld.remove(id);
            comboTrigger.remove(id);
            stopRepeat(id);
            if (it != null && it.mode == MapItem.MODE_HOLD) in.release(id);
            Diag.add("守卫：组合键已松开，补松 " + (it == null ? id : it.title()));
        }
        List<Integer> ids = in.heldIds();
        // 按着但触点没了 → 补按。方向键共用摇杆触点，不在这里处理。
        for (MapItem m : down.values()) {
            if (m.mode != MapItem.MODE_HOLD || m.dir > 0 || !m.positioned()) continue;
            if (ids.contains(m.id)) continue;
            in.hold(m.id, px(m), py(m));
            Diag.add("守卫：补按 " + m.title());
        }
        for (MapItem m : comboHeld.values()) {
            if (m.mode != MapItem.MODE_HOLD || !m.positioned()) continue;
            if (ids.contains(m.id)) continue;
            in.hold(m.id, px(m), py(m));
            Diag.add("守卫：补按组合 " + m.title());
        }
        if (ids.isEmpty()) return;
        for (int id : ids) {
            if (id == JOY_ID) {
                // 鼠标滑动转视角时这根手指是故意按着的，别被守卫收回
                if (!joyDown && !mouseHeld && !zeroPending) {
                    Diag.add("守卫：补松残留摇杆 · 期望=" + in.heldDump()
                            + " joyDown=" + joyDown + " 鼠标=" + mouseHeld);
                    in.release(id);
                }
                continue;
            }
            if (id == MOUSE_ID) {
                if (!mouseHeld) in.release(id);   // 鼠标视角手指，只有不转视角时才收
                continue;
            }
            if (id == JOY_TOUCH_ID) {
                if (!joyTouching) in.release(id);
                continue;
            }
            if (id < -2) continue;   // 诊断用的临时手指
            boolean alive = false;
            for (MapItem m : down.values()) {
                if (m.id == id && m.mode == MapItem.MODE_HOLD && m.dir == 0) { alive = true; break; }
            }
            if (!alive) {
                for (MapItem m : comboHeld.values()) {
                    if (m.id == id && m.mode == MapItem.MODE_HOLD) { alive = true; break; }
                }
            }
            if (alive) continue;
            long now = SystemClock.uptimeMillis();
            boolean stubborn = id == lastGhostId && now - lastGhostAt < 500;
            if (stubborn) in.forceRelease(id);
            else in.release(id);
            if (id != lastGhostId || now - lastGhostLogAt > 3000) {
                Diag.add("守卫：" + (stubborn ? "强制重建松手 " : "补松残留按键 ") + id);
                lastGhostLogAt = now;
            }
            lastGhostId = id;
            lastGhostAt = now;
        }
    }

    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (!down.isEmpty()) {
                long limit = Cfg.watchdogSec(MapService.this) * 1000L;
                if (SystemClock.uptimeMillis() - lastKeyAt > limit) {
                    Diag.add("看门狗：" + Cfg.watchdogSec(MapService.this) + " 秒无按键，自动全部松开");
                    Diag.lastError = "丢键看门狗触发";
                    releaseAll();
                }
            }
            h.postDelayed(this, 5000);
        }
    };

    /** 版本变了就重置注入状态，避免沿用旧版本的触点（不依赖系统重启服务）。 */
    private void checkUpgrade() {
        try {
            int cur = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            int old = Cfg.sp(this).getInt("last_version_code", 0);
            if (old != cur) {
                Cfg.setInt(this, "last_version_code", cur);
                if (inj != null) inj.hardReset();
                flushQueued = false;
                mouseFlushPending = false;
                mouseHeld = false;
                idleRetry = 0;
                h.removeCallbacks(mouseFlush);
                h.removeCallbacks(mouseIdle);
                Diag.add("版本变化 " + old + "->" + cur + "，已重置注入状态");
            }
        } catch (Throwable t) {
            Diag.add("版本检查失败 " + t);
        }
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        I = this;
        Diag.service = "已连接";
        Diag.add("触点分配 PIVOT_ID=-1 JOY_ID=-1 MOUSE_ID=-2 JOY_TOUCH_ID=-3 已生效");
        Diag.add("无障碍服务已连接 · 保持方式=" + Cfg.holdStyle(this)
                + " 重建=" + Cfg.rebuildMs(this) + "ms");
        inj = new Injector(this);
        checkUpgrade();   // 必须在 inj 创建之后
        reload();
        try {
            registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            registered = true;
        } catch (Throwable ignored) {}
        h.removeCallbacks(watchdog);
        h.postDelayed(watchdog, 5000);
        h.removeCallbacks(sweeper);
        h.postDelayed(sweeper, 800);
        Notif.ensureChannels(this);
        h.postDelayed(new Runnable() {
            @Override public void run() {
                String fg = foreground();
                if (fg != null && fg.length() > 0) Life.targetForeground(MapService.this, fg);
            }
        }, 1500);
    }

    public void reload() {
        items = Cfg.items(this);
        if (OverlayService.I != null) OverlayService.I.refreshAll();
        Diag.add("已载入 " + items.size() + " 个键位");
    }

    @Override public void onDestroy() {
        Diag.service = "未连接";
        Diag.add("无障碍服务断开");
        releaseAll();
        if (inj != null) inj.shutdown();
        h.removeCallbacks(watchdog);
        h.removeCallbacks(sweeper);
        if (registered) {
            try { unregisterReceiver(screenOff); } catch (Throwable ignored) {}
            registered = false;
        }
        I = null;
        super.onDestroy();
    }

    @Override public void onInterrupt() {
        releaseAll();
    }

    // ============ 前台识别：事件过滤 → 窗口核对 → UsageStats 兜底 ============
    private String fgEventPkg = "";
    private long fgEventAt = 0;

    private final Runnable fgConfirm = new Runnable() {
        @Override public void run() { resolveForeground(); }
    };

    /** 系统弹窗 / 输入法 / 桌面 / 自己：都不算「正在玩的游戏」。 */
    private boolean fgNoise(String s) {
        if (s == null || s.length() == 0) return true;
        if (isSelf(s) || isHome(s) || noisePkg(s)) return true;
        if (s.equals("com.android.systemui") || s.startsWith("com.android.systemui.")) return true;
        String l = s.toLowerCase();
        return l.contains("inputmethod") || l.contains(".ime") || l.endsWith(".input")
                || l.startsWith("com.baidu.input") || l.startsWith("com.sohu.input")
                || l.startsWith("com.google.android.inputmethod");
    }

    private String winPkg(AccessibilityWindowInfo w) {
        try {
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null) return null;
            CharSequence p = r.getPackageName();
            return p == null ? null : p.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 第三层兜底：最近 2 秒内最后一个 ACTIVITY_RESUMED（没有使用情况权限时返回空）。 */
    private String usageFg() {
        try {
            android.app.usage.UsageStatsManager us = (android.app.usage.UsageStatsManager)
                    getSystemService(Context.USAGE_STATS_SERVICE);
            if (us == null) return "";
            long now = System.currentTimeMillis();
            android.app.usage.UsageEvents ev = us.queryEvents(now - 2000, now);
            if (ev == null) return "";
            android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
            String best = "";
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                    String p = e.getPackageName();
                    if (!fgNoise(p)) best = p;
                }
            }
            return best;
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * 唯一的「当前到底哪个应用在前台」判断入口。
     * 先主动核对可见窗口，再合并事件流包名，最后用 UsageStats 兜底。
     */
    private String fgCache = "";
    private long fgCacheAt = 0;

    public String getRealForegroundPackage() {
        long nowMs = SystemClock.uptimeMillis();
        // 缓存：getWindows 是跨进程 IPC，注入路径上每次查会把主线程拖住
        if (nowMs - fgCacheAt < 800) return fgCache;
        String fromWin = "";
        String how = "";
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            if (ws != null) {
                for (AccessibilityWindowInfo w : ws) {
                    if (w == null) continue;
                    if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    String s = winPkg(w);
                    if (s == null || s.length() == 0) continue;
                    if (w.isActive() || w.isFocused()) {
                        if (fgNoise(s)) {
                            Diag.add("[ForegroundResolve] 拦截系统弹窗 " + s);
                            continue;
                        }
                        fromWin = s;
                        how = "active";
                        break;
                    }
                    if (fromWin.length() == 0) {
                        if (fgNoise(s)) {
                            Diag.add("[ForegroundResolve] 拦截系统弹窗 " + s);
                            continue;
                        }
                        fromWin = s;
                        how = "顶层";
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (fromWin.length() > 0) {
            if (!fromWin.equals(fgCache)) {
                Diag.add("[ForegroundResolve] 通过getWindows确认前台为: " + fromWin + "（" + how + "）");
            }
            fgCache = fromWin;
            fgCacheAt = nowMs;
            return fromWin;
        }
        if (SystemClock.uptimeMillis() - fgEventAt < 3000 && fgEventPkg.length() > 0) {
            Diag.add("[ForegroundResolve] getWindows 无结果，用事件包名 " + fgEventPkg);
            return fgEventPkg;
        }
        String u = usageFg();
        if (u.length() > 0) {
            Diag.add("[ForegroundResolve] UsageStats 兜底 " + u);
            return u;
        }
        return "";
    }

    /** 事件入口：只收 Activity 级切换，过滤干扰项，150ms 后再确认。 */
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
        CharSequence p = event.getPackageName();
        if (p == null) return;
        String s = p.toString();
        if (s == null || s.length() == 0) return;
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence cn = event.getClassName();
            String c = cn == null ? "" : cn.toString();
            if (!c.contains("Activity")) {
                Diag.add("[ForegroundResolve] 拦截非 Activity 事件 " + s + " / " + c);
                return;
            }
        }
        if (fgNoise(s)) {
            Diag.add("[ForegroundResolve] 拦截系统弹窗 " + s);
            return;
        }
        fgEventPkg = s;
        fgEventAt = SystemClock.uptimeMillis();
        h.removeCallbacks(fgConfirm);
        h.postDelayed(fgConfirm, 150);
    }

    /** 防抖后确认：主动核对窗口，真的变了才更新映射。 */
    private void resolveForeground() {
        String real = getRealForegroundPackage();
        if (real.length() == 0) return;
        String prev = lastPkg;
        String ok = pickFg(real);
        if (ok == null || ok.length() == 0) return;
        if (ok.equals(prev)) return;
        Diag.lastFg = ok;
        Life.targetForeground(this, ok);
        if (OverlayService.I != null) OverlayService.I.onForegroundMaybeChanged(ok);
    }

    /** 自己、系统界面这些不算"正在玩的游戏"。 */
    boolean noisePkg(String s) {
        if (s == null || s.length() == 0) return true;
        if (s.equals(getPackageName())) return true;
        if (s.equals("android")) return true;
        if (s.startsWith("com.android.systemui")) return true;
        return false;
    }

    private boolean hasConfig(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        for (MapItem m : items) {
            if (m.matches(pkg)) return true;
        }
        // 刚点「添加键位」跳过去、还没放键位的应用也算已配置，否则前台会一直认成键流
        return Cfg.knownPkgs(this).contains(pkg);
    }

    /** 只认"有配置的应用"：输入法、游戏助手、系统弹窗都不改变当前应用。 */
    private String pickFg(String candidate) {
        if (candidate == null || candidate.length() == 0) return lastPkg;
        if (noisePkg(candidate)) return lastPkg;
        if (hasConfig(candidate)) {
            lastPkg = candidate;
            return candidate;
        }
        return lastPkg;
    }

    /** 桌面 launcher 的包名缓存：在桌面也算「不在任何应用里」。 */
    private String homePkg = null;

    private String homePackage() {
        if (homePkg != null) return homePkg;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo ri = getPackageManager()
                    .resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) homePkg = ri.activityInfo.packageName;
        } catch (Throwable ignored) {}
        if (homePkg == null) homePkg = "";
        return homePkg;
    }

    private boolean isSelf(String pkg) {
        return pkg != null && pkg.equals(getPackageName());
    }

    private boolean isHome(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        String h = homePackage();
        return h.length() > 0 && h.equals(pkg);
    }

    /**
     * 当前前台包名：活动窗口 → 应用窗口（Z 序最上层）→ lastPkg。
     * 在键流自己里或桌面上返回空串（面板据此显示「当前应用」）。
     */
    private long fgLogAt = 0;
    private String fgLogLast = null;

    private static String winType(int t) {
        switch (t) {
            case AccessibilityWindowInfo.TYPE_APPLICATION: return "APP";
            case AccessibilityWindowInfo.TYPE_INPUT_METHOD: return "IME";
            case AccessibilityWindowInfo.TYPE_SYSTEM: return "SYSTEM";
            case AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY: return "A11Y";
            case AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER: return "SPLIT";
            default: return "T" + t;
        }
    }

    /**
     * 诊断：一条记录看全「谁在前台、游戏在不在窗口列表、selfHit 有没有触发、最后走的哪条分支」。
     * 只在结果变化或 8 秒一次时真正收集窗口，避免拖慢按键。
     */
    private void logFg(String src, String result, String rootPkg, String prev) {
        long now = SystemClock.uptimeMillis();
        String val = result == null ? "" : result;
        boolean changed = fgLogLast == null || !val.equals(fgLogLast);
        if (!changed && now - fgLogAt < 8000) return;
        fgLogAt = now;
        fgLogLast = val;
        int appCount = 0, appRootNull = 0, sysCount = 0, otherCount = 0;
        int rootType = -1;
        boolean rootActive = false, lastSeen = false, lastActive = false;
        boolean selfSeen = false, selfActive = false;
        String first = null, active = null;
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            if (ws != null) {
                for (AccessibilityWindowInfo w : ws) {
                    if (w == null) continue;
                    int t = w.getType();
                    AccessibilityNodeInfo r = null;
                    try { r = w.getRoot(); } catch (Throwable ignored) {}
                    String s = null;
                    if (r != null) {
                        CharSequence p = null;
                        try { p = r.getPackageName(); } catch (Throwable ignored) {}
                        if (p != null && p.length() > 0) s = p.toString();
                    }
                    if (t == AccessibilityWindowInfo.TYPE_APPLICATION) {
                        appCount++;
                        if (r == null) appRootNull++;
                    } else if (t == AccessibilityWindowInfo.TYPE_SYSTEM) {
                        sysCount++;
                    } else {
                        otherCount++;
                    }
                    if (s == null) continue;
                    if (rootPkg != null && s.equals(rootPkg)) {
                        rootType = t;
                        rootActive = w.isActive();
                    }
                    if (t != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    if (first == null) first = s;
                    if (w.isActive() && active == null) active = s;
                    if (prev != null && prev.length() > 0 && s.equals(prev)) {
                        lastSeen = true;
                        if (w.isActive()) lastActive = true;
                    }
                    if (isSelf(s)) {
                        selfSeen = true;
                        if (w.isActive()) selfActive = true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        StringBuilder b = new StringBuilder("前台[" + src + "] " + (val.length() == 0 ? "空" : val));
        b.append("\n  root=").append(rootPkg == null ? "-" : (rootPkg.length() == 0 ? "空" : rootPkg));
        if (rootType >= 0) b.append(' ').append(winType(rootType)).append(rootActive ? "/ACT" : "/非ACT");
        b.append("\n  last=").append(prev == null || prev.length() == 0 ? "-" : prev)
                .append(lastSeen ? (lastActive ? " 在列表·ACT" : " 在列表·非ACT") : " 不在列表");
        b.append("\n  self=").append(selfSeen ? (selfActive ? "命中·ACT" : "命中·非ACT") : "无")
                .append(" · first=").append(first == null ? "-" : first)
                .append(" · active=").append(active == null ? "-" : active);
        b.append("\n  窗口 APP=").append(appCount).append("(空根 ").append(appRootNull).append(')')
                .append(" SYS=").append(sysCount).append(" 其他=").append(otherCount);
        Diag.add(b.toString());
    }

    public String foreground() {
        String real = "";
        try { real = getRealForegroundPackage(); } catch (Throwable ignored) {}
        if (real != null && real.length() > 0) {
            lastPkg = real;
            return real;
        }
        String prev = lastPkg == null ? "" : lastPkg;
        String rootPkg = null;
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                CharSequence p = root.getPackageName();
                if (p != null && p.length() > 0) {
                    String s = p.toString();
                    rootPkg = s;
                    if (isHome(s)) {
                        lastPkg = "";          // 桌面：不能让上一次的游戏粘住
                        logFg("root-home", "", rootPkg, prev);
                        return "";
                    }
                    // 活动窗口是自己时不能直接当成「在键流里」：接管鼠标/面板拿到的
                    // 是 TYPE_APPLICATION_OVERLAY，真正的前台是下面的游戏。交给窗口层判断。
                    if (!isSelf(s) && !noisePkg(s)) {
                        lastPkg = s;
                        logFg("root", s, rootPkg, prev);
                        return s;
                    }
                }
            }
        } catch (Throwable ignored) {}
        // 悬浮球面板拿到焦点时活动窗口会变成键流自己；从应用窗口里找真正那一层
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            if (ws != null) {
                String active = null;    // 拿到焦点的应用；"" 表示键流自己 / 桌面
                String first = null;     // 没有活动窗口时，Z 序最上层的应用
                boolean selfHit = false; // 见过键流 / 桌面的窗口，但它不是焦点
                for (AccessibilityWindowInfo w : ws) {
                    if (w == null || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    AccessibilityNodeInfo r = w.getRoot();   // 非活动窗口可能没根节点
                    if (r == null) continue;
                    CharSequence p = r.getPackageName();
                    if (p == null || p.length() == 0) continue;
                    String s = p.toString();
                    if (isSelf(s) || isHome(s)) {
                        selfHit = true;
                        if (w.isActive() && active == null) active = "";   // 键流 / 桌面真的拿到焦点
                        continue;
                    }
                    if (noisePkg(s)) continue;
                    if (w.isActive() && active == null) active = s;
                    if (first == null) first = s;
                }
                // 分屏 / 画中画：键流可见但不是焦点时，不能先命中自身把游戏盖掉
                if (active != null) { lastPkg = active; logFg("win-active", active, rootPkg, prev); return active; }
                if (first != null) { lastPkg = first; logFg("win-first", first, rootPkg, prev); return first; }
                if (selfHit) { lastPkg = ""; logFg("win-self", "", rootPkg, prev); return ""; }
            }
        } catch (Throwable ignored) {}
        logFg("fallback", prev, rootPkg, prev);
        return prev;
    }


    public static String fgStatic() {
        MapService s = I;
        if (s == null) return "";
        try { return s.foreground(); } catch (Throwable t) { return ""; }
    }

    private MapItem resolve(int code, String fg) {
        if (fg == null || fg.length() == 0) return null;
        if (fg.equals(getPackageName())) return null;
        for (MapItem it : items) {
            if (it.hasCombo()) continue;   // 组合键只由组合判定触发
            if (it.keyCode != code) continue;
            if (Cfg.active(it, this, fg)) return it;
        }
        return null;
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        int code = event.getKeyCode();
        int action = event.getAction();
        long now = SystemClock.uptimeMillis();

        if (action == KeyEvent.ACTION_DOWN) {
            lastKeyAt = now;
            Long prevDown = keyDown.get(code);
            keyDown.put(code, now);
            KeyCapture cap = capture;
            if (cap != null && event.getRepeatCount() == 0) {
                capture = null;
                try { cap.onCaptured(code); } catch (Throwable ignored) {}
                return true;
            }
            KeyCapture live = liveCapture;
            if (live != null && event.getRepeatCount() == 0) {
                try { live.onCaptured(code); } catch (Throwable ignored) {}
                return true;
            }
            Diag.key(code, "");
            if (code == Cfg.resetKey(this) && event.getRepeatCount() == 0) {
                Diag.add("复位热键");
                releaseAll();
                Notif.toast(this, "已复位：松开全部");
                return true;
            }
            if (event.getRepeatCount() > 0) {
                // 长按重复事件：只当心跳，绝不重复触发
                return down.containsKey(code) || resolve(code, foreground()) != null;
            }
            String fg = foreground();
            curFg = fg;
            if (comboDown(code, fg)) return true;
            MapItem it = resolve(code, fg);
            MapItem vw = viewItem();
            MapItem wl = wheelItem();
            int d = 0, src = 0;
            if (vw != null) {
                int k = vw.dirFor(code);
                if (k > 0) { d = k; src = 1; }
            }
            if (d == 0 && wl != null) {
                int k = wl.dirFor(code);
                if (k > 0) { d = k; src = 0; }
            }
            if (d == 0 && it != null && it.dir > 0) {
                d = it.dir;
                src = 0;
            }
            if (d == 0 && it == null) return false;
            if (down.containsKey(code)) {
                if (Cfg.debounceOn(this) && prevDown != null && now - prevDown < Cfg.debounceMs(this)) {
                    Diag.add("防抖：忽略重复按下 " + Keys.name(code));
                    return true;
                }
                Diag.add("重复按下 " + Keys.name(code) + "，上一步的抬手可能丢了");
            }
            if (d > 0) {
                if (it == null) {
                    it = new MapItem();
                    it.keyCode = code;
                    it.dir = d;
                    it.enabled = true;
                }
                down.put(code, it);
                Diag.downs++;
                dirSrc = src;
                if (Cfg.antiOn(this)) {
                    if (activeSrc != src && joyDown) {
                        // 另一套接管：先松开摇杆，让它回中心，再由新的一套重新滑出
                        inj.release(JOY_ID);
                        joyDown = false;
                        h.removeCallbacks(viewTick);
                        lastJoyX = Integer.MIN_VALUE;
                        Diag.add("切换方向来源，摇杆回中心");
                    }
                    activeSrc = src;        // 后按的接管
                    MapItem[] arr = src == 1 ? vDirItems : dirItems;
                    arr[d] = it;
                    dirSrcOf.put(code, src);
                } else {
                    dirItems[d] = it;
                }
                applyDirs();
                return true;
            }
            down.put(code, it);
            Diag.downs++;
            if (it.trigHold > 0) scheduleTrigger(code, it);   // 长按触发：按住够久才执行
            else fire(it);
            return true;
        }

        if (action == KeyEvent.ACTION_UP) {
            keyDown.remove(code);
            cancelTrigger(code);
            comboUp(code);
            MapItem it = down.remove(code);
            if (it == null) return false;
            Diag.ups++;
            stopRepeat(it.id);
            if (it.dir > 0) {
                if (Cfg.antiOn(this)) {
                    Integer s = dirSrcOf.remove(code);
                    MapItem[] arr = (s != null && s == 1) ? vDirItems : dirItems;
                    MapItem[] other = arr == vDirItems ? dirItems : vDirItems;
                    MapItem remain = null;
                    for (MapItem m : down.values()) if (m.dir == it.dir) remain = m;
                    arr[it.dir] = remain;
                    // 当前这套松完了、另一套还按着 → 交还给另一套
                    if (!hasDir(arr) && hasDir(other)) activeSrc = (arr == vDirItems) ? 0 : 1;
                } else {
                    MapItem remain = null;
                    for (MapItem m : down.values()) if (m.dir == it.dir) remain = m;
                    dirItems[it.dir] = remain;
                }
                applyDirs();
            } else if (it.mode == MapItem.MODE_HOLD && inj != null) {
                inj.release(it.id);
            }
            return true;
        }
        return false;
    }

    private int px(MapItem m) { return m.x + Cfg.offsetX(this) + m.ox; }

    private int py(MapItem m) { return m.y + Cfg.offsetY(this) + m.oy; }

    private MapItem usable(MapItem m) {
        return (m != null && m.positioned() && m.enabled) ? m : null;
    }

    /** 方向键共用一根手指：单方向点按，两个方向滑到两点中间，形成斜向。 */
    private int[] wheelCenter() {
        String fg = curFg;
        if (fg == null || fg.length() == 0) fg = lastPkg;
        if (fg == null || fg.length() == 0) {
            try { fg = foreground(); } catch (Throwable ignored) {}
        }
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return null;
        for (MapItem m : items) {
            if (m.kind != MapItem.KIND_WHEEL || !m.positioned()) continue;
            if (!Cfg.active(m, this, fg)) continue;
            return new int[]{m.x + Cfg.offsetX(this) + m.ox, m.y + Cfg.offsetY(this) + m.oy};
        }
        return null;
    }

    private int dirCenterX(MapItem up, MapItem dn, MapItem left, MapItem right) {
        if (left != null && right != null) return (px(left) + px(right)) / 2;
        if (left != null) return px(left);
        if (right != null) return px(right);
        int s = 0, n = 0;
        if (up != null) { s += px(up); n++; }
        if (dn != null) { s += px(dn); n++; }
        return n == 0 ? 0 : s / n;
    }

    private int dirCenterY(MapItem up, MapItem dn, MapItem left, MapItem right) {
        if (up != null && dn != null) return (py(up) + py(dn)) / 2;
        if (up != null) return py(up);
        if (dn != null) return py(dn);
        int s = 0, n = 0;
        if (left != null) { s += py(left); n++; }
        if (right != null) { s += py(right); n++; }
        return n == 0 ? 0 : s / n;
    }

    private double viewUx = 0, viewUy = 0;
    private float viewDist = 0;
    private int viewCx = 0, viewCy = 0;

    private final Runnable viewTick = new Runnable() {
        @Override public void run() {
            if (!joyDown || inj == null) return;
            if (Cfg.antiOn(MapService.this) && activeSrc != 1) return;   // 已被另一套接管
            MapItem v = viewItem();
            if (v == null || v.viewMode != 0) return;
            float max = viewMaxDist();
            viewDist += Math.max(1, v.vspeed) * 0.04f;
            if (viewDist > max) viewDist = max;
            int tx = viewCx + (int) Math.round(viewUx * viewDist);
            int ty = viewCy + (int) Math.round(viewUy * viewDist);
            // 位置没变就别再注入：注入是单通道，一直推同一位置会把方向键的按下顶掉
            if (tx != lastJoyX || ty != lastJoyY) viewStep(tx, ty, 40);
            h.postDelayed(this, 40);
        }
    };

    private MapItem wheelItem() {
        String fg = curFg;
        if (fg == null || fg.length() == 0) fg = lastPkg;
        if (fg == null || fg.length() == 0) {
            try { fg = foreground(); } catch (Throwable ignored) {}
        }
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return null;
        for (MapItem m : items) {
            if (m.kind != MapItem.KIND_WHEEL || !m.enabled || !m.positioned()) continue;
            if (!Cfg.active(m, this, fg)) continue;
            return m;
        }
        return null;
    }

    private MapItem viewItem() {
        String fg = curFg;
        if (fg == null || fg.length() == 0) fg = lastPkg;
        if (fg == null || fg.length() == 0) {
            try { fg = foreground(); } catch (Throwable ignored) {}
        }
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return null;
        for (MapItem m : items) {
            // 视野滑动不用定位：圆心由「键盘滑动范围」/键位位置/屏幕中心兜底
            if (m.kind != MapItem.KIND_VIEW || !m.enabled) continue;
            if (!Cfg.active(m, this, fg)) continue;
            return m;
        }
        return null;
    }

    private boolean hasDir(MapItem[] arr) {
        for (int i = 1; i < arr.length; i++) if (arr[i] != null) return true;
        return false;
    }

    /** 这套配置的四个方向键里，有没有正按着的。 */
    private boolean sourceHeld(MapItem cfg) {
        if (cfg == null) return false;
        for (int i = 1; i <= 4; i++) {
            int code = cfg.dirKey(i);
            if (code >= 0 && down.containsKey(code)) return true;
        }
        return false;
    }

    private float accX = 0, accY = 0;
    private boolean flushQueued = false;
    /** mouseFlush 是否已排队（不依赖 API 29 的 hasCallbacks）。 */
    private boolean mouseFlushPending = false;
    private int idleRetry = 0;

    /** 鼠标停手多久后松开手指（游戏按帧采样，太短会漏掉这段拖动）。 */
    private static final int MOUSE_IDLE_MS = 250;
    /** 最后一次真实鼠标事件时刻：idle 判定用它，不看 accX/accY（flush 后清零是正常的）。 */
    private long lastMouseEventAt = 0;
    /** 越界绕行的日志节流（绕行会连续发生，别把日志刷爆）。 */
    private long lastWrapLog = 0;

    /** 鼠标停下后松开手指：让游戏收到一次完整的「按下—移动—抬起」。 */
    private final Runnable mouseIdle = new Runnable() {
        @Override public void run() {
            if (!mouseHeld) return;
            long now = SystemClock.uptimeMillis();
            if (mouseFlushPending) return;                          // 还有待发位移
            long idle = now - lastMouseEventAt;
            if (idle < MOUSE_IDLE_MS) {
                h.postDelayed(this, MOUSE_IDLE_MS - idle + 5);      // 不够久就补排，别断链
                return;
            }
            accX = 0;
            accY = 0;
            Diag.add("视角静止 " + (now - lastMouseEventAt) + "ms，松开 -2");
            if (inj != null) {
                inj.release(MOUSE_ID);
                if (inj.heldIds().contains(MOUSE_ID)) {
                    if (idleRetry < 2) {
                        idleRetry++;
                        Diag.add("松开 -2 未生效，250ms 后重试 " + idleRetry);
                        h.postDelayed(this, 250);
                        return;   // mouseHeld 仍为 true，重试才能进来
                    }
                    Diag.add("松开 -2 连续失败，放弃（下次移动会重新按下）");
                }
            }
            mouseHeld = false;   // 只有真的松开（或放弃）之后才置 false
            idleRetry = 0;
        }
    };

    private final Runnable mouseFlush = new Runnable() {
        @Override public void run() {
            flushQueued = false;
            mouseFlushPending = false;
            if (inj == null) return;
            MapItem v = mouseView();
            if (v == null) {
                accX = 0;
                accY = 0;
                if (mouseHeld) {
                    mouseHeld = false;
                    inj.release(MOUSE_ID);
                }
                return;
            }
            // 圆心：优先用「鼠标移动范围」里定位过的圆心，没定位过就退回视野键位 / 屏幕中心
            int mcx = Cfg.mouseCx(MapService.this), mcy = Cfg.mouseCy(MapService.this);
            int cx = mcx >= 0 ? mcx
                    : (v.positioned() ? v.x + Cfg.offsetX(MapService.this) + v.ox
                    : getResources().getDisplayMetrics().widthPixels / 2);
            int cy = mcy >= 0 ? mcy
                    : (v.positioned() ? v.y + Cfg.offsetY(MapService.this) + v.oy
                    : getResources().getDisplayMetrics().heightPixels / 2);
            float k = Math.max(0.2f, v.vsens / 100f);
            int dx = (int) Math.max(-260, Math.min(260, accX * k * 2.2f));
            int dy = (int) Math.max(-260, Math.min(260, accY * k * 2.2f));
            accX = 0;
            accY = 0;
            if (dx == 0 && dy == 0) return;

            int pct = Cfg.mouseRangePct(MapService.this);
            int mrad = pct <= 0 ? 0 : Math.min(
                    MapService.this.getResources().getDisplayMetrics().widthPixels,
                    MapService.this.getResources().getDisplayMetrics().heightPixels) * pct / 100;

            // 第一次按下：从视野中心滑出这一帧的位移（一出手就超出圆圈就收回来）
            if (!mouseHeld) {
                int tx = cx + dx, ty = cy + dy;
                if (mrad > 0) {
                    int[] c = clampInCircle(cx, cy, tx, ty, mrad);
                    tx = c[0];
                    ty = c[1];
                }
                if (inj.holdPath(MOUSE_ID, cx, cy, tx, ty, 18)) {
                    mouseHeld = true;
                    mouseX = tx;
                    mouseY = ty;
                }
                return;
            }

            // 手指一直保持按住，每帧只往前推这一帧的位移；游戏按帧采样也不会漏
            int tx = mouseX + dx;
            int ty = mouseY + dy;
            boolean solo = !otherFingersHeld();
            if (mrad > 0 && solo) {
                // 只有鼠标一根手指：走圆形范围，越界就在对面圆边上重按（不拖过去，所以不甩）
                float vx = tx - cx, vy = ty - cy;
                float dist = (float) Math.hypot(vx, vy);
                if (dist > mrad) {
                    float ux = vx / dist, uy = vy / dist;
                    int nx = Math.round(cx - ux * mrad * 0.92f);
                    int ny = Math.round(cy - uy * mrad * 0.92f);
                    inj.rebase(MOUSE_ID, nx, ny);
                    mouseX = nx;
                    mouseY = ny;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastWrapLog > 200) {
                        lastWrapLog = now;
                        Diag.add("视角越界，绕到对面 " + nx + "," + ny);
                    }
                    return;
                }
            } else if (!solo) {
                // 别的键（移动/摇杆）还按着时绝不绕行：
                // 绕行只有两种做法，都试过了——新按下手指游戏会判成双指缩放、视角不转；
                // 续接滑过去那一帧就是一次大转角，画面抽搐。
                // 所以这段只把手指限制在屏幕内，始终是同一根手指，视角才顺；
                // 停手 250ms 会自动松开，下一次按下又从圆心重新开始。
                int w = getResources().getDisplayMetrics().widthPixels;
                int h = getResources().getDisplayMetrics().heightPixels;
                tx = Cfg.clamp(tx, 64, Math.max(64, w - 64));
                ty = Cfg.clamp(ty, 64, Math.max(64, h - 64));
            } else {
                int radius = (int) (Math.min(getResources().getDisplayMetrics().widthPixels,
                        getResources().getDisplayMetrics().heightPixels) * 0.45f);
                if (Math.hypot(tx - cx, ty - cy) > Math.max(120, radius)) {
                    // 没设范围又甩得太远：抬起后在中心重新按下，只补这一帧
                    inj.release(MOUSE_ID);
                    mouseHeld = false;
                    int nx = cx + dx, ny = cy + dy;
                    if (inj.holdPath(MOUSE_ID, cx, cy, nx, ny, 18)) {
                        mouseHeld = true;
                        mouseX = nx;
                        mouseY = ny;
                    }
                    return;
                }
            }
            inj.move(MOUSE_ID, tx, ty, 16);
            mouseX = tx;
            mouseY = ty;
        }
    };

    /** 除鼠标手指外，是否还有别的手指按着（移动/摇杆/技能键）。 */
    private boolean otherFingersHeld() {
        if (inj == null) return false;
        List<Integer> ids = inj.heldIds();
        for (int i = 0; i < ids.size(); i++) {
            Integer id = ids.get(i);
            if (id != null && id != MOUSE_ID) return true;
        }
        return false;
    }

    /** 把 (x,y) 收进以 (cx,cy) 为圆心、r 为半径的圆里（留一点余量，别贴着边）。 */
    private int[] clampInCircle(int cx, int cy, int x, int y, int r) {
        float vx = x - cx, vy = y - cy;
        float d = (float) Math.hypot(vx, vy);
        if (d <= r || d < 0.001f) return new int[]{x, y};
        float s = (r * 0.92f) / d;
        return new int[]{Math.round(cx + vx * s), Math.round(cy + vy * s)};
    }

    /** 鼠标移动 -> 视角转动：按住一根手指连续滑动，停下约 110ms 才松开。 */
    public void mousePan(float dx, float dy) {
        lastMouseEventAt = SystemClock.uptimeMillis();
        accX += dx;
        accY += dy;
        idleRetry = 0;                            // 又动了：重试次数清零
        h.removeCallbacks(mouseIdle);
        h.postDelayed(mouseIdle, MOUSE_IDLE_MS);   // 每次鼠标事件重置空闲计时
        if (!flushQueued) {
            flushQueued = true;
            mouseFlushPending = true;
            h.postDelayed(mouseFlush, 16);   // 33ms 合并一次位移，别让视角注入把方向键挤掉
        }
    }

    public MapItem mouseView() {
        String fg = curFg;
        if (fg == null || fg.length() == 0) fg = lastPkg;
        if (fg == null || fg.length() == 0) {
            try { fg = foreground(); } catch (Throwable ignored) {}
        }
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return null;
        MapItem any = null;
        for (MapItem m : items) {
            if (m.kind != MapItem.KIND_VIEW || !m.enabled || m.vinput != 1) continue;
            if (!m.matches(fg)) continue;
            if (Cfg.active(m, this, fg)) return m;
            if (any == null) any = m;
        }
        // 当前方案里没有就用找到的这条：面板上能点「接管鼠标」，注入就得跟着走
        return any;
    }

    private boolean dirOn(int i) {
        MapItem m = dirItems[i];
        return m != null && m.enabled;
    }

    /** 视野滑动：方向键只用来表示方向，不需要定位；触点从视野中心往外走。 */
    /** 键盘滑动的圆形范围：越界就返回圆心对面的坐标（没越界返回 null）。 */
    private int[] viewWrap(int tx, int ty) {
        int pct = Cfg.viewRangePct(this);
        if (pct <= 0 || inj == null) return null;
        int cx = Cfg.viewCx(this), cy = Cfg.viewCy(this);
        if (cx < 0 || cy < 0) { cx = viewCx; cy = viewCy; }
        if (cx <= 0 && cy <= 0) return null;   // 圆心还没定，不做绕行
        int gap = Math.min(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        int rad = (int) (gap * pct / 100f);
        if (rad <= 0) return null;
        float vx = tx - cx, vy = ty - cy;
        float dist = (float) Math.hypot(vx, vy);
        if (dist <= rad) return null;
        float ux = vx / dist, uy = vy / dist;
        return new int[]{Math.round(cx - ux * rad * 0.92f), Math.round(cy - uy * rad * 0.92f)};
    }

    /** 键盘滑动能滑到的最远距离（受范围设置限制）。 */
    private float viewMaxDist() {
        int gap = Math.min(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        float max = gap * 0.45f;
        int pct = Cfg.viewRangePct(this);
        if (pct > 0) max = Math.min(max, gap * pct / 100f);
        return max;
    }

    /** 键盘滑动的圆心：优先用「键盘滑动范围」里定的圆心，再退回键位位置，最后屏幕中心。 */
    private int[] viewCenter(MapItem v) {
        int x = Cfg.viewCx(this), y = Cfg.viewCy(this);
        if (x >= 0 && y >= 0) return new int[]{x, y};
        if (v != null && v.positioned())
            return new int[]{v.x + Cfg.offsetX(this) + v.ox, v.y + Cfg.offsetY(this) + v.oy};
        return new int[]{getResources().getDisplayMetrics().widthPixels / 2,
                getResources().getDisplayMetrics().heightPixels / 2};
    }

    /** 除视野滑动这根手指外，还有别的手指按着吗（走位 / 摇杆 / 技能键）。 */
    private boolean otherThanView() {
        if (inj == null) return false;
        List<Integer> ids = inj.heldIds();
        for (int i = 0; i < ids.size(); i++) {
            Integer id = ids.get(i);
            if (id != null && id != JOY_ID && id != MOUSE_ID) return true;
        }
        return false;
    }

    /**
     * 推一帧视野位移。别的键还按着时照抄鼠标那套：绝不绕行、绝不重按，
     * 只把手指限制在屏幕内 —— 走动中视角才不会和移动打架。
     * 独自滑动时才做圆形范围绕行（绕行直接 rebase，本帧就算处理完）。
     */
    private void viewStep(int tx, int ty, int ms) {
        if (inj == null) return;
        if (otherThanView()) {
            int w = getResources().getDisplayMetrics().widthPixels;
            int hh = getResources().getDisplayMetrics().heightPixels;
            int nx = Cfg.clamp(tx, 64, Math.max(64, w - 64));
            int ny = Cfg.clamp(ty, 64, Math.max(64, hh - 64));
            if (nx != lastJoyX || ny != lastJoyY) inj.move(JOY_ID, nx, ny, ms);
            lastJoyX = nx;
            lastJoyY = ny;
            return;
        }
        int[] wp = viewWrap(tx, ty);
        if (wp != null) {
            inj.rebase(JOY_ID, wp[0], wp[1]);
            lastJoyX = wp[0];
            lastJoyY = wp[1];
            Diag.add("键盘滑动越界，绕到对面 " + wp[0] + "," + wp[1]);
            return;
        }
        inj.move(JOY_ID, tx, ty, ms);
        lastJoyX = tx;
        lastJoyY = ty;
    }

    private void applyView(MapItem v, int dx, int dy) {
        if (v.vinput == 1) {
            // 鼠标滑动：等鼠标事件（Android 14 才有），方向键不再驱动
            return;
        }
        int[] c = viewCenter(v);
        viewCx = c[0];
        viewCy = c[1];
        if (dx == 0 && dy == 0) {
            h.removeCallbacks(viewTick);
            if (joyDown) {
                inj.release(JOY_ID);
                joyDown = false;
            }
            lastJoyX = Integer.MIN_VALUE;
            return;
        }
        double len = Math.hypot(dx, dy);
        viewUx = dx / len;
        viewUy = dy / len;
        if (v.viewMode == 1) {
            int d = Math.max(60, v.vdist);
            int tx = viewCx + (int) Math.round(viewUx * d);
            int ty = viewCy + (int) Math.round(viewUy * d);
            if (!joyDown) {
                if (inj.holdPath(JOY_ID, viewCx, viewCy, tx, ty, 150)) {
                    joyDown = true;
                    lastJoyX = tx;
                    lastJoyY = ty;
                }
            } else if (tx != lastJoyX || ty != lastJoyY) {
                viewStep(tx, ty, 120);
            }
            return;
        }
        if (!joyDown) {
            viewDist = 34f;
            int tx = viewCx + (int) Math.round(viewUx * viewDist);
            int ty = viewCy + (int) Math.round(viewUy * viewDist);
            if (inj.holdPath(JOY_ID, viewCx, viewCy, tx, ty, 40)) {
                joyDown = true;
                lastJoyX = tx;
                lastJoyY = ty;
                h.removeCallbacks(viewTick);
                h.postDelayed(viewTick, 60);
            }
        }
    }

    private int dirSrc = 0;   // 0 摇杆；1 视野滑动

    /** 是否还有方向键真的按着（不看 dirItems，避免过期条目让判断失真）。 */
    private boolean anyDirKeyDown() {
        for (int d = 1; d <= 4; d++) {
            MapItem m = dirItems[d];
            if (m != null && keyDown.containsKey(m.keyCode)) return true;
            MapItem v = vDirItems[d];
            if (v != null && keyDown.containsKey(v.keyCode)) return true;
        }
        return false;
    }

    private void applyDirs() {
        if (inj == null) return;
        boolean anti = Cfg.antiOn(this);
        MapItem[] arr = (anti && activeSrc == 1) ? vDirItems : dirItems;
        boolean viewOn = anti ? (activeSrc == 1) : (dirSrc == 1);
        MapItem view = viewItem();
        int wantMode = (view != null && viewOn) ? 1 : 0;
        if (wantMode != joyMode) {
            int old = joyMode;
            joyMode = wantMode;
            if (joyDown) {
                // 先抬手再按新位置，避免手指从摇杆区瞬移到视野区
                joyDown = false;
                inj.release(JOY_ID);
                Diag.add("模式切换 " + old + "->" + wantMode + "，先松开触点");
                h.removeCallbacks(modeReapply);   // 60ms 内多次切换只保留一次
                h.postDelayed(modeReapply, 60);
                return;
            }
        }
        if (view != null && viewOn) {
            int vdx = (arr[4] != null ? 1 : 0) - (arr[3] != null ? 1 : 0);
            int vdy = (arr[2] != null ? 1 : 0) - (arr[1] != null ? 1 : 0);
            applyView(view, vdx, vdy);
            return;
        }
        // 方向是否真的按着，以物理键为准（keyDown），不信 dirItems 里的残留条目
        for (int d = 1; d <= 4; d++) {
            MapItem m = arr[d];
            boolean on = m != null && keyDown.containsKey(m.keyCode);
            if (on != dirPhys[d]) {
                dirPhys[d] = on;
                dirGen++;
                if (on) {
                    pressedKeys[d] = m.keyCode;
                    Diag.add("keyDown " + DIR_NAME[d] + " gen=" + dirGen + " 键=" + m.keyCode);
                } else {
                    int k = pressedKeys[d];
                    pressedKeys[d] = 0;
                    Diag.add("keyUp " + DIR_NAME[d] + " gen=" + dirGen + " 键=" + k);
                }
            }
        }
        MapItem up = dirPhys[1] ? usable(arr[1]) : null;
        MapItem dn = dirPhys[2] ? usable(arr[2]) : null;
        MapItem left = dirPhys[3] ? usable(arr[3]) : null;
        MapItem right = dirPhys[4] ? usable(arr[4]) : null;
        int dx = (dirPhys[4] ? 1 : 0) - (dirPhys[3] ? 1 : 0);
        int dy = (dirPhys[2] ? 1 : 0) - (dirPhys[1] ? 1 : 0);
        // 探针：方向状态变化才打，避免刷屏
        String dirSig = dx + "," + dy + "," + joyDown + "," + zeroPending + "," + dirGen
                + dirPhys[1] + dirPhys[2] + dirPhys[3] + dirPhys[4];
        if (!dirSig.equals(lastDirSig)) {
            lastDirSig = dirSig;
            Diag.add("方向 dx=" + dx + " dy=" + dy
                    + " 上下左右=" + dirPhys[1] + dirPhys[2] + dirPhys[3] + dirPhys[4]
                    + " gen=" + dirGen
                    + " joyDown=" + joyDown + " 待松=" + zeroPending
                    + " 按着=" + keyDown.keySet());
        }
        if (dx == 0 && dy == 0) {
            if (joyDown && anyDirKeyDown()) {
                // 相反方向同时按着（互相抵消）：把摇杆滑回圆心，但手指绝不抬起
                zeroPending = false;
                h.removeCallbacks(zeroRelease);
                int[] c0 = wheelCenter();
                int mx = c0 != null ? c0[0] : joyCx;
                int my = c0 != null ? c0[1] : joyCy;
                if (mx != Integer.MIN_VALUE && (lastJoyX != mx || lastJoyY != my)) {
                    inj.move(JOY_ID, mx, my, 40);
                    lastJoyX = mx;
                    lastJoyY = my;
                }
                return;
            }
            // 方向键都抬起了：先等 55ms，滚动换向时不至于松手
            if (joyDown && !zeroPending) {
                zeroPending = true;
                h.postDelayed(zeroRelease, 55);
            }
            return;
        }
        if (zeroPending) {
            zeroPending = false;
            h.removeCallbacks(zeroRelease);
        }


        int[] wc = wheelCenter();
        int cx, cy;
        if (wc != null) {
            cx = wc[0];
            cy = wc[1];
        } else {
            cx = dirCenterX(up, dn, left, right);
            cy = dirCenterY(up, dn, left, right);
        }

        // 目标点：有定位的键位就用键位坐标，没有就用圆心 ∓ 默认半径
        int R = 170;
        int xL = left != null ? px(left) : cx - R;
        int xR = right != null ? px(right) : cx + R;
        int yU = up != null ? py(up) : cy - R;
        int yD = dn != null ? py(dn) : cy + R;
        int tx, ty;
        if (dx != 0 && dy != 0) {
            // 斜向取两条方向线的交点
            tx = dx < 0 ? xL : xR;
            ty = dy < 0 ? yU : yD;
        } else if (dx != 0) {
            tx = dx < 0 ? xL : xR;
            ty = cy;
        } else {
            tx = cx;
            ty = dy < 0 ? yU : yD;
        }

        if (!joyDown) {
            // 一律从圆心滑到目标点：游戏把“按下点”当摇杆原点，原地按下不会被识别成移动，
            // 所以单个方向键会偶发没反应，而两个键以上因为后面还有一次位移就正常。
            int[] from = startPoint(tx, ty, cx, cy, dx, dy);
            inj.setPivot(cx, cy);
            if (inj.holdPath(JOY_ID, from[0], from[1], tx, ty, 24)) {
                joyDown = true;
                joyCx = cx; joyCy = cy;
                lastJoyX = tx;
                lastJoyY = ty;
            } else if (inj.hold(JOY_ID, tx, ty)) {
                inj.setPivot(from[0], from[1]);
                joyDown = true;
                lastJoyX = tx;
                lastJoyY = ty;
            } else {
                inj.clearPivot();
            }
            return;
        }
        if (lastJoyX == Integer.MIN_VALUE) {
            inj.move(JOY_ID, tx, ty, 30);
            lastJoyX = tx;
            lastJoyY = ty;
            return;
        }
        if (tx == lastJoyX && ty == lastJoyY) return;

        double a0 = Math.atan2(lastJoyY - cy, lastJoyX - cx);
        double a1 = Math.atan2(ty - cy, tx - cx);
        double d = a1 - a0;
        while (d > Math.PI) d -= Math.PI * 2;
        while (d < -Math.PI) d += Math.PI * 2;

        if (Math.abs(d) < 0.03 || Math.abs(d) > Math.toRadians(140)) {
            inj.move(JOY_ID, tx, ty, Math.abs(d) > Math.toRadians(140) ? 70 : 30);
            lastJoyX = tx;
            lastJoyY = ty;
            return;
        }

        int steps = (int) Math.ceil(Math.abs(d) / 0.12);
        if (steps < 4) steps = 4;
        if (steps > 18) steps = 18;
        int dur = (int) Math.max(35, Math.min(100, Math.abs(d) * 60));
        float r0 = (float) Math.hypot(lastJoyX - cx, lastJoyY - cy);
        float r1 = (float) Math.hypot(tx - cx, ty - cy);
        int[] xs = new int[steps];
        int[] ys = new int[steps];
        for (int i = 1; i <= steps; i++) {
            double a = a0 + d * i / steps;
            float rr = r0 + (r1 - r0) * i / steps;
            xs[i - 1] = cx + Math.round((float) Math.cos(a) * rr);
            ys[i - 1] = cy + Math.round((float) Math.sin(a) * rr);
        }
        xs[steps - 1] = tx;
        ys[steps - 1] = ty;
        inj.movePath(JOY_ID, xs, ys, dur);
        lastJoyX = tx;
        lastJoyY = ty;
    }

    /** 按钮重建后等手势稳定，再补一个 MOVE；避免刚按下时续接失败。 */
    /** 摇杆起点：正常取圆心；圆心离目标太远或重合时，沿反方向退一段，保证一定产生位移。 */
    private int[] startPoint(int tx, int ty, int cx, int cy, int dx, int dy) {
        double dist = Math.hypot(tx - cx, ty - cy);
        if (dist >= 16 && dist <= 220) return new int[]{cx, cy};
        if (dist > 220) {
            double k = 220 / dist;
            return new int[]{(int) Math.round(tx + (cx - tx) * k),
                    (int) Math.round(ty + (cy - ty) * k)};
        }
        int len = 88;
        if (dy < 0) return new int[]{tx, ty + len};
        if (dy > 0) return new int[]{tx, ty - len};
        if (dx < 0) return new int[]{tx + len, ty};
        if (dx > 0) return new int[]{tx - len, ty};
        return new int[]{tx, ty + len};
    }

    private final java.util.Random rnd = new java.util.Random();

    /** 自动偏移：在以 (x,y) 为圆心、半径 r 的圆里随机取一个落点。 */
    private int[] jittered(int r, int x, int y) {
        if (r <= 0) return new int[]{x, y};
        double a = rnd.nextDouble() * Math.PI * 2;
        double d = Math.sqrt(rnd.nextDouble()) * r;
        int nx = x + (int) Math.round(Math.cos(a) * d);
        int ny = y + (int) Math.round(Math.sin(a) * d);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        nx = Cfg.clamp(nx, 2, dm.widthPixels - 2);
        ny = Cfg.clamp(ny, 2, dm.heightPixels - 2);
        return new int[]{nx, ny};
    }

    private void fire(MapItem it) {
        if (inj == null) return;
        // 加按新手指之前，先把“待松”的方向真正松开，别让新手势把它打断
        if (zeroPending) {
            zeroPending = false;
            h.removeCallbacks(zeroRelease);
            Diag.add("加按前提交待松方向 gen=" + dirGen);
            zeroRelease.run();
        }
        if (!it.positioned()) {
            Diag.add("键位「" + it.title() + "」还没有定位");
            Diag.lastError = "键位未定位";
            toast("「" + it.title() + "」还没定位，先在悬浮窗里定位");
            return;
        }
        int x = it.x + Cfg.offsetX(this) + it.ox;
        int y = it.y + Cfg.offsetY(this) + it.oy;
        if (!it.isSwipe()) {
            int[] jp = jittered(it.jitter, x, y);
            x = jp[0];
            y = jp[1];
        }
        if (it.isSwipe()) {
            final int sx = it.sx + Cfg.offsetX(this) + it.ox;
            final int sy = it.sy + Cfg.offsetY(this) + it.oy;
            if (it.mode == MapItem.MODE_DRAG) {
                // 拖动：先等设定好的延迟，再滑到终点
                final int dur = Math.max(80, it.dragMs);
                final int tx = x, ty = y;
                h.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (inj != null) inj.swipe(sx, sy, tx, ty, dur);
                    }
                }, Math.max(0, it.dragDelay));
            } else {
                inj.swipe(sx, sy, x, y, 130);
            }
            return;
        }
        if (it.mode == MapItem.MODE_TAP) {
            inj.tap(x, y, Cfg.tapMs(this));
        } else if (it.mode == MapItem.MODE_REPEAT) {
            startRepeat(it, x, y);
        } else {
            inj.hold(it.id, x, y);
        }
    }

    /** 长按触发：按住够久才执行；中途松开就取消。 */
    private void scheduleTrigger(final int code, final MapItem it) {
        cancelTrigger(code);
        Runnable r = new Runnable() {
            @Override public void run() {
                trigs.remove(code);
                if (!down.containsKey(code)) return;
                fire(it);
            }
        };
        trigs.put(code, r);
        h.postDelayed(r, Math.max(80, it.trigHold));
    }

    private void cancelTrigger(int code) {
        Runnable r = trigs.remove(code);
        if (r != null) h.removeCallbacks(r);
    }

    private void startRepeat(final MapItem it, final int x, final int y) {
        stopRepeat(it.id);
        final int gap = it.repeatMs > 0 ? it.repeatMs : Cfg.repeatMs(this);
        final int jr = it.jitter;
        Runnable r = new Runnable() {
            @Override public void run() {
                if (!activeItem(it) || inj == null) return;
                int[] p = jittered(jr, x, y);   // 连点每一发都换个落点
                inj.tap(p[0], p[1], Cfg.tapMs(MapService.this));
                h.postDelayed(this, gap);
            }
        };
        repeaters.put(it.id, r);
        h.post(r);
    }

    private void stopRepeat(int itemId) {
        Runnable r = repeaters.remove(itemId);
        if (r != null) h.removeCallbacks(r);
    }

    /** 这条键位现在是否处于「按下」状态（单键看按键表，组合看组合表）。 */
    private boolean activeItem(MapItem it) {
        if (it == null) return false;
        if (it.hasCombo()) return comboHeld.containsKey(it.id);
        return down.containsKey(it.keyCode);
    }

    private boolean allDown(int[] keys) {
        if (keys == null) return false;
        for (int k : keys) if (!keyDown.containsKey(k)) return false;
        return true;
    }

    /** 组合键按下判定；真的触发时返回 true，把这次按键吃掉，避免再触发单键映射。 */
    private boolean comboDown(int code, String fg) {
        if (fg == null || fg.length() == 0) return false;
        boolean fired = false;
        long now = SystemClock.uptimeMillis();
        for (MapItem it : items) {
            if (it.kind != MapItem.KIND_KEY || !it.hasCombo() || !it.enabled) continue;
            if (!MapItem.has(it.comboKeys, code)) continue;
            if (!Cfg.active(it, this, fg)) continue;
            if (it.combo == 0) {
                if (comboHeld.containsKey(it.id)) continue;
                if (!allDown(it.comboKeys)) continue;
                fire(it);
                comboHeld.put(it.id, it);
                comboTrigger.put(it.id, code);
                fired = true;
            } else {
                int step = seqStep.containsKey(it.id) ? seqStep.get(it.id) : 0;
                long last = seqAt.containsKey(it.id) ? seqAt.get(it.id) : 0L;
                if (now - last > 1500) step = 0;
                if (code == it.comboKeys[step]) {
                    step++;
                    seqAt.put(it.id, now);
                    if (step >= it.comboKeys.length) {
                        seqStep.put(it.id, 0);
                        fire(it);
                        if (!comboHeld.containsKey(it.id)) comboTrigger.put(it.id, code);
                        comboHeld.put(it.id, it);
                        fired = true;
                    } else {
                        seqStep.put(it.id, step);
                    }
                } else if (code == it.comboKeys[0]) {
                    seqStep.put(it.id, 1);
                    seqAt.put(it.id, now);
                } else {
                    seqStep.put(it.id, 0);
                }
            }
        }
        return fired;
    }

    /** 组合键松开：同时按——任一个键松开就结束；顺序按——等触发它的那个键松开。 */
    private void comboUp(int code) {
        if (comboHeld.isEmpty()) return;
        List<Integer> done = new ArrayList<>();
        for (Map.Entry<Integer, MapItem> e : comboHeld.entrySet()) {
            MapItem it = e.getValue();
            boolean end;
            if (it.combo == 0) {
                end = MapItem.has(it.comboKeys, code);
            } else {
                Integer t = comboTrigger.get(it.id);
                end = t != null && t == code;
            }
            if (end) done.add(e.getKey());
        }
        for (int id : done) {
            MapItem it = comboHeld.remove(id);
            comboTrigger.remove(id);
            if (it == null) continue;
            stopRepeat(id);
            if (it.mode == MapItem.MODE_HOLD && inj != null) inj.release(id);
        }
    }

    public void releaseAll() {
        for (Runnable r : repeaters.values()) h.removeCallbacks(r);
        repeaters.clear();
        for (Runnable r : trigs.values()) h.removeCallbacks(r);
        trigs.clear();
        down.clear();
        comboHeld.clear();
        comboTrigger.clear();
        seqStep.clear();
        seqAt.clear();
        keyDown.clear();
        mouseHeld = false;
        h.removeCallbacks(mouseIdle);
        for (int i = 0; i < dirItems.length; i++) { dirItems[i] = null; vDirItems[i] = null; }
        dirSrcOf.clear();
        activeSrc = 0;
        joyDown = false;
        joyTouching = false;
        h.removeCallbacks(viewTick);
        lastJoyX = Integer.MIN_VALUE;
        if (inj != null) { inj.clearPivot(); inj.releaseAll(); }
    }

    private void toast(String s) {
        long now = SystemClock.uptimeMillis();
        if (now - lastToastAt < 2500) return;
        lastToastAt = now;
        Notif.toast(this, s);
    }

    /** 屏幕上的滑动摇杆按下：先释放方向键摇杆，再用独立触点注入。 */
    public void joyDown(int x, int y) {
        if (inj == null) return;
        if (joyDown) {
            inj.release(JOY_ID);
            joyDown = false;
        }
        for (int i = 1; i < dirItems.length; i++) dirItems[i] = null;
        joyTouching = true;
        inj.hold(JOY_TOUCH_ID, x, y);
    }

    public void joyMove(int x, int y) {
        if (inj == null || !joyTouching) return;
        inj.move(JOY_TOUCH_ID, x, y, 20);
    }

    public void joyUp() {
        joyTouching = false;
        if (inj != null) inj.release(JOY_TOUCH_ID);
    }

    /** 接管鼠标时收到鼠标按键：当成一次普通按键走同一套映射。 */
    public void mouseButton(int code, boolean down) {
        if (code == 0) return;
        if (down) {
            lastMouseCode = code;
            lastMouseAt = SystemClock.uptimeMillis();
            mousePressCount++;
        }
        try {
            onKeyEvent(new KeyEvent(down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, code));
        } catch (Throwable t) {
            Diag.add("鼠标按键处理失败 " + t);
        }
    }

    public void testTap(int x, int y) {
        if (inj == null) { Notif.toast(this, "无障碍未开启"); return; }
        inj.tap(x, y, Cfg.tapMs(this));
    }

    public void testHold(int x, int y, int ms) {
        if (inj == null) { Notif.toast(this, "无障碍未开启"); return; }
        inj.hold(-999, x, y);
        h.postDelayed(new Runnable() {
            @Override public void run() { if (inj != null) inj.release(-999); }
        }, Math.max(50, ms));
    }

    /** 当前按着的物理按键，诊断页画键盘用。 */
    public List<Integer> pressedKeys() {
        return new ArrayList<>(keyDown.keySet());
    }

    public String chain() {
        if (inj == null) return "—";
        return inj.activeCount() + "  " + inj.chainInfo();
    }

    /** 策略四：一键转储内部按键状态表。 */
    /** 策略四：一键转储内部按键状态表。 */
    public String stateDump() {
        StringBuilder b = new StringBuilder();
        long now = SystemClock.uptimeMillis();
        b.append("按键表 ").append(keyDown.size()).append(" 个\n");
        for (Map.Entry<Integer, Long> e : keyDown.entrySet()) {
            b.append("  ").append(Keys.name(e.getKey()))
                    .append("   已按 ").append((now - e.getValue()) / 1000).append(" 秒\n");
        }
        b.append("映射中 ").append(down.size()).append(" 个\n");
        for (MapItem m : down.values()) {
            b.append("  ").append(m.title()).append("  id=").append(m.id).append('\n');
        }
        b.append("屏幕手指 ").append(inj == null ? "—" : inj.chainInfo()).append('\n');
        b.append("摇杆     ").append(joyDown ? "按住 " + lastJoyX + "," + lastJoyY : "未按");
        return b.toString();
    }

    public String diagText() {
        return "服务  " + (I == null ? "未连接" : "已连接")
                + "\n前台  " + safe(foreground())
                + "\n活动键  " + down.size()
                + "\n按住手指  " + (inj == null ? "—" : inj.activeCount())
                + "\n最近注入  " + Diag.lastInject;
    }

    private static String safe(String s) { return s == null || s.length() == 0 ? "—" : s; }

    public static String describe(MapItem it) {
        return it.title() + " · " + Keys.modeName(it.mode);
    }

    public static List<MapItem> all(Context c) { return Cfg.items(c); }
}
