package com.keyflow;

import android.R;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import java.util.List;

/* loaded from: classes.dex */
public class HeroOverlay {
    private static final int MS = 440;
    private static final int MS_BACK = 440;
    private static ValueAnimator anim;
    private static FrameLayout backdropView;
    private static boolean busy;
    private static View card;
    private static boolean closing;
    private static List<View> fades;
    private static BitmapDrawable fg;
    private static Activity host;
    private static View.OnLayoutChangeListener layoutListener;
    private static AppKeysPane pane;
    private static View pageView;
    private static FrameLayout root;
    private static int sh;
    private static Bitmap shot;
    private static int sw;
    private static int sx;
    private static int sy;

    public static boolean isOpen() {
        return root != null;
    }

    public static boolean open(Activity activity, View view, String str) {
        if (root != null || busy || closing || !view.isAttachedToWindow() || view.getWidth() <= 0 || view.getHeight() <= 0 || activity == null || activity.isFinishing() || !(activity.findViewById(R.id.content) instanceof ViewGroup)) {
            return false;
        }
        ViewGroup viewGroup = (ViewGroup) activity.findViewById(R.id.content);
        pageView = viewGroup.getChildCount() > 0 ? viewGroup.getChildAt(0) : null;
        FrameLayout frameLayout = new FrameLayout(activity);
        frameLayout.setClipChildren(false);
        frameLayout.setClickable(true);
        frameLayout.setFitsSystemWindows(false);
        host = activity;
        root = frameLayout;
        closing = false;
        FrameLayout frameLayout2 = new FrameLayout(activity);
        frameLayout2.setBackground(Ui.bg(activity));
        frameLayout2.setClipChildren(false);
        if (ParticleView.enabled(activity)) {
            ParticleView particleView = new ParticleView(activity);
            particleView.setClickable(false);
            particleView.setFocusable(false);
            frameLayout2.addView(particleView, new FrameLayout.LayoutParams(-1, -1));
        }
        frameLayout.addView(frameLayout2, new FrameLayout.LayoutParams(-1, -1));
        backdropView = frameLayout2;
        AppKeysPane appKeysPane = new AppKeysPane(activity, str, new Runnable() { // from class: com.keyflow.HeroOverlay.1
            @Override // java.lang.Runnable
            public void run() {
                HeroOverlay.close();
            }
        }, false);
        pane = appKeysPane;
        card = appKeysPane.heroCard();
        fades = appKeysPane.heroFades();
        View view2 = appKeysPane.getView();
        view2.setFitsSystemWindows(false);
        view2.setPadding(0, pxSize(activity, "status_bar_height", 24), 0, pxSize(activity, "navigation_bar_height", 0));
        frameLayout.addView(view2, new FrameLayout.LayoutParams(-1, -1));
        viewGroup.addView(frameLayout, new ViewGroup.LayoutParams(-1, -1));
        if (card == null) {
            remove(false);
            return false;
        }
        card.setVisibility(0);
        if (fades != null) {
            for (int i = 0; i < fades.size(); i++) {
                if (fades.get(i) != null) {
                    fades.get(i).setAlpha(1.0f);
                }
            }
        }
        frameLayout.setAlpha(0.35f);
        if (pageView != null) {
            pageView.animate().cancel();
            pageView.animate().scaleX(0.92f).scaleY(0.92f).translationY(-Ui.dp(activity, 10.0f)).alpha(0.72f).setDuration(200L).setInterpolator(new DecelerateInterpolator(1.4f)).start();
        }
        frameLayout.post(new Runnable() { // from class: com.keyflow.HeroOverlay.9
            @Override // java.lang.Runnable
            public void run() {
                HeroOverlay.fadeIn();
            }
        });
        return true;
    }

    private static void fadeIn() {
        final FrameLayout frameLayout = root;
        if (frameLayout == null) {
            return;
        }
        busy = true;
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.35f, 1.0f);
        ofFloat.setDuration(300L);
        ofFloat.setInterpolator(new DecelerateInterpolator(1.6f));
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.HeroOverlay.10
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                frameLayout.setAlpha(((Float) valueAnimator.getAnimatedValue()).floatValue());
            }
        });
        ofFloat.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.HeroOverlay.11
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (HeroOverlay.anim == animator) {
                    ValueAnimator unused = HeroOverlay.anim = null;
                }
                frameLayout.setAlpha(1.0f);
                boolean unused2 = HeroOverlay.busy = false;
            }
        });
        anim = ofFloat;
        ofFloat.start();
    }

    public static void refresh() {
        if (pane != null) {
            pane.refresh();
        }
    }

    public static boolean close() {
        if (root == null || closing) {
            return false;
        }
        closing = true;
        busy = true;
        if (anim != null) {
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
        if (layoutListener != null && card != null) {
            card.removeOnLayoutChangeListener(layoutListener);
            layoutListener = null;
        }
        if (fg != null) {
            card.setForeground(null);
            fg.setCallback(null);
            fg = null;
        }
        final FrameLayout frameLayout = root;
        final View view2 = pageView;
        if (view2 != null) {
            view2.animate().cancel();
            view2.animate().scaleX(1.0f).scaleY(1.0f).translationY(0.0f).alpha(1.0f).setDuration(200L).setInterpolator(new DecelerateInterpolator(1.5f)).start();
        }
        ValueAnimator ofFloat = ValueAnimator.ofFloat(1.0f, 0.0f);
        ofFloat.setDuration(200L);
        ofFloat.setInterpolator(new DecelerateInterpolator(1.5f));
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.HeroOverlay.12
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                frameLayout.setAlpha(((Float) valueAnimator.getAnimatedValue()).floatValue());
            }
        });
        ofFloat.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.HeroOverlay.13
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (HeroOverlay.anim == animator) {
                    ValueAnimator unused = HeroOverlay.anim = null;
                }
                HeroOverlay.remove();
            }
        });
        anim = ofFloat;
        ofFloat.start();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void remove() {
        remove(true);
    }

    static void detach() {
        remove(false);
    }

    private static void remove(boolean z) {
        closing = false;
        busy = false;
        if (layoutListener != null && card != null) {
            card.removeOnLayoutChangeListener(layoutListener);
            layoutListener = null;
        }
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        FrameLayout frameLayout = root;
        root = null;
        if (frameLayout != null && (frameLayout.getParent() instanceof ViewGroup)) {
            ((ViewGroup) frameLayout.getParent()).removeView(frameLayout);
        }
        pane = null;
        backdropView = null;
        if (card != null) {
            card.setForeground(null);
        }
        if (fg != null) {
            fg.setCallback(null);
            fg = null;
        }
        if (shot != null) {
            shot.recycle();
            shot = null;
        }
        card = null;
        fades = null;
        pageView = null;
        Activity activity = host;
        host = null;
        if (!z || !(activity instanceof MainActivity)) {
            return;
        }
        ((MainActivity) activity).heroClosed();
    }

    private static int pxSize(Activity activity, String str, int i) {
        try {
            int identifier = activity.getResources().getIdentifier(str, "dimen", "android");
            if (identifier > 0) {
                return activity.getResources().getDimensionPixelSize(identifier);
            }
        } catch (Throwable th) {
        }
        return Ui.dp(activity, i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void readBox(View view, float[] fArr) {
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        fArr[0] = loc[0] - view.getTranslationX();
        fArr[1] = loc[1] - view.getTranslationY();
        fArr[2] = view.getWidth();
        fArr[3] = view.getHeight();
    }

    private static void unclip(View view) {
        int i = 0;
        View view2 = view;
        while (i < 3 && (view2.getParent() instanceof ViewGroup)) {
            ViewGroup viewGroup = (ViewGroup) view2.getParent();
            viewGroup.setClipChildren(false);
            viewGroup.setClipToPadding(false);
            i++;
            view2 = viewGroup;
        }
    }

    private static float childrenAlphaOf(View view) {
        if (!(view instanceof ViewGroup)) {
            return 1.0f;
        }
        ViewGroup viewGroup = (ViewGroup) view;
        if (viewGroup.getChildCount() == 0) {
            return 1.0f;
        }
        return viewGroup.getChildAt(0).getAlpha();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void setChildrenAlpha(View view, float f) {
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                viewGroup.getChildAt(i).setAlpha(f);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float part(float f, float f2, float f3) {
        if (f <= f2) {
            return 0.0f;
        }
        if (f >= f3) {
            return 1.0f;
        }
        return (f - f2) / (f3 - f2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static int alpha(int i, float f) {
        int round = Math.round(i * Math.max(0.0f, Math.min(1.0f, f)));
        if (round < 0) {
            return 0;
        }
        if (round > 255) {
            return 255;
        }
        return round;
    }
}
