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
 * 背景粒子层。
 *
 * 配置：总开关共用（particle_on），其余（颜色/密度/大小/速度/样式/动画）亮暗各存一套，
 * 渲染时按当前主题读取对应那套。
 *
 * 性能：普通粒子 72、火箭 4、火花 96，全部固定预分配数组；贴图按「形状 × 颜色」预缓存，
 * 只在换色/换主题时重建；帧内只 drawBitmap，零 new、无 Shader 重建、无实时模糊；
 * 页面不可见即停帧。
 */
public class ParticleView extends View {

    public static final String SHAPE_DOT = "dot";
    public static final String SHAPE_FLAKE = "flake";
    public static final String SHAPE_GRAIN = "grain";
    public static final String SHAPE_FLUFF = "fluff";
    public static final String SHAPE_FIREWORK = "firework";

    public static final String ANIM_SNOW = "snow";
    public static final String ANIM_DUST = "dust";
    public static final String ANIM_BUBBLE = "bubble";
    public static final String ANIM_STAR = "star";

    public static final int DEF_DENSITY_DARK = 100;
    public static final int DEF_DENSITY_LIGHT = 38;

    private static final int NMAX = 72;
    private static final int RMAX = 4;
    private static final int SMAX = 96;

    private static final float[][] R_DARK  = {{1.0f, 1.9f}, {2.0f, 3.0f}, {3.1f, 4.3f}};
    private static final float[][] R_LIGHT = {{1.0f, 1.5f}, {2.0f, 2.5f}, {3.0f, 4.0f}};
    private static final float[][] V_RANGE = {{7f, 13f}, {13f, 21f}, {21f, 32f}};
    private static final float[][] A_DARK  = {{0.22f, 0.34f}, {0.36f, 0.50f}, {0.52f, 0.68f}};
    private static final float[][] A_LIGHT = {{0.08f, 0.12f}, {0.14f, 0.20f}, {0.20f, 0.28f}};
    private static final float A_LIGHT_MAX = 0.32f;
    private static final float[][] AMP     = {{2.5f, 5f}, {5f, 10f}, {9f, 17f}};
    private static final float[][] FRQ     = {{0.5f, 1.0f}, {0.7f, 1.3f}, {0.9f, 1.6f}};

    // ---- 普通粒子 ----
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
    private final float[] rot = new float[NMAX];
    private final float[] rotSp = new float[NMAX];
    private final RectF[] dst = new RectF[NMAX];

    // ---- 烟花 ----
    private final boolean[] rOn = new boolean[RMAX];
    private final float[] rX = new float[RMAX];
    private final float[] rY = new float[RMAX];
    private final float[] rVy = new float[RMAX];
    private final float[] rTarget = new float[RMAX];

    private final boolean[] sOn = new boolean[SMAX];
    private final float[] sX = new float[SMAX];
    private final float[] sY = new float[SMAX];
    private final float[] sVx = new float[SMAX];
    private final float[] sVy = new float[SMAX];
    private final float[] sLife = new float[SMAX];
    private final float[] sMax = new float[SMAX];
    private final float[] sRadio = new float[SMAX];

    // ---- 贴图 ----
    private Bitmap texDot, texFlake, texGrain, texFluff, texSpark;
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int count;
    private int tint;
    private boolean tintDark;
    private boolean running;
    private long lastMs;
    private float launchTimer;

    public ParticleView(Context c) {
        super(c);
        setWillNotDraw(false);
        for (int i = 0; i < NMAX; i++) dst[i] = new RectF();
        tintDark = Ui.dark;
        reload();
    }

    // ================= 配置 =================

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

    public static int color(Context c, boolean dark) {
        return Cfg.sp(c).getInt(key("particle_color", dark), 0);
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
        int def = dark ? 161 : 100;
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

    public static String shape(Context c, boolean dark) {
        String s = Cfg.sp(c).getString(key("particle_shape", dark), SHAPE_DOT);
        return s == null ? SHAPE_DOT : s;
    }

    public static void setShape(Context c, boolean dark, String s) {
        Cfg.setString(c, key("particle_shape", dark), s);
    }

    public static boolean isFirework(Context c, boolean dark) {
        return SHAPE_FIREWORK.equals(shape(c, dark));
    }

    public static String anim(Context c, boolean dark) {
        String s = Cfg.sp(c).getString(key("particle_anim", dark), ANIM_SNOW);
        if (s == null) return ANIM_SNOW;
        if (!ANIM_SNOW.equals(s) && !ANIM_DUST.equals(s) && !ANIM_BUBBLE.equals(s) && !ANIM_STAR.equals(s)) {
            return ANIM_SNOW;
        }
        return s;
    }

    public static void setAnim(Context c, boolean dark, String s) {
        Cfg.setString(c, key("particle_anim", dark), s);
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

    /** 把当前模式的整套参数复制到另一个模式。 */
    public static void copyTo(Context c, boolean from, boolean to) {
        Cfg.setInt(c, key("particle_color", to), color(c, from));
        Cfg.setInt(c, key("particle_density", to), density(c, from));
        Cfg.setInt(c, key("particle_size", to), sizeScale(c, from));
        Cfg.setInt(c, key("particle_speed", to), speed(c, from));
        Cfg.setString(c, key("particle_shape", to), shape(c, from));
        Cfg.setString(c, key("particle_anim", to), anim(c, from));
    }

    /** 只恢复当前模式的默认值（不动另一套、不动总开关）。 */
    public static void resetMode(Context c, boolean dark) {
        Cfg.setInt(c, key("particle_color", dark), 0);
        Cfg.setInt(c, key("particle_density", dark), dark ? DEF_DENSITY_DARK : DEF_DENSITY_LIGHT);
        Cfg.setInt(c, key("particle_size", dark), dark ? 161 : 100);
        Cfg.setInt(c, key("particle_speed", dark), 100);
        Cfg.setString(c, key("particle_shape", dark), SHAPE_DOT);
        Cfg.setString(c, key("particle_anim", dark), ANIM_SNOW);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // ================= 生命周期 =================

    /** 读一次设置：颜色/主题变化重建贴图，密度变化补粒子。 */
    public void reload() {
        boolean dark = Ui.dark;
        int col = resolveColor(getContext(), dark);
        if (col != tint || dark != tintDark || texDot == null) {
            tint = col;
            tintDark = dark;
            buildTextures();
            bmpPaint.setXfermode(dark ? new PorterDuffXfermode(PorterDuff.Mode.SCREEN) : null);
        }
        if (isFirework(getContext(), dark)) {
            count = 0;
            invalidate();
            return;
        }
        // 离开烟花：清掉残留火箭/火花
        for (int i = 0; i < RMAX; i++) rOn[i] = false;
        for (int i = 0; i < SMAX; i++) sOn[i] = false;

        int want = Math.min(NMAX, countFor(density(getContext(), dark)));
        if (want > count) { seed(count, want); count = want; }
        else if (want < count) count = want;
        applySize();
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private void buildTextures() {
        texDot = softCircle(64, tintDark ? 175 : 165, tintDark ? 0.42f : 0.28f);
        texSpark = softCircle(32, 210, 0.35f);
        texGrain = softEllipse(64, tintDark ? 170 : 160);
        texFluff = softCircle(64, 120, 0.30f);
        texFlake = flake(64);
    }

    /** 柔边圆点：中心稍实、边缘 alpha 平滑衰减到 0。 */
    private Bitmap softCircle(int size, int midAlpha, float midStop) {
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = size / 2f;
        RadialGradient g = new RadialGradient(cx, cx, cx,
                new int[]{withAlpha(tint, 255), withAlpha(tint, midAlpha), withAlpha(tint, 0)},
                new float[]{0f, midStop, 1f}, Shader.TileMode.CLAMP);
        pt.setShader(g);
        cv.drawCircle(cx, cx, cx, pt);
        return bm;
    }

    /** 雪粒：柔边小椭圆（略拉长，绘制时轻微旋转）。 */
    private Bitmap softEllipse(int size, int midAlpha) {
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = size / 2f;
        RadialGradient g = new RadialGradient(cx, cx, cx,
                new int[]{withAlpha(tint, 255), withAlpha(tint, midAlpha), withAlpha(tint, 0)},
                new float[]{0f, 0.34f, 1f}, Shader.TileMode.CLAMP);
        pt.setShader(g);
        cv.save();
        cv.scale(0.72f, 1f, cx, cx);
        cv.drawCircle(cx, cx, cx * 0.92f, pt);
        cv.restore();
        return bm;
    }

    /** 极简六瓣冰晶：三遍「粗淡→细实」描边得到柔边，不做细碎多瓣。 */
    private Bitmap flake(int size) {
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        float cx = size / 2f;
        float len = size * 0.34f;
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        float[][] passes = {{size * 0.10f, 0.30f}, {size * 0.065f, 0.45f}, {size * 0.035f, 0.90f}};
        for (int p = 0; p < passes.length; p++) {
            linePaint.setStrokeWidth(passes[p][0]);
            linePaint.setColor(withAlpha(tint, (int) (255 * passes[p][1])));
            for (int k = 0; k < 3; k++) {
                double ang = Math.toRadians(k * 60);
                float dx = (float) Math.cos(ang) * len;
                float dy = (float) Math.sin(ang) * len;
                cv.drawLine(cx - dx, cx - dy, cx + dx, cx + dy, linePaint);
                for (int s = -1; s <= 1; s += 2) {
                    float px = cx + dx * 0.55f;
                    float py = cx + dy * 0.55f;
                    double ba = Math.toRadians(k * 60 + s * 60);
                    float bx2 = (float) Math.cos(ba) * len * 0.34f;
                    float by2 = (float) Math.sin(ba) * len * 0.34f;
                    cv.drawLine(px, py, px + bx2, py + by2, linePaint);
                }
            }
        }
        linePaint.setStyle(Paint.Style.FILL);
        return bm;
    }

    private void seed(int from, int to) {
        boolean dark = Ui.dark;
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        String anim = anim(getContext(), dark);
        for (int i = Math.max(0, from); i < Math.min(NMAX, to); i++) {
            float q = (float) i / Math.max(1, NMAX);
            int l = q < 0.40f ? 0 : (q < 0.75f ? 1 : 2);
            layer[i] = l;
            float[][] rTbl = dark ? R_DARK : R_LIGHT;
            rBase[i] = dp(rTbl[l][0] + (float) Math.random() * (rTbl[l][1] - rTbl[l][0]));
            float[][] aTbl = dark ? A_DARK : A_LIGHT;
            a[i] = aTbl[l][0] + (float) Math.random() * (aTbl[l][1] - aTbl[l][0]);
            if (!dark && a[i] > A_LIGHT_MAX) a[i] = A_LIGHT_MAX;
            amp[i] = dp(AMP[l][0] + (float) Math.random() * (AMP[l][1] - AMP[l][0]));
            frq[i] = FRQ[l][0] + (float) Math.random() * (FRQ[l][1] - FRQ[l][0]);
            vy[i] = dp(V_RANGE[l][0] + (float) Math.random() * (V_RANGE[l][1] - V_RANGE[l][0]));
            wind[i] = (float) (Math.random() - 0.5) * dp(4);
            bx[i] = (float) Math.random() * w;
            y[i] = (float) Math.random() * h;
            ph[i] = (float) (Math.random() * Math.PI * 2);
            rot[i] = (float) (Math.random() * 360);
            rotSp[i] = (float) (Math.random() - 0.5) * 24;

            if (ANIM_BUBBLE.equals(anim)) {
                vy[i] = -dp((float) (10 + Math.random() * 8));
                rBase[i] *= 1.15f;
                amp[i] *= 0.7f;
            } else if (ANIM_DUST.equals(anim)) {
                vy[i] = dp((float) (-2 + Math.random() * 4));
                amp[i] *= 0.5f;
            } else if (ANIM_STAR.equals(anim)) {
                vy[i] *= 0.10f;
                amp[i] *= 0.35f;
            }
        }
        applySize();
    }

    private void applySize() {
        float f = sizeScale(getContext(), Ui.dark) / 100f;
        for (int i = 0; i < count; i++) rNow[i] = rBase[i] * f;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (count == 0 && !isFirework(getContext(), Ui.dark)) {
            count = Math.min(NMAX, countFor(density(getContext(), Ui.dark)));
        }
        if (count > 0) seed(0, count);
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
        if (isFirework(getContext(), Ui.dark)) drawFireworks(canvas, dt);
        else drawNormal(canvas, dt);
        if (running && isShown()) {
            removeCallbacks(tick);
            postOnAnimationDelayed(tick, 28);
        }
    }

    private void drawNormal(Canvas canvas, float dt) {
        if (count <= 0) return;
        boolean dark = Ui.dark;
        String shape = shape(getContext(), dark);
        String anim = anim(getContext(), dark);
        int w = getWidth();
        int h = getHeight();
        float fadeEdge = dp(60);
        float kSpeed = speed(getContext(), dark) / 100f;
        boolean rise = ANIM_BUBBLE.equals(anim);
        boolean star = ANIM_STAR.equals(anim);

        for (int i = 0; i < count; i++) {
            y[i] += vy[i] * kSpeed * dt;
            ph[i] += frq[i] * (0.4f + 0.6f * kSpeed) * dt;
            bx[i] += wind[i] * kSpeed * dt;
            if (SHAPE_FLAKE.equals(shape) || SHAPE_GRAIN.equals(shape)) {
                rot[i] += rotSp[i] * dt;
            }

            if (rise) {
                if (y[i] + rNow[i] < 0) {
                    bx[i] = (float) Math.random() * w;
                    y[i] = h + rNow[i] * 2;
                    ph[i] = (float) (Math.random() * Math.PI * 2);
                }
            } else if (y[i] - rNow[i] > h) {
                bx[i] = (float) Math.random() * w;
                y[i] = -rNow[i] * 2 - (float) Math.random() * dp(40);
                ph[i] = (float) (Math.random() * Math.PI * 2);
            }

            float x = bx[i] + (float) Math.sin(ph[i]) * amp[i];
            float rr = rNow[i];
            float breathe = star
                    ? 0.72f + 0.28f * (0.5f + 0.5f * (float) Math.sin(ph[i] * 1.6f))
                    : 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(ph[i] * 0.9f));
            float edge = 1f;
            if (y[i] < fadeEdge) edge = Math.max(0f, y[i] / fadeEdge);
            else if (y[i] > h - fadeEdge) edge = Math.max(0f, (h - y[i]) / fadeEdge);
            int alpha = (int) (255 * a[i] * breathe * edge);
            if (alpha <= 4) continue;

            Bitmap tex = texDot;
            if (SHAPE_FLAKE.equals(shape)) tex = texFlake;
            else if (SHAPE_GRAIN.equals(shape)) tex = texGrain;
            else if (SHAPE_FLUFF.equals(shape)) tex = texFluff;

            if (SHAPE_FLUFF.equals(shape)) {
                rr *= 1.5f;
                alpha = (int) (alpha * 0.62f);
            }

            bmpPaint.setAlpha(alpha);
            RectF d = dst[i];
            if (SHAPE_FLAKE.equals(shape) || SHAPE_GRAIN.equals(shape)) {
                canvas.save();
                canvas.rotate(rot[i], x, y[i]);
                d.set(x - rr * 1.35f, y[i] - rr * 1.35f, x + rr * 1.35f, y[i] + rr * 1.35f);
                canvas.drawBitmap(tex, null, d, bmpPaint);
                canvas.restore();
            } else {
                d.set(x - rr, y[i] - rr, x + rr, y[i] + rr);
                canvas.drawBitmap(tex, null, d, bmpPaint);
            }
        }
    }

    // ---- 烟花：底部火箭上升 → 随机高度炸开 → 火花扩散、受轻微重力淡出 ----

    private void drawFireworks(Canvas canvas, float dt) {
        boolean dark = Ui.dark;
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        launchTimer -= dt;
        int alive = 0;
        for (int i = 0; i < RMAX; i++) if (rOn[i]) alive++;
        if (launchTimer <= 0f) {
            if (alive < 2 && launchRocket(w, h, dark)) {
                launchTimer = 1.1f + (float) Math.random() * 1.5f;
            } else {
                launchTimer = 0.4f;
            }
        }

        for (int i = 0; i < RMAX; i++) {
            if (!rOn[i]) continue;
            rY[i] += rVy[i] * dt;
            if (rY[i] <= rTarget[i]) {
                burst(i);
                rOn[i] = false;
                continue;
            }
            bmpPaint.setAlpha(235);
            RectF d = dst[0];
            float rr = dp(2.4f);
            d.set(rX[i] - rr, rY[i] - rr, rX[i] + rr, rY[i] + rr);
            canvas.drawBitmap(texSpark, null, d, bmpPaint);
        }

        for (int i = 0; i < SMAX; i++) {
            if (!sOn[i]) continue;
            sLife[i] -= dt;
            if (sLife[i] <= 0f) { sOn[i] = false; continue; }
            sVx[i] *= (1 - 0.10f * dt);
            sVy[i] *= (1 - 0.06f * dt);
            sVy[i] += dp(13) * dt;
            sX[i] += sVx[i] * dt;
            sY[i] += sVy[i] * dt;
            float life = Math.max(0f, sLife[i] / sMax[i]);
            int alpha = (int) ((dark ? 200 : 150) * life);
            if (alpha <= 4) continue;
            bmpPaint.setAlpha(alpha);
            RectF d = dst[0];
            float rr = sRadio[i];
            d.set(sX[i] - rr, sY[i] - rr, sX[i] + rr, sY[i] + rr);
            canvas.drawBitmap(texSpark, null, d, bmpPaint);
        }
    }

    private boolean launchRocket(int w, int h, boolean dark) {
        for (int i = 0; i < RMAX; i++) {
            if (rOn[i]) continue;
            rOn[i] = true;
            rX[i] = dp(30) + (float) Math.random() * Math.max(1, w - dp(60));
            rY[i] = h + dp(4);
            rVy[i] = -dp((float) (60 + Math.random() * 30));
            rTarget[i] = h * (0.25f + (float) Math.random() * 0.30f);
            return true;
        }
        return false;
    }

    private void burst(int rocket) {
        int base = rocket * 24;
        int n = 16 + (int) (Math.random() * 13);
        for (int i = 0; i < n; i++) {
            int slot = -1;
            for (int k = 0; k < SMAX; k++) {
                int idx = (base + k) % SMAX;
                if (!sOn[idx]) { slot = idx; break; }
            }
            if (slot < 0) return;
            double ang = Math.random() * Math.PI * 2;
            float sp = dp((float) (26 + Math.random() * 46));
            sOn[slot] = true;
            sX[slot] = rX[rocket];
            sY[slot] = rY[rocket];
            sVx[slot] = (float) Math.cos(ang) * sp;
            sVy[slot] = (float) Math.sin(ang) * sp;
            sMax[slot] = 0.8f + (float) Math.random() * 0.9f;
            sLife[slot] = sMax[slot];
            sRadio[slot] = dp((float) (1.4 + Math.random() * 1.6));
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
