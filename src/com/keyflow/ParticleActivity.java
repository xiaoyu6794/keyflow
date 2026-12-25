package com.keyflow;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** 设置-外观-背景粒子：开关 / 调色盘 / 密集程度 / 实时预览。 */
public class ParticleActivity extends ZoomActivity {

    private ColorWheel wheel;
    private ParticleView preview;
    private TextView hex;
    private TextView densityValue;
    private TextView follow;
    private Switch sw;
    private android.widget.SeekBar bar;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        Ui.sysBars(this);
        setContentView(build());
        refresh();
    }

    private View build() {
        // 外层宿主：底色 + 粒子层（粒子在内容之上，但只有一帧高度的空 View，不做布局占位）
        android.widget.FrameLayout host = new android.widget.FrameLayout(this);
        host.setBackground(Ui.bg(this));
        host.setFitsSystemWindows(true);
        ParticleView.attach(host);
        LinearLayout root = Ui.col(this);

        LinearLayout bar2 = Ui.row(this);
        bar2.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar2.addView(back);
        bar2.addView(Ui.text(this, "背景粒子", 20, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        sw = new Switch(this);
        Ui.tintSwitch(sw);
        bar2.addView(sw);
        root.addView(bar2);

        ScrollView sc = Ui.scroll(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, Ui.dp(this, 2), sp, Ui.dp(this, 26));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView intro = Ui.text(this,
                "页面上飘一层很淡的小光点，像雪花一样慢慢往下落、左右轻轻摆。默认压得很轻，看内容不受影响，停下来看才看得见。",
                10.5f, Ui.FAINT, false);
        intro.setLineSpacing(Ui.dp(this, 3), 1f);
        intro.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        content.addView(intro);

        // 预览：一块和页面同款的底，粒子就画在上面，旁边放点示例文字看放不挡
        content.addView(Ui.section(this, "预览"));
        FrameLayout box = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable bgbg = Ui.bg(this);
        bgbg.setCornerRadius(Ui.dp(this, 20));
        box.setBackground(bgbg);
        box.setClipToOutline(true);
        preview = new ParticleView(this);
        box.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout fake = Ui.col(this);
        fake.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        fake.addView(Ui.text(this, "示例标题", 17, Ui.INK, true));
        TextView fs = Ui.text(this, "示例文字 · 看看粒子会不会挡住内容", 10.5f, Ui.SUB, false);
        fs.setPadding(0, Ui.dp(this, 4), 0, 0);
        fake.addView(fs);
        LinearLayout fakeCard = Ui.col(this);
        fakeCard.setBackground(Ui.glass(this, 18));
        fakeCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        fakeCard.addView(Ui.text(this, "键位方案", 13.5f, Ui.INK, true));
        TextView fc = Ui.text(this, "正确  ·  + 新方案", 11, Ui.ACCENT, true);
        fc.setPadding(0, Ui.dp(this, 6), 0, 0);
        fakeCard.addView(fc);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
        flp.topMargin = Ui.dp(this, 12);
        fake.addView(fakeCard, flp);
        box.addView(fake, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 178));
        blp.bottomMargin = Ui.dp(this, 6);
        box.setLayoutParams(blp);
        content.addView(box);

        // 开关
        content.addView(Ui.section(this, "开关"));
        LinearLayout onCard = Ui.card(this);
        LinearLayout onRow = Ui.row(this);
        LinearLayout onCol = Ui.col(this);
        onCol.addView(Ui.text(this, "显示背景粒子", 13.5f, Ui.INK, true));
        TextView ons = Ui.text(this, "关掉后首页、设置、键位详情页都不再显示", 10, Ui.FAINT, false);
        ons.setPadding(0, Ui.dp(this, 2), 0, 0);
        onCol.addView(ons);
        onRow.addView(onCol, new LinearLayout.LayoutParams(0, -2, 1));
        Switch on2 = new Switch(this);
        Ui.tintSwitch(on2);
        onRow.addView(on2);
        onCard.addView(onRow);
        content.addView(withGap(onCard));

        // 颜色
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
        content.addView(withGap(cCard));

        // 密集程度
        content.addView(Ui.section(this, "密集程度"));
        LinearLayout dCard = Ui.card(this);
        LinearLayout dRow = Ui.row(this);
        dRow.addView(Ui.text(this, "粒子数量", 13.5f, Ui.INK, true),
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
        TextView dh = Ui.text(this, "调高会更密；默认这一档是「看得见但不挡字」的程度。", 10, Ui.FAINT, false);
        dh.setPadding(0, Ui.dp(this, 4), 0, 0);
        dCard.addView(dh);
        content.addView(withGap(dCard));

        TextView reset = Ui.button(this, "恢复默认", false, 46);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        rlp2.topMargin = Ui.dp(this, 16);
        reset.setLayoutParams(rlp2);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.setColor(ParticleActivity.this, 0);
                ParticleView.setDensity(ParticleActivity.this, ParticleView.DEF_DENSITY);
                ParticleView.setEnabled(ParticleActivity.this, true);
                refresh();
            }
        });
        content.addView(reset);

        final Switch fsw = on2;
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (fsw.isChecked() != on) fsw.setChecked(on);
                ParticleView.setEnabled(ParticleActivity.this, on);
                refresh();
            }
        });
        on2.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (sw.isChecked() != on) sw.setChecked(on);
                ParticleView.setEnabled(ParticleActivity.this, on);
                refresh();
            }
        });
        follow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.setColor(ParticleActivity.this, 0);
                refresh();
            }
        });
        host.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));
        return host;
    }

    private View withGap(View v) {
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
        if (preview != null) preview.reload();
    }
}
