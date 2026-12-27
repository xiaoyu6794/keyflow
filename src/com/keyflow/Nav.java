package com.keyflow;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.animation.ValueAnimator;

/**
 * 二级页面转场：设置里可选 叠化（交叉溶解，默认）/ 滑入 / 续接（共享元素）。
 *
 * 续接是「窗口叠化 + 卡片接力」：
 * 1) 列表侧把被点的卡截一张图，连同它在窗口里的位置一起塞进 Intent，
 *    然后用 cross_in / cross_hold 叠化打开详情页（旧页面原地不动，新页面在其上渐显）；
 * 2) 详情页把头卡先摆到列表卡的矩形上，再长到自己的位置；期间截图慢慢淡出、
 *    头卡自己的文字/按钮慢慢淡入 —— 看起来就是同一张卡边飞边换内容；
 * 3) 返回时反向缩回原矩形，截图淡回、内容淡出，最后 cross_out 叠化回列表。
 *
 * 工程没有 Gradle / Kotlin / Compose，所以不引入任何依赖，全部用系统 API。
 */
public final class Nav {
    private Nav() {}

    /** 本次跳转是续接（共享元素）转场。 */
    public static final String EXTRA_HERO = "kf_hero";
    /** 两端的共享元素 key，必须完全一致才启用。 */
    public static final String EXTRA_KEY = "kf_hero_key";
    /** 列表卡在窗口里的矩形，详情页据此摆第一帧。 */
    public static final String EXTRA_X = "kf_hero_x";
    public static final String EXTRA_DX = "kf_hero_dx";
    public static final String EXTRA_DY = "kf_hero_dy";
    public static final String EXTRA_Y = "kf_hero_y";
    public static final String EXTRA_W = "kf_hero_w";
    public static final String EXTRA_H = "kf_hero_h";

    /** 屏幕标记：共享元素 key 的屏幕段，两端必须完全一致。 */
    public static final String SCREEN_APP_KEYS = "appkeys";

    /** 形变时长：和上一版一致（进入 320ms、返回 300ms），窗口叠化与之重叠。 */
    private static final int HERO_MS = 440;
    private static final int HERO_BACK_MS = 440;

    /** 列表卡截图：同进程共享，进页面时用来替代「还没有内容的头卡」。 */
    private static Bitmap heroShot;
    /** 列表页整屏截图（JPEG 压缩，省内存）：出场时铺在卡片下面，倒放入场。 */
    private static byte[] heroBackdrop;

    private static int id(Activity a, String name) {
        return a.getResources().getIdentifier(name, "anim", a.getPackageName());
    }

    private static boolean slide(Activity a) {
        return Cfg.ANIM_SLIDE.equals(Cfg.pageAnim(a));
    }

    /** 共享元素 key：keyflow:${screen}:${itemId}:hero —— 列表卡和详情页头卡必须是同一个。 */
    public static String heroKey(String screen, String itemId) {
        return "keyflow:" + screen + ":" + (itemId == null ? "" : itemId) + ":hero";
    }

    /** 当前这个页面是不是续接进来的。 */
    public static boolean heroLaunch(Activity a) {
        Intent it = a.getIntent();
        return it != null && it.getBooleanExtra(EXTRA_HERO, false);
    }

    /** 系统动画被关掉时（开发者选项），续接不跑，回落原有动画。 */
    private static boolean animOff(Context c) {
        try {
            return Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 续接打开 intent：截图 + 记矩形 + 叠化跳转。
     * 只有「续接」模式且卡片可用时才接管；否则返回 false，调用方照旧走 Zoom.start → 叠化。
     */
    @Deprecated
    public static boolean startHero(Activity a, View card, Intent intent, String screen, String itemId) {
        if (!Cfg.ANIM_CONTINUATION.equals(Cfg.pageAnim(a))) return false;
        if (Build.VERSION.SDK_INT < 21) return false;
        if (animOff(a)) return false;
        if (card == null || !card.isAttachedToWindow()
                || card.getWidth() <= 0 || card.getHeight() <= 0) return false;
        try {
            int[] loc = new int[2];
            card.getLocationOnScreen(loc);
            int cw = card.getWidth(), ch = card.getHeight();
            // 先抓“空位”版列表：源卡与粒子层临时隐藏，抓完立刻恢复（同一帧内，不会闪）
            ParticleView pv = findParticle(a);
            int cardVis = card.getVisibility();
            int pvVis = pv == null ? View.VISIBLE : pv.getVisibility();
            card.setVisibility(View.INVISIBLE);
            if (pv != null) pv.setVisibility(View.INVISIBLE);
            card.setPressed(false);      // ripple/pressed 状态不能被截进图里
            card.setFocusable(false);
            Bitmap back = captureBackdrop(a);
            card.setVisibility(cardVis);
            if (pv != null) pv.setVisibility(pvVis);
            if (back == null) return false;
            // 头卡截图：先把它原位那块背景铺进来，再画卡片本身。
            // 玻璃卡是半透明的，只 draw 卡片会得到一张半透明图，第一帧就会“透出空位”。
            int[] dec = decorLoc(a);
            Bitmap shot = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
            Canvas sc0 = new Canvas(shot);
            sc0.drawBitmap(back, new Rect(loc[0] - dec[0], loc[1] - dec[1],
                            loc[0] - dec[0] + cw, loc[1] - dec[1] + ch),
                    new Rect(0, 0, cw, ch), null);
            card.draw(sc0);
            heroShot = shot;
            heroBackdrop = jpeg(back);
            back.recycle();
            intent.putExtra(EXTRA_HERO, true)
                    .putExtra(EXTRA_KEY, heroKey(screen, itemId))
                    .putExtra(EXTRA_DX, decorLoc(a)[0])
                    .putExtra(EXTRA_DY, decorLoc(a)[1])
                    .putExtra(EXTRA_X, loc[0])
                    .putExtra(EXTRA_Y, loc[1])
                    .putExtra(EXTRA_W, card.getWidth())
                    .putExtra(EXTRA_H, card.getHeight());
            if (heroShot == null || heroBackdrop == null) return false;
            a.startActivity(intent);
            // 极短渐显：窗口不透明，首帧没画完也不会露出透明窗口（黑屏）
            // 80ms 极短渐显：窗口全程不透明，首帧不会露出透明窗口（黑屏）
            a.overridePendingTransition(android.R.anim.fade_in, 0);
            return true;
        } catch (Throwable t) {
            heroShot = null;
            heroBackdrop = null;
            return false;
        }
    }

    /** 在窗口里找粒子层（它是底色之上的氛围层，夹在底色和内容之间）。 */
    private static ParticleView findParticle(Activity a) {
        return findParticle(a.getWindow().getDecorView());
    }

    private static ParticleView findParticle(View v) {
        if (v instanceof ParticleView) return (ParticleView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ParticleView r = findParticle(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static int[] decorLoc(Activity a) {
        int[] p = new int[2];
        try { a.getWindow().getDecorView().getLocationOnScreen(p); } catch (Throwable ignored) {}
        return p;
    }

    /** 把列表页整屏画成位图（源卡与粒子层此时已被隐藏，原位是空的）。 */
    private static Bitmap captureBackdrop(Activity a) {
        try {
            View decor = a.getWindow().getDecorView();
            int w = decor.getWidth(), h = decor.getHeight();
            if (w <= 0 || h <= 0) return null;
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            decor.draw(new Canvas(bmp));
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 整屏位图压成 JPEG 存着（省内存），出场时再解码铺回去。 */
    private static byte[] jpeg(Bitmap bmp) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 78, out);
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 当前铺着的空位截图（保证同一时刻只有一份）。 */
    private static java.lang.ref.WeakReference<android.widget.ImageView> heroBackRef;

    /** 正在跑的续接动画：入场没播完就点返回时先取消，免得两套动画抢同一张卡。 */
    private static ValueAnimator heroAnim;

    /** 摘掉空位截图（退出完成时调用）。 */
    public static void clearBackdrop() {
        try {
            android.widget.ImageView iv = heroBackRef == null ? null : heroBackRef.get();
            if (iv != null && iv.getParent() instanceof ViewGroup) {
                ((ViewGroup) iv.getParent()).removeView(iv);
            }
        } catch (Throwable ignored) {}
        heroBackRef = null;
    }

    /**
     * 把“空位版列表截图”作为淡变层挂到页面宿主最底层（底色之上、粒子与内容之下）。
     * 铺满宿主、初始 alpha=0；进场淡出成详情页、退场淡入回列表。
     * 窗口与宿主底色全程不透明，所以首帧即使还没画完也不会露出透明窗口（黑屏）。
     */
    private static android.widget.ImageView attachBackdrop(Activity a, View host, Intent it) {
        clearBackdrop();
        byte[] raw = heroBackdrop;
        if (!(host instanceof ViewGroup) || raw == null) return null;
        try {
            Bitmap back = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (back == null) return null;
            android.widget.ImageView iv = new android.widget.ImageView(a);
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
            iv.setImageBitmap(back);
            iv.setAlpha(0);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT);
            ((ViewGroup) host).addView(iv, 0, lp);
            heroBackRef = new java.lang.ref.WeakReference<>(iv);
            return iv;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 读卡片“没有位移时”的屏幕左上角 + 自身尺寸：把当前 translation 减回去，
     * 所以动画中途布局变了（inset 晚到、标题异步换高）也能算对终点。
     */
    private static void readBox(View card, float[] box) {
        int[] loc = new int[2];
        card.getLocationOnScreen(loc);
        box[0] = loc[0] - card.getTranslationX();
        box[1] = loc[1] - card.getTranslationY();
        box[2] = card.getWidth();
        box[3] = card.getHeight();
    }

    /**
     * 详情页：头卡从列表卡的矩形长到自己的位置。
     * 首帧 = 空位列表截图（铺满、不透明）+ 源位置上的头卡，所以不会先在目标位置闪一帧；
     * 终点不取 preDraw 快照，而是等一帧后按真实布局读，并在动画期间跟随布局变化重算。
     */
    @Deprecated
    public static void heroEnter(final Activity a, final View card, final View pageHost,
                                 final java.util.List<View> fades) {
        if (!heroLaunch(a) || card == null) return;
        final Bitmap shot = heroShot;
        if (shot == null) return;
        final Intent it = a.getIntent();
        final int sx = it.getIntExtra(EXTRA_X, 0);
        final int sy = it.getIntExtra(EXTRA_Y, 0);
        final int sw = it.getIntExtra(EXTRA_W, 0);
        final int sh = it.getIntExtra(EXTRA_H, 0);
        if (sw <= 0 || sh <= 0) return;
        final android.widget.ImageView back = attachBackdrop(a, pageHost, it);
        if (back != null) back.setAlpha(255);      // 首帧就铺满整屏列表，窗口透明不了也就黑不了
        if (fades != null) for (int i = 0; i < fades.size(); i++) {
            if (fades.get(i) != null) fades.get(i).setAlpha(0f);
        }
        card.setVisibility(View.INVISIBLE);        // 摆好之前不画，避免先在目标位置闪一帧
        card.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                card.getViewTreeObserver().removeOnPreDrawListener(this);
                // 再等一帧：inset / 字体 / 图标 / 二次 layout 全部落地，终点才是真实布局
                card.post(new Runnable() {
                    @Override public void run() { start(); }
                });
                return true;
            }

            private void start() {
                if (!card.isAttachedToWindow() || a.isFinishing()) return;
                final float[] box = new float[4];
                readBox(card, box);
                if (box[2] <= 0 || box[3] <= 0) { card.setVisibility(View.VISIBLE); return; }
                if (card instanceof ViewGroup) ((ViewGroup) card).setClipChildren(false);
                unclip(card);
                card.setPivotX(0f);
                card.setPivotY(0f);
                final BitmapDrawable fg = new BitmapDrawable(a.getResources(), shot);
                fg.setGravity(Gravity.FILL);
                fg.setAlpha(255);                  // 第一帧实心，不半透明
                card.setForeground(fg);
                setChildrenAlpha(card, 0f);

                // 起点：源矩形（p=0）
                float fw0 = box[2], fh0 = box[3];
                float s0x = sw / fw0, s0y = sh / fh0;
                card.setScaleX(s0x);
                card.setScaleY(s0y);
                card.setTranslationX(sx - box[0]);
                card.setTranslationY(sy - box[1]);
                card.setVisibility(View.VISIBLE);

                final ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
                heroAnim = an;
                an.setDuration(HERO_MS);
                an.setInterpolator(new DecelerateInterpolator(1.4f));
                // 动画期间布局若再变（inset 晚到、顶栏换高），下一帧就用新终点继续插值，不重启、不跳
                final View.OnLayoutChangeListener olcl = new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                         int ol, int ot, int or2, int ob) {
                        readBox(card, box);
                    }
                };
                card.addOnLayoutChangeListener(olcl);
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
                        // 卡面与内容在 0→70% 之间全程交叉叠化，中途没有某一帧突变
                        float k = part(p, 0f, 0.7f);
                        fg.setAlpha(alpha(255, 1f - k));
                        setChildrenAlpha(card, k);
                        if (back != null) back.setAlpha(alpha(255, 1f - k));
                        if (fades != null) for (int i = 0; i < fades.size(); i++) {
                            if (fades.get(i) != null) fades.get(i).setAlpha(k);
                        }
                    }
                });
                an.addListener(new android.animation.AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(android.animation.Animator animation) {
                        if (heroAnim == animation) heroAnim = null;
                        card.removeOnLayoutChangeListener(olcl);
                        // 结束帧无动画对齐：translation/scale 归零就是目标页自己量出来的真实位置
                        card.setScaleX(1f);
                        card.setScaleY(1f);
                        card.setTranslationX(0f);
                        card.setTranslationY(0f);
                        card.setForeground(null);
                        card.setClipToOutline(false);
                        setChildrenAlpha(card, 1f);
                        if (back != null) back.setAlpha(0);
                        if (fades != null) for (int i = 0; i < fades.size(); i++) {
                            if (fades.get(i) != null) fades.get(i).setAlpha(1f);
                        }
                    }
                });
                an.start();
            }
        });
    }

    /**
     * 返回：头卡实心缩回列表卡的矩形，空位截图淡入（列表从底下浮出来），其余内容淡出。
     * 动画结束再执行 then（真正 finish）。
     */
    @Deprecated
    public static boolean heroExit(final Activity a, final View card, final View pageHost,
                                   final java.util.List<View> alsoFade, final Runnable then) {
        if (!heroLaunch(a) || card == null) return false;
        // 入场还没播完就返回：先停掉入场动画，否则两套动画会抢同一张卡的 scale/translation
        if (heroAnim != null) { heroAnim.cancel(); heroAnim = null; }
        final Intent it = a.getIntent();
        final int sx = it.getIntExtra(EXTRA_X, 0), sy = it.getIntExtra(EXTRA_Y, 0);
        final int sw = it.getIntExtra(EXTRA_W, 0), sh = it.getIntExtra(EXTRA_H, 0);
        if (sw <= 0 || sh <= 0) return false;
        final float[] box = new float[4];
        readBox(card, box);
        if (box[2] <= 0 || box[3] <= 0) return false;
        final float toSx = sw / box[2], toSy = sh / box[3];
        final float toTx = sx - box[0], toTy = sy - box[1];
        final BitmapDrawable fg = heroShot == null ? null
                : new BitmapDrawable(a.getResources(), heroShot);
        if (fg != null) {
            fg.setGravity(Gravity.FILL);
            fg.setAlpha(0);
            card.setForeground(fg);
        }
        // 空位版列表截图淡入：列表是从底下浮出来的，窗口和底色始终不透明
        final android.widget.ImageView back = attachBackdrop(a, pageHost, it);
        if (back != null) back.setAlpha(0);
        final java.util.List<View> fades = new java.util.ArrayList<>();
        if (alsoFade != null) fades.addAll(alsoFade);
        try { card.setClipToOutline(true); } catch (Throwable ignored) {}
        card.setPivotX(0f);
        card.setPivotY(0f);

        ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
        heroAnim = an;
        an.setDuration(HERO_BACK_MS);
        an.setInterpolator(new DecelerateInterpolator(1.5f));
        an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                float p = (Float) v.getAnimatedValue();
                card.setScaleX(1f + (toSx - 1f) * p);
                card.setScaleY(1f + (toSy - 1f) * p);
                card.setTranslationX(toTx * p);
                card.setTranslationY(toTy * p);
                // 卡面与内容在 30%→100% 之间交叉叠化（不再挤在最后 6%，看不到突变）
                float k = part(p, 0.3f, 1f);
                if (fg != null) fg.setAlpha(alpha(255, k));
                setChildrenAlpha(card, 1f - k);
                if (back != null) back.setAlpha(alpha(255, part(p, 0f, 0.5f)));
                float a2 = 1f - part(p, 0f, 0.6f);
                for (int i = 0; i < fades.size(); i++) {
                    View v2 = fades.get(i);
                    if (v2 != null) v2.setAlpha(a2);
                }
            }
        });
        an.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (heroAnim == animation) heroAnim = null;
                heroShot = null;
                heroBackdrop = null;
                if (then != null) then.run();
            }
        });
        an.start();
        return true;
    }

    /** 头卡从父容器里缩放时不能被裁掉（父级三层都关掉裁剪）。 */
    private static void unclip(View v) {
        for (int i = 0; i < 3; i++) {
            if (!(v.getParent() instanceof ViewGroup)) return;
            ViewGroup p = (ViewGroup) v.getParent();
            p.setClipChildren(false);
            p.setClipToPadding(false);
            v = p;
        }
    }

    private static void setChildrenAlpha(View v, float alpha) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setAlpha(alpha);
    }

    /** 0..1 的线性映射：p<=from 返回 0，p>=to 返回 1。 */
    private static float part(float p, float from, float to) {
        if (p <= from) return 0f;
        if (p >= to) return 1f;
        return (p - from) / (to - from);
    }

    private static int alpha(int max, float k) {
        int v = Math.round(max * Math.max(0f, Math.min(1f, k)));
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    public static void enter(Activity a) {
        if (slide(a)) return;   // v6.3 样式：交给系统默认动画
        // 叠化：进来的页面在上面渐显，被盖住的页面原地不动 —— 不像 fade_in/out 那样两边
        // 同时变淡、中间露出一帧底色。
        a.overridePendingTransition(or(a, "cross_in", android.R.anim.fade_in),
                or(a, "cross_hold", 0));
    }

    public static void exit(Activity a) {
        if (slide(a)) return;   // v6.3 样式
        a.overridePendingTransition(or(a, "cross_hold", 0),
                or(a, "cross_out", android.R.anim.fade_out));
    }

    /** 工程没有 R（aapt2 只链接），按资源名取 id；取不到就退回系统动画。 */
    private static int or(Activity a, String name, int fallback) {
        int id = id(a, name);
        return id != 0 ? id : fallback;
    }
}
