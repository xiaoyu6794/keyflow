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
        int[] iArr = new int[2];
        view.getLocationOnScreen(iArr);
        sx = iArr[0];
        sy = iArr[1];
        sw = view.getWidth();
        sh = view.getHeight();
        shot = capture(activity, sx, sy, sw, sh);
        if (shot == null) {
            return false;
        }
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
        card.setVisibility(4);
        if (fades != null) {
            for (int i = 0; i < fades.size(); i++) {
                if (fades.get(i) != null) {
                    fades.get(i).setAlpha(0.0f);
                }
            }
        }
        enter();
        return true;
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
        if (card == null) {
            remove();
            return true;
        }
        final float scaleX = card.getScaleX();
        final float scaleY = card.getScaleY();
        final float translationX = card.getTranslationX();
        final float translationY = card.getTranslationY();
        final float childrenAlphaOf = childrenAlphaOf(card);
        if (fg != null) {
            card.setForeground(null);
            fg.setCallback(null);
            fg = null;
        }
        card.setClipToOutline(false);
        card.setAlpha(1.0f);
        float[] fArr = new float[4];
        readBox(card, fArr);
        if (fArr[2] <= 0.0f || fArr[3] <= 0.0f) {
            remove();
            return true;
        }
        final float f = sw / fArr[2];
        final float f2 = sh / fArr[3];
        final float f3 = sx - fArr[0];
        final float f4 = sy - fArr[1];
        card.setPivotX(0.0f);
        card.setPivotY(0.0f);
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        ofFloat.setDuration(440L);
        ofFloat.setInterpolator(new DecelerateInterpolator(1.5f));
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.HeroOverlay.2
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                float floatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                HeroOverlay.card.setScaleX(scaleX + ((f - scaleX) * floatValue));
                HeroOverlay.card.setScaleY(scaleY + ((f2 - scaleY) * floatValue));
                HeroOverlay.card.setTranslationX(translationX + ((f3 - translationX) * floatValue));
                HeroOverlay.card.setTranslationY(translationY + ((f4 - translationY) * floatValue));
                float part = childrenAlphaOf * (1.0f - HeroOverlay.part(floatValue, 0.0f, 0.5f));
                HeroOverlay.setChildrenAlpha(HeroOverlay.card, part);
                if (HeroOverlay.fades != null) {
                    for (int i = 0; i < HeroOverlay.fades.size(); i++) {
                        if (HeroOverlay.fades.get(i) != null) {
                            ((View) HeroOverlay.fades.get(i)).setAlpha(part);
                        }
                    }
                }
                float part2 = 1.0f - HeroOverlay.part(floatValue, 0.5f, 1.0f);
                HeroOverlay.card.setAlpha(part2);
                if (HeroOverlay.backdropView != null) {
                    HeroOverlay.backdropView.setAlpha(part2);
                }
            }
        });
        ofFloat.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.HeroOverlay.3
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

    private static void enter() {
        card.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { // from class: com.keyflow.HeroOverlay.4
            @Override // android.view.ViewTreeObserver.OnPreDrawListener
            public boolean onPreDraw() {
                HeroOverlay.card.getViewTreeObserver().removeOnPreDrawListener(this);
                HeroOverlay.card.post(new Runnable() { // from class: com.keyflow.HeroOverlay.4.1
                    @Override // java.lang.Runnable
                    public void run() {
                        HeroOverlay.begin();
                    }
                });
                return true;
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void begin() {
        if (root == null || card == null) {
            return;
        }
        final float[] fArr = new float[4];
        readBox(card, fArr);
        if (fArr[2] <= 0.0f || fArr[3] <= 0.0f) {
            card.setVisibility(0);
            return;
        }
        unclip(card);
        card.setPivotX(0.0f);
        card.setPivotY(0.0f);
        fg = new BitmapDrawable(host.getResources(), shot);
        fg.setGravity(119);
        fg.setAlpha(255);
        card.setForeground(fg);
        setChildrenAlpha(card, 0.0f);
        float f = sw / fArr[2];
        float f2 = sh / fArr[3];
        card.setScaleX(f);
        card.setScaleY(f2);
        card.setTranslationX(sx - fArr[0]);
        card.setTranslationY(sy - fArr[1]);
        card.setVisibility(0);
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        ofFloat.setDuration(440L);
        ofFloat.setInterpolator(new DecelerateInterpolator(1.4f));
        layoutListener = new View.OnLayoutChangeListener() { // from class: com.keyflow.HeroOverlay.5
            @Override // android.view.View.OnLayoutChangeListener
            public void onLayoutChange(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                HeroOverlay.readBox(HeroOverlay.card, fArr);
            }
        };
        card.addOnLayoutChangeListener(layoutListener);
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.HeroOverlay.6
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                float floatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                float f3 = fArr[2] > 0.0f ? fArr[2] : 1.0f;
                float f4 = HeroOverlay.sw / f3;
                float f5 = HeroOverlay.sh / (fArr[3] > 0.0f ? fArr[3] : 1.0f);
                HeroOverlay.card.setScaleX(f4 + ((1.0f - f4) * floatValue));
                HeroOverlay.card.setScaleY(f5 + ((1.0f - f5) * floatValue));
                float f6 = 1.0f - floatValue;
                HeroOverlay.card.setTranslationX((HeroOverlay.sx - fArr[0]) * f6);
                HeroOverlay.card.setTranslationY((HeroOverlay.sy - fArr[1]) * f6);
                float part = HeroOverlay.part(floatValue, 0.0f, 0.7f);
                HeroOverlay.fg.setAlpha(HeroOverlay.alpha(255, 1.0f - part));
                HeroOverlay.setChildrenAlpha(HeroOverlay.card, part);
                if (HeroOverlay.fades != null) {
                    for (int i = 0; i < HeroOverlay.fades.size(); i++) {
                        if (HeroOverlay.fades.get(i) != null) {
                            ((View) HeroOverlay.fades.get(i)).setAlpha(part);
                        }
                    }
                }
            }
        });
        ofFloat.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.HeroOverlay.7
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (HeroOverlay.anim == animator) {
                    ValueAnimator unused = HeroOverlay.anim = null;
                }
                boolean unused2 = HeroOverlay.busy = false;
                if (HeroOverlay.layoutListener != null) {
                    HeroOverlay.card.removeOnLayoutChangeListener(HeroOverlay.layoutListener);
                    View.OnLayoutChangeListener unused3 = HeroOverlay.layoutListener = null;
                }
                HeroOverlay.card.setScaleX(1.0f);
                HeroOverlay.card.setScaleY(1.0f);
                HeroOverlay.card.setTranslationX(0.0f);
                HeroOverlay.card.setTranslationY(0.0f);
                HeroOverlay.card.setForeground(null);
                HeroOverlay.card.setClipToOutline(false);
                HeroOverlay.setChildrenAlpha(HeroOverlay.card, 1.0f);
                if (HeroOverlay.fades != null) {
                    for (int i = 0; i < HeroOverlay.fades.size(); i++) {
                        if (HeroOverlay.fades.get(i) != null) {
                            ((View) HeroOverlay.fades.get(i)).setAlpha(1.0f);
                        }
                    }
                }
            }
        });
        anim = ofFloat;
        busy = true;
        ofFloat.start();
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
        Activity activity = host;
        host = null;
        if (!z || !(activity instanceof MainActivity)) {
            return;
        }
        ((MainActivity) activity).heroClosed();
    }

    private static Bitmap capture(Activity activity, int i, int i2, int i3, int i4) {
        try {
            View decorView = activity.getWindow().getDecorView();
            int[] loc = new int[2];
            decorView.getLocationOnScreen(loc);
            Bitmap createBitmap = Bitmap.createBitmap(i3, i4, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(createBitmap);
            canvas.translate(-(i - loc[0]), -(i2 - loc[1]));
            decorView.draw(canvas);
            return createBitmap;
        } catch (Throwable th) {
            return null;
        }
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
