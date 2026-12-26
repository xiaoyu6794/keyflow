package com.keyflow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;

/**
 * 背景粒子层：安静的三层飘雪。
 *
 * 亮/暗两套配置完全独立（开关、颜色、密度、大小、速度各存一份），
 * 切换主题读的是另一套键，互不影响。
 *
 * 性能：固定 72 个预分配数组 + 3 张 64px 柔边贴图（只在换色/换主题时重建），
 * 帧内只 drawBitmap，零 new、无 Shader 重建、无实时模糊；页面不可见即停帧。
 */
public class ParticleView extends View {

    public static final int DEF_DENSITY = 38;
    private static final int NMAX = 72;

    private static final float[][] R_DARK  = {{1.0f, 1.9f}, {2.0f, 3.0f}, {3.1f, 4.3f}};
    private static final float[][] R_LIGHT = {{1.0f, 1.5f}, {2.0f, 2.5f}, {3.0f, 4.0f}};
    private static final float[][] V_RANGE = {{7f, 13f}, {13f, 21f}, {21f, 32f}};
    private static final float[][] A_DARK  = {{0.22f, 0.34f}, {0.36f, 0.50f}, {0.52f, 0.68f}};
    private static final float[][] A_LIGHT = {{0.08f, 0.12f}, {0.14f, 0.20f}, {0.20f, 0.28f}};
    private static final float A_LIGHT_MAX = 0.32f;
    private static final float[][] AMP     = {{2.5f, 5f}, {5f, 10f}, {9f, 17f}};
    private static final float[][] FRQ     = {{0.5f, 1.0f}, {0.7f, 1.3f}, {0.9f, 1.6f}};

    private final int[] layer = new int[NMAX];
    private final float[] bx = new float[NMAX];
    private final float[] y = new float[NMAX];
    private final float[] rBase = new float[NMAX];
    private final float[] r = new float[NMAX];
    private final float[] a = new float[NMAX];
    private final float[] vy = new float[NMAX];
    private final float[] amp = new float[NMAX];
    private final float[] frq = new float[NMAX];
    private final float[] ph = new float[NMAX];
    private final float[] wind = new float[NMAX];
    private final RectF[] dst = new RectF[NMAX];

    private final Bitmap[] dots = new Bitmap[3];
    private final Paint dotPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private int count;
    private int tint;
    private boolean running;
    private boolean darkTheme;
    private long lastMs;

    public ParticleView(Context c) {
        super(c);
        setWillNotDraw(false);
        darkTheme = Ui.dark;
        for (int i = 0; i < NMAX; i++) dst[i] = new RectF();
        reload();
    }

    // ---------------- 配置（亮/暗各一套键） ----------------

    private static String k(Context c, String base) {
        return base + (Ui.dark ? "_dark" : "_light");
    }

    /** 亮色默认关，暗色默认开。 */
    public static boolean enabled(Context c) {
        return Cfg.sp(c).getBoolean(k(c, "particle_on"), Ui.dark);
    }

    public static void setEnabled(Context c, boolean on) {
        Cfg.setBool(c, k(c, "particle_on"), on);
    }

    public static int color(Context c) {
        return Cfg.sp(c).getInt(k(c, "particle_color"), 0);
    }

    public static void setColor(Context c, int color) {
        Cfg.setInt(c, k(c, "particle_color"), color);
    }

    public static int density(Context c) {
        int def = Ui.dark ? 100 : DEF_DENSITY;
        int d = Cfg.sp(c).getInt(k(c, "particle_density"), def);
        return Math.max(0, Math.min(100, d));
    }

    public static void setDensity(Context c, int d) {
        Cfg.setInt(c, k(c, "particle_density"), Math.max(0, Math.min(100, d)));
    }

    public static int sizeScale(Context c) {
        int def = Ui.dark ? 161 : 100;
        int v = Cfg.sp(c).getInt(k(c, "particle_size"), def);
        return Math.max(40, Math.min(200, v));
    }

    public static void setSizeScale(Context c, int v) {
        Cfg.setInt(c, k(c, "particle_size"), Math.max(40, Math.min(200, v)));
    }

    public static int speed(Context c) {
        int v = Cfg.sp(c).getInt(k(c, "particle_speed"), 100);
        return Math.max(30, Math.min(250, v));
    }

    public static void setSpeed(Context c, int v) {
        Cfg.setInt(c, k(c, "particle_speed"), Math.max(30, Math.min(250, v)));
    }

    /** 恢复当前模式的默认值（不动另一套）。 */
    public static void resetCurrent(Context c) {
        setEnabled(c, Ui.dark);
        setColor(c, 0);
        setDensity(c, Ui.dark ? 100 : DEF_DENSITY);
        setSizeScale(c, Ui.dark ? 161 : 100);
        setSpeed(c, 100);
    }

    public static int resolveColor(Context c) {
        int col = color(c);
        if (col != 0) return col;
        // 暗底：暖白微冷 #F9FFFD；亮底：低饱和冷灰蓝，避免纯白隐身
        return Ui.dark ? 0xFFF9FFFD : 0xFF8E96B8;
    }

    public static int countFor(int density) {
        return Math.max(6, Math.min(NMAX, Math.round(6 + density * 0.66f)));
    }

    /** 读一次设置：换主题/换颜色重建贴图，密度变化补粒子；速度在帧里现取。 */
    public void reload() {
        boolean themeChanged = darkTheme != Ui.dark;
        darkTheme = Ui.dark;
        int col = resolveColor(getContext());
        if (col != tint || themeChanged) {
            tint = col;
            buildDots();
            dotPaint.setXfermode(null);
            seed(0, Math.max(count, countFor(density(getContext()))));
        }
        int want = Math.min(NMAX, countFor(density(getContext())));
        if (want > count) { seed(count, want); count = want; }
        else if (want < count) count = want;
        applySize();
        invalidate();
    }

    // ---------------- 初始化 ----------------

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** 三张柔边圆点贴图（按景深分开），随主题/颜色重建。 */
    private void buildDots() {
        int size = 64;
        for (int t = 0; t < 3; t++) {
            Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = size / 2f;
            int mid = darkTheme ? 175 : 165;
            float[] stops = darkTheme ? new float[]{0f, 0.42f, 1f} : new float[]{0f, 0.28f, 1f};
            RadialGradient g = new RadialGradient(cx, cx, cx,
                    new int[]{withAlpha(tint, 255), withAlpha(tint, mid), withAlpha(tint, 0)},
                    stops, Shader.TileMode.CLAMP);
            pt.setShader(g);
            cv.drawCircle(cx, cx, cx, pt);
            dots[t] = bm;
        }
    }

    private void seed(int from, int to) {
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        for (int i = Math.max(0, from); i < Math.min(NMAX, to); i++) {
            float q = (float) i / Math.max(1, NMAX);
            int l = q < 0.40f ? 0 : (q < 0.75f ? 1 : 2);
            layer[i] = l;
            float[][] rTbl = darkTheme ? R_DARK : R_LIGHT;
            rBase[i] = dp(rTbl[l][0] + (float) Math.random() * (rTbl[l][1] - rTbl[l][0]));
            float[][] aTbl = darkTheme ? A_DARK : A_LIGHT;
            a[i] = aTbl[l][0] + (float) Math.random() * (aTbl[l][1] - aTbl[l][0]);
            if (!darkTheme && a[i] > A_LIGHT_MAX) a[i] = A_LIGHT_MAX;
            amp[i] = dp(AMP[l][0] + (float) Math.random() * (AMP[l][1] - AMP[l][0]));
            frq[i] = FRQ[l][0] + (float) Math.random() * (FRQ[l][1] - FRQ[l][0]);
            vy[i] = dp(V_RANGE[l][0] + (float) Math.random() * (V_RANGE[l][1] - V_RANGE[l][0]));
            wind[i] = (float) (Math.random() - 0.5) * dp(4);
            bx[i] = (float) Math.random() * w;
            y[i] = (float) Math.random() * h;
            ph[i] = (float) (Math.random() * Math.PI * 2);
        }
        applySize();
    }

    private void applySize() {
        float f = sizeScale(getContext()) / 100f;
        for (int i = 0; i < count; i++) r[i] = rBase[i] * f;
    }

    // ---------------- 生命周期 ----------------

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (count == 0) count = Math.min(NMAX, countFor(density(getContext())));
        seed(0, count);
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
        if (running) { lastMs = 0; postInvalidateOnAnimation(); } else removeCallbacks(tick);
    }

    @Override protected void onVisibilityChanged(View changed, int v) {
        super.onVisibilityChanged(changed, v);
        running = v == VISIBLE;
        if (running) { lastMs = 0; postInvalidateOnAnimation(); } else removeCallbacks(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() { invalidate(); }
    };

    // ---------------- 帧更新 + 绘制 ----------------

    @Override protected void onDraw(Canvas canvas) {
        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastMs == 0 ? 0.016f : (now - lastMs) / 1000f;
        lastMs = now;
        if (dt > 0.06f) dt = 0.06f;
        drawSnow(canvas, dt);
        if (running && isShown()) {
            removeCallbacks(tick);
            postOnAnimationDelayed(tick, 28);
        }
    }

    private void drawSnow(Canvas canvas, float dt) {
        if (count <= 0) return;
        int w = getWidth();
        int h = getHeight();
        float fadeEdge = dp(60);
        float kSpeed = speed(getContext()) / 100f;

        for (int i = 0; i < count; i++) {
            y[i] += vy[i] * kSpeed * dt;
            ph[i] += frq[i] * (0.4f + 0.6f * kSpeed) * dt;
            bx[i] += wind[i] * kSpeed * dt;

            if (y[i] - r[i] > h) {
                bx[i] = (float) Math.random() * w;
                y[i] = -r[i] * 2 - (float) Math.random() * dp(40);
                ph[i] = (float) (Math.random() * Math.PI * 2);
            }

            float x = bx[i] + (float) Math.sin(ph[i]) * amp[i];
            float rr = r[i];
            float breathe = 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(ph[i] * 0.9f));
            float edge = 1f;
            if (y[i] < fadeEdge) edge = Math.max(0f, y[i] / fadeEdge);
            else if (y[i] > h - fadeEdge) edge = Math.max(0f, (h - y[i]) / fadeEdge);
            int alpha = (int) (255 * a[i] * breathe * edge);
            if (alpha <= 4) continue;

            dotPaint.setAlpha(alpha);
            RectF d = dst[i];
            d.set(x - rr, y[i] - rr, x + rr, y[i] + rr);
            canvas.drawBitmap(dots[layer[i]], null, d, dotPaint);
        }
    }

    /** 粒子层垫在内容下面：卡片半透明，粒子透出一点轮廓；空白处完整可见。 */
    public static void attach(ViewGroup root) {
        if (!enabled(root.getContext())) return;
        ParticleView v = new ParticleView(root.getContext());
        v.setClickable(false);
        v.setFocusable(false);
        root.addView(v, 0, new ViewGroup.LayoutParams(-1, -1));
    }
}
