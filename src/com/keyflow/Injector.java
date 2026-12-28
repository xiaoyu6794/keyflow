package com.keyflow;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/* loaded from: classes.dex */
public class Injector implements TouchInjector {
    private static final long LONG_SEG = 55000;
    static final int PIVOT_ID = -1;
    private static final long PIVOT_MS = 10;
    private final AccessibilityService svc;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Integer, Press> held = new LinkedHashMap<>();
    private int dispatched = 0;
    private boolean gestureDone = true;
    private boolean strokesValid = true;
    private final Runnable keepAlive = new Runnable() { // from class: com.keyflow.Injector.1
        @Override // java.lang.Runnable
        public void run() {
            if (Injector.this.held.isEmpty()) {
                return;
            }
            if (!Injector.this.gestureDone) {
                Injector.this.h.postDelayed(this, 500L);
                return;
            }
            GestureDescription.Builder builder = new GestureDescription.Builder();
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            try {
                int i = 0;
                for (Press press : Injector.this.held.values()) {
                    Press press2 = new Press(press.id, press.x, press.y);
                    press2.stroke = press.stroke.continueStroke(Injector.path(press.x, press.y), 0L, Math.max(1L, Injector.this.seg()), true);
                    builder.addStroke(press2.stroke);
                    linkedHashMap.put(Integer.valueOf(press2.id), press2);
                    i++;
                }
                long uptimeMillis = SystemClock.uptimeMillis() - Injector.this.lastDispatchAt;
                StringBuilder sb = new StringBuilder();
                for (Press press3 : Injector.this.held.values()) {
                    sb.append(' ').append(press3.x).append(',').append(press3.y);
                }
                if (Injector.this.dispatch(builder.build(), "心跳续接 " + i + " 指" + ((Object) sb) + " 距上次" + uptimeMillis + "ms")) {
                    Injector.this.held.clear();
                    Injector.this.held.putAll(linkedHashMap);
                }
            } catch (Throwable th) {
                Diag.add("心跳续接失败 " + th);
            }
        }
    };
    private int pivotX = Integer.MIN_VALUE;
    private int pivotY = Integer.MIN_VALUE;
    private int seq = 0;
    private final Runnable renew = new Runnable() { // from class: com.keyflow.Injector.2
        @Override // java.lang.Runnable
        public void run() {
            if (Injector.this.held.isEmpty() || Cfg.holdStyle(Injector.this.svc) != 1) {
                return;
            }
            GestureDescription.Builder builder = new GestureDescription.Builder();
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            try {
                for (Press press : Injector.this.held.values()) {
                    Press press2 = new Press(press.id, press.x, press.y);
                    press2.stroke = press.stroke.continueStroke(Injector.path(press.x, press.y), 0L, Injector.LONG_SEG, true);
                    builder.addStroke(press2.stroke);
                    linkedHashMap.put(Integer.valueOf(press2.id), press2);
                }
                if (Injector.this.dispatch(builder.build(), "续接 " + Injector.this.held.size() + " 指")) {
                    Injector.this.held.clear();
                    Injector.this.held.putAll(linkedHashMap);
                }
                Injector.this.h.postDelayed(this, 47000L);
            } catch (Throwable th) {
                Diag.add("续接失败 " + th);
                Diag.lastError = "续接失败";
            }
        }
    };
    private LinkedHashMap<Integer, Press> lastDesired = new LinkedHashMap<>();
    private long lastResyncAt = 0;
    private long userCancelAt = 0;
    private int holdHits = 0;
    private long lastHoldLogAt = 0;
    private int resyncCount = 0;
    private boolean resyncPaused = false;
    private long deadUntil = 0;
    private final Runnable resync = new Runnable() { // from class: com.keyflow.Injector.6
        @Override // java.lang.Runnable
        public void run() {
            LinkedHashMap linkedHashMap;
            if (Injector.this.resyncPaused) {
                return;
            }
            if (SystemClock.uptimeMillis() < Injector.this.deadUntil) {
                Injector.this.h.postDelayed(this, Math.max(20L, Injector.this.deadUntil - SystemClock.uptimeMillis()));
                return;
            }
            long uptimeMillis = SystemClock.uptimeMillis() - Injector.this.userCancelAt;
            if (uptimeMillis < 700) {
                Injector.this.h.removeCallbacks(this);
                Injector.this.h.postDelayed(this, 700 - uptimeMillis);
                return;
            }
            if (!Injector.this.lastDesired.isEmpty()) {
                linkedHashMap = new LinkedHashMap(Injector.this.lastDesired);
            } else {
                linkedHashMap = new LinkedHashMap(Injector.this.held);
            }
            if (linkedHashMap.isEmpty()) {
                return;
            }
            long uptimeMillis2 = SystemClock.uptimeMillis();
            if (uptimeMillis2 - Injector.this.lastResyncAt < 80) {
                Diag.add("重同步冷却中，跳过（距上次 " + (uptimeMillis2 - Injector.this.lastResyncAt) + "ms）");
                return;
            }
            Injector.this.lastResyncAt = uptimeMillis2;
            if (Injector.this.resyncCount >= 5) {
                Diag.add("重同步风暴，暂停 500ms（已连 " + Injector.this.resyncCount + " 次）");
                Injector.this.resyncCount = 0;
                Injector.this.resyncPaused = true;
                Injector.this.h.postDelayed(new Runnable() { // from class: com.keyflow.Injector.6.1
                    @Override // java.lang.Runnable
                    public void run() {
                        Injector.this.resyncPaused = false;
                    }
                }, 500L);
                return;
            }
            if (Injector.this.apply(linkedHashMap, "重同步")) {
                Injector.access$1508(Injector.this);
            } else {
                Diag.add("重同步 dispatch 失败，不计数");
            }
        }
    };
    private long lastDispatchAt = 0;
    private final int[] probeBuf = new int[64];
    private int probeN = 0;

    static /* synthetic */ int access$1508(Injector injector) {
        int i = injector.resyncCount;
        injector.resyncCount = i + 1;
        return i;
    }

    static final class Press {
        final int id;
        GestureDescription.StrokeDescription stroke;
        final int x;
        final int y;

        Press(int i, int i2, int i3) {
            this.id = i;
            this.x = i2;
            this.y = i3;
        }
    }

    public Injector(AccessibilityService accessibilityService) {
        this.svc = accessibilityService;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void hardReset() {
        this.held.clear();
        this.lastDesired.clear();
        this.strokesValid = false;
        this.gestureDone = true;
        this.h.removeCallbacks(this.renew);
        this.h.removeCallbacks(this.keepAlive);
        Diag.add("注入状态已重置");
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void setPivot(int i, int i2) {
        this.pivotX = i;
        this.pivotY = i2;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void clearPivot() {
        this.pivotY = Integer.MIN_VALUE;
        this.pivotX = Integer.MIN_VALUE;
    }

    private boolean hasPivot(LinkedHashMap<Integer, Press> linkedHashMap) {
        return this.pivotX != Integer.MIN_VALUE && linkedHashMap.containsKey(Integer.valueOf(PIVOT_ID));
    }

    private GestureDescription.StrokeDescription stroke(Press press, long j, long j2) {
        if (press.id == PIVOT_ID && this.pivotX != Integer.MIN_VALUE && Math.hypot(press.x - this.pivotX, press.y - this.pivotY) > 8.0d) {
            Path path = new Path();
            path.moveTo(this.pivotX + ((press.x - this.pivotX) * 0.62f), this.pivotY + ((press.y - this.pivotY) * 0.62f));
            path.lineTo(press.x, press.y);
            return new GestureDescription.StrokeDescription(path, j, PIVOT_MS, true);
        }
        return new GestureDescription.StrokeDescription(path(press.x, press.y), j, j2, true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Path path(int i, int i2) {
        Path path = new Path();
        path.moveTo(i, i2);
        return path;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public long seg() {
        if (Cfg.holdStyle(this.svc) == 1) {
            return LONG_SEG;
        }
        return 1L;
    }

    private void scheduleRenew() {
        this.h.removeCallbacks(this.renew);
        if (Cfg.holdStyle(this.svc) != 1 || this.held.isEmpty()) {
            return;
        }
        this.h.postDelayed(this.renew, 47000L);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized boolean hold(int i, int i2, int i3) {
        if (this.held.containsKey(Integer.valueOf(i))) {
            return true;
        }
        this.lastDesired.put(Integer.valueOf(i), new Press(i, i2, i3));
        if (this.held.isEmpty()) {
            LinkedHashMap<Integer, Press> linkedHashMap = new LinkedHashMap<>();
            linkedHashMap.put(Integer.valueOf(i), new Press(i, i2, i3));
            return apply(linkedHashMap, "按下");
        }
        LinkedHashMap linkedHashMap2 = new LinkedHashMap(this.held);
        linkedHashMap2.put(Integer.valueOf(i), new Press(i, i2, i3));
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap<Integer, Press> linkedHashMap3 = new LinkedHashMap<>();
        try {
            for (Press press : (java.util.Collection<Press>) (java.util.Collection) linkedHashMap2.values()) {
                Press press2 = new Press(press.id, press.x, press.y);
                press2.stroke = new GestureDescription.StrokeDescription(path(press.x, press.y), 0L, 60000L, false);
                builder.addStroke(press2.stroke);
                linkedHashMap3.put(Integer.valueOf(press2.id), press2);
            }
            Diag.add("[独立方向键] dispatch strokes=" + linkedHashMap3.size() + " ids=" + heldDumpKeys(linkedHashMap3));
            if (!dispatch(builder.build(), "加按 " + linkedHashMap2.size() + " 指")) {
                return false;
            }
            this.held.clear();
            this.held.putAll(linkedHashMap3);
            this.lastDesired = new LinkedHashMap<>(linkedHashMap3);
            scheduleRenew();
            return true;
        } catch (Throwable th) {
            Diag.add("[独立方向键] 加按失败 " + th);
            return apply(new LinkedHashMap<>(linkedHashMap2), "加按(重建)");
        }
    }

    private String heldDumpKeys(LinkedHashMap<Integer, Press> linkedHashMap) {
        StringBuilder sb = new StringBuilder();
        Iterator<Integer> it = linkedHashMap.keySet().iterator();
        while (it.hasNext()) {
            sb.append(sb.length() == 0 ? "" : ",").append(it.next());
        }
        return sb.toString();
    }

    /* JADX WARN: Removed duplicated region for block: B:24:0x007f  */
    /* JADX WARN: Removed duplicated region for block: B:26:0x0088  */
    /* JADX WARN: Removed duplicated region for block: B:29:0x0098 A[Catch: all -> 0x00dd, TryCatch #1 {all -> 0x00dd, blocks: (B:36:0x0055, B:38:0x0059, B:40:0x005d, B:22:0x007b, B:27:0x008d, B:29:0x0098, B:21:0x0072, B:49:0x00af, B:51:0x00bd), top: B:35:0x0055 }] */
    /* JADX WARN: Removed duplicated region for block: B:32:0x00ae A[SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:33:0x008b  */
    /* JADX WARN: Removed duplicated region for block: B:34:0x0082  */
    @Override // com.keyflow.TouchInjector
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public synchronized boolean releaseAt(int i, int i2, int i3, int i4) {
        this.lastDesired.remove(Integer.valueOf(i));
        if (this.held.get(Integer.valueOf(i)) == null) {
            return true;
        }
        long max = Math.max(1, i4);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap linkedHashMap = new LinkedHashMap(this.held);
        try {
            for (Press press : this.held.values()) {
                boolean z = press.id == i;
                Path p;
                if (z && (press.x != i2 || press.y != i3)) {
                    p = new Path();
                    p.moveTo(press.x, press.y);
                    p.lineTo(i2, i3);
                } else {
                    p = path(press.x, press.y);
                }
                GestureDescription.StrokeDescription cs = press.stroke.continueStroke(p, 0L, z ? max : 1L, !z);
                builder.addStroke(cs);
                if (!z) {
                    Press press2 = new Press(press.id, press.x, press.y);
                    press2.stroke = cs;
                    linkedHashMap.put(Integer.valueOf(press.id), press2);
                }
            }
            if (dispatch(builder.build(), "回中松开")) {
                linkedHashMap.remove(Integer.valueOf(i));
                this.lastDesired.remove(Integer.valueOf(i));
                this.held.clear();
                this.held.putAll(linkedHashMap);
                scheduleRenew();
                return true;
            }
        } catch (Throwable th) {
            Diag.add("回中松开失败 " + th);
            Diag.lastError = "回中松开失败";
        }
        forceRelease(i);
        return false;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void release(int i) {
        this.lastDesired.remove(Integer.valueOf(i));
        if (this.held.get(Integer.valueOf(i)) == null) {
            return;
        }
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap linkedHashMap = new LinkedHashMap(this.held);
        try {
            for (Press press : this.held.values()) {
                boolean z = press.id == i;
                GestureDescription.StrokeDescription continueStroke = press.stroke.continueStroke(path(press.x, press.y), 0L, 1L, !z);
                builder.addStroke(continueStroke);
                if (!z) {
                    Press press2 = new Press(press.id, press.x, press.y);
                    press2.stroke = continueStroke;
                    linkedHashMap.put(Integer.valueOf(press.id), press2);
                }
            }
            if (dispatch(builder.build(), "松开")) {
                linkedHashMap.remove(Integer.valueOf(i));
                this.lastDesired.remove(Integer.valueOf(i));
                this.held.clear();
                this.held.putAll(linkedHashMap);
                scheduleRenew();
                return;
            }
        } catch (Throwable th) {
            Diag.add("松开续接失败 " + th);
            Diag.lastError = "松开续接失败";
        }
        LinkedHashMap<Integer, Press> linkedHashMap2 = new LinkedHashMap<>(this.held);
        linkedHashMap2.remove(Integer.valueOf(i));
        if (linkedHashMap2.isEmpty()) {
            Diag.add("松开续接失败，改为全部松开");
            releaseAll();
        } else {
            apply(linkedHashMap2, "松一键(重建)");
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void move(int i, int i2, int i3, int i4) {
        Path path;
        Press press = this.lastDesired.get(Integer.valueOf(i));
        if (press == null || press.x != i2 || press.y != i3) {
            this.lastDesired.put(Integer.valueOf(i), new Press(i, i2, i3));
            Diag.add("move 目标 " + i2 + "," + i3 + " lastDesired " + (press == null ? "-" : press.x + "," + press.y) + "->" + i2 + "," + i3 + " (逻辑更新)");
        }
        Press press2 = this.held.get(Integer.valueOf(i));
        if (press2 == null) {
            hold(i, i2, i3);
            return;
        }
        if (press2.x == i2 && press2.y == i3 && this.strokesValid) {
            return;
        }
        if (!this.strokesValid) {
            LinkedHashMap<Integer, Press> linkedHashMap = new LinkedHashMap<>(this.held);
            linkedHashMap.put(Integer.valueOf(i), new Press(i, i2, i3));
            apply(linkedHashMap, "滑动(重按)");
            return;
        }
        int i5 = i4 >= 10 ? i4 : 10;
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap linkedHashMap2 = new LinkedHashMap();
        try {
            for (Press press3 : this.held.values()) {
                int i6 = press3.x;
                int i7 = press3.y;
                if (press3.id == i) {
                    Path path2 = new Path();
                    path2.moveTo(press3.x, press3.y);
                    path2.lineTo(i2, i3);
                    i7 = i3;
                    path = path2;
                    i6 = i2;
                } else {
                    path = path(press3.x, press3.y);
                }
                GestureDescription.StrokeDescription continueStroke = press3.stroke.continueStroke(path, 0L, i5, true);
                Press press4 = new Press(press3.id, i6, i7);
                press4.stroke = continueStroke;
                builder.addStroke(continueStroke);
                linkedHashMap2.put(Integer.valueOf(press3.id), press4);
            }
            if (dispatch(builder.build(), "滑动 " + i)) {
                this.held.clear();
                this.held.putAll(linkedHashMap2);
                scheduleRenew();
                return;
            }
        } catch (Throwable th) {
            Diag.add("滑动续接失败 " + th);
            Diag.lastError = "滑动续接失败";
        }
        LinkedHashMap<Integer, Press> linkedHashMap3 = new LinkedHashMap<>(this.held);
        linkedHashMap3.put(Integer.valueOf(i), new Press(i, i2, i3));
        apply(linkedHashMap3, "滑动(重建)");
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void rebase(int i, int i2, int i3) {
        Iterator<Press> it;
        Press press = this.held.get(Integer.valueOf(i));
        if (press == null) {
            hold(i, i2, i3);
            return;
        }
        if (press.x == i2 && press.y == i3 && this.strokesValid) {
            return;
        }
        this.lastDesired.put(Integer.valueOf(i), new Press(i, i2, i3));
        long seg = seg();
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        try {
            Iterator<Press> it2 = this.held.values().iterator();
            while (it2.hasNext()) {
                Press next = it2.next();
                if (next.id == i) {
                    Press press2 = new Press(i, i2, i3);
                    it = it2;
                    press2.stroke = new GestureDescription.StrokeDescription(path(i2, i3), 0L, seg, true);
                    builder.addStroke(press2.stroke);
                    linkedHashMap.put(Integer.valueOf(i), press2);
                } else {
                    it = it2;
                    if (this.lastDesired.containsKey(Integer.valueOf(next.id))) {
                        Press press3 = new Press(next.id, next.x, next.y);
                        press3.stroke = next.stroke.continueStroke(path(next.x, next.y), 0L, Math.max(1L, seg), true);
                        builder.addStroke(press3.stroke);
                        linkedHashMap.put(Integer.valueOf(next.id), press3);
                    } else {
                        it2 = it;
                    }
                }
                it2 = it;
            }
            if (dispatch(builder.build(), "越界重按")) {
                this.held.clear();
                this.held.putAll(linkedHashMap);
                scheduleRenew();
                return;
            }
        } catch (Throwable th) {
            Diag.add("越界重按续接失败 " + th);
        }
        LinkedHashMap<Integer, Press> linkedHashMap2 = new LinkedHashMap<>(this.held);
        linkedHashMap2.put(Integer.valueOf(i), new Press(i, i2, i3));
        apply(linkedHashMap2, "越界重按(重建)", false);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void movePath(int i, int[] iArr, int[] iArr2, int i2) {
        Path path;
        int i3 = 0;
        if (this.held.get(Integer.valueOf(i)) == null) {
            if (iArr.length > 0) {
                hold(i, iArr[0], iArr2[0]);
            }
            return;
        }
        if (iArr.length == 0) {
            return;
        }
        int i4 = i2 >= 10 ? i2 : 10;
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        try {
            for (Press press : this.held.values()) {
                int i5 = press.x;
                int i6 = press.y;
                if (press.id == i) {
                    Path path2 = new Path();
                    path2.moveTo(press.x, press.y);
                    for (int i7 = i3; i7 < iArr.length; i7++) {
                        path2.lineTo(iArr[i7], iArr2[i7]);
                    }
                    path = path2;
                    i5 = iArr[iArr.length + PIVOT_ID];
                    i6 = iArr2[iArr2.length + PIVOT_ID];
                } else {
                    path = path(press.x, press.y);
                }
                GestureDescription.Builder builder2 = builder;
                GestureDescription.StrokeDescription continueStroke = press.stroke.continueStroke(path, 0L, i4, true);
                Press press2 = new Press(press.id, i5, i6);
                press2.stroke = continueStroke;
                builder2.addStroke(continueStroke);
                linkedHashMap.put(Integer.valueOf(press.id), press2);
                builder = builder2;
                i3 = 0;
            }
            GestureDescription.Builder builder3 = builder;
            StringBuilder sb = new StringBuilder();
            int i8 = 0;
            for (Press press3 : this.held.values()) {
                int i9 = i8 + 1;
                sb.append(" s").append(i8).append(' ');
                if (press3.id == i) {
                    sb.append("移动(").append(press3.x).append(',').append(press3.y).append("->").append(iArr[iArr.length + PIVOT_ID]).append(',').append(iArr2[iArr2.length + PIVOT_ID]).append(')');
                } else {
                    sb.append(press3.id == PIVOT_ID ? "摇杆" : "手指").append('(').append(press3.x).append(',').append(press3.y).append(")不动");
                }
                i8 = i9;
            }
            if (dispatch(builder3.build(), "转向 " + i + ((Object) sb))) {
                this.lastDesired = new LinkedHashMap<>(linkedHashMap);
                this.held.clear();
                this.held.putAll(linkedHashMap);
                scheduleRenew();
                return;
            }
        } catch (Throwable th) {
            Diag.add("转向续接失败 " + th);
            Diag.lastError = "转向续接失败";
        }
        LinkedHashMap<Integer, Press> linkedHashMap2 = new LinkedHashMap<>(this.held);
        linkedHashMap2.put(Integer.valueOf(i), new Press(i, iArr[iArr.length + PIVOT_ID], iArr2[iArr2.length + PIVOT_ID]));
        apply(linkedHashMap2, "转向(重建)");
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void forceRelease(int i) {
        if (this.held.containsKey(Integer.valueOf(i))) {
            LinkedHashMap<Integer, Press> linkedHashMap = new LinkedHashMap<>(this.held);
            linkedHashMap.remove(Integer.valueOf(i));
            if (linkedHashMap.isEmpty()) {
                releaseAll();
            } else {
                this.held.clear();
                apply(linkedHashMap, "强制松开 " + i);
            }
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void swipe(int i, int i2, int i3, int i4, int i5) {
        final LinkedHashMap linkedHashMap = new LinkedHashMap(this.held);
        if (!linkedHashMap.isEmpty()) {
            releaseAll();
        }
        long max = Math.max(70, i5);
        try {
            Path path = new Path();
            path.moveTo(i, i2);
            path.lineTo(i3, i4);
            dispatch(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path, 0L, max, false)).build(), "滑动按键");
        } catch (Throwable th) {
            Diag.add("滑动按键失败 " + th);
            Diag.lastError = "滑动按键失败";
        }
        if (!linkedHashMap.isEmpty()) {
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.Injector.3
                @Override // java.lang.Runnable
                public void run() {
                    Injector.this.apply(linkedHashMap, "滑动后恢复", false);
                }
            }, max + 60);
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void releaseAll() {
        if (this.held.isEmpty()) {
            this.lastDesired.clear();
            return;
        }
        Iterator<Integer> it = this.held.keySet().iterator();
        boolean z = false;
        int i = 0;
        while (it.hasNext()) {
            if (!this.lastDesired.containsKey(it.next())) {
                i++;
            }
        }
        Diag.add("全部松开 " + this.held.size() + " 根（其中孤儿 " + i + " 根）ids=" + heldDump());
        this.lastDesired.clear();
        if (!this.strokesValid) {
            Diag.add("笔画已失效（指针已被系统抬起），只清状态不发松开手势");
            this.held.clear();
            this.lastDesired.clear();
            this.h.removeCallbacks(this.renew);
            return;
        }
        GestureDescription.Builder builder = new GestureDescription.Builder();
        try {
            for (Press press : this.held.values()) {
                builder.addStroke(press.stroke.continueStroke(path(press.x, press.y), 0L, 1L, false));
            }
            z = dispatch(builder.build(), "松开全部");
        } catch (Throwable th) {
            Diag.add("全部松开失败 " + th);
            Diag.lastError = "全部松开失败";
        }
        if (z) {
            this.held.clear();
            this.h.removeCallbacks(this.renew);
        } else {
            Diag.add("全部松开未提交，保留状态等待重试");
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void tap(int i, int i2, int i3) {
        try {
            int i5 = i3 < 1 ? 1 : i3;
            if (this.held.isEmpty()) {
                if (dispatch(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path(i, i2), 0L, i5, false)).build(), "点击")) {
                    Diag.taps++;
                }
                return;
            }
            long seg = seg();
            long rebuildMs = hasPivot(this.held) ? 0L : Cfg.rebuildMs(this.svc);
            GestureDescription.Builder builder2 = new GestureDescription.Builder();
            LinkedHashMap<Integer, Press> linkedHashMap2 = new LinkedHashMap<>();
            for (Press press3 : this.held.values()) {
                Press press = new Press(press3.id, press3.x, press3.y);
                Press press6 = this.lastDesired.get(Integer.valueOf(press3.id));
                if (press6 != null && (press6.x != press3.x || press6.y != press3.y)) {
                    Diag.add("tap 重按 " + (press3.id == PIVOT_ID ? "摇杆" : "手指") + " 从 held(" + press3.x + "," + press3.y + ") 改为 lastDesired(" + press6.x + "," + press6.y + ") strokesValid=" + this.strokesValid);
                    press = new Press(press3.id, press6.x, press6.y);
                }
                if (!this.gestureDone || !this.strokesValid) {
                    press.stroke = stroke(press, rebuildMs, seg);
                } else {
                    try {
                        press.stroke = press3.stroke.continueStroke(path(press.x, press.y), 0L, Math.max(1L, seg), true);
                    } catch (Throwable th) {
                        press.stroke = stroke(press, rebuildMs, seg);
                    }
                }
                builder2.addStroke(press.stroke);
                linkedHashMap2.put(Integer.valueOf(press.id), press);
            }
            builder2.addStroke(new GestureDescription.StrokeDescription(path(i, i2), Math.max(0L, rebuildMs), Math.max(1, i5), false));
            if (dispatch(builder2.build(), "点击+保持")) {
                Diag.taps++;
                this.held.clear();
                this.held.putAll(linkedHashMap2);
                scheduleRenew();
            }
        } catch (Throwable th0) {
            Diag.add("点击失败 " + th0);
            Diag.lastError = "点击失败";
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized boolean holdPath(final int i, final int i2, final int i3, final int i4, final int i5, final int i6) {
        int i7 = i;
        synchronized (this) {
            if (cleanRebuild(new Runnable() { // from class: com.keyflow.Injector.4
                @Override // java.lang.Runnable
                public void run() {
                    Injector.this.holdPath(i, i2, i3, i4, i5, i6);
                }
            })) {
                return true;
            }
            Press press = this.held.get(Integer.valueOf(i));
            if (press != null) {
                Diag.add("holdPath 重按已有手指 id=" + i7 + " 旧(" + press.x + "," + press.y + ") 新(" + i4 + "," + i5 + ") rebuildMs=" + Cfg.rebuildMs(this.svc));
            }
            Press press2 = this.lastDesired.get(Integer.valueOf(i));
            if (press2 == null || press2.x != i4 || press2.y != i5) {
                this.lastDesired.put(Integer.valueOf(i), new Press(i7, i4, i5));
                Diag.add("滑出目标 " + i4 + "," + i5 + " lastDesired " + (press2 == null ? "-" : press2.x + "," + press2.y) + "->" + i4 + "," + i5 + " (逻辑更新)");
            }
            int i8 = i6;
            if (i8 < 1) {
                i8 = 1;
            }
            long seg = seg();
            long rebuildMs = this.held.isEmpty() ? 0L : Cfg.rebuildMs(this.svc);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            try {
                for (Press press3 : this.held.values()) {
                    if (press3.id != i7) {
                        if (!this.lastDesired.containsKey(Integer.valueOf(press3.id))) {
                            Diag.add("holdPath 跳过孤儿手指 " + press3.id);
                        } else {
                            Press press4 = new Press(press3.id, press3.x, press3.y);
                            press4.stroke = new GestureDescription.StrokeDescription(path(press3.x, press3.y), rebuildMs, seg, true);
                            builder.addStroke(press4.stroke);
                            linkedHashMap.put(Integer.valueOf(press4.id), press4);
                            i7 = i;
                        }
                    }
                }
                Path path = new Path();
                path.moveTo(i2, i3);
                path.lineTo(i4, i5);
                GestureDescription.StrokeDescription strokeDescription = new GestureDescription.StrokeDescription(path, rebuildMs, i8, true);
                builder.addStroke(strokeDescription);
                Press press5 = new Press(i, i4, i5);
                press5.stroke = strokeDescription;
                linkedHashMap.put(Integer.valueOf(i), press5);
                if (!dispatch(builder.build(), "滑出 " + i + " " + i4 + "," + i5)) {
                    return false;
                }
                this.lastDesired = new LinkedHashMap<>(linkedHashMap);
                this.held.clear();
                this.held.putAll(linkedHashMap);
                scheduleRenew();
                return true;
            } catch (Throwable th) {
                Diag.add("滑出手势失败 " + th);
                Diag.lastError = "滑出手势失败";
                return false;
            }
        }
    }

    private boolean cleanRebuild(Runnable runnable) {
        if (!Cfg.cleanOn(this.svc) || this.held.isEmpty()) {
            return false;
        }
        Diag.add("干净重建：先抬起全部手指");
        releaseAll();
        this.h.postDelayed(runnable, Cfg.cleanGapMs(this.svc));
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean apply(LinkedHashMap<Integer, Press> linkedHashMap, String str) {
        return apply(linkedHashMap, str, true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean apply(LinkedHashMap<Integer, Press> linkedHashMap, final String str, boolean z) {
        long rebuildMs;
        final LinkedHashMap linkedHashMap2 = new LinkedHashMap(linkedHashMap);
        if (cleanRebuild(new Runnable() { // from class: com.keyflow.Injector.5
            @Override // java.lang.Runnable
            public void run() {
                Injector.this.apply(linkedHashMap2, str);
            }
        })) {
            return true;
        }
        long seg = seg();
        boolean hasPivot = hasPivot(linkedHashMap);
        if (this.held.isEmpty()) {
            rebuildMs = 0;
        } else {
            rebuildMs = hasPivot ? 0 : Cfg.rebuildMs(this.svc);
        }
        long j = rebuildMs;
        GestureDescription.Builder builder = new GestureDescription.Builder();
        LinkedHashMap linkedHashMap3 = new LinkedHashMap();
        try {
            for (Press press : linkedHashMap.values()) {
                if (!this.held.containsKey(Integer.valueOf(press.id))) {
                    Diag.add("保留新手指 " + press.id + "（held 无、desired 有）");
                }
                Press press2 = new Press(press.id, press.x, press.y);
                press2.stroke = stroke(press2, j, seg);
                builder.addStroke(press2.stroke);
                linkedHashMap3.put(Integer.valueOf(press2.id), press2);
            }
            if (!linkedHashMap3.isEmpty()) {
                if (!dispatch(builder.build(), str)) {
                    return false;
                }
                this.lastDesired = new LinkedHashMap<>(linkedHashMap3);
                this.held.clear();
                this.held.putAll(linkedHashMap3);
                scheduleRenew();
                return true;
            }
            Diag.add("重建后已无手指，改为全部松开");
            releaseAll();
            return true;
        } catch (Throwable th) {
            Diag.add("重建手势失败 " + th);
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void probeGap(String str, long j) {
        if ((!str.startsWith("滑动") && !str.startsWith("转向") && !str.startsWith("滑出")) || j < 0 || j > 60000) {
            return;
        }
        this.probeBuf[this.probeN % this.probeBuf.length] = (int) j;
        this.probeN++;
        int min = Math.min(this.probeN, this.probeBuf.length);
        if (min > 0 && this.probeN % 50 == 0) {
            int[] iArr = new int[min];
            System.arraycopy(this.probeBuf, 0, iArr, 0, min);
            Arrays.sort(iArr);
            Diag.add("摇杆间隔 共" + this.probeN + " n=" + min + " p50=" + iArr[min / 2] + "ms p90=" + iArr[(int) (min * 0.9d)] + "ms max=" + iArr[min + PIVOT_ID] + "ms");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean dispatch(GestureDescription gestureDescription, final String str) {
        boolean z;
        final long uptimeMillis = SystemClock.uptimeMillis();
        final long j = uptimeMillis - this.lastDispatchAt;
        final int i = this.seq + 1;
        this.seq = i;
        boolean z2 = this.gestureDone;
        this.gestureDone = false;
        if (!z2 && !str.startsWith("重同步")) {
            Diag.add("新注入覆盖在飞手势[" + str + "] #" + i);
        }
        try {
            {
                boolean dispatchGesture = this.svc.dispatchGesture(gestureDescription, new AccessibilityService.GestureResultCallback() { // from class: com.keyflow.Injector.7
                    @Override // android.accessibilityservice.AccessibilityService.GestureResultCallback
                    public void onCompleted(GestureDescription gestureDescription2) {
                        long uptimeMillis2 = SystemClock.uptimeMillis() - uptimeMillis;
                        if (i == Injector.this.seq) {
                            Injector.this.gestureDone = true;
                            Diag.add("完成[" + str + "] 用时=" + uptimeMillis2 + "ms #" + i);
                            Injector.this.probeGap(str, j);
                            return;
                        }
                        Diag.add("完成[" + str + "] #" + i + " 旧代(不改状态)");
                    }

                    @Override // android.accessibilityservice.AccessibilityService.GestureResultCallback
                    public void onCancelled(GestureDescription gestureDescription2) {
                        Injector.this.gestureDone = true;
                        if (i == Injector.this.seq) {
                            Injector.this.strokesValid = false;
                            Injector.this.userCancelAt = SystemClock.uptimeMillis();
                            Diag.add("手势被外部取消[" + str + "] #" + i + "（多半是用户摸了屏幕）· 在按=" + Injector.this.heldDump());
                            if (MapService.I != null) {
                                try {
                                    MapService.I.onGestureCancelled();
                                } catch (Throwable th) {
                                }
                            }
                            if (Injector.this.resyncPaused) {
                                Diag.add("重同步暂停中，忽略这次取消");
                                return;
                            }
                            Injector.this.deadUntil = SystemClock.uptimeMillis() + 200;
                            Diag.add("外部取消，进入 200ms 死区");
                            Injector.this.h.removeCallbacks(Injector.this.resync);
                            Injector.this.h.postDelayed(Injector.this.resync, 200L);
                            return;
                        }
                        Diag.add("手势被取消[" + str + "] #" + i + " 旧代忽略 · 当前在按=" + Injector.this.heldDump());
                        if (MapService.I != null) {
                            try {
                                MapService.I.onGestureCancelled();
                            } catch (Throwable th2) {
                            }
                        }
                    }
                }, this.h);
                this.dispatched++;
                this.lastDispatchAt = uptimeMillis;
                if (dispatchGesture && !str.startsWith("重同步")) {
                    this.resyncCount = 0;
                }
                if (dispatchGesture) {
                    this.strokesValid = true;
                }
                this.h.removeCallbacks(this.keepAlive);
                if (dispatchGesture) {
                    this.h.postDelayed(this.keepAlive, 4000L);
                }
                long uptimeMillis2 = SystemClock.uptimeMillis() - uptimeMillis;
                Diag.lastInject = str + (dispatchGesture ? " · 已提交" : " · 被拒绝");
                if (!dispatchGesture) {
                    Diag.fails++;
                    Diag.lastError = "dispatch 返回 false";
                }
                Diag.add("dispatch[" + str + "] strokes=" + gestureDescription.getStrokeCount() + (dispatchGesture ? " OK" : " 被拒") + " 耗时=" + uptimeMillis2 + "ms 间隔=" + j + "ms #" + i);
                return dispatchGesture;
            }
        } catch (Throwable th) {
            Diag.fails++;
            Diag.lastError = "dispatch 异常";
            Diag.add("注入异常(" + str + ") " + th);
            return false;
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized int activeCount() {
        return this.held.size();
    }

    @Override // com.keyflow.TouchInjector
    public synchronized String chainInfo() {
        StringBuilder sb;
        sb = new StringBuilder();
        for (Press press : this.held.values()) {
            if (sb.length() > 0) {
                sb.append(" / ");
            }
            sb.append('[').append(press.x).append(',').append(press.y).append(']');
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void shutdown() {
        this.h.removeCallbacks(this.renew);
        releaseAll();
    }

    @Override // com.keyflow.TouchInjector
    public int dispatched() {
        return this.dispatched;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized String heldDump() {
        StringBuilder sb;
        sb = new StringBuilder();
        for (Press press : this.held.values()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(press.id).append('@').append(press.x).append(',').append(press.y);
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }

    @Override // com.keyflow.TouchInjector
    public synchronized List<Integer> heldIds() {
        return new ArrayList(this.held.keySet());
    }

    @Override // com.keyflow.TouchInjector
    public synchronized List<String> ids() {
        ArrayList arrayList;
        arrayList = new ArrayList();
        for (Press press : this.held.values()) {
            arrayList.add(press.id + "@" + press.x + "," + press.y);
        }
        return arrayList;
    }
}
