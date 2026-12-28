package com.keyflow;

import java.util.List;

/* loaded from: classes.dex */
public interface TouchInjector {
    int activeCount();

    String chainInfo();

    void clearPivot();

    int dispatched();

    void forceRelease(int i);

    void hardReset();

    String heldDump();

    List<Integer> heldIds();

    boolean hold(int i, int i2, int i3);

    boolean holdPath(int i, int i2, int i3, int i4, int i5, int i6);

    List<String> ids();

    void move(int i, int i2, int i3, int i4);

    void movePath(int i, int[] iArr, int[] iArr2, int i2);

    void rebase(int i, int i2, int i3);

    void release(int i);

    void releaseAll();

    boolean releaseAt(int i, int i2, int i3, int i4);

    void setPivot(int i, int i2);

    void shutdown();

    void swipe(int i, int i2, int i3, int i4, int i5);

    void tap(int i, int i2, int i3);
}
