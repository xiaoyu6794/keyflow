package com.keyflow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;

/* loaded from: classes.dex */
public class ColorWheel extends View {
    private Bitmap cache;
    private OnChange cb;
    private float hue;
    private final Paint p;
    private float radius;
    private float sat;

    public interface OnChange {
        void onChange(int i);
    }

    public ColorWheel(Context context) {
        super(context);
        this.p = new Paint(1);
        this.hue = 0.0f;
        this.sat = 0.0f;
        this.radius = 1.0f;
    }

    public void setOnChange(OnChange onChange) {
        this.cb = onChange;
    }

    public int color() {
        return Color.HSVToColor(new float[]{this.hue, Math.max(0.0f, Math.min(1.0f, this.sat)), 1.0f});
    }

    public void setColor(int i) {
        float[] fArr = new float[3];
        Color.colorToHSV(i, fArr);
        this.hue = fArr[0];
        this.sat = Math.max(0.0f, Math.min(1.0f, fArr[1]));
        invalidate();
    }

    private void buildCache() {
        int max = Math.max(1, getWidth());
        int max2 = Math.max(1, getHeight());
        if (this.cache != null && this.cache.getWidth() == max && this.cache.getHeight() == max2) {
            return;
        }
        this.cache = Bitmap.createBitmap(max, max2, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(this.cache);
        float f = max / 2.0f;
        float f2 = max2 / 2.0f;
        float min = Math.min(f, f2) - Ui.dp(getContext(), 6.0f);
        SweepGradient sweepGradient = new SweepGradient(f, f2, new int[]{-65536, -256, -16711936, -16711681, -16776961, -65281, -65536}, (float[]) null);
        RadialGradient radialGradient = new RadialGradient(f, f2, min, -1, 16777215, Shader.TileMode.CLAMP);
        Paint paint = new Paint(1);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new ComposeShader(sweepGradient, radialGradient, PorterDuff.Mode.SRC_OVER));
        canvas.drawCircle(f, f2, min, paint);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth() / 2.0f;
        float height = getHeight() / 2.0f;
        this.radius = Math.min(width, height) - Ui.dp(getContext(), 6.0f);
        buildCache();
        this.p.setStyle(Paint.Style.FILL);
        this.p.setShader(null);
        this.p.setAlpha(255);
        canvas.drawBitmap(this.cache, 0.0f, 0.0f, this.p);
        float f = this.sat * this.radius;
        double radians = Math.toRadians(this.hue);
        float cos = width + (((float) Math.cos(radians)) * f);
        float sin = height + (((float) Math.sin(radians)) * f);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeWidth(Ui.dp(getContext(), 3.0f));
        this.p.setColor(-1);
        canvas.drawCircle(cos, sin, Ui.dp(getContext(), 11.0f), this.p);
        this.p.setStrokeWidth(Ui.dp(getContext(), 1.0f));
        this.p.setColor(1711276032);
        canvas.drawCircle(cos, sin, Ui.dp(getContext(), 12.5f), this.p);
    }

    private void pick(float f, float f2) {
        float width = f - (getWidth() / 2.0f);
        float height = f2 - (getHeight() / 2.0f);
        this.sat = Math.min(1.0f, this.radius <= 0.0f ? 0.0f : ((float) Math.sqrt((width * width) + (height * height))) / this.radius);
        this.hue = (float) Math.toDegrees(Math.atan2(height, width));
        if (this.hue < 0.0f) {
            this.hue += 360.0f;
        }
        invalidate();
        if (this.cb != null) {
            this.cb.onChange(color());
        }
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        switch (motionEvent.getActionMasked()) {
            case 0:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                pick(motionEvent.getX(), motionEvent.getY());
                break;
            case 1:
            case 3:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                    break;
                }
                break;
            case 2:
                pick(motionEvent.getX(), motionEvent.getY());
                break;
        }
        return true;
    }
}
