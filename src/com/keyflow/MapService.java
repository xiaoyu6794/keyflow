package com.keyflow;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserManager;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/** 无障碍服务：拦截物理按键 → 注入屏幕触摸。 */
public class MapService extends AccessibilityService {
    public interface KeyCapture { void onCaptured(int code); }

    public static volatile MapService I;
    public static volatile KeyCapture capture;
    /** 连续捕获：悬浮窗「连续配置」时，每按一个键都会回调，直到置空。 */
    public static volatile KeyCapture liveCapture;
    /** 最近一次物理按键来自哪个输入设备（蓝牙键盘/手柄）；用于给键位标注设备。 */
    public static volatile int lastKeyDeviceId = -1;
    public static volatile String lastKeyDeviceName = "";
    public static volatile boolean lastKeyDeviceIsMouse = false;

    public static void noteKeyDevice(KeyEvent e) {
        if (e == null) return;
        int id = e.getDeviceId();
        if (id <= 0) return;
        lastKeyDeviceId = id;
        String name = "";
        try {
            android.view.InputDevice d = android.view.InputDevice.getDevice(id);
            if (d != null) name = d.getName();
        } catch (Throwable ignored) {}
        if (name == null) name = "";
        lastKeyDeviceName = name;
        lastKeyDeviceIsMouse = false;
    }

    /** 鼠标按键事件是合成 KeyEvent，没有设备号；单独记下真实鼠标设备。 */
    public static void noteMouseDevice(int id, String name) {
        lastKeyDeviceId = id > 0 ? id : -1;
        String n = name == null ? "" : name.trim();
        if (n.length() == 0) n = "鼠标";
        lastKeyDeviceName = n;
        lastKeyDeviceIsMouse = true;
    }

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
            MapItem[] arr = dirItems;
            int zdx = (arr[4] != null ? 1 : 0) - (arr[3] != null ? 1 : 0);
            int zdy = (arr[2] != null ? 1 : 0) - (arr[1] != null ? 1 : 0);
            boolean yield = Cfg.antiOn(MapService.this) && activeSrc == 1;   // 防干扰：让给视野滑动
            if (!yield && (zdx != 0 || zdy != 0)) { zeroPending = false; return; }   // 又按上了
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
    private TouchInjector inj;
    private boolean injShizuku = false;
    private volatile List<MapItem> items = new ArrayList<>();
    private long lastKeyAt = 0;
    private volatile String lastPkg = "";
    private long lastToastAt = 0;
    private boolean registered = false;

    private final BroadcastReceiver powerReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String a = intent == null ? null : intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                Diag.add("屏幕关闭，松开全部");
                resetFgRetry();
                applyForegroundUnknown("screen-off", 0);
                releaseAll();
            } else if (Intent.ACTION_SCREEN_ON.equals(a) || Intent.ACTION_USER_PRESENT.equals(a)) {
                startForegroundTracking();
            }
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
        TouchInjector in = inj;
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

    private int lastFailsSeen = 0;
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
            // 注入自愈：一直失败说明注入后端坏了（如 Shizuku 代理被清、无障碍手势被系统丢掉），
            // 直接重建注入后端，不然就是「怎么按都没反应」。
            if (Diag.fails != lastFailsSeen) {
                if (Diag.fails - lastFailsSeen >= 3) {
                    Diag.add("注入连续失败 " + (Diag.fails - lastFailsSeen) + " 次，重建注入后端");
                    Diag.lastError = "注入失败自动重建";
                    try { if (inj != null) { inj.releaseAll(); inj.shutdown(); } } catch (Throwable ignored) {}
                    inj = null;
                    injShizuku = !Cfg.actShizuku(MapService.this);   // 骗过 syncInjectorMode 的重建判断
                    syncInjectorMode();
                    Notif.toast(MapService.this, "注入已自动复位，再按一下键试试");
                }
                lastFailsSeen = Diag.fails;
            }
            h.postDelayed(this, 3000);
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
        resetForegroundForReconnect();
        Diag.service = "已连接";
        Diag.add("触点分配 PIVOT_ID=-1 JOY_ID=-1 MOUSE_ID=-2 JOY_TOUCH_ID=-3 已生效");
        Diag.add("无障碍服务已连接 · 保持方式=" + Cfg.holdStyle(this)
                + " 重建=" + Cfg.rebuildMs(this) + "ms");
        inj = null;
        syncInjectorMode();
        checkUpgrade();   // 必须在 inj 创建之后
        reload();
        try {
            IntentFilter fi = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            fi.addAction(Intent.ACTION_SCREEN_ON);
            fi.addAction(Intent.ACTION_USER_PRESENT);
            registerReceiver(powerReceiver, fi);
            registered = true;
        } catch (Throwable ignored) {}
        h.removeCallbacks(watchdog);
        h.postDelayed(watchdog, 5000);
        h.removeCallbacks(sweeper);
        h.postDelayed(sweeper, 800);
        Notif.ensureChannels(this);
        startForegroundTracking();
    }

    // ---------------- 方案热键 / 宏 ----------------

    private Runnable hkHoldRun;
    private int hkHoldCode = -1;
    private String hkSeqId = "";
    private int hkSeqAt = 0;
    private long hkSeqAtMs = 0;

    /** 按下的键是不是某个方案的热键；命中就切方案，并吃掉这个键。 */
    private boolean hotkeyDown(int code, String fg, long now) {
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return false;
        java.util.Map<String, Hotkeys.Hk> all = Hotkeys.all(this, fg);
        if (all.isEmpty()) return false;
        for (java.util.Map.Entry<String, Hotkeys.Hk> e : all.entrySet()) {
            final String layout = e.getKey();
            final Hotkeys.Hk hk = e.getValue();
            if (!hk.valid()) continue;
            boolean hit = false;
            if (hk.keys.length == 1) {
                hit = hk.keys[0] == code;
            } else if (hk.combo == Hotkeys.COMBO_SIM) {
                // 同时按：这个键属于组合，且其余键此刻都按着
                if (MapItem.has(hk.keys, code)) {
                    hit = true;
                    for (int k : hk.keys) {
                        if (k != code && !keyDown.containsKey(k)) { hit = false; break; }
                    }
                }
            } else {
                // 顺序按：按录制顺序逐个命中，超时重来
                String id = fg + "|" + layout;
                if (!id.equals(hkSeqId) || now - hkSeqAtMs > 1200) hkSeqAt = 0;
                hkSeqId = id;
                hkSeqAtMs = now;
                if (code == hk.keys[hkSeqAt]) {
                    hkSeqAt++;
                    hit = hkSeqAt >= hk.keys.length;
                    if (hit) hkSeqAt = 0;
                } else {
                    hkSeqAt = code == hk.keys[0] ? 1 : 0;
                }
            }
            if (!hit) continue;
            if (hk.trig == Hotkeys.TRIG_HOLD) {
                cancelHotkeyHold(code);
                hkHoldCode = code;
                hkHoldRun = new Runnable() {
                    @Override public void run() {
                        hkHoldRun = null;
                        switchToLayout(layout);
                    }
                };
                h.postDelayed(hkHoldRun, Math.max(150, hk.holdMs));
            } else {
                switchToLayout(layout);
            }
            return true;
        }
        return false;
    }

    private void cancelHotkeyHold(int code) {
        if (hkHoldRun != null && hkHoldCode == code) {
            h.removeCallbacks(hkHoldRun);
            hkHoldRun = null;
            hkHoldCode = -1;
        }
    }

    private void switchToLayout(String layout) {
        String fg = lastPkg;
        if (fg == null || fg.length() == 0) return;
        if (layout.equals(Cfg.activeLayout(this, fg))) {
            Notif.toast(this, "当前就是「" + layout + "」");
            return;
        }
        Cfg.switchLayout(this, fg, layout);
        Notif.toast(this, "已切到「" + layout + "」");
        Diag.add("方案热键 → " + layout);
    }

    /** 绑了宏的键：按下就把整串回放一遍。 */
    private boolean macroDown(int code, String fg) {
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return false;
        Macros.Macro m = Macros.byKey(this, fg, code);
        if (m == null) return false;
        playMacro(m);
        return true;
    }

    private volatile boolean macroPlaying = false;
    private int macroGen = 0;

    /**
     * 按「执行次数 / 执行速率」把宏里的步骤挨个打出去。
     * 关键点（上一版全踩了）：
     *  1. 一次只跑一个宏；执行中再按一次触发键＝停下（不会越按越乱、也不会停不下来）。
     *  2. 严格串行：上一步手势要跑完（dur）再走下一步，间隔取「录制间隔 / 最小 6ms」里的大者，
     *     否则新手势会把还在飞的那条取消掉 —— 表现就是「顺序错乱、有几个动作没出来」。
     *  3. 循环执行（次数 >1）的时间轴是连续的，不再每次都从 0 开始把几遍叠在一起。
     *  4. 开始前先松开所有手指、清掉摇杆状态；结束后再松一次并清摇杆 ——
     *     否则宏里那些「圆心→方向」的滑动会留下幽灵手指，续接心跳一直抢手势，按键就全失灵了。
     */
    public void playMacro(final Macros.Macro m) {
        if (m == null || m.steps == null || m.steps.isEmpty()) {
            Notif.toast(this, "这个宏还没有录制内容");
            return;
        }
        if (inj == null) {
            Notif.toast(this, "注入后端没准备好");
            return;
        }
        if (macroPlaying) {              // 再按一次＝停，别叠出第二遍
            stopMacro();
            Notif.toast(this, "已停止宏");
            return;
        }
        final float scale = 100f / Cfg.clamp(m.speed, 30, 300);
        final int times = Cfg.clamp(m.times, 1, 999);
        final java.util.ArrayList<Macros.Step> flat = new java.util.ArrayList<>();
        for (int rep = 0; rep < times; rep++) flat.addAll(m.steps);
        Notif.toast(this, "执行「" + m.name + "」" + (times > 1 ? " × " + times : ""));
        macroPlaying = true;
        final int gen = ++macroGen;
        resetJoyForMacro();
        Diag.add("宏执行开始：" + m.name + " 步=" + m.steps.size() + " 次=" + times
                + " 速率=" + speedTextStatic(m.speed));
        final int[] idx = {0};
        h.post(new Runnable() {
            @Override public void run() {
                if (gen != macroGen) return;
                if (inj == null) { endMacro(gen, "注入后端没了"); return; }
                if (idx[0] >= flat.size()) { endMacro(gen, "跑完"); return; }
                Macros.Step st = flat.get(idx[0]++);
                long dur = st.type == Macros.STEP_SWIPE
                        ? Math.max(40, Math.round(st.dur * scale))
                        : Math.max(24, Math.round(st.dur * scale));
                try {
                    if (st.type == Macros.STEP_SWIPE) {
                        inj.swipe(st.x, st.y, st.x2, st.y2, (int) Math.min(1200, dur));
                    } else {
                        inj.tap(st.x, st.y, (int) Math.min(1200, dur));
                    }
                } catch (Throwable t) {
                    Diag.add("宏执行出错（第 " + idx[0] + " 步）" + t);
                }
                // 下一步的等待：先等这一步的手势跑完，再加上它记录的间隔（太挤就补 6ms）
                long wait = dur;
                if (idx[0] < flat.size()) {
                    Macros.Step nx = flat.get(idx[0]);
                    long gap = Math.round(Math.max(0, nx.gap) * scale);
                    wait = Math.max(dur + 6, dur + gap);
                } else {
                    wait = dur + 30;
                }
                h.postDelayed(this, wait);
            }
        });
    }

    private static String speedTextStatic(int speed) {
        return String.format("%.1f倍", speed / 100f);
    }

    /** 再按一次触发键 / 退出等场景：立刻停掉宏。 */
    public void stopMacro() {
        if (!macroPlaying) return;
        macroGen++;
        macroPlaying = false;
        Diag.add("宏执行被停止");
        resetJoyForMacro();
    }

    private void endMacro(int gen, String why) {
        if (gen != macroGen) return;
        macroPlaying = false;
        resetJoyForMacro();
        Diag.add("宏执行结束：" + why);
    }

    /**
     * 宏用的是整屏手势，不能和「按住的键位 / 摇杆」共用同一批笔画：
     * 先把手指全松开、摇杆状态清干净，宏跑完再清一次，避免留下幽灵手指。
     */
    private void resetJoyForMacro() {
        for (int d = 1; d <= 4; d++) {
            dirPhys[d] = false;
            pressedKeys[d] = 0;
            dirItems[d] = null;
            vDirItems[d] = null;
        }
        dirGen++;
        joyDown = false;
        zeroPending = false;
        h.removeCallbacks(zeroRelease);
        lastJoyX = Integer.MIN_VALUE;
        lastJoyY = Integer.MIN_VALUE;
        viewDown = false;
        lastViewX = Integer.MIN_VALUE;
        lastViewY = Integer.MIN_VALUE;
        if (inj != null) {
            try {
                inj.releaseAll();     // 只松手 + 清摇杆原点；绝不 hardReset（Shizuku 那边会把代理一起清掉）
                inj.clearPivot();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 悬浮窗录制宏时要借注入器把手势转给游戏。 */
    public TouchInjector injector() { return inj; }

    public void reload() {
        syncInjectorMode();
        items = Cfg.items(this);
        if (OverlayService.I != null) OverlayService.I.refreshAll();
        Diag.add("已载入 " + items.size() + " 个键位");
    }

    /** 无障碍 ↔ Shizuku 输入注入切换；旧后端的触点先全部抬起。 */
    public void onActivationChanged() {
        syncInjectorMode();
        requestForegroundRefresh("activation", 0);
    }

    private void syncInjectorMode() {
        boolean want = Cfg.actShizuku(this);
        if (inj != null && want == injShizuku) return;
        if (inj != null) {
            try { inj.releaseAll(); } catch (Throwable ignored) {}
            try { inj.shutdown(); } catch (Throwable ignored) {}
        }
        injShizuku = want;
        inj = want ? new ShizukuTouchInjector(this) : new Injector(this);
        Diag.add("输入注入后端: " + (want ? "Shizuku IInputManager" : "无障碍 dispatchGesture"));
    }

    @Override public void onDestroy() {
        Diag.service = "未连接";
        Diag.add("无障碍服务断开");
        stopForegroundTracking();
        releaseAll();
        if (inj != null) inj.shutdown();
        h.removeCallbacks(watchdog);
        h.removeCallbacks(sweeper);
        if (registered) {
            try { unregisterReceiver(powerReceiver); } catch (Throwable ignored) {}
            registered = false;
        }
        I = null;
        super.onDestroy();
    }

    @Override public void onInterrupt() {
        releaseAll();
    }

    // ============ 前台识别：后台异步刷新，按键路径只读缓存 ============
    // 查询无障碍节点可能阻塞到目标应用响应（目标忙/冻结时可达数秒），
    // 所以只在 kf-foreground 线程做，onKeyEvent 里绝不调用 getWindows/getRoot。
    private static final long FG_DEBOUNCE_MS = 150L;
    private static final long FG_STALE_MS = 5000L;
    private static final long FG_USAGE_LOOKBACK_MS = 5L * 60L * 1000L;
    private static final long FG_USAGE_MAX_AGE_MS = 60L * 1000L;
    /** Android 14 常把 launcher 上报成最新 ACTIVITY_RESUMED：launcher 事件只认 3 秒内。 */
    private static final long FG_USAGE_HOME_MAX_AGE_MS = 3L * 1000L;
    private static final long FG_UNKNOWN_LOG_MS = 8000L;
    /** dumpsys window 较贵：事件驱动时缓存 0.5 秒，避免高频轮询。 */
    private static final long FG_SHIZUKU_CACHE_MS = 500L;
    /** 连续拿不到前台超过这个时长才转 UNKNOWN，短于它就是普通切换抖动、保留旧值。 */
    private static final long FG_UNKNOWN_AFTER_MS = 1500L;
    private static final long[] FG_RETRY_DELAYS = {500L, 1000L, 2000L, 4000L, 5000L};
    private static final int FG_KNOWN_WINDOWS_MAX = 64;
    /** 只用于映射判定的哨兵：让 UNKNOWN 时仍能匹配「全部应用」的默认键位。 */
    private static final String FG_UNKNOWN_MAP = "\u0000unknown";

    private volatile String fgEventPkg = "";
    private volatile String fgEventClass = "";
    private volatile long fgEventAt = 0;
    private volatile int fgEventKind = 0;   // 0 无、1 应用、2 桌面、3 键流 Activity
    private volatile int fgEventWinId = -1;
    /** 窗口 ID -> 包名（LRU）。窗口 ID 在系统运行期间不会复用；根节点暂时拿不到时靠它。 */
    private final LinkedHashMap<Integer, String> fgKnownWindows =
            new LinkedHashMap<Integer, String>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest) {
                    return size() > FG_KNOWN_WINDOWS_MAX;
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

    private HandlerThread fgThread;
    private Handler fgHandler;
    private volatile boolean destroyed = false;
    private volatile boolean fgRunning = false;
    private volatile UserManager fgUserManager;

    private Object shFgAm;
    private Method shFgGetTasks;
    private long shFgErrAt = 0;
    private boolean loggedShFgErr = false;

    private final Runnable fgRefresh = new Runnable() {
        @Override public void run() {
            synchronized (MapService.this) {
                fgRefreshPending = false;
                if (fgRunning) { fgPending = true; return; }
                fgRunning = true;
                fgPending = false;
            }
            try {
                probeForeground();
            } catch (Throwable t) {
                Diag.add("[ForegroundResolve] 刷新异常 " + t);
            } finally {
                boolean again;
                synchronized (MapService.this) {
                    fgRunning = false;
                    again = fgPending && !destroyed;
                    fgPending = false;
                }
                // 查询期间来了新的事件：本轮结果照常应用，随后再按最新窗口状态核对一次。
                if (again) requestForegroundRefresh("pending", 0);
            }
        }
    };

    private final Runnable fgRetryTask = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            requestForegroundRefresh("retry", 0);
        }
    };

    private Handler ensureFgHandler() {
        if (fgHandler != null) return fgHandler;
        synchronized (this) {
            if (fgHandler == null && !destroyed) {
                fgThread = new HandlerThread("kf-foreground");
                fgThread.start();
                fgHandler = new Handler(fgThread.getLooper());
            }
            return fgHandler;
        }
    }

    /** 请求一次后台前台核对；delay > 0 用于窗口事件防抖。多次请求合并，不取消进行中的查询。 */
    private void requestForegroundRefresh(String why, long delay) {
        Handler fh = ensureFgHandler();
        if (fh == null) return;
        boolean post = false;
        synchronized (this) {
            fgScheduledAt = SystemClock.uptimeMillis();
            if (fgRunning) {
                fgPending = true;
                return;
            }
            if (!fgRefreshPending) {
                fgRefreshPending = true;
                post = true;
            } else if (delay <= 0L) {
                // 已经排队的防抖刷新，遇到立即刷新就提前执行
                fh.removeCallbacks(fgRefresh);
                post = true;
            }
        }
        if (post) {
            if (delay <= 0L) fh.post(fgRefresh);
            else fh.postDelayed(fgRefresh, delay);
        }
    }

    /** 锁屏/解锁期间不猜测前台；解锁或亮屏后由广播重新开始。 */
    private boolean userUnlocked() {
        try {
            if (fgUserManager == null) {
                fgUserManager = (UserManager) getSystemService(Context.USER_SERVICE);
            }
            return fgUserManager == null || fgUserManager.isUserUnlocked();
        } catch (Throwable t) {
            return true;
        }
    }

    private void resetFgRetry() {
        fgRetryAttempt = 0;
        try { h.removeCallbacks(fgRetryTask); } catch (Throwable ignored) {}
    }

    private void scheduleFgRetry() {
        if (destroyed || !userUnlocked()) return;
        int idx = Math.min(fgRetryAttempt, FG_RETRY_DELAYS.length - 1);
        if (fgRetryAttempt < FG_RETRY_DELAYS.length) fgRetryAttempt++;
        long delay = FG_RETRY_DELAYS[idx];
        h.removeCallbacks(fgRetryTask);
        h.postDelayed(fgRetryTask, delay);
    }

    private void startForegroundTracking() {
        destroyed = false;
        resetFgRetry();
        checkUsageGrant();
        if (!userUnlocked()) {
            Diag.add("[ForegroundResolve] 等待解锁后开始");
            return;
        }
        ensureFgHandler();
        requestForegroundRefresh("service", 0);
    }

    /** 服务重连（包括被系统回收后重新绑定）时清掉旧会话缓存，重新从真实窗口开始识别。 */
    private void resetForegroundForReconnect() {
        lastPkg = "";
        lastPkgWall = 0;
        curFg = "";
        fgUnknown = true;
        fgUnknownSince = 0;
        fgSource = "";
        fgProbeAt = 0;
        fgWinCount = 0;
        fgWinNullRoot = 0;
        fgEventPkg = "";
        fgEventClass = "";
        fgEventAt = 0;
        fgEventKind = 0;
        fgEventWinId = -1;
        shizukuDumpsysAt = 0;
        shizukuDumpsysPkg = "";
        synchronized (fgKnownWindows) { fgKnownWindows.clear(); }
    }

    /**
     * 使用情况访问是可选兜底；MIUI/HyperOS 等会静默回收该权限、用户无感知。
     * 曾授予过、现在没了 → 限频提示一次，引导重新授权，而不是静默降级。
     */
    private void checkUsageGrant() {
        boolean has = FgAccess.usageAccess(this);
        if (has) {
            if (!Cfg.sp(this).getBoolean("usage_granted", false)) {
                Cfg.setBool(this, "usage_granted", true);
            }
            return;
        }
        if (!Cfg.sp(this).getBoolean("usage_granted", false)) return;   // 从未授予，不打扰
        long now = System.currentTimeMillis();
        if (now - usageRevokedAt < 24L * 60L * 60L * 1000L) return;      // 24h 限频
        usageRevokedAt = now;
        Notif.toast(this, "使用情况访问权限被系统回收，前台识别可能不准；去 设置 → 更多 → 后台保活与前台识别 重新授权");
        Diag.add("[ForegroundResolve] 使用情况访问权限被回收");
    }

    private void stopForegroundTracking() {
        destroyed = true;
        resetFgRetry();
        synchronized (this) {
            fgRefreshPending = false;
            fgPending = false;
            fgRunning = false;
        }
        Handler fh = fgHandler;
        fgHandler = null;
        if (fh != null) {
            try { fh.removeCallbacksAndMessages(null); } catch (Throwable ignored) {}
        }
        HandlerThread th = fgThread;
        fgThread = null;
        if (th != null) {
            try { th.quitSafely(); } catch (Throwable ignored) {}
        }
    }

    /** 系统弹窗 / 输入法 / 桌面 / 自己：都不算「正在玩的游戏」。 */
    private boolean fgNoise(String s) {
        if (s == null || s.length() == 0) return true;
        if (isSelf(s) || isHome(s) || noisePkg(s)) return true;
        if (s.equals("com.android.systemui") || s.startsWith("com.android.systemui.")) return true;
        if (s.equals("com.android.permissioncontroller")
                || s.equals("com.google.android.permissioncontroller")
                || s.equals("com.android.packageinstaller")
                || s.equals("com.google.android.packageinstaller")
                || s.equals("com.android.certinstaller")) return true;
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

    private String knownFgWindow(int windowId) {
        if (windowId < 0) return "";
        synchronized (fgKnownWindows) {
            String p = fgKnownWindows.get(windowId);
            return p == null ? "" : p;
        }
    }

    private void rememberFgWindow(int windowId, String pkg) {
        if (windowId < 0 || pkg == null || pkg.length() == 0) return;
        synchronized (fgKnownWindows) { fgKnownWindows.put(windowId, pkg); }
    }

    private static int fgWindowPriority(AccessibilityWindowInfo w) {
        try { if (w.isFocused()) return 0; } catch (Throwable ignored) {}
        try { if (w.isActive()) return 1; } catch (Throwable ignored) {}
        return 2;
    }

    private static int fgWindowLayer(AccessibilityWindowInfo w) {
        try { return w.getLayer(); } catch (Throwable t) { return 0; }
    }

    private static final class FgUsage {
        int kind = 0;   // 1 应用、2 桌面、3 键流
        String pkg = "";
        long ts = -1;
    }

    /** 后台兜底：UsageStats 最近一小时内最后一条前台事件（需要用户授予使用情况访问权限）。 */
    private FgUsage usageFg() {
        FgUsage out = new FgUsage();
        if (!FgAccess.usageAccess(this)) {
            checkUsageGrant();
            return out;
        }
        try {
            android.app.usage.UsageStatsManager us = (android.app.usage.UsageStatsManager)
                    getSystemService(Context.USAGE_STATS_SERVICE);
            if (us == null) return out;
            long now = System.currentTimeMillis();
            android.app.usage.UsageEvents ev = us.queryEvents(now - FG_USAGE_LOOKBACK_MS, now);
            if (ev == null) return out;
            android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
            String best = "";
            long bestTs = -1;
            int homeKind = 0;
            long homeTs = -1;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                if (t != android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
                        && t != android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) continue;
                String p = e.getPackageName();
                if (p == null || p.length() == 0) continue;
                long ts = e.getTimeStamp();
                if (isHome(p)) {
                    // launcher 常被误报成最新前台：只认 3 秒内的，否则丢弃，避免回退到旧桌面。
                    if (now - ts <= FG_USAGE_HOME_MAX_AGE_MS && ts > homeTs) { homeTs = ts; homeKind = 2; }
                } else if (isSelf(p)) {
                    if (now - ts <= FG_USAGE_HOME_MAX_AGE_MS && ts > homeTs) { homeTs = ts; homeKind = 3; }
                } else if (!fgNoise(p)) {
                    if (ts >= bestTs) { bestTs = ts; best = p; }
                }
            }
            // 太旧的前台事件不能当成「当前前台」：只认最近 FG_USAGE_MAX_AGE_MS 内的结果，
            // 否则服务被杀后很久再回来，会把早就退出的应用误判成还在前台。
            if (bestTs > 0 && now - bestTs > FG_USAGE_MAX_AGE_MS) bestTs = -1;
            if (homeTs > 0 && now - homeTs > FG_USAGE_MAX_AGE_MS) homeTs = -1;
            if (homeTs > bestTs && homeTs > 0) {
                out.kind = homeKind;
                out.ts = homeTs;
            } else if (bestTs > 0) {
                out.kind = 1;
                out.pkg = best;
                out.ts = bestTs;
            }
        } catch (Throwable t) {
            return out;
        }
        return out;
    }

    private static final Pattern SHIZUKU_PKG_ACT = Pattern.compile(
            "\\b([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+)/");

    /**
     * 最高优先级：Shizuku shell 读取 dumpsys window 的 mCurrentFocus / mFocusedApp。
     * 事件到来时缓存失效；无事件时最多 500ms 查一次，不做高频轮询。
     */
    private String fgLoggedPkg = "";

    private String shizukuDumpsysFg() {
        try {
            if (!Shizuku.pingBinder()) return "";
            if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) return "";
            long now = SystemClock.uptimeMillis();
            if (now - shizukuDumpsysAt < FG_SHIZUKU_CACHE_MS && shizukuDumpsysAt >= fgEventAt) {
                return shizukuDumpsysPkg;
            }
            shizukuDumpsysAt = now;
            String out = ShizukuActivation.runShell(
                    "dumpsys window windows 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp'", 1500L);
            String pkg = parseDumpsysWindow(out);
            shizukuDumpsysPkg = pkg;
            return pkg;
        } catch (Throwable t) {
            long now = SystemClock.uptimeMillis();
            if (!loggedShFgErr || now - shFgErrAt > 30000L) {
                loggedShFgErr = true;
                shFgErrAt = now;
                Diag.add("Shizuku dumpsys 前台查询失败 " + t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : ": " + t.getMessage()));
            }
            return "";
        }
    }

    private String parseDumpsysWindow(String out) {
        if (out == null || out.length() == 0) return "";
        String focus = "";
        String app = "";
        for (String line : out.split("\\r?\\n")) {
            if (line.contains("mCurrentFocus=")) {
                String p = pkgInDumpsysLine(line);
                if (p.length() > 0) focus = p;
            } else if (line.contains("mFocusedApp=")) {
                String p = pkgInDumpsysLine(line);
                if (p.length() > 0) app = p;
            }
        }
        if (focus.length() > 0 && !dumpsysNoise(focus)) return focus;
        if (app.length() > 0 && !dumpsysNoise(app)) return app;
        if (focus.length() > 0) return focus;
        return app;
    }

    private static String pkgInDumpsysLine(String line) {
        if (line == null) return "";
        Matcher m = SHIZUKU_PKG_ACT.matcher(line);
        String last = "";
        while (m.find()) last = m.group(1);
        return last;
    }

    private boolean dumpsysNoise(String s) {
        if (s == null || s.length() == 0) return true;
        if (s.equals("android") || s.startsWith("com.android.systemui")) return true;
        if (s.equals("com.android.permissioncontroller")
                || s.equals("com.google.android.permissioncontroller")
                || s.equals("com.android.packageinstaller")
                || s.equals("com.google.android.packageinstaller")
                || s.equals("com.android.certinstaller")) return true;
        String l = s.toLowerCase();
        return l.contains("inputmethod") || l.contains(".ime") || l.endsWith(".input")
                || l.startsWith("com.baidu.input") || l.startsWith("com.sohu.input")
                || l.startsWith("com.google.android.inputmethod");
    }

    /** 有 Shizuku 时，后台用 shell 身份读一次任务栈；dumpsys 不可用时的第二 Shizuku 兜底。 */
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

    /**
     * 一次前台采集，优先级：
     * 1) Shizuku dumpsys window（最高可靠性）→
     * 2) 无障碍窗口列表焦点/活动/最上层 → rootInActiveWindow →
     * 3) 无障碍事件线索 → Shizuku 任务栈 → UsageStats（最后兜底）。
     * 迟到/已关闭窗口的事件（窗口 ID 对不上当前焦点窗口）不采信。
     */
    private void probeForeground() {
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

    /** 事件入口：只记录线索（带窗口 ID），后台核对窗口焦点后再生效；不在这里查窗口。 */
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
        if (!userUnlocked()) return;
        resetFgRetry();
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            shizukuDumpsysAt = 0;
            requestForegroundRefresh("windows", FG_DEBOUNCE_MS);
            return;
        }
        CharSequence p = event.getPackageName();
        if (p == null) return;
        String s = p.toString();
        if (s == null || s.length() == 0) return;
        CharSequence cn = event.getClassName();
        String c = cn == null ? "" : cn.toString();
        if (!s.equals(fgLoggedPkg)) {
            fgLoggedPkg = s;
            Diag.add("[FgEvent] " + s + " · " + (c.length() > 44 ? c.substring(0, 44) : c));
        }
        int winId = -1;
        try { winId = event.getWindowId(); } catch (Throwable ignored) {}
        long now = SystemClock.uptimeMillis();
        int kind;
        String stored;
        if (isHome(s)) {
            kind = 2;
            stored = "";
        } else if (isSelf(s)) {
            // 只有键流自己的 Activity 才是真的切到了键流界面；悬浮球/面板等窗口事件不能清空游戏。
            if (!c.contains("Activity")) {
                requestForegroundRefresh("event-self", FG_DEBOUNCE_MS);
                return;
            }
            kind = 3;
            stored = "";
        } else if (fgNoise(s)) {
            requestForegroundRefresh("event-noise", FG_DEBOUNCE_MS);
            return;
        } else {
            kind = 1;
            stored = s;
        }
        fgEventKind = kind;
        fgEventPkg = stored;
        fgEventClass = c;
        fgEventWinId = winId;
        fgEventAt = now;
        requestForegroundRefresh("event", FG_DEBOUNCE_MS);
    }

    /** 主线程应用结果；只有真的变了才通知 Life / 悬浮层。 */
    private void applyForegroundResult(String pkg, String source, long elapsedMs) {
        if (destroyed || I != MapService.this) return;
        fgUnknown = false;
        fgUnknownSince = 0;
        String next = pkg == null ? "" : pkg;
        String prev = lastPkg == null ? "" : lastPkg;
        boolean changed = !next.equals(prev);
        lastPkg = next;
        lastPkgWall = System.currentTimeMillis();
        Diag.lastFg = next.length() == 0 ? "—" : next;
        resetFgRetry();
        if (!changed) return;
        Diag.add("[ForegroundResolve] " + source + " → " + (next.length() == 0 ? "空" : next)
                + "（" + elapsedMs + "ms）");
        if (next.length() > 0) {
            try { Life.targetForeground(this, next); } catch (Throwable ignored) {}
        }
        if (OverlayService.I != null) {
            try { OverlayService.I.onForegroundMaybeChanged(next); } catch (Throwable ignored) {}
        }
    }

    /**
     * 识别失败（权限缺失 / 锁屏 / 窗口空 / 服务异常）时进入 UNKNOWN：
     * 用哨兵值替换前台，禁用依赖前台的映射，回退到「全部应用」默认键位，
     * 绝不清空后静默沿用上一次的旧应用。
     */
    private void applyForegroundUnknown(String reason, long elapsedMs) {
        if (destroyed || I != MapService.this) return;
        fgUnknown = true;
        String prev = lastPkg == null ? "" : lastPkg;
        if (prev.equals(FG_UNKNOWN_MAP)) return;   // 已在 UNKNOWN，不重复通知
        lastPkg = FG_UNKNOWN_MAP;
        lastPkgWall = System.currentTimeMillis();
        Diag.lastFg = "?";
        Diag.add("[ForegroundResolve] UNKNOWN（" + reason + "）→ 禁用前台映射，回退「全部应用」默认"
                + "（" + elapsedMs + "ms）");
        if (OverlayService.I != null) {
            try { OverlayService.I.onForegroundMaybeChanged(""); } catch (Throwable ignored) {}
        }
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

    /** 桌面 launcher 的包名缓存：在桌面也算「不在任何应用里」。 */
    private volatile String homePkg = null;
    private volatile long homeResolvedAt = 0;

    private String resolveHomePkg() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo ri = getPackageManager()
                    .resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) return ri.activityInfo.packageName;
        } catch (Throwable ignored) {}
        return "";
    }

    private String homePackage() {
        if (homePkg != null) return homePkg;
        homePkg = resolveHomePkg();
        homeResolvedAt = SystemClock.uptimeMillis();
        if (homePkg == null) homePkg = "";
        return homePkg;
    }

    /** 换桌面后旧缓存会失效：每 60 秒重新解析一次默认 launcher，成本极低。 */
    private void refreshHomeIfStale() {
        long now = SystemClock.uptimeMillis();
        if (now - homeResolvedAt < 60_000L) return;
        homeResolvedAt = now;
        String h = resolveHomePkg();
        if (h.length() > 0) homePkg = h;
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
     * 当前前台包名：只读后台缓存，绝不在按键路径 fetch 窗口。
     * 识别失败时保留上一次已确认结果；桌面/键流自己是空串。
     */
    public String foreground() {
        long now = SystemClock.uptimeMillis();
        if (!fgRunning && now - fgProbeAt > FG_STALE_MS && now - fgScheduledAt > 1000L) {
            requestForegroundRefresh("read-stale", 0);
        }
        String s = lastPkg;
        return s == null ? "" : s;
    }

    /** 设置页授权使用情况访问、从系统设置返回时立刻重试一次前台识别。 */
    public static void refreshForeground(String why) {
        MapService s = I;
        if (s == null) return;
        s.shizukuDumpsysAt = 0;
        try { s.requestForegroundRefresh(why, 0); } catch (Throwable ignored) {}
    }

    /** 页面离开键流（回到游戏）后补一次延迟核对，避免漏掉窗口事件时一直显示键流自己。 */
    public static void refreshForegroundLater(String why, long delayMs) {
        MapService s = I;
        if (s == null) return;
        s.shizukuDumpsysAt = 0;
        try { s.requestForegroundRefresh(why, Math.max(0L, delayMs)); } catch (Throwable ignored) {}
    }

    public static String fgStatic() {
        MapService s = I;
        if (s == null) return "";
        try {
            String r = s.foreground();
            return FG_UNKNOWN_MAP.equals(r) ? "" : r;
        } catch (Throwable t) { return ""; }
    }

    /**
     * 录宏时的事件钩子：每次真正注入前告诉录制方「哪个键、按哪儿、什么时候」。
     * d>0 = 方向键（1 上 / 2 下 / 3 左 / 4 右）；sx,sy 非 0 表示要先把手指从这儿滑到 x,y
     * （摇杆/轮盘/视野都是「按下点当原点」，原地按不会被识别成移动）。
     */
    public interface MacroHook {
        void onKeyRecorded(MapItem it, int code, int d, int x, int y, int sx, int sy,
                           long downAt, long upAt, boolean down);
    }

    public static MacroHook macroHook;
    /** 录制诊断：录制期间没命中任何键位的按键（前台识别/方案不匹配时会一直涨）。 */
    public static volatile int recMiss = 0;
    /** 录制诊断：被方案热键 / 宏执行键 / 组合键吃掉的按键（这些本来就不该进录制）。 */
    public static volatile int recEaten = 0;

    /**
     * 录制用：方向键对应的真实手势「起点 → 目标点」。
     * 走位/摇杆按 applyDirs 的同一套几何算（圆心 → 方向点，起点用 startPoint 退一段），
     * 这样录下来的滑动轨迹和键盘实际注入的一致。
     */
    private int[] recDirGeo(int d, MapItem it) {
        int dm = getResources().getDisplayMetrics().widthPixels;
        int dn = getResources().getDisplayMetrics().heightPixels;
        boolean view = d >= 1 && d <= 4 && vDirItems[d] == it && it != null;
        int cx, cy;
        if (view) {
            MapItem vw = viewItem();
            cx = vw != null && vw.positioned() ? px(vw) : dm / 2;
            cy = vw != null && vw.positioned() ? py(vw) : dn / 2;
            int R = (int) (120 * getResources().getDisplayMetrics().density);
            int tx = d == 3 ? cx - R : (d == 4 ? cx + R : cx);
            int ty = d == 1 ? cy - R : (d == 2 ? cy + R : cy);
            return new int[]{cx, cy, tx, ty};
        }
        int[] wc = wheelCenter();
        if (wc != null) {
            cx = wc[0];
            cy = wc[1];
        } else {
            cx = dirCenterX(dirItems[1], dirItems[2], dirItems[3], dirItems[4]);
            cy = dirCenterY(dirItems[1], dirItems[2], dirItems[3], dirItems[4]);
            if (cx == 0 && cy == 0) {
                cx = dm / 2;
                cy = dn / 2;
            }
        }
        MapItem wl = wheelItem();
        int R = wl != null ? Math.max(60, wl.wheelRadiusPx()) : 170;
        MapItem up = usable(dirItems[1]), dnm = usable(dirItems[2]);
        MapItem lf = usable(dirItems[3]), rt = usable(dirItems[4]);
        int xL = lf != null ? px(lf) : cx - R;
        int xR = rt != null ? px(rt) : cx + R;
        int yU = up != null ? py(up) : cy - R;
        int yD = dnm != null ? py(dnm) : cy + R;
        int dx = d == 4 ? 1 : (d == 3 ? -1 : 0);
        int dy = d == 2 ? 1 : (d == 1 ? -1 : 0);
        int tx = dx != 0 ? (dx < 0 ? xL : xR) : cx;
        int ty = dy != 0 ? (dy < 0 ? yU : yD) : cy;
        int[] from = startPoint(tx, ty, cx, cy, dx, dy);
        return new int[]{from[0], from[1], tx, ty};
    }

    private void recHook(MapItem it, int code, int d, long downAt, long upAt, boolean down) {
        MacroHook hook = macroHook;
        if (hook == null) return;
        int x = 0, y = 0, sx = 0, sy = 0;
        if (it != null && it.kind == MapItem.KIND_KEY && it.isSwipe() && d == 0) {
            // 滑动键：起点 → 终点
            sx = it.sx + Cfg.offsetX(this) + it.ox;
            sy = it.sy + Cfg.offsetY(this) + it.oy;
            x = px(it);
            y = py(it);
        } else if (d > 0) {
            int[] g = recDirGeo(d, it);
            sx = g[0];
            sy = g[1];
            x = g[2];
            y = g[3];
        } else if (it != null && it.positioned()) {
            x = px(it);
            y = py(it);
        }
        try {
            hook.onKeyRecorded(it, code, d, x, y, sx, sy, downAt, upAt, down);
        } catch (Throwable ignored) {}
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
        try {
            return handleKey(event);
        } catch (Throwable t) {
            // 任何一支逻辑抛异常都只影响这一次按键，不能让整个服务挂掉（那样就是「所有键都失灵」）
            Diag.add("按键处理异常：" + t);
            Diag.lastError = "按键处理异常";
            return false;
        }
    }

    private boolean handleKey(KeyEvent event) {
        if (event == null) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN) noteKeyDevice(event);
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
            // 方案热键 / 宏绑定的键优先吃掉，不再当普通键位处理
            if (hotkeyDown(code, fg, now)) { if (macroHook != null) recEaten++; return true; }
            if (macroDown(code, fg)) { if (macroHook != null) recEaten++; return true; }
            curFg = fg;
            if (comboDown(code, fg)) { if (macroHook != null) recEaten++; return true; }
            MapItem it = resolve(code, fg);
            if (it != null && macroPlaying) stopMacro();   // 同上：玩家按键优先，宏让位
            // 旧版本没有记录设备：第一次实际用这个键位时补上当前输入设备，方便列表按设备区分。
            boolean needDevice = it != null && lastKeyDeviceName != null
                    && lastKeyDeviceName.length() > 0
                    && ((it.deviceName == null || it.deviceName.length() == 0)
                    || (lastKeyDeviceIsMouse && !lastKeyDeviceName.equals(it.deviceName)));
            if (needDevice) {
                it.deviceId = lastKeyDeviceId;
                it.deviceName = lastKeyDeviceName;
                it.deviceIsMouse = lastKeyDeviceIsMouse;
                try { Cfg.upsert(this, it); } catch (Throwable ignored) {}
            }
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
            if (d == 0 && it == null) {
                if (macroHook != null) recMiss++;
                return false;
            }
            if (macroPlaying) stopMacro();   // 宏跑着的时候玩家自己按键：让位给人，别互相抢手势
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
                // 两套永远分表：视野的进 vDirItems，走位的进 dirItems，绝不混用
                MapItem[] arr = src == 1 ? vDirItems : dirItems;
                arr[d] = it;
                if (src == 1) {
                    // 这个键以前可能被当成走位方向用过：清掉残留，别让它同时把摇杆推走
                    for (int i = 1; i <= 4; i++) {
                        if (dirItems[i] != null && dirItems[i].keyCode == code) dirItems[i] = null;
                    }
                }
                dirSrcOf.put(code, src);
                if (Cfg.antiOn(this)) activeSrc = src;   // 防干扰：后按的那套接管
                recHook(it, code, d, now, 0, true);
                applyDirs();
                return true;
            }
            down.put(code, it);
            Diag.downs++;
            recHook(it, code, 0, now, 0, true);
            if (it.trigHold > 0) scheduleTrigger(code, it);   // 长按触发：按住够久才执行
            else fire(it);
            return true;
        }

        if (action == KeyEvent.ACTION_UP) {
            keyDown.remove(code);
            cancelTrigger(code);
            cancelHotkeyHold(code);
            comboUp(code);
            MapItem it = down.remove(code);
            if (it == null) return false;
            Diag.ups++;
            stopRepeat(it.id);
            Integer s = dirSrcOf.remove(code);
            int dIdx = it.dir;
            if (dIdx == 0 && s != null) {
                // 这个键是视野滑动自己的方向键（键位本身没标方向）
                MapItem vw = viewItem();
                if (vw != null) dIdx = vw.dirFor(code);
            }
            recHook(it, code, dIdx, 0, now, false);
            if (dIdx > 0) {
                MapItem[] arr = (s != null && s == 1) ? vDirItems : dirItems;
                MapItem[] other = arr == vDirItems ? dirItems : vDirItems;
                MapItem remain = null;
                for (MapItem m : down.values()) if (m.dir == dIdx) remain = m;
                arr[dIdx] = remain;
                // 防干扰：当前这套松完了、另一套还按着 → 交还给另一套
                if (Cfg.antiOn(this) && !hasDir(arr) && hasDir(other))
                    activeSrc = (arr == vDirItems) ? 0 : 1;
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
    private int viewCx = 0, viewCy = 0;
    /** 视野滑动的独立触点：和走位的 JOY_ID(-1) 分开，两边才能同时按。 */
    private static final int VIEW_ID = -4;
    private boolean viewDown = false;
    private int lastViewX = Integer.MIN_VALUE, lastViewY = Integer.MIN_VALUE;
    /** 键盘滑动的推进节奏：和鼠标一样密，转视角才跟手。 */
    private static final int VIEW_TICK_MS = 20;

    /** 视野方向键现在按着哪些：直接看物理键，返回 {dx,dy}；一个都没按返回 null。 */
    private int[] viewKeysDir(MapItem v) {
        if (v == null) return null;
        int dx = 0, dy = 0;
        if (v.ku >= 0 && keyDown.containsKey(v.ku)) dy -= 1;
        if (v.kd >= 0 && keyDown.containsKey(v.kd)) dy += 1;
        if (v.kl >= 0 && keyDown.containsKey(v.kl)) dx -= 1;
        if (v.kr >= 0 && keyDown.containsKey(v.kr)) dx += 1;
        return (dx == 0 && dy == 0) ? null : new int[]{dx, dy};
    }

    /** 开一轮视野滑动。循环自己每帧读键：松手就停，别指望别处来通知。 */
    private void startViewLoop() {
        h.removeCallbacks(viewTick);
        h.post(viewTick);
    }

    /**
     * 每帧自己判断：还按着就往前滑，松开就抬手。
     * 和 applyDirs 完全解耦 —— 走位键按下/松开都不会再把视角掐断或让它一直滑。
     */
    private final Runnable viewTick = new Runnable() {
        @Override public void run() {
            if (inj == null) return;
            MapItem v = viewItem();
            int[] dir = (v == null || v.vinput == 1) ? null : viewKeysDir(v);
            if (dir == null || (Cfg.antiOn(MapService.this) && activeSrc != 1)) {
                stopView();
                return;
            }
            int[] c = viewCenter(v);
            viewCx = c[0];
            viewCy = c[1];
            double len = Math.hypot(dir[0], dir[1]);
            viewUx = dir[0] / len;
            viewUy = dir[1] / len;
            // 手指被系统或别的注入抬走了：重新按上，别让视角卡死
            if (viewDown && !inj.heldIds().contains(VIEW_ID)) viewDown = false;
            int step = viewStepPx(v);
            if (!viewDown) {
                int tx = viewCx + (int) Math.round(viewUx * step);
                int ty = viewCy + (int) Math.round(viewUy * step);
                if (inj.holdPath(VIEW_ID, viewCx, viewCy, tx, ty, 18)) {
                    viewDown = true;
                    lastViewX = tx;
                    lastViewY = ty;
                }
            } else {
                viewAdvance(lastViewX + (int) Math.round(viewUx * step),
                        lastViewY + (int) Math.round(viewUy * step));
            }
            h.removeCallbacks(this);
            h.postDelayed(this, VIEW_TICK_MS);
        }
    };

    /** 键盘滑动每帧走多远：滑动速度就是每秒的像素数。 */
    private int viewStepPx(MapItem v) {
        return Math.max(3, Math.round(Math.max(1, v.vspeed) * VIEW_TICK_MS / 1000f));
    }

    private void stopView() {
        h.removeCallbacks(viewTick);
        if (viewDown && inj != null) inj.release(VIEW_ID);
        viewDown = false;
        lastViewX = Integer.MIN_VALUE;
        lastViewY = Integer.MIN_VALUE;
    }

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
        if (inj == null) return null;
        int cx = Cfg.viewCx(this), cy = Cfg.viewCy(this);
        if (cx < 0 || cy < 0) { cx = viewCx; cy = viewCy; }
        if (cx <= 0 && cy <= 0) return null;   // 圆心还没定，不做绕行
        int gap = Math.min(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        int pct = Cfg.viewRangePct(this);
        // 没设范围也要能一直滑：默认用屏幕短边的 45% 当圈
        int rad = pct > 0 ? (int) (gap * pct / 100f) : (int) (gap * 0.45f);
        if (rad <= 0) return null;
        float vx = tx - cx, vy = ty - cy;
        float dist = (float) Math.hypot(vx, vy);
        if (dist <= rad) return null;
        float ux = vx / dist, uy = vy / dist;
        return new int[]{Math.round(cx - ux * rad * 0.92f), Math.round(cy - uy * rad * 0.92f)};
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

    /**
     * 推一帧：到圈边就在圆心对面重新按下接着滑（和鼠标越界绕行同一套，
     * rebase 会原地续接其它手指，不会抬起走位那根），没到边就继续挪。
     */
    private void viewAdvance(int tx, int ty) {
        if (inj == null || !viewDown) return;
        int[] wp = viewWrap(tx, ty);
        if (wp != null) {
            inj.rebase(VIEW_ID, wp[0], wp[1]);
            lastViewX = wp[0];
            lastViewY = wp[1];
            Diag.add("键盘滑动越界，绕到对面 " + wp[0] + "," + wp[1]);
            return;
        }
        inj.move(VIEW_ID, tx, ty, VIEW_TICK_MS);
        lastViewX = tx;
        lastViewY = ty;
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
        MapItem view = viewItem();

        // ① 视野滑动：自己的触点 VIEW_ID；循环每帧自己读键、自己停，这里只负责把它叫起来
        if (view != null && view.vinput == 0 && viewKeysDir(view) != null) startViewLoop();

        // ② 走位 / 摇杆：始终只认 dirItems，用 JOY_ID；防干扰开着时让给视野滑动
        if (anti && activeSrc == 1) {
            if (joyDown && !zeroPending) {
                zeroPending = true;
                h.postDelayed(zeroRelease, 55);
            }
            return;
        }
        MapItem[] arr = dirItems;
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
        MapItem wl = wheelItem();
        int R = wl != null ? wl.wheelRadiusPx() : 170;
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

    /** 按钮区域内随机：jitter < 0 时半径跟着按钮大小走，不写死数值。 */
    private int effJitter(MapItem it) {
        if (it.jitter > 0) return it.jitter;
        if (it.jitter < 0) {
            int rr = it.size > 0 ? it.size : (int) (18 * getResources().getDisplayMetrics().density);
            return Math.max(6, rr);
        }
        return 0;
    }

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
            int[] jp = jittered(effJitter(it), x, y);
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
        final int jr = effJitter(it);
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
        viewDown = false;
        lastViewX = Integer.MIN_VALUE;
        lastViewY = Integer.MIN_VALUE;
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
        mouseButton(code, down, -1, "鼠标");
    }

    public void mouseButton(int code, boolean down, int deviceId, String deviceName) {
        if (code == 0) return;
        if (down) {
            lastMouseCode = code;
            lastMouseAt = SystemClock.uptimeMillis();
            mousePressCount++;
            noteMouseDevice(deviceId, deviceName);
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
                + "\n前台  " + (fgUnknown ? "unknown" : safe(foreground()))
                + "  [" + safe(fgSource) + " · " + fgProbeMs + "ms · 窗口 "
                + fgWinCount + "/空根 " + fgWinNullRoot + "]"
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
