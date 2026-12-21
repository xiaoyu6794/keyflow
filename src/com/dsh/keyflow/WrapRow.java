package com.dsh.keyflow;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * 自动换行的横向行：方案标签多的时候换到下一行，
 * 不再用横向滚动把半个「方案三」裁掉。
 */
public class WrapRow extends ViewGroup {
    private final int rowGap;

    public WrapRow(Context c) {
        super(c);
        rowGap = Ui.dp(c, 6);
        setClipChildren(true);
        setClipToPadding(true);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int avail = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int x = 0, y = 0, rowH = 0, maxW = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            measureChildWithMargins(ch, widthMeasureSpec, 0, heightMeasureSpec, 0);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) ch.getLayoutParams();
            int cw = ch.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            int chh = ch.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            if (x > 0 && x + cw > avail) {
                x = 0;
                y += rowH + rowGap;
                rowH = 0;
            }
            x += cw;
            rowH = Math.max(rowH, chh);
            maxW = Math.max(maxW, x);
        }
        int w = maxW + getPaddingLeft() + getPaddingRight();
        int h = y + rowH + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int avail = Math.max(0, r - l - getPaddingLeft() - getPaddingRight());
        int x = 0, y = getPaddingTop(), rowH = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) ch.getLayoutParams();
            int cw = ch.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            int chh = ch.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            if (x > 0 && x + cw > avail) {
                x = 0;
                y += rowH + rowGap;
                rowH = 0;
            }
            int left = getPaddingLeft() + x + lp.leftMargin;
            int top = y + lp.topMargin;
            ch.layout(left, top, left + ch.getMeasuredWidth(), top + ch.getMeasuredHeight());
            x += cw;
            rowH = Math.max(rowH, chh);
        }
    }
}
