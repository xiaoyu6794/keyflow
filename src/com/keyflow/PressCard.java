package com.keyflow;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/* loaded from: classes.dex */
public class PressCard extends LinearLayout {
    private boolean down;
    private View pressed;
    private final int slop;
    private float x0;
    private float y0;

    public PressCard(Context context) {
        super(context);
        setOrientation(1);
        this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override // android.view.ViewGroup, android.view.View
    public boolean dispatchTouchEvent(MotionEvent motionEvent) {
        if (Cfg.cardAnim(getContext()) == 1) {
            switch (motionEvent.getActionMasked()) {
                case 0:
                    this.down = true;
                    this.x0 = motionEvent.getX();
                    this.y0 = motionEvent.getY();
                    this.pressed = findClickable(this, motionEvent.getX(), motionEvent.getY());
                    if (this.pressed == null && (isClickable() || hasOnClickListeners())) {
                        this.pressed = this;
                    }
                    if (this.pressed != null) {
                        Ui.pressDown(this.pressed);
                        break;
                    }
                    break;
                case 1:
                case 3:
                    if (this.down) {
                        this.down = false;
                        release();
                        break;
                    }
                    break;
                case 2:
                    if (this.down && (Math.abs(motionEvent.getX() - this.x0) > this.slop || Math.abs(motionEvent.getY() - this.y0) > this.slop)) {
                        this.down = false;
                        release();
                        break;
                    }
                    break;
            }
        }
        boolean dispatchTouchEvent = super.dispatchTouchEvent(motionEvent);
        if (motionEvent.getActionMasked() == 0 && !dispatchTouchEvent && this.pressed == null) {
            return true;
        }
        return dispatchTouchEvent;
    }

    private void release() {
        if (this.pressed != null) {
            Ui.pressUp(this.pressed);
            this.pressed = null;
        }
    }

    private static View findClickable(ViewGroup viewGroup, float f, float f2) {
        View findClickable;
        for (int childCount = viewGroup.getChildCount() - 1; childCount >= 0; childCount--) {
            View childAt = viewGroup.getChildAt(childCount);
            if (childAt.getVisibility() == 0 && f >= childAt.getLeft() && f < childAt.getRight() && f2 >= childAt.getTop() && f2 < childAt.getBottom()) {
                float left = f - childAt.getLeft();
                float top = f2 - childAt.getTop();
                if ((childAt instanceof ViewGroup) && (findClickable = findClickable((ViewGroup) childAt, left, top)) != null) {
                    return findClickable;
                }
                if (childAt.isClickable() || childAt.hasOnClickListeners()) {
                    return childAt;
                }
            }
        }
        return null;
    }

    @Override // android.view.View
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (!z) {
            resetPress();
        }
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        resetPress();
        super.onDetachedFromWindow();
    }

    private void resetPress() {
        this.down = false;
        if (this.pressed != null) {
            this.pressed.animate().cancel();
            this.pressed.setScaleX(1.0f);
            this.pressed.setScaleY(1.0f);
            this.pressed = null;
        }
        animate().cancel();
        setScaleX(1.0f);
        setScaleY(1.0f);
    }
}
