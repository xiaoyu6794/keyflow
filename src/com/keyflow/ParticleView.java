package com.keyflow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;

/**
 * 背景粒子层：安静的三层飘雪。
 *
 * 总开关亮暗共用（particle_on）；颜色/密度/大小/速度亮暗各存一套，
 * 渲染时按当前主题读对应那套。
 *
 * 性能：固定 72 个预分配数组 + 3 张 64px 柔边贴图（只在换色/换主题时重建），
 * 帧内只 drawBitmap，零 new、无 Shader 重建、无实时模糊；页面不可见即停帧。
 */
public class ParticleView extends View {

    public static final int DEF_DENSITY_DARK = 100;
    public static final int DEF_DENSITY_LIGHT = 100;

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
    private final float[] rNow = new float[NMAX];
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
    private boolean tintDark;
    private boolean running;
    private long lastMs;
    /**
     * 这一层用哪套参数画（亮/暗），在 reload 时定死。
     * 以前 drawSnow 每帧现读 Ui.dark：一亮暗一翻，旧页面的雪速度/大小立刻换一套，
     * 而位置是「绝对时间 × 速度」的模运算 —— 速度一变整屏雪瞬间重排，
     * 看起来就是「点一下开关，背景粒子闪了一下」。
     */
    private boolean pdark;
    private float kSpeed = 1f;
    private float sizeF = 1f;

    public ParticleView(Context c) {
        super(c);
        setWillNotDraw(false);
        for (int i = 0; i < NMAX; i++) dst[i] = new RectF();
        tintDark = Ui.dark;
        reload();
    }

    // ================= 配置（亮暗各一套） =================

    private static String key(String base, boolean dark) {
        return base + (dark ? "_dark" : "_light");
    }

    /** 总开关：亮暗共用。 */
    public static boolean enabled(Context c) {
        return Cfg.sp(c).getBoolean("particle_on", true);
    }

    public static void setEnabled(Context c, boolean on) {
        Cfg.setBool(c, "particle_on", on);
    }

    /** 该模式的出厂默认色；暗色默认是 0（跟随主题）。 */
    public static int defColor(boolean dark) {
        return dark ? 0 : 0xFF1067FF;
    }

    public static int color(Context c, boolean dark) {
        return Cfg.sp(c).getInt(key("particle_color", dark), defColor(dark));
    }

    public static void setColor(Context c, boolean dark, int color) {
        Cfg.setInt(c, key("particle_color", dark), color);
    }

    public static int density(Context c, boolean dark) {
        int def = dark ? DEF_DENSITY_DARK : DEF_DENSITY_LIGHT;
        int d = Cfg.sp(c).getInt(key("particle_density", dark), def);
        return Math.max(0, Math.min(100, d));
    }

    public static void setDensity(Context c, boolean dark, int d) {
        Cfg.setInt(c, key("particle_density", dark), Math.max(0, Math.min(100, d)));
    }

    public static int sizeScale(Context c, boolean dark) {
        int def = dark ? 161 : 190;
        int v = Cfg.sp(c).getInt(key("particle_size", dark), def);
        return Math.max(40, Math.min(200, v));
    }

    public static void setSizeScale(Context c, boolean dark, int v) {
        Cfg.setInt(c, key("particle_size", dark), Math.max(40, Math.min(200, v)));
    }

    public static int speed(Context c, boolean dark) {
        int v = Cfg.sp(c).getInt(key("particle_speed", dark), 100);
        return Math.max(30, Math.min(250, v));
    }

    public static void setSpeed(Context c, boolean dark, int v) {
        Cfg.setInt(c, key("particle_speed", dark), Math.max(30, Math.min(250, v)));
    }

    public static int resolveColor(Context c, boolean dark) {
        int col = color(c, dark);
        if (col != 0) return col;
        // 暗底：暖白微冷；亮底：低饱和冷灰蓝（纯白会隐身）
        return dark ? 0xFFF9FFFD : 0xFF8E96B8;
    }

    public static int countFor(int density) {
        return Math.max(6, Math.min(NMAX, Math.round(6 + density * 0.66f)));
    }

    /** 把当前模式整套参数复制到另一个模式。 */
    public static void copyTo(Context c, boolean from, boolean to) {
        Cfg.setInt(c, key("particle_color", to), color(c, from));
        Cfg.setInt(c, key("particle_density", to), density(c, from));
        Cfg.setInt(c, key("particle_size", to), sizeScale(c, from));
        Cfg.setInt(c, key("particle_speed", to), speed(c, from));
    }

    /** 只恢复当前模式的默认值（不动另一套、不动总开关）。 */
    public static void resetMode(Context c, boolean dark) {
        Cfg.setInt(c, key("particle_color", dark), defColor(dark));
        Cfg.setInt(c, key("particle_density", dark), dark ? DEF_DENSITY_DARK : DEF_DENSITY_LIGHT);
        Cfg.setInt(c, key("particle_size", dark), dark ? 161 : 190);
        Cfg.setInt(c, key("particle_speed", dark), dark ? 100 : 147);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // ================= 生命周期 =================

    /** 读一次设置：颜色/主题变化重建贴图，密度变化补粒子。 */
    public void reload() {
        boolean dark = Ui.dark;
        pdark = dark;
        kSpeed = speed(getContext(), dark) / 100f;
        sizeF = sizeScale(getContext(), dark) / 100f;
        int col = resolveColor(getContext(), dark);
        if (col != tint || dark != tintDark || dots[0] == null) {
            tint = col;
            tintDark = dark;
            buildDots();
            dotPaint.setXfermode(dark ? new PorterDuffXfermode(PorterDuff.Mode.SCREEN) : null);
        }
        int want = Math.min(NMAX, countFor(density(getContext(), dark)));
        if (want > count) { seed(count, want); count = want; }
        else if (want < count) count = want;
        applySize();
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /** 三张柔边圆点贴图（按景深分开），随主题/颜色重建。 */
    private void buildDots() {
        int size = 64;
        for (int t = 0; t < 3; t++) {
            Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = size / 2f;
            int mid = tintDark ? 175 : 165;
            float midStop = tintDark ? 0.42f : 0.28f;
            RadialGradient g = new RadialGradient(cx, cx, cx,
                    new int[]{withAlpha(tint, 255), withAlpha(tint, mid), withAlpha(tint, 0)},
                    new float[]{0f, midStop, 1f}, Shader.TileMode.CLAMP);
            pt.setShader(g);
            cv.drawCircle(cx, cx, cx, pt);
            dots[t] = bm;
        }
    }

    /** 按索引+盐取 0..1 的稳定随机数：同一份配置在任何页面、任何时刻都得到同一批粒子。 */
    private static float rnd(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0x7fffffff) / (float) 0x7fffffff;
    }

    private void seed(int from, int to) {
        boolean dark = pdark;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        for (int i = Math.max(0, from); i < Math.min(NMAX, to); i++) {
            float q = (float) i / Math.max(1, NMAX);
            int l = q < 0.40f ? 0 : (q < 0.75f ? 1 : 2);
            layer[i] = l;
            float[][] rTbl = dark ? R_DARK : R_LIGHT;
            rBase[i] = dp(rTbl[l][0] + (float) rnd(i, 1) * (rTbl[l][1] - rTbl[l][0]));
            float[][] aTbl = dark ? A_DARK : A_LIGHT;
            a[i] = aTbl[l][0] + (float) rnd(i, 2) * (aTbl[l][1] - aTbl[l][0]);
            if (!dark && a[i] > A_LIGHT_MAX) a[i] = A_LIGHT_MAX;
            amp[i] = dp(AMP[l][0] + (float) rnd(i, 3) * (AMP[l][1] - AMP[l][0]));
            frq[i] = FRQ[l][0] + (float) rnd(i, 4) * (FRQ[l][1] - FRQ[l][0]);
            vy[i] = dp(V_RANGE[l][0] + (float) rnd(i, 5) * (V_RANGE[l][1] - V_RANGE[l][0]));
            wind[i] = (float) (rnd(i, 6) - 0.5) * dp(4);
            bx[i] = (float) rnd(i, 7) * w;
            y[i] = (float) rnd(i, 9) * h;
            ph[i] = (float) (rnd(i, 8) * Math.PI * 2);
        }
        applySize();
    }

    private void applySize() {
        float f = sizeF;
        for (int i = 0; i < count; i++) rNow[i] = rBase[i] * f;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (count == 0) count = Math.min(NMAX, countFor(density(getContext(), Ui.dark)));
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

    // ================= 帧更新 + 绘制 =================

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
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        float fadeEdge = dp(60);
        // 图案锚定在屏幕坐标上：视图各自的内边距/落位不同也不会让两页的雪错位
        float kSpeed = this.kSpeed;
        int[] org = new int[2];
        getLocationOnScreen(org);
        float ox = org[0], oy = org[1];
        // 位置是“开机的绝对时间”的函数而不是逐帧累加：列表页和详情页各自一个粒子层，
        // 同一时刻画出来的图案完全一样，所以续接转场交接窗口时不会出现“换了一批雪”的闪烁。
        double t = android.os.SystemClock.uptimeMillis() / 1000.0;
        for (int i = 0; i < count; i++) {
            float rr = rNow[i];
            float pad = rr + dp(40);
            float span = h + pad * 2f;
            float yy = (float) ((y[i] + vy[i] * kSpeed * t) % span);
            if (yy < 0) yy += span;
            yy -= pad;
            float pip = (float) (ph[i] + frq[i] * (0.4f + 0.6f * kSpeed) * t);
            float x = bx[i] + (float) Math.sin(pip) * amp[i]
                    + (float) Math.sin((float) (t * 0.35) + ph[i]) * dp(3) * kSpeed;
            float breathe = 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(pip * 0.9f));
            float edge = 1f;
            if (yy < fadeEdge) edge = Math.max(0f, yy / fadeEdge);
            else if (yy > h - fadeEdge) edge = Math.max(0f, (h - yy) / fadeEdge);
            int alpha = (int) (255 * a[i] * breathe * edge);
            if (alpha <= 4) continue;

            dotPaint.setAlpha(alpha);
            RectF d = dst[i];
            d.set(x - ox - rr, yy - oy - rr, x - ox + rr, yy - oy + rr);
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
