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
 * 背景飘雪层。
 *
 * 设计要点（都是为了「像雪」而不是「像下落的粉点」）：
 *  1) 三层景深：远景小/慢/淡/摆幅小，中景居中，近景稍大/稍快/稍实，靠层差造纵深，不靠堆数量；
 *  2) 轨迹 = 匀速下落 + 水平正弦漂移（每颗相位/频率/振幅都不同）+ 极小的随机风，绝不垂直直线；
 *  3) 用 dt（帧间隔）推进，掉帧时位移自动变大，速度与刷新率无关；
 *  4) 每帧零分配：数组预分配、RectF 预分配、柔点用 3 张预渲染小位图缩放绘制，
 *     只在颜色变了才重建位图；不用实时模糊、不用 BlendMode；
 *  5) 页面不可见/切后台自动停帧，回来再继续。
 */
public class ParticleView extends View {

    public static final int DEF_DENSITY = 38;

    private static final int MAX = 72;      // 总粒子上限：密度拉满也压在这个数，性能优先
    private static final int LAYERS = 3;

    // 每层参数：半径(dp) / 下落速度(dp/s) / 透明度 / 摆幅(dp) / 摆动频率(rad/s)
    private static final float[][] R_MIN   = {{1.0f, 1.9f}, {2.0f, 3.0f}, {3.1f, 4.3f}};
    private static final float[][] V_RANGE = {{7f, 13f}, {13f, 21f}, {21f, 32f}};
    // alpha 两套：暗底用柔光白（现在是这套，观感已认可）；亮底改用冷灰蓝 + 低 alpha，靠明暗差显形
    private static final float[][] A_DARK  = {{0.22f, 0.34f}, {0.36f, 0.50f}, {0.52f, 0.68f}};
    private static final float[][] A_LIGHT = {{0.12f, 0.20f}, {0.20f, 0.30f}, {0.32f, 0.42f}};
    // 亮色景深补偿：近景稍大，远景不动
    private static final float[] SIZE_LIGHT = {1.00f, 1.05f, 1.10f};

    private static final PorterDuffXfermode MULTIPLY = new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY);
    private static final float[][] AMP     = {{2.5f, 5f}, {5f, 10f}, {9f, 17f}};
    private static final float[][] FRQ     = {{0.5f, 1.0f}, {0.7f, 1.3f}, {0.9f, 1.6f}};

    // 预分配：所有数组长度固定，运行期不再 new
    private final int[] layer = new int[MAX];
    private final float[] bx = new float[MAX];      // 漂移基准 X
    private final float[] y = new float[MAX];
    private final float[] r = new float[MAX];
    private final float[] rBase = new float[MAX];   // 未乘大小倍率的半径
    private final float[] a = new float[MAX];
    private final float[] vy = new float[MAX];
    private final float[] amp = new float[MAX];
    private final float[] frq = new float[MAX];
    private final float[] ph = new float[MAX];
    private final float[] wind = new float[MAX];
    private final RectF[] dst = new RectF[MAX];

    private final Bitmap[] dots = new Bitmap[LAYERS];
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
        for (int i = 0; i < MAX; i++) dst[i] = new RectF();
        reload();
    }

    // ---------------- 配置 ----------------

    public static boolean enabled(Context c) {
        return Cfg.sp(c).getBoolean("particle_on", true);
    }

    public static void setEnabled(Context c, boolean on) {
        Cfg.setBool(c, "particle_on", on);
    }

    /** 0 = 跟随主题色（浅色主题是冷白偏淡紫，暗色主题是近白）。 */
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
        if (col != 0) return col;
        // 暗底：冷白柔光；亮底：低饱和冷灰蓝（纯白在浅紫白底上约等于看不见，纯黑又像灰）
        return Ui.dark ? 0xFFE8ECFF : 0xFF8E96B8;
    }

    /** 密度 0~100 → 粒子数：跨度拉大，调到高真的会明显变密，但仍留上限。 */
    public static int countFor(int density) {
        return Math.max(6, Math.min(MAX, Math.round(6 + density * 0.66f)));
    }

    /** 粒子大小百分比，40~200，默认 100。 */
    public static int sizeScale(Context c) {
        int v = Cfg.sp(c).getInt("particle_size", 100);
        return Math.max(40, Math.min(200, v));
    }

    public static void setSizeScale(Context c, int v) {
        Cfg.setInt(c, "particle_size", Math.max(40, Math.min(200, v)));
    }

    /** 读一次设置：颜色变了重建柔点位图，密度变了补粒子。 */
    public void reload() {
        boolean themeChanged = darkTheme != Ui.dark;
        darkTheme = Ui.dark;
        int col = resolveColor(getContext());
        if (col != tint || themeChanged) {
            tint = col;
            buildDots();                       // 只在换主题/换颜色时重建，帧内不碰
            dotPaint.setXfermode(darkTheme ? null : MULTIPLY);
            seed(0, count);                    // alpha/尺寸表跟着主题走
        }
        int want = Math.min(MAX, countFor(density(getContext())));
        if (want > count) { seed(count, want); count = want; }
        else if (want < count) count = want;
        applySize();
        invalidate();
    }

    // ---------------- 初始化 ----------------

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /** 三层柔点：一次性画进 96px 位图，之后只是缩放贴图，避免每帧算渐变。 */
    private void buildDots() {
        for (int l = 0; l < LAYERS; l++) {
            int size = 96;
            Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = size / 2f;
            // 暗色：中心实、0.42 处仍有 68%，边缘化开 → 柔光感
            // 亮色：中心稍实、边缘更快收干净 → 一颗安静的灰点，不出光晕
            float[] stops = darkTheme ? new float[]{0f, 0.42f, 1f} : new float[]{0f, 0.30f, 1f};
            int mid = darkTheme ? 175 : 150;
            RadialGradient g = new RadialGradient(cx, cx, cx,
                    new int[]{withAlpha(tint, 255), withAlpha(tint, mid), withAlpha(tint, 0)},
                    stops, Shader.TileMode.CLAMP);
            pt.setShader(g);
            cv.drawCircle(cx, cx, cx, pt);
            dots[l] = bm;
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private void seed(int from, int to) {
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        for (int i = Math.max(0, from); i < Math.min(MAX, to); i++) {
            // 层配比：远 40% / 中 35% / 近 25%
            float q = (float) i / Math.max(1, to - from);
            int l = q < 0.40f ? 0 : (q < 0.75f ? 1 : 2);
            layer[i] = l;
            rBase[i] = dp(R_MIN[l][0] + (float) Math.random() * (R_MIN[l][1] - R_MIN[l][0]));
            float[][] aTbl = darkTheme ? A_DARK : A_LIGHT;
            a[i] = aTbl[l][0] + (float) Math.random() * (aTbl[l][1] - aTbl[l][0]);
            vy[i] = dp(V_RANGE[l][0] + (float) Math.random() * (V_RANGE[l][1] - V_RANGE[l][0]));
            amp[i] = dp(AMP[l][0] + (float) Math.random() * (AMP[l][1] - AMP[l][0]));
            frq[i] = FRQ[l][0] + (float) Math.random() * (FRQ[l][1] - FRQ[l][0]);
            wind[i] = (float) (Math.random() - 0.5) * dp(4);   // 极小水平风
            bx[i] = (float) Math.random() * w;
            y[i] = (float) Math.random() * h;                   // 初始铺满，不从同一条线齐落
            ph[i] = (float) (Math.random() * Math.PI * 2);      // 相位不同 → 不会同步摆
        }
        applySize();
    }

    private void applySize() {
        float f = sizeScale(getContext()) / 100f;
        for (int i = 0; i < count; i++) {
            float lm = darkTheme ? 1f : SIZE_LIGHT[layer[i]];
            r[i] = rBase[i] * f * lm;
        }
    }

    private void respawn(int i) {
        bx[i] = (float) Math.random() * getWidth();
        y[i] = -r[i] * 2 - (float) Math.random() * dp(40);
        ph[i] = (float) (Math.random() * Math.PI * 2);
    }

    // ---------------- 生命周期 ----------------

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (count == 0) count = Math.min(MAX, countFor(density(getContext())));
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
        if (count <= 0 || tint == 0) return;

        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastMs == 0 ? 0.016f : (now - lastMs) / 1000f;
        lastMs = now;
        if (dt > 0.06f) dt = 0.06f;     // 卡顿或切前台回来时别让粒子瞬移

        int h = getHeight();
        float fadeEdge = dp(60);

        for (int i = 0; i < count; i++) {
            // dt 推进：与刷新率无关
            y[i] += vy[i] * dt;
            ph[i] += frq[i] * dt;
            bx[i] += wind[i] * dt;

            if (y[i] - r[i] > h) respawn(i);
            if (bx[i] < -dp(20)) bx[i] = getWidth() + dp(20);
            else if (bx[i] > getWidth() + dp(20)) bx[i] = -dp(20);

            float x = bx[i] + (float) Math.sin(ph[i]) * amp[i];
            float rr = r[i];

            // 明暗呼吸 + 进出屏幕边缘柔和淡入淡出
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

        if (running && isShown()) {
            removeCallbacks(tick);
            postOnAnimationDelayed(tick, 28);   // ~35fps：够顺滑，又不和列表滚动抢帧
        }
    }

    /**
     * 粒子层垫在内容下面：卡片是半透明的，粒子在卡片底下飘、能透出一点轮廓；
     * 空白处则完整可见。放在 index 0（底色之上、内容之下）。
     */
    public static void attach(ViewGroup root) {
        if (!enabled(root.getContext())) return;
        ParticleView v = new ParticleView(root.getContext());
        v.setClickable(false);
        v.setFocusable(false);
        root.addView(v, 0, new ViewGroup.LayoutParams(-1, -1));
    }
}
