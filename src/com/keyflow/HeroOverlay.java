package com.keyflow;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * 同窗口「续接」：把键位详情页铺在 MainActivity 的 decor 里，不做 Activity 窗口切换。
 *
 * 为什么不用 startActivity + 截图接力：跨窗口时目标窗口的首帧、底色、粒子相位都对不齐，
 * 会出现黑屏 / 两张卡 / 落点偏。同一个窗口里列表卡和详情头卡共用一张 View 树，
 * 终点就是详情页自己量出来的矩形，天然不会错位。
 */
public class HeroOverlay {
    private static final int MS = 440;
    private static final int MS_BACK = 440;

    private static FrameLayout root;          // overlay 根（本身透明，只是容器）
    private static FrameLayout backdropView;  // 底色 + 粒子这一层，退出时单独淡出
    private static AppKeysPane pane;
    private static View card;                 // 详情页头卡（共享元素）
    private static List<View> fades;          // 一起淡入淡出的滚动列表 / 底栏
    private static Bitmap shot;                // 源卡所在区域的截图（含它自己的背景）
    private static BitmapDrawable fg;          // 贴在头卡上的截图前景
    private static ValueAnimator anim;
    private static View.OnLayoutChangeListener layoutListener;
    private static Activity host;
    private static int sx, sy, sw, sh;         // 源矩形（屏幕坐标）
    private static boolean closing;
    /** 动画进行中（进场/退场都算）：期间禁止重复 open。 */
    private static boolean busy;

    public static boolean isOpen() { return root != null; }

    /** 返回 true 表示已接管这次点击（调用方不要再跳 Activity）。 */
    public static boolean open(final Activity a, final View srcCard, final String pkg) {
        if (root != null || busy || closing) return false;
        if (!srcCard.isAttachedToWindow()) return false;
        if (srcCard.getWidth() <= 0 || srcCard.getHeight() <= 0) return false;
        if (a == null || a.isFinishing()) return false;
        if (!(a.findViewById(android.R.id.content) instanceof ViewGroup)) return false;
        ViewGroup content = a.findViewById(android.R.id.content);

        // 1) 源矩形 + 源区域截图：连卡片自己的玻璃底/阴影一起截，首帧才实心且一致
        int[] loc = new int[2];
        srcCard.getLocationOnScreen(loc);
        sx = loc[0];
        sy = loc[1];
        sw = srcCard.getWidth();
        sh = srcCard.getHeight();
        shot = capture(a, sx, sy, sw, sh);
        if (shot == null) return false;

        // 2) overlay 拆两层：backdrop（不透明底色 + 粒子，退出时单独淡出）/ content（详情页）
        FrameLayout r = new FrameLayout(a);
        r.setClipChildren(false);
        r.setClickable(true);
        r.setFitsSystemWindows(false);   // 状态栏让位统一交给 pane 的 padding，避免双份 inset
        host = a;
        root = r;
        closing = false;

        FrameLayout backdrop = new FrameLayout(a);
        backdrop.setBackground(Ui.bg(a));
        backdrop.setClipChildren(false);
        if (ParticleView.enabled(a)) {
            ParticleView pvSnow = new ParticleView(a);
            pvSnow.setClickable(false);
            pvSnow.setFocusable(false);
            backdrop.addView(pvSnow, new FrameLayout.LayoutParams(-1, -1));
        }
        r.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        backdropView = backdrop;

        final AppKeysPane p = new AppKeysPane(a, pkg, new Runnable() {
            @Override public void run() { close(); }
        }, false);
        pane = p;
        card = p.heroCard();
        fades = p.heroFades();
        View pv = p.getView();
        // overlay 和主页面在同一个 content 里，自己让出状态栏/导航栏（和 AppKeysActivity 的
        // fitsSystemWindows(true) 等价），不要指望 content 已经帮忙 inset 过
        pv.setFitsSystemWindows(false);
        pv.setPadding(0, pxSize(a, "status_bar_height", 24), 0,
                pxSize(a, "navigation_bar_height", 0));
        r.addView(pv, new FrameLayout.LayoutParams(-1, -1));
        content.addView(r, new ViewGroup.LayoutParams(-1, -1));

        if (card == null) return true;
        // 3) 头卡先不画，等布局稳定再取终点
        card.setVisibility(View.INVISIBLE);
        if (fades != null) for (int i = 0; i < fades.size(); i++) {
            if (fades.get(i) != null) fades.get(i).setAlpha(0f);
        }
        enter();
        return true;
    }

    /** 数据变了（编辑页返回）：重排 overlay 里的列表。 */
    public static void refresh() {
        if (pane != null) pane.refresh();
    }

    public static boolean close() {
        if (root == null || closing) return false;      // 正在关：忽略，不叠加
        closing = true;
        busy = true;

        // 停掉进场动画并先摘掉 listener：否则它的 onAnimationEnd 会抢着复位/remove
        if (anim != null) {
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
        if (layoutListener != null && card != null) {
            card.removeOnLayoutChangeListener(layoutListener);
            layoutListener = null;
        }
        if (card == null) { remove(); return true; }

        // 起点 = 当前画面（进场结束后就是 1/0/1；中途被打断就接着当前姿态走，不硬复位，避免"变大一下"）
        final float s0x = card.getScaleX(), s0y = card.getScaleY();
        final float t0x = card.getTranslationX(), t0y = card.getTranslationY();
        final float a0 = childrenAlphaOf(card);

        // 退出不再用截图前景：只靠内容淡出 + 整卡淡出 + 背景层淡出，和底层列表卡自然接上
        if (fg != null) {
            card.setForeground(null);
            fg.setCallback(null);
            fg = null;
        }
        card.setClipToOutline(false);
        card.setAlpha(1f);

        final float[] box = new float[4];
        readBox(card, box);
        if (box[2] <= 0 || box[3] <= 0) { remove(); return true; }
        final float toSx = sw / box[2], toSy = sh / box[3];
        final float toTx = sx - box[0], toTy = sy - box[1];
        card.setPivotX(0f);
        card.setPivotY(0f);

        ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(MS_BACK);
        an.setInterpolator(new DecelerateInterpolator(1.5f));
        an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                float p = (Float) v.getAnimatedValue();
                // 位置/大小：从当前姿态插值到列表卡矩形（p=1 时与底层真实列表卡严格重合）
                card.setScaleX(s0x + (toSx - s0x) * p);
                card.setScaleY(s0y + (toSy - s0y) * p);
                card.setTranslationX(t0x + (toTx - t0x) * p);
                card.setTranslationY(t0y + (toTy - t0y) * p);

                // 前 50%：详情页内容淡出（从当前 alpha 接上，中途返回也不跳）
                float ca = a0 * (1f - part(p, 0f, 0.5f));
                setChildrenAlpha(card, ca);
                if (fades != null) for (int i = 0; i < fades.size(); i++) {
                    if (fades.get(i) != null) fades.get(i).setAlpha(ca);
                }

                // 后 50%：卡片本体和 overlay 背景层一起淡出 —— p=1 时 overlay 完全透明，
                // remove 的瞬间不会"凭空消失"，也不会出现空玻璃框和列表卡叠在一起
                float cardA = 1f - part(p, 0.5f, 1f);
                card.setAlpha(cardA);
                if (backdropView != null) backdropView.setAlpha(cardA);
            }
        });
        an.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (anim == animation) anim = null;
                remove();
            }
        });
        anim = an;
        an.start();
        return true;
    }

    // ---------------- 打开 ----------------

    private static void enter() {
        card.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                card.getViewTreeObserver().removeOnPreDrawListener(this);
                // 再等一帧：inset / 字体 / 图标 / 二次 layout 全落地，终点才是真实布局
                card.post(new Runnable() {
                    @Override public void run() { begin(); }
                });
                return true;
            }
        });
    }

    private static void begin() {
        if (root == null || card == null) return;
        final float[] box = new float[4];
        readBox(card, box);
        if (box[2] <= 0 || box[3] <= 0) { card.setVisibility(View.VISIBLE); return; }
        unclip(card);
        card.setPivotX(0f);
        card.setPivotY(0f);
        fg = new BitmapDrawable(host.getResources(), shot);
        fg.setGravity(Gravity.FILL);
        fg.setAlpha(255);                        // 第一帧实心，不半透明
        card.setForeground(fg);
        setChildrenAlpha(card, 0f);

        // 起点 = 列表卡矩形
        float s0x = sw / box[2], s0y = sh / box[3];
        card.setScaleX(s0x);
        card.setScaleY(s0y);
        card.setTranslationX(sx - box[0]);
        card.setTranslationY(sy - box[1]);
        card.setVisibility(View.VISIBLE);

        final ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(MS);
        an.setInterpolator(new DecelerateInterpolator(1.4f));
        // 动画期间布局若再变，用新终点继续插值，不重启也不跳
        layoutListener = new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or2, int ob) {
                readBox(card, box);
            }
        };
        card.addOnLayoutChangeListener(layoutListener);
        an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                float p = (Float) v.getAnimatedValue();
                float fw = box[2] > 0f ? box[2] : 1f;
                float fh = box[3] > 0f ? box[3] : 1f;
                float toSx = sw / fw, toSy = sh / fh;
                card.setScaleX(toSx + (1f - toSx) * p);
                card.setScaleY(toSy + (1f - toSy) * p);
                card.setTranslationX((sx - box[0]) * (1f - p));
                card.setTranslationY((sy - box[1]) * (1f - p));
                float k = part(p, 0f, 0.7f);
                fg.setAlpha(alpha(255, 1f - k));
                setChildrenAlpha(card, k);
                if (fades != null) for (int i = 0; i < fades.size(); i++) {
                    if (fades.get(i) != null) fades.get(i).setAlpha(k);
                }
            }
        });
        an.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (anim == animation) anim = null;
                busy = false;
                if (layoutListener != null) {
                    card.removeOnLayoutChangeListener(layoutListener);
                    layoutListener = null;
                }
                // 结束帧无动画对齐：translation/scale 归零就是详情页自己量出来的位置
                card.setScaleX(1f);
                card.setScaleY(1f);
                card.setTranslationX(0f);
                card.setTranslationY(0f);
                card.setForeground(null);
                card.setClipToOutline(false);
                setChildrenAlpha(card, 1f);
                if (fades != null) for (int i = 0; i < fades.size(); i++) {
                    if (fades.get(i) != null) fades.get(i).setAlpha(1f);
                }
            }
        });
        anim = an;
        busy = true;                 // 进场期间禁止重复 open
        an.start();
    }

    // ---------------- 工具 ----------------

    private static void remove() {
        remove(true);
    }

    /** notify=false：宿主正在销毁，不要回头让它重排列表。 */
    static void detach() {
        remove(false);
    }

    private static void remove(boolean notify) {
        closing = false;
        busy = false;
        if (layoutListener != null && card != null) {
            card.removeOnLayoutChangeListener(layoutListener);
            layoutListener = null;
        }
        if (anim != null) { anim.cancel(); anim = null; }
        FrameLayout r = root;
        root = null;
        if (r != null && r.getParent() instanceof ViewGroup) {
            ((ViewGroup) r.getParent()).removeView(r);
        }
        pane = null;
        backdropView = null;
        // 先解绑前景再回收位图，否则摘 overlay 那一帧还可能画到已回收的 Bitmap
        if (card != null) card.setForeground(null);
        if (fg != null) { fg.setCallback(null); fg = null; }
        if (shot != null) { shot.recycle(); shot = null; }
        card = null;
        fades = null;
        Activity a = host;
        host = null;
        // 列表卡一直在原位（只是被 overlay 盖住），摘掉 overlay 就露出来；数据变了才需要重排
        if (notify && a instanceof MainActivity) ((MainActivity) a).heroClosed();
    }

    /** 源卡所在区域：连窗口底下的底色/玻璃/阴影一起截，第一帧才和列表里那张卡完全一致。 */
    private static Bitmap capture(Activity a, int x, int y, int w, int h) {
        try {
            View decor = a.getWindow().getDecorView();
            int[] dl = new int[2];
            decor.getLocationOnScreen(dl);
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            cv.translate(-(x - dl[0]), -(y - dl[1]));
            decor.draw(cv);
            return bm;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 按资源名取系统尺寸（状态栏/导航栏高度），取不到就用兜底 dp。 */
    private static int pxSize(Activity a, String name, int fallbackDp) {
        try {
            int id = a.getResources().getIdentifier(name, "dimen", "android");
            if (id > 0) return a.getResources().getDimensionPixelSize(id);
        } catch (Throwable ignored) {}
        return Ui.dp(a, fallbackDp);
    }

    /** 读卡片“没有位移时”的屏幕左上角 + 自身尺寸（把当前 translation 减回去）。 */
    private static void readBox(View v, float[] box) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        box[0] = loc[0] - v.getTranslationX();
        box[1] = loc[1] - v.getTranslationY();
        box[2] = v.getWidth();
        box[3] = v.getHeight();
    }

    private static void unclip(View v) {
        for (int i = 0; i < 3; i++) {
            if (!(v.getParent() instanceof ViewGroup)) return;
            ViewGroup p = (ViewGroup) v.getParent();
            p.setClipChildren(false);
            p.setClipToPadding(false);
            v = p;
        }
    }

    /** 卡片子 View 的当前 alpha（被打断的进场动画用它接上淡出进度）。 */
    private static float childrenAlphaOf(View v) {
        if (!(v instanceof ViewGroup)) return 1f;
        ViewGroup g = (ViewGroup) v;
        if (g.getChildCount() == 0) return 1f;
        return g.getChildAt(0).getAlpha();
    }

    private static void setChildrenAlpha(View v, float a) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setAlpha(a);
    }

    private static float part(float p, float from, float to) {
        if (p <= from) return 0f;
        if (p >= to) return 1f;
        return (p - from) / (to - from);
    }

    private static int alpha(int max, float k) {
        int v = Math.round(max * Math.max(0f, Math.min(1f, k)));
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
