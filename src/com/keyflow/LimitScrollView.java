package com.keyflow;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.ScrollView;

/** 内容少时按内容高度显示，内容多时限制最大高度并内部滚动。 */
public class LimitScrollView extends ScrollView {
    public int maxHeight;

    public LimitScrollView(Context c) {
        super(c);
        setVerticalScrollBarEnabled(false);
        setHorizontalScrollBarEnabled(false);
        // 弹窗里的长列表同样不要过度滚动：到顶再拉不出现拉伸/边缘光
        setOverScrollMode(OVER_SCROLL_NEVER);
        setVerticalFadingEdgeEnabled(false);
        setHorizontalFadingEdgeEnabled(false);
        setFadingEdgeLength(0);
    }

    /**
     * 手指一落进来就把父级页面的拦截关掉，直到抬手。
     *
     * <p>必须写在 onInterceptTouchEvent 里：子项那一行是可点的（带 OnClickListener），
     * DOWN 会被子 View 吃掉，本 View 的 OnTouchListener 根本收不到事件，父 ScrollView
     * 照样会在 MOVE 时把手势抢走——这就是「子项滑到底继续滑会带动父页面」的根因。
     */
    @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        boolean r = super.onTouchEvent(ev);
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        }
        // 到顶/到底继续同向拉：吞掉事件，别让外层页面跟着动
        return true;
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (maxHeight > 0 && getMeasuredHeight() > maxHeight) {
            setMeasuredDimension(getMeasuredWidth(), maxHeight);
        }
    }
}
