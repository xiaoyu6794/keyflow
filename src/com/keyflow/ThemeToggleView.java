package com.keyflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/* loaded from: classes.dex */
public class ThemeToggleView extends View {
    private static final long BOUNCE_MS = 120;
    private static final long LONG_PRESS_MS = 280;
    private static final float LONG_SPIN_DEG_PER_SEC = 900.0f;
    private static final float ROTATE_DEG = 720.0f;
    private static final long ROTATE_MS = 1000;
    private static final float ROT_DECEL_FACTOR = 2.5f;
    private static final float ROT_EASE_POW = 5.0f;
    private static final long SCALE_MS = 160;
    private static final long SHRINK_MS = 75;
    private static final float SHRINK_SCALE = 0.76f;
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
    private boolean locked;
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
        this.locked = false;
        this.bgPaint = new Paint(1);
        this.iconPaint = new Paint(1);
        this.path = new Path();
        this.cutPath = new Path();
        this.targetScale = 1.0f;
        this.scale = 1.0f;
        this.rotation = 0.0f;
        this.interactive = true;
        this.longRunnable = new Runnable() { // from class: com.keyflow.ThemeToggleView.1
            @Override // java.lang.Runnable
            public void run() {
                ThemeToggleView.this.onLongThreshold();
            }
        };
        this.spinRunnable = new Runnable() { // from class: com.keyflow.ThemeToggleView.2
            @Override // java.lang.Runnable
            public void run() {
                if (!ThemeToggleView.this.longMode || !ThemeToggleView.this.pressed || ThemeToggleView.this.canceled || ThemeToggleView.this.confirming) {
                    return;
                }
                long uptimeMillis = SystemClock.uptimeMillis();
                float max = Math.max(0.0f, (uptimeMillis - ThemeToggleView.this.lastSpinTime) / 1000.0f);
                ThemeToggleView.this.lastSpinTime = uptimeMillis;
                ThemeToggleView.this.rotation = (ThemeToggleView.this.rotation + (max * ThemeToggleView.LONG_SPIN_DEG_PER_SEC)) % 360.0f;
                ThemeToggleView.this.invalidate();
                ThemeToggleView.this.postOnAnimation(this);
            }
        };
        this.darkMode = Ui.dark;
        this.showSun = this.darkMode;
        this.fillColor = this.darkMode ? -1978394074 : 1559296255;
        this.strokeColor = this.darkMode ? 788529151 : -251658241;
        this.iconColor = this.darkMode ? Ui.lighten(Ui.ACCENT, 0.35f) : Ui.ACCENT_DEEP;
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
                if (this.locked || MainActivity.themeBusy || this.confirming || this.releasedShort || !insideCircle(motionEvent.getX(), motionEvent.getY())) {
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
        this.locked = true;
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
        this.scaleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.3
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
        this.rotAnim.setInterpolator(new DecelerateInterpolator(ROT_DECEL_FACTOR));
        this.rotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.4
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.rotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.ThemeToggleView.5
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
        this.locked = false;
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
            this.restoreScaleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.6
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
            this.restoreRotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.7
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    ThemeToggleView.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    ThemeToggleView.this.invalidate();
                }
            });
            this.restoreRotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.ThemeToggleView.8
                @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                public void onAnimationEnd(Animator animator) {
                    ThemeToggleView.this.rotation = f4;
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
        this.shrinkAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.9
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.scale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.shrinkAnim.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.ThemeToggleView.10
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
                    ThemeToggleView.cancelAnim(ThemeToggleView.this.rotAnim);
                    if (ThemeToggleView.this.listener != null) {
                        if (z) {
                            long max = Math.max(0L, Math.min(ThemeToggleView.ROTATE_MS, SystemClock.uptimeMillis() - ThemeToggleView.this.pressStartTime));
                            float f = ThemeToggleView.this.pressStartRot + ThemeToggleView.ROTATE_DEG;
                            float f2 = ThemeToggleView.this.rotation;
                            ThemeToggleView.this.listener.onToggleConfirmed(ThemeToggleView.this, ThemeToggleView.norm360(f2), Math.max(0.0f, f - f2), Math.max(0L, ThemeToggleView.ROTATE_MS - max), max / 1000.0f);
                        } else {
                            ThemeToggleView.this.listener.onToggleConfirmed(ThemeToggleView.this, ThemeToggleView.norm360(ThemeToggleView.this.rotation), 0.0f, 0L, 1.0f);
                        }
                    }
                    ThemeToggleView.this.startBounceBack();
                }
            }
        });
        this.shrinkAnim.start();
    }

    public void startBounceBack() {
        cancelAnim(this.bounceAnim);
        this.bounceAnim = ValueAnimator.ofFloat(SHRINK_SCALE, 1.0f);
        this.bounceAnim.setDuration(BOUNCE_MS);
        this.bounceAnim.setInterpolator(new OvershootInterpolator(2.4f));
        this.bounceAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.11
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                ThemeToggleView.this.scale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ThemeToggleView.this.invalidate();
            }
        });
        this.bounceAnim.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.ThemeToggleView.12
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
                    ThemeToggleView.this.locked = false;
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
        this.locked = true;
        if (f2 > 0.5f && j > 0) {
            float f4 = this.rotation;
            final float f5 = f2 + f4;
            this.rotAnim = ValueAnimator.ofFloat(f4, f5);
            this.rotAnim.setDuration(j);
            this.rotAnim.setInterpolator(remainingCurve(f3));
            this.rotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.ThemeToggleView.13
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    ThemeToggleView.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    ThemeToggleView.this.invalidate();
                }
            });
            this.rotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.ThemeToggleView.14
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

    private static TimeInterpolator remainingCurve(float f) {
        final float max = Math.max(0.0f, Math.min(0.999f, f));
        final float decelCurve = decelCurve(max);
        final float f2 = 1.0f - decelCurve;
        return new TimeInterpolator() { // from class: com.keyflow.ThemeToggleView.15
            @Override // android.animation.TimeInterpolator
            public float getInterpolation(float f3) {
                return f2 <= 1.0E-4f ? f3 : (ThemeToggleView.decelCurve(max + (f3 * (1.0f - max))) - decelCurve) / f2;
            }
        };
    }

    public static float decelCurve(float f) {
        return (float) (1.0d - Math.pow(1.0d - f, 5.0d));
    }

    public static float norm360(float f) {
        float f2 = f % 360.0f;
        if (f2 < 0.0f) {
            return f2 + 360.0f;
        }
        return f2;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void cancelAnim(ValueAnimator valueAnimator) {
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
        int[] iArr;
        this.scale = 1.0f;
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
        Paint paint = this.bgPaint;
        float f3 = f - this.outerR;
        float f4 = f2 - this.outerR;
        float f5 = f + this.outerR;
        float f6 = f2 + this.outerR;
        if (this.darkMode) {
            iArr = new int[]{788529151, -1978394074, 234881023};
        } else {
            iArr = new int[]{-1660944385, 871430399, 2063597567};
        }
        paint.setShader(new LinearGradient(f3, f4, f5, f6, iArr, (float[]) null, Shader.TileMode.CLAMP));
        canvas.drawCircle(f, f2, this.outerR, this.bgPaint);
        if (this.outerR > 0.0f) {
            this.bgPaint.setShader(new RadialGradient(f - (this.outerR * 0.35f), f2 - (this.outerR * 0.4f), 1.25f * this.outerR, this.darkMode ? 620756991 : 1560281087, 16777215, Shader.TileMode.CLAMP));
            canvas.drawCircle(f, f2, this.outerR, this.bgPaint);
            this.bgPaint.setShader(null);
        }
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
