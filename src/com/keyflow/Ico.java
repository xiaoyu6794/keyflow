package com.keyflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** 手绘小图标，避免引入图标库。 */
public class Ico extends View {
    public static final int GRID = 0, LAYERS = 1, SLIDERS = 2, CHECK = 3, CHEVRON = 4,
            PLUS = 5, CLOSE = 6, BELL = 7, SHIELD = 8, TARGET = 9, BACK = 10,
            TRASH = 11, KEY = 12, INFO = 13, DOT = 14, ARROW_UP = 15,
            SUN = 16, MOON = 17, BATTERY = 18, CODE = 19, HOTKEY = 20, EYE = 21,
            REC = 22, RESET = 23, FLAKE = 24, GRAIN = 25, FLUFF = 26,
            FIREWORK = 27, DUST = 28, BUBBLE = 29, STAR = 30, SNOW = 31;

    private final int type;
    private int color = 0xFF17171C;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public Ico(Context c, int type) {
        super(c);
        this.type = type;
    }

    public Ico color(int c) { color = c; invalidate(); return this; }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float u = Math.min(w, h) / 24f;
        float cx = w / 2f, cy = h / 2f;
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.6f, u * 1.9f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        switch (type) {
            case GRID: {
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 2; i++) {
                    for (int j = 0; j < 2; j++) {
                        r.set(cx - 8 * u + j * 9 * u, cy - 8 * u + i * 9 * u,
                                cx - 8 * u + j * 9 * u + 7 * u, cy - 8 * u + i * 9 * u + 7 * u);
                        canvas.drawRoundRect(r, 2 * u, 2 * u, p);
                    }
                }
                break;
            }
            case LAYERS: {
                r.set(cx - 9 * u, cy - 7 * u, cx + 3 * u, cy + 4 * u);
                canvas.drawRoundRect(r, 2.5f * u, 2.5f * u, p);
                r.set(cx - 3 * u, cy - 2 * u, cx + 9 * u, cy + 9 * u);
                canvas.drawRoundRect(r, 2.5f * u, 2.5f * u, p);
                break;
            }
            case SLIDERS: {
                float[] y = {cy - 6 * u, cy, cy + 6 * u};
                float[] knob = {cx + 4 * u, cx - 5 * u, cx + 2 * u};
                for (int i = 0; i < 3; i++) {
                    canvas.drawLine(cx - 9 * u, y[i], cx + 9 * u, y[i], p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(knob[i], y[i], 2.4f * u, p);
                    p.setStyle(Paint.Style.STROKE);
                }
                break;
            }
            case CHECK: {
                canvas.drawCircle(cx, cy, 9 * u, p);
                Path path = new Path();
                path.moveTo(cx - 4.4f * u, cy + 0.2f * u);
                path.lineTo(cx - 1 * u, cy + 3.6f * u);
                path.lineTo(cx + 4.8f * u, cy - 3.4f * u);
                canvas.drawPath(path, p);
                break;
            }
            case CHEVRON: {
                Path path = new Path();
                path.moveTo(cx - 1.5f * u, cy - 5 * u);
                path.lineTo(cx + 3.5f * u, cy);
                path.lineTo(cx - 1.5f * u, cy + 5 * u);
                canvas.drawPath(path, p);
                break;
            }
            case PLUS: {
                canvas.drawLine(cx - 7 * u, cy, cx + 7 * u, cy, p);
                canvas.drawLine(cx, cy - 7 * u, cx, cy + 7 * u, p);
                break;
            }
            case CLOSE: {
                canvas.drawLine(cx - 6 * u, cy - 6 * u, cx + 6 * u, cy + 6 * u, p);
                canvas.drawLine(cx + 6 * u, cy - 6 * u, cx - 6 * u, cy + 6 * u, p);
                break;
            }
            case BELL: {
                r.set(cx - 7 * u, cy - 8 * u, cx + 7 * u, cy + 4 * u);
                canvas.drawArc(r, 180, 180, true, p);
                canvas.drawLine(cx - 7 * u, cy + 4 * u, cx - 7 * u, cy + 6 * u, p);
                canvas.drawLine(cx + 7 * u, cy + 4 * u, cx + 7 * u, cy + 6 * u, p);
                canvas.drawLine(cx - 8 * u, cy + 6 * u, cx + 8 * u, cy + 6 * u, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy + 9 * u, 1.8f * u, p);
                break;
            }
            case SHIELD: {
                Path path = new Path();
                path.moveTo(cx, cy - 9 * u);
                path.lineTo(cx + 7.5f * u, cy - 5.5f * u);
                path.lineTo(cx + 6.5f * u, cy + 3 * u);
                path.lineTo(cx, cy + 9 * u);
                path.lineTo(cx - 6.5f * u, cy + 3 * u);
                path.lineTo(cx - 7.5f * u, cy - 5.5f * u);
                path.close();
                canvas.drawPath(path, p);
                break;
            }
            case TARGET: {
                canvas.drawCircle(cx, cy, 7.5f * u, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 2 * u, p);
                p.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx, cy - 11 * u, cx, cy - 8 * u, p);
                canvas.drawLine(cx, cy + 8 * u, cx, cy + 11 * u, p);
                canvas.drawLine(cx - 11 * u, cy, cx - 8 * u, cy, p);
                canvas.drawLine(cx + 8 * u, cy, cx + 11 * u, cy, p);
                break;
            }
            case BACK: {
                Path path = new Path();
                path.moveTo(cx + 4 * u, cy - 6 * u);
                path.lineTo(cx - 3 * u, cy);
                path.lineTo(cx + 4 * u, cy + 6 * u);
                canvas.drawPath(path, p);
                break;
            }
            case TRASH: {
                canvas.drawLine(cx - 8 * u, cy - 6 * u, cx + 8 * u, cy - 6 * u, p);
                canvas.drawLine(cx - 3 * u, cy - 6 * u, cx - 3 * u, cy - 8 * u, p);
                canvas.drawLine(cx + 3 * u, cy - 6 * u, cx + 3 * u, cy - 8 * u, p);
                canvas.drawLine(cx - 3 * u, cy - 8 * u, cx + 3 * u, cy - 8 * u, p);
                r.set(cx - 6 * u, cy - 5 * u, cx + 6 * u, cy + 8 * u);
                canvas.drawRoundRect(r, 2 * u, 2 * u, p);
                break;
            }
            case KEY: {
                canvas.drawCircle(cx - 4 * u, cy, 4.5f * u, p);
                canvas.drawLine(cx, cy, cx + 9 * u, cy, p);
                canvas.drawLine(cx + 5 * u, cy, cx + 5 * u, cy + 4 * u, p);
                canvas.drawLine(cx + 9 * u, cy, cx + 9 * u, cy + 3 * u, p);
                break;
            }
            case INFO: {
                canvas.drawCircle(cx, cy, 9 * u, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy - 4 * u, 1.6f * u, p);
                p.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx, cy - 1 * u, cx, cy + 5 * u, p);
                break;
            }
            case DOT: {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 4 * u, p);
                break;
            }
            case ARROW_UP: {
                canvas.drawLine(cx, cy + 6 * u, cx, cy - 6 * u, p);
                Path path = new Path();
                path.moveTo(cx - 5 * u, cy - 1 * u);
                path.lineTo(cx, cy - 6 * u);
                path.lineTo(cx + 5 * u, cy - 1 * u);
                canvas.drawPath(path, p);
                break;
            }
            case SUN: {
                canvas.drawCircle(cx, cy, 4.4f * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4;
                    float x1 = (float) (cx + Math.cos(a) * 7.2f * u), y1 = (float) (cy + Math.sin(a) * 7.2f * u);
                    float x2 = (float) (cx + Math.cos(a) * 9.8f * u), y2 = (float) (cy + Math.sin(a) * 9.8f * u);
                    canvas.drawLine(x1, y1, x2, y2, p);
                }
                break;
            }
            case MOON: {
                Path outer = new Path();
                outer.addCircle(cx, cy, 8.4f * u, Path.Direction.CW);
                Path bite = new Path();
                bite.addCircle(cx + 4.8f * u, cy - 3.2f * u, 7.4f * u, Path.Direction.CW);
                Path moon = new Path();
                moon.op(outer, bite, Path.Op.DIFFERENCE);
                p.setStyle(Paint.Style.FILL);
                canvas.drawPath(moon, p);
                break;
            }
            case BATTERY: {
                r.set(cx - 8.6f * u, cy - 4.5f * u, cx + 5.6f * u, cy + 4.5f * u);
                canvas.drawRoundRect(r, 2f * u, 2f * u, p);
                p.setStyle(Paint.Style.FILL);
                r.set(cx + 7f * u, cy - 2f * u, cx + 9.2f * u, cy + 2f * u);
                canvas.drawRoundRect(r, 1f * u, 1f * u, p);
                break;
            }
            case CODE: {
                // 键位码：卡片 + 条码，一眼看出是「码」
                r.set(cx - 9 * u, cy - 6.5f * u, cx + 9 * u, cy + 6.5f * u);
                canvas.drawRoundRect(r, 2.6f * u, 2.6f * u, p);
                canvas.drawLine(cx - 5.5f * u, cy - 3 * u, cx - 5.5f * u, cy + 3 * u, p);
                canvas.drawLine(cx - 2.5f * u, cy - 3 * u, cx - 2.5f * u, cy + 3.4f * u, p);
                canvas.drawLine(cx + 0.5f * u, cy - 3.6f * u, cx + 0.5f * u, cy + 3 * u, p);
                p.setStyle(Paint.Style.FILL);
                r.set(cx + 3.4f * u, cy - 3.2f * u, cx + 6.6f * u, cy);
                canvas.drawRoundRect(r, 1.2f * u, 1.2f * u, p);
                r.set(cx + 3.4f * u, cy + 1.2f * u, cx + 6.6f * u, cy + 3.6f * u);
                canvas.drawRoundRect(r, 1.2f * u, 1.2f * u, p);
                break;
            }
            case HOTKEY: {
                // 方案热键：键帽 + 闪电（按一下就切）
                r.set(cx - 9.5f * u, cy - 1.5f * u, cx + 2.5f * u, cy + 8.5f * u);
                canvas.drawRoundRect(r, 2.8f * u, 2.8f * u, p);
                canvas.drawCircle(cx - 3.5f * u, cy + 3.5f * u, 1.5f * u, p);
                Path bolt = new Path();
                bolt.moveTo(cx + 3.2f * u, cy - 9 * u);
                bolt.lineTo(cx + 9.2f * u, cy - 9 * u);
                bolt.lineTo(cx + 5.6f * u, cy - 3.4f * u);
                bolt.lineTo(cx + 9.6f * u, cy - 3.4f * u);
                bolt.lineTo(cx + 2.6f * u, cy + 4.2f * u);
                bolt.lineTo(cx + 4.6f * u, cy - 2 * u);
                bolt.lineTo(cx + 1.4f * u, cy - 2 * u);
                bolt.close();
                p.setStyle(Paint.Style.FILL);
                canvas.drawPath(bolt, p);
                break;
            }
            case EYE: {
                // 视野滑动：眼睛
                Path eye = new Path();
                eye.moveTo(cx - 10 * u, cy);
                eye.quadTo(cx, cy - 8.6f * u, cx + 10 * u, cy);
                eye.quadTo(cx, cy + 8.6f * u, cx - 10 * u, cy);
                eye.close();
                canvas.drawPath(eye, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 3 * u, p);
                break;
            }
            case REC: {
                // 录制：圆点 + 外面一圈箭头
                canvas.drawCircle(cx, cy, 8.6f * u, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 3.4f * u, p);
                p.setStyle(Paint.Style.STROKE);
                break;
            }
            case RESET: {
                // 重置：红色圆形箭头
                r.set(cx - 8 * u, cy - 8 * u, cx + 8 * u, cy + 8 * u);
                canvas.drawArc(r, -55f, 285f, false, p);
                Path head = new Path();
                head.moveTo(cx + 8f * u, cy - 8.4f * u);
                head.lineTo(cx + 8.6f * u, cy - 1.4f * u);
                head.lineTo(cx + 1.8f * u, cy - 3.4f * u);
                head.close();
                p.setStyle(Paint.Style.FILL);
                canvas.drawPath(head, p);
                break;
            }
            case FLAKE: {
                for (int k = 0; k < 6; k++) {
                    double ang = Math.toRadians(k * 60);
                    float x2 = cx + (float) Math.cos(ang) * 8 * u;
                    float y2 = cy + (float) Math.sin(ang) * 8 * u;
                    canvas.drawLine(cx, cy, x2, y2, p);
                }
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 1.8f * u, p);
                p.setStyle(Paint.Style.STROKE);
                break;
            }
            case GRAIN: {
                r.set(cx - 7.5f * u, cy - 4.5f * u, cx + 7.5f * u, cy + 4.5f * u);
                canvas.drawOval(r, p);
                break;
            }
            case FLUFF: {
                canvas.drawCircle(cx - 2.5f * u, cy + 1.5f * u, 5.5f * u, p);
                canvas.drawCircle(cx + 3.5f * u, cy - 1.5f * u, 4.5f * u, p);
                break;
            }
            case FIREWORK: {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 1.8f * u, p);
                p.setStyle(Paint.Style.STROKE);
                for (int k = 0; k < 8; k++) {
                    double ang = Math.PI * k / 4;
                    float x1 = cx + (float) Math.cos(ang) * 3.6f * u;
                    float y1 = cy + (float) Math.sin(ang) * 3.6f * u;
                    float x2 = cx + (float) Math.cos(ang) * 8.6f * u;
                    float y2 = cy + (float) Math.sin(ang) * 8.6f * u;
                    canvas.drawLine(x1, y1, x2, y2, p);
                }
                break;
            }
            case DUST: {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 2.2f * u, p);
                break;
            }
            case BUBBLE: {
                canvas.drawCircle(cx, cy, 7.5f * u, p);
                break;
            }
            case STAR: {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 3.2f * u, p);
                p.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(cx, cy, 6.6f * u, p);
                break;
            }
            case SNOW: {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx - 5f * u, cy - 5f * u, 1.8f * u, p);
                canvas.drawCircle(cx, cy + 1f * u, 2.2f * u, p);
                canvas.drawCircle(cx + 5f * u, cy + 6.5f * u, 1.6f * u, p);
                break;
            }
            default:
                break;
        }
    }
}
