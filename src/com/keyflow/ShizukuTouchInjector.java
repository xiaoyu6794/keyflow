package com.keyflow;

import android.content.Context;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/* loaded from: classes.dex */
public class ShizukuTouchInjector implements TouchInjector {
    private static final int MAX_POINTERS = 16;
    private static final int MODE_ASYNC = 0;
    private static final int SWIPE_ID_BASE = -30000;
    private static final int TAP_ID_BASE = -40000;
    private Method injectMethod;
    private Object inputManager;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Integer, Contact> contacts = new LinkedHashMap<>();
    private boolean ready = false;
    private long downTime = 0;
    private int tapSeq = 0;
    private int swipeSeq = 0;
    private int dispatched = 0;
    private int lastErrorAt = 0;
    private String lastError = "";

    private static final class Contact {
        final int pointerId;
        float x;
        float y;

        Contact(int i, float f, float f2) {
            this.pointerId = i;
            this.x = f;
            this.y = f2;
        }
    }

    public ShizukuTouchInjector(Context context) {
    }

    private boolean ensureReady() {
        Method method;
        if (this.injectMethod != null) {
            return true;
        }
        try {
            if (!Shizuku.pingBinder()) {
                error("Shizuku 服务未运行");
                return false;
            }
            IBinder systemService = SystemServiceHelper.getSystemService("input");
            if (systemService != null) {
                Object invoke = Class.forName("android.hardware.input.IInputManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, new ShizukuBinderWrapper(systemService));
                if (invoke == null) {
                    error("IInputManager 代理为空");
                    return false;
                }
                try {
                    method = Class.forName("android.hardware.input.IInputManager").getMethod("injectInputEvent", InputEvent.class, Integer.TYPE);
                } catch (Throwable th) {
                    method = invoke.getClass().getMethod("injectInputEvent", InputEvent.class, Integer.TYPE);
                }
                this.inputManager = invoke;
                this.injectMethod = method;
                this.ready = true;
                Diag.add("Shizuku 输入注入已初始化");
                return true;
            }
            error("找不到系统 input 服务");
            return false;
        } catch (Throwable th2) {
            this.inputManager = null;
            this.injectMethod = null;
            this.ready = false;
            error("初始化失败 " + th2.getClass().getSimpleName() + ": " + th2.getMessage());
            return false;
        }
    }

    private void error(String str) {
        if (str == null) {
            str = "";
        }
        this.lastError = str;
        long uptimeMillis = SystemClock.uptimeMillis();
        if (uptimeMillis - this.lastErrorAt > 1200) {
            this.lastErrorAt = (int) uptimeMillis;
            Diag.add("Shizuku 注入: " + this.lastError);
        }
    }

    private int freePointerId() {
        boolean[] zArr = new boolean[16];
        for (Contact contact : this.contacts.values()) {
            if (contact.pointerId >= 0 && contact.pointerId < 16) {
                zArr[contact.pointerId] = true;
            }
        }
        for (int i = 0; i < 16; i++) {
            if (!zArr[i]) {
                return i;
            }
        }
        return -1;
    }

    private MotionEvent build(int i) {
        if (this.contacts.isEmpty()) {
            return null;
        }
        int size = this.contacts.size();
        MotionEvent.PointerProperties[] pointerPropertiesArr = new MotionEvent.PointerProperties[size];
        MotionEvent.PointerCoords[] pointerCoordsArr = new MotionEvent.PointerCoords[size];
        int i2 = 0;
        boolean z = i == 1;
        for (Contact contact : this.contacts.values()) {
            MotionEvent.PointerProperties pointerProperties = new MotionEvent.PointerProperties();
            pointerProperties.id = contact.pointerId;
            pointerProperties.toolType = 1;
            pointerPropertiesArr[i2] = pointerProperties;
            MotionEvent.PointerCoords pointerCoords = new MotionEvent.PointerCoords();
            pointerCoords.x = contact.x;
            pointerCoords.y = contact.y;
            pointerCoords.pressure = z ? 0.0f : 1.0f;
            pointerCoords.size = 1.0f;
            pointerCoordsArr[i2] = pointerCoords;
            i2++;
        }
        return MotionEvent.obtain(this.downTime, SystemClock.uptimeMillis(), i, size, pointerPropertiesArr, pointerCoordsArr, 0, 0, 1.0f, 1.0f, 0, 0, 4098, 0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Can't wrap try/catch for region: R(8:8|9|(5:14|(1:16)(1:22)|17|18|19)|23|(0)(0)|17|18|19) */
    /* JADX WARN: Removed duplicated region for block: B:16:0x0032 A[Catch: all -> 0x0044, TryCatch #2 {all -> 0x0044, blocks: (B:9:0x000f, B:11:0x0024, B:16:0x0032, B:22:0x0038), top: B:8:0x000f }] */
    /* JADX WARN: Removed duplicated region for block: B:22:0x0038 A[Catch: all -> 0x0044, TRY_LEAVE, TryCatch #2 {all -> 0x0044, blocks: (B:9:0x000f, B:11:0x0024, B:16:0x0032, B:22:0x0038), top: B:8:0x000f }] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public boolean send(int i) {
        MotionEvent build;
        boolean z;
        if (!ensureReady() || (build = build(i)) == null) {
            return false;
        }
        try {
            Object invoke = this.injectMethod.invoke(this.inputManager, build, 0);
            if ((invoke instanceof Boolean) && !((Boolean) invoke).booleanValue()) {
                z = false;
                if (z) {
                    error("injectInputEvent 返回 false");
                } else {
                    this.dispatched++;
                }
                return z;
            }
            z = true;
            if (z) {
            }
            return z;
        } catch (Throwable th) {
            try {
                error("injectInputEvent 异常 " + th.getClass().getSimpleName());
                this.injectMethod = null;
                this.inputManager = null;
                this.ready = false;
                try {
                    build.recycle();
                } catch (Throwable th2) {
                }
                return false;
            } finally {
                try {
                    build.recycle();
                } catch (Throwable th3) {
                }
            }
        }
    }

    private int indexOf(int i) {
        Iterator<Integer> it = this.contacts.keySet().iterator();
        int i2 = 0;
        while (it.hasNext()) {
            if (it.next().intValue() == i) {
                return i2;
            }
            i2++;
        }
        return -1;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void hardReset() {
        this.h.removeCallbacksAndMessages(null);
        releaseAll();
        this.injectMethod = null;
        this.inputManager = null;
        this.ready = false;
        Diag.add("Shizuku 注入状态已重置");
    }

    @Override // com.keyflow.TouchInjector
    public void setPivot(int i, int i2) {
    }

    @Override // com.keyflow.TouchInjector
    public void clearPivot() {
    }

    @Override // com.keyflow.TouchInjector
    public synchronized boolean hold(int i, int i2, int i3) {
        int i4;
        if (this.contacts.containsKey(Integer.valueOf(i))) {
            return true;
        }
        if (this.contacts.isEmpty()) {
            this.downTime = SystemClock.uptimeMillis();
        }
        int freePointerId = freePointerId();
        if (freePointerId < 0) {
            error("触点数量已满");
            return false;
        }
        this.contacts.put(Integer.valueOf(i), new Contact(freePointerId, i2, i3));
        int size = this.contacts.size() - 1;
        if (size == 0) {
            i4 = 0;
        } else {
            i4 = (size << 8) | 5;
        }
        if (send(i4)) {
            return true;
        }
        this.contacts.remove(Integer.valueOf(i));
        if (this.contacts.isEmpty()) {
            this.downTime = 0L;
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean releaseInternal(int i) {
        int i2 = 1;
        if (this.contacts.get(Integer.valueOf(i)) == null) {
            return true;
        }
        int indexOf = indexOf(i);
        if (this.contacts.size() != 1) {
            i2 = (Math.max(0, indexOf) << 8) | 6;
        }
        boolean send = send(i2);
        this.contacts.remove(Integer.valueOf(i));
        if (this.contacts.isEmpty()) {
            this.downTime = 0L;
        }
        return send;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void release(int i) {
        releaseInternal(i);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized boolean releaseAt(int i, int i2, int i3, int i4) {
        Contact contact = this.contacts.get(Integer.valueOf(i));
        if (contact == null) {
            return true;
        }
        float f = i2;
        if (contact.x != f || contact.y != i3) {
            contact.x = f;
            contact.y = i3;
            send(2);
        }
        return releaseInternal(i);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void move(int i, int i2, int i3, int i4) {
        Contact contact = this.contacts.get(Integer.valueOf(i));
        if (contact == null) {
            hold(i, i2, i3);
            return;
        }
        float f = i2;
        if (contact.x == f && contact.y == i3) {
            return;
        }
        contact.x = f;
        contact.y = i3;
        send(2);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void rebase(int i, int i2, int i3) {
        Contact contact = this.contacts.get(Integer.valueOf(i));
        if (contact == null) {
            hold(i, i2, i3);
        } else {
            if (contact.x == i2 && contact.y == i3) {
                return;
            }
            releaseInternal(i);
            hold(i, i2, i3);
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void movePath(int i, int[] iArr, int[] iArr2, int i2) {
        if (iArr != null && iArr2 != null) {
            if (iArr.length != 0) {
                if (!this.contacts.containsKey(Integer.valueOf(i))) {
                    hold(i, iArr[0], iArr2[0]);
                }
                Contact contact = this.contacts.get(Integer.valueOf(i));
                if (contact == null) {
                    return;
                }
                int min = Math.min(iArr.length, iArr2.length);
                for (int i3 = 0; i3 < min; i3++) {
                    contact.x = iArr[i3];
                    contact.y = iArr2[i3];
                    send(2);
                }
            }
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void forceRelease(int i) {
        releaseInternal(i);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void swipe(final int i, final int i2, final int i3, final int i4, int i5) {
        final LinkedHashMap<Integer, float[]> linkedHashMap = new LinkedHashMap<>();
        for (Integer num : this.contacts.keySet()) {
            Contact contact = this.contacts.get(num);
            linkedHashMap.put(num, new float[]{contact.x, contact.y});
        }
        Iterator it = new ArrayList(this.contacts.keySet()).iterator();
        while (it.hasNext()) {
            releaseInternal(((Integer) it.next()).intValue());
        }
        int i6 = this.swipeSeq;
        this.swipeSeq = i6 + 1;
        final int i7 = (-30000) - i6;
        if (!hold(i7, i, i2)) {
            restore(linkedHashMap, 60L);
            return;
        }
        int max = Math.max(70, i5);
        int max2 = Math.max(6, Math.min(30, max / 16));
        long max3 = Math.max(8, max / max2);
        int i8 = 1;
        while (i8 <= max2) {
            final int i9 = i8;
            final int i10 = max2;
            int i11 = max2;
            int i12 = i8;
            long j = max3;
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.ShizukuTouchInjector.1
                @Override // java.lang.Runnable
                public void run() {
                    synchronized (ShizukuTouchInjector.this) {
                        Contact contact2 = (Contact) ShizukuTouchInjector.this.contacts.get(Integer.valueOf(i7));
                        if (contact2 == null) {
                            return;
                        }
                        float f = i9 / i10;
                        contact2.x = i + ((i3 - i) * f);
                        contact2.y = i2 + ((i4 - i2) * f);
                        ShizukuTouchInjector.this.send(2);
                    }
                }
            }, j * i12);
            i8 = i12 + 1;
            max2 = i11;
            max3 = j;
        }
        this.h.postDelayed(new Runnable() { // from class: com.keyflow.ShizukuTouchInjector.2
            @Override // java.lang.Runnable
            public void run() {
                synchronized (ShizukuTouchInjector.this) {
                    ShizukuTouchInjector.this.releaseInternal(i7);
                    ShizukuTouchInjector.this.restore(linkedHashMap, 60L);
                }
            }
        }, max + max3);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void restore(final LinkedHashMap<Integer, float[]> linkedHashMap, long j) {
        if (linkedHashMap.isEmpty()) {
            return;
        }
        this.h.postDelayed(new Runnable() { // from class: com.keyflow.ShizukuTouchInjector.3
            @Override // java.lang.Runnable
            public void run() {
                synchronized (ShizukuTouchInjector.this) {
                    for (Map.Entry entry : linkedHashMap.entrySet()) {
                        if (!ShizukuTouchInjector.this.contacts.containsKey(entry.getKey())) {
                            ShizukuTouchInjector.this.hold(((Integer) entry.getKey()).intValue(), (int) ((float[]) entry.getValue())[0], (int) ((float[]) entry.getValue())[1]);
                        }
                    }
                }
            }
        }, j);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void releaseAll() {
        Iterator it = new ArrayList(this.contacts.keySet()).iterator();
        while (it.hasNext()) {
            releaseInternal(((Integer) it.next()).intValue());
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void tap(int i, int i2, int i3) {
        int i4 = this.tapSeq;
        this.tapSeq = i4 + 1;
        final int i5 = TAP_ID_BASE - i4;
        if (hold(i5, i, i2)) {
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.ShizukuTouchInjector.4
                @Override // java.lang.Runnable
                public void run() {
                    synchronized (ShizukuTouchInjector.this) {
                        ShizukuTouchInjector.this.releaseInternal(i5);
                    }
                }
            }, Math.max(1, i3));
        }
    }

    @Override // com.keyflow.TouchInjector
    public synchronized boolean holdPath(int i, int i2, int i3, int i4, int i5, int i6) {
        if (!this.contacts.containsKey(Integer.valueOf(i)) && !hold(i, i2, i3)) {
            return false;
        }
        Contact contact = this.contacts.get(Integer.valueOf(i));
        if (contact == null) {
            return false;
        }
        contact.x = i4;
        contact.y = i5;
        return send(2);
    }

    @Override // com.keyflow.TouchInjector
    public synchronized int activeCount() {
        return this.contacts.size();
    }

    @Override // com.keyflow.TouchInjector
    public synchronized String chainInfo() {
        StringBuilder sb;
        sb = new StringBuilder();
        for (Contact contact : this.contacts.values()) {
            if (sb.length() > 0) {
                sb.append(" / ");
            }
            sb.append('[').append((int) contact.x).append(',').append((int) contact.y).append(']');
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    @Override // com.keyflow.TouchInjector
    public synchronized void shutdown() {
        this.h.removeCallbacksAndMessages(null);
        releaseAll();
        this.injectMethod = null;
        this.inputManager = null;
        this.ready = false;
    }

    @Override // com.keyflow.TouchInjector
    public int dispatched() {
        return this.dispatched;
    }

    @Override // com.keyflow.TouchInjector
    public synchronized String heldDump() {
        StringBuilder sb;
        sb = new StringBuilder();
        for (Map.Entry<Integer, Contact> entry : this.contacts.entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            Contact value = entry.getValue();
            sb.append(entry.getKey()).append('@').append((int) value.x).append(',').append((int) value.y);
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }

    @Override // com.keyflow.TouchInjector
    public synchronized List<Integer> heldIds() {
        return new ArrayList(this.contacts.keySet());
    }

    @Override // com.keyflow.TouchInjector
    public synchronized List<String> ids() {
        ArrayList arrayList;
        arrayList = new ArrayList();
        for (Map.Entry<Integer, Contact> entry : this.contacts.entrySet()) {
            Contact value = entry.getValue();
            arrayList.add(entry.getKey() + "@" + ((int) value.x) + "," + ((int) value.y));
        }
        return arrayList;
    }
}
