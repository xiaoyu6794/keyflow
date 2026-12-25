package com.keyflow;

import android.content.Context;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/**
 * Shizuku 输入注入后端：通过 shell 身份调用系统 IInputManager.injectInputEvent，
 * 直接发原生 MotionEvent，不再走无障碍 dispatchGesture。
 */
public class ShizukuTouchInjector implements TouchInjector {
    private static final int MODE_ASYNC = 0;
    private static final int TAP_ID_BASE = -40000;
    private static final int SWIPE_ID_BASE = -30000;
    private static final int MAX_POINTERS = 16;

    private static final class Contact {
        final int pointerId;
        float x, y;
        Contact(int pointerId, float x, float y) {
            this.pointerId = pointerId;
            this.x = x;
            this.y = y;
        }
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Integer, Contact> contacts = new LinkedHashMap<>();
    private Object inputManager;
    private Method injectMethod;
    private boolean ready = false;
    private long downTime = 0;
    private int tapSeq = 0;
    private int swipeSeq = 0;
    private int dispatched = 0;
    private int lastErrorAt = 0;
    private String lastError = "";

    public ShizukuTouchInjector(Context c) {}

    private boolean ensureReady() {
        if (injectMethod != null) return true;
        try {
            if (!Shizuku.pingBinder()) {
                error("Shizuku 服务未运行");
                return false;
            }
            IBinder binder = SystemServiceHelper.getSystemService("input");
            if (binder == null) {
                error("找不到系统 input 服务");
                return false;
            }
            Class<?> stub = Class.forName("android.hardware.input.IInputManager$Stub");
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            Object manager = asInterface.invoke(null, new ShizukuBinderWrapper(binder));
            if (manager == null) {
                error("IInputManager 代理为空");
                return false;
            }
            Method m;
            try {
                m = Class.forName("android.hardware.input.IInputManager")
                        .getMethod("injectInputEvent", InputEvent.class, int.class);
            } catch (Throwable t) {
                m = manager.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
            }
            inputManager = manager;
            injectMethod = m;
            ready = true;
            Diag.add("Shizuku 输入注入已初始化");
            return true;
        } catch (Throwable t) {
            inputManager = null;
            injectMethod = null;
            ready = false;
            error("初始化失败 " + t.getClass().getSimpleName() + ": " + t.getMessage());
            return false;
        }
    }

    private void error(String msg) {
        lastError = msg == null ? "" : msg;
        long now = SystemClock.uptimeMillis();
        if (now - lastErrorAt > 1200) {
            lastErrorAt = (int) now;
            Diag.add("Shizuku 注入: " + lastError);
        }
    }

    private int freePointerId() {
        boolean[] used = new boolean[MAX_POINTERS];
        for (Contact c : contacts.values()) {
            if (c.pointerId >= 0 && c.pointerId < MAX_POINTERS) used[c.pointerId] = true;
        }
        for (int i = 0; i < MAX_POINTERS; i++) if (!used[i]) return i;
        return -1;
    }

    private MotionEvent build(int action) {
        if (contacts.isEmpty()) return null;
        int n = contacts.size();
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
        int i = 0;
        boolean up = action == MotionEvent.ACTION_UP;
        for (Contact c : contacts.values()) {
            MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
            p.id = c.pointerId;
            p.toolType = MotionEvent.TOOL_TYPE_FINGER;
            props[i] = p;
            MotionEvent.PointerCoords q = new MotionEvent.PointerCoords();
            q.x = c.x;
            q.y = c.y;
            q.pressure = up ? 0f : 1f;
            q.size = 1f;
            coords[i] = q;
            i++;
        }
        return MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, n,
                props, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0);
    }

    private boolean send(int action) {
        // 失败一定要计次：MapService 的看门狗靠 Diag.fails 判断「注入是不是彻底坏了」，
        // 不计次的话 Shizuku 一没授权就是全键静默失效、永远不会自愈。
        if (!ensureReady()) {
            Diag.fails++;
            Diag.lastInject = "Shizuku " + lastError;
            return false;
        }
        MotionEvent ev = build(action);
        if (ev == null) return false;
        try {
            Object r = injectMethod.invoke(inputManager, ev, MODE_ASYNC);
            boolean ok = !(r instanceof Boolean) || (Boolean) r;
            if (ok) {
                dispatched++;
                Diag.lastInject = "Shizuku injectInputEvent · 已提交";
            } else {
                Diag.fails++;
                Diag.lastInject = "Shizuku injectInputEvent · 被拒绝";
                error("injectInputEvent 返回 false");
            }
            return ok;
        } catch (Throwable t) {
            Diag.fails++;
            Diag.lastInject = "Shizuku injectInputEvent · 异常";
            error("injectInputEvent 异常 " + t.getClass().getSimpleName());
            injectMethod = null;
            inputManager = null;
            ready = false;
            return false;
        } finally {
            try { ev.recycle(); } catch (Throwable ignored) {}
        }
    }

    private int indexOf(int id) {
        int i = 0;
        for (Integer k : contacts.keySet()) {
            if (k == id) return i;
            i++;
        }
        return -1;
    }

    @Override public synchronized void hardReset() {
        h.removeCallbacksAndMessages(null);
        releaseAll();
        injectMethod = null;
        inputManager = null;
        ready = false;
        Diag.add("Shizuku 注入状态已重置");
    }

    @Override public void setPivot(int x, int y) {}
    @Override public void clearPivot() {}

    @Override public synchronized boolean hold(int id, int x, int y) {
        if (contacts.containsKey(id)) return true;
        if (contacts.isEmpty()) downTime = SystemClock.uptimeMillis();
        int pid = freePointerId();
        if (pid < 0) {
            error("触点数量已满");
            return false;
        }
        contacts.put(id, new Contact(pid, x, y));
        int index = contacts.size() - 1;
        int action = index == 0 ? MotionEvent.ACTION_DOWN
                : MotionEvent.ACTION_POINTER_DOWN | (index << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        if (!send(action)) {
            contacts.remove(id);
            if (contacts.isEmpty()) downTime = 0;
            return false;
        }
        return true;
    }

    private boolean releaseInternal(int id) {
        Contact c = contacts.get(id);
        if (c == null) return true;
        int index = indexOf(id);
        int action = contacts.size() == 1 ? MotionEvent.ACTION_UP
                : MotionEvent.ACTION_POINTER_UP | (Math.max(0, index) << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        boolean ok = send(action);
        contacts.remove(id);
        if (contacts.isEmpty()) downTime = 0;
        return ok;
    }

    @Override public synchronized void release(int id) { releaseInternal(id); }

    @Override public synchronized boolean releaseAt(int id, int x, int y, int ms) {
        Contact c = contacts.get(id);
        if (c == null) return true;
        if (c.x != x || c.y != y) {
            c.x = x;
            c.y = y;
            send(MotionEvent.ACTION_MOVE);
        }
        return releaseInternal(id);
    }

    @Override public synchronized void move(int id, int x, int y, int ms) {
        Contact c = contacts.get(id);
        if (c == null) {
            hold(id, x, y);
            return;
        }
        if (c.x == x && c.y == y) return;
        c.x = x;
        c.y = y;
        send(MotionEvent.ACTION_MOVE);
    }

    @Override public synchronized void rebase(int id, int x, int y) {
        Contact c = contacts.get(id);
        if (c == null) { hold(id, x, y); return; }
        if (c.x == x && c.y == y) return;
        // 先抬起旧触点，再在对面重新按下，中间不产生跨越屏幕的移动
        releaseInternal(id);
        hold(id, x, y);
    }

    @Override public synchronized void movePath(int id, int[] xs, int[] ys, int ms) {
        if (xs == null || ys == null || xs.length == 0) return;
        if (!contacts.containsKey(id)) hold(id, xs[0], ys[0]);
        Contact c = contacts.get(id);
        if (c == null) return;
        int n = Math.min(xs.length, ys.length);
        for (int i = 0; i < n; i++) {
            c.x = xs[i];
            c.y = ys[i];
            send(MotionEvent.ACTION_MOVE);
        }
    }

    @Override public synchronized void forceRelease(int id) {
        releaseInternal(id);
    }

    @Override public synchronized void swipe(final int x0, final int y0,
                                              final int x1, final int y1, int ms) {
        final LinkedHashMap<Integer, float[]> keep = new LinkedHashMap<>();
        for (Integer id : contacts.keySet()) {
            Contact c = contacts.get(id);
            keep.put(id, new float[]{c.x, c.y});
        }
        for (Integer id : new ArrayList<>(contacts.keySet())) releaseInternal(id);
        final int sid = SWIPE_ID_BASE - (swipeSeq++);
        if (!hold(sid, x0, y0)) {
            restore(keep, 60);
            return;
        }
        final int dur = Math.max(70, ms);
        final int steps = Math.max(6, Math.min(30, dur / 16));
        final long gap = Math.max(8, dur / steps);
        for (int i = 1; i <= steps; i++) {
            final int step = i;
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    synchronized (ShizukuTouchInjector.this) {
                        Contact c = contacts.get(sid);
                        if (c == null) return;
                        float t = step / (float) steps;
                        c.x = x0 + (x1 - x0) * t;
                        c.y = y0 + (y1 - y0) * t;
                        send(MotionEvent.ACTION_MOVE);
                    }
                }
            }, gap * i);
        }
        h.postDelayed(new Runnable() {
            @Override public void run() {
                synchronized (ShizukuTouchInjector.this) {
                    releaseInternal(sid);
                    restore(keep, 60);
                }
            }
        }, dur + gap);
    }

    private void restore(final LinkedHashMap<Integer, float[]> keep, long delay) {
        if (keep.isEmpty()) return;
        h.postDelayed(new Runnable() {
            @Override public void run() {
                synchronized (ShizukuTouchInjector.this) {
                    for (java.util.Map.Entry<Integer, float[]> e : keep.entrySet()) {
                        if (!contacts.containsKey(e.getKey())) hold(e.getKey(), (int) e.getValue()[0], (int) e.getValue()[1]);
                    }
                }
            }
        }, delay);
    }

    @Override public synchronized void releaseAll() {
        for (Integer id : new ArrayList<>(contacts.keySet())) releaseInternal(id);
    }

    @Override public synchronized void tap(final int x, final int y, int ms) {
        final int id = TAP_ID_BASE - (tapSeq++);
        if (!hold(id, x, y)) return;
        h.postDelayed(new Runnable() {
            @Override public void run() {
                synchronized (ShizukuTouchInjector.this) { releaseInternal(id); }
            }
        }, Math.max(1, ms));
    }

    @Override public synchronized boolean holdPath(int id, int x0, int y0,
                                                    int x1, int y1, int ms) {
        if (!contacts.containsKey(id)) {
            if (!hold(id, x0, y0)) return false;
        }
        Contact c = contacts.get(id);
        if (c == null) return false;
        c.x = x1;
        c.y = y1;
        return send(MotionEvent.ACTION_MOVE);
    }

    @Override public synchronized int activeCount() { return contacts.size(); }

    @Override public synchronized String chainInfo() {
        StringBuilder b = new StringBuilder();
        for (Contact c : contacts.values()) {
            if (b.length() > 0) b.append(" / ");
            b.append('[').append((int) c.x).append(',').append((int) c.y).append(']');
        }
        return b.length() == 0 ? "无" : b.toString();
    }

    @Override public synchronized void shutdown() {
        h.removeCallbacksAndMessages(null);
        releaseAll();
        injectMethod = null;
        inputManager = null;
        ready = false;
    }

    @Override public int dispatched() { return dispatched; }

    @Override public synchronized String heldDump() {
        StringBuilder b = new StringBuilder();
        for (java.util.Map.Entry<Integer, Contact> e : contacts.entrySet()) {
            if (b.length() > 0) b.append(';');
            Contact c = e.getValue();
            b.append(e.getKey()).append('@').append((int) c.x).append(',').append((int) c.y);
        }
        return b.length() == 0 ? "-" : b.toString();
    }

    @Override public synchronized List<Integer> heldIds() {
        return new ArrayList<>(contacts.keySet());
    }

    @Override public synchronized List<String> ids() {
        ArrayList<String> out = new ArrayList<>();
        for (java.util.Map.Entry<Integer, Contact> e : contacts.entrySet()) {
            Contact c = e.getValue();
            out.add(e.getKey() + "@" + (int) c.x + "," + (int) c.y);
        }
        return out;
    }
}
