package com.keyflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

public class ThemeToggleView extends View {
    private static final long BOUNCE_MS = 120;
    private static final long LONG_PRESS_MS = 280;
    // 长按自旋速度：太阳 8 芒有 45° 对称，超过 22.5°/帧就会被看成倒转（60fps 下 720°/s=12°/帧 刚好正转）；
    // 月亮是单个弯月、无对称，3600°/s（60°/帧）仍是明确的正转。
    private static final float SUN_SPIN_DEG_PER_SEC = 720.0f;
    private static final float MOON_SPIN_DEG_PER_SEC = 3600.0f;
    private static final float ROTATE_DEG = 1080.0f;
    private static final long ROTATE_MS = 650;
    private static final long SCALE_MS = 160;
    private static final long SHRINK_MS = 75;
    private static final float SHRINK_SCALE = 0.76f;
    private static final float ROT_OVERSHOOT = 0.060f; // 末尾转过头约 6%（1080° 里约 65°）再平滑收回
    private final Paint bgPaint;
    private ValueAnimator bounceAnim;
    private boolean canceled;
    private boolean confirming;
    private final Path cutPath;
    private final boolean darkMode;
    private final int fillColor;
    private final int iconColor;
    private final Paint iconPaint;
    private float iconR;
    private float innerR;
    private boolean interactive;
    private long lastSpinTime;
    private OnToggleListener listener;
    private boolean longFired;
    private boolean longMode;
    private final Runnable longRunnable;
    private float outerR;
    private final Path path;
    private float pressStartRot;
    private long pressStartTime;
    private boolean pressed;
    private boolean releasedShort;
    private ValueAnimator restoreRotAnim;
    private ValueAnimator restoreScaleAnim;
    private ValueAnimator rotAnim;
    private float rotation;
    private float scale;
    private ValueAnimator scaleAnim;
    private final boolean showSun;
    private final float spinDegPerSec;
    private ValueAnimator shrinkAnim;
    private final Runnable spinRunnable;
    private final int strokeColor;
    private float strokeW;
    private float targetScale;

    public interface OnToggleListener {
        void onToggleConfirmed(ThemeToggleView themeToggleView, float f, float f2, long j, float f3);
    }

    public ThemeToggleView(Context context) {
        super(context);
        this.bgPaint = new Paint(1);
        this.iconPaint = new Paint(1);
        this.path = new Path();
        this.cutPath = new Path();
        this.targetScale = 1.0f;
        this.scale = 1.0f;
        this.rotation = 0.0f;
        this.interactive = true;
        this.longRunnable = new Runnable() { // from class: com.dsh.keyflow.ThemeToggleView.1
            @Override // java.lang.Runnable
            public void run() {
                ThemeToggleView.this.onLongThreshold();
            }
        };
        this.spinRunnable = new Runnable() { // from class: com.dsh.keyflow.ThemeToggleView.2
            @Override // java.lang.Runnable
            public void run() {
                if (!ThemeToggleView.this.longMode || !ThemeToggleView.this.pressed || ThemeToggleView.this.canceled || ThemeToggleView.this.confirming) {
                    return;
                }
                long uptimeMillis = SystemClock.uptimeMillis();
                float max = Math.max(0.0f, (uptimeMillis - ThemeToggleView.this.lastSpinTime) / 1000.0f);
                ThemeToggleView.this.lastSpinTime = uptimeMillis;
                ThemeToggleView.this.rotation = (ThemeToggleView.this.rotation + (max * ThemeToggleView.this.spinDegPerSec)) % 360.0f;
                ThemeToggleView.this.invalidate();
                ThemeToggleView.this.postOnAnimation(this);
            }
        };
        this.darkMode = Ui.dark;
        this.showSun = this.darkMode;
        this.spinDegPerSec = this.showSun ? SUN_SPIN_DEG_PER_SEC : MOON_SPIN_DEG_PER_SEC;
        this.fillColor = this.darkMode ? -14474455 : -1;
        this.strokeColor = this.darkMode ? 872415231 : 335544320;
        this.iconColor = this.darkMode ? -11654 : -10592654;
        setClickable(true);
        setFocusable(true);
        setLongClickable(false);
        setLayerType(2, null);
        setContentDescription("切换亮暗模式");
    }

    public void setOnToggleListener(OnToggleListener onToggleListener) {
        this.listener = onToggleListener;
    }

    public void setInteractive(boolean z) {
        this.interactive = z;
    }

    public boolean isInteractive() {
        return this.interactive;
    }

    public float getTargetScale() {
        return this.targetScale;
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        measureDims(i, i2);
    }

    private void measureDims() {
        measureDims(getWidth(), getHeight());
    }

    private void measureDims(int i, int i2) {
        float min = Math.min(i, i2);
        if (min <= 0.0f) {
            return;
        }
        this.strokeW = dp(1.0f);
        this.outerR = (min / 2.0f) - (this.strokeW / 2.0f);
        this.innerR = Math.max(1.0f, this.outerR - dp(3.0f));
        this.iconR = min * 0.3f;
        this.targetScale = this.innerR / this.iconR;
    }

    private boolean insideCircle(float f, float f2) {
        float min = Math.min(getWidth(), getHeight()) / 2.0f;
        float width = f - (getWidth() / 2.0f);
        float height = f2 - (getHeight() / 2.0f);
        return (width * width) + (height * height) <= min * min;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (!this.interactive) {
            return false;
        }
        switch (motionEvent.getActionMasked()) {
            case 0:
                if (this.confirming || this.releasedShort || !insideCircle(motionEvent.getX(), motionEvent.getY())) {
                    return false;
                }
                startPress();
                return true;
            case 1:
                if (this.confirming || !this.pressed) {
                    return true;
                }
                boolean insideCircle = insideCircle(motionEvent.getX(), motionEvent.getY());
                this.pressed = false;
                removeCallbacks(this.longRunnable);
                if (this.canceled || !insideCircle) {
                    cancelPress();
                    return true;
                }
                if (this.longFired) {
                    stopSpin();
                    cancelAnim(this.rotAnim);
                    beginConfirm(false);
                } else {
                    this.releasedShort = true;
                    beginConfirm(true);
                }
                return true;
            case 2:
                if (this.pressed && !this.confirming && !insideCircle(motionEvent.getX(), motionEvent.getY())) {
                    cancelPress();
                }
                return this.pressed || this.confirming;
            case 3:
                if (this.pressed && !this.confirming) {
                    cancelPress();
                }
                return true;
            default:
                return super.onTouchEvent(motionEvent);
        }
    }

    private void startPress() {
        removeCallbacks(this.longRunnable);
        removeCallbacks(this.spinRunnable);
        cancelAnim(this.restoreScaleAnim);
        cancelAnim(this.restoreRotAnim);
        cancelAnim(this.shrinkAnim);
        cancelAnim(this.bounceAnim);
        cancelAnim(this.scaleAnim);
        cancelAnim(this.rotAnim);
        this.pressed = true;
        this.longMode = false;
        this.longFired = false;
        this.releasedShort = false;
        this.canceled = false;
        this.confirming = false;
        if (this.outerR <= 0.0f) {
            measureDims();
        }
        this.rotation = norm360(this.rotation);
        this.scaleAnim = ValueAnimator.ofFloat(this.scale, this.targetScale);
        this.scaleAnim.setDuration(SCALE_MS);
        this.scaleAnim.setInterpolator(new OvershootInterpolator(1.5f));
        this.scaleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.scale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.scaleAnim.start();
        this.pressStartRot = this.rotation;
        this.pressStartTime = SystemClock.uptimeMillis();
        this.rotAnim = ValueAnimator.ofFloat(this.pressStartRot, this.pressStartRot + ROTATE_DEG);
        this.rotAnim.setDuration(ROTATE_MS);
        this.rotAnim.setInterpolator(rotCurve(ROT_OVERSHOOT));
        this.rotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.4
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.rotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.ThemeToggleView.5
            private boolean wasCanceled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.wasCanceled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (animator == ThemeToggleView.this.rotAnim && !this.wasCanceled) {
                    ThemeToggleView.this.rotation = ThemeToggleView.norm360(ThemeToggleView.this.pressStartRot + ThemeToggleView.ROTATE_DEG);
                    ThemeToggleView.this.invalidate();
                }
            }
        });
        this.rotAnim.start();
        postDelayed(this.longRunnable, LONG_PRESS_MS);
        try {
            performHapticFeedback(1);
        } catch (Throwable th) {
        }
        invalidate();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void onLongThreshold() {
        if (!this.pressed || this.canceled || this.confirming || this.releasedShort) {
            return;
        }
        this.longFired = true;
        this.longMode = true;
        cancelAnim(this.rotAnim);
        this.lastSpinTime = SystemClock.uptimeMillis();
        removeCallbacks(this.spinRunnable);
        postOnAnimation(this.spinRunnable);
    }

    private void stopSpin() {
        this.longMode = false;
        removeCallbacks(this.spinRunnable);
    }

    private void cancelPress() {
        if (this.confirming) {
            return;
        }
        removeCallbacks(this.longRunnable);
        removeCallbacks(this.spinRunnable);
        this.pressed = false;
        this.longMode = false;
        this.longFired = false;
        this.releasedShort = false;
        this.canceled = true;
        cancelAnim(this.rotAnim);
        cancelAnim(this.scaleAnim);
        float f = this.scale;
        if (Math.abs(f - 1.0f) > 0.001f) {
            cancelAnim(this.restoreScaleAnim);
            this.restoreScaleAnim = ValueAnimator.ofFloat(f, 1.0f);
            this.restoreScaleAnim.setDuration(180L);
            this.restoreScaleAnim.setInterpolator(new DecelerateInterpolator(1.8f));
            this.restoreScaleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.6
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    ThemeToggleView.this.scale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    ThemeToggleView.this.invalidate();
                }
            });
            this.restoreScaleAnim.start();
        } else {
            this.scale = 1.0f;
        }
        float f2 = this.rotation;
        float f3 = f2 % 360.0f;
        if (f3 > 180.0f) {
            f3 -= 360.0f;
        } else if (f3 < -180.0f) {
            f3 += 360.0f;
        }
        final float f4 = f2 - f3;
        if (Math.abs(f3) > 0.01f) {
            cancelAnim(this.restoreRotAnim);
            this.restoreRotAnim = ValueAnimator.ofFloat(f2, f4);
            this.restoreRotAnim.setDuration(220L);
            this.restoreRotAnim.setInterpolator(new DecelerateInterpolator(1.8f));
            this.restoreRotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.7
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    ThemeToggleView.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    ThemeToggleView.this.invalidate();
                }
            });
            this.restoreRotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.ThemeToggleView.8
                @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                public void onAnimationEnd(Animator animator) {
                    if (animator != ThemeToggleView.this.restoreRotAnim) {
                        return;
                    }
                    ThemeToggleView.this.rotation = f4 % 360.0f;
                    ThemeToggleView.this.invalidate();
                }
            });
            this.restoreRotAnim.start();
        } else {
            this.rotation = f4 % 360.0f;
        }
        invalidate();
    }

    private void beginConfirm(final boolean z) {
        if (this.confirming || this.canceled) {
            return;
        }
        this.confirming = true;
        removeCallbacks(this.longRunnable);
        removeCallbacks(this.spinRunnable);
        cancelAnim(this.scaleAnim);
        if (!z) {
            cancelAnim(this.rotAnim);
        }
        cancelAnim(this.restoreScaleAnim);
        cancelAnim(this.restoreRotAnim);
        this.shrinkAnim = ValueAnimator.ofFloat(this.scale, SHRINK_SCALE);
        this.shrinkAnim.setDuration(SHRINK_MS);
        this.shrinkAnim.setInterpolator(new AccelerateInterpolator(3.0f));
        this.shrinkAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.9
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.scale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.shrinkAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.ThemeToggleView.10
            private boolean wasCanceled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.wasCanceled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (animator == ThemeToggleView.this.shrinkAnim && !this.wasCanceled) {
                    ThemeToggleView.this.scale = ThemeToggleView.SHRINK_SCALE;
                    ThemeToggleView.this.invalidate();
                    if (ThemeToggleView.this.listener != null) {
                        if (z) {
                            long max = Math.max(0L, Math.min(ThemeToggleView.ROTATE_MS, SystemClock.uptimeMillis() - ThemeToggleView.this.pressStartTime));
                            float f = ThemeToggleView.this.pressStartRot + ThemeToggleView.ROTATE_DEG;
                            float f2 = ThemeToggleView.this.rotation;
                            ThemeToggleView.this.listener.onToggleConfirmed(ThemeToggleView.this, ThemeToggleView.norm360(f2), Math.max(0.0f, f - f2), Math.max(0L, ThemeToggleView.ROTATE_MS - max), max / 650.0f);
                        } else {
                            ThemeToggleView.this.listener.onToggleConfirmed(ThemeToggleView.this, 0.0f, 0.0f, 0L, 1.0f);
                        }
                    }
                    ThemeToggleView.this.startBounceBack();
                }
            }
        });
        this.shrinkAnim.start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startBounceBack() {
        cancelAnim(this.bounceAnim);
        this.bounceAnim = ValueAnimator.ofFloat(SHRINK_SCALE, 1.0f);
        this.bounceAnim.setDuration(BOUNCE_MS);
        this.bounceAnim.setInterpolator(new OvershootInterpolator(2.4f));
        this.bounceAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.11
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.scale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.bounceAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.ThemeToggleView.12
            private boolean wasCanceled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.wasCanceled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (animator == ThemeToggleView.this.bounceAnim && !this.wasCanceled) {
                    ThemeToggleView.this.scale = 1.0f;
                    ThemeToggleView.this.confirming = false;
                    ThemeToggleView.this.releasedShort = false;
                    ThemeToggleView.this.invalidate();
                }
            }
        });
        this.bounceAnim.start();
    }

    public void playEnterFromConfirm(float f, float f2, long j, float f3) {
        if (this.outerR <= 0.0f) {
            measureDims();
        }
        cancelAnim(this.shrinkAnim);
        cancelAnim(this.bounceAnim);
        cancelAnim(this.scaleAnim);
        cancelAnim(this.rotAnim);
        this.scale = SHRINK_SCALE;
        this.rotation = norm360(f);
        this.confirming = true;
        if (f2 > 0.5f && j > 0) {
            float f4 = this.rotation;
            final float f5 = f2 + f4;
            this.rotAnim = ValueAnimator.ofFloat(f4, f5);
            this.rotAnim.setDuration(j);
            // 用带过冲的曲线一次转完：0~80% 冲到 1+2.2%，最后 20% 平滑收回，终点精确
            this.rotAnim.setInterpolator(rotCurve(ROT_OVERSHOOT));
            this.rotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.ThemeToggleView.13
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    ThemeToggleView.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    ThemeToggleView.this.invalidate();
                }
            });
            this.rotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.ThemeToggleView.14
                @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                public void onAnimationEnd(Animator animator) {
                    if (animator != ThemeToggleView.this.rotAnim) {
                        return;
                    }
                    ThemeToggleView.this.rotation = ThemeToggleView.norm360(f5);
                    ThemeToggleView.this.invalidate();
                }
            });
            this.rotAnim.start();
        }
        invalidate();
        startBounceBack();
    }

    /** 快出慢入 + 末尾轻微转过头再回正的曲线：t=0.8 时到 1+over，t=1 精确回到 1。 */
    private static TimeInterpolator rotCurve(final float over) {
        return new TimeInterpolator() {
            @Override public float getInterpolation(float t) {
                final float split = 0.70f;
                if (t < split) {
                    float u = t / split;
                    float e = 1.0f - (float) Math.pow(1.0f - u, 2.6);
                    return e * (1.0f + over);
                }
                float u = (t - split) / (1.0f - split);
                float back = (float) ((1.0 + Math.cos(Math.PI * u)) * 0.5);
                return 1.0f + (over * back);
            }
        };
    }

    private static TimeInterpolator remainingCurve(float f) {
        final float max = Math.max(0.0f, Math.min(0.999f, f));
        final float decel5 = decel5(max);
        final float f2 = 1.0f - decel5;
        return new TimeInterpolator() { // from class: com.dsh.keyflow.ThemeToggleView.15
            @Override // android.animation.TimeInterpolator
            public float getInterpolation(float f3) {
                return f2 <= 1.0E-4f ? f3 : (ThemeToggleView.decel5(max + (f3 * (1.0f - max))) - decel5) / f2;
            }
        };
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float decel5(float f) {
        float f2 = 1.0f - f;
        return 1.0f - ((((f2 * f2) * f2) * f2) * f2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float norm360(float f) {
        float f2 = f % 360.0f;
        if (f2 < 0.0f) {
            return f2 + 360.0f;
        }
        return f2;
    }

    private static void cancelAnim(ValueAnimator valueAnimator) {
        if (valueAnimator != null) {
            try {
                valueAnimator.cancel();
            } catch (Throwable th) {
            }
        }
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        removeCallbacks(this.longRunnable);
        removeCallbacks(this.spinRunnable);
        cancelAnim(this.scaleAnim);
        cancelAnim(this.rotAnim);
        cancelAnim(this.shrinkAnim);
        cancelAnim(this.bounceAnim);
        cancelAnim(this.restoreScaleAnim);
        cancelAnim(this.restoreRotAnim);
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (this.outerR <= 0.0f) {
            measureDims();
        }
        float f = width / 2.0f;
        float f2 = height / 2.0f;
        this.bgPaint.setStyle(Paint.Style.FILL);
        this.bgPaint.setColor(this.fillColor);
        canvas.drawCircle(f, f2, this.outerR, this.bgPaint);
        this.bgPaint.setStyle(Paint.Style.STROKE);
        this.bgPaint.setColor(this.strokeColor);
        this.bgPaint.setStrokeWidth(this.strokeW);
        canvas.drawCircle(f, f2, this.outerR, this.bgPaint);
        canvas.save();
        canvas.rotate(this.rotation, f, f2);
        canvas.scale(this.scale, this.scale, f, f2);
        if (this.showSun) {
            drawSun(canvas, f, f2);
        } else {
            drawMoon(canvas, f, f2);
        }
        canvas.restore();
    }

    private float strokeForIcon(float f) {
        return Math.max(dp(1.1f), f * 1.9f);
    }

    private void drawSun(Canvas canvas, float f, float f2) {
        float f3 = this.iconR / 10.75f;
        this.iconPaint.setStyle(Paint.Style.STROKE);
        this.iconPaint.setColor(this.iconColor);
        this.iconPaint.setStrokeWidth(strokeForIcon(f3));
        this.iconPaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawCircle(f, f2, 4.4f * f3, this.iconPaint);
        for (int i = 0; i < 8; i++) {
            double d = (i * 3.141592653589793d) / 4.0d;
            canvas.drawLine(f + (((float) Math.cos(d)) * 7.2f * f3), f2 + (((float) Math.sin(d)) * 7.2f * f3), f + (((float) Math.cos(d)) * 9.8f * f3), f2 + (((float) Math.sin(d)) * 9.8f * f3), this.iconPaint);
        }
    }

    private void drawMoon(Canvas canvas, float f, float f2) {
        float f3 = this.iconR / 8.4f;
        this.iconPaint.setStyle(Paint.Style.FILL);
        this.iconPaint.setColor(this.iconColor);
        this.path.reset();
        this.path.addCircle(f, f2, 8.4f * f3, Path.Direction.CW);
        this.cutPath.reset();
        this.cutPath.addCircle(f + (4.8f * f3), f2 - (3.2f * f3), f3 * 7.4f, Path.Direction.CW);
        this.path.op(this.cutPath, Path.Op.DIFFERENCE);
        canvas.drawPath(this.path, this.iconPaint);
    }
}
