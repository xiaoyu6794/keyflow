package com.keyflow;

import android.R;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.AbsListView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/* loaded from: classes.dex */
public final class Ui {
    public static int BG = -1184778;
    public static int CARD = -1;
    public static int INK = -15263972;
    public static int SUB = -9539974;
    public static int FAINT = -7697768;
    public static int LINE = -1908752;
    public static final int OVER_ACCENT = -11432961;
    public static int ACCENT = OVER_ACCENT;
    public static int ACCENT_DEEP = -14916408;
    public static int LAV = -987398;
    public static int GREEN = -14829228;
    public static int GREEN_BG = -1574675;
    public static int AMBER = -2520576;
    public static int AMBER_BG = -3108;
    public static int RED = -1750963;
    public static int RED_BG = -135956;
    public static boolean dark = false;
    public static boolean themeDirty = false;

    public static int sbInset(Context context) {
        int identifier = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return identifier > 0 ? context.getResources().getDimensionPixelSize(identifier) : dp(context, 28.0f);
    }

    public static void stickScroll(final ScrollView scrollView, final int i) {
        if (scrollView == null) {
            return;
        }
        scrollView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { // from class: com.keyflow.Ui.1
            private boolean done = false;

            @Override // android.view.ViewTreeObserver.OnPreDrawListener
            public boolean onPreDraw() {
                if (this.done) {
                    return true;
                }
                this.done = true;
                scrollView.scrollTo(0, i < 0 ? 0 : i);
                ViewTreeObserver viewTreeObserver = scrollView.getViewTreeObserver();
                if (viewTreeObserver.isAlive()) {
                    viewTreeObserver.removeOnPreDrawListener(this);
                }
                return true;
            }
        });
    }

    public static void applyTheme(Context context) {
        dark = Cfg.dark(context);
        int accent = Cfg.accent(context);
        if (accent == 0) {
            accent = dark ? -8604929 : -13068033;
        } else if (dark) {
            accent = lighten(accent, 0.25f);
        }
        ACCENT = accent;
        ACCENT_DEEP = dark ? lighten(ACCENT, 0.35f) : blend(ACCENT, -16379361, 0.58f);
        if (dark) {
            BG = -16118510;
            CARD = -15722720;
            INK = -460036;
            SUB = -7035976;
            FAINT = -10193781;
            LINE = 536870911;
            LAV = -15459802;
            GREEN = -13315175;
            GREEN_BG = -15848926;
            AMBER = -278748;
            AMBER_BG = -14016237;
            RED = -38037;
            RED_BG = -13888488;
            return;
        }
        BG = -2299915;
        CARD = -1;
        INK = -16051424;
        SUB = -12102295;
        FAINT = -10193781;
        LINE = 437196586;
        LAV = -1379845;
        GREEN = -15681151;
        GREEN_BG = -2558487;
        AMBER = -680437;
        AMBER_BG = -135209;
        RED = -2024120;
        RED_BG = -137236;
    }

    private Ui() {
    }

    public static int dp(Context context, float f) {
        return Math.round(f * context.getResources().getDisplayMetrics().density);
    }

    public static int sidePad(Context context) {
        return Math.max(dp(context, 20.0f), (context.getResources().getDisplayMetrics().widthPixels - dp(context, wide(context) ? 900.0f : 640.0f)) / 2);
    }

    public static boolean wide(Context context) {
        return context.getResources().getConfiguration().screenWidthDp >= 840;
    }

    public static boolean lowEnd(Context context) {
        try {
            ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
            if (activityManager == null) {
                return false;
            }
            if (activityManager.isLowRamDevice()) {
                return true;
            }
            ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
            activityManager.getMemoryInfo(memoryInfo);
            if (memoryInfo.totalMem > 0) {
                return memoryInfo.totalMem < 4294967296L;
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    public static ScrollView scroll(Context context) {
        ScrollView scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setHorizontalScrollBarEnabled(false);
        scrollView.setScrollBarStyle(0);
        scrollView.setOverScrollMode(2);
        scrollView.setVerticalFadingEdgeEnabled(false);
        scrollView.setHorizontalFadingEdgeEnabled(false);
        scrollView.setFadingEdgeLength(0);
        return scrollView;
    }

    public static GradientDrawable round(int i, float f, Context context, int i2, float f2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(context, f));
        if (i2 != 0) {
            gradientDrawable.setStroke(Math.max(1, dp(context, f2)), i2);
        }
        return gradientDrawable;
    }

    public static GradientDrawable softSurface(Context context, float f) {
        return dark ? round(620756991, f, context, 872415231, 1.0f) : round(-1191182337, f, context, 1550878368, 1.0f);
    }

    public static int softInk() {
        return dark ? -1577480 : -12893357;
    }

    public static GradientDrawable dashed(int i, float f, Context context, int i2, float f2) {
        GradientDrawable round = round(i, f, context, 0, 0.0f);
        if (i2 != 0) {
            round.setStroke(Math.max(1, dp(context, f2)), i2, dp(context, 2.4f), dp(context, 2.0f));
        }
        return round;
    }

    public static RippleDrawable ripple(Context context, Drawable drawable) {
        return new RippleDrawable(ColorStateList.valueOf(575769599), drawable, null);
    }

    public static TextView text(Context context, String str, float f, int i, boolean z) {
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(f);
        textView.setTextColor(i);
        if (z) {
            textView.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return textView;
    }

    public static LinearLayout col(Context context) {
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setClipChildren(false);
        linearLayout.setClipToPadding(false);
        return linearLayout;
    }

    public static LinearLayout row(Context context) {
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setClipChildren(false);
        linearLayout.setClipToPadding(false);
        return linearLayout;
    }

    public static Drawable bg(Context context) {
        return new Field();
    }

    public static Drawable bg(Context context, boolean z) {
        return new Field(z);
    }

    static class Field extends Drawable {
        private boolean bDark;
        private int bh;
        private Bitmap bmp;
        private int bw;
        private final boolean theme;

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int i) {
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter colorFilter) {
        }

        Field() {
            this.bDark = true;
            this.theme = Ui.dark;
        }

        Field(boolean z) {
            this.bDark = true;
            this.theme = z;
        }

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -1;
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int width = bounds.width();
            int height = bounds.height();
            if (width <= 0 || height <= 0) {
                return;
            }
            if (this.bmp == null || this.bw != width || this.bh != height || this.bDark != this.theme) {
                build(width, height);
            }
            if (this.bmp == null) {
                return;
            }
            canvas.drawBitmap(this.bmp, (Rect) null, bounds, (Paint) null);
        }

        private void build(int i, int i2) {
            float[][] fArr;
            int[] iArr;
            boolean z = this.theme;
            int max = Math.max(2, i / 2);
            int max2 = Math.max(2, i2 / 2);
            this.bmp = Bitmap.createBitmap(max, max2, Bitmap.Config.ARGB_8888);
            this.bw = i;
            this.bh = i2;
            this.bDark = z;
            Canvas canvas = new Canvas(this.bmp);
            canvas.drawColor(z ? -16118510 : -2299915);
            Paint paint = new Paint(1);
            paint.setFilterBitmap(true);
            if (z) {
                fArr = new float[][]{new float[]{0.2f, 0.22f, 0.62f}, new float[]{0.82f, 0.76f, 0.64f}};
            } else {
                fArr = new float[][]{new float[]{0.18f, 0.2f, 0.64f}, new float[]{0.84f, 0.22f, 0.6f}, new float[]{0.52f, 0.86f, 0.64f}, new float[]{0.88f, 0.82f, 0.58f}};
            }
            if (z) {
                iArr = new int[]{688825833, 554744193};
            } else {
                iArr = new int[]{1295554815, 1124050540, 1193592982, 696941304};
            }
            for (int i3 = 0; i3 < fArr.length; i3++) {
                float f = max;
                float f2 = max2;
                paint.setShader(new RadialGradient(fArr[i3][0] * f, fArr[i3][1] * f2, fArr[i3][2] * Math.max(max, max2), iArr[i3], 16777215, Shader.TileMode.CLAMP));
                canvas.drawRect(0.0f, 0.0f, f, f2, paint);
            }
            paint.setShader(null);
        }
    }

    public static GradientDrawable glass(Context context, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, dark ? new int[]{402653183, -1642849754, 234881023} : new int[]{-1342177281, 1391524095, -1879048193});
        gradientDrawable.setCornerRadius(dp(context, f));
        gradientDrawable.setStroke(Math.max(1, dp(context, 1.4f)), dark ? 788529151 : -251658241);
        return gradientDrawable;
    }

    public static void caustic(View view, int i, float f) {
        if (view == null) {
            return;
        }
        view.setElevation(dp(view.getContext(), f));
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                view.setOutlineSpotShadowColor(i);
                view.setOutlineAmbientShadowColor(i);
            } catch (Throwable th) {
            }
        }
    }

    public static LinearLayout cardHero(Context context, int i) {
        LinearLayout card = card(context);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setGradientType(1);
        gradientDrawable.setGradientCenter(0.24f, 0.22f);
        gradientDrawable.setGradientRadius(dp(context, 260.0f));
        gradientDrawable.setColors(new int[]{(i & 16777215) | 1023410176, 16777215});
        gradientDrawable.setCornerRadius(dp(context, 26.0f));
        card.setBackground(new LayerDrawable(new Drawable[]{glass(context, 26.0f), gradientDrawable}));
        return card;
    }

    public static Drawable sheet(Context context, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, dark ? new int[]{-15327958, -15986149} : new int[]{-459777, -1642500});
        gradientDrawable.setCornerRadius(dp(context, f));
        GradientDrawable gradientDrawable2 = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, dark ? new int[]{352321535, 16777215} : new int[]{654311423, 16777215});
        gradientDrawable2.setCornerRadius(dp(context, f));
        GradientDrawable gradientDrawable3 = new GradientDrawable();
        gradientDrawable3.setCornerRadius(dp(context, f));
        gradientDrawable3.setStroke(Math.max(1, dp(context, 1.4f)), dark ? 788529151 : -251658241);
        return new LayerDrawable(new Drawable[]{gradientDrawable, gradientDrawable2, gradientDrawable3});
    }

    public static GradientDrawable dockSolid(Context context, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, dark ? new int[]{-13945528, -13616046} : new int[]{-459777, -1774341});
        gradientDrawable.setCornerRadius(dp(context, f));
        gradientDrawable.setStroke(Math.max(1, dp(context, 1.0f)), dark ? 872415231 : -1);
        return gradientDrawable;
    }

    public static GradientDrawable chip(Context context, float f) {
        return round(dark ? -14998479 : LAV, f, context, dark ? 536870911 : 0, dark ? 1.0f : 0.0f);
    }

    public static LinearLayout card(Context context) {
        PressCard pressCard = new PressCard(context);
        pressCard.setClipChildren(false);
        pressCard.setClipToPadding(false);
        pressCard.setBackground(glass(context, 26.0f));
        pressCard.setPadding(dp(context, 16.0f), dp(context, 14.0f), dp(context, 16.0f), dp(context, 14.0f));
        caustic(pressCard, dark ? -16037269 : -6501398, dark ? 6.0f : 8.0f);
        return pressCard;
    }

    public static void pressDown(View view) {
        view.animate().cancel();
        view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(120L).setInterpolator(new DecelerateInterpolator()).start();
    }

    public static void pressUp(View view) {
        view.animate().cancel();
        view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(340L).setInterpolator(new OvershootInterpolator(2.8f)).start();
    }

    public static void noScrollbars(View view) {
        if (view == null) {
            return;
        }
        if (view instanceof ScrollView) {
            ScrollView scrollView = (ScrollView) view;
            scrollView.setVerticalScrollBarEnabled(false);
            scrollView.setHorizontalScrollBarEnabled(false);
            scrollView.setScrollbarFadingEnabled(false);
        } else if (view instanceof HorizontalScrollView) {
            HorizontalScrollView horizontalScrollView = (HorizontalScrollView) view;
            horizontalScrollView.setHorizontalScrollBarEnabled(false);
            horizontalScrollView.setVerticalScrollBarEnabled(false);
            horizontalScrollView.setScrollbarFadingEnabled(false);
        } else if (view instanceof AbsListView) {
            ((AbsListView) view).setVerticalScrollBarEnabled(false);
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            int childCount = viewGroup.getChildCount();
            for (int i = 0; i < childCount; i++) {
                noScrollbars(viewGroup.getChildAt(i));
            }
        }
    }

    public static void pad(View view, int i, int i2, int i3, int i4) {
        view.setPadding(i, i2, i3, i4);
    }

    public static SeekBar slider(Context context) {
        SeekBar seekBar = new SeekBar(context);
        int max = Math.max(0, seekBar.getThumbOffset()) + dp(context, 4.0f);
        seekBar.setPadding(max, dp(context, 4.0f), max, dp(context, 4.0f));
        seekBar.setSplitTrack(false);
        return seekBar;
    }

    public static TextView resetSeek(Context context, final SeekBar seekBar, int i) {
        TextView text = text(context, "↺", 14.0f, SUB, true);
        text.setGravity(17);
        text.setBackground(round(LAV, 15.0f, context, 0, 0.0f));
        final int max = Math.max(0, Math.min(seekBar.getMax(), i));
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.Ui.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                seekBar.setProgress(max);
            }
        });
        return text;
    }

    public static View gap(Context context, int i) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(context, i)));
        return view;
    }

    public static TextView section(Context context, String str) {
        TextView text = text(context, str, 11.5f, FAINT, true);
        text.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = dp(context, 20.0f);
        layoutParams.bottomMargin = dp(context, 8.0f);
        text.setLayoutParams(layoutParams);
        return text;
    }

    public static TextView pill(Context context, String str, int i, int i2) {
        TextView text = text(context, str, 10.0f, i, true);
        text.setBackground(round(i2, 9.0f, context, 0, 0.0f));
        text.setPadding(dp(context, 8.0f), dp(context, 3.0f), dp(context, 8.0f), dp(context, 3.0f));
        return text;
    }

    public static Drawable halo(Context context, Drawable drawable, float f, float f2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setCornerRadius(dp(context, f + f2));
        gradientDrawable.setColor(dark ? 788529151 : -1929379841);
        LayerDrawable layerDrawable = new LayerDrawable(new Drawable[]{gradientDrawable, drawable});
        int dp = dp(context, f2);
        layerDrawable.setLayerInset(1, dp, dp, dp, dp);
        return layerDrawable;
    }

    public static Drawable accentGlassBg(Context context, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setGradientType(1);
        gradientDrawable.setGradientCenter(0.28f, 0.2f);
        gradientDrawable.setGradientRadius(dp(context, 220.0f));
        gradientDrawable.setColors(new int[]{(ACCENT & 16777215) | 1107296256, 16777215});
        gradientDrawable.setCornerRadius(dp(context, f));
        return new LayerDrawable(new Drawable[]{glass(context, f), gradientDrawable});
    }

    public static int onGlass(int i) {
        return dark ? lighten(i, 0.4f) : blend(i, -16445412, 0.42f);
    }

    public static GradientDrawable overAccentGrad(Context context, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{lighten(OVER_ACCENT, 0.3f), OVER_ACCENT});
        gradientDrawable.setCornerRadius(dp(context, f));
        gradientDrawable.setStroke(Math.max(1, dp(context, 1.0f)), 1157627903);
        return gradientDrawable;
    }

    public static GradientDrawable softGrad(Context context, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, dark ? new int[]{402653183, -1642849754, 234881023} : new int[]{-1342177281, 1391524095, -1879048193});
        gradientDrawable.setStroke(Math.max(1, dp(context, 1.4f)), dark ? 788529151 : -251658241);
        gradientDrawable.setCornerRadius(dp(context, f));
        return gradientDrawable;
    }

    public static TextView button(Context context, String str, boolean z, int i) {
        TextView text = text(context, str, 14.5f, z ? -1 : INK, true);
        text.setGravity(17);
        if (z) {
            text.setTextColor(ACCENT_DEEP);
            text.setBackground(ripple(context, accentGlassBg(context, 16.0f)));
            caustic(text, dark ? -16040597 : 1430031359, 7.0f);
        } else {
            text.setBackground(halo(context, ripple(context, softGrad(context, 15.0f)), 15.0f, 1.5f));
        }
        text.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(context, i)));
        text.setClickable(true);
        return text;
    }

    public static Drawable dockBg(Context context, float f) {
        return new LayerDrawable(new Drawable[]{round(dark ? -401335770 : -386467073, f, context, dark ? 788529151 : -251658241, 1.0f), accentGlassBg(context, f)});
    }

    public static void tintSwitch(Switch r7) {
        Context context = r7.getContext();
        int dp = dp(context, 28.0f);
        GradientDrawable gradientDrawable = new GradientDrawable();
        float f = dp / 2.0f;
        gradientDrawable.setCornerRadius(f);
        gradientDrawable.setColor(dark ? -13315175 : -15681151);
        GradientDrawable gradientDrawable2 = new GradientDrawable();
        gradientDrawable2.setCornerRadius(f);
        gradientDrawable2.setColor(dark ? 1207959551 : 1024399146);
        gradientDrawable2.setStroke(Math.max(1, dp(context, 1.0f)), dark ? 536870911 : 604968746);
        StateListDrawable stateListDrawable = new StateListDrawable();
        stateListDrawable.addState(new int[]{R.attr.state_checked}, gradientDrawable);
        stateListDrawable.addState(new int[0], gradientDrawable2);
        stateListDrawable.setBounds(0, 0, dp(context, 52.0f), dp);
        r7.setShowText(false);
        r7.setTrackDrawable(stateListDrawable);
        r7.setThumbDrawable(new Thumb(context, 28, 3));
        r7.setSwitchMinWidth(dp(context, 52.0f));
        r7.setMinimumWidth(dp(context, 52.0f));
        r7.setMinimumHeight(dp);
        r7.setThumbTextPadding(0);
        r7.setSwitchPadding(dp(context, 8.0f));
    }

    static class Thumb extends Drawable {
        private final int inset;
        private final Paint p = new Paint(1);
        private final int size;

        Thumb(Context context, int i, int i2) {
            this.size = Ui.dp(context, i);
            this.inset = Ui.dp(context, i2);
            this.p.setColor(-1);
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float min = (Math.min(bounds.width(), bounds.height()) / 2.0f) - this.inset;
            if (min <= 0.0f) {
                return;
            }
            canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), min, this.p);
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int i) {
            this.p.setAlpha(i);
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter colorFilter) {
            this.p.setColorFilter(colorFilter);
        }

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicWidth() {
            return this.size;
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicHeight() {
            return this.size;
        }
    }

    public static int blend(int i, int i2, float f) {
        float max = Math.max(0.0f, Math.min(1.0f, f));
        float f2 = 1.0f - max;
        return Color.rgb(Math.round((Color.red(i) * max) + (Color.red(i2) * f2)), Math.round((Color.green(i) * max) + (Color.green(i2) * f2)), Math.round((Color.blue(i) * max) + (Color.blue(i2) * f2)));
    }

    public static int lighten(int i, float f) {
        int i2 = (i >>> 24) & 255;
        int i3 = (i >> 16) & 255;
        int i4 = (i >> 8) & 255;
        return ((int) ((i & 255) + ((255 - (i & 255)) * f))) | (i2 << 24) | (((int) (i3 + ((255 - i3) * f))) << 16) | (((int) (i4 + ((255 - i4) * f))) << 8);
    }

    public static TextView keyBadge(Context context, String str, int i, int i2, float f) {
        TextView text = text(context, str, f, onGlass(i), true);
        text.setGravity(17);
        text.setSingleLine(true);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setGradientType(1);
        gradientDrawable.setGradientCenter(0.28f, 0.2f);
        float f2 = i2;
        gradientDrawable.setGradientRadius(dp(context, 3.0f * f2));
        gradientDrawable.setColors(new int[]{(i & 16777215) | 1291845632, 16777215});
        gradientDrawable.setCornerRadius(dp(context, 10.0f));
        text.setBackground(new LayerDrawable(new Drawable[]{glass(context, 0.3f * f2), gradientDrawable}));
        text.setLayoutParams(new LinearLayout.LayoutParams(dp(context, f2), dp(context, f2)));
        return text;
    }

    public static int navBarH(Context context) {
        int identifier = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return identifier > 0 ? context.getResources().getDimensionPixelSize(identifier) : dp(context, 24.0f);
    }

    public static void sysBars(Activity activity) {
        int i;
        try {
            Window window = activity.getWindow();
            window.setStatusBarColor(0);
            window.setNavigationBarColor(0);
            if (dark) {
                i = 1792;
            } else {
                i = 10000;
            }
            window.getDecorView().setSystemUiVisibility(i);
            window.setBackgroundDrawable(bg(activity));
        } catch (Throwable th) {
        }
    }
}
