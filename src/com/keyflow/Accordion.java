package com.keyflow;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 设置页里「父项点开、子项在下面展开」的手风琴，用来替掉「点一行弹一个选择弹窗」。
 *
 * <p>约定：同一个页面同时只展开一组（点开新的会自动收起旧的）；折叠时父项只占一行，
 * 右边是当前值摘要 + 一个会转的箭头；子项左缩进 14dp 并带一条层级竖线；
 * 长文案走「标题 1 行 + 副说明 2 行」两段式，短选项走自动换行的 chip；
 * 条目多时展开体限高 220dp 内部滚动，超过 6 条再给一个「展开全部 / 收起」。
 */
public final class Accordion {

    /** 选中回调：返回新的父项摘要文案（会回填到父行右边）。 */
    public interface OnPick { String onPick(int index); }

    public static final class Item {
        public final String title;
        public final String sub;
        public final String tag;              // 右侧小字（如「当前」），null 不画
        private final boolean chip;
        private final int state;              // 0=无开关, 1=开, 2=关

        public Item(String title, String sub) {
            this(title, sub, sub == null || sub.length() == 0, 0, null);
        }

        private Item(String title, String sub, boolean chip, int state, String tag) {
            this.title = title;
            this.sub = sub;
            this.chip = chip;
            this.state = state;
            this.tag = tag;
        }

        /** 只有标题也要占整行（版本号这种列表项），不要变成 chip。 */
        public static Item row(String title) { return new Item(title, null, false, 0, null); }

        /** 整行 + 右侧绿色小字（如当前版本的「当前」）。 */
        public static Item row(String title, String tag) {
            return new Item(title, null, false, 0, tag);
        }

        /** 标题 + 副说明，右侧再挂个绿色小字（激活方式里的「当前」）。 */
        public static Item tagged(String title, String sub, String tag) {
            return new Item(title, sub, false, 0, tag);
        }

        /** 右侧带一个只做状态提示的开关（点击仍由整行处理）。 */
        public static Item toggle(String title, String sub, boolean on) {
            return new Item(title, sub, false, on ? 1 : 2, null);
        }

        boolean chip() { return chip; }
        int state() { return state; }
    }

    /** 当前展开的那一组（弱引用，页面重建后自然失效）。 */
    private static java.lang.ref.WeakReference<Accordion> current;

    /** 当前处于展开态的是哪一组（按标题记）：页面重建 / 换主题后据此恢复，不然子项会莫名收起。 */
    private static String openKey;
    private final String name;               // 组名（标题），用来跨重建记住展开态
    private static final int MAX_DP = 220;   // 展开体限高（超出靠内层滚动，不再截断条目）

    private final Activity act;
    private final ScrollView page;           // 外层页面滚动：展开后要保证整组可见
    private java.util.List<Item> items;
    private final OnPick onPick;

    private final LinearLayout root;
    private TextView titleView;
    private final TextView summary;
    private final Ico arrow;
    private final LinearLayout body;
    private final LimitScrollView scroller;
    private final LinearLayout kids;
    private Runnable onOpen;
    private boolean autoClose = false;
    private boolean selOnPick = true;
    private boolean rowsAsCards = false;      // 子项自己也做成卡片材质
    private int cols = 1;                    // >1 时子项排成多列（版本号那种短标题列表）
    private int sel;
    private boolean open;
    private android.animation.ValueAnimator anim;

    public Accordion(Activity act, ScrollView page, String title, String summaryText,
                     java.util.List<Item> items, int sel, OnPick onPick) {
        this.name = title;
        this.act = act;
        this.page = page;
        this.items = items;
        this.sel = sel;
        this.onPick = onPick;

        root = Ui.col(act);
        root.setClipChildren(true);

        // ---------------- 父行：标题 / 摘要 / 箭头 ----------------
        LinearLayout head = Ui.row(act);
        head.setPadding(dp(16), dp(12), dp(12), dp(12));
        titleView = Ui.text(act, title, 13.5f, Ui.INK, true);
        head.addView(titleView, new LinearLayout.LayoutParams(-2, -2));

        summary = Ui.text(act, summaryText == null ? "" : summaryText, 11.5f, Ui.SUB, false);
        // 用 INVISIBLE 而不是 GONE：它带着 weight=1，箭头才会一直贴在最右边
        summary.setVisibility(summaryText == null || summaryText.length() == 0
                ? View.INVISIBLE : View.VISIBLE);
        summary.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        summary.setSingleLine(true);
        summary.setEllipsize(TextUtils.TruncateAt.END);
        // 弹性占位放在摘要前面：胶囊只包住文字、并且贴在最右边（和下面几行的胶囊对齐）
        View spacer = new View(act);
        head.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.leftMargin = dp(10);
        summary.setMaxWidth(dp(150));
        head.addView(summary, slp);

        arrow = new Ico(act, Ico.CHEVRON).color(Ui.dark ? 0xFF8E97A8 : 0xFFC3C0D6);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(14), dp(14));
        alp.leftMargin = dp(8);
        head.addView(arrow, alp);
        head.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(); }
        });
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        // ---------------- 展开体：层级线 + 子项 + 展开全部 ----------------
        body = Ui.col(act);
        body.setClipChildren(true);
        body.setVisibility(View.GONE);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0));

        scroller = new LimitScrollView(act);
        scroller.maxHeight = dp(MAX_DP);
        scroller.setNestedScrollingEnabled(false);
        // 内层还能往这个方向滚，就别让外层页面把竖直手势抢走（否则子项区滑不动）
        scroller.setOnTouchListener(new View.OnTouchListener() {
            private float lastY;

            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        lastY = e.getY();
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        lastY = e.getY();
                        // 手指在子项区里就一直由它自己处理：滚到底也不带动父项页面
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                }
                return false;
            }
        });
        scroller.setClipChildren(true);
        scroller.setClipToPadding(true);
        scroller.setPadding(0, dp(8), 0, dp(8));   // 首行上边框 / 末行下沿不贴边裁切

        FrameLayout inner = new FrameLayout(act);
        inner.setClipChildren(true);
        View line = new View(act);
        line.setBackgroundColor(Ui.dark ? 0x1FFFFFFF : 0x1A0F172A);
        FrameLayout.LayoutParams lineLp =
                new FrameLayout.LayoutParams(dp(1.5f), -1, Gravity.START);
        lineLp.leftMargin = dp(16) + dp(14);          // 和子项标题对齐的那条竖线
        lineLp.topMargin = dp(2);
        lineLp.bottomMargin = dp(2);
        inner.addView(line, lineLp);

        kids = Ui.col(act);
        kids.setClipChildren(false);
        kids.setClipToPadding(false);
        kids.setPadding(dp(16) + dp(14) + dp(12), 0, dp(16), 0);
        inner.addView(kids, new FrameLayout.LayoutParams(-1, -2));
        scroller.addView(inner, new ScrollView.LayoutParams(-1, -2));
        body.addView(scroller, new LinearLayout.LayoutParams(-1, -2));

        buildKids();
        if (name != null && name.equals(openKey)) {
            openInstantly();               // 重建后直接摆好展开态，不跑展开动画（否则会「先收起再展开」闪一下）
        }
    }

    /** 切走底部大页时清掉记忆：回到这页时子项默认收起。 */
    public static void forget() {
        openKey = null;
        current = null;
    }

    /** 恢复展开态专用：直接到终态，无高度动画、无错峰淡入。 */
    private void openInstantly() {
        if (open) return;
        open = true;
        openKey = name;
        current = new java.lang.ref.WeakReference<Accordion>(this);
        buildKids();
        if (anim != null) { anim.cancel(); anim = null; }
        arrow.setRotation(90f);
        body.setVisibility(View.VISIBLE);
        final ViewGroup.LayoutParams lp = body.getLayoutParams();
        lp.height = -2;
        body.requestLayout();
        scroller.scrollTo(0, 0);
        for (int i = 0; i < kids.getChildCount(); i++) {
            View v = kids.getChildAt(i);
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
        }
        scroller.post(new Runnable() {
            @Override public void run() { fitMaxHeight(); }
        });
    }

    /** 整块（父行 + 展开体），直接 addView 到设置卡片里。 */
    public View view() { return root; }

    /** 运行期换一批子项（比如版本列表是异步取回来的）。 */
    public void setItems(java.util.List<Item> items) {
        this.items = items;
        buildKids();
        afterContentChanged();
    }

    /** 第一次展开时要做的事（懒加载之类的）。 */
    public void setOnOpen(Runnable r) { onOpen = r; }

    public void setTitle(String s) {
        if (titleView != null && s != null) titleView.setText(s);
    }

    /** 当前选中的下标。 */
    public int selected() { return sel; }

    /** 折叠态一眼能看到的摘要文案；传空就整块隐藏（父项只剩标题 + 箭头）。 */
    public void setSummary(String s) {
        summary.setText(s == null ? "" : s);
        summary.setVisibility(s == null || s.length() == 0 ? View.INVISIBLE : View.VISIBLE);
    }

    /** 给父行加一个左侧图标盒，和页面里其他行（图标 + 标题）对齐。 */
    public Accordion setHeadIcon(int res, int tint) {
        if (root.getChildCount() == 0) return this;
        View headView = root.getChildAt(0);
        if (!(headView instanceof LinearLayout)) return this;
        LinearLayout head = (LinearLayout) headView;
        LinearLayout box = new LinearLayout(act);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.round(Ui.LAV, 11, act, 0, 0));
        box.addView(new Ico(act, res).color(tint),
                new LinearLayout.LayoutParams(dp(19), dp(19)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(36), dp(36));
        blp.rightMargin = dp(12);            // 和 permRow 的图标 → 标题间距一致
        head.addView(box, 0, blp);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(10), dp(12), dp(10));
        return this;
    }

    /** 点选后要不要顺便把这一项标成选中（无障碍没开时不该在子项上留蓝框）。 */
    public Accordion setSelectOnPick(boolean b) { selOnPick = b; return this; }

    /** 子项是否也做成卡片（长文案选项用，短选项保持无底）。 */
    public Accordion setRowsAsCards(boolean b) {
        rowsAsCards = b;
        if (open) buildKids();
        return this;
    }

    /** 运行期改选中项（比如「当前版本」要默认高亮）。 */
    public Accordion setSelected(int i) {
        sel = i;
        if (open) buildKids();
        return this;
    }

    /** 父项摘要换成胶囊（和页面里「就绪 / 去开启」那些一致）。 */
    public Accordion setPillSummary(String text, int fg, int bg) {
        summary.setText(text);
        summary.setTextColor(fg);
        summary.setTextSize(10);
        summary.setBackground(Ui.round(bg, 9, act, 0, 0));
        summary.setPadding(dp(8), dp(3), dp(8), dp(3));
        summary.setVisibility(View.VISIBLE);
        return this;
    }

    /** 子项排成几列。短标题（版本号）用两列，长文案保持一列。 */
    public Accordion setColumns(int n) {
        cols = Math.max(1, n);
        if (open) { buildKids(); afterContentChanged(); }
        return this;
    }

    /** 点选之后要不要自动收起。只看不改的列表（更新日志）应该设 false，靠点别的父项来收。 */
    public void setAutoClose(boolean b) { autoClose = b; }

    public boolean isOpen() { return open; }

    private void toggle() {
        if (open) close(true); else expand();
    }

    /** 展开：先把别的组收起来，再按内容高度从 0 长出来。 */
    public void expand() {
        Accordion other = current == null ? null : current.get();
        if (other != null && other != this) other.close(true);
        openKey = name;
        current = new java.lang.ref.WeakReference<Accordion>(this);
        if (open) return;
        open = true;
        if (onOpen != null) { Runnable r = onOpen; onOpen = null; r.run(); }
        buildKids();
        arrow.animate().rotation(90f).setDuration(190).start();
        body.setVisibility(View.VISIBLE);
        scroller.scrollTo(0, 0);
        final ViewGroup.LayoutParams lp = body.getLayoutParams();
        final int from = body.getHeight();
        final int target = measureTarget();
        animateH(lp, from, target, new Runnable() {
            @Override public void run() {
                lp.height = -2;
                body.requestLayout();
                fitMaxHeight();
                scrollIntoView();
            }
        });
        stagger();
    }

    /** 收起：高度回到 0 后 GONE，别留空档。 */
    public void close(boolean animate) {
        if (!open) return;
        open = false;
        if (name != null && name.equals(openKey)) openKey = null;
        if (current != null && current.get() == this) current = null;
        arrow.animate().rotation(0f).setDuration(190).start();
        final ViewGroup.LayoutParams lp = body.getLayoutParams();
        animateH(lp, body.getHeight(), 0, new Runnable() {
            @Override public void run() {
                lp.height = 0;
                body.setVisibility(View.GONE);
                body.requestLayout();
            }
        });
    }

    private void animateH(final ViewGroup.LayoutParams lp, int from, int to, final Runnable end) {
        if (anim != null) { anim.cancel(); anim = null; }
        anim = android.animation.ValueAnimator.ofInt(from, to);
        anim.setDuration(230);
        anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                lp.height = (Integer) a.getAnimatedValue();
                body.requestLayout();
            }
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                anim = null;
                if (end != null) end.run();
            }
        });
        anim.start();
    }

    /** 子项轻微错峰淡入，别整块一起跳出来。 */
    private void stagger() {
        for (int i = 0; i < kids.getChildCount(); i++) {
            View v = kids.getChildAt(i);
            v.animate().cancel();
            v.setAlpha(0f);
            v.setTranslationY(dp(4));
            v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i, 8) * 26L)
                    .setDuration(190).start();
        }
    }

    private void afterContentChanged() {
        if (!open) { buildKids(); return; }
        scroller.post(new Runnable() {
            @Override public void run() { fitMaxHeight(); }
        });
        final ViewGroup.LayoutParams lp = body.getLayoutParams();
        final int target = measureTarget();
        int from = body.getHeight();
        if (from <= 0) from = target;
        lp.height = target;
        body.requestLayout();
        scroller.post(new Runnable() {
            @Override public void run() {
                if (open) {
                    lp.height = -2;
                    body.requestLayout();
                }
            }
        });
    }

    private int measureTarget() {
        ViewGroup.LayoutParams lp = body.getLayoutParams();
        int old = lp.height;
        lp.height = -2;
        int w = body.getWidth() > 0 ? body.getWidth()
                : act.getResources().getDisplayMetrics().widthPixels;
        body.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = body.getMeasuredHeight();
        lp.height = old;
        return Math.max(h, 0);
    }

    /** 把限高取成「整行高 × N」：否则最后一行会被切掉半截，看起来像被底部遮住。 */
    private void fitMaxHeight() {
        if (kids.getChildCount() == 0) return;
        View first = kids.getChildAt(0);
        int unit = first.getHeight();
        ViewGroup.LayoutParams flp = first.getLayoutParams();
        if (flp instanceof LinearLayout.LayoutParams) {
            unit += ((LinearLayout.LayoutParams) flp).bottomMargin;
        }
        if (unit <= 0) return;
        int pad = scroller.getPaddingTop() + scroller.getPaddingBottom();
        int rows = Math.max(1, (dp(MAX_DP) - pad) / unit);
        int target = rows * unit + pad;
        if (Math.abs(target - scroller.maxHeight) > 1) {
            scroller.maxHeight = target;
            scroller.requestLayout();
            body.requestLayout();
        }
    }

    /** 展开后把整组滚进可视区（父项和子项都要看见）。 */
    private void scrollIntoView() {
        if (page == null) return;
        root.post(new Runnable() {
            @Override public void run() {
                int[] a = new int[2];
                int[] b = new int[2];
                root.getLocationOnScreen(a);
                page.getLocationOnScreen(b);
                int top = a[1] - b[1] + page.getScrollY();
                int bottom = top + root.getHeight();
                int viewTop = page.getScrollY();
                int viewBottom = viewTop + page.getHeight();
                int pad = dp(16);
                int want = viewTop;
                if (bottom > viewBottom) want = bottom - page.getHeight() + pad;
                else if (top < viewTop) want = top - pad;
                if (want != viewTop) page.smoothScrollTo(0, Math.max(0, want));
            }
        });
    }

    /** 重建子项：短选项用自动换行的 chip，长文案用「标题 1 行 + 副说明 2 行」。 */
    private void buildKids() {
        kids.removeAllViews();
        Flow flow = null;
        LinearLayout gridRow = null;
        int n = items.size();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            Item it = items.get(i);
            if (it.chip()) {
                if (flow == null) {
                    flow = new Flow(act);
                    flow.setPadding(0, dp(2), 0, dp(6));
                    kids.addView(flow, new LinearLayout.LayoutParams(-1, -2));
                }
                flow.addView(chip(it, idx));
            } else {
                flow = null;
                if (cols > 1) {
                    if (gridRow == null || gridRow.getChildCount() >= cols) {
                        gridRow = Ui.row(act);
                        gridRow.setBaselineAligned(false);
                        gridRow.setGravity(Gravity.CENTER_VERTICAL);
                        // 行容器不裁子项：胶囊的圆角 + 描边有一半画在边界上，被裁就只有上边框缺一截
                        gridRow.setClipChildren(false);
                        gridRow.setClipToPadding(false);
                        kids.addView(gridRow, new LinearLayout.LayoutParams(-1, -2));
                    }
                    boolean last = i == n - 1;
                    LinearLayout.LayoutParams clp =
                            new LinearLayout.LayoutParams(0, -2, 1);
                    clp.rightMargin = last || gridRow.getChildCount() == cols - 1 ? 0 : dp(4);
                    clp.bottomMargin = dp(6);
                    gridRow.addView(row(it, idx), clp);
                } else {
                    kids.addView(row(it, idx));   // 用它自己的 lp，间距（bottomMargin）才生效
                }
            }
        }
        if (cols > 1 && gridRow != null) {
            while (gridRow.getChildCount() < cols) {
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, -2, 1);
                gridRow.addView(new View(act), slp);   // 占位：末行只剩一个就只占一格宽
            }
        }
    }

    private int selBg() { return Ui.dark ? 0x332E9BFF : 0x1F3898FF; }

    private View chip(final Item it, final int idx) {
        boolean on = idx == sel;
        TextView t = Ui.text(act, it.title, 12, on ? selInk() : Ui.INK, true);
        t.setPadding(dp(13), dp(8), dp(13), dp(8));
        t.setBackground(on
                ? Ui.round(selBg(), 12, act, withAlpha(selInk(), 0x66), 1)
                : Ui.chip(act, 12));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pick(idx); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        lp.bottomMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private View row(final Item it, final int idx) {
        boolean on = idx == sel && it.state() == 0;   // 开关型子项不做选中高亮
        boolean cell = cols > 1;
        boolean cardRow = cell || rowsAsCards;
        LinearLayout r = Ui.row(act);
        r.setPadding(dp(cardRow ? 11 : 12), dp(cardRow ? 8 : 9), dp(cardRow ? 11 : 12), dp(cardRow ? 8 : 9));
        // 卡片式：网格格子 / 激活方式那两个，都用页面卡片的毛玻璃材质
        r.setBackground(on ? Ui.round(selBg(), 12, act, withAlpha(selInk(), 0x66), 1)
                : (cardRow ? Ui.glass(act, 12) : Ui.round(0x00000000, 12, act, 0, 0)));
        LinearLayout col = Ui.col(act);
        TextView t = Ui.text(act, it.title, 12.5f, on ? selInk() : Ui.INK, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);
        if (it.sub != null && it.sub.length() > 0) {
            TextView s = Ui.text(act, it.sub, 10, Ui.FAINT, false);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setLineSpacing(dp(2), 1f);
            s.setPadding(0, dp(2), 0, 0);
            col.addView(s);
        }
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        if (it.tag != null && it.tag.length() > 0) {
            TextView tg = Ui.text(act, it.tag, 9.5f, Ui.GREEN, true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.leftMargin = dp(cell ? 6 : 8);
            r.addView(tg, tlp);
        }
        if (it.state() != 0 && !cell) {
            android.widget.Switch sw = new android.widget.Switch(act);
            Ui.tintSwitch(sw);
            sw.setChecked(it.state() == 1);
            sw.setClickable(false);
            sw.setFocusable(false);
            sw.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.leftMargin = dp(10);
            r.addView(sw, slp);
        }
        if (on && !cell && it.tag == null) {   // 网格格子/带「当前」小字的都不打勾
            r.addView(new Ico(act, Ico.CHECK).color(selInk()),
                    new LinearLayout.LayoutParams(dp(14), dp(14)));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(cardRow ? 6 : 4);   // 卡片之间留 6dp，别贴边
        r.setLayoutParams(lp);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pick(idx); }
        });
        return r;
    }

    private int selInk() { return Ui.dark ? 0xFF9CC8FF : Ui.ACCENT_DEEP; }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** 选中：高亮 + 回填父项摘要 + 自动收起。 */
    private void pick(int idx) {
        if (selOnPick) sel = idx;
        String sum = null;
        if (onPick != null) sum = onPick.onPick(idx);
        if (sum != null) {
            summary.animate().alpha(0f).setDuration(90).withEndAction(new Runnable() {
                @Override public void run() {
                    summary.animate().alpha(1f).setDuration(140).start();
                }
            }).start();
            summary.setText(sum);
        }
        if (selOnPick) buildKids();
        if (autoClose) close(true);
    }

    private int dp(float v) { return Ui.dp(act, v); }

    /** 自动换行的流式容器：短选项 chip 一行放不下就折到下一行。 */
    static final class Flow extends ViewGroup {
        Flow(Context c) { super(c); }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
            int lineW = 0, lineH = 0, total = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                measureChild(v, MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                int cw = v.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
                if (lineW > 0 && lineW + cw > w) {
                    total += lineH;
                    lineW = 0;
                    lineH = 0;
                }
                lineW += cw;
                lineH = Math.max(lineH, v.getMeasuredHeight() + lp.topMargin + lp.bottomMargin);
            }
            total += lineH;
            setMeasuredDimension(MeasureSpec.getSize(wSpec),
                    total + getPaddingTop() + getPaddingBottom());
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l - getPaddingLeft() - getPaddingRight();
            int x = getPaddingLeft(), y = getPaddingTop(), lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                int cw = v.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
                if (x > getPaddingLeft() && x + cw - lp.leftMargin > getPaddingLeft() + w) {
                    x = getPaddingLeft();
                    y += lineH;
                    lineH = 0;
                }
                int cx = x + lp.leftMargin;
                int cy = y + lp.topMargin;
                v.layout(cx, cy, cx + v.getMeasuredWidth(), cy + v.getMeasuredHeight());
                x += cw;
                lineH = Math.max(lineH, v.getMeasuredHeight() + lp.topMargin + lp.bottomMargin);
            }
        }
    }
}
