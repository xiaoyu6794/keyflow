package com.dsh.keyflow;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class Injector {
    private static final long LONG_SEG = 55000L;
    /** 摇杆手指的编号，必须与 MapService.JOY_ID 一致。 */
    static final int PIVOT_ID = -1;
    /** 重建手势时摇杆从圆心滑到目标点用的时间。 */
    private static final long PIVOT_MS = 10L;

    private final AccessibilityService svc;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Integer, Press> held = new LinkedHashMap<>();
    private int dispatched = 0;
    /** 上一条手势是否已经结束（结束后才有资格 continueStroke）。 */
    private boolean gestureDone = true;
    /** 现有 held 里的笔画是否还有效（被取消后失效，必须重按而不是续接）。 */
    private boolean strokesValid = true;
    /** 长时间没有注入时，原地续接保住已按下的手指（willContinue 的超时时间没有公开保证）。 */
    private final Runnable keepAlive = new Runnable() {
        @Override public void run() {
            if (held.isEmpty()) return;
            if (!gestureDone) { h.postDelayed(this, 500); return; }   // 等上一条结束再续，别断链
            GestureDescription.Builder b = new GestureDescription.Builder();
            LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
            int n = 0;
            try {
                for (Press p : held.values()) {
                    Press q = new Press(p.id, p.x, p.y);
                    q.stroke = p.stroke.continueStroke(path(p.x, p.y), 0, Math.max(1, seg()), true);
                    b.addStroke(q.stroke);
                    built.put(q.id, q);
                    n++;
                }
                long gap = SystemClock.uptimeMillis() - lastDispatchAt;
                StringBuilder coords = new StringBuilder();
                for (Press p : held.values()) coords.append(' ').append(p.x).append(',').append(p.y);
                if (dispatch(b.build(), "心跳续接 " + n + " 指" + coords + " 距上次" + gap + "ms")) {
                    held.clear();
                    held.putAll(built);
                }
            } catch (Throwable t) {
                Diag.add("心跳续接失败 " + t);
            }
        }
    };
    private int pivotX = Integer.MIN_VALUE;
    private int pivotY = Integer.MIN_VALUE;
    /** 手势序号：用来区分「被新手势替换」和「被系统丢掉」。 */
    private int seq = 0;

    private final Runnable renew = new Runnable() {
        @Override public void run() {
            if (held.isEmpty() || Cfg.holdStyle(svc) != 1) return;
            GestureDescription.Builder b = new GestureDescription.Builder();
            LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
            try {
                for (Press p : held.values()) {
                    Press q = new Press(p.id, p.x, p.y);
                    q.stroke = p.stroke.continueStroke(path(p.x, p.y), 0, LONG_SEG, true);
                    b.addStroke(q.stroke);
                    built.put(q.id, q);
                }
                if (dispatch(b.build(), "续接 " + held.size() + " 指")) {
                    held.clear();
                    held.putAll(built);
                }
            } catch (Throwable t) {
                Diag.add("续接失败 " + t);
                Diag.lastError = "续接失败";
                return;
            }
            h.postDelayed(this, LONG_SEG - 8000);
        }
    };

    static final class Press {
        final int id;
        final int x, y;
        GestureDescription.StrokeDescription stroke;
        Press(int id, int x, int y) { this.id = id; this.x = x; this.y = y; }
    }

    public Injector(AccessibilityService s) { svc = s; }

    /** 是否处在“刚抬手、手势还没跑完”的窗口里（鼠标注入这时要先让一让）。 */
    public synchronized boolean ending() {
        return SystemClock.uptimeMillis() < endGrace;
    }

    /**
     * 紧急全松：不管当前状态如何，给记录到的每个触点位置补一条 1 帧的「按下+抬起」。
     * dispatchGesture 的指针是按笔画顺序分配的，补全松只能按「有几根」来补，
     * 所以用 held / lastDesired 里记下的坐标，一个坐标一条笔画。
     * 游戏如果只认 UP 不认 CANCEL（Adobe AIR 之类），这一步就是唯一的抬手指机会。
     */
    public synchronized void forceReleaseAll() {
        LinkedHashMap<Integer, Press> src = new LinkedHashMap<>(held);
        if (src.isEmpty()) src = new LinkedHashMap<>(lastDesired);
        if (src.isEmpty()) {
            Diag.add("紧急全松：没有记录到按着的触点，只清本地状态");
            held.clear();
            lastDesired.clear();
            strokesValid = false;
            return;
        }
        GestureDescription.Builder b = new GestureDescription.Builder();
        for (Press p : src.values()) {
            b.addStroke(new GestureDescription.StrokeDescription(path(p.x, p.y), 0, 16, false));
        }
        boolean ok = false;
        try {
            ok = dispatch(b.build(), "紧急全松");
        } catch (Throwable t) {
            Diag.add("紧急全松异常 " + t);
        }
        Diag.add("紧急全松 " + src.size() + " 根 " + (ok ? "已发" : "发送失败"));
        held.clear();
        lastDesired.clear();
        strokesValid = false;
        gestureDone = true;
        resyncPaused = false;
        h.removeCallbacks(renew);
        h.removeCallbacks(keepAlive);
        h.removeCallbacks(resync);
    }

    /** 版本升级/异常后重置：清空所有注入状态，笔画标记为失效。 */
    public synchronized void hardReset() {
        held.clear();
        lastDesired.clear();
        strokesValid = false;
        gestureDone = true;
        h.removeCallbacks(renew);
        h.removeCallbacks(keepAlive);
        Diag.add("注入状态已重置");
    }

    /** 摇杆圆心：重建手势时从这里重新滑出去，游戏才会收到位移。 */
    public synchronized void setPivot(int x, int y) { pivotX = x; pivotY = y; }

    public synchronized void clearPivot() { pivotX = pivotY = Integer.MIN_VALUE; }

    private boolean hasPivot(LinkedHashMap<Integer, Press> desired) {
        return pivotX != Integer.MIN_VALUE && desired.containsKey(PIVOT_ID);
    }

    private GestureDescription.StrokeDescription stroke(Press p, long start, long seg) {
        if (p.id == PIVOT_ID && pivotX != Integer.MIN_VALUE) {
            double d = Math.hypot(p.x - pivotX, p.y - pivotY);
            if (d > 8) {
                // 从「六成的位置」滑回目标点：重建时游戏始终能收到位移，不会以为摇杆回中了
                Path pt = new Path();
                pt.moveTo(pivotX + (p.x - pivotX) * 0.62f, pivotY + (p.y - pivotY) * 0.62f);
                pt.lineTo(p.x, p.y);
                return new GestureDescription.StrokeDescription(pt, start, PIVOT_MS, true);
            }
        }
        return new GestureDescription.StrokeDescription(path(p.x, p.y), start, seg, true);
    }

    private static Path path(int x, int y) {
        Path p = new Path();
        p.moveTo(x, y);
        return p;
    }

    private long seg() { return Cfg.holdStyle(svc) == 1 ? LONG_SEG : 1L; }

    private void scheduleRenew() {
        h.removeCallbacks(renew);
        if (Cfg.holdStyle(svc) == 1 && !held.isEmpty()) h.postDelayed(renew, LONG_SEG - 8000);
    }

    public synchronized boolean hold(int id, int x, int y) {
        if (dead || deadUntil > SystemClock.uptimeMillis()) {
            dead = false;
            deadUntil = 0;
            extCancelCount = 0;
            Diag.add("新按键，恢复注入");
        }
        boolean wasOrphan = held.containsKey(id) && !lastDesired.containsKey(id);
        lastDesired.put(id, new Press(id, x, y));   // 用户重新按下：先登记意图，避免被当孤儿
        Press cur = held.get(id);
        if (cur != null && !wasOrphan && strokesValid && cur.x == x && cur.y == y) {
            holdHits++;
            long now = SystemClock.uptimeMillis();
            if (now - lastHoldLogAt > 30000) {
                Diag.add("hold 命中已在按 " + holdHits + " 次 / 30s");
                holdHits = 0;
                lastHoldLogAt = now;
            }
            return true;
        }
        if (cur != null) {
            Diag.add("按已存在但需重按 id=" + id + " 孤儿=" + wasOrphan
                    + " 笔画有效=" + strokesValid
                    + " 坐标=" + x + "," + y + "(held " + cur.x + "," + cur.y + ")");
        }
        LinkedHashMap<Integer, Press> desired = new LinkedHashMap<>(held);
        desired.put(id, new Press(id, x, y));
        return apply(desired, held.isEmpty() ? "按下" : "加按 " + desired.size() + " 指");
    }

    /** 带着最后一次位移抬起：滑到 (x,y) 再结束，避免抬手时把摇杆留在偏移位置。 */
    public synchronized boolean releaseAt(final int id, final int x, final int y, int ms) {
        lastDesired.remove(id);
        final Press p = held.get(id);
        if (p == null) return true;
        final long dur = Math.max(1, ms);
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>(held);
        try {
            for (Press q : held.values()) {
                boolean end = q.id == id;
                Path pa;
                if (end && (q.x != x || q.y != y)) {
                    pa = new Path();
                    pa.moveTo(q.x, q.y);
                    pa.lineTo(x, y);
                } else {
                    pa = path(q.x, q.y);
                }
                GestureDescription.StrokeDescription c =
                        q.stroke.continueStroke(pa, 0, end ? dur : 1, !end);
                b.addStroke(c);
                if (!end) {
                    Press n = new Press(q.id, q.x, q.y);
                    n.stroke = c;
                    built.put(q.id, n);
                }
            }
            if (dispatch(b.build(), "回中松开")) {
                endGrace = SystemClock.uptimeMillis() + 45;
                built.remove(id);
                lastDesired.remove(id);
                held.clear();
                held.putAll(built);
                scheduleRenew();
                return true;
            }
        } catch (Throwable t) {
            Diag.add("回中松开失败 " + t);
            Diag.lastError = "回中松开失败";
        }
        forceRelease(id);
        return false;
    }

    public synchronized void release(final int id) {
        lastDesired.remove(id);   // 用户已经松手：目标里也不该再有这根手指
        Press p = held.get(id);
        if (p == null) return;
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>(held);
        try {
            for (Press q : held.values()) {
                boolean end = q.id == id;
                GestureDescription.StrokeDescription c =
                        q.stroke.continueStroke(path(q.x, q.y), 0, 1, !end);
                b.addStroke(c);
                if (!end) {
                    Press n = new Press(q.id, q.x, q.y);
                    n.stroke = c;
                    built.put(q.id, n);
                }
            }
            if (dispatch(b.build(), "松开")) {
                endGrace = SystemClock.uptimeMillis() + 45;
                built.remove(id);
                lastDesired.remove(id);
                held.clear();
                held.putAll(built);
                scheduleRenew();
                return;
            }
        } catch (Throwable t) {
            Diag.add("松开续接失败 " + t);
            Diag.lastError = "松开续接失败";
        }
        LinkedHashMap<Integer, Press> next = new LinkedHashMap<>(held);
        next.remove(id);
        if (next.isEmpty()) {
            // 只剩这一根手指：不能直接清表，否则手指会一直留在屏幕上。
            Diag.add("松开续接失败，改为全部松开");
            releaseAll();
            return;
        }
        apply(next, "松一键(重建)");
    }

    /** 把一根按住的手指滑到新坐标；其余手指续接保持不动，不取消手势。 */
    public synchronized void move(final int id, final int x, final int y, int ms) {
        Press prevWant = lastDesired.get(id);
        if (prevWant == null || prevWant.x != x || prevWant.y != y) {
            lastDesired.put(id, new Press(id, x, y));   // 逻辑更新：代表“想要的目标”，不等注入结果
            Diag.add("move 目标 " + x + "," + y + " lastDesired "
                    + (prevWant == null ? "-" : prevWant.x + "," + prevWant.y)
                    + "->" + x + "," + y + " (逻辑更新)");
        }
        Press p = held.get(id);
        if (p == null) {
            hold(id, x, y);
            return;
        }
        if (p.x == x && p.y == y && strokesValid) return;
        if (!strokesValid) {
            // 笔画已失效（被系统抬起），同坐标也要重按，不能直接返回
            LinkedHashMap<Integer, Press> next = new LinkedHashMap<>(held);
            next.put(id, new Press(id, x, y));
            apply(next, "滑动(重按)");
            return;
        }
        if (ms < 10) ms = 10;
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
        try {
            for (Press q : held.values()) {
                Path path;
                int nx = q.x, ny = q.y;
                if (q.id == id) {
                    path = new Path();
                    path.moveTo(q.x, q.y);
                    path.lineTo(x, y);
                    nx = x;
                    ny = y;
                } else {
                    path = path(q.x, q.y);
                }
                GestureDescription.StrokeDescription c =
                        q.stroke.continueStroke(path, 0, ms, true);
                Press n = new Press(q.id, nx, ny);
                n.stroke = c;
                b.addStroke(c);
                built.put(q.id, n);
            }
            if (dispatch(b.build(), "滑动 " + id)) {
                held.clear();
                held.putAll(built);
                scheduleRenew();
                return;
            }
        } catch (Throwable t) {
            Diag.add("滑动续接失败 " + t);
            Diag.lastError = "滑动续接失败";
        }
        LinkedHashMap<Integer, Press> next = new LinkedHashMap<>(held);
        next.put(id, new Press(id, x, y));
        apply(next, "滑动(重建)");
    }


    /**
     * 视角越界绕行：在 (x, y) 重新按下这根手指，中间不产生位移。
     * 直接用 move 从旧位置滑到对面，那一帧的位移等于横跨整个圆，画面会抽搐。
     */
    public synchronized void rebase(final int id, final int x, final int y) {
        Press cur = held.get(id);
        if (cur == null) {
            hold(id, x, y);
            return;
        }
        if (cur.x == x && cur.y == y && strokesValid) return;
        lastDesired.put(id, new Press(id, x, y));
        long seg = seg();
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
        try {
            for (Press q : held.values()) {
                if (q.id == id) {
                    // 这根：新一条笔画 = 重新按下，起始点就是新位置，中间没有位移
                    Press n = new Press(id, x, y);
                    n.stroke = new GestureDescription.StrokeDescription(path(x, y), 0, seg, true);
                    b.addStroke(n.stroke);
                    built.put(id, n);
                } else {
                    // 其它手指原地续接，绝不抬起重按：重按会让游戏看到两根手指同时按下 → 缩放
                    if (!lastDesired.containsKey(q.id)) continue;
                    Press n = new Press(q.id, q.x, q.y);
                    n.stroke = q.stroke.continueStroke(path(q.x, q.y), 0, Math.max(1, seg), true);
                    b.addStroke(n.stroke);
                    built.put(q.id, n);
                }
            }
            if (dispatch(b.build(), "越界重按")) {
                held.clear();
                held.putAll(built);
                scheduleRenew();
                return;
            }
        } catch (Throwable t) {
            Diag.add("越界重按续接失败 " + t);
        }
        LinkedHashMap<Integer, Press> want = new LinkedHashMap<>(held);
        want.put(id, new Press(id, x, y));
        apply(want, "越界重按(重建)", false);
    }

    /** 沿一串点滑动一根按住的手指；用于方向键摇杆的圆弧转向。 */
    public synchronized void movePath(final int id, final int[] xs, final int[] ys, int ms) {
        Press p = held.get(id);
        if (p == null) {
            if (xs.length > 0) hold(id, xs[0], ys[0]);
            return;
        }
        if (xs.length == 0) return;
        if (ms < 10) ms = 10;
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
        try {
            for (Press q : held.values()) {
                Path path;
                int nx = q.x, ny = q.y;
                if (q.id == id) {
                    path = new Path();
                    path.moveTo(q.x, q.y);
                    for (int i = 0; i < xs.length; i++) path.lineTo(xs[i], ys[i]);
                    nx = xs[xs.length - 1];
                    ny = ys[ys.length - 1];
                } else {
                    path = path(q.x, q.y);
                }
                GestureDescription.StrokeDescription c =
                        q.stroke.continueStroke(path, 0, ms, true);
                Press n = new Press(q.id, nx, ny);
                n.stroke = c;
                b.addStroke(c);
                built.put(q.id, n);
            }
            StringBuilder det = new StringBuilder();
            int si = 0;
            for (Press q : held.values()) {
                det.append(" s").append(si++).append(' ');
                if (q.id == id) {
                    det.append("移动(").append(q.x).append(',').append(q.y)
                            .append("->").append(xs[xs.length - 1]).append(',').append(ys[ys.length - 1]).append(')');
                } else {
                    det.append(q.id == PIVOT_ID ? "摇杆" : "手指").append('(')
                            .append(q.x).append(',').append(q.y).append(")不动");
                }
            }
            if (dispatch(b.build(), "转向 " + id + det)) {
                lastDesired = new LinkedHashMap<>(built);
                held.clear();
                held.putAll(built);
                scheduleRenew();
                return;
            }
        } catch (Throwable t) {
            Diag.add("转向续接失败 " + t);
            Diag.lastError = "转向续接失败";
        }
        LinkedHashMap<Integer, Press> next = new LinkedHashMap<>(held);
        next.put(id, new Press(id, xs[xs.length - 1], ys[ys.length - 1]));
        apply(next, "转向(重建)");
    }
    /** 收尾没生效时重建一条不含这根手指的手势，保证它一定抬起。 */
    public synchronized void forceRelease(int id) {
        if (!held.containsKey(id)) return;
        LinkedHashMap<Integer, Press> next = new LinkedHashMap<>(held);
        next.remove(id);
        if (next.isEmpty()) {
            releaseAll();
            return;
        }
        held.clear();
        apply(next, "强制松开 " + id);
    }

    /** 滑动按键：从起点按下，滑到终点抬起；按住的手指会先收起，滑完再按回来。 */
    public synchronized void swipe(int x0, int y0, int x1, int y1, int ms) {
        final LinkedHashMap<Integer, Press> keep = new LinkedHashMap<>(held);
        if (!keep.isEmpty()) releaseAll();
        final long dur = Math.max(70, ms);
        try {
            Path p = new Path();
            p.moveTo(x0, y0);
            p.lineTo(x1, y1);
            GestureDescription g = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, dur, false))
                    .build();
            dispatch(g, "滑动按键");
        } catch (Throwable t) {
            Diag.add("滑动按键失败 " + t);
            Diag.lastError = "滑动按键失败";
        }
        if (!keep.isEmpty()) {
            h.postDelayed(new Runnable() {
                @Override public void run() { apply(keep, "滑动后恢复", false); }
            }, dur + 60);
        }
    }

    public synchronized void releaseAll() {
        if (held.isEmpty()) { lastDesired.clear(); return; }
        int orphans = 0;
        for (Integer id : held.keySet()) if (!lastDesired.containsKey(id)) orphans++;
        Diag.add("全部松开 " + held.size() + " 根（其中孤儿 " + orphans + " 根）ids=" + heldDump());
        lastDesired.clear();
        if (!strokesValid) {
            Diag.add("笔画已失效（指针已被系统抬起），只清状态不发松开手势");
            held.clear();
            lastDesired.clear();
            h.removeCallbacks(renew);
            return;
        }
        GestureDescription.Builder b = new GestureDescription.Builder();
        boolean ok = false;
        try {
            for (Press p : held.values()) {
                b.addStroke(p.stroke.continueStroke(path(p.x, p.y), 0, 1, false));
            }
            ok = dispatch(b.build(), "松开全部");
            if (ok) endGrace = SystemClock.uptimeMillis() + 45;
        } catch (Throwable t) {
            Diag.add("全部松开失败 " + t);
            Diag.lastError = "全部松开失败";
        }
        if (ok) {
            held.clear();
            h.removeCallbacks(renew);
        } else {
            // 没发出去就保留状态，交给守卫重试，避免手指卡在屏幕上。
            Diag.add("全部松开未提交，保留状态等待重试");
        }
    }

    public synchronized void tap(int x, int y, int ms) {
        if (ms < 1) ms = 1;
        try {
            if (held.isEmpty()) {
                GestureDescription g = new GestureDescription.Builder()
                        .addStroke(new GestureDescription.StrokeDescription(path(x, y), 0, ms, false))
                        .build();
                if (dispatch(g, "点击")) Diag.taps++;
                return;
            }
            long seg = seg();
            boolean pv = hasPivot(held);
            long start = pv ? 0 : Cfg.rebuildMs(svc);
            GestureDescription.Builder b = new GestureDescription.Builder();
            LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
            for (Press p : held.values()) {
                Press q = new Press(p.id, p.x, p.y);
                if (gestureDone && strokesValid) {
                    try {
                        // 续接必须用真实位置（held），这里不改坐标
                        q.stroke = p.stroke.continueStroke(path(p.x, p.y), 0, Math.max(1, seg), true);
                    } catch (Throwable t) {
                        q.stroke = stroke(p, start, seg);
                    }
                } else {
                    // 重按是重新建立触摸点，直接落到“想要的目标”，别先落回旧位置
                    Press lp = lastDesired.get(p.id);
                    if (lp != null && (lp.x != p.x || lp.y != p.y)) {
                        Diag.add("tap 重按 " + (p.id == PIVOT_ID ? "摇杆" : "手指") + " 从 held("
                                + p.x + "," + p.y + ") 改为 lastDesired(" + lp.x + "," + lp.y
                                + ") strokesValid=" + strokesValid);
                        q = new Press(p.id, lp.x, lp.y);
                    }
                    q.stroke = stroke(q, start, seg);
                }
                b.addStroke(q.stroke);
                built.put(q.id, q);
            }
            b.addStroke(new GestureDescription.StrokeDescription(path(x, y), Math.max(0, start), Math.max(1, ms), false));
            if (dispatch(b.build(), "点击+保持")) {
                Diag.taps++;
                held.clear();
                held.putAll(built);
                scheduleRenew();
            }
        } catch (Throwable t) {
            Diag.add("点击失败 " + t);
            Diag.lastError = "点击失败";
        }
    }

    /** 第一次从圆心滑出：一条手势里完成“按下 + 滑动”，避免按下后立刻续接导致偶发丢键。 */
    public synchronized boolean holdPath(final int id, final int x0, final int y0,
                                         final int x1, final int y1, final int ms) {
        if (dead || deadUntil > SystemClock.uptimeMillis()) {
            dead = false;
            deadUntil = 0;
            extCancelCount = 0;
            Diag.add("摇杆/视角重新按下，恢复注入");
        }
        if (cleanRebuild(new Runnable() {
            @Override public void run() { holdPath(id, x0, y0, x1, y1, ms); }
        })) return true;
        Press curHeld = held.get(id);
        if (curHeld != null) {
            Diag.add("holdPath 重按已有手指 id=" + id + " 旧(" + curHeld.x + "," + curHeld.y
                    + ") 新(" + x1 + "," + y1 + ") rebuildMs=" + Cfg.rebuildMs(svc));
        }
        Press prevWant = lastDesired.get(id);
        if (prevWant == null || prevWant.x != x1 || prevWant.y != y1) {
            lastDesired.put(id, new Press(id, x1, y1));
            Diag.add("滑出目标 " + x1 + "," + y1 + " lastDesired "
                    + (prevWant == null ? "-" : prevWant.x + "," + prevWant.y)
                    + "->" + x1 + "," + y1 + " (逻辑更新)");
        }
        final int dur = ms < 1 ? 1 : ms;
        long seg = seg();
        long start = held.isEmpty() ? 0 : Cfg.rebuildMs(svc);
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
        try {
            for (Press p : held.values()) {
                if (p.id == id) continue;
                if (!lastDesired.containsKey(p.id)) {   // p 必在 held 里
                    Diag.add("holdPath 跳过孤儿手指 " + p.id);   // 松手残留，别重建回来
                    continue;
                }
                Press q = new Press(p.id, p.x, p.y);
                q.stroke = new GestureDescription.StrokeDescription(path(p.x, p.y), start, seg, true);
                b.addStroke(q.stroke);
                built.put(q.id, q);
            }
            Path path = new Path();
            path.moveTo(x0, y0);
            path.lineTo(x1, y1);
            GestureDescription.StrokeDescription sd =
                    new GestureDescription.StrokeDescription(path, start, dur, true);
            b.addStroke(sd);
            Press jp = new Press(id, x1, y1);
            jp.stroke = sd;
            built.put(id, jp);
            if (!dispatch(b.build(), "滑出 " + id + " " + x1 + "," + y1)) return false;
            lastDesired = new LinkedHashMap<>(built);
        } catch (Throwable t) {
            Diag.add("滑出手势失败 " + t);
            Diag.lastError = "滑出手势失败";
            return false;
        }
        held.clear();
        held.putAll(built);
        scheduleRenew();
        return true;
    }

    /**
     * 干净重建：先把所有手指正常抬起（发 TOUCH_END，而不是 CANCEL），隔一帧再按下新的组合。
     * Adobe AIR / Flash 游戏常常只处理抬起、不处理取消，取消会让它一直以为键还按着。
     */
    private boolean cleanRebuild(Runnable next) {
        if (!Cfg.cleanOn(svc) || held.isEmpty()) return false;
        Diag.add("干净重建：先抬起全部手指");
        releaseAll();
        h.postDelayed(next, Cfg.cleanGapMs(svc));
        return true;
    }

    private boolean apply(LinkedHashMap<Integer, Press> desired, String why) {
        return apply(desired, why, true);
    }

    private boolean apply(LinkedHashMap<Integer, Press> desired, String why, boolean allowStale) {
        final LinkedHashMap<Integer, Press> keep = new LinkedHashMap<>(desired);
        final String note = why;
        if (cleanRebuild(new Runnable() {
            @Override public void run() { apply(keep, note); }
        })) return true;
        long seg = seg();
        boolean pv = hasPivot(desired);
        long start = held.isEmpty() ? 0 : (pv ? 0 : Cfg.rebuildMs(svc));
        GestureDescription.Builder b = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> built = new LinkedHashMap<>();
        try {
            for (Press p0 : desired.values()) {
                // 孤儿 = 屏幕上还按着（held 有），但用户已经松手（lastDesired 无）
                boolean isOrphan = held.containsKey(p0.id) && !lastDesired.containsKey(p0.id);
                if (isOrphan) {
                    Diag.add("补释放孤儿手指 " + p0.id + "（held 有、lastDesired 无）");
                    continue;
                }
                if (!held.containsKey(p0.id)) {
                    Diag.add("保留新手指 " + p0.id + "（held 无、desired 有）");
                }
                Press lp = lastDesired.get(p0.id);
                Press p = p0;
                Press old = held.get(p0.id);
                boolean stale = old != null && p0.x == old.x && p0.y == old.y;
                if (allowStale && lp != null && stale && (lp.x != p0.x || lp.y != p0.y)) {
                    p = new Press(p0.id, lp.x, lp.y);   // 调用方还在用旧 held 坐标 → 换成想要的目标
                    if (old != null) {
                        Diag.add("重按 " + (p0.id == PIVOT_ID ? "摇杆" : "手指") + " 从 held("
                                + old.x + "," + old.y + ") 改为 lastDesired("
                                + lp.x + "," + lp.y + ") strokesValid=" + strokesValid);
                    }
                }
                Press q = new Press(p.id, p.x, p.y);
                boolean same = old != null && old.x == p.x && old.y == p.y;
                if (same) {
                    // 已经按着、位置也没变：一律原地续接（续接不了再重按）。
                    // 重按会让游戏看到这根手指「抬起→按下」，摇杆就会在按攻击等其它键时顿一下。
                    try {
                        q.stroke = old.stroke.continueStroke(path(p.x, p.y), 0, Math.max(1, seg), true);
                    } catch (Throwable t) {
                        q.stroke = stroke(p, start, seg);
                    }
                } else {
                    q.stroke = stroke(p, start, seg);
                }
                b.addStroke(q.stroke);
                built.put(q.id, q);
            }
            if (built.isEmpty()) {
                Diag.add("重建后已无手指，改为全部松开");
                releaseAll();
                return true;
            }
            if (!dispatch(b.build(), why)) return false;
        } catch (Throwable t) {
            Diag.add("重建手势失败 " + t);
            return false;
        }
        lastDesired = new LinkedHashMap<>(built);
        held.clear();
        held.putAll(built);
        scheduleRenew();
        return true;
    }

    /** 当前手势被系统丢掉时，按记录重建一次，避免出现「还按着」的假象。 */
    /** 最近一次“想要”的手指状态（含被取消那次的目标坐标），重同步用它而不是旧 held。 */
    private LinkedHashMap<Integer, Press> lastDesired = new LinkedHashMap<>();
    private long lastResyncAt = 0;
    /** 刚发过一条“有手指抬起”的手势：这段时间内别的新注入会把这条取消掉，游戏收不到抬手就会卡住。 */
    private long endGrace = 0;
    /** 最近一次“不是被我们自己覆盖”的取消——通常是用户真的摸了屏幕。 */
    private long userCancelAt = 0;
    /** 连续被外部取消的次数；到 3 次就暂停注入，直到下一次按键。 */
    private int extCancelCount = 0;
    private boolean dead = false;
    /** 紧急全松后的硬休眠截止时刻：这之前除抬手外一律不注入。 */
    private long deadUntil = 0;
    private int holdHits = 0;
    private long lastHoldLogAt = 0;
    private int resyncCount = 0;
    private boolean resyncPaused = false;

    /** 被节流丢弃后的补发：按最近一次「想要的状态」重发一次，保证最终位置不丢。 */
    private final Runnable catchUp = new Runnable() {
        @Override public void run() {
            if (dead || resyncPaused) return;
            LinkedHashMap<Integer, Press> want = new LinkedHashMap<>(lastDesired);
            if (want.isEmpty()) return;
            apply(want, "节流补发", false);
        }
    };

    private final Runnable resync = new Runnable() {
        @Override public void run() {
            if (resyncPaused) return;
            if (dead) {
                Diag.add("注入暂停中，跳过重同步（等下一次按键）");
                return;
            }

            LinkedHashMap<Integer, Press> want = lastDesired.isEmpty()
                    ? new LinkedHashMap<>(held) : new LinkedHashMap<>(lastDesired);
            if (want.isEmpty()) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastResyncAt < 150) {
                // 冷却期里不丢这次重同步，延后补上：丢掉了手指会一直停在抬起状态。
                long wait = 150 - (now - lastResyncAt);
                Diag.add("重同步冷却中，延后 " + wait + "ms");
                h.removeCallbacks(this);
                h.postDelayed(this, wait);
                return;
            }
            lastResyncAt = now;
            if (resyncCount >= 5) {
                Diag.add("重同步风暴，暂停 500ms（已连 " + resyncCount + " 次）");
                resyncCount = 0;
                resyncPaused = true;
                h.postDelayed(new Runnable() {
                    @Override public void run() { resyncPaused = false; }
                }, 500);
                return;
            }
            if (apply(want, "重同步")) {
                resyncCount++;
            } else {
                Diag.add("重同步 dispatch 失败，不计数");
            }
        }
    };

    /** 上一次注入提交的时刻，用来在日志里看待发间隔。 */
    private long lastDispatchAt = 0;
    /** 摇杆类下发的间隔统计（探针，只记日志）。 */
    private final int[] probeBuf = new int[64];
    private int probeN = 0;

    private void probeGap(String why, long gap) {
        if (!(why.startsWith("滑动") || why.startsWith("转向") || why.startsWith("滑出"))) return;
        if (gap < 0 || gap > 60000) return;
        probeBuf[probeN % probeBuf.length] = (int) gap;
        probeN++;
        int n = Math.min(probeN, probeBuf.length);
        if (n > 0 && probeN % 50 == 0) {
            int[] a = new int[n];
            System.arraycopy(probeBuf, 0, a, 0, n);
            java.util.Arrays.sort(a);
            int p50 = a[n / 2], p90 = a[(int) (n * 0.9)], max = a[n - 1];
            Diag.add("摇杆间隔 共" + probeN + " n=" + n + " p50=" + p50 + "ms p90=" + p90 + "ms max=" + max + "ms");
        }
    }

    private boolean dispatch(GestureDescription g, String why) {
        long t0 = SystemClock.uptimeMillis();
        long gap = t0 - lastDispatchAt;
        // 抬手类注入（松开 / 回中松开 / 紧急全松）必须放行，否则会留下幽灵手指
        boolean release = why.startsWith("松开") || why.startsWith("回中松开")
                || why.startsWith("紧急全松") || why.startsWith("强制");
        if (!release) {
            if (deadUntil > t0) {
                Diag.add("注入休眠，丢弃[" + why + "]（还剩 " + (deadUntil - t0) + "ms）");
                return false;
            }
            // 硬节流：两次注入至少隔一帧（18ms），不到就直接丢弃，绝不发给系统
            if (lastDispatchAt > 0 && gap < 18) {
                Diag.add("注入节流丢弃[" + why + "] 间隔=" + gap + "ms");
                h.removeCallbacks(catchUp);
                h.postDelayed(catchUp, 20);
                return false;
            }
        }
        // 体检：除了主动抬手的几条，手势里的指头数必须和「按着」的一致。
        // 少了就是漏手指——新手势会把别人顶掉，游戏那边看到的是那根手指突然抬起。
        if (g.getStrokeCount() < held.size()
                && !why.startsWith("松开") && !why.startsWith("回中松开")
                && !why.startsWith("强制") && !why.startsWith("滑动按键")) {
            Diag.add("注入漏手指[" + why + "] strokes=" + g.getStrokeCount()
                    + " held=" + held.size() + " " + heldDump());
        }
        boolean ok;
        final int my = ++seq;
        final String tag = why;
        final boolean wasInFlight = !gestureDone;
        gestureDone = false;
        if (wasInFlight && !why.startsWith("重同步")) {
            Diag.add("新注入覆盖在飞手势[" + why + "] #" + my);
        }
        try {
            ok = svc.dispatchGesture(g, new AccessibilityService.GestureResultCallback() {
                @Override public void onCompleted(GestureDescription d) {
                    long done = SystemClock.uptimeMillis() - t0;
                    if (my != seq) {   // 旧代完成：还有更新的手势在飞，别改状态
                        Diag.add("完成[" + tag + "] #" + my + " 旧代(不改状态)");
                        return;
                    }
                    gestureDone = true;
                    extCancelCount = 0;   // 这条手势活下来了，取消计数清零
                    Diag.add("完成[" + tag + "] 用时=" + done + "ms #" + my);
                    probeGap(tag, gap);

                }
                @Override public void onCancelled(GestureDescription d) {
                    gestureDone = true;
                    if (my != seq) {   // 旧代取消：当前笔画来自更新的那次，仍然有效
                        Diag.add("手势被取消[" + tag + "] #" + my + " 旧代忽略 · 当前在按=" + heldDump());
                        return;   // 旧代取消不改任何状态，也不去动方向的账
                    }
                    strokesValid = false;   // 只有当前这条被取消，笔画才真的失效
                    userCancelAt = SystemClock.uptimeMillis();
                    boolean userGesture = tag.startsWith("按下") || tag.startsWith("加按")
                            || tag.startsWith("滑出") || tag.startsWith("转向")
                            || tag.startsWith("滑动") || tag.startsWith("点击");
                    if (userGesture) extCancelCount++;
                    if (userGesture && extCancelCount >= 3) {
                        dead = true;
                        deadUntil = SystemClock.uptimeMillis() + 300;
                        Diag.add("连续 " + extCancelCount + " 次被外部取消：先强行抬起所有触点，再休眠 300ms");
                        // 关键：暂停注入之前必须把触点抬起来，否则系统/游戏里会留下幽灵手指
                        forceReleaseAll();
                        if (MapService.I != null) {
                            try { MapService.I.onInjectionDead(); } catch (Throwable ignored) {}
                        }
                    }
                    Diag.add("手势被外部取消[" + tag + "] #" + my + " · 在按=" + heldDump());
                    if (MapService.I != null) {
                        try { MapService.I.onGestureCancelled(); } catch (Throwable ignored) {}
                    }
                    if (resyncPaused) {
                        Diag.add("重同步暂停中，忽略这次取消");
                        return;
                    }
                    // 强制冷却：系统刚 cancel 完，绝不能 10ms 内再发，否则就是互相打断
                    h.removeCallbacks(resync);
                    h.postDelayed(resync, dead ? 800 : 150);
                }
            }, h);
        } catch (Throwable t) {
            Diag.fails++;
            Diag.lastError = "dispatch 异常";
            Diag.add("注入异常(" + why + ") " + t);
            return false;
        }
        dispatched++;
        lastDispatchAt = t0;
        if (ok && !why.startsWith("重同步")) resyncCount = 0;   // 正常注入成功就清零风暴计数
        if (ok) strokesValid = true;                            // 新手势里的笔画是有效的
        h.removeCallbacks(keepAlive);
        if (ok) h.postDelayed(keepAlive, 4000);   // 4 秒没新注入就原地续一次（保守避开续接超时）
        long dt = SystemClock.uptimeMillis() - t0;
        Diag.lastInject = why + (ok ? " · 已提交" : " · 被拒绝");
        if (!ok) { Diag.fails++; Diag.lastError = "dispatch 返回 false"; }
        Diag.add("dispatch[" + why + "] strokes=" + g.getStrokeCount()
                + (ok ? " OK" : " 被拒")
                + " 耗时=" + dt + "ms 间隔=" + gap + "ms #" + my);
        return ok;
    }

    public synchronized int activeCount() { return held.size(); }

    public synchronized String chainInfo() {
        StringBuilder b = new StringBuilder();
        for (Press p : held.values()) {
            if (b.length() > 0) b.append(" / ");
            b.append('[').append(p.x).append(',').append(p.y).append(']');
        }
        return b.length() == 0 ? "无" : b.toString();
    }

    public synchronized void shutdown() {
        h.removeCallbacks(renew);
        releaseAll();
    }

    public int dispatched() { return dispatched; }

    /** 诊断：当前期望按着的触点（id@x,y）。系统真实状态查不到，只能对照回调日志。 */
    public synchronized String heldDump() {
        StringBuilder b = new StringBuilder();
        for (Press p : held.values()) {
            if (b.length() > 0) b.append(';');
            b.append(p.id).append('@').append(p.x).append(',').append(p.y);
        }
        return b.length() == 0 ? "-" : b.toString();
    }

    public synchronized List<Integer> heldIds() {
        return new ArrayList<>(held.keySet());
    }

    public synchronized List<String> ids() {
        ArrayList<String> out = new ArrayList<>();
        for (Press p : held.values()) out.add(p.id + "@" + p.x + "," + p.y);
        return out;
    }
}
