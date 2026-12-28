package com.keyflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.List;

/* loaded from: classes.dex */
public final class Accordion {
    private static final int MAX_DP = 220;
    private static WeakReference<Accordion> current;
    private static String openKey;
    private final Activity act;
    private ValueAnimator anim;
    private final Ico arrow;
    private final LinearLayout body;
    private List<Item> items;
    private final LinearLayout kids;
    private final String name;
    private Runnable onOpen;
    private final OnPick onPick;
    private boolean open;
    private final ScrollView page;
    private final LinearLayout root;
    private final LimitScrollView scroller;
    private int sel;
    private final TextView summary;
    private TextView titleView;
    private boolean autoClose = false;
    private boolean selOnPick = true;
    private boolean rowsAsCards = false;
    private int cols = 1;

    public interface OnPick {
        String onPick(int i);
    }

    public static final class Item {
        private final boolean chip;
        private final int state;
        public final String sub;
        public final String tag;
        public final String title;

        public Item(String str, String str2) {
            this(str, str2, str2 == null || str2.length() == 0, 0, null);
        }

        private Item(String str, String str2, boolean z, int i, String str3) {
            this.title = str;
            this.sub = str2;
            this.chip = z;
            this.state = i;
            this.tag = str3;
        }

        public static Item row(String str) {
            return new Item(str, null, false, 0, null);
        }

        public static Item row(String str, String str2) {
            return new Item(str, null, false, 0, str2);
        }

        public static Item tagged(String str, String str2, String str3) {
            return new Item(str, str2, false, 0, str3);
        }

        public static Item toggle(String str, String str2, boolean z) {
            return new Item(str, str2, false, z ? 1 : 2, null);
        }

        boolean chip() {
            return this.chip;
        }

        int state() {
            return this.state;
        }
    }

    public Accordion(Activity activity, ScrollView scrollView, String str, String str2, List<Item> list, int i, OnPick onPick) {
        this.name = str;
        this.act = activity;
        this.page = scrollView;
        this.items = list;
        this.sel = i;
        this.onPick = onPick;
        this.root = Ui.col(activity);
        this.root.setClipChildren(true);
        LinearLayout row = Ui.row(activity);
        row.setPadding(dp(16.0f), dp(12.0f), dp(12.0f), dp(12.0f));
        this.titleView = Ui.text(activity, str, 13.5f, Ui.INK, true);
        row.addView(this.titleView, new LinearLayout.LayoutParams(-2, -2));
        this.summary = Ui.text(activity, str2 == null ? "" : str2, 11.5f, Ui.SUB, false);
        this.summary.setVisibility((str2 == null || str2.length() == 0) ? 4 : 0);
        this.summary.setGravity(8388629);
        this.summary.setSingleLine(true);
        this.summary.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.leftMargin = dp(10.0f);
        this.summary.setMaxWidth(dp(150.0f));
        row.addView(this.summary, layoutParams);
        this.arrow = new Ico(activity, 4).color(Ui.dark ? -7432280 : -3948330);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(14.0f), dp(14.0f));
        layoutParams2.leftMargin = dp(8.0f);
        row.addView(this.arrow, layoutParams2);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.Accordion.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Accordion.this.toggle();
            }
        });
        this.root.addView(row, new LinearLayout.LayoutParams(-1, -2));
        this.body = Ui.col(activity);
        this.body.setClipChildren(true);
        this.body.setVisibility(8);
        this.root.addView(this.body, new LinearLayout.LayoutParams(-1, 0));
        this.scroller = new LimitScrollView(activity);
        this.scroller.maxHeight = dp(220.0f);
        this.scroller.setNestedScrollingEnabled(false);
        this.scroller.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.Accordion.2
            private float lastY;

            /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
            /* JADX WARN: Code restructure failed: missing block: B:12:0x003f, code lost:
            
                return false;
             */
            @Override // android.view.View.OnTouchListener
            /*
                Code decompiled incorrectly, please refer to instructions dump.
            */
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.lastY = motionEvent.getY();
                        if (view.getParent() != null) {
                            view.getParent().requestDisallowInterceptTouchEvent(true);
                            break;
                        }
                        break;
                    case 1:
                    case 3:
                        if (view.getParent() != null) {
                            view.getParent().requestDisallowInterceptTouchEvent(false);
                            break;
                        }
                        break;
                    case 2:
                        this.lastY = motionEvent.getY();
                        if (view.getParent() != null) {
                            view.getParent().requestDisallowInterceptTouchEvent(true);
                            break;
                        }
                        break;
                }
                return false;
            }
        });
        this.scroller.setClipChildren(true);
        this.scroller.setClipToPadding(true);
        this.scroller.setPadding(0, dp(8.0f), 0, dp(8.0f));
        FrameLayout frameLayout = new FrameLayout(activity);
        frameLayout.setClipChildren(true);
        View view = new View(activity);
        view.setBackgroundColor(Ui.dark ? 536870911 : 437196586);
        FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(dp(1.5f), -1, 8388611);
        layoutParams3.leftMargin = dp(16.0f) + dp(14.0f);
        layoutParams3.topMargin = dp(2.0f);
        layoutParams3.bottomMargin = dp(2.0f);
        frameLayout.addView(view, layoutParams3);
        this.kids = Ui.col(activity);
        this.kids.setClipChildren(false);
        this.kids.setClipToPadding(false);
        this.kids.setPadding(dp(16.0f) + dp(14.0f) + dp(12.0f), 0, dp(16.0f), 0);
        frameLayout.addView(this.kids, new FrameLayout.LayoutParams(-1, -2));
        this.scroller.addView(frameLayout, new FrameLayout.LayoutParams(-1, -2));
        this.body.addView(this.scroller, new LinearLayout.LayoutParams(-1, -2));
        buildKids();
        if (this.name != null && this.name.equals(openKey)) {
            openInstantly();
        }
    }

    public static void forget() {
        openKey = null;
        current = null;
    }

    private void openInstantly() {
        if (this.open) {
            return;
        }
        this.open = true;
        openKey = this.name;
        current = new WeakReference<>(this);
        buildKids();
        if (this.anim != null) {
            this.anim.cancel();
            this.anim = null;
        }
        this.arrow.setRotation(90.0f);
        this.body.setVisibility(0);
        this.body.getLayoutParams().height = -2;
        this.body.requestLayout();
        this.scroller.scrollTo(0, 0);
        for (int i = 0; i < this.kids.getChildCount(); i++) {
            View childAt = this.kids.getChildAt(i);
            childAt.animate().cancel();
            childAt.setAlpha(1.0f);
            childAt.setTranslationY(0.0f);
        }
        this.scroller.post(new Runnable() { // from class: com.keyflow.Accordion.3
            @Override // java.lang.Runnable
            public void run() {
                Accordion.this.fitMaxHeight();
            }
        });
    }

    public View view() {
        return this.root;
    }

    public void setItems(List<Item> list) {
        this.items = list;
        buildKids();
        afterContentChanged();
    }

    public void setOnOpen(Runnable runnable) {
        this.onOpen = runnable;
    }

    public void setTitle(String str) {
        if (this.titleView == null || str == null) {
            return;
        }
        this.titleView.setText(str);
    }

    public int selected() {
        return this.sel;
    }

    public Accordion setHeadIcon(int i, int i2) {
        if (this.root.getChildCount() == 0) {
            return this;
        }
        View childAt = this.root.getChildAt(0);
        if (!(childAt instanceof LinearLayout)) {
            return this;
        }
        LinearLayout linearLayout = (LinearLayout) childAt;
        LinearLayout linearLayout2 = new LinearLayout(this.act);
        linearLayout2.setGravity(17);
        linearLayout2.setBackground(Ui.round(Ui.LAV, 11.0f, this.act, 0, 0.0f));
        linearLayout2.addView(new Ico(this.act, i).color(i2), new LinearLayout.LayoutParams(dp(19.0f), dp(19.0f)));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(36.0f), dp(36.0f));
        layoutParams.rightMargin = dp(12.0f);
        linearLayout.addView(linearLayout2, 0, layoutParams);
        linearLayout.setGravity(16);
        linearLayout.setPadding(dp(16.0f), dp(10.0f), dp(12.0f), dp(10.0f));
        return this;
    }

    public Accordion setSelectOnPick(boolean z) {
        this.selOnPick = z;
        return this;
    }

    public Accordion setRowsAsCards(boolean z) {
        this.rowsAsCards = z;
        if (this.open) {
            buildKids();
        }
        return this;
    }

    public Accordion setSelected(int i) {
        this.sel = i;
        if (this.open) {
            buildKids();
        }
        return this;
    }

    public Accordion setPillSummary(String str, int i, int i2) {
        this.summary.setText(str);
        this.summary.setTextColor(i);
        this.summary.setTextSize(10.0f);
        this.summary.setBackground(Ui.round(i2, 9.0f, this.act, 0, 0.0f));
        this.summary.setPadding(dp(8.0f), dp(3.0f), dp(8.0f), dp(3.0f));
        this.summary.setVisibility(0);
        return this;
    }

    public Accordion setColumns(int i) {
        this.cols = Math.max(1, i);
        if (this.open) {
            buildKids();
            afterContentChanged();
        }
        return this;
    }

    public void setAutoClose(boolean z) {
        this.autoClose = z;
    }

    public boolean isOpen() {
        return this.open;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggle() {
        if (this.open) {
            close(true);
        } else {
            expand();
        }
    }

    public void expand() {
        Accordion accordion = current == null ? null : current.get();
        if (accordion != null && accordion != this) {
            accordion.close(true);
        }
        openKey = this.name;
        current = new WeakReference<>(this);
        if (this.open) {
            return;
        }
        this.open = true;
        if (this.onOpen != null) {
            Runnable runnable = this.onOpen;
            this.onOpen = null;
            runnable.run();
        }
        buildKids();
        this.arrow.animate().rotation(90.0f).setDuration(190L).start();
        this.body.setVisibility(0);
        this.scroller.scrollTo(0, 0);
        final ViewGroup.LayoutParams layoutParams = this.body.getLayoutParams();
        animateH(layoutParams, this.body.getHeight(), measureTarget(), new Runnable() { // from class: com.keyflow.Accordion.4
            @Override // java.lang.Runnable
            public void run() {
                layoutParams.height = -2;
                Accordion.this.body.requestLayout();
                Accordion.this.fitMaxHeight();
                Accordion.this.scrollIntoView();
            }
        });
        stagger();
    }

    public void close(boolean z) {
        if (this.open) {
            this.open = false;
            if (this.name != null && this.name.equals(openKey)) {
                openKey = null;
            }
            if (current != null && current.get() == this) {
                current = null;
            }
            this.arrow.animate().rotation(0.0f).setDuration(190L).start();
            final ViewGroup.LayoutParams layoutParams = this.body.getLayoutParams();
            animateH(layoutParams, this.body.getHeight(), 0, new Runnable() { // from class: com.keyflow.Accordion.5
                @Override // java.lang.Runnable
                public void run() {
                    layoutParams.height = 0;
                    Accordion.this.body.setVisibility(8);
                    Accordion.this.body.requestLayout();
                }
            });
        }
    }

    private void animateH(final ViewGroup.LayoutParams layoutParams, int i, int i2, final Runnable runnable) {
        if (this.anim != null) {
            this.anim.cancel();
            this.anim = null;
        }
        this.anim = ValueAnimator.ofInt(i, i2);
        this.anim.setDuration(230L);
        this.anim.setInterpolator(new DecelerateInterpolator());
        this.anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.Accordion.6
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                layoutParams.height = ((Integer) valueAnimator.getAnimatedValue()).intValue();
                Accordion.this.body.requestLayout();
            }
        });
        this.anim.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.Accordion.7
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                Accordion.this.anim = null;
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        this.anim.start();
    }

    private void stagger() {
        for (int i = 0; i < this.kids.getChildCount(); i++) {
            View childAt = this.kids.getChildAt(i);
            childAt.animate().cancel();
            childAt.setAlpha(0.0f);
            childAt.setTranslationY(dp(4.0f));
            childAt.animate().alpha(1.0f).translationY(0.0f).setStartDelay(Math.min(i, 8) * 26).setDuration(190L).start();
        }
    }

    private void afterContentChanged() {
        if (!this.open) {
            buildKids();
            return;
        }
        this.scroller.post(new Runnable() { // from class: com.keyflow.Accordion.8
            @Override // java.lang.Runnable
            public void run() {
                Accordion.this.fitMaxHeight();
            }
        });
        final ViewGroup.LayoutParams layoutParams = this.body.getLayoutParams();
        int measureTarget = measureTarget();
        this.body.getHeight();
        layoutParams.height = measureTarget;
        this.body.requestLayout();
        this.scroller.post(new Runnable() { // from class: com.keyflow.Accordion.9
            @Override // java.lang.Runnable
            public void run() {
                if (Accordion.this.open) {
                    layoutParams.height = -2;
                    Accordion.this.body.requestLayout();
                }
            }
        });
    }

    private int measureTarget() {
        ViewGroup.LayoutParams layoutParams = this.body.getLayoutParams();
        int i = layoutParams.height;
        layoutParams.height = -2;
        this.body.measure(View.MeasureSpec.makeMeasureSpec(this.body.getWidth() > 0 ? this.body.getWidth() : this.act.getResources().getDisplayMetrics().widthPixels, 1073741824), View.MeasureSpec.makeMeasureSpec(0, 0));
        int measuredHeight = this.body.getMeasuredHeight();
        layoutParams.height = i;
        return Math.max(measuredHeight, 0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fitMaxHeight() {
        if (this.kids.getChildCount() == 0) {
            return;
        }
        View childAt = this.kids.getChildAt(0);
        int height = childAt.getHeight();
        ViewGroup.LayoutParams layoutParams = childAt.getLayoutParams();
        if (layoutParams instanceof LinearLayout.LayoutParams) {
            height += ((LinearLayout.LayoutParams) layoutParams).bottomMargin;
        }
        if (height <= 0) {
            return;
        }
        int paddingTop = this.scroller.getPaddingTop() + this.scroller.getPaddingBottom();
        int max = (Math.max(1, (dp(220.0f) - paddingTop) / height) * height) + paddingTop;
        if (Math.abs(max - this.scroller.maxHeight) > 1) {
            this.scroller.maxHeight = max;
            this.scroller.requestLayout();
            this.body.requestLayout();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void scrollIntoView() {
        if (this.page == null) {
            return;
        }
        this.root.post(new Runnable() { // from class: com.keyflow.Accordion.10
            @Override // java.lang.Runnable
            public void run() {
                int i;
                int[] iArr = new int[2];
                int[] iArr2 = new int[2];
                Accordion.this.root.getLocationOnScreen(iArr);
                Accordion.this.page.getLocationOnScreen(iArr2);
                int scrollY = (iArr[1] - iArr2[1]) + Accordion.this.page.getScrollY();
                int height = Accordion.this.root.getHeight() + scrollY;
                int scrollY2 = Accordion.this.page.getScrollY();
                int height2 = Accordion.this.page.getHeight() + scrollY2;
                int dp = Accordion.this.dp(16.0f);
                if (height > height2) {
                    i = (height - Accordion.this.page.getHeight()) + dp;
                } else {
                    i = scrollY < scrollY2 ? scrollY - dp : scrollY2;
                }
                if (i != scrollY2) {
                    Accordion.this.page.smoothScrollTo(0, Math.max(0, i));
                }
            }
        });
    }

    private void buildKids() {
        this.kids.removeAllViews();
        int size = this.items.size();
        LinearLayout linearLayout = null;
        Flow flow = null;
        int i = 0;
        while (i < size) {
            Item item = this.items.get(i);
            if (item.chip()) {
                if (flow == null) {
                    flow = new Flow(this.act);
                    flow.setPadding(0, dp(2.0f), 0, dp(6.0f));
                    this.kids.addView(flow, new LinearLayout.LayoutParams(-1, -2));
                }
                flow.addView(chip(item, i));
            } else if (this.cols > 1) {
                if (linearLayout == null || linearLayout.getChildCount() >= this.cols) {
                    linearLayout = Ui.row(this.act);
                    linearLayout.setBaselineAligned(false);
                    linearLayout.setGravity(16);
                    linearLayout.setClipChildren(false);
                    linearLayout.setClipToPadding(false);
                    this.kids.addView(linearLayout, new LinearLayout.LayoutParams(-1, -2));
                }
                boolean z = i == size + (-1);
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
                layoutParams.rightMargin = (z || linearLayout.getChildCount() == this.cols - 1) ? 0 : dp(4.0f);
                layoutParams.bottomMargin = dp(6.0f);
                linearLayout.addView(row(item, i), layoutParams);
                flow = null;
            } else {
                this.kids.addView(row(item, i));
                flow = null;
            }
            i++;
        }
        if (this.cols > 1 && linearLayout != null) {
            while (linearLayout.getChildCount() < this.cols) {
                linearLayout.addView(new View(this.act), new LinearLayout.LayoutParams(0, -2, 1.0f));
            }
        }
    }

    private int selBg() {
        return Ui.dark ? 858692607 : 523802879;
    }

    private View chip(Item item, final int i) {
        GradientDrawable chip;
        boolean z = i == this.sel;
        TextView text = Ui.text(this.act, item.title, 12.0f, z ? selInk() : Ui.INK, true);
        text.setPadding(dp(13.0f), dp(8.0f), dp(13.0f), dp(8.0f));
        if (z) {
            chip = Ui.round(selBg(), 12.0f, this.act, withAlpha(selInk(), 102), 1.0f);
        } else {
            chip = Ui.chip(this.act, 12.0f);
        }
        text.setBackground(chip);
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.Accordion.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Accordion.this.pick(i);
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.rightMargin = dp(8.0f);
        layoutParams.bottomMargin = dp(6.0f);
        text.setLayoutParams(layoutParams);
        return text;
    }

    private View row(Item item, final int i) {
        Drawable glass;
        boolean z = i == this.sel && item.state() == 0;
        boolean z2 = this.cols > 1;
        boolean z3 = z2 || this.rowsAsCards;
        LinearLayout row = Ui.row(this.act);
        row.setPadding(dp(z3 ? 11.0f : 12.0f), dp(z3 ? 8.0f : 9.0f), dp(z3 ? 11.0f : 12.0f), dp(z3 ? 8.0f : 9.0f));
        if (z) {
            glass = Ui.round(selBg(), 12.0f, this.act, withAlpha(selInk(), 102), 1.0f);
        } else {
            Activity activity = this.act;
            glass = z3 ? Ui.glass(activity, 12.0f) : Ui.round(0, 12.0f, activity, 0, 0.0f);
        }
        row.setBackground(glass);
        LinearLayout col = Ui.col(this.act);
        TextView text = Ui.text(this.act, item.title, 12.5f, z ? selInk() : Ui.INK, true);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(text);
        if (item.sub != null && item.sub.length() > 0) {
            TextView text2 = Ui.text(this.act, item.sub, 10.0f, Ui.FAINT, false);
            text2.setMaxLines(2);
            text2.setEllipsize(TextUtils.TruncateAt.END);
            text2.setLineSpacing(dp(2.0f), 1.0f);
            text2.setPadding(0, dp(2.0f), 0, 0);
            col.addView(text2);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (item.tag != null && item.tag.length() > 0) {
            View text3 = Ui.text(this.act, item.tag, 9.5f, Ui.GREEN, true);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.leftMargin = dp(z2 ? 6.0f : 8.0f);
            row.addView(text3, layoutParams);
        }
        if (item.state() != 0 && !z2) {
            Switch r9 = new Switch(this.act);
            Ui.tintSwitch(r9);
            r9.setChecked(item.state() == 1);
            r9.setClickable(false);
            r9.setFocusable(false);
            r9.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.leftMargin = dp(10.0f);
            row.addView(r9, layoutParams2);
        }
        if (z && !z2 && item.tag == null) {
            row.addView(new Ico(this.act, 3).color(selInk()), new LinearLayout.LayoutParams(dp(14.0f), dp(14.0f)));
        }
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.bottomMargin = dp(z3 ? 6.0f : 4.0f);
        row.setLayoutParams(layoutParams3);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.Accordion.12
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Accordion.this.pick(i);
            }
        });
        return row;
    }

    private int selInk() {
        if (Ui.dark) {
            return -6502145;
        }
        return Ui.ACCENT_DEEP;
    }

    private static int withAlpha(int i, int i2) {
        return (i & 16777215) | (i2 << 24);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void pick(int i) {
        if (this.selOnPick) {
            this.sel = i;
        }
        String onPick = this.onPick != null ? this.onPick.onPick(i) : null;
        if (onPick != null) {
            this.summary.animate().alpha(0.0f).setDuration(90L).withEndAction(new Runnable() { // from class: com.keyflow.Accordion.13
                @Override // java.lang.Runnable
                public void run() {
                    Accordion.this.summary.animate().alpha(1.0f).setDuration(140L).start();
                }
            }).start();
            this.summary.setText(onPick);
        }
        if (this.selOnPick) {
            buildKids();
        }
        if (this.autoClose) {
            close(true);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int dp(float f) {
        return Ui.dp(this.act, f);
    }

    static final class Flow extends ViewGroup {
        Flow(Context context) {
            super(context);
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int size = (View.MeasureSpec.getSize(i) - getPaddingLeft()) - getPaddingRight();
            int i3 = 0;
            int i4 = 0;
            int i5 = 0;
            for (int i6 = 0; i6 < getChildCount(); i6++) {
                View childAt = getChildAt(i6);
                measureChild(childAt, View.MeasureSpec.makeMeasureSpec(size, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(0, 0));
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) childAt.getLayoutParams();
                int measuredWidth = childAt.getMeasuredWidth() + marginLayoutParams.leftMargin + marginLayoutParams.rightMargin;
                if (i5 > 0 && i5 + measuredWidth > size) {
                    i3 += i4;
                    i4 = 0;
                    i5 = 0;
                }
                i5 += measuredWidth;
                i4 = Math.max(i4, childAt.getMeasuredHeight() + marginLayoutParams.topMargin + marginLayoutParams.bottomMargin);
            }
            setMeasuredDimension(View.MeasureSpec.getSize(i), i3 + i4 + getPaddingTop() + getPaddingBottom());
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
            int paddingLeft = ((i3 - i) - getPaddingLeft()) - getPaddingRight();
            int paddingLeft2 = getPaddingLeft();
            int paddingTop = getPaddingTop();
            int i5 = 0;
            for (int i6 = 0; i6 < getChildCount(); i6++) {
                View childAt = getChildAt(i6);
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) childAt.getLayoutParams();
                int measuredWidth = childAt.getMeasuredWidth() + marginLayoutParams.leftMargin + marginLayoutParams.rightMargin;
                if (paddingLeft2 > getPaddingLeft() && (paddingLeft2 + measuredWidth) - marginLayoutParams.leftMargin > getPaddingLeft() + paddingLeft) {
                    paddingLeft2 = getPaddingLeft();
                    paddingTop += i5;
                    i5 = 0;
                }
                int i7 = marginLayoutParams.leftMargin + paddingLeft2;
                int i8 = marginLayoutParams.topMargin + paddingTop;
                childAt.layout(i7, i8, childAt.getMeasuredWidth() + i7, childAt.getMeasuredHeight() + i8);
                paddingLeft2 += measuredWidth;
                i5 = Math.max(i5, childAt.getMeasuredHeight() + marginLayoutParams.topMargin + marginLayoutParams.bottomMargin);
            }
        }
    }
}
