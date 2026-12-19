package com.dsh.keyflow;

import java.util.List;

/** 触摸注入后端：无障碍 dispatchGesture 或 Shizuku InputManager。 */
public interface TouchInjector {
    void hardReset();
    void setPivot(int x, int y);
    void clearPivot();
    boolean hold(int id, int x, int y);
    boolean releaseAt(int id, int x, int y, int ms);
    void release(int id);
    void move(int id, int x, int y, int ms);
    void rebase(int id, int x, int y);
    void movePath(int id, int[] xs, int[] ys, int ms);
    void forceRelease(int id);
    void swipe(int x0, int y0, int x1, int y1, int ms);
    void releaseAll();
    void tap(int x, int y, int ms);
    boolean holdPath(int id, int x0, int y0, int x1, int y1, int ms);
    int activeCount();
    String chainInfo();
    void shutdown();
    int dispatched();
    String heldDump();
    List<Integer> heldIds();
    List<String> ids();
}
