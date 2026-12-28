package com.keyflow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;

/* loaded from: classes.dex */
public class ParticleView extends View {
    private static final float[][] AMP;
    private static final float[][] A_DARK;
    private static final float[][] A_LIGHT;
    private static final float A_LIGHT_MAX = 0.32f;
    public static final int DEF_DENSITY_DARK = 100;
    public static final int DEF_DENSITY_LIGHT = 100;
    private static final float[][] FRQ;
    private static final int NMAX = 72;
    private static final float[][] R_DARK;
    private static final float[][] R_LIGHT;
    private static final float SIN_SCALE = 162.97466f;
    private static final float[][] V_RANGE;
    private final float[] a;
    private final float[] amp;
    private final float[] bx;
    private int count;
    private final Paint dotPaint;
    private final Bitmap[] dots;
    private final RectF[] dst;
    private float fadeEdge;
    private int frameDelayMs;
    private final float[] frq;
    private final float[] frqS;
    private float kSpeed;
    private long lastMs;
    private final int[] layer;
    private final int[] locTmp;
    private boolean lowEnd;
    private float ox;
    private float oy;
    private final float[] pad;
    private float padExtra;
    private boolean pdark;
    private final float[] ph;
    private final float[] rBase;
    private final float[] rNow;
    private boolean running;
    private int screenH;
    private int screenW;
    private float sizeF;
    private final float[] span;
    private float swayBase;
    private final Runnable tick;
    private int tint;
    private boolean tintDark;
    private final float[] vy;
    private final float[] vyS;
    private final float[] y;
    private static final int SIN_N = 1024;
    private static final float[] SIN_T = new float[SIN_N];

    static {
        for (int i = 0; i < SIN_N; i++) {
            SIN_T[i] = (float) Math.sin(((i * 3.141592653589793d) * 2.0d) / 1024.0d);
        }
        R_DARK = new float[][]{new float[]{1.0f, 1.9f}, new float[]{2.0f, 3.0f}, new float[]{3.1f, 4.3f}};
        R_LIGHT = new float[][]{new float[]{1.0f, 1.5f}, new float[]{2.0f, 2.5f}, new float[]{3.0f, 4.0f}};
        V_RANGE = new float[][]{new float[]{7.0f, 13.0f}, new float[]{13.0f, 21.0f}, new float[]{21.0f, 32.0f}};
        A_DARK = new float[][]{new float[]{0.22f, 0.34f}, new float[]{0.36f, 0.5f}, new float[]{0.52f, 0.68f}};
        A_LIGHT = new float[][]{new float[]{0.08f, 0.12f}, new float[]{0.14f, 0.2f}, new float[]{0.2f, 0.28f}};
        AMP = new float[][]{new float[]{2.5f, 5.0f}, new float[]{5.0f, 10.0f}, new float[]{9.0f, 17.0f}};
        FRQ = new float[][]{new float[]{0.5f, 1.0f}, new float[]{0.7f, 1.3f}, new float[]{0.9f, 1.6f}};
    }

    public ParticleView(Context context) {
        super(context);
        this.layer = new int[NMAX];
        this.bx = new float[NMAX];
        this.y = new float[NMAX];
        this.rBase = new float[NMAX];
        this.rNow = new float[NMAX];
        this.a = new float[NMAX];
        this.vy = new float[NMAX];
        this.amp = new float[NMAX];
        this.frq = new float[NMAX];
        this.ph = new float[NMAX];
        this.dst = new RectF[NMAX];
        this.vyS = new float[NMAX];
        this.frqS = new float[NMAX];
        this.pad = new float[NMAX];
        this.span = new float[NMAX];
        this.dots = new Bitmap[3];
        this.dotPaint = new Paint(2);
        this.locTmp = new int[2];
        this.kSpeed = 1.0f;
        this.sizeF = 1.0f;
        this.frameDelayMs = 33;
        this.tick = new Runnable() { // from class: com.keyflow.ParticleView.1
            @Override // java.lang.Runnable
            public void run() {
                ParticleView.this.invalidate();
            }
        };
        setWillNotDraw(false);
        for (int i = 0; i < NMAX; i++) {
            this.dst[i] = new RectF();
        }
        this.tintDark = Ui.dark;
        readMetrics();
        reload();
    }

    private void readMetrics() {
        try {
            DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
            this.screenW = displayMetrics.widthPixels;
            this.screenH = displayMetrics.heightPixels;
        } catch (Throwable th) {
            this.screenW = Math.max(1, getWidth());
            this.screenH = Math.max(1, getHeight());
        }
        if (this.screenW <= 0) {
            this.screenW = 1080;
        }
        if (this.screenH <= 0) {
            this.screenH = 1920;
        }
    }

    private void updateOrigin() {
        try {
            getLocationOnScreen(this.locTmp);
            this.ox = this.locTmp[0];
            this.oy = this.locTmp[1];
        } catch (Throwable th) {
        }
    }

    private static float fastSin(double d) {
        return SIN_T[(int) (((long) (d * 162.9746551513672d)) & 1023)];
    }

    private static String key(String str, boolean z) {
        return str + (z ? "_dark" : "_light");
    }

    public static boolean enabled(Context context) {
        return Cfg.sp(context).getBoolean("particle_on", true);
    }

    public static void setEnabled(Context context, boolean z) {
        Cfg.setBool(context, "particle_on", z);
    }

    public static int defColor(boolean z) {
        return z ? 0 : -15702017;
    }

    public static int color(Context context, boolean z) {
        return Cfg.sp(context).getInt(key("particle_color", z), defColor(z));
    }

    public static void setColor(Context context, boolean z, int i) {
        Cfg.setInt(context, key("particle_color", z), i);
    }

    public static int density(Context context, boolean z) {
        return Math.max(0, Math.min(100, Cfg.sp(context).getInt(key("particle_density", z), 100)));
    }

    public static void setDensity(Context context, boolean z, int i) {
        Cfg.setInt(context, key("particle_density", z), Math.max(0, Math.min(100, i)));
    }

    public static int sizeScale(Context context, boolean z) {
        return Math.max(40, Math.min(200, Cfg.sp(context).getInt(key("particle_size", z), z ? 161 : 190)));
    }

    public static void setSizeScale(Context context, boolean z, int i) {
        Cfg.setInt(context, key("particle_size", z), Math.max(40, Math.min(200, i)));
    }

    public static int speed(Context context, boolean z) {
        return Math.max(30, Math.min(250, Cfg.sp(context).getInt(key("particle_speed", z), 100)));
    }

    public static void setSpeed(Context context, boolean z, int i) {
        Cfg.setInt(context, key("particle_speed", z), Math.max(30, Math.min(250, i)));
    }

    public static int resolveColor(Context context, boolean z) {
        int color = color(context, z);
        return color != 0 ? color : z ? -393219 : -7432520;
    }

    public static int countFor(int i) {
        return Math.max(6, Math.min(NMAX, Math.round((i * 0.66f) + 6.0f)));
    }

    public static void copyTo(Context context, boolean z, boolean z2) {
        Cfg.setInt(context, key("particle_color", z2), color(context, z));
        Cfg.setInt(context, key("particle_density", z2), density(context, z));
        Cfg.setInt(context, key("particle_size", z2), sizeScale(context, z));
        Cfg.setInt(context, key("particle_speed", z2), speed(context, z));
    }

    public static void resetMode(Context context, boolean z) {
        Cfg.setInt(context, key("particle_color", z), defColor(z));
        Cfg.setInt(context, key("particle_density", z), 100);
        Cfg.setInt(context, key("particle_size", z), z ? 161 : 190);
        Cfg.setInt(context, key("particle_speed", z), z ? 100 : 147);
    }

    private static int withAlpha(int i, int i2) {
        return (i & 16777215) | (i2 << 24);
    }

    public void reload() {
        readMetrics();
        boolean z = Ui.dark;
        this.pdark = z;
        this.lowEnd = Ui.lowEnd(getContext());
        this.frameDelayMs = this.lowEnd ? 42 : 33;
        this.kSpeed = speed(getContext(), z) / 100.0f;
        this.sizeF = sizeScale(getContext(), z) / 100.0f;
        this.padExtra = dp(40.0f);
        this.fadeEdge = dp(60.0f);
        this.swayBase = dp(3.0f) * this.kSpeed;
        int resolveColor = resolveColor(getContext(), z);
        if (resolveColor != this.tint || z != this.tintDark || this.dots[0] == null) {
            this.tint = resolveColor;
            this.tintDark = z;
            buildDots();
            this.dotPaint.setXfermode(z ? new PorterDuffXfermode(PorterDuff.Mode.SCREEN) : null);
        }
        int min = Math.min(NMAX, countFor(density(getContext(), z)));
        if (this.lowEnd) {
            min = Math.max(6, Math.round(min * 0.66f));
        }
        if (min > this.count) {
            seed(this.count, min);
            this.count = min;
        } else if (min < this.count) {
            this.count = min;
        }
        applySize();
        updateOrigin();
        invalidate();
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    private void buildDots() {
        for (int i = 0; i < 3; i++) {
            Bitmap bitmap = this.dots[i];
            Bitmap createBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(createBitmap);
            Paint paint = new Paint(1);
            float f = 64 / 2.0f;
            paint.setShader(new RadialGradient(f, f, f, new int[]{withAlpha(this.tint, 255), withAlpha(this.tint, this.tintDark ? 175 : 165), withAlpha(this.tint, 0)}, new float[]{0.0f, this.tintDark ? 0.42f : 0.28f, 1.0f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(f, f, f, paint);
            this.dots[i] = createBitmap;
            if (bitmap != null) {
                try {
                    bitmap.recycle();
                } catch (Throwable th) {
                }
            }
        }
    }

    private static float rnd(int i, int i2) {
        int i3 = (i * 374761393) + (i2 * 668265263);
        int i4 = (i3 ^ (i3 >>> 13)) * 1274126177;
        return ((i4 ^ (i4 >>> 16)) & Integer.MAX_VALUE) / 2.14748365E9f;
    }

    private void seed(int i, int i2) {
        int i3;
        boolean z = this.pdark;
        int i4 = this.screenW;
        int i5 = this.screenH;
        for (int max = Math.max(0, i); max < Math.min(NMAX, i2); max++) {
            float max2 = max / Math.max(1, NMAX);
            if (max2 < 0.4f) {
                i3 = 0;
            } else {
                i3 = max2 < 0.75f ? 1 : 2;
            }
            this.layer[max] = i3;
            float[][] fArr = z ? R_DARK : R_LIGHT;
            this.rBase[max] = dp(fArr[i3][0] + (rnd(max, 1) * (fArr[i3][1] - fArr[i3][0])));
            float[][] fArr2 = z ? A_DARK : A_LIGHT;
            this.a[max] = fArr2[i3][0] + (rnd(max, 2) * (fArr2[i3][1] - fArr2[i3][0]));
            if (!z && this.a[max] > A_LIGHT_MAX) {
                this.a[max] = 0.32f;
            }
            this.amp[max] = dp(AMP[i3][0] + (rnd(max, 3) * (AMP[i3][1] - AMP[i3][0])));
            this.frq[max] = FRQ[i3][0] + (rnd(max, 4) * (FRQ[i3][1] - FRQ[i3][0]));
            this.vy[max] = dp(V_RANGE[i3][0] + (rnd(max, 5) * (V_RANGE[i3][1] - V_RANGE[i3][0])));
            this.bx[max] = rnd(max, 7) * i4;
            this.y[max] = rnd(max, 9) * i5;
            this.ph[max] = (float) (rnd(max, 8) * 3.141592653589793d * 2.0d);
        }
        applySize();
    }

    private void applySize() {
        float f = this.sizeF;
        float f2 = (this.kSpeed * 0.6f) + 0.4f;
        for (int i = 0; i < this.count; i++) {
            this.rNow[i] = this.rBase[i] * f;
            this.vyS[i] = this.vy[i] * this.kSpeed;
            this.frqS[i] = this.frq[i] * f2;
            this.pad[i] = this.rNow[i] + this.padExtra;
            this.span[i] = this.screenH + (this.pad[i] * 2.0f);
        }
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        updateOrigin();
        if (this.count == 0) {
            this.count = Math.min(NMAX, countFor(density(getContext(), Ui.dark)));
        }
        seed(0, this.count);
        invalidate();
    }

    @Override // android.view.View
    protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
        super.onLayout(z, i, i2, i3, i4);
        updateOrigin();
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateOrigin();
        this.running = true;
        this.lastMs = 0L;
        postInvalidateOnAnimation();
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        this.running = false;
        removeCallbacks(this.tick);
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onWindowVisibilityChanged(int i) {
        super.onWindowVisibilityChanged(i);
        this.running = i == 0;
        if (this.running) {
            this.lastMs = 0L;
            postInvalidateOnAnimation();
        } else {
            removeCallbacks(this.tick);
        }
    }

    @Override // android.view.View
    protected void onVisibilityChanged(View view, int i) {
        super.onVisibilityChanged(view, i);
        this.running = i == 0;
        if (this.running) {
            this.lastMs = 0L;
            postInvalidateOnAnimation();
        } else {
            removeCallbacks(this.tick);
        }
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        long uptimeMillis = SystemClock.uptimeMillis();
        float f = this.lastMs == 0 ? 0.016f : (uptimeMillis - this.lastMs) / 1000.0f;
        this.lastMs = uptimeMillis;
        if (f > 0.06f) {
            f = 0.06f;
        }
        drawSnow(canvas, f);
        if (this.running && isShown()) {
            removeCallbacks(this.tick);
            postOnAnimationDelayed(this.tick, this.frameDelayMs);
        }
    }

    private void drawSnow(Canvas canvas, float f) {
        float max;
        if (this.count <= 0) {
            return;
        }
        int i = this.screenH;
        float f2 = this.fadeEdge;
        float f3 = this.ox;
        float f4 = this.oy;
        float f5 = this.swayBase;
        double uptimeMillis = SystemClock.uptimeMillis() / 1000.0d;
        for (int i2 = 0; i2 < this.count; i2++) {
            float f6 = this.rNow[i2];
            float f7 = this.span[i2];
            float f8 = (float) ((this.y[i2] + (this.vyS[i2] * uptimeMillis)) % f7);
            if (f8 < 0.0f) {
                f8 += f7;
            }
            float f9 = f8 - this.pad[i2];
            double d = this.ph[i2] + (this.frqS[i2] * uptimeMillis);
            float fastSin = this.bx[i2] + (fastSin(d) * this.amp[i2]) + (fastSin((0.35d * uptimeMillis) + this.ph[i2]) * f5);
            float fastSin2 = (((fastSin(d * 0.9d) * 0.5f) + 0.5f) * 0.18f) + 0.82f;
            if (f9 < f2) {
                max = Math.max(0.0f, f9 / f2);
            } else {
                float f10 = i;
                max = f9 > f10 - f2 ? Math.max(0.0f, (f10 - f9) / f2) : 1.0f;
            }
            int i3 = (int) (this.a[i2] * 255.0f * fastSin2 * max);
            if (i3 > 4) {
                this.dotPaint.setAlpha(i3);
                RectF rectF = this.dst[i2];
                float f11 = fastSin - f3;
                float f12 = f9 - f4;
                rectF.set(f11 - f6, f12 - f6, f11 + f6, f12 + f6);
                canvas.drawBitmap(this.dots[this.layer[i2]], (Rect) null, rectF, this.dotPaint);
            }
        }
    }

    public static void attach(ViewGroup viewGroup) {
        if (enabled(viewGroup.getContext())) {
            ParticleView particleView = new ParticleView(viewGroup.getContext());
            particleView.setClickable(false);
            particleView.setFocusable(false);
            viewGroup.addView(particleView, 0, new ViewGroup.LayoutParams(-1, -1));
        }
    }
}
