package com.dsh.keyflow;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;

/** 「缩放」转场：二级页面从被点的横条放大展开，退出时缩回横条。 */
public final class Zoom {
    private Zoom() {}

    static boolean mode(Activity a) {
        return "zoom".equals(Cfg.sp(a).getString("anim", "fade"));
    }

    /** 从横条展开。横条拿不到位置时退回普通渐隐。 */
    public static void start(Activity a, View row, Intent intent) {
        if (!prepare(a, row, intent)) {
            a.startActivity(intent);
            Nav.enter(a);
        }
    }

    public static void startForResult(Activity a, View row, Intent intent, int req) {
        if (!prepare(a, row, intent)) {
            a.startActivityForResult(intent, req);
            Nav.enter(a);
        }
    }

    private static boolean prepare(Activity a, View row, Intent intent) {
        if (row == null || row.getWidth() <= 0 || row.getHeight() <= 0 || !mode(a)) return false;
        int[] loc = new int[2];
        row.getLocationOnScreen(loc);
        intent.putExtra("zoom", true)
                .putExtra("zoom_x", loc[0])
                .putExtra("zoom_y", loc[1])
                .putExtra("zoom_w", row.getWidth())
                .putExtra("zoom_h", row.getHeight());
        a.startActivity(intent);
        a.overridePendingTransition(0, 0);
        return true;
    }

    private static boolean hasRect(Activity a) {
        Intent it = a.getIntent();
        return it != null && it.getBooleanExtra("zoom", false) && mode(a)
                && it.getIntExtra("zoom_w", 0) > 0 && it.getIntExtra("zoom_h", 0) > 0;
    }

    /** 进页面：从横条的位置和大小放大到全屏，带一点虚化。 */
    static void enter(final Activity a) {
        if (!hasRect(a)) return;
        final Intent it = a.getIntent();
        final int x = it.getIntExtra("zoom_x", 0), y = it.getIntExtra("zoom_y", 0);
        final int w = it.getIntExtra("zoom_w", 0), h = it.getIntExtra("zoom_h", 0);
        try { a.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); } catch (Throwable ignored) {}
        final View decor = a.getWindow().getDecorView();
        decor.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                decor.getViewTreeObserver().removeOnPreDrawListener(this);
                float dw = decor.getWidth(), dh = decor.getHeight();
                if (dw <= 0 || dh <= 0) return true;
                int[] rl = new int[2];
                decor.getLocationOnScreen(rl);
                float sx = w / dw, sy = h / dh;
                float cx = x + w / 2f, cy = y + h / 2f;
                float dcx = rl[0] + dw / 2f, dcy = rl[1] + dh / 2f;
                decor.setPivotX(dw / 2f);
                decor.setPivotY(dh / 2f);
                decor.setScaleX(sx);
                decor.setScaleY(sy);
                decor.setTranslationX(cx - dcx);
                decor.setTranslationY(cy - dcy);
                decor.setAlpha(0.3f);
                blurRamp(decor, 22f, 0f, 300L);
                decor.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).alpha(1f)
                        .setDuration(300)
                        .setInterpolator(new DecelerateInterpolator(1.7f))
                        .withEndAction(new Runnable() {
                            @Override public void run() { setBlur(decor, 0f); }
                        })
                        .start();
                return true;
            }
        });
    }

    /** 出页面：缩回横条并虚化，动画结束再真正关掉。返回 false 表示不做动画。 */
    static boolean animateOut(final Activity a) {
        if (!hasRect(a)) return false;
        final Intent it = a.getIntent();
        final int x = it.getIntExtra("zoom_x", 0), y = it.getIntExtra("zoom_y", 0);
        final int w = it.getIntExtra("zoom_w", 0), h = it.getIntExtra("zoom_h", 0);
        final View decor = a.getWindow().getDecorView();
        final int[] rl = new int[2];
        decor.getLocationOnScreen(rl);
        float dw = decor.getWidth(), dh = decor.getHeight();
        if (dw <= 0 || dh <= 0) return false;
        float sx = w / dw, sy = h / dh;
        float cx = x + w / 2f, cy = y + h / 2f;
        float dcx = rl[0] + dw / 2f, dcy = rl[1] + dh / 2f;
        decor.setPivotX(dw / 2f);
        decor.setPivotY(dh / 2f);
        blurRamp(decor, 0f, 20f, 240L);
        decor.animate().scaleX(sx).scaleY(sy)
                .translationX(cx - dcx).translationY(cy - dcy)
                .alpha(0.35f)
                .setDuration(240)
                .setInterpolator(new AccelerateInterpolator(1.5f))
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        setBlur(decor, 0f);
                        if (a instanceof ZoomActivity) ((ZoomActivity) a).doFinish();
                    }
                })
                .start();
        return true;
    }

    private static void setBlur(View v, float radius) {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            if (radius <= 0.2f) v.setRenderEffect(null);
            else v.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        } catch (Throwable ignored) {}
    }

    private static void blurRamp(final View v, float from, float to, long dur) {
        if (Build.VERSION.SDK_INT < 31) return;
        android.animation.ValueAnimator an = android.animation.ValueAnimator.ofFloat(from, to);
        an.setDuration(dur);
        an.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                setBlur(v, (Float) animation.getAnimatedValue());
            }
        });
        an.start();
    }
}
