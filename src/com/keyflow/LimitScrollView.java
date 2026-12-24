package com.keyflow;

import android.content.Context;
import android.widget.ScrollView;

/** 内容少时按内容高度显示，内容多时限制最大高度并内部滚动。 */
public class LimitScrollView extends ScrollView {
    public int maxHeight;

    public LimitScrollView(Context c) {
        super(c);
        setVerticalScrollBarEnabled(false);
        setHorizontalScrollBarEnabled(false);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (maxHeight > 0 && getMeasuredHeight() > maxHeight) {
            setMeasuredDimension(getMeasuredWidth(), maxHeight);
        }
    }
}
