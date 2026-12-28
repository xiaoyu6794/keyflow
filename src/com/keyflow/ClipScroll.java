package com.keyflow;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.HorizontalScrollView;

/* loaded from: classes.dex */
public class ClipScroll extends HorizontalScrollView {
    public ClipScroll(Context context) {
        super(context);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(2);
        setHorizontalFadingEdgeEnabled(false);
        setFadingEdgeLength(0);
        setClipChildren(true);
        setClipToPadding(true);
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void dispatchDraw(Canvas canvas) {
        int save = canvas.save();
        canvas.clipRect(0, 0, getWidth(), getHeight());
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);
    }
}
