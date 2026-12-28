package com.keyflow;

import android.R;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.ColorWheel;
import com.keyflow.ThemeToggleView;

/* loaded from: classes.dex */
public class ParticleActivity extends ZoomActivity {
    private static final long THEME_MS = 450;
    private boolean building;
    private LinearLayout content;
    private boolean editDark;
    private TextView hexView;
    private FrameLayout host;
    private ParticleView pageLayer;
    private ScrollView pageScroll;
    private View pendingFresh;
    private Animator themeAnim;
    private boolean themeBusy;
    private ColorWheel wheelRef;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        this.editDark = Ui.dark;
        setContentView(buildShell());
        renderContent();
        syncLayer();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public View buildShell() {
        this.host = new FrameLayout(this);
        this.host.setBackground(Ui.bg(this));
        this.host.setFitsSystemWindows(false);
        FrameLayout frameLayout = new FrameLayout(this);
        final LinearLayout col = Ui.col(this);
        col.setBackground(Ui.glass(this, 26.0f));
        col.setPadding(Ui.dp(this, 6.0f), Ui.dp(this, 12.0f), Ui.dp(this, 14.0f), Ui.dp(this, 12.0f));
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        row.setPadding(0, 0, 0, 0);
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.ParticleActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ParticleActivity.this.finish();
            }
        });
        row.addView(ico);
        TextView text = Ui.text(this, "背景粒子", 34.0f, Ui.INK, true);
        text.setTypeface(Typeface.create("sans-serif-black", 1));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        ThemeToggleView themeToggleView = new ThemeToggleView(this);
        themeToggleView.setOnToggleListener(new ThemeToggleView.OnToggleListener() { // from class: com.keyflow.ParticleActivity.2
            @Override // com.keyflow.ThemeToggleView.OnToggleListener
            public void onToggleConfirmed(ThemeToggleView themeToggleView2, float f, float f2, long j, float f3) {
                ParticleActivity.this.toggleTheme(themeToggleView2);
            }
        });
        row.addView(themeToggleView, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        col.addView(row);
        this.pageScroll = Ui.scroll(this);
        this.pageScroll.setClipChildren(true);
        this.pageScroll.setClipToPadding(true);
        this.content = Ui.col(this);
        this.content.setPadding(Ui.sidePad(this), Ui.sbInset(this) + Ui.dp(this, 70.0f), Ui.sidePad(this), Ui.dp(this, 26.0f));
        this.pageScroll.addView(this.content, new FrameLayout.LayoutParams(-1, -2));
        frameLayout.addView(this.pageScroll, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, -2, 48);
        layoutParams.leftMargin = Ui.sidePad(this);
        layoutParams.rightMargin = Ui.sidePad(this);
        layoutParams.topMargin = Ui.sbInset(this) + Ui.dp(this, 6.0f);
        frameLayout.addView(col, layoutParams);
        frameLayout.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { // from class: com.keyflow.ParticleActivity.3
            @Override // android.view.ViewTreeObserver.OnPreDrawListener
            public boolean onPreDraw() {
                int bottom;
                if (col.getHeight() > 0 && ParticleActivity.this.content.getPaddingTop() != (bottom = col.getBottom() + Ui.dp(ParticleActivity.this, 10.0f))) {
                    ParticleActivity.this.content.setPadding(Ui.sidePad(ParticleActivity.this), bottom, Ui.sidePad(ParticleActivity.this), Ui.dp(ParticleActivity.this, 26.0f));
                }
                return true;
            }
        });
        this.host.addView(frameLayout, new FrameLayout.LayoutParams(-1, -1));
        return this.host;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Interpolator easing() {
        final PathInterpolator pathInterpolator = new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f);
        return new Interpolator() { // from class: com.keyflow.ParticleActivity.4
            @Override // android.animation.TimeInterpolator
            public float getInterpolation(float f) {
                float interpolation = pathInterpolator.getInterpolation(f);
                if (f > 0.72f) {
                    interpolation += ((f - 0.72f) / 0.28f) * 0.03f;
                }
                return Math.min(1.03f, interpolation);
            }
        };
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggleTheme(View view) {
        float f;
        float f2;
        if (this.themeBusy) {
            return;
        }
        ViewGroup viewGroup = (ViewGroup) findViewById(R.id.content);
        if (viewGroup == null) {
            Cfg.setBool(this, "dark_mode", !Ui.dark);
            recreate();
            return;
        }
        this.themeBusy = true;
        float width = viewGroup.getWidth() / 2.0f;
        float height = viewGroup.getHeight() / 2.0f;
        if (view != null && view.getWidth() > 0) {
            int[] locV = new int[2];
            int[] locG = new int[2];
            view.getLocationInWindow(locV);
            viewGroup.getLocationInWindow(locG);
            float width2 = (locV[0] - locG[0]) + (view.getWidth() / 2.0f);
            f = (locV[1] - locG[1]) + (view.getHeight() / 2.0f);
            f2 = width2;
        } else {
            f = height;
            f2 = width;
        }
        int scrollY = this.pageScroll != null ? this.pageScroll.getScrollY() : 0;
        Cfg.setBool(this, "dark_mode", !Ui.dark);
        Ui.applyTheme(this);
        Ui.themeDirty = true;
        MainActivity.themeChangedElsewhere();
        this.editDark = Ui.dark;
        this.host.post(new AnonymousClass5(viewGroup, scrollY, f2, f));
    }

    /* renamed from: com.keyflow.ParticleActivity$5, reason: invalid class name */
    class AnonymousClass5 implements Runnable {
        final /* synthetic */ ViewGroup val$deco;
        final /* synthetic */ float val$fx;
        final /* synthetic */ float val$fy;
        final /* synthetic */ int val$keepY;

        AnonymousClass5(ViewGroup viewGroup, int i, float f, float f2) {
            this.val$deco = viewGroup;
            this.val$keepY = i;
            this.val$fx = f;
            this.val$fy = f2;
        }

        @Override // java.lang.Runnable
        public void run() {
            if (ParticleActivity.this.pendingFresh != null) {
                View view = ParticleActivity.this.pendingFresh;
                ParticleActivity.this.pendingFresh = null;
                if (view.getParent() instanceof ViewGroup) {
                    ((ViewGroup) view.getParent()).removeView(view);
                }
            }
            final View buildShell = ParticleActivity.this.buildShell();
            ParticleActivity.this.renderContent();
            ParticleActivity.this.syncLayer();
            buildShell.setVisibility(4);
            this.val$deco.addView(buildShell, new FrameLayout.LayoutParams(-1, -1));
            ParticleActivity.this.pendingFresh = buildShell;
            Ui.stickScroll(ParticleActivity.this.pageScroll, this.val$keepY);
            final boolean[] zArr = {false};
            final Runnable runnable = new Runnable() { // from class: com.keyflow.ParticleActivity.5.1
                @Override // java.lang.Runnable
                public void run() {
                    if (zArr[0]) {
                        return;
                    }
                    int width = buildShell.getWidth();
                    int height = buildShell.getHeight();
                    if (width <= 0 || height <= 0) {
                        return;
                    }
                    zArr[0] = true;
                    float f = width;
                    float f2 = height;
                    try {
                        Animator createCircularReveal = ViewAnimationUtils.createCircularReveal(buildShell, Math.round(AnonymousClass5.this.val$fx), Math.round(AnonymousClass5.this.val$fy), 1.0f, Math.max(Math.max(Math.max(Math.max(0.0f, (float) Math.hypot(AnonymousClass5.this.val$fx, AnonymousClass5.this.val$fy)), (float) Math.hypot(f - AnonymousClass5.this.val$fx, AnonymousClass5.this.val$fy)), (float) Math.hypot(AnonymousClass5.this.val$fx, f2 - AnonymousClass5.this.val$fy)), (float) Math.hypot(f - AnonymousClass5.this.val$fx, f2 - AnonymousClass5.this.val$fy)) + Ui.dp(ParticleActivity.this, 20.0f));
                        createCircularReveal.setDuration(ParticleActivity.THEME_MS);
                        createCircularReveal.setInterpolator(ParticleActivity.easing());
                        createCircularReveal.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.ParticleActivity.5.1.1
                            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                            public void onAnimationEnd(Animator animator) {
                                if (ParticleActivity.this.themeAnim == animator) {
                                    ParticleActivity.this.themeAnim = null;
                                }
                                ParticleActivity.this.finishSwap(buildShell);
                            }
                        });
                        ParticleActivity.this.themeAnim = createCircularReveal;
                        buildShell.setVisibility(0);
                        createCircularReveal.start();
                    } catch (Throwable th) {
                        ParticleActivity.this.finishSwap(buildShell);
                    }
                }
            };
            buildShell.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: com.keyflow.ParticleActivity.5.2
                @Override // android.view.View.OnLayoutChangeListener
                public void onLayoutChange(View view2, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                    if (i3 - i > 0) {
                        runnable.run();
                    }
                }
            });
            buildShell.post(runnable);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void finishSwap(View view) {
        if (this.pendingFresh == view) {
            this.pendingFresh = null;
        }
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        setContentView(view);
        Ui.sysBars(this);
        this.themeBusy = false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renderContent() {
        this.building = true;
        this.content.removeAllViews();
        final boolean z = this.editDark;
        String str = z ? "暗色" : "亮色";
        String str2 = z ? "亮色" : "暗色";
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "显示背景粒子", 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, "总开关 · 亮暗共用", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r5 = new Switch(this);
        Ui.tintSwitch(r5);
        r5.setChecked(ParticleView.enabled(this));
        row.addView(r5);
        card.addView(row);
        r5.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.ParticleActivity.6
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z2) {
                if (ParticleActivity.this.building) {
                    return;
                }
                ParticleView.setEnabled(ParticleActivity.this, z2);
                ParticleActivity.this.syncLayer();
            }
        });
        LinearLayout row2 = Ui.row(this);
        row2.setGravity(16);
        row2.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        row2.addView(Ui.text(this, "编辑模式", 12.5f, Ui.SUB, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout row3 = Ui.row(this);
        row3.setBackground(Ui.round(Ui.dark ? -14277074 : -921607, 10.0f, this, 0, 0.0f));
        row3.setPadding(Ui.dp(this, 3.0f), Ui.dp(this, 3.0f), Ui.dp(this, 3.0f), Ui.dp(this, 3.0f));
        row3.addView(segChip("暗色", z));
        row3.addView(segChip("亮色", !z));
        row2.addView(row3);
        card.addView(row2);
        TextView text2 = Ui.text(this, "当前：" + str + "模式 · 下方参数只保存到" + str, 10.0f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        card.addView(text2);
        this.content.addView(card);
        this.content.addView(Ui.section(this, str + "粒子颜色"));
        LinearLayout card2 = Ui.card(this);
        LinearLayout row4 = Ui.row(this);
        row4.setGravity(16);
        row4.addView(Ui.text(this, "粒子颜色", 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView pill = Ui.pill(this, "默认", Ui.SUB, Ui.dark ? -14277074 : -921607);
        pill.setTextSize(11.0f);
        pill.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 5.0f), Ui.dp(this, 10.0f), Ui.dp(this, 5.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.rightMargin = Ui.dp(this, 6.0f);
        row4.addView(pill, layoutParams);
        pill.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.ParticleActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ParticleView.setColor(ParticleActivity.this, ParticleActivity.this.editDark, ParticleView.defColor(ParticleActivity.this.editDark));
                int resolveColor = ParticleView.resolveColor(ParticleActivity.this, ParticleActivity.this.editDark);
                if (ParticleActivity.this.wheelRef != null) {
                    ParticleActivity.this.wheelRef.setColor(resolveColor);
                }
                if (ParticleActivity.this.hexView != null) {
                    ParticleActivity.this.hexView.setText(String.format("#%06X", Integer.valueOf(resolveColor & 16777215)));
                }
                ParticleActivity.this.reloadLayer();
                Notif.toast(ParticleActivity.this, "已恢复默认颜色");
            }
        });
        card2.addView(row4);
        ColorWheel colorWheel = new ColorWheel(this);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(Ui.dp(this, 208.0f), Ui.dp(this, 208.0f));
        layoutParams2.gravity = 1;
        layoutParams2.topMargin = Ui.dp(this, 10.0f);
        card2.addView(colorWheel, layoutParams2);
        int resolveColor = ParticleView.resolveColor(this, z);
        colorWheel.setColor(resolveColor);
        this.wheelRef = colorWheel;
        this.hexView = Ui.text(this, String.format("#%06X", Integer.valueOf(resolveColor & 16777215)), 11.0f, Ui.FAINT, true);
        this.hexView.setGravity(17);
        this.hexView.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        card2.addView(this.hexView);
        colorWheel.setOnChange(new ColorWheel.OnChange() { // from class: com.keyflow.ParticleActivity.8
            @Override // com.keyflow.ColorWheel.OnChange
            public void onChange(int i) {
                ParticleView.setColor(ParticleActivity.this, z, i);
                ParticleActivity.this.hexView.setText(String.format("#%06X", Integer.valueOf(i & 16777215)));
                ParticleActivity.this.reloadLayer();
            }
        });
        this.content.addView(card2);
        int density = ParticleView.density(this, z);
        this.content.addView(Ui.section(this, str + "粒子密度"));
        this.content.addView(seekCard("粒子密度", density, 0, 100, 100, "越高越密（6~72 颗）；分远中近三层，小的慢、大的快。", 0));
        int sizeScale = ParticleView.sizeScale(this, z);
        this.content.addView(Ui.section(this, str + "粒子大小"));
        this.content.addView(seekCard("粒子大小", sizeScale, 40, 200, z ? 161 : 100, "40%~200%，三层一起放大；默认暗色 161%、亮色 100%。", 1));
        int speed = ParticleView.speed(this, z);
        this.content.addView(Ui.section(this, str + "粒子速度"));
        this.content.addView(seekCard("飘落速度", speed, 30, 250, 100, "30%~250%，同时带动左右摆动；默认 100%。", 2));
        TextView button = Ui.button(this, "复制到" + str2 + "模式", false, 46);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f));
        layoutParams3.topMargin = Ui.dp(this, 18.0f);
        button.setLayoutParams(layoutParams3);
        final boolean z2 = !z;
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.ParticleActivity.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ParticleView.copyTo(ParticleActivity.this, z, z2);
                Notif.toast(ParticleActivity.this, "已复制到" + (z2 ? "暗色" : "亮色") + "模式");
                ParticleActivity.this.reloadLayer();
            }
        });
        this.content.addView(button);
        TextView button2 = Ui.button(this, "重置" + str + "模式", true, 46);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f));
        layoutParams4.topMargin = Ui.dp(this, 10.0f);
        button2.setLayoutParams(layoutParams4);
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.ParticleActivity.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ParticleView.resetMode(ParticleActivity.this, z);
                ParticleActivity.this.renderContent();
                ParticleActivity.this.syncLayer();
            }
        });
        this.content.addView(button2);
        this.building = false;
    }

    private TextView segChip(String str, boolean z) {
        int i;
        final boolean equals = "暗色".equals(str);
        if (z) {
            boolean z2 = Ui.dark;
            i = -1;
        } else {
            i = Ui.FAINT;
        }
        final TextView text = Ui.text(this, str, 12.0f, i, true);
        text.setGravity(17);
        text.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 54.0f), Ui.dp(this, 28.0f)));
        if (z) {
            text.setBackground(Ui.round(Ui.dark ? -12961210 : Ui.ACCENT, 8.0f, this, 0, 0.0f));
        }
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.ParticleActivity.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (Ui.dark == equals) {
                    return;
                }
                ParticleActivity.this.toggleTheme(text);
            }
        });
        return text;
    }

    private LinearLayout seekCard(String str, int i, final int i2, int i3, final int i4, String str2, final int i5) {
        final boolean z = this.editDark;
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        row.addView(Ui.text(this, str, 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView text = Ui.text(this, valueText(i5, i), 12.0f, Ui.ACCENT, true);
        row.addView(text);
        card.addView(row);
        final SeekBar slider = Ui.slider(this);
        int i6 = i3 - i2;
        slider.setMax(i6);
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setProgress(Math.max(0, Math.min(i6, i - i2)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.ParticleActivity.12
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i7, boolean z2) {
                int i8 = i7 + i2;
                text.setText(ParticleActivity.this.valueText(i5, i8));
                if (z2) {
                    ParticleActivity.this.saveSeek(i5, z, i8);
                    ParticleActivity.this.reloadLayer();
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        row2.addView(slider, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 30.0f), Ui.dp(this, 30.0f));
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        TextView text2 = Ui.text(this, "↺", 14.0f, Ui.SUB, true);
        text2.setGravity(17);
        text2.setBackground(Ui.round(Ui.LAV, 15.0f, this, 0, 0.0f));
        text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.ParticleActivity.13
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ParticleActivity.this.saveSeek(i5, z, i4);
                slider.setProgress(Math.max(0, Math.min(slider.getMax(), i4 - i2)));
                text.setText(ParticleActivity.this.valueText(i5, i4));
                ParticleActivity.this.reloadLayer();
            }
        });
        row2.addView(text2, layoutParams);
        card.addView(row2);
        TextView text3 = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
        text3.setPadding(0, Ui.dp(this, 4.0f), 0, 0);
        card.addView(text3);
        return card;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String valueText(int i, int i2) {
        return i == 0 ? i2 + "%  ·  " + ParticleView.countFor(i2) + " 颗" : i2 + "%";
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveSeek(int i, boolean z, int i2) {
        if (i != 0) {
            if (i != 1) {
                ParticleView.setSpeed(this, z, i2);
                return;
            } else {
                ParticleView.setSizeScale(this, z, i2);
                return;
            }
        }
        ParticleView.setDensity(this, z, i2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reloadLayer() {
        if (this.pageLayer != null) {
            this.pageLayer.reload();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void syncLayer() {
        if (this.host == null) {
            return;
        }
        if (ParticleView.enabled(this)) {
            if (this.pageLayer == null || this.pageLayer.getParent() != this.host) {
                if (this.pageLayer != null && (this.pageLayer.getParent() instanceof ViewGroup)) {
                    ((ViewGroup) this.pageLayer.getParent()).removeView(this.pageLayer);
                }
                this.pageLayer = new ParticleView(this);
                this.pageLayer.setClickable(false);
                this.pageLayer.setFocusable(false);
                this.host.addView(this.pageLayer, 0, new FrameLayout.LayoutParams(-1, -1));
                return;
            }
            this.pageLayer.reload();
            return;
        }
        if (this.pageLayer != null) {
            if (this.pageLayer.getParent() instanceof ViewGroup) {
                ((ViewGroup) this.pageLayer.getParent()).removeView(this.pageLayer);
            }
            this.pageLayer = null;
        }
    }
}
