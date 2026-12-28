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
import android.widget.FrameLayout;

/* loaded from: classes.dex */
public class GlassThumb extends FrameLayout {
    private static final float AB_MAX = 1.3f;
    private static final String AGSL = "uniform shader bg;\nuniform shader bar;\nuniform shader fg;\nuniform shader edge;\nuniform float2 center;\nuniform float2 halfSize;\nuniform float refractionHeight;\nuniform float refractionFalloff;\nuniform float refractionDir;\nuniform float dispersionStrength;\nuniform float bevelWidth;\nuniform float mag;\nuniform float rowMag;\nuniform float rowOn;\nuniform float edgeMix;\nuniform float edgeScale;\nuniform float diagHi;\nuniform float barW;\nuniform float2 winOrigin;\nuniform float bgK;\nuniform float spec;\nuniform float rimW;\nuniform float sat;\nuniform float sheen;\nuniform float thick;\nuniform float3 tintCol;\nuniform float tintA;\nuniform float3 rimCol;\nuniform float rimA;\nfloat sdRoundRect(float2 p, float2 size, float radius) {\n    float2 q = abs(p) - size + radius;\n    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;\n}\nfloat4 bilinBg(float2 p) {\n    float2 t = (p - winOrigin) * bgK - 0.5;\n    float2 i = floor(t);\n    float2 f = t - i;\n    float4 a = bg.eval(i + float2(0.5, 0.5));\n    float4 b = bg.eval(i + float2(1.5, 0.5));\n    float4 c = bg.eval(i + float2(0.5, 1.5));\n    float4 d = bg.eval(i + float2(1.5, 1.5));\n    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);\n}\nfloat4 bilinBar(float2 p) {\n    float2 t = p - winOrigin - 0.5;\n    float2 i = floor(t);\n    float2 f = t - i;\n    float4 a = bar.eval(i + float2(0.5, 0.5));\n    float4 b = bar.eval(i + float2(1.5, 0.5));\n    float4 c = bar.eval(i + float2(0.5, 1.5));\n    float4 d = bar.eval(i + float2(1.5, 1.5));\n    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);\n}\nfloat4 bilinFg(float2 p) {\n    float2 t = p - winOrigin - 0.5;\n    float2 i = floor(t);\n    float2 f = t - i;\n    float4 a = fg.eval(i + float2(0.5, 0.5));\n    float4 b = fg.eval(i + float2(1.5, 0.5));\n    float4 c = fg.eval(i + float2(0.5, 1.5));\n    float4 d = fg.eval(i + float2(1.5, 1.5));\n    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);\n}\nfloat4 bilinEdge(float2 p) {\n    float2 t = p - winOrigin - 0.5;\n    float2 i = floor(t);\n    float2 f = t - i;\n    float4 a = edge.eval(i + float2(0.5, 0.5));\n    float4 b = edge.eval(i + float2(1.5, 0.5));\n    float4 c = edge.eval(i + float2(0.5, 1.5));\n    float4 d = edge.eval(i + float2(1.5, 1.5));\n    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);\n}\nfloat3 srcAt(float2 c) {\n    float4 b = bilinBg(c);\n    if (barW > 0.0001) {\n        float4 k = bilinBar(c);\n        float ka = k.a * barW;\n        return b.rgb * (1.0 - ka) + k.rgb * barW;\n    }\n    return b.rgb;\n}\nfloat4 main(float2 fragCoord) {\n    float2 p = fragCoord - center;\n    float2 b = halfSize;\n    float radius = min(b.x, b.y);\n    float d = sdRoundRect(p, b, radius);\n    float depth = max(-d, 0.0);\n    float hx = max(b.x - radius, 0.0);\n    float2 v = p - float2(clamp(p.x, -hx, hx), 0.0);\n    float2 normal = normalize(v / max(length(v), 0.0001));\n    float slope = clamp(1.0 - depth / max(bevelWidth, 1.0), 0.0, 1.0);\n    float bend = pow(slope, max(refractionFalloff, 0.001));\n    float2 baseP = p / max(mag, 1.0);\n    float2 dir = normal * (refractionHeight * bend * refractionDir);\n    float2 pR = baseP + dir * (1.0 - dispersionStrength);\n    float2 pG = baseP + dir;\n    float2 pB = baseP + dir * (1.0 + dispersionStrength);\n    float3 bG = srcAt(center + pG);\n    float3 bR = bG;\n    float3 bB = bG;\n    if (dispersionStrength > 0.0001) {\n        bR = srcAt(center + pR);\n        bB = srcAt(center + pB);\n    }\n    float3 col = float3(bR.r, bG.g, bB.b);\n    float lum = dot(col, float3(0.299, 0.587, 0.114));\n    col = clamp(mix(float3(lum), col, sat), 0.0, 1.0);\n    col = mix(col, tintCol, tintA);\n    float diag = (p.x / max(b.x, 1.0)) * (p.y / max(b.y, 1.0));\n    float diagMask = smoothstep(0.05, 0.80, diag);\n    float hiMask = mix(1.0, 0.10 + 0.90 * diagMask, diagHi);\n    float ef = 1.0 - smoothstep(0.0, max(bevelWidth, 1.0), depth);\n    col = mix(col, float3(0.94, 0.975, 1.0), ef * thick * hiMask);\n    float bot = max(normal.y, 0.0) * ef;\n    col = col * (1.0 - 0.18 * bot);\n    float ny = clamp(p.y / max(b.y, 1.0), -1.0, 1.0);\n    float topBand = smoothstep(-0.30, -0.98, ny);\n    float topEdge = max(-normal.y, 0.0) * ef;\n    col = col + float3(1.0) * (0.45 * topBand * sheen + 0.55 * topEdge * sheen) * hiMask;\n    if (edgeMix > 0.0001) {\n        float2 eBase = center + p * edgeScale - normal * (refractionHeight * 0.12 * bend);\n        float2 eOff = normal * (refractionHeight * 0.18 * bend * dispersionStrength);\n        float4 eR = bilinEdge(eBase + eOff);\n        float4 eG = bilinEdge(eBase);\n        float4 eB = bilinEdge(eBase - eOff);\n        float3 edgeCol = float3(eR.r, eG.g, eB.b);\n        float3 edgeA = float3(eR.a, eG.a, eB.a) * edgeMix;\n        col = col * (1.0 - edgeA) + edgeCol * edgeMix;\n    }\n    if (rowOn > 0.0001) {\n        float2 fgBase = p / max(rowMag, 1.0);\n        float fgBand = clamp(1.0 - depth / max(bevelWidth * 1.8, 1.0), 0.0, 1.0);\n        float fgBend = pow(fgBand, max(refractionFalloff, 0.001));\n        float2 fgDir = -normal * (refractionHeight * fgBend * 0.35);\n        float4 fG = bilinFg(center + fgBase + fgDir);\n        float4 fR = fG;\n        float4 fB = fG;\n        if (dispersionStrength > 0.0001) {\n            fR = bilinFg(center + fgBase + fgDir * (1.0 - dispersionStrength));\n            fB = bilinFg(center + fgBase + fgDir * (1.0 + dispersionStrength));\n        }\n        float3 rowCol = float3(fR.r, fG.g, fB.b);\n        float3 rowA = float3(fR.a, fG.a, fB.a);\n        col = col * (1.0 - rowA) + rowCol;\n    }\n    float2 L = normalize(float2(-0.35, -1.0));\n    float ndl = max(dot(normal, L), 0.0);\n    float specEdge = 1.0 - smoothstep(0.0, rimW * 2.4, depth);\n    col = col + float3(1.0) * (pow(ndl, 2.0) * specEdge * spec * hiMask);\n    float band = 1.0 - smoothstep(0.0, rimW * 1.15, depth);\n    col = mix(col, rimCol, band * rimA * (0.55 + 0.45 * ndl) * hiMask);\n    return float4(clamp(col, 0.0, 1.0), 1.0);\n}\n";
    private static final float BAR_DISP = 0.16f;
    private static final float BEVEL_DP = 12.0f;
    private static final float BLUR_DP = 5.0f;
    private static final float C_DRAG = 20.5f;
    private static final float C_S = 18.0f;
    private static final float C_SHAPE_DRAG = 10.5f;
    private static final float C_SHAPE_REST = 22.0f;
    private static final float C_SNAP_FAST = 46.0f;
    private static final float C_SNAP_SLOW = 57.0f;
    private static final float DEFAULT_SAT = 1.4f;
    private static final float DISP_MAX = 1.3f;
    private static final float DRAG_FF = 0.35f;
    private static final float DS_BG = 0.5f;
    private static final float GROW_SPAN = 0.39999998f;
    private static final float K_DRAG = 250.0f;
    private static final float K_S = 300.0f;
    private static final float K_SHAPE = 190.0f;
    private static final float K_SNAP = 900.0f;
    private static final float LENS_MAG = 0.2f;
    private static final float PROJECT_S = 0.22f;
    private static final float ROW_MAG = 0.1f;
    private static final float SCALE_PRESS = 1.4f;
    private static final float STRETCH_V = 7800.0f;
    private static final float ST_MAX = 0.2f;
    private static final float ST_MIN = -0.15f;
    private static final float TAU_DISP = 0.12f;
    private static final float TAU_V = 0.09f;
    private static final float THUMB_DISP = 0.75f;
    private float abS;
    private Bitmap barBmp;
    private Canvas barCv;
    private float base;
    private Bitmap bgBmp;
    private Canvas bgCv;
    private final Rect bgSrc;
    private int[] blurA;
    private int[] blurB;
    private float cX;
    private boolean darkTheme;
    private boolean dirtyAll;
    private boolean dirtyBg;
    private float dispS;
    private boolean dragging;
    private Bitmap edgeBmp;
    private Canvas edgeCv;
    private final Paint fbBPaint;
    private final Paint fbBarPaint;
    private final Paint fbBgPaint;
    private final Paint fbGPaint;
    private final Paint fbRPaint;
    private final Paint fbRimPaint;
    private final Paint fbRowPaint;
    private final Paint fbTintPaint;
    private float fingerV;
    private final Rect fullSrc;
    private Gl gl;
    private boolean glFailed;
    private int glFails;
    private float itemW;
    private long lastNs;
    private final Paint lensPaint;
    private boolean looping;
    private float maxX;
    private float minX;
    private boolean pendingRelease;
    private final Path pillPath;
    private float restAb;
    private float restDisp;
    private Bitmap rowBmp;
    private Canvas rowCv;
    private final RectF rr;
    private float s;
    private float shapeS;
    private float shapeVS;
    private Source source;
    private boolean staticGlass;
    private final Runnable step;
    private float targetX;
    private float vS;
    private float vs;
    private float vx;
    private float winB;
    private final RectF winDst;
    private float winL;
    private float winR;
    private float winT;
    private float x;

    public interface Source {
        void drawBackdrop(Canvas canvas);

        void drawBar(Canvas canvas);

        void drawBarStroke(Canvas canvas);

        void drawRow(Canvas canvas);
    }

    static /* synthetic */ float access$1216(GlassThumb glassThumb, float f) {
        float f2 = glassThumb.vs + f;
        glassThumb.vs = f2;
        return f2;
    }

    static /* synthetic */ float access$1316(GlassThumb glassThumb, float f) {
        float f2 = glassThumb.s + f;
        glassThumb.s = f2;
        return f2;
    }

    static /* synthetic */ float access$1716(GlassThumb glassThumb, float f) {
        float f2 = glassThumb.shapeS + f;
        glassThumb.shapeS = f2;
        return f2;
    }

    static /* synthetic */ float access$1816(GlassThumb glassThumb, float f) {
        float f2 = glassThumb.shapeVS + f;
        glassThumb.shapeVS = f2;
        return f2;
    }

    static /* synthetic */ float access$316(GlassThumb glassThumb, float f) {
        float f2 = glassThumb.x + f;
        glassThumb.x = f2;
        return f2;
    }

    static /* synthetic */ float access$516(GlassThumb glassThumb, float f) {
        float f2 = glassThumb.vx + f;
        glassThumb.vx = f2;
        return f2;
    }

    public void setDark(boolean z) {
        this.darkTheme = z;
        invalidate();
    }

    public void invalidateBackdrop() {
        this.dirtyBg = true;
        super.invalidate();
    }

    /** 重新武装 GL 与背板采样：截屏（软件画布）或一次瞬时异常之后可恢复玻璃材质。 */
    public void resetGlass() {
        this.glFailed = false;
        this.glFails = 0;
        this.gl = null;
        this.dirtyAll = true;
        this.dirtyBg = true;
        super.invalidate();
    }

    /** 只取一次背板（软件画布/截图路径用，不碰 GL，不清缓存）。 */
    public void captureOnce() {
        try {
            if (getWidth() > 0 && getHeight() > 0 && this.source != null) {
                capture(getWidth() / 2.0f, getHeight() / 2.0f);
            }
        } catch (Throwable th) {
        }
    }

    @Override // android.view.View
    public void invalidate() {
        this.dirtyAll = true;
        this.dirtyBg = true;
        super.invalidate();
    }

    private static final class Gl {
        BitmapShader barShader;
        BitmapShader bgShader;
        BitmapShader rowShader;
        final Matrix bgM = new Matrix();
        final Matrix hiM = new Matrix();
        final RuntimeShader shader = new RuntimeShader(GlassThumb.AGSL);
        final Bitmap emptyBmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        BitmapShader edgeShader = new BitmapShader(this.emptyBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);

        Gl() {
            GlassThumb.linear(this.edgeShader);
        }
    }

    public GlassThumb(Context context) {
        super(context);
        this.s = 1.0f;
        this.base = 1.0f;
        this.dispS = 0.0f;
        this.abS = 0.0f;
        this.restAb = 0.0f;
        this.restDisp = 0.0f;
        this.fingerV = 0.0f;
        this.cX = C_SNAP_SLOW;
        this.itemW = 320.0f;
        this.minX = Float.NEGATIVE_INFINITY;
        this.maxX = Float.POSITIVE_INFINITY;
        this.darkTheme = false;
        this.lensPaint = new Paint(7);
        this.fbBgPaint = new Paint(6);
        this.fbBarPaint = new Paint(6);
        this.fbRowPaint = new Paint(6);
        this.fbRPaint = new Paint(6);
        this.fbGPaint = new Paint(6);
        this.fbBPaint = new Paint(6);
        this.fbRimPaint = new Paint(1);
        this.fbTintPaint = new Paint(1);
        this.rr = new RectF();
        this.bgSrc = new Rect();
        this.fullSrc = new Rect();
        this.winDst = new RectF();
        this.pillPath = new Path();
        this.dirtyAll = true;
        this.dirtyBg = true;
        this.step = new Runnable() { // from class: com.keyflow.GlassThumb.1
            @Override // java.lang.Runnable
            public void run() {
                long nanoTime = System.nanoTime();
                if (GlassThumb.this.lastNs == 0) {
                    GlassThumb.this.lastNs = nanoTime;
                }
                float f = (nanoTime - GlassThumb.this.lastNs) / 1.0E9f;
                GlassThumb.this.lastNs = nanoTime;
                if (f < 0.008f) {
                    f = 0.008f;
                }
                if (f > 0.032f) {
                    f = 0.032f;
                }
                if (GlassThumb.this.dragging) {
                    GlassThumb.access$516(GlassThumb.this, (((GlassThumb.this.x - GlassThumb.this.targetX) * (-250.0f)) - ((GlassThumb.this.vx - (GlassThumb.this.fingerV * GlassThumb.DRAG_FF)) * GlassThumb.C_DRAG)) * f);
                    GlassThumb.access$316(GlassThumb.this, GlassThumb.this.vx * f);
                } else {
                    GlassThumb.access$516(GlassThumb.this, (((GlassThumb.this.x - GlassThumb.this.targetX) * (-900.0f)) - (GlassThumb.this.cX * GlassThumb.this.vx)) * f);
                    GlassThumb.access$316(GlassThumb.this, GlassThumb.this.vx * f);
                }
                if (GlassThumb.this.x < GlassThumb.this.minX) {
                    GlassThumb.this.x = GlassThumb.this.minX;
                    if (GlassThumb.this.vx < 0.0f) {
                        GlassThumb.this.vx = 0.0f;
                    }
                }
                if (GlassThumb.this.x > GlassThumb.this.maxX) {
                    GlassThumb.this.x = GlassThumb.this.maxX;
                    if (GlassThumb.this.vx > 0.0f) {
                        GlassThumb.this.vx = 0.0f;
                    }
                }
                if (GlassThumb.this.pendingRelease && !GlassThumb.this.dragging && Math.abs(GlassThumb.this.x - GlassThumb.this.targetX) < 0.6f && Math.abs(GlassThumb.this.vx) < 24.0f) {
                    GlassThumb.this.pendingRelease = false;
                    GlassThumb.this.base = 1.0f;
                    GlassThumb.this.vs = 0.0f;
                }
                GlassThumb.access$1216(GlassThumb.this, (((GlassThumb.this.s - GlassThumb.this.base) * (-300.0f)) - (GlassThumb.this.vs * GlassThumb.C_S)) * f);
                GlassThumb.access$1316(GlassThumb.this, GlassThumb.this.vs * f);
                if (GlassThumb.this.s < 0.85f) {
                    GlassThumb.this.s = 0.85f;
                    GlassThumb.this.vs = 0.0f;
                }
                if (!GlassThumb.this.dragging) {
                    GlassThumb.this.vS = GlassThumb.approach(GlassThumb.this.vS, GlassThumb.this.vx, f, GlassThumb.TAU_V);
                }
                GlassThumb.access$1816(GlassThumb.this, (((GlassThumb.this.shapeS - (GlassThumb.this.dragging ? GlassThumb.clamp(GlassThumb.this.vS / GlassThumb.STRETCH_V, GlassThumb.ST_MIN, 0.2f) : 0.0f)) * (-190.0f)) - ((GlassThumb.this.dragging ? GlassThumb.C_SHAPE_DRAG : GlassThumb.C_SHAPE_REST) * GlassThumb.this.shapeVS)) * f);
                GlassThumb.access$1716(GlassThumb.this, GlassThumb.this.shapeVS * f);
                float clamp = GlassThumb.clamp((GlassThumb.this.s - 1.0f) / GlassThumb.GROW_SPAN, 0.0f, 1.0f);
                float clamp2 = GlassThumb.clamp(Math.abs(GlassThumb.this.vS) / 1800.0f, 0.0f, 1.0f);
                float clamp3 = GlassThumb.clamp((1.5f * clamp) + (0.6f * clamp2), 0.0f, 1.3f);
                float clamp4 = GlassThumb.clamp((clamp * 1.0f) + (clamp2 * GlassThumb.DS_BG), 0.0f, 1.3f);
                GlassThumb.this.dispS = GlassThumb.approach(GlassThumb.this.dispS, clamp3, f, GlassThumb.TAU_DISP);
                GlassThumb.this.abS = GlassThumb.approach(GlassThumb.this.abS, clamp4, f, GlassThumb.TAU_DISP);
                GlassThumb.this.apply();
                if (Math.abs(GlassThumb.this.x - GlassThumb.this.targetX) < GlassThumb.DS_BG && Math.abs(GlassThumb.this.vx) < 8.0f && Math.abs(GlassThumb.this.s - GlassThumb.this.base) < 0.003f && Math.abs(GlassThumb.this.vs) < 0.04f && Math.abs(GlassThumb.this.shapeS) < 0.002f && Math.abs(GlassThumb.this.shapeVS) < 0.03f && Math.abs(GlassThumb.this.vS) < 6.0f && GlassThumb.this.dispS < 0.008f && GlassThumb.this.abS < 0.008f) {
                    GlassThumb.this.x = GlassThumb.this.targetX;
                    GlassThumb.this.vx = 0.0f;
                    GlassThumb.this.vS = 0.0f;
                    GlassThumb.this.shapeS = 0.0f;
                    GlassThumb.this.shapeVS = 0.0f;
                    GlassThumb.this.dispS = 0.0f;
                    GlassThumb.this.abS = 0.0f;
                    GlassThumb.this.s = GlassThumb.this.base;
                    GlassThumb.this.vs = 0.0f;
                    GlassThumb.this.apply();
                    GlassThumb.this.looping = false;
                    GlassThumb.this.lastNs = 0L;
                    return;
                }
                GlassThumb.this.postOnAnimation(this);
            }
        };
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setSaturation(1.4f);
        this.fbBgPaint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
        this.fbRPaint.setColorFilter(channelFilter(0));
        this.fbGPaint.setColorFilter(channelFilter(1));
        this.fbBPaint.setColorFilter(channelFilter(2));
        this.fbRPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        this.fbGPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        this.fbBPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
    }

    private static ColorMatrixColorFilter channelFilter(int i) {
        float[] fArr = new float[20];
        fArr[(i * 5) + i] = 1.0f;
        fArr[18] = 1.0f;
        return new ColorMatrixColorFilter(fArr);
    }

    public void setSource(Source source) {
        this.source = source;
    }

    public void setItemW(float f) {
        this.itemW = Math.max(1.0f, f);
    }

    public void setTravelLimits(float f, float f2) {
        this.minX = f;
        this.maxX = f2;
        if (this.x < this.minX) {
            this.x = this.minX;
        }
        if (this.x > this.maxX) {
            this.x = this.maxX;
        }
    }

    public float velocity() {
        return this.vS;
    }

    public void setRestOptics(float f, float f2) {
        this.restAb = clamp(f, 0.0f, 1.0f);
        this.restDisp = clamp(f2, 0.0f, 1.0f);
        invalidate();
    }

    public void setStaticGlass(boolean z) {
        this.staticGlass = z;
        invalidate();
    }

    public void installRim() {
        removeAllViews();
    }

    public void jumpTo(float f) {
        stopLoop();
        this.x = f;
        this.targetX = f;
        this.vx = 0.0f;
        this.vS = 0.0f;
        this.shapeS = 0.0f;
        this.shapeVS = 0.0f;
        this.dispS = 0.0f;
        this.abS = 0.0f;
        this.pendingRelease = false;
        this.base = 1.0f;
        this.s = 1.0f;
        this.vs = 0.0f;
        apply();
    }

    public void springFrom(float f, float f2) {
        this.x = f;
        this.vx = f2;
        this.vS = f2;
        this.targetX = f;
        startLoop();
    }

    public void springTo(float f, boolean z) {
        this.targetX = Math.max(this.minX, Math.min(this.maxX, f));
        this.cX = z ? C_SNAP_FAST : C_SNAP_SLOW;
        startLoop();
    }

    public void springTo(float f) {
        springTo(f, false);
    }

    public void press(boolean z) {
        this.dragging = false;
        this.pendingRelease = false;
        this.base = z ? 1.4f : 1.0f;
        this.vs = 0.0f;
        if (z && this.s < 1.0f) {
            this.s = 1.0f;
        }
        startLoop();
    }

    public void dragTo(float f, float f2) {
        this.dragging = true;
        this.targetX = Math.max(this.minX, Math.min(this.maxX, f));
        this.fingerV = f2;
        this.vS = approach(this.vS, f2, 0.016666668f, TAU_V);
        startLoop();
    }

    public void deferRelease() {
        this.pendingRelease = true;
        startLoop();
    }

    public int project(int i) {
        return Math.max(0, Math.min(Math.max(0, i - 1), Math.round((this.x + (this.fingerV * PROJECT_S)) / this.itemW)));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void apply() {
        if (getWidth() > 0) {
            setPivotX(getWidth() / 2.0f);
            setPivotY(getHeight() / 2.0f);
        }
        setTranslationX(this.x);
        setTranslationY(0.0f);
        invalidate();
    }

    private void startLoop() {
        if (this.looping) {
            return;
        }
        this.looping = true;
        this.lastNs = 0L;
        postOnAnimation(this.step);
    }

    private void stopLoop() {
        this.looping = false;
        this.lastNs = 0L;
        removeCallbacks(this.step);
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void dispatchDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            super.dispatchDraw(canvas);
            return;
        }
        float clamp = clamp(this.shapeS, ST_MIN, 0.2f);
        float f = width / 2.0f;
        float f2 = height / 2.0f;
        float f3 = this.s * f * (clamp + 1.0f);
        float f4 = this.s * f2 * (1.0f - (clamp * 0.55f));
        if (!canvas.isHardwareAccelerated()) {
            boolean zOff = this.source != null && capture(f, f2);
            if (zOff) {
                drawSoftware(canvas, f, f2, f3, f4);
            } else {
                drawFlat(canvas, f, f2, f3, f4);
            }
            super.dispatchDraw(canvas);
            return;
        }
        try {
            boolean ensureGl = ensureGl();
            boolean z = this.source != null && capture(f, f2);
            if (!z || !ensureGl || !drawLens(canvas, f, f2, f3, f4)) {
                if (z) {
                    drawSoftware(canvas, f, f2, f3, f4);
                } else {
                    drawFlat(canvas, f, f2, f3, f4);
                }
            }
            this.glFails = 0;
        } catch (Throwable th) {
            this.glFailed = true;
            this.gl = null;
            try {
                drawFlat(canvas, f, f2, f3, f4);
            } catch (Throwable th2) {
            }
        }
        super.dispatchDraw(canvas);
    }

    private boolean ensureGl() {
        if (this.gl != null) {
            return true;
        }
        if (this.glFailed || Build.VERSION.SDK_INT < 33) {
            return false;
        }
        try {
            this.gl = new Gl();
            return true;
        } catch (Throwable th) {
            this.glFailed = true;
            return false;
        }
    }

    /* JADX WARN: Can't wrap try/catch for region: R(40:0|1|2|3|(1:5)(1:98)|6|(1:8)(1:97)|9|(1:11)(1:96)|12|(18:23|24|(2:29|(1:31))|32|(2:36|(11:42|(1:44)(1:77)|45|46|47|48|(1:50)(1:74)|51|(8:53|54|55|56|57|58|59|(4:61|62|63|64))|71|72)(1:40))|78|(1:38)|42|(0)(0)|45|46|47|48|(0)(0)|51|(0)|71|72)|79|(1:81)|82|(1:84)|85|(1:87)|88|(1:90)|91|(1:93)(1:95)|94|24|(2:29|(0))|32|(13:36|(0)|42|(0)(0)|45|46|47|48|(0)(0)|51|(0)|71|72)|78|(0)|42|(0)(0)|45|46|47|48|(0)(0)|51|(0)|71|72|(1:(0))) */
    /* JADX WARN: Removed duplicated region for block: B:31:0x019b A[Catch: all -> 0x02a3, TryCatch #0 {all -> 0x02a3, blocks: (B:3:0x0001, B:6:0x000a, B:9:0x0021, B:12:0x0030, B:14:0x0091, B:16:0x0099, B:18:0x00a1, B:20:0x00a9, B:24:0x0149, B:27:0x014f, B:29:0x0155, B:31:0x019b, B:32:0x01b1, B:38:0x01d1, B:42:0x01d6, B:45:0x01e3, B:48:0x0207, B:51:0x0216, B:53:0x0228, B:56:0x0249, B:59:0x026f, B:61:0x0278, B:64:0x0299, B:71:0x029e, B:79:0x00b5, B:81:0x00b9, B:82:0x00be, B:84:0x00c2, B:85:0x00c7, B:87:0x00cb, B:88:0x00d0, B:90:0x00d4, B:91:0x00d9, B:93:0x0110, B:94:0x0127, B:95:0x0122), top: B:2:0x0001 }] */
    /* JADX WARN: Removed duplicated region for block: B:38:0x01d1 A[Catch: all -> 0x02a3, TryCatch #0 {all -> 0x02a3, blocks: (B:3:0x0001, B:6:0x000a, B:9:0x0021, B:12:0x0030, B:14:0x0091, B:16:0x0099, B:18:0x00a1, B:20:0x00a9, B:24:0x0149, B:27:0x014f, B:29:0x0155, B:31:0x019b, B:32:0x01b1, B:38:0x01d1, B:42:0x01d6, B:45:0x01e3, B:48:0x0207, B:51:0x0216, B:53:0x0228, B:56:0x0249, B:59:0x026f, B:61:0x0278, B:64:0x0299, B:71:0x029e, B:79:0x00b5, B:81:0x00b9, B:82:0x00be, B:84:0x00c2, B:85:0x00c7, B:87:0x00cb, B:88:0x00d0, B:90:0x00d4, B:91:0x00d9, B:93:0x0110, B:94:0x0127, B:95:0x0122), top: B:2:0x0001 }] */
    /* JADX WARN: Removed duplicated region for block: B:44:0x01dc  */
    /* JADX WARN: Removed duplicated region for block: B:50:0x0210  */
    /* JADX WARN: Removed duplicated region for block: B:53:0x0228 A[Catch: all -> 0x02a3, TRY_LEAVE, TryCatch #0 {all -> 0x02a3, blocks: (B:3:0x0001, B:6:0x000a, B:9:0x0021, B:12:0x0030, B:14:0x0091, B:16:0x0099, B:18:0x00a1, B:20:0x00a9, B:24:0x0149, B:27:0x014f, B:29:0x0155, B:31:0x019b, B:32:0x01b1, B:38:0x01d1, B:42:0x01d6, B:45:0x01e3, B:48:0x0207, B:51:0x0216, B:53:0x0228, B:56:0x0249, B:59:0x026f, B:61:0x0278, B:64:0x0299, B:71:0x029e, B:79:0x00b5, B:81:0x00b9, B:82:0x00be, B:84:0x00c2, B:85:0x00c7, B:87:0x00cb, B:88:0x00d0, B:90:0x00d4, B:91:0x00d9, B:93:0x0110, B:94:0x0127, B:95:0x0122), top: B:2:0x0001 }] */
    /* JADX WARN: Removed duplicated region for block: B:74:0x0214  */
    /* JADX WARN: Removed duplicated region for block: B:77:0x01e0  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private boolean capture(float f, float f2) {
        boolean z;
        boolean z2;
        try {
            float dp = dp(this.staticGlass ? 16.0f : C_S);
            float f3 = 1.0f;
            float width = (getWidth() / 2.0f) * (this.staticGlass ? 1.0f : 1.6800001f);
            float height = getHeight() / 2.0f;
            if (!this.staticGlass) {
                f3 = 1.4f;
            }
            float f4 = height * f3;
            this.winL = (float) Math.floor((f - width) - dp);
            this.winT = (float) Math.floor((f2 - f4) - dp);
            this.winR = (float) Math.ceil(f + width + dp);
            this.winB = (float) Math.ceil(f2 + f4 + dp);
            int max = Math.max(1, Math.round(this.winR - this.winL));
            int max2 = Math.max(1, Math.round(this.winB - this.winT));
            int max3 = Math.max(1, Math.round(max * DS_BG));
            int max4 = Math.max(1, Math.round(max2 * DS_BG));
            if (this.bgBmp != null && this.bgBmp.getWidth() == max3 && this.bgBmp.getHeight() == max4 && this.rowBmp.getWidth() == max && this.rowBmp.getHeight() == max2) {
                z = false;
                if (this.gl != null && (z || this.gl.bgShader == null)) {
                    this.gl.bgShader = new BitmapShader(this.bgBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    this.gl.barShader = new BitmapShader(this.barBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    this.gl.rowShader = new BitmapShader(this.rowBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    linear(this.gl.bgShader);
                    linear(this.gl.barShader);
                    linear(this.gl.rowShader);
                    if (this.edgeBmp != null) {
                        this.gl.edgeShader = new BitmapShader(this.edgeBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                        linear(this.gl.edgeShader);
                    }
                }
                float left = getLeft() + getTranslationX();
                float top = getTop() + getTranslationY();
                if (!this.dirtyAll && !z) {
                    z2 = false;
                    if (z2 && !this.dirtyBg) {
                        return true;
                    }
                    this.bgBmp.eraseColor(!this.darkTheme ? -16118510 : -2299915);
                    int save = this.bgCv.save();
                    this.bgCv.scale(DS_BG, DS_BG);
                    this.bgCv.translate(-(this.winL + left), -(this.winT + top));
                    this.source.drawBackdrop(this.bgCv);
                    this.bgCv.restoreToCount(save);
                    blurBox(max3, max4, Math.max(1, Math.round(dp(!this.staticGlass ? 2.2f : 4.0f) * DS_BG)));
                    if (z2) {
                        this.barBmp.eraseColor(0);
                        int save2 = this.barCv.save();
                        this.barCv.translate(-(this.winL + left), -(this.winT + top));
                        try {
                            this.source.drawBar(this.barCv);
                        } catch (Throwable th) {
                        }
                        this.barCv.restoreToCount(save2);
                        this.rowBmp.eraseColor(0);
                        int save3 = this.rowCv.save();
                        this.rowCv.translate(-(this.winL + left), -(this.winT + top));
                        try {
                            this.source.drawRow(this.rowCv);
                        } catch (Throwable th2) {
                        }
                        this.rowCv.restoreToCount(save3);
                        if (this.edgeBmp != null) {
                            this.edgeBmp.eraseColor(0);
                            int save4 = this.edgeCv.save();
                            this.edgeCv.translate(-(left + this.winL), -(top + this.winT));
                            try {
                                this.source.drawBarStroke(this.edgeCv);
                            } catch (Throwable th3) {
                            }
                            this.edgeCv.restoreToCount(save4);
                        }
                    }
                    this.dirtyAll = false;
                    this.dirtyBg = false;
                    return true;
                }
                z2 = true;
                if (z2) {
                }
                this.bgBmp.eraseColor(!this.darkTheme ? -16118510 : -2299915);
                int save5 = this.bgCv.save();
                this.bgCv.scale(DS_BG, DS_BG);
                this.bgCv.translate(-(this.winL + left), -(this.winT + top));
                this.source.drawBackdrop(this.bgCv);
                this.bgCv.restoreToCount(save5);
                blurBox(max3, max4, Math.max(1, Math.round(dp(!this.staticGlass ? 2.2f : 4.0f) * DS_BG)));
                if (z2) {
                }
                this.dirtyAll = false;
                this.dirtyBg = false;
                return true;
            }
            if (this.bgBmp != null) {
                this.bgBmp.recycle();
            }
            if (this.barBmp != null) {
                this.barBmp.recycle();
            }
            if (this.rowBmp != null) {
                this.rowBmp.recycle();
            }
            if (this.edgeBmp != null) {
                this.edgeBmp.recycle();
            }
            this.bgBmp = Bitmap.createBitmap(max3, max4, Bitmap.Config.ARGB_8888);
            this.bgCv = new Canvas(this.bgBmp);
            this.barBmp = Bitmap.createBitmap(max, max2, Bitmap.Config.ARGB_8888);
            this.barCv = new Canvas(this.barBmp);
            this.rowBmp = Bitmap.createBitmap(max, max2, Bitmap.Config.ARGB_8888);
            this.rowCv = new Canvas(this.rowBmp);
            if (!this.staticGlass) {
                this.edgeBmp = Bitmap.createBitmap(max, max2, Bitmap.Config.ARGB_8888);
                this.edgeCv = new Canvas(this.edgeBmp);
            } else {
                this.edgeBmp = null;
                this.edgeCv = null;
            }
            this.bgSrc.set(0, 0, max3, max4);
            this.fullSrc.set(0, 0, max, max2);
            this.winDst.set(this.winL, this.winT, this.winR, this.winB);
            int i = max3 * max4;
            this.blurA = new int[i];
            this.blurB = new int[i];
            z = true;
            if (this.gl != null) {
                this.gl.bgShader = new BitmapShader(this.bgBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                this.gl.barShader = new BitmapShader(this.barBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                this.gl.rowShader = new BitmapShader(this.rowBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                linear(this.gl.bgShader);
                linear(this.gl.barShader);
                linear(this.gl.rowShader);
                if (this.edgeBmp != null) {
                }
            }
            float left2 = getLeft() + getTranslationX();
            float top2 = getTop() + getTranslationY();
            if (!this.dirtyAll) {
                z2 = false;
                if (z2) {
                }
                this.bgBmp.eraseColor(!this.darkTheme ? -16118510 : -2299915);
                int save52 = this.bgCv.save();
                this.bgCv.scale(DS_BG, DS_BG);
                this.bgCv.translate(-(this.winL + left2), -(this.winT + top2));
                this.source.drawBackdrop(this.bgCv);
                this.bgCv.restoreToCount(save52);
                blurBox(max3, max4, Math.max(1, Math.round(dp(!this.staticGlass ? 2.2f : 4.0f) * DS_BG)));
                if (z2) {
                }
                this.dirtyAll = false;
                this.dirtyBg = false;
                return true;
            }
            z2 = true;
            if (z2) {
            }
            this.bgBmp.eraseColor(!this.darkTheme ? -16118510 : -2299915);
            int save522 = this.bgCv.save();
            this.bgCv.scale(DS_BG, DS_BG);
            this.bgCv.translate(-(this.winL + left2), -(this.winT + top2));
            this.source.drawBackdrop(this.bgCv);
            this.bgCv.restoreToCount(save522);
            blurBox(max3, max4, Math.max(1, Math.round(dp(!this.staticGlass ? 2.2f : 4.0f) * DS_BG)));
            if (z2) {
            }
            this.dirtyAll = false;
            this.dirtyBg = false;
            return true;
        } catch (Throwable th4) {
            return false;
        }
    }

    private void blurBox(int i, int i2, int i3) {
        if (i3 <= 0 || this.blurA == null || this.blurA.length != i * i2) {
            return;
        }
        this.bgBmp.getPixels(this.blurA, 0, i, 0, 0, i, i2);
        for (int i4 = 0; i4 < 2; i4++) {
            blurH(this.blurA, this.blurB, i, i2, i3);
            blurV(this.blurB, this.blurA, i, i2, i3);
        }
        this.bgBmp.setPixels(this.blurA, 0, i, 0, 0, i, i2);
    }

    private static int ci(int i, int i2) {
        if (i < 0) {
            return 0;
        }
        return i >= i2 ? i2 - 1 : i;
    }

    private static void blurH(int[] iArr, int[] iArr2, int i, int i2, int i3) {
        int i4 = (i3 * 2) + 1;
        for (int i5 = 0; i5 < i2; i5++) {
            int i6 = i5 * i;
            int i7 = 0;
            int i8 = 0;
            int i9 = 0;
            int i10 = 0;
            for (int i11 = -i3; i11 <= i3; i11++) {
                int i12 = iArr[ci(i11, i) + i6];
                i7 += (i12 >>> 24) & 255;
                i8 += (i12 >> 16) & 255;
                i9 += (i12 >> 8) & 255;
                i10 += i12 & 255;
            }
            for (int i13 = 0; i13 < i; i13++) {
                iArr2[i6 + i13] = ((i7 / i4) << 24) | ((i8 / i4) << 16) | ((i9 / i4) << 8) | (i10 / i4);
                int i14 = iArr[ci(i13 - i3, i) + i6];
                int i15 = iArr[ci(i13 + i3 + 1, i) + i6];
                i7 += ((i15 >>> 24) & 255) - ((i14 >>> 24) & 255);
                i8 += ((i15 >> 16) & 255) - ((i14 >> 16) & 255);
                i9 += ((i15 >> 8) & 255) - ((i14 >> 8) & 255);
                i10 += (i15 & 255) - (i14 & 255);
            }
        }
    }

    private static void blurV(int[] iArr, int[] iArr2, int i, int i2, int i3) {
        int i4 = (i3 * 2) + 1;
        for (int i5 = 0; i5 < i; i5++) {
            int i6 = 0;
            int i7 = 0;
            int i8 = 0;
            int i9 = 0;
            for (int i10 = -i3; i10 <= i3; i10++) {
                int i11 = iArr[(ci(i10, i2) * i) + i5];
                i6 += (i11 >>> 24) & 255;
                i7 += (i11 >> 16) & 255;
                i8 += (i11 >> 8) & 255;
                i9 += i11 & 255;
            }
            for (int i12 = 0; i12 < i2; i12++) {
                iArr2[(i12 * i) + i5] = ((i6 / i4) << 24) | ((i7 / i4) << 16) | ((i8 / i4) << 8) | (i9 / i4);
                int i13 = iArr[(ci(i12 - i3, i2) * i) + i5];
                int i14 = iArr[(ci(i12 + i3 + 1, i2) * i) + i5];
                i6 += ((i14 >>> 24) & 255) - ((i13 >>> 24) & 255);
                i7 += ((i14 >> 16) & 255) - ((i13 >> 16) & 255);
                i8 += ((i14 >> 8) & 255) - ((i13 >> 8) & 255);
                i9 += (i14 & 255) - (i13 & 255);
            }
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:26:0x009b  */
    /* JADX WARN: Removed duplicated region for block: B:29:0x0105  */
    /* JADX WARN: Removed duplicated region for block: B:32:0x0127  */
    /* JADX WARN: Removed duplicated region for block: B:35:0x0134  */
    /* JADX WARN: Removed duplicated region for block: B:38:0x014c  */
    /* JADX WARN: Removed duplicated region for block: B:42:0x0190  */
    /* JADX WARN: Removed duplicated region for block: B:62:0x01d2 A[Catch: all -> 0x023b, TryCatch #0 {all -> 0x023b, blocks: (B:3:0x000a, B:5:0x0010, B:7:0x0016, B:12:0x001e, B:15:0x004d, B:18:0x0056, B:20:0x007a, B:24:0x0083, B:27:0x00ae, B:30:0x010a, B:33:0x012b, B:36:0x0137, B:39:0x0150, B:43:0x0196, B:46:0x01a0, B:49:0x01ad, B:52:0x01b7, B:55:0x01ce, B:56:0x021a, B:62:0x01d2, B:64:0x01d6, B:65:0x01f6, B:68:0x01fd, B:71:0x0208, B:73:0x0214, B:76:0x01e5, B:82:0x00a1, B:83:0x00aa, B:86:0x004a), top: B:2:0x000a }] */
    /* JADX WARN: Removed duplicated region for block: B:77:0x014f  */
    /* JADX WARN: Removed duplicated region for block: B:78:0x0136  */
    /* JADX WARN: Removed duplicated region for block: B:79:0x0129  */
    /* JADX WARN: Removed duplicated region for block: B:80:0x0108  */
    /* JADX WARN: Removed duplicated region for block: B:81:0x009f  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private boolean drawLens(Canvas canvas, float f, float f2, float f3, float f4) {
        try {
            if (this.gl.bgShader != null && this.gl.barShader != null && this.gl.rowShader != null) {
                float clamp = clamp((this.s - 1.0f) / GROW_SPAN, 0.0f, 1.0f);
                boolean z = this.darkTheme;
                float min = Math.min(1.0f, this.abS + this.restAb);
                float min2 = this.staticGlass ? 0.0f : Math.min(1.0f, (this.dispS * 0.9f) + this.restDisp) * THUMB_DISP;
                float dp = dp(this.staticGlass ? 16.0f : C_S) * min;
                float max = Math.max(2.0f, dp(BEVEL_DP));
                float f7 = (min * 0.2f) + 1.0f;
                float f8 = (min * ROW_MAG) + 1.0f;
                float min3 = Math.min(1.0f, clamp + (this.dispS * DRAG_FF) + (this.restAb * DRAG_FF));
                float f5 = (!z && !this.staticGlass) ? 0.3f : 0.0f;
                float f6 = this.staticGlass ? (z ? (min3 * PROJECT_S) + 0.28f : (min3 * 0.26f) + 0.3f) : 0.45f;
                float max2 = Math.max(1.4f, dp(1.15f));
                RuntimeShader runtimeShader = this.gl.shader;
                runtimeShader.setInputShader("bg", this.gl.bgShader);
                runtimeShader.setInputShader("bar", this.gl.barShader);
                runtimeShader.setInputShader("fg", this.gl.rowShader);
                runtimeShader.setInputShader("edge", this.gl.edgeShader);
                runtimeShader.setFloatUniform("center", f, f2);
                runtimeShader.setFloatUniform("halfSize", f3, f4);
                runtimeShader.setFloatUniform("refractionHeight", dp);
                runtimeShader.setFloatUniform("refractionFalloff", 1.6f);
                runtimeShader.setFloatUniform("refractionDir", !this.staticGlass ? -1.0f : 1.0f);
                runtimeShader.setFloatUniform("dispersionStrength", min2);
                runtimeShader.setFloatUniform("bevelWidth", max);
                runtimeShader.setFloatUniform("mag", f7);
                runtimeShader.setFloatUniform("rowMag", f8);
                runtimeShader.setFloatUniform("rowOn", !this.staticGlass ? 0.0f : 1.0f);
                runtimeShader.setFloatUniform("edgeMix", !this.staticGlass ? 0.0f : min);
                runtimeShader.setFloatUniform("edgeScale", (min * 0.15f) + 1.0f);
                runtimeShader.setFloatUniform("diagHi", !this.staticGlass ? 1.0f : 0.0f);
                runtimeShader.setFloatUniform("barW", f5);
                runtimeShader.setFloatUniform("winOrigin", this.winL, this.winT);
                runtimeShader.setFloatUniform("bgK", DS_BG);
                runtimeShader.setFloatUniform("spec", f6);
                runtimeShader.setFloatUniform("rimW", max2);
                runtimeShader.setFloatUniform("sat", 1.4f);
                float f9 = BAR_DISP;
                if (!z) {
                    runtimeShader.setFloatUniform("tintCol", 0.72f, 0.83f, 0.97f);
                    runtimeShader.setFloatUniform("tintA", this.staticGlass ? 0.11f : 0.26f);
                    runtimeShader.setFloatUniform("sheen", this.staticGlass ? 0.0f : 0.3f);
                    if (!this.staticGlass) {
                        f9 = 0.1f;
                    }
                    runtimeShader.setFloatUniform("thick", f9);
                    runtimeShader.setFloatUniform("rimCol", 0.92f, 0.96f, 1.0f);
                    runtimeShader.setFloatUniform("rimA", this.staticGlass ? 0.9f : 0.72f);
                } else {
                    if (this.staticGlass) {
                        runtimeShader.setFloatUniform("tintCol", 0.97f, 0.98f, 1.0f);
                        runtimeShader.setFloatUniform("tintA", 0.08f);
                    } else {
                        runtimeShader.setFloatUniform("tintCol", 0.8f, 0.9f, 1.0f);
                        runtimeShader.setFloatUniform("tintA", 0.2f);
                    }
                    runtimeShader.setFloatUniform("sheen", this.staticGlass ? 0.0f : 0.16f);
                    if (!this.staticGlass) {
                        f9 = TAU_DISP;
                    }
                    runtimeShader.setFloatUniform("thick", f9);
                    runtimeShader.setFloatUniform("rimCol", 1.0f, 1.0f, 1.0f);
                    runtimeShader.setFloatUniform("rimA", 0.9f);
                }
                this.lensPaint.setShader(runtimeShader);
                this.rr.set(f - f3, f2 - f4, f + f3, f2 + f4);
                float min4 = Math.min(f3, f4);
                canvas.drawRoundRect(this.rr, min4, min4, this.lensPaint);
                return true;
            }
            return false;
        } catch (Throwable th) {
            this.gl = null;
            this.glFails++;
            if (this.glFails > 40) {
                this.glFailed = true;
            }
            return false;
        }
    }

    private void drawSoftware(Canvas canvas, float f, float f2, float f3, float f4) {
        this.rr.set(f - f3, f2 - f4, f + f3, f2 + f4);
        float min = Math.min(f3, f4);
        this.pillPath.reset();
        this.pillPath.addRoundRect(this.rr, min, min, Path.Direction.CW);
        boolean z = this.darkTheme;
        int save = canvas.save();
        canvas.clipPath(this.pillPath);
        if (this.bgBmp != null) {
            canvas.drawBitmap(this.bgBmp, this.bgSrc, this.winDst, this.fbBgPaint);
        }
        if (this.barBmp != null && !z) {
            this.fbBarPaint.setAlpha(80);
            canvas.drawBitmap(this.barBmp, this.fullSrc, this.winDst, this.fbBarPaint);
        }
        this.fbTintPaint.setColor(z ? 1119408629 : 1305930751);
        canvas.drawRect(this.rr, this.fbTintPaint);
        if (this.rowBmp != null) {
            canvas.drawBitmap(this.rowBmp, this.fullSrc, this.winDst, this.fbRowPaint);
        }
        canvas.restoreToCount(save);
        this.fbRimPaint.setStyle(Paint.Style.STROKE);
        this.fbRimPaint.setStrokeWidth(Math.max(1.0f, dp(1.1f)));
        this.fbRimPaint.setColor(z ? 1725754367 : -855638017);
        float max = Math.max(0.0f, min - (this.fbRimPaint.getStrokeWidth() * DS_BG));
        canvas.drawRoundRect(this.rr, max, max, this.fbRimPaint);
    }

    private void drawBarStroke(Canvas canvas, float f, float f2, float f3, float f4) {
        if (this.source == null) {
            return;
        }
        this.rr.set(f - f3, f2 - f4, f + f3, f2 + f4);
        float min = Math.min(f3, f4);
        this.pillPath.reset();
        this.pillPath.addRoundRect(this.rr, min, min, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(this.pillPath);
        canvas.translate(-(getLeft() + getTranslationX()), -(getTop() + getTranslationY()));
        try {
            this.source.drawBarStroke(canvas);
        } catch (Throwable th) {
        }
        canvas.restoreToCount(save);
    }

    private void drawFlat(Canvas canvas, float f, float f2, float f3, float f4) {
        this.rr.set(f - f3, f2 - f4, f + f3, f2 + f4);
        float min = Math.min(f3, f4);
        boolean z = this.darkTheme;
        this.fbRimPaint.setStyle(Paint.Style.FILL);
        this.fbRimPaint.setColor(z ? -926493458 : -588975873);
        canvas.drawRoundRect(this.rr, min, min, this.fbRimPaint);
        this.fbRimPaint.setStyle(Paint.Style.STROKE);
        this.fbRimPaint.setStrokeWidth(Math.max(1.0f, dp(1.1f)));
        this.fbRimPaint.setColor(z ? -1997998849 : -855638017);
        float max = Math.max(0.0f, min - (this.fbRimPaint.getStrokeWidth() * DS_BG));
        canvas.drawRoundRect(this.rr, max, max, this.fbRimPaint);
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        invalidate();
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        stopLoop();
        releaseBitmaps();
        super.onDetachedFromWindow();
    }

    private void releaseBitmaps() {
        try {
            if (this.bgBmp != null) {
                this.bgBmp.recycle();
                this.bgBmp = null;
            }
            if (this.barBmp != null) {
                this.barBmp.recycle();
                this.barBmp = null;
            }
            if (this.rowBmp != null) {
                this.rowBmp.recycle();
                this.rowBmp = null;
            }
            if (this.edgeBmp != null) {
                this.edgeBmp.recycle();
                this.edgeBmp = null;
            }
        } catch (Throwable th) {
        }
        this.bgCv = null;
        this.barCv = null;
        this.rowCv = null;
        this.edgeCv = null;
        this.blurA = null;
        this.blurB = null;
        this.gl = null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float clamp(float f, float f2, float f3) {
        return f < f2 ? f2 : f > f3 ? f3 : f;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void linear(BitmapShader bitmapShader) {
        if (bitmapShader != null && Build.VERSION.SDK_INT >= 31) {
            bitmapShader.setFilterMode(2);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float approach(float f, float f2, float f3, float f4) {
        if (f4 <= 0.0f) {
            return f2;
        }
        float f5 = f3 / f4;
        if (f5 > 1.0f) {
            f5 = 1.0f;
        }
        return f + ((f2 - f) * f5);
    }

    private float density() {
        return getResources().getDisplayMetrics().density;
    }

    private float dp(float f) {
        return f * density();
    }
}
