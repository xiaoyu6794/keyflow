package com.keyflow;

import android.R;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import java.lang.ref.WeakReference;

/* loaded from: classes.dex */
public final class Zoom {
    private static WeakReference<Activity> dimmed = new WeakReference<>(null);

    private Zoom() {
    }

    static boolean mode(Activity activity) {
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static int dp(Activity activity, float f) {
        return Math.round(f * activity.getResources().getDisplayMetrics().density);
    }

    public static void start(Activity activity, View view, Intent intent) {
        if (!prepare(activity, view, intent)) {
            activity.startActivity(intent);
            Nav.enter(activity);
        } else {
            activity.startActivity(intent);
            activity.overridePendingTransition(0, 0);
        }
    }

    public static void startForResult(Activity activity, View view, Intent intent, int i) {
        if (!prepare(activity, view, intent)) {
            activity.startActivityForResult(intent, i);
            Nav.enter(activity);
        } else {
            activity.startActivityForResult(intent, i);
            activity.overridePendingTransition(0, 0);
        }
    }

    private static boolean prepare(Activity activity, View view, Intent intent) {
        if (!mode(activity) || view == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        int[] iArr = new int[2];
        view.getLocationOnScreen(iArr);
        intent.putExtra("zoom", true).putExtra("zoom_x", iArr[0]).putExtra("zoom_y", iArr[1]).putExtra("zoom_w", view.getWidth()).putExtra("zoom_h", view.getHeight());
        dimBackground(activity);
        return true;
    }

    private static void dimBackground(Activity activity) {
        View findViewById = activity.findViewById(R.id.content);
        if (findViewById == null) {
            return;
        }
        dimmed = new WeakReference<>(activity);
        try {
            activity.getWindow().setBackgroundDrawable(new ColorDrawable(-16777216));
        } catch (Throwable th) {
        }
        findViewById.animate().cancel();
        findViewById.animate().scaleX(0.92f).scaleY(0.92f).translationY(-dp(activity, 10.0f)).alpha(0.72f).setDuration(200L).setInterpolator(new DecelerateInterpolator(1.4f)).start();
    }

    public static void maybeRestore(final Activity activity) {
        if (dimmed.get() != activity) {
            return;
        }
        dimmed = new WeakReference<>(null);
        View findViewById = activity.findViewById(R.id.content);
        if (findViewById == null) {
            return;
        }
        findViewById.animate().cancel();
        findViewById.animate().scaleX(1.0f).scaleY(1.0f).translationY(0.0f).alpha(1.0f).setDuration(200L).setInterpolator(new DecelerateInterpolator(1.5f)).withEndAction(new Runnable() { // from class: com.keyflow.Zoom.1
            @Override // java.lang.Runnable
            public void run() {
                try {
                    activity.getWindow().setBackgroundDrawable(new ColorDrawable(Ui.BG));
                } catch (Throwable th) {
                }
            }
        }).start();
    }

    private static boolean hasRect(Activity activity) {
        Intent intent = activity.getIntent();
        return intent != null && intent.getBooleanExtra("zoom", false) && mode(activity) && intent.getIntExtra("zoom_w", 0) > 0 && intent.getIntExtra("zoom_h", 0) > 0;
    }

    static class RoundOutline extends ViewOutlineProvider {
        float radius = 0.0f;

        RoundOutline() {
        }

        @Override // android.view.ViewOutlineProvider
        public void getOutline(View view, Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Math.max(0.0f, this.radius));
        }
    }

    static void enter(final Activity activity) {
        if (hasRect(activity)) {
            Intent intent = activity.getIntent();
            final int intExtra = intent.getIntExtra("zoom_x", 0);
            final int intExtra2 = intent.getIntExtra("zoom_y", 0);
            final int intExtra3 = intent.getIntExtra("zoom_w", 0);
            final int intExtra4 = intent.getIntExtra("zoom_h", 0);
            try {
                activity.getWindow().setBackgroundDrawable(new ColorDrawable(0));
            } catch (Throwable th) {
            }
            final View decorView = activity.getWindow().getDecorView();
            final RoundOutline roundOutline = new RoundOutline();
            roundOutline.radius = dp(activity, 26.0f);
            decorView.setOutlineProvider(roundOutline);
            decorView.setClipToOutline(true);
            decorView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { // from class: com.keyflow.Zoom.2
                @Override // android.view.ViewTreeObserver.OnPreDrawListener
                public boolean onPreDraw() {
                    decorView.getViewTreeObserver().removeOnPreDrawListener(this);
                    float width = decorView.getWidth();
                    float height = decorView.getHeight();
                    if (width <= 0.0f || height <= 0.0f) {
                        return true;
                    }
                    int[] loc = new int[2];
                    decorView.getLocationOnScreen(loc);
                    float f = intExtra3 / width;
                    float f2 = intExtra4 / height;
                    float f3 = width / 2.0f;
                    float f4 = height / 2.0f;
                    decorView.setPivotX(f3);
                    decorView.setPivotY(f4);
                    decorView.setScaleX(f);
                    decorView.setScaleY(f2);
                    decorView.setTranslationX((intExtra + (intExtra3 / 2.0f)) - (loc[0] + f3));
                    decorView.setTranslationY((intExtra2 + (intExtra4 / 2.0f)) - (loc[1] + f4));
                    decorView.setAlpha(0.35f);
                    Zoom.blurRamp(decorView, 22.0f, 0.0f, 300L);
                    ValueAnimator ofFloat = ValueAnimator.ofFloat(Zoom.dp(activity, 26.0f), 0.0f);
                    ofFloat.setDuration(300L);
                    ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.Zoom.2.1
                        @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                        public void onAnimationUpdate(ValueAnimator valueAnimator) {
                            roundOutline.radius = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                            decorView.invalidateOutline();
                        }
                    });
                    ofFloat.start();
                    decorView.animate().scaleX(1.0f).scaleY(1.0f).translationX(0.0f).translationY(0.0f).alpha(1.0f).setDuration(300L).setInterpolator(new DecelerateInterpolator(1.6f)).withEndAction(new Runnable() { // from class: com.keyflow.Zoom.2.2
                        @Override // java.lang.Runnable
                        public void run() {
                            Zoom.setBlur(decorView, 0.0f);
                            decorView.setClipToOutline(false);
                        }
                    }).start();
                    return true;
                }
            });
        }
    }

    static boolean animateOut(final Activity activity) {
        if (!hasRect(activity)) {
            return false;
        }
        Intent intent = activity.getIntent();
        int intExtra = intent.getIntExtra("zoom_x", 0);
        int intExtra2 = intent.getIntExtra("zoom_y", 0);
        int intExtra3 = intent.getIntExtra("zoom_w", 0);
        int intExtra4 = intent.getIntExtra("zoom_h", 0);
        final View decorView = activity.getWindow().getDecorView();
        int[] loc2 = new int[2];
        decorView.getLocationOnScreen(loc2);
        float width = decorView.getWidth();
        float height = decorView.getHeight();
        if (width <= 0.0f || height <= 0.0f) {
            return false;
        }
        float f = intExtra3;
        float f2 = f / width;
        float f3 = intExtra4;
        float f4 = f3 / height;
        float f5 = width / 2.0f;
        float f6 = (intExtra + (f / 2.0f)) - (loc2[0] + f5);
        float f7 = height / 2.0f;
        final RoundOutline roundOutline = new RoundOutline();
        decorView.setOutlineProvider(roundOutline);
        decorView.setClipToOutline(true);
        decorView.setPivotX(f5);
        decorView.setPivotY(f7);
        blurRamp(decorView, 0.0f, 20.0f, 240L);
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.0f, dp(activity, 26.0f));
        ofFloat.setDuration(240L);
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.Zoom.3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                roundOutline.radius = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                decorView.invalidateOutline();
            }
        });
        ofFloat.start();
        decorView.animate().scaleX(f2).scaleY(f4).translationX(f6).translationY((intExtra2 + (f3 / 2.0f)) - (loc2[1] + f7)).alpha(0.4f).setDuration(240L).setInterpolator(new AccelerateInterpolator(1.4f)).withEndAction(new Runnable() { // from class: com.keyflow.Zoom.4
            @Override // java.lang.Runnable
            public void run() {
                Zoom.setBlur(decorView, 0.0f);
                if (activity instanceof ZoomActivity) {
                    ((ZoomActivity) activity).doFinish();
                }
            }
        }).start();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void setBlur(View view, float f) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        try {
            if (f <= 0.2f) {
                view.setRenderEffect(null);
            } else {
                view.setRenderEffect(RenderEffect.createBlurEffect(f, f, Shader.TileMode.CLAMP));
            }
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void blurRamp(final View view, float f, float f2, long j) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        ValueAnimator ofFloat = ValueAnimator.ofFloat(f, f2);
        ofFloat.setDuration(j);
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.Zoom.5
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                Zoom.setBlur(view, ((Float) valueAnimator.getAnimatedValue()).floatValue());
            }
        });
        ofFloat.start();
    }
}
