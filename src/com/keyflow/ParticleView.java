package com.keyflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;

/**
 * 背景粒子层：一层轻飘飘的小光点，像雪花一样慢慢往下落、左右轻摆，自己明暗呼吸。
 * 参数都在设置-外观-背景粒子里调（开关 / 颜色 / 密集程度），这里只负责画。
 * 默认压得很淡（不挡字、不抢眼），停下来看才注意到。
 */
public class ParticleView extends View {

    public static final int DEF_DENSITY = 38;
    private static final int MAX = 96;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] xs = new float[MAX];
    private final float[] ys = new float[MAX];
    private final float[] rs = new float[MAX];
    private final float[] vxs = new float[MAX];
    private final float[] vys = new float[MAX];
    private final float[] phs = new float[MAX];
    private final float[] sps = new float[MAX];

    private int count;
    private int tint = 0xFF518BFF;
    private float baseAlpha = 0.20f;
    private boolean running;
    private long lastMs;

    public ParticleView(Context c) {
        super(c);
        setWillNotDraw(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        reload();
    }

    // ---------------- 配置 ----------------

    public static boolean enabled(Context c) {
        return Cfg.sp(c).getBoolean("particle_on", true);
    }

    public static void setEnabled(Context c, boolean on) {
        Cfg.setBool(c, "particle_on", on);
    }

    /** 0 表示跟随主题色。 */
    public static int color(Context c) {
        return Cfg.sp(c).getInt("particle_color", 0);
    }

    public static void setColor(Context c, int color) {
        Cfg.setInt(c, "particle_color", color);
    }

    public static int density(Context c) {
        int d = Cfg.sp(c).getInt("particle_density", DEF_DENSITY);
        return Math.max(0, Math.min(100, d));
    }

    public static void setDensity(Context c, int d) {
        Cfg.setInt(c, "particle_density", Math.max(0, Math.min(100, d)));
    }

    public static int resolveColor(Context c) {
        int col = color(c);
        if (col == 0) col = Cfg.accent(c) == 0 ? 0xFF518BFF : Cfg.accent(c);
        return col;
    }

    /** 密度换算成粒子个数：0 个 ~ 很密，但上限压住，避免满屏噪点。 */
    public static int countFor(int density) {
        return Math.round(4 + Math.max(0, Math.min(100, density)) * 0.44f);
    }

    /** 重新读设置：颜色、密度变了立刻生效（不重置已有粒子位置，切换时不会闪一下）。 */
    public void reload() {
        Context c = getContext();
        tint = resolveColor(c);
        int want = countFor(density(c));
        if (want != count) {
            count = want;
            reseed(0, count);
        }
        invalidate();
    }

    // ---------------- 粒子 ----------------

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private void reseed(int from, int to) {
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        for (int i = Math.max(0, from); i < Math.min(MAX, to); i++) {
            xs[i] = (float) Math.random() * w;
            ys[i] = (float) Math.random() * h;
            rs[i] = dp(1.1f + (float) Math.random() * 3.9f);
            vxs[i] = (float) (Math.random() - 0.5) * dp(6);
            vys[i] = dp(5 + (float) Math.random() * 13);
            phs[i] = (float) (Math.random() * Math.PI * 2);
            sps[i] = 0.5f + (float) Math.random() * 0.7f;
        }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        reseed(0, count);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        lastMs = 0;
        postInvalidateOnAnimation();
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        running = v == VISIBLE;
        if (running) {
            lastMs = 0;
            postInvalidateOnAnimation();
        } else {
            removeCallbacks(tick);
        }
    }

    @Override protected void onVisibilityChanged(View changed, int v) {
        super.onVisibilityChanged(changed, v);
        running = v == VISIBLE;
        if (running) {
            lastMs = 0;
            postInvalidateOnAnimation();
        } else {
            removeCallbacks(tick);
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
        }
    };

    @Override protected void onDraw(Canvas canvas) {
        if (count <= 0) return;
        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastMs == 0 ? 0.016f : (now - lastMs) / 1000f;
        lastMs = now;
        if (dt > 0.06f) dt = 0.06f;

        int w = getWidth();
        int h = getHeight();
        float fadeEdge = dp(70);
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);

        for (int i = 0; i < count; i++) {
            // 往下落 + 左右像雪花一样轻轻打摆
            ys[i] += vys[i] * dt;
            xs[i] += (vxs[i] + (float) Math.sin(phs[i]) * dp(7)) * dt;
            phs[i] += sps[i] * dt;

            // 落到屏幕外就从上面重新飘下来；左右飘出去也拉回来
            if (ys[i] > h + rs[i] * 4 || xs[i] < -rs[i] * 8 || xs[i] > w + rs[i] * 8) {
                xs[i] = (float) Math.random() * w;
                ys[i] = -rs[i] * 3 - (float) Math.random() * dp(60);
                vxs[i] = (float) (Math.random() - 0.5) * dp(6);
                vys[i] = dp(5 + (float) Math.random() * 13);
                rs[i] = dp(1.1f + (float) Math.random() * 3.9f);
                phs[i] = (float) (Math.random() * Math.PI * 2);
            }

            // 亮度：呼吸 + 靠近上下边缘淡出，避免边缘一刀切
            float pulse = 0.40f + 0.60f * (0.5f + 0.5f * (float) Math.sin(phs[i]));
            float edge = 1f;
            if (ys[i] < fadeEdge) edge = Math.max(0f, ys[i] / fadeEdge);
            if (ys[i] > h - fadeEdge) edge = Math.min(edge, Math.max(0f, (h - ys[i]) / fadeEdge));
            float a = baseAlpha * pulse * edge;
            if (a <= 0.004f) continue;
            soft(canvas, xs[i], ys[i], rs[i], a);
        }

        if (running && isShown()) {
            removeCallbacks(tick);
            postOnAnimationDelayed(tick, 28);
        }
    }

    /** 三层同心圆叠出柔边，比 BlurMaskFilter 便宜，硬件加速下也正常。 */
    private void soft(Canvas canvas, float x, float y, float r, float a) {
        p.setColor(tint);
        p.setAlpha((int) (255 * a * 0.30f));
        canvas.drawCircle(x, y, r * 1.45f, p);
        p.setAlpha((int) (255 * a * 0.62f));
        canvas.drawCircle(x, y, r * 1.02f, p);
        p.setAlpha((int) (255 * a));
        canvas.drawCircle(x, y, r * 0.62f, p);
    }

    /**
     * 粒子层盖在内容之上（不拦触摸），像浮在页面上的一层灰；
     * 压在内容下面的话，卡片是不透明的白，粒子基本看不见。
     */
    public static void attach(ViewGroup root) {
        if (!enabled(root.getContext())) return;
        ParticleView v = new ParticleView(root.getContext());
        v.setClickable(false);
        v.setFocusable(false);
        root.addView(v, new ViewGroup.LayoutParams(-1, -1));
    }
}
