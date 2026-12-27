package com.keyflow;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.HorizontalScrollView;

/**
 * 横向方案条：明确把子视图裁在自己的矩形内。
 * 普通 HorizontalScrollView 在部分机型 + 卡片 clipChildren=false 的组合下，
 * 滑动松手后仍会把滚出去的方案画到卡片外，盖住右侧「新方案」按钮。
 */
public class ClipScroll extends HorizontalScrollView {
    public ClipScroll(Context c) {
        super(c);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);   // 方案条到头不再拉出光晕
        setHorizontalFadingEdgeEnabled(false);
        setFadingEdgeLength(0);
        setClipChildren(true);
        setClipToPadding(true);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int save = canvas.save();
        canvas.clipRect(0, 0, getWidth(), getHeight());
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);
    }
}
