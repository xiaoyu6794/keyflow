package com.keyflow;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 统一的视觉：淡紫底、白卡片、粗黑标题。 */
public final class Ui {
    public static int BG = 0xFFEDEBF6;
    public static int CARD = 0xFFFFFFFF;
    public static int INK = 0xFF17171C;
    public static int SUB = 0xFF6E6E7A;
    public static int FAINT = 0xFF8A8A98;
    public static int LINE = 0xFFE2DFF0;
    public static int ACCENT = 0xFF518BFF;
    /** 浅色玻璃上的主色文字（比 ACCENT 深一档，保证可读）。 */
    public static int ACCENT_DEEP = 0xFF1C64C8;
    /** 悬浮窗固定主色：面板永远是浅色皮肤，不跟随应用亮/暗主题。 */
    public static final int OVER_ACCENT = 0xFF518BFF;
    public static int LAV = 0xFFF0EEFA;
    public static int GREEN = 0xFF1DB954;
    public static int GREEN_BG = 0xFFE7F8ED;
    public static int AMBER = 0xFFD98A00;
    public static int AMBER_BG = 0xFFFFF3DC;
    public static int RED = 0xFFE5484D;
    public static int RED_BG = 0xFFFDECEC;
    public static boolean dark = false;

    /** 在建界面之前调用，按设置切亮/暗。 */
    /** 两遍可分离盒式模糊（downsample 后的小图上做，成本可以忽略）。 */
    public static void blur(android.graphics.Bitmap bmp, int radius, float sat) {
        if (bmp == null || radius < 1) return;
        int w = bmp.getWidth(), h = bmp.getHeight();
        if (w < 2 || h < 2) return;
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        boxPass(px, tmp, w, h, radius, true);
        boxPass(tmp, px, w, h, radius, false);
        if (sat != 1f) {
            for (int i = 0; i < px.length; i++) {
                int c = px[i];
                int a = (c >>> 24) & 0xFF, r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                int l = (r * 77 + g * 151 + b * 28) >> 8;
                r = clamp(l + (int) ((r - l) * sat));
                g = clamp(l + (int) ((g - l) * sat));
                b = clamp(l + (int) ((b - l) * sat));
                px[i] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    private static void boxPass(int[] in, int[] out, int w, int h, int r, boolean horiz) {
        int len = horiz ? w : h, lines = horiz ? h : w;
        for (int i = 0; i < lines; i++) {
            int sumA = 0, sumR = 0, sumG = 0, sumB = 0, count = 0;
            for (int j = -r; j <= r; j++) {
                int c = at(in, i, j, w, h, len, horiz);
                sumA += (c >>> 24) & 0xFF; sumR += (c >> 16) & 0xFF; sumG += (c >> 8) & 0xFF; sumB += c & 0xFF;
                count++;
            }
            for (int j = 0; j < len; j++) {
                int a = sumA / count, rr = sumR / count, gg = sumG / count, bb = sumB / count;
                int c = (a << 24) | (rr << 16) | (gg << 8) | bb;
                if (horiz) out[i * w + j] = c; else out[j * w + i] = c;
                int addc = at(in, i, j + r + 1, w, h, len, horiz);
                int subc = at(in, i, j - r, w, h, len, horiz);
                sumA += ((addc >>> 24) & 0xFF) - ((subc >>> 24) & 0xFF);
                sumR += ((addc >> 16) & 0xFF) - ((subc >> 16) & 0xFF);
                sumG += ((addc >> 8) & 0xFF) - ((subc >> 8) & 0xFF);
                sumB += (addc & 0xFF) - (subc & 0xFF);
            }
        }
    }

    private static int at(int[] in, int line, int pos, int w, int h, int len, boolean horiz) {
        int p = pos < 0 ? 0 : (pos >= len ? len - 1 : pos);
        return horiz ? in[line * w + p] : in[p * w + line];
    }

    /** 状态栏高度：状态栏透明后，页面要自己让出这一段（不要靠 fitsSystemWindows，它晚一帧才生效）。 */
    public static int sbInset(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 28);
    }

    /**
     * 换树/重建后把滚动位置摆回原处。
     * 用 onPreDraw 在「第一帧画之前」摆好，不要 post：post 是下一帧才摆，
     * 用户看到的就是「先跳到顶、再弹回去」的位移。
     */
    public static void stickScroll(final ScrollView sv, final int y) {
        if (sv == null) return;
        sv.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private boolean done = false;
            @Override public boolean onPreDraw() {
                if (done) return true;
                done = true;
                sv.scrollTo(0, y < 0 ? 0 : y);
                ViewTreeObserver vt = sv.getViewTreeObserver();
                if (vt.isAlive()) vt.removeOnPreDrawListener(this);
                return true;
            }
        });
    }

    /** 别的页面（如设置-背景粒子）换过主题、主界面视图树还是旧的：回主页时靠它触发整页重建。 */
    public static boolean themeDirty = false;

    public static void applyTheme(Context c) {
        dark = Cfg.dark(c);
        int accent = Cfg.accent(c);
        // 暗色下把自定义色提亮一点，和默认蓝变浅蓝同一个思路
        ACCENT = accent == 0
                ? (dark ? 0xFF7CB2FF : 0xFF3898FF)
                : (dark ? lighten(accent, 0.25f) : accent);
        ACCENT_DEEP = dark ? lighten(ACCENT, 0.35f) : blend(ACCENT, 0xFF06121F, 0.58f);
        if (dark) {                             // 暗夜 Obsidian Mica
            BG = 0xFF0A0D12;
            CARD = 0xFF101720;
            INK = 0xFFF8FAFC;
            SUB = 0xFF94A3B8;
            FAINT = 0xFF64748B;
            LINE = 0x1FFFFFFF;
            LAV = 0xFF141A26;
            GREEN = 0xFF34D399;
            GREEN_BG = 0xFF0E2A22;
            AMBER = 0xFFFBBF24;
            AMBER_BG = 0xFF2A2113;
            RED = 0xFFFF6B6B;
            RED_BG = 0xFF2C1418;
        } else {                                // 日光空间液态光学
            BG = 0xFFDCE7F5;
            CARD = 0xFFFFFFFF;
            INK = 0xFF0B1320;
            SUB = 0xFF475569;
            FAINT = 0xFF64748B;
            LINE = 0x1A0F172A;
            LAV = 0xFFEAF1FB;
            GREEN = 0xFF10B981;
            GREEN_BG = 0xFFD8F5E9;
            AMBER = 0xFFF59E0B;
            AMBER_BG = 0xFFFDEFD7;
            RED = 0xFFE11D48;
            RED_BG = 0xFFFDE7EC;
        }
    }

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** 平板/横屏时把内容收在中间，别拉成一条超宽的行。 */
    public static int sidePad(Context c) {
        int sw = c.getResources().getDisplayMetrics().widthPixels;
        int max = dp(c, wide(c) ? 900 : 640);
        return Math.max(dp(c, 20), (sw - max) / 2);
    }

    /** 宽屏（平板横屏）走两栏。 */
    public static boolean wide(Context c) {
        return c.getResources().getConfiguration().screenWidthDp >= 840;
    }

    /** 全应用统一的页面滚动容器：一律不显示滚动条。 */
    public static ScrollView scroll(Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        // 关掉过度滚动：到顶再往上拉不再有拉伸/光晕，也就不会把下面的底栏一起带动
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        // 也不画边缘渐隐（滚到界外时那一圈半透明渐层会被误看成"底部遮条"）
        sv.setVerticalFadingEdgeEnabled(false);
        sv.setHorizontalFadingEdgeEnabled(false);
        sv.setFadingEdgeLength(0);
        return sv;
    }

    public static GradientDrawable round(int color, float radiusDp, Context c, int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return g;
    }

    /** 软表面：和玻璃卡片同族的半透明白/黑 + 1dp 细边，主题自适应。
     *  取代 0xFFF1EFF9 / 0xFFE7E7EE 这类写死的浅色块（暗色下会变成一块白贴纸）。 */
    public static GradientDrawable softSurface(Context c, float radiusDp) {
        return dark ? round(0x24FFFFFF, radiusDp, c, 0x33FFFFFF, 1f)
                    : round(0xB8FFFFFF, radiusDp, c, 0x5C7086A0, 1f);
    }

    /** 软表面上的正文色：比 INK 柔一档。 */
    public static int softInk() { return dark ? 0xFFE7EDF8 : 0xFF3B4353; }

    /** 虚线描边胶囊：次要信息用，视觉上比实心 pill 弱一档。 */
    public static GradientDrawable dashed(int color, float radiusDp, Context c, int strokeColor, float strokeDp) {
        GradientDrawable g = round(color, radiusDp, c, 0, 0);
        if (strokeColor != 0) {
            g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor, dp(c, 2.4f), dp(c, 2f));
        }
        return g;
    }

    public static RippleDrawable ripple(Context c, Drawable bg) {
        return new RippleDrawable(ColorStateList.valueOf(0x22518BFF), bg, null);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static LinearLayout col(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        // 卡片按下 / 回弹时会临时超出自己的格子；clipToPadding 默认会把子视图裁到
        // 内边距以内，而页面正好用内边距当左右留白 —— 卡片一放大两侧就被切掉。
        v.setClipChildren(false);
        v.setClipToPadding(false);
        return v;
    }

    public static LinearLayout row(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setClipChildren(false);
        v.setClipToPadding(false);
        return v;
    }

    /** 液态玻璃：上浅下深的半透明白 + 细高光边。 */
    /**
     * 页面背景：四极柔光场。
     * 玻璃之所以像玻璃，是因为它背后有「可折的光」——先铺 3~4 团低饱和柔光，
     * 半透明卡片压上去才有厚度；铺成一块死色，玻璃就只剩发白发闷的磨砂膜。
     * 柔光场是静态的，按屏幕尺寸渲一次位图缓存（半分辨率，放大插值），所有页面共用。
     */
    public static Drawable bg(Context c) {
        return new Field();
    }

    /** 明示主题的柔光场：给「必须保持某一版配色」的底用。 */
    public static Drawable bg(Context c, boolean darkTheme) {
        return new Field(darkTheme);
    }

    static class Field extends Drawable {
        // 位图按「这个背景自己的尺寸」缓存：不同页面/弹窗尺寸不同，
        // 用全局单槽会在同一帧里反复重建，等于每帧重新渲染一遍柔光。
        private android.graphics.Bitmap bmp;
        private int bw, bh;
        private boolean bDark = true;
        /**
         * 建这个背景时是亮还是暗：主题只在这里「烘焙」一次。
         * 以前 draw 时读 Ui.dark，换了主题后旧页面里的背景会立刻按新配色重画，
         * 圆形揭示还没扩到的地方就先变色。烘焙之后旧页面永远是它出生时的样子。
         */
        private final boolean theme;

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        Field() { this.theme = dark; }
        Field(boolean theme) { this.theme = theme; }

        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }

        @Override public void draw(android.graphics.Canvas cv) {
            Rect r = getBounds();
            int w = r.width(), h = r.height();
            if (w <= 0 || h <= 0) return;
            if (bmp == null || bw != w || bh != h || bDark != theme) build(w, h);
            if (bmp == null) return;
            cv.drawBitmap(bmp, null, r, null);
        }

        private void build(int w, int h) {
            final boolean dark = theme;
            int sw = Math.max(2, w / 2), sh = Math.max(2, h / 2);   // 半分辨率足够，柔光是连续的
            bmp = android.graphics.Bitmap.createBitmap(sw, sh,
                    android.graphics.Bitmap.Config.ARGB_8888);
            bw = w; bh = h; bDark = dark;
            android.graphics.Canvas cv = new android.graphics.Canvas(bmp);
            cv.drawColor(dark ? 0xFF0A0D12 : 0xFFDCE7F5);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setFilterBitmap(true);
            // 8 位色号按参考规范：日光 蓝 / 琥珀 / 翡翠 / 紫；暗夜 青 / 翡翠
            float[][] blobs = dark
                    ? new float[][]{{0.20f, 0.22f, 0.62f}, {0.82f, 0.76f, 0.64f}}
                    : new float[][]{{0.18f, 0.20f, 0.64f}, {0.84f, 0.22f, 0.60f},
                                    {0.52f, 0.86f, 0.64f}, {0.88f, 0.82f, 0.58f}};
            int[] tint = dark
                    ? new int[]{0x290EA5E9, 0x2110B981}
                    : new int[]{0x4D3898FF, 0x42FFA66C, 0x4724C896, 0x298A7AF8};
            for (int i = 0; i < blobs.length; i++) {
                float cx = blobs[i][0] * sw, cy = blobs[i][1] * sh;
                float rr = blobs[i][2] * Math.max(sw, sh);
                p.setShader(new android.graphics.RadialGradient(cx, cy, rr, tint[i], 0x00FFFFFF,
                        android.graphics.Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, sw, sh, p);
            }
            p.setShader(null);
        }
    }

    public static GradientDrawable glass(Context c, float radiusDp) {
        // 正面清透：中心不铺厚白底，上左偏亮、对角略暗，像一块有厚度的玻璃
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0x17FFFFFF, 0x9E141A26, 0x0DFFFFFF}
                     : new int[]{0xAFFFFFFF, 0x52F0F8FF, 0x8FFFFFFF});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1.4f)), dark ? 0x2EFFFFFF : 0xF0FFFFFF);
        return g;
    }

    /** 焦散彩影：卡片底影不用死灰，透一抹同色光（API 28+ 才支持给阴影上色）。 */
    public static void caustic(View v, int color, float elevationDp) {
        if (v == null) return;
        Context c = v.getContext();
        v.setElevation(dp(c, elevationDp));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                v.setOutlineSpotShadowColor(color);
                v.setOutlineAmbientShadowColor(color);
            } catch (Throwable ignored) {}
        }
    }

    /** 二八法则里那 20%：玻璃内部透彩光的主角卡（只给 1~2 块核心数据卡用）。 */
    public static LinearLayout cardHero(Context c, int tintColor) {
        LinearLayout v = card(c);
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.24f, 0.22f);
        glow.setGradientRadius(dp(c, 260));
        glow.setColors(new int[]{(tintColor & 0x00FFFFFF) | 0x3D000000, 0x00FFFFFF});
        glow.setCornerRadius(dp(c, 26));
        v.setBackground(new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{glass(c, 26), glow}));
        return v;
    }

    /** 液态玻璃：半透明白 + 顶部高光 + 细边 + 底部内阴影。 */
    public static android.graphics.drawable.Drawable glassThumb(Context c, float radiusDp) {
        int r = dp(c, radiusDp);
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0x40FFFFFF, 0x1AFFFFFF} : new int[]{0x33CFE9FF, 0x1AD8F2FF});
        base.setCornerRadius(r);
        base.setStroke(Math.max(1, dp(c, 1)), dark ? 0x4DFFFFFF : 0x66DDEEFF);
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{dark ? 0x59FFFFFF : 0x1FFFFFFF, 0x00FFFFFF, dark ? 0x24000000 : 0x1A000000});
        sheen.setCornerRadius(r);
        android.graphics.drawable.LayerDrawable ld =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, sheen});
        return ld;
    }

    /**
     * 弹窗 / 底部面板的卡片材质：和页面卡片同一套玻璃（同渐变方向、同高光描边），
     * 只是底色托得更实一点 —— 弹窗会浮在游戏、变暗的页面上，太透就读不清。
     */
    public static android.graphics.drawable.Drawable sheet(Context c, float radiusDp) {
        // 弹窗/面板底色：取页面卡片那一套颜色（亮色冷白偏蓝、暗色深蓝黑），但填充必须不透明。
        // 之前铺的是 0xF7FFFFFF + glass()，等于整块纯白；直接换成 glass() 又会透出后面的页面，
        // 白底黑字一旦透光就糊成一片（保活弹窗那次就是）。所以这里只借卡片的色，不借它的透明度。
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0xFF161D2A, 0xFF0C121B}
                     : new int[]{0xFFF8FBFF, 0xFFE6EFFC});
        base.setCornerRadius(dp(c, radiusDp));
        // 卡片那层上亮下暗的微光：压在实底上，只负责质感，不会把底透回去
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0x14FFFFFF, 0x00FFFFFF}
                     : new int[]{0x26FFFFFF, 0x00FFFFFF});
        sheen.setCornerRadius(dp(c, radiusDp));
        GradientDrawable edge = new GradientDrawable();
        edge.setCornerRadius(dp(c, radiusDp));
        edge.setStroke(Math.max(1, dp(c, 1.4f)), dark ? 0x2EFFFFFF : 0xF0FFFFFF);
        return new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{base, sheen, edge});
    }

    /**
     * 底栏实色按钮：不透明填充（暗色 #2B3548 → #303C52，亮色同族的浅实色），
     * 用来压在滚动内容上 —— 半透明玻璃会让下面的卡片透出来。
     */
    public static GradientDrawable dockSolid(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0xFF2B3548, 0xFF303C52}
                     : new int[]{0xFFF8FBFF, 0xFFE4ECFB});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), dark ? 0x33FFFFFF : 0xFFFFFFFF);
        return g;
    }

    /** 弹窗里的小选项块 / 列表项：亮色用 LAV，暗色用比面板亮一档的实底 + 细描边，别和面板糊成一块。 */
    public static GradientDrawable chip(Context c, float radiusDp) {
        return round(dark ? 0xFF1B2431 : LAV, radiusDp, c,
                dark ? 0x1FFFFFFF : 0, dark ? 1 : 0);
    }

    public static LinearLayout card(Context c) {
        LinearLayout v = new PressCard(c);
        v.setClipChildren(false);
        v.setClipToPadding(false);
        v.setBackground(glass(c, 26));
        v.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        caustic(v, dark ? 0xFF0B4A6B : 0xFF9CCBEA, dark ? 6 : 8);
        return v;
    }

    /** 卡片按下：缩到 0.96，和底部导航同一套手感。 */
    public static void pressDown(View v) {
        v.animate().cancel();
        v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(120)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    /** 卡片松开：回弹到原大小，带一点过冲弹性。 */
    public static void pressUp(View v) {
        v.animate().cancel();
        v.animate().scaleX(1f).scaleY(1f).setDuration(340)
                .setInterpolator(new android.view.animation.OvershootInterpolator(2.8f)).start();
    }

    /** 递归关掉一棵视图树里所有滚动条：页面、弹窗、悬浮面板都走这里，别再各写一遍。 */
    public static void noScrollbars(View v) {
        if (v == null) return;
        if (v instanceof ScrollView) {
            ScrollView sv = (ScrollView) v;
            sv.setVerticalScrollBarEnabled(false);
            sv.setHorizontalScrollBarEnabled(false);
            sv.setScrollbarFadingEnabled(false);
        } else if (v instanceof android.widget.HorizontalScrollView) {
            android.widget.HorizontalScrollView hs = (android.widget.HorizontalScrollView) v;
            hs.setHorizontalScrollBarEnabled(false);
            hs.setVerticalScrollBarEnabled(false);
            hs.setScrollbarFadingEnabled(false);
        } else if (v instanceof android.widget.AbsListView) {
            ((android.widget.AbsListView) v).setVerticalScrollBarEnabled(false);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0, n = g.getChildCount(); i < n; i++) noScrollbars(g.getChildAt(i));
        }
    }

    public static void pad(View v, int l, int t, int r, int b) {
        v.setPadding(l, t, r, b);
    }

    /**
     * 统一滑杆。
     * SeekBar 自带 thumbOffset（多数机型是 8dp），它会把滑块整体往左顶，
     * 内边距为 0 时滑到 0 的滑块就有一半跑到视图外面，被卡片边框吃掉。
     * 这里按实际 thumbOffset 左右补回来，再留 4dp 余量，两端都不会被裁。
     */
    public static SeekBar slider(Context c) {
        SeekBar sb = new SeekBar(c);
        int inset = Math.max(0, sb.getThumbOffset()) + dp(c, 4);
        sb.setPadding(inset, dp(c, 4), inset, dp(c, 4));
        sb.setSplitTrack(false);
        return sb;
    }

    /** 滑杆右侧的圆形「恢复默认」按钮：点一下把滑杆拨回默认进度。 */
    public static TextView resetSeek(Context c, final SeekBar sb, final int progress) {
        TextView t = text(c, "↺", 14, SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(LAV, 15, c, 0, 0));
        final int p = Math.max(0, Math.min(sb.getMax(), progress));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sb.setProgress(p); }
        });
        return t;
    }

    public static View gap(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    public static TextView section(Context c, String s) {
        TextView t = text(c, s, 11.5f, FAINT, true);
        t.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = dp(c, 20);
        p.bottomMargin = dp(c, 8);
        t.setLayoutParams(p);
        return t;
    }

    public static TextView pill(Context c, String s, int fg, int bg) {
        TextView t = text(c, s, 10, fg, true);
        t.setBackground(round(bg, 9, c, 0, 0));
        t.setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        return t;
    }

    /**
     * 高光：在控件背后垫一层更宽、半透明的白，看起来像浮在玻璃上（不用阴影，避免浅色底发灰）。
     * inner 是原本的背景（含水波纹），四周各缩 haloDp，留出来的那一圈就是高光。
     */
    public static android.graphics.drawable.Drawable halo(Context c, android.graphics.drawable.Drawable inner,
                                                          float radiusDp, float haloDp) {
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(dp(c, radiusDp + haloDp));
        ring.setColor(dark ? 0x2EFFFFFF : 0x8CFFFFFF);
        android.graphics.drawable.LayerDrawable ld =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{ring, inner});
        int in = dp(c, haloDp);
        ld.setLayerInset(1, in, in, in, in);
        return ld;
    }

    /** 主按钮：主题色渐变（和键位徽标同一种材质）；次按钮：淡紫渐变。 */
    public static GradientDrawable accentGrad(Context c, float radiusDp) {
        int top, mid, bottom;
        if (dark) {
            // 暗色：主色按比例压到深底上，别刺眼（也过 WCAG）
            top = blend(ACCENT, BG, 0.52f);
            mid = blend(ACCENT, BG, 0.64f);
            bottom = blend(ACCENT, BG, 0.78f);
        } else {
            // 日光：左上偏亮 → 主色 → 右下压深一档，和主角卡同一套「有方向的渐变」
            top = lighten(ACCENT, 0.34f);
            mid = ACCENT;
            bottom = blend(ACCENT, 0xFF0A2540, 0.18f);
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{top, mid, bottom});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1.2f)), dark ? 0x33FFFFFF : 0x59FFFFFF);
        return g;
    }

    /**
     * 主色玻璃块：和卡片同一块玻璃，只是内部透一层主色柔光。
     * 所有「主题色按钮/徽标」都用它，和卡片一个材质，不再有实色块。
     */
    public static Drawable accentGlassBg(Context c, float radiusDp) {
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.28f, 0.20f);
        glow.setGradientRadius(dp(c, 220));
        glow.setColors(new int[]{(ACCENT & 0x00FFFFFF) | 0x42000000, 0x00FFFFFF});
        glow.setCornerRadius(dp(c, radiusDp));
        return new android.graphics.drawable.LayerDrawable(
                new Drawable[]{glass(c, radiusDp), glow});
    }

    /** 把任意强调色压深一档，做玻璃块上的文字色（白字压在浅玻璃上根本看不清）。 */
    public static int onGlass(int color) {
        return dark ? lighten(color, 0.40f) : blend(color, 0xFF05101C, 0.42f);
    }

    /**
     * 主色按钮底：主色渐变 + 内部左上柔光（就是「全部就绪」那张卡透光的做法，
     * 换成主色而已）。实色块看着廉价，问题就在于没有方向、没有内部光。
     */
    public static Drawable primaryBg(Context c, float radiusDp) {
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.26f, 0.20f);
        glow.setGradientRadius(dp(c, 300));
        glow.setColors(new int[]{
                (ACCENT & 0x00FFFFFF) | (dark ? 0x47000000 : 0x59000000), 0x00FFFFFF});
        glow.setCornerRadius(dp(c, radiusDp));
        return new android.graphics.drawable.LayerDrawable(new Drawable[]{glass(c, radiusDp), glow});
    }

    /** 悬浮窗专用：固定浅色主色渐变，不受暗色主题影响。 */
    public static GradientDrawable overAccentGrad(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{lighten(OVER_ACCENT, 0.30f), OVER_ACCENT});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), 0x44FFFFFF);
        return g;
    }

    public static GradientDrawable softGrad(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0x17FFFFFF, 0x9E141A26, 0x0DFFFFFF}
                     : new int[]{0xAFFFFFFF, 0x52F0F8FF, 0x8FFFFFFF});
        g.setStroke(Math.max(1, dp(c, 1.4f)), dark ? 0x2EFFFFFF : 0xF0FFFFFF);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static TextView button(Context c, String s, boolean primary, int heightDp) {
        TextView t = text(c, s, 14.5f, primary ? Color.WHITE : INK, true);
        t.setGravity(Gravity.CENTER);
        if (primary) {
            t.setTextColor(ACCENT_DEEP);
            t.setBackground(ripple(c, accentGlassBg(c, 16)));
            caustic(t, dark ? 0xFF0B3D6B : 0x553C8BFF, 7);
        } else {
            t.setBackground(halo(c, ripple(c, softGrad(c, 15)), 15, 1.5f));
        }
        t.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(c, heightDp)));
        t.setClickable(true);
        return t;
    }

    /**
     * 常驻底栏主按钮的底：与主色玻璃同款，但垫一层近乎不透明的雾面底。
     * 底栏是浮在滚动内容上的，纯半透明玻璃会让下面的列表文字透上来，
     * 看起来就像按钮底下又压了一层背景。
     */
    public static android.graphics.drawable.Drawable dockBg(Context c, float radiusDp) {
        android.graphics.drawable.Drawable plate = round(dark ? 0xE8141A26 : 0xE8F6FAFF,
                radiusDp, c, dark ? 0x2EFFFFFF : 0xF0FFFFFF, 1);
        return new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{plate, accentGlassBg(c, radiusDp)});
    }

    /** 开关：关灰色、开微信绿。 */
    public static void tintSwitch(Switch s) {
        Context c = s.getContext();
        int trackH = dp(c, 28);

        GradientDrawable on = new GradientDrawable();
        on.setCornerRadius(trackH / 2f);
        on.setColor(dark ? 0xFF34D399 : 0xFF10B981);
        GradientDrawable off = new GradientDrawable();
        off.setCornerRadius(trackH / 2f);
        off.setColor(dark ? 0x47FFFFFF : 0x3D0F172A);
        off.setStroke(Math.max(1, dp(c, 1)), dark ? 0x1FFFFFFF : 0x240F172A);

        android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, on);
        track.addState(new int[]{}, off);
        track.setBounds(0, 0, dp(c, 52), trackH);

        s.setShowText(false);
        s.setTrackDrawable(track);
        s.setThumbDrawable(new Thumb(c, 28, 3));
        s.setSwitchMinWidth(dp(c, 52));
        s.setMinimumWidth(dp(c, 52));
        s.setMinimumHeight(trackH);
        s.setThumbTextPadding(0);
        s.setSwitchPadding(dp(c, 8));
    }

    /** 开关滑块：整块底上画一个内缩的白色圆，保证四周能看到绿边。 */
    static class Thumb extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int size;
        private final int inset;

        Thumb(Context c, int sizeDp, int insetDp) {
            size = dp(c, sizeDp);
            inset = dp(c, insetDp);
            p.setColor(0xFFFFFFFF);
        }

        @Override public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float r = Math.min(b.width(), b.height()) / 2f - inset;
            if (r <= 0) return;
            canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), r, p);
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
    }

    /** 把颜色往白色提亮，用来做顶面高光。 */
    /** 把 fg 按 alpha 比例混到 bg 上，用来生成暗色主题的低饱和填充。 */
    public static int blend(int fg, int bg, float alpha) {
        float a = Math.max(0f, Math.min(1f, alpha));
        int r = Math.round(Color.red(fg) * a + Color.red(bg) * (1f - a));
        int g = Math.round(Color.green(fg) * a + Color.green(bg) * (1f - a));
        int b = Math.round(Color.blue(fg) * a + Color.blue(bg) * (1f - a));
        return Color.rgb(r, g, b);
    }

    public static int lighten(int color, float f) {
        int a = (color >>> 24) & 0xFF;
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        r = (int) (r + (255 - r) * f);
        g = (int) (g + (255 - g) * f);
        b = (int) (b + (255 - b) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static TextView keyBadge(Context c, String s, int color, int sizeDp, float sp) {
        TextView t = text(c, s, sp, onGlass(color), true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        // 和卡片一块玻璃，内部透这个键位自己的色（不同模式不同色，色相保留）
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.28f, 0.20f);
        glow.setGradientRadius(dp(c, sizeDp * 3f));
        glow.setColors(new int[]{(color & 0x00FFFFFF) | 0x4D000000, 0x00FFFFFF});
        glow.setCornerRadius(dp(c, sizeDp * 0.3f));
        t.setBackground(new android.graphics.drawable.LayerDrawable(
                new Drawable[]{glass(c, sizeDp * 0.3f), glow}));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    /** 状态栏高度（px）。 */
    public static int statusBarH(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 28);
    }

    /** 底部导航条 / 手势条高度（px）。 */
    public static int navBarH(Context c) {
        int id = c.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }

    /**
     * 全应用统一：状态栏和底部导航条都透明，页面自己的背景直接铺上去。
     * 页面根布局用 fitsSystemWindows 让出这一段，或者自己加 padding。
     */
    public static void sysBars(android.app.Activity a) {
        try {
            android.view.Window w = a.getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!dark) {
                f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            w.getDecorView().setSystemUiVisibility(f);
            w.setBackgroundDrawable(bg(a));
        } catch (Throwable ignored) {}
    }
}
