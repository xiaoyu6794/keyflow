package com.keyflow;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** 设置-外观-背景粒子：开关（置顶）/ 颜色 / 密集程度 / 恢复默认。 */
public class ParticleActivity extends ZoomActivity {

    private ColorWheel wheel;
    private TextView hex;
    private TextView densityValue;
    private TextView follow;
    private Switch sw;
    private android.widget.SeekBar bar;
    private android.widget.SeekBar sizeBar;
    private TextView sizeValue;
    private ParticleView pageLayer;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        Ui.sysBars(this);
        setContentView(build());
        refresh();
    }

    private View build() {
        // 外层宿主：底色 + 粒子层（粒子只做覆盖，不参与布局测量）
        FrameLayout host = new FrameLayout(this);
        host.setBackground(Ui.bg(this));
        host.setFitsSystemWindows(true);
        if (ParticleView.enabled(this)) {
            pageLayer = new ParticleView(this);      // 本页自己那层，改参数时直接 reload
            pageLayer.setClickable(false);
            pageLayer.setFocusable(false);
            host.addView(pageLayer, 0, new FrameLayout.LayoutParams(-1, -1));
        }

        LinearLayout root = Ui.col(this);

        // 顶栏：只有返回 + 标题（开关已挪到页面最上面第一张卡）
        LinearLayout topBar = Ui.row(this);
        topBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topBar.addView(back);
        topBar.addView(Ui.text(this, "背景粒子", 20, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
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
        LinearLayout onCol = Ui.col(this);
        onCol.addView(Ui.text(this, "显示背景粒子", 13.5f, Ui.INK, true));
        TextView ons = Ui.text(this, "关掉后首页、设置、键位详情页都不再显示", 10, Ui.FAINT, false);
        ons.setPadding(0, Ui.dp(this, 2), 0, 0);
        onCol.addView(ons);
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
        content.addView(gap(cCard));

        // 3. 密集程度
        content.addView(Ui.section(this, "粒子密度"));
        LinearLayout dCard = Ui.card(this);
        LinearLayout dRow = Ui.row(this);
        dRow.addView(Ui.text(this, "粒子密度", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        densityValue = Ui.text(this, "", 12, Ui.ACCENT, true);
        dRow.addView(densityValue);
        dCard.addView(dRow);
        bar = Ui.slider(this);
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                if (fromUser) ParticleView.setDensity(ParticleActivity.this, progress);
                refresh();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        barRow.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        barRow.addView(Ui.resetSeek(this, bar, ParticleView.DEF_DENSITY), rlp);
        dCard.addView(barRow);
        TextView dh = Ui.text(this, "越高雪越密（6~72 颗）；分远中近三层，小的慢、大的快。", 10, Ui.FAINT, false);
        dh.setPadding(0, Ui.dp(this, 4), 0, 0);
        dCard.addView(dh);
        content.addView(gap(dCard));

        // 4. 粒子大小
        content.addView(Ui.section(this, "粒子大小"));
        LinearLayout sCard = Ui.card(this);
        LinearLayout sRow = Ui.row(this);
        sRow.addView(Ui.text(this, "粒子大小", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        sizeValue = Ui.text(this, "", 12, Ui.ACCENT, true);
        sRow.addView(sizeValue);
        sCard.addView(sRow);
        sizeBar = Ui.slider(this);
        sizeBar.setMax(160);
        sizeBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sizeBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sizeBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                if (fromUser) ParticleView.setSizeScale(ParticleActivity.this, 40 + progress);
                refresh();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {}
        });
        LinearLayout sBarRow = Ui.row(this);
        sBarRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        sBarRow.addView(sizeBar, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        slp.leftMargin = Ui.dp(this, 8);
        sBarRow.addView(Ui.resetSeek(this, sizeBar, 100 - 40), slp);
        sCard.addView(sBarRow);
        TextView shh = Ui.text(this, "40%~200%，同时放大三层雪的颗粒；默认 100%。", 10, Ui.FAINT, false);
        shh.setPadding(0, Ui.dp(this, 4), 0, 0);
        sCard.addView(shh);
        content.addView(gap(sCard));

        // 5. 恢复默认
        TextView reset = Ui.button(this, "恢复默认", false, 46);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        rlp2.topMargin = Ui.dp(this, 16);
        reset.setLayoutParams(rlp2);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.setColor(ParticleActivity.this, 0);
                ParticleView.setDensity(ParticleActivity.this, ParticleView.DEF_DENSITY);
                ParticleView.setSizeScale(ParticleActivity.this, 100);
                ParticleView.setEnabled(ParticleActivity.this, true);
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

    private View gap(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 2);
        v.setLayoutParams(lp);
        return v;
    }

    private void refresh() {
        boolean on = ParticleView.enabled(this);
        if (sw != null && sw.isChecked() != on) sw.setChecked(on);
        int d = ParticleView.density(this);
        if (bar != null && bar.getProgress() != d) bar.setProgress(d);
        if (densityValue != null) densityValue.setText(d + "%  ·  " + ParticleView.countFor(d) + " 颗");
        int sz = ParticleView.sizeScale(this);
        if (sizeBar != null && sizeBar.getProgress() != sz - 40) sizeBar.setProgress(sz - 40);
        if (sizeValue != null) sizeValue.setText(sz + "%");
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
        // 本页自己那层粒子也立刻按新参数重画
        if (pageLayer != null) pageLayer.reload();
    }
}
