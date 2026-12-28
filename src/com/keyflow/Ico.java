package com.keyflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/* loaded from: classes.dex */
public class Ico extends View {
    public static final int ARROW_UP = 15;
    public static final int BACK = 10;
    public static final int BATTERY = 18;
    public static final int BELL = 7;
    public static final int BUBBLE = 29;
    public static final int CHECK = 3;
    public static final int CHEVRON = 4;
    public static final int CLOSE = 6;
    public static final int CODE = 19;
    public static final int DOT = 14;
    public static final int DUST = 28;
    public static final int EYE = 21;
    public static final int FIREWORK = 27;
    public static final int FLAKE = 24;
    public static final int FLUFF = 26;
    public static final int GRAIN = 25;
    public static final int GRID = 0;
    public static final int HOTKEY = 20;
    public static final int INFO = 13;
    public static final int KEY = 12;
    public static final int LAYERS = 1;
    public static final int MOON = 17;
    public static final int PLUS = 5;
    public static final int REC = 22;
    public static final int RESET = 23;
    public static final int SHIELD = 8;
    public static final int SLIDERS = 2;
    public static final int SNOW = 31;
    public static final int STAR = 30;
    public static final int SUN = 16;
    public static final int TARGET = 9;
    public static final int TRASH = 11;
    private int color;
    private final Paint p;
    private final RectF r;
    private final int type;

    public Ico(Context context, int i) {
        super(context);
        this.color = -15263972;
        this.p = new Paint(1);
        this.r = new RectF();
        this.type = i;
    }

    public Ico color(int i) {
        this.color = i;
        invalidate();
        return this;
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        float min = Math.min(width, height) / 24.0f;
        float f = width / 2.0f;
        float f2 = height / 2.0f;
        this.p.setColor(this.color);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeWidth(Math.max(1.6f, 1.9f * min));
        this.p.setStrokeCap(Paint.Cap.ROUND);
        this.p.setStrokeJoin(Paint.Join.ROUND);
        switch (this.type) {
            case 0:
                this.p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 2; i++) {
                    for (int i2 = 0; i2 < 2; i2++) {
                        float f3 = min * 8.0f;
                        float f4 = (f - f3) + (i2 * 9 * min);
                        float f5 = (f2 - f3) + (i * 9 * min);
                        float f6 = min * 7.0f;
                        this.r.set(f4, f5, f4 + f6, f6 + f5);
                        float f7 = min * 2.0f;
                        canvas.drawRoundRect(this.r, f7, f7, this.p);
                    }
                }
                break;
            case 1:
                float f8 = 9.0f * min;
                float f9 = 3.0f * min;
                this.r.set(f - f8, f2 - (7.0f * min), f + f9, f2 + (4.0f * min));
                float f10 = 2.5f * min;
                canvas.drawRoundRect(this.r, f10, f10, this.p);
                this.r.set(f - f9, f2 - (min * 2.0f), f + f8, f2 + f8);
                canvas.drawRoundRect(this.r, f10, f10, this.p);
                break;
            case 2:
                float f11 = 6.0f * min;
                float[] fArr = {f2 - f11, f2, f2 + f11};
                float[] fArr2 = {f + (4.0f * min), f - (5.0f * min), (2.0f * min) + f};
                for (int i3 = 0; i3 < 3; i3++) {
                    float f12 = min * 9.0f;
                    canvas.drawLine(f - f12, fArr[i3], f + f12, fArr[i3], this.p);
                    this.p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(fArr2[i3], fArr[i3], 2.4f * min, this.p);
                    this.p.setStyle(Paint.Style.STROKE);
                }
                break;
            case 3:
                canvas.drawCircle(f, f2, min * 9.0f, this.p);
                Path path = new Path();
                path.moveTo(f - (4.4f * min), (0.2f * min) + f2);
                path.lineTo(f - (1.0f * min), (3.6f * min) + f2);
                path.lineTo(f + (4.8f * min), f2 - (min * 3.4f));
                canvas.drawPath(path, this.p);
                break;
            case 4:
                Path path2 = new Path();
                float f13 = f - (1.5f * min);
                float f14 = 5.0f * min;
                path2.moveTo(f13, f2 - f14);
                path2.lineTo(f + (min * 3.5f), f2);
                path2.lineTo(f13, f2 + f14);
                canvas.drawPath(path2, this.p);
                break;
            case 5:
                float f15 = min * 7.0f;
                canvas.drawLine(f - f15, f2, f + f15, f2, this.p);
                canvas.drawLine(f, f2 - f15, f, f2 + f15, this.p);
                break;
            case CLOSE /* 6 */:
                float f16 = min * 6.0f;
                float f17 = f - f16;
                float f18 = f2 - f16;
                float f19 = f + f16;
                float f20 = f16 + f2;
                canvas.drawLine(f17, f18, f19, f20, this.p);
                canvas.drawLine(f19, f18, f17, f20, this.p);
                break;
            case BELL /* 7 */:
                float f21 = 7.0f * min;
                float f22 = f - f21;
                float f23 = 8.0f * min;
                float f24 = f + f21;
                float f25 = f2 + (4.0f * min);
                this.r.set(f22, f2 - f23, f24, f25);
                canvas.drawArc(this.r, 180.0f, 180.0f, true, this.p);
                float f26 = f2 + (6.0f * min);
                canvas.drawLine(f22, f25, f22, f26, this.p);
                canvas.drawLine(f24, f25, f24, f26, this.p);
                canvas.drawLine(f - f23, f26, f + f23, f26, this.p);
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2 + (9.0f * min), min * 1.8f, this.p);
                break;
            case SHIELD /* 8 */:
                Path path3 = new Path();
                float f27 = 9.0f * min;
                path3.moveTo(f, f2 - f27);
                float f28 = 7.5f * min;
                float f29 = f2 - (5.5f * min);
                path3.lineTo(f + f28, f29);
                float f30 = 6.5f * min;
                float f31 = (min * 3.0f) + f2;
                path3.lineTo(f + f30, f31);
                path3.lineTo(f, f2 + f27);
                path3.lineTo(f - f30, f31);
                path3.lineTo(f - f28, f29);
                path3.close();
                canvas.drawPath(path3, this.p);
                break;
            case TARGET /* 9 */:
                canvas.drawCircle(f, f2, 7.5f * min, this.p);
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, 2.0f * min, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                float f32 = min * 11.0f;
                float f33 = min * 8.0f;
                canvas.drawLine(f, f2 - f32, f, f2 - f33, this.p);
                canvas.drawLine(f, f2 + f33, f, f2 + f32, this.p);
                canvas.drawLine(f - f32, f2, f - f33, f2, this.p);
                canvas.drawLine(f + f33, f2, f + f32, f2, this.p);
                break;
            case BACK /* 10 */:
                Path path4 = new Path();
                float f34 = f + (4.0f * min);
                float f35 = 6.0f * min;
                path4.moveTo(f34, f2 - f35);
                path4.lineTo(f - (min * 3.0f), f2);
                path4.lineTo(f34, f2 + f35);
                canvas.drawPath(path4, this.p);
                break;
            case TRASH /* 11 */:
                float f36 = 8.0f * min;
                float f37 = 6.0f * min;
                float f38 = f2 - f37;
                canvas.drawLine(f - f36, f38, f + f36, f38, this.p);
                float f39 = 3.0f * min;
                float f40 = f - f39;
                float f41 = f2 - f36;
                canvas.drawLine(f40, f38, f40, f41, this.p);
                float f42 = f + f39;
                canvas.drawLine(f42, f38, f42, f41, this.p);
                canvas.drawLine(f40, f41, f42, f41, this.p);
                this.r.set(f - f37, f2 - (5.0f * min), f + f37, f2 + f36);
                float f43 = min * 2.0f;
                canvas.drawRoundRect(this.r, f43, f43, this.p);
                break;
            case KEY /* 12 */:
                float f44 = 4.0f * min;
                canvas.drawCircle(f - f44, f2, 4.5f * min, this.p);
                float f45 = f + (9.0f * min);
                canvas.drawLine(f, f2, f45, f2, this.p);
                float f46 = f + (5.0f * min);
                canvas.drawLine(f46, f2, f46, f2 + f44, this.p);
                canvas.drawLine(f45, f2, f45, f2 + (min * 3.0f), this.p);
                break;
            case 13:
                canvas.drawCircle(f, f2, min * 9.0f, this.p);
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2 - (4.0f * min), 1.6f * min, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                canvas.drawLine(f, f2 - (1.0f * min), f, f2 + (min * 5.0f), this.p);
                break;
            case DOT /* 14 */:
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, min * 4.0f, this.p);
                break;
            case ARROW_UP /* 15 */:
                float f47 = 6.0f * min;
                float f48 = f2 - f47;
                canvas.drawLine(f, f2 + f47, f, f48, this.p);
                Path path5 = new Path();
                float f49 = 5.0f * min;
                float f50 = f2 - (min * 1.0f);
                path5.moveTo(f - f49, f50);
                path5.lineTo(f, f48);
                path5.lineTo(f + f49, f50);
                canvas.drawPath(path5, this.p);
                break;
            case SUN /* 16 */:
                canvas.drawCircle(f, f2, 4.4f * min, this.p);
                for (int i4 = 0; i4 < 8; i4++) {
                    double d = (i4 * 3.141592653589793d) / 4.0d;
                    double d2 = f;
                    double d3 = min;
                    double d4 = f2;
                    canvas.drawLine((float) ((Math.cos(d) * 7.199999809265137d * d3) + d2), (float) (d4 + (Math.sin(d) * 7.199999809265137d * d3)), (float) (d2 + (Math.cos(d) * 9.800000190734863d * d3)), (float) (d4 + (Math.sin(d) * 9.800000190734863d * d3)), this.p);
                }
                break;
            case MOON /* 17 */:
                Path path6 = new Path();
                path6.addCircle(f, f2, 8.4f * min, Path.Direction.CW);
                Path path7 = new Path();
                path7.addCircle(f + (4.8f * min), f2 - (3.2f * min), min * 7.4f, Path.Direction.CW);
                Path path8 = new Path();
                path8.op(path6, path7, Path.Op.DIFFERENCE);
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawPath(path8, this.p);
                break;
            case BATTERY /* 18 */:
                float f51 = 4.5f * min;
                this.r.set(f - (8.6f * min), f2 - f51, (5.6f * min) + f, f51 + f2);
                float f52 = 2.0f * min;
                canvas.drawRoundRect(this.r, f52, f52, this.p);
                this.p.setStyle(Paint.Style.FILL);
                this.r.set((7.0f * min) + f, f2 - f52, f + (9.2f * min), f2 + f52);
                float f53 = min * 1.0f;
                canvas.drawRoundRect(this.r, f53, f53, this.p);
                break;
            case CODE /* 19 */:
                float f54 = 9.0f * min;
                float f55 = 6.5f * min;
                this.r.set(f - f54, f2 - f55, f + f54, f55 + f2);
                float f56 = 2.6f * min;
                canvas.drawRoundRect(this.r, f56, f56, this.p);
                float f57 = f - (5.5f * min);
                float f58 = 3.0f * min;
                float f59 = f2 - f58;
                float f60 = f2 + f58;
                canvas.drawLine(f57, f59, f57, f60, this.p);
                float f61 = f - (2.5f * min);
                float f62 = 3.4f * min;
                canvas.drawLine(f61, f59, f61, f2 + f62, this.p);
                float f63 = f + (0.5f * min);
                float f64 = 3.6f * min;
                canvas.drawLine(f63, f2 - f64, f63, f60, this.p);
                this.p.setStyle(Paint.Style.FILL);
                float f65 = f + f62;
                float f66 = f + (6.6f * min);
                this.r.set(f65, f2 - (3.2f * min), f66, f2);
                float f67 = min * 1.2f;
                canvas.drawRoundRect(this.r, f67, f67, this.p);
                this.r.set(f65, f2 + f67, f66, f2 + f64);
                canvas.drawRoundRect(this.r, f67, f67, this.p);
                break;
            case HOTKEY /* 20 */:
                float f68 = 1.5f * min;
                this.r.set(f - (9.5f * min), f2 - f68, (2.5f * min) + f, (8.5f * min) + f2);
                float f69 = 2.8f * min;
                canvas.drawRoundRect(this.r, f69, f69, this.p);
                float f70 = 3.5f * min;
                canvas.drawCircle(f - f70, f70 + f2, f68, this.p);
                Path path9 = new Path();
                float f71 = f2 - (9.0f * min);
                path9.moveTo((3.2f * min) + f, f71);
                path9.lineTo((9.2f * min) + f, f71);
                float f72 = f2 - (3.4f * min);
                path9.lineTo((5.6f * min) + f, f72);
                path9.lineTo((9.6f * min) + f, f72);
                path9.lineTo((2.6f * min) + f, (4.2f * min) + f2);
                float f73 = f2 - (2.0f * min);
                path9.lineTo((4.6f * min) + f, f73);
                path9.lineTo(f + (min * 1.4f), f73);
                path9.close();
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawPath(path9, this.p);
                break;
            case EYE /* 21 */:
                Path path10 = new Path();
                float f74 = 10.0f * min;
                float f75 = f - f74;
                path10.moveTo(f75, f2);
                float f76 = 8.6f * min;
                path10.quadTo(f, f2 - f76, f74 + f, f2);
                path10.quadTo(f, f2 + f76, f75, f2);
                path10.close();
                canvas.drawPath(path10, this.p);
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, min * 3.0f, this.p);
                break;
            case REC /* 22 */:
                canvas.drawCircle(f, f2, min * 8.6f, this.p);
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, min * 3.4f, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                break;
            case RESET /* 23 */:
                float f77 = 8.0f * min;
                float f78 = f + f77;
                this.r.set(f - f77, f2 - f77, f78, f2 + f77);
                canvas.drawArc(this.r, -55.0f, 285.0f, false, this.p);
                Path path11 = new Path();
                path11.moveTo(f78, f2 - (8.4f * min));
                path11.lineTo(f + (8.6f * min), f2 - (1.4f * min));
                path11.lineTo(f + (1.8f * min), f2 - (min * 3.4f));
                path11.close();
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawPath(path11, this.p);
                break;
            case FLAKE /* 24 */:
                for (int i5 = 0; i5 < 6; i5++) {
                    double radians = Math.toRadians(i5 * 60);
                    canvas.drawLine(f, f2, f + (((float) Math.cos(radians)) * 8.0f * min), f2 + (((float) Math.sin(radians)) * 8.0f * min), this.p);
                }
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, min * 1.8f, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                break;
            case GRAIN /* 25 */:
                float f79 = 7.5f * min;
                float f80 = min * 4.5f;
                this.r.set(f - f79, f2 - f80, f + f79, f2 + f80);
                canvas.drawOval(this.r, this.p);
                break;
            case FLUFF /* 26 */:
                float f81 = 1.5f * min;
                canvas.drawCircle(f - (2.5f * min), f2 + f81, 5.5f * min, this.p);
                canvas.drawCircle(f + (3.5f * min), f2 - f81, min * 4.5f, this.p);
                break;
            case FIREWORK /* 27 */:
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, 1.8f * min, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                for (int i6 = 0; i6 < 8; i6++) {
                    double d5 = (i6 * 3.141592653589793d) / 4.0d;
                    canvas.drawLine(f + (((float) Math.cos(d5)) * 3.6f * min), f2 + (((float) Math.sin(d5)) * 3.6f * min), f + (((float) Math.cos(d5)) * 8.6f * min), f2 + (((float) Math.sin(d5)) * 8.6f * min), this.p);
                }
                break;
            case DUST /* 28 */:
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, min * 2.2f, this.p);
                break;
            case BUBBLE /* 29 */:
                canvas.drawCircle(f, f2, min * 7.5f, this.p);
                break;
            case STAR /* 30 */:
                this.p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(f, f2, 3.2f * min, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(f, f2, min * 6.6f, this.p);
                break;
            case SNOW /* 31 */:
                this.p.setStyle(Paint.Style.FILL);
                float f82 = 5.0f * min;
                canvas.drawCircle(f - f82, f2 - f82, 1.8f * min, this.p);
                canvas.drawCircle(f, f2 + (1.0f * min), 2.2f * min, this.p);
                canvas.drawCircle(f + f82, f2 + (6.5f * min), min * 1.6f, this.p);
                break;
        }
    }
}
