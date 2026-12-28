package com.keyflow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;

/**
 * 底部导航滑块：纯 Java / 纯 View 的液态玻璃胶囊（Kyant0/AndroidLiquidGlass 风格，不引任何依赖）。
 *
 * 三层采样（都在「导航条坐标系」里画，都不含滑块自身 → 不递归、不重影）：
 *   bg  = 页面柔光底 + 滚动内容：1/2 分辨率局部捕获 → 可分离盒式预模糊 → 双线性采样（磨砂且无像素格）
 *   bar = 导航条胶囊底（nav_glass_*）：1:1 高清捕获 → 圆角/描边放大后仍平滑，不靠低分辨率纹理重采样
 *   row = 导航图标/文字：1:1 高清捕获（透明底）
 *
 * 光学（AGSL，API 33+；低版本走软件降级）：
 *  - bg/bar 走平滑 SDF 折射（bevel 带宽 = 当前半高）+ RGB 三通道位移色散 + 提饱和 1.4；
 *  - row 只做 R/G/B 微小通道错位（R +dx、G 0、B −dx），**不做任何几何折射 / 放大 / 模糊** → 字形保持清晰原位；
 *  - 表面：顶部高光（法线·光照方向）、底部冷色内阴影、细亮描边、染色（只染背景层）；
 *  - 所有强度（disp/ab）由 grow（鼓出量）+ speed（手指速度）驱动并低通平滑（τ≈0.12s），常态恒为 0。
 *
 * 物理（酷安同款低刚度欠阻尼）：
 *  - 按压/回落：k=300、ζ≈0.52 → 鼓出可见过冲到 ≈1.45 倍再回摆稳定 1.4，松手回落也带轻微回弹；
 *  - 拖动跟手：k=250、ζ≈0.65 + 速度前馈 0.35 → 视觉滞后 ≈50ms，慢拖贴手、急停/反向会甩一下；
 *  - 松手吸附：k=900、ζ≈0.95（快甩 0.77）→ 快速稳定；
 *  - 形变：独立欠阻尼弹簧（k=190、ζ≈0.38），速度→沿运动方向拉伸/垂直压扁，急停回弹；
 *  - 松手落点：target = round(position + velocity * 0.22s)。
 */
public class GlassThumb extends FrameLayout {

    // ---------------- 物理参数 ----------------
    private static final float K_S = 300f;          // 按压/回落弹簧刚度（280~320）
    private static final float C_S = 18f;           // ζ = 18 / (2*√300) ≈ 0.52 → 过冲 ≈ +13%（1.4 → ≈1.45）
    private static final float K_SNAP = 900f;       // 松手吸附：高阻尼快收敛
    private static final float C_SNAP_SLOW = 57f;   // ζ ≈ 0.95
    private static final float C_SNAP_FAST = 46f;   // 快甩：ζ ≈ 0.77，轻微回弹
    private static final float K_DRAG = 250f;       // 拖动跟手：低刚度（240~260）
    private static final float C_DRAG = 20.5f;      // ζ ≈ 0.65
    private static final float DRAG_FF = 0.35f;     // 速度前馈系数 → 视觉滞后 ≈ C*(1-FF)/K ≈ 53ms
    private static final float K_SHAPE = 190f;      // 形变弹簧（欠阻尼）
    private static final float C_SHAPE_DRAG = 10.5f;// ζ ≈ 0.38：急停/反向明显过冲再回弹
    private static final float C_SHAPE_REST = 22f;

    private static final float SCALE_PRESS = 1.40f;
    private static final float GROW_SPAN = SCALE_PRESS - 1f;
    private static final float PROJECT_S = 0.22f;
    private static final float STRETCH_V = 7800f;
    private static final float TAU_V = 0.09f;
    private static final float ST_MAX = 0.20f;
    private static final float ST_MIN = -0.15f;

    // ---------------- 光学参数 ----------------
    private static final float DS_BG = 1.0f;        // 背景层原生分辨率捕获（清晰背板进 Shader，模糊在 Shader 内做）
    private static final float BLUR_DP = 5.0f;      // Shader 内磨砂模糊半径（dp）：把下方文字化成柔和色块
    private static final float BEVEL_DP = 12f;      // bevelWidth：玻璃厚度带深度（dp），折射只沿这一圈
    private static final float REFR_H_DP = 16f;     // refractionHeight：法线折射位移主控（dp，按压时）
    private static final float REFR_FALL = 1.6f;    // refractionFalloff：>0 逆幂衰减（边缘最剧烈）
    private static final float DISP_STR = 0.16f;    // dispersionStrength：0.08~0.20，过大会像彩虹
    private static final float LENS_MAG = 0.20f;    // 按压时背景透镜放大 20%（1.0 → 1.20）
    private static final float ROW_MAG = 0.10f;     // 图标/文字整体轻微放大 10%（不拆通道）
    private static final float DEFAULT_SAT = 1.40f;// 提饱和 140%
    private static final float DISP_MAX = 1.30f;
    private static final float AB_MAX = 1.30f;
    private static final float TAU_DISP = 0.12f;    // 色散/折射低通（0.10~0.15s）

    private float x, vx, targetX;
    private float s = 1f, vs, base = 1f;
    private float vS, shapeS, shapeVS;
    private float dispS = 0f;        // 色散（常态 0，grow/speed 驱动）
    private float abS = 0f;          // 背景折射/像差（常态 0）
    private float fingerV = 0f;
    private float cX = C_SNAP_SLOW;
    private boolean pendingRelease;    // 点击换页：滑到目标格后才回落 1.0 + 色散淡出
    private long pendingNs;            // 进入待释放的时刻（超时兜底，防状态卡死）
    private long lastNs;
    private boolean looping;
    private boolean dragging;

    private float itemW = 320f;
    private float minX = Float.NEGATIVE_INFINITY;
    private float maxX = Float.POSITIVE_INFINITY;

    /** 主题烘焙：揭示动画期间新页仍按旧主题配色画滑块，由 MainActivity 写入。 */
    public static boolean sDarkBake = false;

    /** 采样源（都在「导航条坐标系 navBox 本地坐标」里画，且都不含滑块自身）。 */
    public interface Source {
        /**
         * 画布已裁到滑块窗口并映射到 window 坐标（1px = 1 屏幕像素）；
         * 实现方按 getLocationInWindow / scrollY / content 坐标自行 translate 后绘制。
         * 每帧实时重画，绝不复用旧截图。
         * @return false 表示重建中/新页未布局 → 回退干净玻璃，不折射
         */
        boolean drawBackdrop(Canvas c);
        /** 导航条胶囊填充层（window 坐标，1:1 高清，单独参与平滑折射）。 */
        void drawBar(Canvas c);
        /** 导航图标/文字（window 坐标，透明底，1:1 原件）。 */
        void drawRow(Canvas c);
        /** 导航条白色描边：不进折射色散层，1:1 高清盖在滑块玻璃之上（window 坐标）。 */
        void drawBarStroke(Canvas c);
    }

    private Source source;

    // AGSL 路径
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Gl gl;
    private boolean glFailed;

    // 软件降级路径
    private final Paint fbBgPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fbBarPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fbRowPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fbRPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fbGPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fbBPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fbRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fbTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF rr = new RectF();
    private final Rect bgSrc = new Rect();
    private final Rect fullSrc = new Rect();
    private final RectF winDst = new RectF();
    private final Path pillPath = new Path();

    private Bitmap bgBmp, barBmp, rowBmp;
    private Canvas bgCv, barCv, rowCv;
    private int[] blurA, blurB;
    private float winL, winT, winR, winB;   // 窗口矩形（window 坐标系）
    private float locX, locY;               // 滑块本地 (0,0) 在 window 坐标系里的位置

    /** 只在 API 33+ 才会被加载的 AGSL 容器。 */
    private static final class Gl {
        final RuntimeShader shader;
        BitmapShader bgShader;
        BitmapShader barShader;
        BitmapShader rowShader;
        final Matrix bgM = new Matrix();
        final Matrix hiM = new Matrix();
        Gl() { shader = new RuntimeShader(AGSL); }
    }

    // ---------------- AGSL ----------------
    private static final String AGSL =
            "uniform shader bg;\n" +          // 原生分辨率清晰页面内容
            "uniform shader bar;\n" +         // 原生分辨率导航条填充层（无描边）
            "uniform shader fg;\n" +          // 原生分辨率图标/文字（透明底）
            "uniform float2 center;\n" +
            "uniform float2 halfSize;\n" +
            "uniform float refractionHeight;\n" +     // 主控：法线折射位移（px）
            "uniform float refractionFalloff;\n" +    // 衰减曲线（>0 逆幂，边缘最剧烈）
            "uniform float dispersionStrength;\n" +   // 色散强度 0.08~0.20
            "uniform float bevelWidth;\n" +           // 玻璃厚度带深度（px）
            "uniform float mag;\n" +                  // 背景透镜放大倍率（1.0 常态 → 1.2 按压）
            "uniform float rowMag;\n" +               // 图标/文字整体轻微放大（1.0 → 1.1）
            "uniform float barW;\n" +                 // 导航条填充层采样权重
            "uniform float blurR;\n" +                // Shader 内磨砂模糊半径（px）
            "uniform float spec;\n" +
            "uniform float rimW;\n" +
            "uniform float sat;\n" +
            "uniform float sheen;\n" +                // 顶部反光强度
            "uniform float thick;\n" +                // 边缘增厚（水滴表面张力）强度
            "uniform float3 tintCol;\n" +
            "uniform float tintA;\n" +
            "uniform float3 rimCol;\n" +
            "uniform float rimA;\n" +
            // 回文角矩形 SDF（radius = 半高时即胶囊）
            "float sdRoundRect(float2 p, float2 size, float radius) {\n" +
            "    float2 q = abs(p) - size + radius;\n" +
            "    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;\n" +
            "}\n" +
            // 背板 = 页面内容 + 导航条填充层（高清、双线性；barW 控制填充层权重）
            "float3 srcAt(float2 c) {\n" +
            "    float4 b = bg.eval(c);\n" +
            "    float4 k = bar.eval(c);\n" +
            "    float ka = k.a * barW;\n" +
            "    return b.rgb * (1.0 - ka) + k.rgb * barW;\n" +
            "}\n" +
            // Shader 内 13 抽高斯磨砂：把后方文字/卡片化成均匀柔和色块（无条纹、无残影）
            "float3 blurAt(float2 c) {\n" +
            "    float3 s = srcAt(c) * 0.16;\n" +
            "    float2 a1 = float2(blurR, 0.0);\n" +
            "    float2 a2 = float2(0.0, blurR);\n" +
            "    float2 a3 = float2(blurR * 0.5, 0.0);\n" +
            "    float2 a4 = float2(0.0, blurR * 0.5);\n" +
            "    float2 dg = float2(blurR * 0.7071, blurR * 0.7071);\n" +
            "    s += (srcAt(c + a1) + srcAt(c - a1)) * 0.10;\n" +
            "    s += (srcAt(c + a2) + srcAt(c - a2)) * 0.10;\n" +
            "    s += (srcAt(c + a3) + srcAt(c - a3)) * 0.07;\n" +
            "    s += (srcAt(c + a4) + srcAt(c - a4)) * 0.07;\n" +
            "    s += (srcAt(c + dg) + srcAt(c + float2(dg.x, -dg.y))) * 0.04;\n" +
            "    s += (srcAt(c + float2(-dg.x, dg.y)) + srcAt(c - dg)) * 0.04;\n" +
            "    return s;\n" +
            "}\n" +
            "float4 main(float2 fragCoord) {\n" +
            "    float2 p = fragCoord - center;\n" +
            "    float2 b = halfSize;\n" +
            "    float radius = min(b.x, b.y);\n" +
            "    float d = sdRoundRect(p, b, radius);\n" +   // 胶囊 SDF：<0 内部
            "    float depth = max(-d, 0.0);\n" +             // 内部深度
            // 解析法线（sdRoundRect 梯度：圆角处径向、直边垂直向外，连续平滑）
            "    float hx = max(b.x - radius, 0.0);\n" +
            "    float2 v = p - float2(clamp(p.x, -hx, hx), 0.0);\n" +
            "    float2 normal = normalize(v / max(length(v), 0.0001));\n" +
            // 弯曲带权重：越靠近边缘斜率越大，bevelWidth 内平滑收 0，中心均匀通透
            "    float slope = clamp(1.0 - depth / max(bevelWidth, 1.0), 0.0, 1.0);\n" +
            "    float bend = pow(slope, max(refractionFalloff, 0.001));\n" +
            // 物理色散：R/G/B 用不同折射强度，沿法线方向偏移采样
            "    float2 baseP = p / max(mag, 1.0);\n" +     // 透镜放大
            "    float2 dir = normal * (refractionHeight * bend);\n" +
            "    float2 pR = baseP - dir * (1.0 - dispersionStrength);\n" +
            "    float2 pG = baseP - dir;\n" +
            "    float2 pB = baseP - dir * (1.0 + dispersionStrength);\n" +
            "    float3 bR = blurAt(center + pR);\n" +
            "    float3 bG = blurAt(center + pG);\n" +
            "    float3 bB = blurAt(center + pB);\n" +
            "    float3 col = float3(bR.r, bG.g, bB.b);\n" +
            "    float lum = dot(col, float3(0.299, 0.587, 0.114));\n" +
            "    col = clamp(mix(float3(lum), col, sat), 0.0, 1.0);\n" +
            // 半透明冰蓝/冷白玻璃染色（低 alpha，中心通透）
            "    col = mix(col, tintCol, tintA);\n" +
            // 边缘权重：靠近边缘略微增厚（表面张力）+ 底部内阴影
            "    float ef = 1.0 - smoothstep(0.0, max(bevelWidth, 1.0), depth);\n" +
            "    col = mix(col, float3(0.94, 0.975, 1.0), ef * thick);\n" +
            "    float bot = max(normal.y, 0.0) * ef;\n" +
            "    col = col * (1.0 - 0.18 * bot);\n" +
            // 顶部一条柔和反光（只在上沿附近，不整块发白）
            "    float ny = clamp(p.y / max(b.y, 1.0), -1.0, 1.0);\n" +
            "    float topBand = smoothstep(-0.30, -0.98, ny);\n" +
            "    float topEdge = max(-normal.y, 0.0) * ef;\n" +
            "    col = col + float3(1.0) * (0.45 * topBand * sheen + 0.55 * topEdge * sheen);\n" +
            // 图标/文字：整层原样（不拆通道、不模糊、不垂直位移），只随 abS 整体轻微放大
            "    float4 f = fg.eval(center + p / max(rowMag, 1.0));\n" +
            "    col = col * (1.0 - f.a) + f.rgb;\n" +
            // 表面：顶部法线高光 + 细亮描边（跟随滑块当前圆角）
            "    float2 L = normalize(float2(-0.35, -1.0));\n" +
            "    float ndl = max(dot(normal, L), 0.0);\n" +
            "    float edge = 1.0 - smoothstep(0.0, rimW * 2.4, depth);\n" +
            "    col = col + float3(1.0) * (pow(ndl, 2.0) * edge * spec);\n" +
            "    float band = 1.0 - smoothstep(0.0, rimW * 1.15, depth);\n" +
            "    col = mix(col, rimCol, band * rimA * (0.55 + 0.45 * ndl));\n" +
            "    return float4(clamp(col, 0.0, 1.0), 1.0);\n" +
            "}\n";

    public GlassThumb(Context c) {
        super(c);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);

        // 背景层（软件降级）：提饱和 1.4
        ColorMatrix satM = new ColorMatrix();
        satM.setSaturation(DEFAULT_SAT);
        fbBgPaint.setColorFilter(new ColorMatrixColorFilter(satM));

        // 降级色散：R/G/B 通道隔离 + ADD 叠加
        fbRPaint.setColorFilter(channelFilter(0));
        fbGPaint.setColorFilter(channelFilter(1));
        fbBPaint.setColorFilter(channelFilter(2));
        fbRPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        fbGPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        fbBPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
    }

    private static ColorMatrixColorFilter channelFilter(int ch) {
        float[] m = new float[20];
        m[ch * 5 + ch] = 1f;     // 保留 R / G / B
        m[18] = 1f;              // 保留 alpha
        return new ColorMatrixColorFilter(m);
    }

    public void setSource(Source s) { source = s; }

    public void setItemW(float w) { itemW = Math.max(1f, w); }

    /** 位移极限（相对导航条左边）：左边可滑出半格，右边贴着不出去。 */
    public void setTravelLimits(float min, float max) {
        minX = min;
        maxX = max;
        if (x < minX) x = minX;
        if (x > maxX) x = maxX;
    }

    public float velocity() { return vS; }

    /** 旧库玻璃图层接口（保留空实现，滑块已完全自绘）。 */
    public void setGlassLayer(View v) { apply(); }

    /** 旧的 rim 子 View 已并入绘制；这里只清掉历史遗留子 View。 */
    public void installRim() { removeAllViews(); }

    public void jumpTo(float px) {
        stopLoop();
        x = px;
        targetX = px;
        vx = 0f;
        vS = 0f;
        shapeS = 0f;
        shapeVS = 0f;
        dispS = 0f;
        abS = 0f;
        pendingRelease = false;
        s = base = 1f;
        vs = 0f;
        apply();
    }

    public void springFrom(float px, float v0) {
        x = px;
        vx = v0;
        vS = v0;
        targetX = px;
        startLoop();
    }

    public void springTo(float px, boolean fast) {
        targetX = Math.max(minX, Math.min(maxX, px));
        cX = fast ? C_SNAP_FAST : C_SNAP_SLOW;
        startLoop();
    }

    public void springTo(float px) { springTo(px, false); }

    /** 按下 / 松手：目标缩放 1.4 ↔ 1.0；都走欠阻尼弹簧（鼓出过冲到 ≈1.45，回落带轻微回弹）。 */
    public void press(boolean down) {
        dragging = false;
        pendingRelease = false;
        base = down ? SCALE_PRESS : 1f;
        vs = 0f;
        if (down && s < 1f) s = 1f;
        startLoop();
    }

    /**
     * 拖动：手指只给位置目标和 VelocityTracker 的平滑速度（绝不拿位移反推速度）。
     * 速度同时驱动：跟手弹簧前馈、拉伸形变、色散强度、松手预测。
     */
    public void dragTo(float px, float vPx) {
        dragging = true;
        targetX = Math.max(minX, Math.min(maxX, px));
        fingerV = vPx;
        vS = approach(vS, vPx, 1 / 60f, TAU_V);
        startLoop();
    }

    /** 点击换页：保持放大与色散，等弹簧滑到目标格后再走回落弹簧。 */
    public void deferRelease() {
        if (base <= 1.02f) return;       // 已经是回落/常态（如拖拽松手 press(false) 后）就不用等落位
        if (!pendingRelease) pendingNs = System.nanoTime();
        pendingRelease = true;
        startLoop();
    }

    /** 松手吸附：target = round(position + velocity * 0.22s)。 */
    public int project(int count) {
        float p = (x + fingerV * PROJECT_S) / itemW;
        int t = Math.round(p);
        return Math.max(0, Math.min(Math.max(0, count - 1), t));
    }

    private void apply() {
        if (getWidth() > 0) {
            setPivotX(getWidth() / 2f);
            setPivotY(getHeight() / 2f);
        }
        // 只用 translationX 挪位置；形状/尺寸/圆角/采样区都在绘制里按真实尺寸重算
        setTranslationX(x);
        setTranslationY(0f);
        invalidate();
    }

    private final Runnable step = new Runnable() {
        @Override public void run() {
            long now = System.nanoTime();
            if (lastNs == 0L) lastNs = now;
            float dt = (now - lastNs) / 1e9f;
            lastNs = now;
            if (dt < 0.008f) dt = 0.008f;
            if (dt > 0.032f) dt = 0.032f;

            if (dragging) {
                // 低刚度 + 适中阻尼 + 速度前馈：慢拖贴手（视觉滞后≈50ms），急停/反向残余速度会甩一下
                float ax = -K_DRAG * (x - targetX) - C_DRAG * (vx - DRAG_FF * fingerV);
                vx += ax * dt;
                x += vx * dt;
            } else {
                // 松手吸附：k=900、ζ≈0.95（快甩 0.77）
                float ax = -K_SNAP * (x - targetX) - cX * vx;
                vx += ax * dt;
                x += vx * dt;
            }
            // 边界：左边滑出半个滑块顶住，右边不出条；松手由弹簧拉回格子（越界挤压回弹）
            if (x < minX) { x = minX; if (vx < 0f) vx = 0f; }
            if (x > maxX) { x = maxX; if (vx > 0f) vx = 0f; }

            // 点击滑行落位后才释放：到格、速度接近 0 时再放大→1.0
            if (pendingRelease && !dragging
                    && ((Math.abs(x - targetX) < 0.6f && Math.abs(vx) < 24f)
                        || now - pendingNs > 1500_000_000L)) {
                pendingRelease = false;
                if (Math.abs(x - targetX) < 0.6f && Math.abs(vx) < 24f) { x = targetX; vx = 0f; }
                base = 1f;
                vs = 0f;
            }

            // 按压/回落弹簧（k=300、ζ≈0.52）；拖动期间 base 保持放大态
            float as = -K_S * (s - base) - C_S * vs;
            vs += as * dt;
            s += vs * dt;
            if (s < 0.85f) { s = 0.85f; vs = 0f; }

            if (!dragging) vS = approach(vS, vx, dt, TAU_V);

            // 形变弹簧（欠阻尼）：速度 → 沿运动方向拉伸 / 垂直压扁；急停/反向过冲回弹
            float stT = dragging ? clamp(vS / STRETCH_V, ST_MIN, ST_MAX) : 0f;
            float ash = -K_SHAPE * (shapeS - stT) - (dragging ? C_SHAPE_DRAG : C_SHAPE_REST) * shapeVS;
            shapeVS += ash * dt;
            shapeS += shapeVS * dt;

            // 色散 / 折射：只有鼓出量 grow 和手指速度 speed 驱动，低通平滑跟随（τ=0.12s）；常态两者为 0 → 目标 0
            float growN = clamp((s - 1f) / GROW_SPAN, 0f, 1f);
            float speedN = clamp(Math.abs(vS) / 1800f, 0f, 1f);
            float dWant = clamp(1.5f * growN + 0.6f * speedN, 0f, DISP_MAX);
            float abWant = clamp(1.0f * growN + 0.5f * speedN, 0f, AB_MAX);
            dispS = approach(dispS, dWant, dt, TAU_DISP);
            abS = approach(abS, abWant, dt, TAU_DISP);

            apply();

            boolean done = Math.abs(x - targetX) < 0.5f && Math.abs(vx) < 8f
                    && Math.abs(s - base) < 0.003f && Math.abs(vs) < 0.04f
                    && Math.abs(shapeS) < 0.002f && Math.abs(shapeVS) < 0.03f
                    && Math.abs(vS) < 6f && dispS < 0.008f && abS < 0.008f;
            if (done) {
                x = targetX;
                vx = 0f;
                vS = 0f;
                shapeS = 0f;
                shapeVS = 0f;
                dispS = 0f;
                abS = 0f;
                s = base;
                vs = 0f;
                apply();
                looping = false;
                lastNs = 0L;
            } else {
                postOnAnimation(this);
            }
        }
    };

    private void startLoop() {
        if (looping) return;
        looping = true;
        lastNs = 0L;
        postOnAnimation(step);
    }

    private void stopLoop() {
        looping = false;
        lastNs = 0L;
        removeCallbacks(step);
    }

    // ---------------- 绘制 ----------------

    @Override protected void dispatchDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) { super.dispatchDraw(c); return; }
        float st = clamp(shapeS, ST_MIN, ST_MAX);
        float cx = w / 2f, cy = h / 2f;
        // 真实几何：圆角 = 当前半高，永远是一整颗圆润水滴胶囊
        float halfW = w / 2f * s * (1f + st);
        float halfH = h / 2f * s * (1f - 0.55f * st);
        boolean glOk = ensureGl();                   // 先建 shader，capture 里才能把纹理挂上去
        boolean ok = source != null && capture(cx, cy);
        if (ok && glOk && drawLens(c, cx, cy, halfW, halfH)) {
            // AGSL 路径已画
        } else if (ok) {
            drawSoftware(c, cx, cy, halfW, halfH);
        } else {
            drawFlat(c, cx, cy, halfW, halfH);
        }
        if (ok) drawBarStroke(c, cx, cy, halfW, halfH);
        super.dispatchDraw(c);
    }

    private boolean ensureGl() {
        if (gl != null) return true;
        if (glFailed || Build.VERSION.SDK_INT < 33) return false;
        try {
            gl = new Gl();
            return true;
        } catch (Throwable t) {
            glFailed = true;
            return false;
        }
    }

    /**
     * 局部捕获（窗口按最大鼓出 + 最大拉伸一次定好，动画中不重建、不改映射）：
     *  bg  = 页面底 + 滚动内容，1/2 分辨率，捕获后立刻做可分离盒式预模糊（两次横+纵）；
     *  bar = 导航条胶囊底，1:1 高清（圆角/描边不被低分辨率重采样成马赛克）；
     *  row = 图标/文字，1:1 高清透明底。
     */
    private boolean capture(float cx, float cy) {
        try {
            // 1) 滑块本地 (0,0) 在当前 window 坐标系里的真实位置（含 translationX / 形变后的实际绘制位置）
            int[] loc = new int[2];
            getLocationInWindow(loc);
            locX = loc[0];
            locY = loc[1];
            float margin = dp(18f);
            float maxHW = getWidth() / 2f * SCALE_PRESS * (1f + ST_MAX);
            float maxHH = getHeight() / 2f * SCALE_PRESS;
            int rw = Math.max(1, Math.round(2f * (maxHW + margin)));
            int rh = Math.max(1, Math.round(2f * (maxHH + margin)));
            int bw = Math.max(1, Math.round(rw * DS_BG));
            int bh = Math.max(1, Math.round(rh * DS_BG));
            // 2) 窗口在 window 坐标系里的实时矩形（跟随滑块中心每帧重算，1 缓冲像素 = 1 屏幕像素 × DS_BG）
            winL = locX + cx - rw / 2f;
            winT = locY + cy - rh / 2f;
            winR = winL + rw;
            winB = winT + rh;
            // 软件降级用的目标矩形（换算回滑块本地坐标）
            winDst.set(winL - locX, winT - locY, winR - locX, winB - locY);

            boolean recreated = false;
            if (bgBmp == null || bgBmp.getWidth() != bw || bgBmp.getHeight() != bh
                    || rowBmp.getWidth() != rw || rowBmp.getHeight() != rh) {
                if (bgBmp != null) bgBmp.recycle();
                if (barBmp != null) barBmp.recycle();
                if (rowBmp != null) rowBmp.recycle();
                bgBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                bgCv = new Canvas(bgBmp);
                barBmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
                barCv = new Canvas(barBmp);
                rowBmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
                rowCv = new Canvas(rowBmp);
                bgSrc.set(0, 0, bw, bh);
                fullSrc.set(0, 0, rw, rh);
                blurA = new int[bw * bh];
                blurB = new int[bw * bh];
                recreated = true;
            }
            if (gl != null && (recreated || gl.bgShader == null)) {
                gl.bgShader = new BitmapShader(bgBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                gl.barShader = new BitmapShader(barBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                gl.rowShader = new BitmapShader(rowBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            if (gl != null && gl.bgShader != null) {
                // 3) 位图 → 滑块本地坐标映射：本地 (x,y) → 位图 (x + rw/2 - cx, y + rh/2 - cy)（等比 1:1，不挤压）
                float ax = rw / 2f - cx;
                float ay = rh / 2f - cy;
                gl.bgM.setScale(1f / DS_BG, 1f / DS_BG);
                gl.bgM.postTranslate(ax * DS_BG, ay * DS_BG);
                gl.bgShader.setLocalMatrix(gl.bgM);
                gl.hiM.setTranslate(ax, ay);
                gl.barShader.setLocalMatrix(gl.hiM);
                gl.rowShader.setLocalMatrix(gl.hiM);
            }

            // ---- 每帧清空缓冲，严格 clipRect 后只画窗口覆盖的那一块（window 坐标，1px=1px） ----
            // ① 背景层：页面底 + 滚动内容
            bgBmp.eraseColor(sDarkBake ? 0xFF0A0D12 : 0xFFDCE7F5);
            int s1 = bgCv.save();
            bgCv.clipRect(0, 0, bw, bh);
            bgCv.scale(DS_BG, DS_BG);
            bgCv.translate(-winL, -winT);
            boolean okBg;
            try { okBg = source.drawBackdrop(bgCv); } catch (Throwable t) { okBg = false; }
            bgCv.restoreToCount(s1);
            if (!okBg) return false;      // 新页未布局/重建中：整块不画，回退干净玻璃（绝不画旧帧）
            // 4) 折射前先做足量平滑模糊（覆盖文字高度），再交给 SDF 折射与 RGB 色散
            blurBox(bw, bh, Math.max(2, Math.round(dp(4.6f))));

            // ② 导航条胶囊填充底（1:1，window 坐标）
            barBmp.eraseColor(0);
            int sb = barCv.save();
            barCv.clipRect(0, 0, rw, rh);
            barCv.translate(-winL, -winT);
            try { source.drawBar(barCv); } catch (Throwable ignored) {}
            barCv.restoreToCount(sb);

            // ③ 图标/文字（1:1，window 坐标，透明底）
            rowBmp.eraseColor(0);
            int s3 = rowCv.save();
            rowCv.clipRect(0, 0, rw, rh);
            rowCv.translate(-winL, -winT);
            try { source.drawRow(rowCv); } catch (Throwable ignored) {}
            rowCv.restoreToCount(s3);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 可分离盒式模糊（两遍 = 近似高斯），让折射采样拿到平滑渐变而不是像素格。 */
    private void blurBox(int w, int h, int r) {
        if (r <= 0 || blurA == null || blurA.length != w * h) return;
        bgBmp.getPixels(blurA, 0, w, 0, 0, w, h);
        // 一遍横 + 一遍纵（盒式，半径足够覆盖文字高度；Shader 内 13 抽再平滑一次）
        blurH(blurA, blurB, w, h, r);
        blurV(blurB, blurA, w, h, r);
        bgBmp.setPixels(blurA, 0, w, 0, 0, w, h);
    }

    private static int ci(int v, int n) { return v < 0 ? 0 : (v >= n ? n - 1 : v); }

    private static void blurH(int[] in, int[] out, int w, int h, int r) {
        int win = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int k = -r; k <= r; k++) {
                int p = in[row + ci(k, w)];
                sa += (p >>> 24) & 255; sr += (p >> 16) & 255; sg += (p >> 8) & 255; sb += p & 255;
            }
            for (int x = 0; x < w; x++) {
                out[row + x] = ((sa / win) << 24) | ((sr / win) << 16) | ((sg / win) << 8) | (sb / win);
                int rem = in[row + ci(x - r, w)];
                int add = in[row + ci(x + r + 1, w)];
                sa += ((add >>> 24) & 255) - ((rem >>> 24) & 255);
                sr += ((add >> 16) & 255) - ((rem >> 16) & 255);
                sg += ((add >> 8) & 255) - ((rem >> 8) & 255);
                sb += (add & 255) - (rem & 255);
            }
        }
    }

    private static void blurV(int[] in, int[] out, int w, int h, int r) {
        int win = 2 * r + 1;
        for (int x = 0; x < w; x++) {
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int k = -r; k <= r; k++) {
                int p = in[ci(k, h) * w + x];
                sa += (p >>> 24) & 255; sr += (p >> 16) & 255; sg += (p >> 8) & 255; sb += p & 255;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = ((sa / win) << 24) | ((sr / win) << 16) | ((sg / win) << 8) | (sb / win);
                int rem = in[ci(y - r, h) * w + x];
                int add = in[ci(y + r + 1, h) * w + x];
                sa += ((add >>> 24) & 255) - ((rem >>> 24) & 255);
                sr += ((add >> 16) & 255) - ((rem >> 16) & 255);
                sg += ((add >> 8) & 255) - ((rem >> 8) & 255);
                sb += (add & 255) - (rem & 255);
            }
        }
    }

    /** GPU 逐像素透镜（API 33+）：半透明水滴透镜 + 磨砂 + 窄边 SDF 折射/轻微色散 + 柔和反光。 */
    private boolean drawLens(Canvas canvas, float cx, float cy, float halfW, float halfH) {
        try {
            if (gl.bgShader == null || gl.barShader == null || gl.rowShader == null) return false;
            float grow = clamp((s - 1f) / GROW_SPAN, 0f, 1f);
            boolean dark = sDarkBake;
            // 全部由平滑量驱动：常态 dispS=abS=0 → mag=1、refr=0、disp=0、无色散无折射无重影
            float abN = Math.min(1f, abS);
            // 物理色散/折射参数：常态 abS=dispS=0 → 全为 0（干净无折射无色散）
            float refrH = dp(REFR_H_DP) * abN;
            float dispStr = DISP_STR * Math.min(1f, dispS * 0.9f);
            float bevelW = Math.max(2f, dp(BEVEL_DP));
            float mag = 1f + LENS_MAG * abN;
            float rowMag = 1f + ROW_MAG * abN;
            float barW = dark ? 0f : 0.30f;             // 浅色只借一点导航条乳白，主要靠自身冰蓝染色 + 透出内容
            float blurR = Math.max(2f, dp(BLUR_DP));
            float act = Math.min(1f, grow + 0.35f * dispS);
            float spec = dark ? 0.28f + 0.22f * act : 0.30f + 0.26f * act;
            float rimW = Math.max(1.4f, dp(1.15f));

            RuntimeShader sh = gl.shader;
            sh.setInputShader("bg", gl.bgShader);
            sh.setInputShader("bar", gl.barShader);
            sh.setInputShader("fg", gl.rowShader);
            sh.setFloatUniform("center", cx, cy);
            sh.setFloatUniform("halfSize", halfW, halfH);
            sh.setFloatUniform("refractionHeight", refrH);
            sh.setFloatUniform("refractionFalloff", REFR_FALL);
            sh.setFloatUniform("dispersionStrength", dispStr);
            sh.setFloatUniform("bevelWidth", bevelW);
            sh.setFloatUniform("mag", mag);
            sh.setFloatUniform("rowMag", rowMag);
            sh.setFloatUniform("barW", barW);
            sh.setFloatUniform("blurR", blurR);
            sh.setFloatUniform("spec", spec);
            sh.setFloatUniform("rimW", rimW);
            sh.setFloatUniform("sat", DEFAULT_SAT);
            if (dark) {     // 深色：蓝白通透玻璃（保持现状观感）
                sh.setFloatUniform("tintCol", 0.72f, 0.83f, 0.97f);
                sh.setFloatUniform("tintA", 0.26f);
                sh.setFloatUniform("sheen", 0.30f);
                sh.setFloatUniform("thick", 0.10f);
                sh.setFloatUniform("rimCol", 0.92f, 0.96f, 1.0f);
                sh.setFloatUniform("rimA", 0.72f);
            } else {        // 浅色：高透冰蓝玻璃（低 alpha 冷白/浅蓝，不再整块发白）
                sh.setFloatUniform("tintCol", 0.80f, 0.90f, 1.0f);
                sh.setFloatUniform("tintA", 0.20f);
                sh.setFloatUniform("sheen", 0.16f);
                sh.setFloatUniform("thick", 0.12f);
                sh.setFloatUniform("rimCol", 1.0f, 1.0f, 1.0f);
                sh.setFloatUniform("rimA", 0.90f);
            }
            lensPaint.setShader(sh);
            rr.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
            float r = Math.min(halfW, halfH);
            canvas.drawRoundRect(rr, r, r, lensPaint);
            return true;
        } catch (Throwable t) {
            glFailed = true;
            gl = null;
            return false;
        }
    }

    /**
     * 软件降级（API 26~32 或 AGSL 不可用）：预模糊背景（已提饱和）+ 高清导航条底 → 染色 →
     * 图标层常态原样清晰，按压/拖动时 R/G/B 三通道按 ±dx 平移后 ADD 叠回做色散。
     */
    private void drawSoftware(Canvas canvas, float cx, float cy, float halfW, float halfH) {
        rr.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        float r = Math.min(halfW, halfH);
        pillPath.reset();
        pillPath.addRoundRect(rr, r, r, Path.Direction.CW);
        boolean dark = sDarkBake;
        int sl = canvas.save();
        canvas.clipPath(pillPath);
        if (bgBmp != null) canvas.drawBitmap(bgBmp, bgSrc, winDst, fbBgPaint);
        if (barBmp != null && !dark) { fbBarPaint.setAlpha(80); canvas.drawBitmap(barBmp, fullSrc, winDst, fbBarPaint); }
        fbTintPaint.setColor(dark ? 0x42B8D1F5 : 0x4DD6EBFF);
        canvas.drawRect(rr, fbTintPaint);
        if (rowBmp != null) {
            // 文字/图标整层原样绘制：不拆通道、不模糊、不位移
            canvas.drawBitmap(rowBmp, fullSrc, winDst, fbRowPaint);
        }
        canvas.restoreToCount(sl);
        fbRimPaint.setStyle(Paint.Style.STROKE);
        fbRimPaint.setStrokeWidth(Math.max(1f, dp(1.1f)));
        fbRimPaint.setColor(dark ? 0x66DCEBFF : 0xCCFFFFFF);
        float r2 = Math.max(0f, r - fbRimPaint.getStrokeWidth() * 0.5f);
        canvas.drawRoundRect(rr, r2, r2, fbRimPaint);
    }

    /** 导航条白色描边：不进折射/色散采样，1:1 高清裁在胶囊内盖在玻璃之上（单根亮线，不出彩虹横条）。 */
    private void drawBarStroke(Canvas c, float cx, float cy, float halfW, float halfH) {
        if (source == null) return;
        rr.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        float r = Math.min(halfW, halfH);
        pillPath.reset();
        pillPath.addRoundRect(rr, r, r, Path.Direction.CW);
        int s = c.save();
        c.clipPath(pillPath);
        c.translate(-locX, -locY);   // 源层按 window 坐标画；滑块本地 (0,0) 在 window (locX, locY)
        try { source.drawBarStroke(c); } catch (Throwable ignored) {}
        c.restoreToCount(s);
    }

    /** 连采样都做不了时的最终兜底：半透胶囊 + 描边（不崩、不白屏）。 */
    private void drawFlat(Canvas c, float cx, float cy, float halfW, float halfH) {
        rr.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        float r = Math.min(halfW, halfH);
        boolean dark = sDarkBake;
        fbRimPaint.setStyle(Paint.Style.FILL);
        // 干净半透明玻璃（不折射、不读任何旧位图）：新页未布局好时也只是一块清透胶囊
        fbRimPaint.setColor(dark ? 0x40A9C8F2 : 0x59E8F4FF);
        c.drawRoundRect(rr, r, r, fbRimPaint);
        fbRimPaint.setStyle(Paint.Style.STROKE);
        fbRimPaint.setStrokeWidth(Math.max(1f, dp(1.1f)));
        fbRimPaint.setColor(dark ? 0x88E8F4FF : 0xCCFFFFFF);
        float r2 = Math.max(0f, r - fbRimPaint.getStrokeWidth() * 0.5f);
        c.drawRoundRect(rr, r2, r2, fbRimPaint);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        stopLoop();
        super.onDetachedFromWindow();
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float approach(float cur, float target, float dt, float tau) {
        if (tau <= 0f) return target;
        float a = dt / tau;
        if (a > 1f) a = 1f;
        return cur + (target - cur) * a;
    }

    private float density() { return getResources().getDisplayMetrics().density; }

    private float dp(float v) { return v * density(); }
}