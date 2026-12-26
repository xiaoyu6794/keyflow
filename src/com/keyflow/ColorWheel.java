package com.keyflow;

import android.content.Context;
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

/** HSV 调色盘：角度 = 色相，半径 = 饱和度，按住拖动选色。 */
public class ColorWheel extends View {

    public interface OnChange { void onChange(int color); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float hue = 0f;      // 0..360
    private float sat = 0f;      // 0..1
    private float radius = 1f;
    private android.graphics.Bitmap cache;      // 色盘本体缓存：每次切主题整页重建时不再重算着色器，也不会闪
    private OnChange cb;

    public ColorWheel(Context c) { super(c); }

    public void setOnChange(OnChange c) { cb = c; }

    public int color() {
        return Color.HSVToColor(new float[]{hue, Math.max(0f, Math.min(1f, sat)), 1f});
    }

    /** 外部给一个颜色（比如当前按键色），把选择圈挪过去。 */
    public void setColor(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hue = hsv[0];
        sat = Math.max(0f, Math.min(1f, hsv[1]));
        invalidate();
    }

    private void buildCache() {
        int w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
        if (cache != null && cache.getWidth() == w && cache.getHeight() == h) return;
        cache = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(cache);
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(cx, cy) - Ui.dp(getContext(), 6);
        int[] colors = new int[]{
                Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED};
        SweepGradient sweep = new SweepGradient(cx, cy, colors, null);
        RadialGradient rad = new RadialGradient(cx, cy, r,
                0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
        bp.setStyle(Paint.Style.FILL);
        bp.setShader(new ComposeShader(sweep, rad, PorterDuff.Mode.SRC_OVER));
        bc.drawCircle(cx, cy, r, bp);
    }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        radius = Math.min(cx, cy) - Ui.dp(getContext(), 6);
        buildCache();
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setAlpha(255);
        canvas.drawBitmap(cache, 0, 0, p);

        float rad2 = sat * radius;
        double ang = Math.toRadians(hue);
        float sx = cx + (float) Math.cos(ang) * rad2;
        float sy = cy + (float) Math.sin(ang) * rad2;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(getContext(), 3));
        p.setColor(0xFFFFFFFF);
        canvas.drawCircle(sx, sy, Ui.dp(getContext(), 11), p);
        p.setStrokeWidth(Ui.dp(getContext(), 1));
        p.setColor(0x66000000);
        canvas.drawCircle(sx, sy, Ui.dp(getContext(), 12.5f), p);
    }

    private void pick(float x, float y) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float dx = x - cx, dy = y - cy;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        sat = Math.min(1f, radius <= 0 ? 0f : dist / radius);
        hue = (float) Math.toDegrees(Math.atan2(dy, dx));
        if (hue < 0) hue += 360f;
        invalidate();
        if (cb != null) cb.onChange(color());
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // 放在 ScrollView 里时，不抢父容器的拦截权，否则一拖就被列表当成滚动，
                // 结果只能点不能滑
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                pick(e.getX(), e.getY());
                return true;
            case MotionEvent.ACTION_MOVE:
                pick(e.getX(), e.getY());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return true;
        }
    }
}
