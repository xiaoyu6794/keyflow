package com.dsh.keyflow;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

/**
 * 卡片容器：按下整张缩一下，松手回弹。
 * 缩放挂在 dispatchTouchEvent 上，所以合并卡片（无障碍/悬浮窗/通知三行）点任一整张卡缩；
 * 独立卡片（应用列表里的每个应用）各缩各的。开关在 设置 → 外观 → 卡片动画。
 */
public class PressCard extends LinearLayout {
    private boolean down;
    private float x0, y0;
    private final int slop;

    public PressCard(Context c) {
        super(c);
        // 原来 Ui.card 用的是 col(c)（VERTICAL），这里必须保持一致，否则整张卡会横排、排版全乱
        setOrientation(LinearLayout.VERTICAL);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        if (Cfg.cardAnim(getContext()) == 1) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down = true;
                    x0 = ev.getX();
                    y0 = ev.getY();
                    Ui.pressDown(this);
                    // 长按会吞掉 UP（弹窗、跳页、系统长按选中），到时没收手就自己弹回来
                    removeCallbacks(unpress);
                    postDelayed(unpress, 600);
                    break;
                case MotionEvent.ACTION_MOVE:
                    // 拖动或滚动不算点击，立刻回弹，别拖着缩小的卡片走
                    if (down && (Math.abs(ev.getX() - x0) > slop || Math.abs(ev.getY() - y0) > slop)) {
                        down = false;
                        removeCallbacks(unpress);
                        Ui.pressUp(this);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(unpress);
                    if (down) {
                        down = false;
                        Ui.pressUp(this);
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
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && !handled) return true;
        return handled;
    }

    /**
     * 长按会弹对话框 / 跳页面，这时候收不到 ACTION_UP，卡片就会一直缩着。
     * 窗口失焦、控件被移除时兜底复位。
     */
    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) resetPress();
    }

    @Override protected void onDetachedFromWindow() {
        resetPress();
        super.onDetachedFromWindow();
    }

    private final Runnable unpress = new Runnable() {
        @Override public void run() {
            if (!down) return;
            down = false;
            Ui.pressUp(PressCard.this);
        }
    };

    private void resetPress() {
        removeCallbacks(unpress);
        down = false;
        animate().cancel();
        setScaleX(1f);
        setScaleY(1f);
    }
}
