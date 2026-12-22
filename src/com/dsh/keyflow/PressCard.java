package com.dsh.keyflow;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * 卡片容器：点击整张卡缩一下，松手回弹；如果触摸落在卡片里的可点击选项上，
 * 只缩那个选项，整张卡不缩（避免方案栏、设置行等大卡片跟着一起缩）。
 * 开关在 设置 → 外观 → 卡片动画。
 */
public class PressCard extends LinearLayout {
    private boolean down;
    private float x0, y0;
    private final int slop;
    private View pressed;

    public PressCard(Context c) {
        super(c);
        // 原来 Ui.card 用的是 col(c)（VERTICAL），这里必须保持一致，否则整张卡会横排、排版全乱
        setOrientation(LinearLayout.VERTICAL);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        if (Cfg.cardAnim(getContext()) == 1) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    down = true;
                    x0 = ev.getX();
                    y0 = ev.getY();
                    pressed = findClickable(this, ev.getX(), ev.getY());
                    // 卡片本身可点击且点到了空白处：缩放卡片；点到子选项时只缩放选项。
                    if (pressed == null && (isClickable() || hasOnClickListeners())) pressed = this;
                    if (pressed != null) Ui.pressDown(pressed);
                    break;
                }
                case MotionEvent.ACTION_MOVE:
                    // 拖动或滚动不算点击，立刻回弹，别拖着缩小的卡片走
                    if (down && (Math.abs(ev.getX() - x0) > slop || Math.abs(ev.getY() - y0) > slop)) {
                        down = false;
                        release();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (down) {
                        down = false;
                        release();
                    }
                    break;
                default:
                    break;
            }
        }
        boolean handled = super.dispatchTouchEvent(ev);
        // 卡片本身没接住这次触摸（没有点击监听、手指也不在子控件上）时，
        // 父容器就再也不会把抬手事件送上来——卡片会一直缩着。
        // 这里自己兜住按下，保证后面一定能收到 UP/CANCEL。
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && !handled && pressed == null) {
            return true;
        }
        return handled;
    }

    private void release() {
        if (pressed != null) {
            Ui.pressUp(pressed);
            pressed = null;
        }
    }

    /** 找手指下面最深的可点击子控件；不包含 this 自己。 */
    private static View findClickable(ViewGroup parent, float x, float y) {
        for (int i = parent.getChildCount() - 1; i >= 0; i--) {
            View ch = parent.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) continue;
            if (x < ch.getLeft() || x >= ch.getRight() || y < ch.getTop() || y >= ch.getBottom()) {
                continue;
            }
            float cx = x - ch.getLeft();
            float cy = y - ch.getTop();
            if (ch instanceof ViewGroup) {
                View inner = findClickable((ViewGroup) ch, cx, cy);
                if (inner != null) return inner;
            }
            if (ch.isClickable() || ch.hasOnClickListeners()) return ch;
        }
        return null;
    }

    /** 窗口失焦、控件被移除时兜底复位，避免动画停在半路。 */
    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) resetPress();
    }

    @Override protected void onDetachedFromWindow() {
        resetPress();
        super.onDetachedFromWindow();
    }

    private void resetPress() {
        down = false;
        if (pressed != null) {
            pressed.animate().cancel();
            pressed.setScaleX(1f);
            pressed.setScaleY(1f);
            pressed = null;
        }
        animate().cancel();
        setScaleX(1f);
        setScaleY(1f);
    }
}
