package com.dsh.keyflow;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;

import java.lang.ref.WeakReference;

/**
 * 「缩放」转场，按 anim-spec.md：
 * 1) 背景列表页缩到 0.92、上移、变暗；
 * 2) 二级页从被点的横条矩形长到全屏，中途带大圆角；
 * 3) 落定后满屏、无圆角、无留缝；
 * 4) 返回时反向缩回横条。
 */
public final class Zoom {
    private Zoom() {}

    private static WeakReference<Activity> dimmed = new WeakReference<Activity>(null);

    static boolean mode(Activity a) {
        return "zoom".equals(Cfg.sp(a).getString("anim", "fade"));
    }

    private static int dp(Activity a, float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    public static void start(Activity a, View row, Intent intent) {
        if (!prepare(a, row, intent)) {
            a.startActivity(intent);
            Nav.enter(a);
            return;
        }
        a.startActivity(intent);
        a.overridePendingTransition(0, 0);
    }

    public static void startForResult(Activity a, View row, Intent intent, int req) {
        if (!prepare(a, row, intent)) {
            a.startActivityForResult(intent, req);
            Nav.enter(a);
            return;
        }
        a.startActivityForResult(intent, req);
        a.overridePendingTransition(0, 0);
    }

    private static boolean prepare(Activity a, View row, Intent intent) {
        if (!mode(a) || row == null || row.getWidth() <= 0 || row.getHeight() <= 0) return false;
        int[] loc = new int[2];
        row.getLocationOnScreen(loc);
        intent.putExtra("zoom", true)
                .putExtra("zoom_x", loc[0])
                .putExtra("zoom_y", loc[1])
                .putExtra("zoom_w", row.getWidth())
                .putExtra("zoom_h", row.getHeight());
        dimBackground(a);
        return true;
    }

    /** 背景列表页缩小 + 上移 + 变暗。 */
    private static void dimBackground(Activity a) {
        View content = a.findViewById(android.R.id.content);
        if (content == null) return;
        dimmed = new WeakReference<Activity>(a);
        try {
            a.getWindow().setBackgroundDrawable(new ColorDrawable(0xFF000000));
        } catch (Throwable ignored) {}
        content.animate().cancel();
        content.animate().scaleX(0.92f).scaleY(0.92f)
                .translationY(-dp(a, 10)).alpha(0.72f)
                .setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.4f))
                .start();
    }

    /** 回到列表页时把背景还原（幂等：没缩过就什么都不做）。 */
    public static void maybeRestore(final Activity a) {
        if (dimmed.get() != a) return;
        dimmed = new WeakReference<Activity>(null);
        View content = a.findViewById(android.R.id.content);
        if (content == null) return;
        content.animate().cancel();
        content.animate().scaleX(1f).scaleY(1f).translationY(0f).alpha(1f)
                .setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        try {
                            a.getWindow().setBackgroundDrawable(new ColorDrawable(Ui.BG));
                        } catch (Throwable ignored) {}
                    }
                })
                .start();
    }

    private static boolean hasRect(Activity a) {
        Intent it = a.getIntent();
        return it != null && it.getBooleanExtra("zoom", false) && mode(a)
                && it.getIntExtra("zoom_w", 0) > 0 && it.getIntExtra("zoom_h", 0) > 0;
    }

    /** 圆角裁切：只在中途出现，落定后归零。 */
    static class RoundOutline extends ViewOutlineProvider {
        float radius = 0f;
        @Override public void getOutline(View v, Outline o) {
            o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Math.max(0f, radius));
        }
    }

    /** 进页面：从横条的矩形长到全屏。 */
    static void enter(final Activity a) {
        if (!hasRect(a)) return;
        final Intent it = a.getIntent();
        final int x = it.getIntExtra("zoom_x", 0), y = it.getIntExtra("zoom_y", 0);
        final int w = it.getIntExtra("zoom_w", 0), h = it.getIntExtra("zoom_h", 0);
        try {
            a.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        } catch (Throwable ignored) {}
        final View decor = a.getWindow().getDecorView();
        final RoundOutline outline = new RoundOutline();
        if (Build.VERSION.SDK_INT >= 21) {
            outline.radius = dp(a, 26);
            decor.setOutlineProvider(outline);
            decor.setClipToOutline(true);
        }
        decor.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                decor.getViewTreeObserver().removeOnPreDrawListener(this);
                float dw = decor.getWidth(), dh = decor.getHeight();
                if (dw <= 0 || dh <= 0) return true;
                int[] rl = new int[2];
                decor.getLocationOnScreen(rl);
                final float sx = w / dw, sy = h / dh;
                final float dx = (x + w / 2f) - (rl[0] + dw / 2f);
                final float dy = (y + h / 2f) - (rl[1] + dh / 2f);
                decor.setPivotX(dw / 2f);
                decor.setPivotY(dh / 2f);
                decor.setScaleX(sx);
                decor.setScaleY(sy);
                decor.setTranslationX(dx);
                decor.setTranslationY(dy);
                decor.setAlpha(0.35f);
                blurRamp(decor, 22f, 0f, 300L);
                android.animation.ValueAnimator rad =
                        android.animation.ValueAnimator.ofFloat(dp(a, 26), 0f);
                rad.setDuration(300);
                rad.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(android.animation.ValueAnimator an) {
                        outline.radius = (Float) an.getAnimatedValue();
                        decor.invalidateOutline();
                    }
                });
                rad.start();
                decor.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).alpha(1f)
                        .setDuration(300)
                        .setInterpolator(new DecelerateInterpolator(1.6f))
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                setBlur(decor, 0f);
                                decor.setClipToOutline(false);
                            }
                        })
                        .start();
                return true;
            }
        });
    }

    /** 出页面：缩回横条并交回背景，动画结束再真正关掉。 */
    static boolean animateOut(final Activity a) {
        if (!hasRect(a)) return false;
        final Intent it = a.getIntent();
        final int x = it.getIntExtra("zoom_x", 0), y = it.getIntExtra("zoom_y", 0);
        final int w = it.getIntExtra("zoom_w", 0), h = it.getIntExtra("zoom_h", 0);
        final View decor = a.getWindow().getDecorView();
        final int[] rl = new int[2];
        decor.getLocationOnScreen(rl);
        final float dw = decor.getWidth(), dh = decor.getHeight();
        if (dw <= 0 || dh <= 0) return false;
        final float sx = w / dw, sy = h / dh;
        final float dx = (x + w / 2f) - (rl[0] + dw / 2f);
        final float dy = (y + h / 2f) - (rl[1] + dh / 2f);
        final RoundOutline outline = new RoundOutline();
        if (Build.VERSION.SDK_INT >= 21) {
            decor.setOutlineProvider(outline);
            decor.setClipToOutline(true);
        }
        decor.setPivotX(dw / 2f);
        decor.setPivotY(dh / 2f);
        blurRamp(decor, 0f, 20f, 240L);
        android.animation.ValueAnimator rad =
                android.animation.ValueAnimator.ofFloat(0f, dp(a, 26));
        rad.setDuration(240);
        rad.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator an) {
                outline.radius = (Float) an.getAnimatedValue();
                decor.invalidateOutline();
            }
        });
        rad.start();
        decor.animate().scaleX(sx).scaleY(sy).translationX(dx).translationY(dy).alpha(0.4f)
                .setDuration(240)
                .setInterpolator(new AccelerateInterpolator(1.4f))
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
