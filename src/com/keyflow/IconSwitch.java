package com.keyflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

public class IconSwitch extends View {
    private static final long BOUNCE_MS = 120;
    private static final float ICON_BASE_R = 5.6f;
    private static final float ICON_TARGET_SCALE = 1.6071429f;
    private static final long LONG_PRESS_MS = 280;
    private static final float SUN_SPIN_DEG_PER_SEC = 720.0f;
    private static final float MOON_SPIN_DEG_PER_SEC = 3600.0f;
    private static final float ROT_OVERSHOOT = 0.060f;
    private static final int ON_COLOR = -13318311;
    private static final float ROTATE_DEG = 1080.0f;
    private static final long ROTATE_MS = 650;
    private static final long SCALE_MS = 160;
    private static final long SHRINK_MS = 75;
    private static final float SHRINK_SCALE = 0.76f;
    private ValueAnimator bounceAnim;
    private boolean canceled;
    private boolean checked;
    private boolean confirming;
    private final Path cutPath;
    private final Paint iconPaint;
    private float iconScale;
    private final boolean initialDarkTheme;
    private boolean interactive;
    private long lastSpinTime;
    private OnToggleListener listener;
    private boolean longFired;
    private boolean longMode;
    private final Runnable longRunnable;
    private final Paint paint;
    private final Path path;
    private float pressStartRot;
    private long pressStartTime;
    private boolean pressed;
    private final RectF rect;
    private boolean releasedShort;
    private ValueAnimator restoreRotAnim;
    private ValueAnimator restoreScaleAnim;
    private ValueAnimator rotAnim;
    private float rotation;
    private float spinDegPerSec = SUN_SPIN_DEG_PER_SEC;
    private ValueAnimator scaleAnim;
    private ValueAnimator shrinkAnim;
    private final Runnable spinRunnable;
    private float thumbAnim;
    private ValueAnimator thumbMoveAnim;

    public interface OnToggleListener {
        void onToggleConfirmed(IconSwitch iconSwitch, float f, float f2, long j, float f3);
    }

    public IconSwitch(Context context) {
        super(context);
        this.paint = new Paint(1);
        this.iconPaint = new Paint(1);
        this.rect = new RectF();
        this.path = new Path();
        this.cutPath = new Path();
        this.iconScale = 1.0f;
        this.rotation = 0.0f;
        this.interactive = true;
        this.longRunnable = new Runnable() { // from class: com.dsh.keyflow.IconSwitch.1
            @Override // java.lang.Runnable
            public void run() {
                IconSwitch.this.onLongThreshold();
            }
        };
        this.spinRunnable = new Runnable() { // from class: com.dsh.keyflow.IconSwitch.2
            @Override // java.lang.Runnable
            public void run() {
                if (!IconSwitch.this.longMode || !IconSwitch.this.pressed || IconSwitch.this.canceled || IconSwitch.this.confirming) {
                    return;
                }
                long uptimeMillis = SystemClock.uptimeMillis();
                float max = Math.max(0.0f, (uptimeMillis - IconSwitch.this.lastSpinTime) / 1000.0f);
                IconSwitch.this.lastSpinTime = uptimeMillis;
                IconSwitch.this.rotation = (IconSwitch.this.rotation + (max * IconSwitch.this.spinDegPerSec)) % 360.0f;
                IconSwitch.this.invalidate();
                IconSwitch.this.postOnAnimation(this);
            }
        };
        this.initialDarkTheme = Ui.dark;
        this.checked = Cfg.dark(context);
        this.thumbAnim = this.checked ? 1.0f : 0.0f;
        setClickable(true);
        setFocusable(true);
        setLongClickable(false);
        setLayerType(2, null);
        setContentDescription("暗色模式");
    }

    public boolean isChecked() {
        return this.checked;
    }

    public void setChecked(boolean z) {
        if (this.checked == z) {
            return;
        }
        this.checked = z;
        this.thumbAnim = z ? 1.0f : 0.0f;
        invalidate();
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

    private boolean inside(float f, float f2) {
        return f >= 0.0f && f2 >= 0.0f && f <= ((float) getWidth()) && f2 <= ((float) getHeight());
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension((int) dp(52.0f), (int) dp(28.0f));
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (!this.interactive) {
            return false;
        }
        switch (motionEvent.getActionMasked()) {
            case 0:
                if (this.confirming || this.releasedShort || !inside(motionEvent.getX(), motionEvent.getY())) {
                    return false;
                }
                startPress();
                return true;
            case 1:
                if (this.confirming || !this.pressed) {
                    return true;
                }
                boolean inside = inside(motionEvent.getX(), motionEvent.getY());
                this.pressed = false;
                removeCallbacks(this.longRunnable);
                if (this.canceled || !inside) {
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
                if (this.pressed && !this.confirming && !inside(motionEvent.getX(), motionEvent.getY())) {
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
        this.rotation = norm360(this.rotation);
        this.scaleAnim = ValueAnimator.ofFloat(this.iconScale, ICON_TARGET_SCALE);
        this.scaleAnim.setDuration(SCALE_MS);
        this.scaleAnim.setInterpolator(new OvershootInterpolator(1.5f));
        this.scaleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                IconSwitch.this.iconScale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                IconSwitch.this.invalidate();
            }
        });
        this.scaleAnim.start();
        this.pressStartRot = this.rotation;
        // 长按自旋：太阳（8 芒对称）720°/s 才看得出正转，月亮无对称可以更快
        this.spinDegPerSec = this.checked ? MOON_SPIN_DEG_PER_SEC : SUN_SPIN_DEG_PER_SEC;
        this.pressStartTime = SystemClock.uptimeMillis();
        this.rotAnim = ValueAnimator.ofFloat(this.pressStartRot, this.pressStartRot + ROTATE_DEG);
        this.rotAnim.setDuration(ROTATE_MS);
        this.rotAnim.setInterpolator(rotCurve(ROT_OVERSHOOT));
        this.rotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.4
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                IconSwitch.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                IconSwitch.this.invalidate();
            }
        });
        this.rotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.IconSwitch.5
            private boolean wasCanceled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.wasCanceled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (animator == IconSwitch.this.rotAnim && !this.wasCanceled) {
                    IconSwitch.this.rotation = IconSwitch.norm360(IconSwitch.this.pressStartRot + IconSwitch.ROTATE_DEG);
                    IconSwitch.this.invalidate();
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
        float f = this.iconScale;
        if (Math.abs(f - 1.0f) > 0.001f) {
            cancelAnim(this.restoreScaleAnim);
            this.restoreScaleAnim = ValueAnimator.ofFloat(f, 1.0f);
            this.restoreScaleAnim.setDuration(180L);
            this.restoreScaleAnim.setInterpolator(new DecelerateInterpolator(1.8f));
            this.restoreScaleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.6
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    IconSwitch.this.iconScale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    IconSwitch.this.invalidate();
                }
            });
            this.restoreScaleAnim.start();
        } else {
            this.iconScale = 1.0f;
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
            this.restoreRotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.7
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    IconSwitch.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    IconSwitch.this.invalidate();
                }
            });
            this.restoreRotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.IconSwitch.8
                @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                public void onAnimationEnd(Animator animator) {
                    if (animator != IconSwitch.this.restoreRotAnim) {
                        return;
                    }
                    IconSwitch.this.rotation = IconSwitch.norm360(f4);
                    IconSwitch.this.invalidate();
                }
            });
            this.restoreRotAnim.start();
        } else {
            this.rotation = norm360(f4);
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
        this.shrinkAnim = ValueAnimator.ofFloat(this.iconScale, SHRINK_SCALE);
        this.shrinkAnim.setDuration(SHRINK_MS);
        this.shrinkAnim.setInterpolator(new AccelerateInterpolator(3.0f));
        this.shrinkAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.9
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                IconSwitch.this.iconScale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                IconSwitch.this.invalidate();
            }
        });
        this.shrinkAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.IconSwitch.10
            private boolean wasCanceled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.wasCanceled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (animator == IconSwitch.this.shrinkAnim && !this.wasCanceled) {
                    IconSwitch.this.iconScale = IconSwitch.SHRINK_SCALE;
                    IconSwitch.this.checked = !IconSwitch.this.checked;
                    IconSwitch.this.animateThumbTo(IconSwitch.this.checked ? 1.0f : 0.0f);
                    IconSwitch.this.invalidate();
                    if (IconSwitch.this.listener != null) {
                        if (z) {
                            long max = Math.max(0L, Math.min(IconSwitch.ROTATE_MS, SystemClock.uptimeMillis() - IconSwitch.this.pressStartTime));
                            float f = IconSwitch.this.pressStartRot + IconSwitch.ROTATE_DEG;
                            float f2 = IconSwitch.this.rotation;
                            IconSwitch.this.listener.onToggleConfirmed(IconSwitch.this, IconSwitch.norm360(f2), Math.max(0.0f, f - f2), Math.max(0L, IconSwitch.ROTATE_MS - max), max / 650.0f);
                        } else {
                            IconSwitch.this.listener.onToggleConfirmed(IconSwitch.this, 0.0f, 0.0f, 0L, 1.0f);
                        }
                    }
                    IconSwitch.this.startBounceBack();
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
        this.bounceAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.11
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                IconSwitch.this.iconScale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                IconSwitch.this.invalidate();
            }
        });
        this.bounceAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.IconSwitch.12
            private boolean wasCanceled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.wasCanceled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (animator == IconSwitch.this.bounceAnim && !this.wasCanceled) {
                    IconSwitch.this.iconScale = 1.0f;
                    IconSwitch.this.confirming = false;
                    IconSwitch.this.releasedShort = false;
                    IconSwitch.this.invalidate();
                }
            }
        });
        this.bounceAnim.start();
    }

    public void playEnterFromConfirm(float f, float f2, long j, float f3) {
        cancelAnim(this.shrinkAnim);
        cancelAnim(this.bounceAnim);
        cancelAnim(this.scaleAnim);
        cancelAnim(this.rotAnim);
        this.iconScale = SHRINK_SCALE;
        this.rotation = norm360(f);
        this.confirming = true;
        if (f2 > 0.5f && j > 0) {
            float f4 = this.rotation;
            final float f5 = f2 + f4;
            this.rotAnim = ValueAnimator.ofFloat(f4, f5);
            this.rotAnim.setDuration(j);
            this.rotAnim.setInterpolator(remainingCurve(f3));
            this.rotAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.13
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    IconSwitch.this.rotation = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    IconSwitch.this.invalidate();
                }
            });
            this.rotAnim.addListener(new AnimatorListenerAdapter() { // from class: com.dsh.keyflow.IconSwitch.14
                @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                public void onAnimationEnd(Animator animator) {
                    if (animator != IconSwitch.this.rotAnim) {
                        return;
                    }
                    IconSwitch.this.rotation = IconSwitch.norm360(f5);
                    IconSwitch.this.invalidate();
                }
            });
            this.rotAnim.start();
        }
        invalidate();
        startBounceBack();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void animateThumbTo(float f) {
        cancelAnim(this.thumbMoveAnim);
        this.thumbMoveAnim = ValueAnimator.ofFloat(this.thumbAnim, f);
        this.thumbMoveAnim.setDuration(180L);
        this.thumbMoveAnim.setInterpolator(new DecelerateInterpolator(1.8f));
        this.thumbMoveAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.dsh.keyflow.IconSwitch.15
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                IconSwitch.this.thumbAnim = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                IconSwitch.this.invalidate();
            }
        });
        this.thumbMoveAnim.start();
    }

    private static TimeInterpolator remainingCurve(float f) {
        final float max = Math.max(0.0f, Math.min(0.999f, f));
        final float decel5 = decel5(max);
        final float f2 = 1.0f - decel5;
        return new TimeInterpolator() { // from class: com.dsh.keyflow.IconSwitch.16
            @Override // android.animation.TimeInterpolator
            public float getInterpolation(float f3) {
                return f2 <= 1.0E-4f ? f3 : (IconSwitch.decel5(max + (f3 * (1.0f - max))) - decel5) / f2;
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

    /** 快出慢入 + 末尾轻微转过头再回正（与右上角开关同一套手感）。 */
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
        cancelAnim(this.thumbMoveAnim);
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        if (width <= 0.0f || height <= 0.0f) {
            return;
        }
        float f = height / 2.0f;
        float dp = dp(1.0f);
        this.rect.set(dp, dp, width - dp, height - dp);
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(this.checked ? ON_COLOR : this.initialDarkTheme ? -12961212 : -2303257);
        canvas.drawRoundRect(this.rect, f, f, this.paint);
        float dp2 = dp(11.0f);
        float dp3 = dp(14.0f) + ((width - dp(28.0f)) * Math.max(0.0f, Math.min(1.0f, this.thumbAnim)));
        this.paint.setColor(-1);
        canvas.drawCircle(dp3, f, dp2, this.paint);
        float dp4 = dp(ICON_BASE_R);
        canvas.save();
        canvas.rotate(this.rotation, dp3, f);
        canvas.scale(this.iconScale, this.iconScale, dp3, f);
        if (this.checked) {
            drawMoon(canvas, dp3, f, dp4, -10592654);
        } else {
            drawSun(canvas, dp3, f, dp4, -678365);
        }
        canvas.restore();
    }

    private void drawSun(Canvas canvas, float f, float f2, float f3, int i) {
        float f4 = f3 / 10.75f;
        this.iconPaint.setStyle(Paint.Style.STROKE);
        this.iconPaint.setColor(i);
        this.iconPaint.setStrokeWidth(Math.max(dp(1.0f), 1.9f * f4));
        this.iconPaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawCircle(f, f2, 4.4f * f4, this.iconPaint);
        for (int i2 = 0; i2 < 8; i2++) {
            double d = (i2 * 3.141592653589793d) / 4.0d;
            canvas.drawLine(f + (((float) Math.cos(d)) * 7.2f * f4), f2 + (((float) Math.sin(d)) * 7.2f * f4), f + (((float) Math.cos(d)) * 9.8f * f4), f2 + (((float) Math.sin(d)) * 9.8f * f4), this.iconPaint);
        }
    }

    private void drawMoon(Canvas canvas, float f, float f2, float f3, int i) {
        float f4 = f3 / 8.4f;
        this.iconPaint.setStyle(Paint.Style.FILL);
        this.iconPaint.setColor(i);
        this.path.reset();
        this.path.addCircle(f, f2, 8.4f * f4, Path.Direction.CW);
        this.cutPath.reset();
        this.cutPath.addCircle(f + (4.8f * f4), f2 - (3.2f * f4), f4 * 7.4f, Path.Direction.CW);
        this.path.op(this.cutPath, Path.Op.DIFFERENCE);
        canvas.drawPath(this.path, this.iconPaint);
    }
}
