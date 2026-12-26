package com.keyflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 设置-外观-背景粒子。
 *
 * 总开关亮暗共用；颜色/密度/大小/速度亮暗各存一套，
 * 用「编辑模式」分段切换当前在改哪一套（不改系统主题）。
 * 右上角复用首页那个 ThemeToggleView，切换动画同样是「从图标向外圆形扩散」。
 */
public class ParticleActivity extends ZoomActivity {

    private static final long THEME_MS = 450L;

    private FrameLayout host;
    private LinearLayout content;
    private ScrollView pageScroll;
    private ParticleView pageLayer;
    private boolean editDark;
    private boolean themeBusy;
    private boolean building;
    private android.animation.Animator themeAnim;
    private View pendingFresh;

    private TextView hexView;
    private TextView followPill;
    private ColorWheel wheelRef;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        Ui.sysBars(this);
        editDark = Ui.dark;
        setContentView(buildShell());
        renderContent();
        syncLayer();
    }

    private View buildShell() {
        host = new FrameLayout(this);
        host.setBackground(Ui.bg(this));
        // 不用 fitsSystemWindows：insets 要等挂上窗口才派发，换树那一帧还没让位，
        // 页面就会「先上移一截、再弹回来」。和主页一样自己留出状态栏高度。
        host.setFitsSystemWindows(false);

        // 顶栏要压住滚动内容：内容从标题下面滚过去时不能盖住标题，也不能和标题糊在一起。
        FrameLayout stage = new FrameLayout(this);
        LinearLayout header = Ui.col(this);
        header.setBackground(Ui.glass(this, 26));      // 和下面卡片同一套玻璃，圆角也一样
        header.setPadding(Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));

        LinearLayout topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        // 和主页 header 同一套边距：右边让出 sidePad，标题 34sp 黑体，
        // 右上角图标就落在主页那个图标的位置上。
        topBar.setPadding(0, 0, 0, 0);
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topBar.addView(back);
        TextView title = Ui.text(this, "背景粒子", 34, Ui.INK, true);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        topBar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        // 应用里现成的亮暗切换控件（首页右上角同一个），动画也照搬
        ThemeToggleView tt = new ThemeToggleView(this);
        tt.setOnToggleListener(new ThemeToggleView.OnToggleListener() {
            @Override public void onToggleConfirmed(ThemeToggleView v, float rot, float remainDeg,
                                                    long remainMs, float progress) {
                toggleTheme(v);
            }
        });
        topBar.addView(tt, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        header.addView(topBar);

        pageScroll = Ui.scroll(this);
        pageScroll.setClipChildren(true);
        pageScroll.setClipToPadding(true);
        content = Ui.col(this);
        content.setPadding(Ui.sidePad(this), Ui.sbInset(this) + Ui.dp(this, 70), Ui.sidePad(this), Ui.dp(this, 26));
        pageScroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        stage.addView(pageScroll, new FrameLayout.LayoutParams(-1, -1));

        // 顶栏永远画在内容之上
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        hlp.leftMargin = Ui.sidePad(this);            // 和卡片等宽
        hlp.rightMargin = Ui.sidePad(this);
        hlp.topMargin = Ui.sbInset(this) + Ui.dp(this, 6);
        stage.addView(header, hlp);

        // 顶部留白按顶栏实际高度来算，别让第一张卡贴到顶栏底下或被顶栏压住
        stage.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (header.getHeight() <= 0) return true;
                int want = header.getBottom() + Ui.dp(ParticleActivity.this, 10);
                if (content.getPaddingTop() != want) {
                    content.setPadding(Ui.sidePad(ParticleActivity.this), want,
                            Ui.sidePad(ParticleActivity.this), Ui.dp(ParticleActivity.this, 26));
                }
                return true;
            }
        });

        host.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        return host;
    }

    // ================= 主题切换（圆形扩散，和首页一致） =================

    private static Interpolator easing() {
        final Interpolator base = new PathInterpolator(0.4f, 0f, 0.2f, 1f);
        return new Interpolator() {
            @Override public float getInterpolation(float t) {
                float v = base.getInterpolation(t);
                if (t > 0.72f) v += (t - 0.72f) / 0.28f * 0.03f;
                return Math.min(1.03f, v);
            }
        };
    }

    private void toggleTheme(final View origin) {
        if (themeBusy) return;                 // 旋转/揭示期间再点直接忽略
        final ViewGroup deco = findViewById(android.R.id.content);
        if (deco == null) {
            Cfg.setBool(this, "dark_mode", !Ui.dark);
            recreate();
            return;
        }
        themeBusy = true;
        float cx = deco.getWidth() / 2f, cy = deco.getHeight() / 2f;
        if (origin != null && origin.getWidth() > 0) {
            int[] o = new int[2];
            int[] h = new int[2];
            origin.getLocationInWindow(o);
            deco.getLocationInWindow(h);
            cx = o[0] - h[0] + origin.getWidth() / 2f;
            cy = o[1] - h[1] + origin.getHeight() / 2f;
        }
        final float fx = cx, fy = cy;
        final int keepY = pageScroll != null ? pageScroll.getScrollY() : 0;

        Cfg.setBool(this, "dark_mode", !Ui.dark);
        Ui.applyTheme(this);                   // 调色板换成新主题，下面读的就是新那套配置
        Ui.themeDirty = true;                  // 主页万一已经没了，回来照样按新主题建
        MainActivity.themeChangedElsewhere();   // 主页正被这页盖着：趁看不见先重建好，回去不闪
        editDark = Ui.dark;

        // 下一帧再换树：别在这个控件自己的触摸回调里把它拆掉
        host.post(new Runnable() {
            @Override public void run() {
                if (pendingFresh != null) {
                    View p = pendingFresh;
                    pendingFresh = null;
                    if (p.getParent() instanceof ViewGroup) ((ViewGroup) p.getParent()).removeView(p);
                }
                final View fresh = buildShell();
                renderContent();
                syncLayer();
                fresh.setVisibility(View.INVISIBLE);       // 先别露脸：等揭示从 1 半径开始那一帧再显示
                deco.addView(fresh, new FrameLayout.LayoutParams(-1, -1));
                pendingFresh = fresh;
                Ui.stickScroll(pageScroll, keepY);   // 第一帧就摆回原位，不做「跳顶再弹回」
                final boolean[] started = {false};
                final Runnable fire = new Runnable() {
                    @Override public void run() {
                        if (started[0]) return;
                        int w = fresh.getWidth(), h = fresh.getHeight();
                        if (w <= 0 || h <= 0) return;
                        started[0] = true;
                        float r = 0f;
                        r = Math.max(r, (float) Math.hypot(fx, fy));
                        r = Math.max(r, (float) Math.hypot(w - fx, fy));
                        r = Math.max(r, (float) Math.hypot(fx, h - fy));
                        r = Math.max(r, (float) Math.hypot(w - fx, h - fy));
                        r += Ui.dp(ParticleActivity.this, 20);
                        Animator anim;
                        try {
                            anim = ViewAnimationUtils.createCircularReveal(
                                    fresh, Math.round(fx), Math.round(fy), 1f, r);
                        } catch (Throwable t) {
                            finishSwap(fresh);
                            return;
                        }
                        anim.setDuration(THEME_MS);
                        anim.setInterpolator(easing());
                        anim.addListener(new AnimatorListenerAdapter() {
                            @Override public void onAnimationEnd(Animator a) {
                                if (themeAnim == a) themeAnim = null;
                                finishSwap(fresh);
                            }
                        });
                        themeAnim = anim;
                        fresh.setVisibility(View.VISIBLE);
                        anim.start();
                    }
                };
                fresh.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                         int ol, int ot, int or, int ob) {
                        if (r - l > 0) fire.run();
                    }
                });
                fresh.post(fire);
            }
        });
    }

    private void finishSwap(View fresh) {
        if (pendingFresh == fresh) pendingFresh = null;
        if (fresh.getParent() instanceof ViewGroup) {
            ((ViewGroup) fresh.getParent()).removeView(fresh);
        }
        setContentView(fresh);
        Ui.sysBars(this);                      // 扩散完再切状态栏/导航栏图标
        themeBusy = false;
    }

    // ================= 内容（随编辑模式整体重建） =================

    private void renderContent() {
        building = true;
        content.removeAllViews();
        final boolean d = editDark;
        String mode = d ? "暗色" : "亮色";
        String other = d ? "亮色" : "暗色";

        // 1. 总开关 + 编辑模式
        LinearLayout card = Ui.card(this);
        LinearLayout onRow = Ui.row(this);
        onRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout onCol = Ui.col(this);
        onCol.addView(Ui.text(this, "显示背景粒子", 13.5f, Ui.INK, true));
        TextView onSub = Ui.text(this, "总开关 · 亮暗共用", 10, Ui.FAINT, false);
        onSub.setPadding(0, Ui.dp(this, 2), 0, 0);
        onCol.addView(onSub);
        onRow.addView(onCol, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(ParticleView.enabled(this));
        onRow.addView(sw);
        card.addView(onRow);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (building) return;
                ParticleView.setEnabled(ParticleActivity.this, on);
                syncLayer();          // 立刻出现 / 立刻消失
            }
        });

        LinearLayout segRow = Ui.row(this);
        segRow.setGravity(Gravity.CENTER_VERTICAL);
        segRow.setPadding(0, Ui.dp(this, 14), 0, 0);
        segRow.addView(Ui.text(this, "编辑模式", 12.5f, Ui.SUB, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout seg = Ui.row(this);
        seg.setBackground(Ui.round(Ui.dark ? 0xFF26262E : 0xFFF1EFF9, 10, this, 0, 0));
        seg.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        seg.addView(segChip("暗色", d));
        seg.addView(segChip("亮色", !d));
        segRow.addView(seg);
        card.addView(segRow);

        TextView hint = Ui.text(this, "当前：" + mode + "模式 · 下方参数只保存到" + mode, 10, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        card.addView(hint);
        content.addView(card);

        // 2. 颜色
        content.addView(Ui.section(this, mode + "粒子颜色"));
        LinearLayout cCard = Ui.card(this);
        LinearLayout cHead = Ui.row(this);
        cHead.setGravity(Gravity.CENTER_VERTICAL);
        boolean follow = ParticleView.color(this, d) == 0;
        cHead.addView(Ui.text(this, "粒子颜色", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        final TextView pill = Ui.pill(this, follow ? "跟随主题色 · 已开" : "跟随主题色",
                follow ? Ui.onGlass(Ui.ACCENT) : Ui.SUB,
                follow ? Ui.ACCENT : (Ui.dark ? 0xFF26262E : 0xFFF1EFF9));
        pill.setTextSize(11);
        pill.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        followPill = pill;

        // 「默认」：把当前模式这个颜色恢复成出厂值（暗色默认就是跟随主题）
        TextView dft = Ui.pill(this, "默认", Ui.SUB, Ui.dark ? 0xFF26262E : 0xFFF1EFF9);
        dft.setTextSize(11);
        dft.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.rightMargin = Ui.dp(this, 6);
        cHead.addView(dft, dlp);
        dft.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int c0 = ParticleView.defColor(editDark);
                ParticleView.setColor(ParticleActivity.this, editDark, c0);
                int show = ParticleView.resolveColor(ParticleActivity.this, editDark);
                if (wheelRef != null) wheelRef.setColor(show);
                if (hexView != null) hexView.setText(String.format("#%06X", 0xFFFFFF & show));
                updatePill();
                reloadLayer();
                Notif.toast(ParticleActivity.this, "已恢复默认颜色");
            }
        });
        cHead.addView(pill);
        cCard.addView(cHead);

        final ColorWheel wheel = new ColorWheel(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Ui.dp(this, 208), Ui.dp(this, 208));
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        wlp.topMargin = Ui.dp(this, 10);
        cCard.addView(wheel, wlp);
        int col = ParticleView.resolveColor(this, d);
        wheel.setColor(col);
        wheelRef = wheel;
        hexView = Ui.text(this, String.format("#%06X", 0xFFFFFF & col), 11, Ui.FAINT, true);
        hexView.setGravity(Gravity.CENTER);
        hexView.setPadding(0, Ui.dp(this, 8), 0, 0);
        cCard.addView(hexView);
        wheel.setOnChange(new ColorWheel.OnChange() {
            @Override public void onChange(int color) {
                ParticleView.setColor(ParticleActivity.this, d, color);
                hexView.setText(String.format("#%06X", 0xFFFFFF & color));
                updatePill();
                reloadLayer();
            }
        });
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.setColor(ParticleActivity.this, d, 0);
                int c0 = ParticleView.resolveColor(ParticleActivity.this, d);
                if (wheelRef != null) wheelRef.setColor(c0);
                if (hexView != null) hexView.setText(String.format("#%06X", 0xFFFFFF & c0));
                updatePill();
                reloadLayer();
            }
        });
        content.addView(cCard);

        // 3. 密度
        int den = ParticleView.density(this, d);
        content.addView(Ui.section(this, mode + "粒子密度"));
        content.addView(seekCard("粒子密度", den, 0, 100,
                d ? ParticleView.DEF_DENSITY_DARK : ParticleView.DEF_DENSITY_LIGHT,
                "越高越密（6~72 颗）；分远中近三层，小的慢、大的快。", 0));

        // 4. 大小
        int sz = ParticleView.sizeScale(this, d);
        content.addView(Ui.section(this, mode + "粒子大小"));
        content.addView(seekCard("粒子大小", sz, 40, 200,
                d ? 161 : 100,
                "40%~200%，三层一起放大；默认暗色 161%、亮色 100%。", 1));

        // 5. 速度
        int sp = ParticleView.speed(this, d);
        content.addView(Ui.section(this, mode + "粒子速度"));
        content.addView(seekCard("飘落速度", sp, 30, 250, 100,
                "30%~250%，同时带动左右摆动；默认 100%。", 2));

        // 6. 复制到另一模式
        TextView copy = Ui.button(this, "复制到" + other + "模式", false, 46);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        clp.topMargin = Ui.dp(this, 18);
        copy.setLayoutParams(clp);
        final boolean to = !d;
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.copyTo(ParticleActivity.this, d, to);
                Notif.toast(ParticleActivity.this, "已复制到" + (to ? "暗色" : "亮色") + "模式");
                reloadLayer();
            }
        });
        content.addView(copy);

        // 7. 重置当前模式
        TextView reset = Ui.button(this, "重置" + mode + "模式", true, 46);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        rlp.topMargin = Ui.dp(this, 10);
        reset.setLayoutParams(rlp);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.resetMode(ParticleActivity.this, d);
                renderContent();
                syncLayer();
            }
        });
        content.addView(reset);

        building = false;
    }

    private TextView segChip(final String text, boolean on) {
        final boolean isDarkChip = "暗色".equals(text);
        TextView t = Ui.text(this, text, 12, on ? (Ui.dark ? 0xFFFFFFFF : 0xFFFFFFFF) : Ui.FAINT, true);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 28)));
        if (on) {
            t.setBackground(Ui.round(Ui.dark ? 0xFF3A3A46 : Ui.ACCENT, 8, this, 0, 0));
        }
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Ui.dark == isDarkChip) return;   // 已经在那个模式：不用动
                toggleTheme(t);                      // 点哪边就切到哪边，动画从这块 chip 扩散
            }
        });
        return t;
    }

    /** 一块「标题 + 滑条 + 重置 + 说明」卡片。kind: 0 密度 / 1 大小 / 2 速度。 */
    private LinearLayout seekCard(String name, int value, int min, int max, int def,
                                  String foot, final int kind) {
        final boolean d = editDark;
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, name, 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        final TextView tv = Ui.text(this, valueText(kind, value), 12, Ui.ACCENT, true);
        row.addView(tv);
        card.addView(row);

        final android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(max - min);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setProgress(Math.max(0, Math.min(max - min, value - min)));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean fromUser) {
                int real = p + min;
                tv.setText(valueText(kind, real));
                if (fromUser) { saveSeek(kind, d, real); reloadLayer(); }
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        barRow.addView(sb, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        TextView reset = Ui.text(this, "↺", 14, Ui.SUB, true);
        reset.setGravity(Gravity.CENTER);
        reset.setBackground(Ui.round(Ui.LAV, 15, this, 0, 0));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveSeek(kind, d, def);
                sb.setProgress(Math.max(0, Math.min(sb.getMax(), def - min)));
                tv.setText(valueText(kind, def));
                reloadLayer();
            }
        });
        barRow.addView(reset, rlp);
        card.addView(barRow);

        TextView f = Ui.text(this, foot, 10, Ui.FAINT, false);
        f.setPadding(0, Ui.dp(this, 4), 0, 0);
        card.addView(f);
        return card;
    }

    private String valueText(int kind, int real) {
        if (kind == 0) return real + "%  ·  " + ParticleView.countFor(real) + " 颗";
        return real + "%";
    }

    private void saveSeek(int kind, boolean dark, int real) {
        if (kind == 0) ParticleView.setDensity(this, dark, real);
        else if (kind == 1) ParticleView.setSizeScale(this, dark, real);
        else ParticleView.setSpeed(this, dark, real);
    }

    private void updatePill() {
        if (followPill == null) return;
        boolean follow = ParticleView.color(this, editDark) == 0;
        followPill.setText(follow ? "跟随主题色 · 已开" : "跟随主题色");
        followPill.setTextColor(follow ? Ui.onGlass(Ui.ACCENT) : Ui.SUB);
        followPill.setBackground(follow
                ? Ui.accentGlassBg(this, 9)
                : Ui.round(Ui.dark ? 0xFF26262E : 0xFFF1EFF9, 9, this, 0, 0));
    }

    private void reloadLayer() {
        if (pageLayer != null) pageLayer.reload();
    }

    /** 开关/样式变化后，本页那层粒子立刻出现或立刻撤掉。 */
    private void syncLayer() {
        if (host == null) return;
        boolean on = ParticleView.enabled(this);
        if (on) {
            if (pageLayer == null || pageLayer.getParent() != host) {
                if (pageLayer != null && pageLayer.getParent() instanceof ViewGroup) {
                    ((ViewGroup) pageLayer.getParent()).removeView(pageLayer);
                }
                pageLayer = new ParticleView(this);
                pageLayer.setClickable(false);
                pageLayer.setFocusable(false);
                host.addView(pageLayer, 0, new FrameLayout.LayoutParams(-1, -1));
            } else {
                pageLayer.reload();
            }
        } else if (pageLayer != null) {
            if (pageLayer.getParent() instanceof ViewGroup) {
                ((ViewGroup) pageLayer.getParent()).removeView(pageLayer);
            }
            pageLayer = null;
        }
    }
}
