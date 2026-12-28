package com.keyflow;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/* loaded from: classes.dex */
public class WrapRow extends ViewGroup {
    private final int rowGap;

    public WrapRow(Context context) {
        super(context);
        this.rowGap = Ui.dp(context, 6.0f);
        setClipChildren(true);
        setClipToPadding(true);
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        int max = Math.max(0, (View.MeasureSpec.getSize(i) - getPaddingLeft()) - getPaddingRight());
        int i3 = 0;
        int i4 = 0;
        int i5 = 0;
        int i6 = 0;
        for (int i7 = 0; i7 < getChildCount(); i7++) {
            View childAt = getChildAt(i7);
            if (childAt.getVisibility() != 8) {
                measureChildWithMargins(childAt, i, 0, i2, 0);
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) childAt.getLayoutParams();
                int measuredWidth = childAt.getMeasuredWidth() + marginLayoutParams.leftMargin + marginLayoutParams.rightMargin;
                int measuredHeight = childAt.getMeasuredHeight() + marginLayoutParams.topMargin + marginLayoutParams.bottomMargin;
                if (i6 > 0 && i6 + measuredWidth > max) {
                    i4 += i5 + this.rowGap;
                    i5 = 0;
                    i6 = 0;
                }
                i6 += measuredWidth;
                i5 = Math.max(i5, measuredHeight);
                i3 = Math.max(i3, i6);
            }
        }
        setMeasuredDimension(resolveSize(i3 + getPaddingLeft() + getPaddingRight(), i), resolveSize(i4 + i5 + getPaddingTop() + getPaddingBottom(), i2));
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
        int max = Math.max(0, ((i3 - i) - getPaddingLeft()) - getPaddingRight());
        int paddingTop = getPaddingTop();
        int i5 = 0;
        int i6 = 0;
        for (int i7 = 0; i7 < getChildCount(); i7++) {
            View childAt = getChildAt(i7);
            if (childAt.getVisibility() != 8) {
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) childAt.getLayoutParams();
                int measuredWidth = childAt.getMeasuredWidth() + marginLayoutParams.leftMargin + marginLayoutParams.rightMargin;
                int measuredHeight = childAt.getMeasuredHeight() + marginLayoutParams.topMargin + marginLayoutParams.bottomMargin;
                if (i5 > 0 && i5 + measuredWidth > max) {
                    paddingTop += i6 + this.rowGap;
                    i5 = 0;
                    i6 = 0;
                }
                int paddingLeft = getPaddingLeft() + i5 + marginLayoutParams.leftMargin;
                int i8 = marginLayoutParams.topMargin + paddingTop;
                childAt.layout(paddingLeft, i8, childAt.getMeasuredWidth() + paddingLeft, childAt.getMeasuredHeight() + i8);
                i5 += measuredWidth;
                i6 = Math.max(i6, measuredHeight);
            }
        }
    }
}
