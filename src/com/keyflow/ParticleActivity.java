package com.keyflow;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 设置-外观-背景粒子。
 * 右上角可切亮/暗；亮/暗各自一套配置（开关、颜色、密度、大小、速度互不影响）。
 */
public class ParticleActivity extends ZoomActivity {

    private ColorWheel wheel;
    private TextView hex;
    private TextView follow;
    private Switch sw;
    private Switch themeSw;
    private android.widget.SeekBar bar;
    private android.widget.SeekBar sizeBar;
    private android.widget.SeekBar speedBar;
    private TextView densityValue;
    private TextView sizeValue;
    private TextView speedValue;
    private ParticleView pageLayer;
    private FrameLayout host;
    private TextView modeText;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        Ui.sysBars(this);
        setContentView(build());
        refresh();
    }

    private View build() {
        host = new FrameLayout(this);
        host.setBackground(Ui.bg(this));
        host.setFitsSystemWindows(true);
        if (ParticleView.enabled(this)) {
            pageLayer = new ParticleView(this);       // 本页自己那层，改参数直接 reload
            pageLayer.setClickable(false);
            pageLayer.setFocusable(false);
            host.addView(pageLayer, 0, new FrameLayout.LayoutParams(-1, -1));
        }

        LinearLayout root = Ui.col(this);

        // 顶栏：返回 + 标题 + 亮暗切换（太阳 / 开关 / 月亮）
        LinearLayout topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topBar.addView(back);
        topBar.addView(Ui.text(this, "背景粒子", 20, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));

        Ico sun = new Ico(this, Ico.SUN);
        sun.color(Ui.dark ? Ui.FAINT : 0xFFE8A33C);
        LinearLayout.LayoutParams sunLp = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
        sunLp.rightMargin = Ui.dp(this, 4);
        topBar.addView(sun, sunLp);

        themeSw = new Switch(this);
        Ui.tintSwitch(themeSw);
        themeSw.setChecked(Ui.dark);
        themeSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (on == Ui.dark) return;
                Cfg.setBool(ParticleActivity.this, "dark_mode", on);
                Ui.dark = on;                 // 同进程内先对齐，后面重建时 applyTheme 会再刷一遍
                recreate();
            }
        });
        topBar.addView(themeSw);

        Ico moon = new Ico(this, Ico.MOON);
        moon.color(Ui.dark ? 0xFF9FB6FF : Ui.FAINT);
        LinearLayout.LayoutParams moonLp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        moonLp.leftMargin = Ui.dp(this, 4);
        topBar.addView(moon, moonLp);
        root.addView(topBar);

        ScrollView sc = Ui.scroll(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, Ui.dp(this, 4), sp, Ui.dp(this, 26));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        // 1. 开关（置顶）
        LinearLayout onCard = Ui.card(this);
        LinearLayout onRow = Ui.row(this);
        onRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout onCol = Ui.col(this);
        onCol.addView(Ui.text(this, "显示背景粒子", 13.5f, Ui.INK, true));
        modeText = Ui.text(this, "", 10, Ui.FAINT, false);
        modeText.setPadding(0, Ui.dp(this, 2), 0, 0);
        onCol.addView(modeText);
        onRow.addView(onCol, new LinearLayout.LayoutParams(0, -2, 1));
        sw = new Switch(this);
        Ui.tintSwitch(sw);
        onRow.addView(sw);
        onCard.addView(onRow);
        content.addView(onCard);

        // 2. 颜色
        content.addView(Ui.section(this, "颜色"));
        LinearLayout cCard = Ui.card(this);
        LinearLayout cHead = Ui.row(this);
        cHead.setGravity(Gravity.CENTER_VERTICAL);
        cHead.addView(Ui.text(this, "粒子颜色", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        follow = Ui.pill(this, "跟随主题色", 0xFF3F6FE0, Ui.dark ? 0xFF26262E : 0xFFF1EFF9);
        follow.setTextSize(11);
        follow.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        cHead.addView(follow);
        cCard.addView(cHead);
        wheel = new ColorWheel(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Ui.dp(this, 208), Ui.dp(this, 208));
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        wlp.topMargin = Ui.dp(this, 10);
        cCard.addView(wheel, wlp);
        wheel.setOnChange(new ColorWheel.OnChange() {
            @Override public void onChange(int color) {
                ParticleView.setColor(ParticleActivity.this, color);
                refresh();
            }
        });
        hex = Ui.text(this, "", 11, Ui.FAINT, true);
        hex.setGravity(Gravity.CENTER);
        hex.setPadding(0, Ui.dp(this, 8), 0, 0);
        cCard.addView(hex);
        content.addView(cCard);

        // 3. 密度
        content.addView(Ui.section(this, "粒子密度"));
        LinearLayout dCard = Ui.card(this);
        dCard.addView(titleRow("粒子密度", 0));
        bar = Ui.slider(this);
        LinearLayout barRow = Ui.row(this);
        barRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        barRow.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        barRow.addView(Ui.resetSeek(this, bar, Ui.dark ? 100 : ParticleView.DEF_DENSITY), rlp);
        dCard.addView(barRow);
        TextView dh = Ui.text(this, "越高雪越密（6~72 颗）；分远中近三层，小的慢、大的快。", 10, Ui.FAINT, false);
        dh.setPadding(0, Ui.dp(this, 4), 0, 0);
        dCard.addView(dh);
        content.addView(dCard);

        // 4. 大小
        content.addView(Ui.section(this, "粒子大小"));
        LinearLayout sCard = Ui.card(this);
        sCard.addView(titleRow("粒子大小", 1));
        sizeBar = Ui.slider(this);
        LinearLayout sBarRow = Ui.row(this);
        sBarRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        sBarRow.addView(sizeBar, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        slp.leftMargin = Ui.dp(this, 8);
        sBarRow.addView(Ui.resetSeek(this, sizeBar, (Ui.dark ? 161 : 100) - 40), slp);
        sCard.addView(sBarRow);
        TextView shh = Ui.text(this, "40%~200%，三层雪一起放大；默认暗色 161%、亮色 100%。", 10, Ui.FAINT, false);
        shh.setPadding(0, Ui.dp(this, 4), 0, 0);
        sCard.addView(shh);
        content.addView(sCard);

        // 5. 速度
        content.addView(Ui.section(this, "粒子速度"));
        LinearLayout vCard = Ui.card(this);
        vCard.addView(titleRow("飘落速度", 2));
        speedBar = Ui.slider(this);
        LinearLayout vBarRow = Ui.row(this);
        vBarRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        vBarRow.addView(speedBar, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        vlp.leftMargin = Ui.dp(this, 8);
        vBarRow.addView(Ui.resetSeek(this, speedBar, 100 - 30), vlp);
        vCard.addView(vBarRow);
        TextView vh = Ui.text(this, "30%~250%，同时带动左右摆动；默认 100%。", 10, Ui.FAINT, false);
        vh.setPadding(0, Ui.dp(this, 4), 0, 0);
        vCard.addView(vh);
        content.addView(vCard);

        // 6. 恢复默认（只重置当前模式）
        TextView reset = Ui.button(this, "恢复本模式默认", false, 46);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        rlp2.topMargin = Ui.dp(this, 16);
        reset.setLayoutParams(rlp2);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.resetCurrent(ParticleActivity.this);
                refresh();
            }
        });
        content.addView(reset);

        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                ParticleView.setEnabled(ParticleActivity.this, on);
            }
        });
        follow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.setColor(ParticleActivity.this, 0);
                refresh();
            }
        });

        host.addView(root, new FrameLayout.LayoutParams(-1, -1));
        return host;
    }

    private LinearLayout titleRow(String name, int kind) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.text(this, name, 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = Ui.text(this, "", 12, Ui.ACCENT, true);
        r.addView(v);
        if (kind == 0) densityValue = v;
        else if (kind == 1) sizeValue = v;
        else speedValue = v;
        return r;
    }

    private void refresh() {
        boolean on = ParticleView.enabled(this);
        if (sw != null && sw.isChecked() != on) sw.setChecked(on);
        if (modeText != null) modeText.setText(Ui.dark
                ? "当前：暗色模式　·　下面只改暗色" : "当前：亮色模式　·　下面只改亮色");

        int d = ParticleView.density(this);
        if (bar != null) {
            bar.setMax(100);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            if (!seekBound) { bindSeek(bar); seekBound = true; }
            if (bar.getProgress() != d) bar.setProgress(d);
        }
        if (densityValue != null) densityValue.setText(d + "%  ·  " + ParticleView.countFor(d) + " 颗");

        int sz = ParticleView.sizeScale(this);
        if (sizeBar != null) {
            sizeBar.setMax(160);
            sizeBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            sizeBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            if (sizeBar.getProgress() != sz - 40) sizeBar.setProgress(sz - 40);
        }
        if (sizeValue != null) sizeValue.setText(sz + "%");

        int sd = ParticleView.speed(this);
        if (speedBar != null) {
            speedBar.setMax(220);
            speedBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            speedBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            if (speedBar.getProgress() != sd - 30) speedBar.setProgress(sd - 30);
        }
        if (speedValue != null) speedValue.setText(sd + "%");
        boolean isFollow = ParticleView.color(this) == 0;
        int col = ParticleView.resolveColor(this);
        if (wheel != null) wheel.setColor(col);
        if (follow != null) {
            follow.setText(isFollow ? "跟随主题色 · 已开" : "跟随主题色");
            follow.setTextColor(isFollow ? 0xFFFFFFFF : Ui.SUB);
            follow.setBackground(isFollow
                    ? Ui.accentGrad(this, 9)
                    : Ui.round(Ui.dark ? 0xFF26262E : 0xFFF1EFF9, 9, this, 0, 0));
        }
        if (hex != null) hex.setText(String.format("#%06X", 0xFFFFFF & col));
        syncLayer();
    }

    /** 开关/主题变动后，页面里那层粒子要跟着出现或撤掉。 */
    private void syncLayer() {
        if (host == null) return;
        boolean on = ParticleView.enabled(this);
        if (on) {
            if (pageLayer == null) {
                pageLayer = new ParticleView(this);
                pageLayer.setClickable(false);
                pageLayer.setFocusable(false);
                host.addView(pageLayer, 0, new FrameLayout.LayoutParams(-1, -1));
            } else {
                pageLayer.reload();
            }
        } else if (pageLayer != null) {
            host.removeView(pageLayer);
            pageLayer = null;
        }
    }

    private boolean seekBound = false;

    /** 三个滑条各自绑定（只需绑一次，值靠 refresh 回灌）。 */
    private void bindSeek(final android.widget.SeekBar b) {
        android.widget.SeekBar.OnSeekBarChangeListener l =
                new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                if (sb == bar) ParticleView.setDensity(ParticleActivity.this, progress);
                else if (sb == sizeBar) ParticleView.setSizeScale(ParticleActivity.this, 40 + progress);
                else if (sb == speedBar) ParticleView.setSpeed(ParticleActivity.this, 30 + progress);
                refresh();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {}
        };
        bar.setOnSeekBarChangeListener(l);
        sizeBar.setOnSeekBarChangeListener(l);
        speedBar.setOnSeekBarChangeListener(l);
    }
}
