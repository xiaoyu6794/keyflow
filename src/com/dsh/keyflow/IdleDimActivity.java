package com.dsh.keyflow;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 悬浮球闲置变淡：静置多久开始变淡、变淡后留多少不透明度。 */
public class IdleDimActivity extends ZoomActivity {

    private interface Cb { void on(int v); }

    private View preview;
    private TextView previewTag;
    private TextView state;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(build());
    }


    private View build() {
        LinearLayout root = Ui.col(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, "闲置变淡", 20, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);

        ScrollView sc = new ScrollView(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, Ui.dp(this, 4), sp, Ui.dp(this, 26));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView intro = Ui.text(this,
                "悬浮球一直摆在游戏画面上容易挡视线。静置一段时间后自动调淡，摸一下马上恢复原来的样子。",
                10.5f, Ui.FAINT, false);
        intro.setLineSpacing(Ui.dp(this, 3), 1f);
        intro.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 12));
        content.addView(intro);

        content.addView(withGap(switchCard()));
        content.addView(withGap(previewCard()));
        content.addView(withGap(sliderCard("静置多久开始变淡", "最后摸过悬浮球之后，安静这么久才开始变淡", 5, 120,
                Cfg.idleDimSec(this), 30, " 秒", new Cb() {
                    @Override public void on(int v) {
                        Cfg.setInt(IdleDimActivity.this, "idle_dim_s", v);
                        applyPreview();
                        OverlayService.reloadIdleDim();
                    }
                })));
        content.addView(withGap(sliderCard("变淡后的透明度", "数值越小越透；40% 左右既省眼，也还找得到球", 20, 90,
                Cfg.idleDimAlpha(this), 45, "%", new Cb() {
                    @Override public void on(int v) {
                        Cfg.setInt(IdleDimActivity.this, "idle_dim_a", v);
                        applyPreview();
                        OverlayService.reloadIdleDim();
                    }
                })));

        content.addView(hintCard());
        applyPreview();
        return root;
    }

    private View withGap(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 10);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout switchCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "闲置自动降低透明度", 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, "关掉后悬浮球一直保持不透明", 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(Cfg.idleDimOn(this));
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(IdleDimActivity.this, "idle_dim", on);
                applyPreview();
                OverlayService.reloadIdleDim();
            }
        });
        row.addView(sw);
        card.addView(row);
        return card;
    }

    private LinearLayout previewCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "效果预览", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        state = Ui.text(this, "", 10, Ui.FAINT, false);
        head.addView(state);
        card.addView(head);

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(previewCol(null), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(previewCol(new MainActivity.BubbleDot(this, 46)),
                new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(row);
        return card;
    }

    /** dot 为 null 时是「正常」那一列，否则是「变淡后」那一列。 */
    private LinearLayout previewCol(MainActivity.BubbleDot dot) {
        LinearLayout col = Ui.col(this);
        col.setGravity(Gravity.CENTER);
        MainActivity.BubbleDot circle = dot != null ? dot : new MainActivity.BubbleDot(this, 46);
        col.addView(circle, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        TextView t = Ui.text(this, dot == null ? "正常" : "变淡后", 10, Ui.FAINT, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        col.addView(t);
        if (dot != null) {
            preview = circle;
            previewTag = t;
        }
        return col;
    }

    private void applyPreview() {
        boolean on = Cfg.idleDimOn(this);
        int sec = Cfg.idleDimSec(this);
        int alpha = Cfg.idleDimAlpha(this);
        if (preview != null) preview.setAlpha(on ? alpha / 100f : 1f);
        if (previewTag != null) previewTag.setText(on ? "变淡后 " + alpha + "%" : "保持不透明");
        if (state != null) {
            state.setText(on ? "闲置 " + sec + " 秒后变淡" : "已关闭");
            state.setTextColor(on ? Ui.FAINT : Ui.SUB);
        }
    }

    private LinearLayout sliderCard(String title, String sub, final int min, final int max,
                                    int value, final int def, final String unit, final Cb cb) {
        LinearLayout card = Ui.card(this);
        LinearLayout head = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        col.addView(s);
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = Ui.text(this, value + unit, 13, Ui.ACCENT, true);
        head.addView(val);
        card.addView(head);

        SeekBar sb = Ui.slider(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, value - min)));
        sb.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int v = min + progress;
                val.setText(v + unit);
                cb.on(v);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.addView(sb, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        barRow.addView(Ui.resetSeek(this, sb, def - min), rlp);
        card.addView(barRow);
        return card;
    }

    private LinearLayout hintCard() {
        LinearLayout card = Ui.card(this);
        TextView t = Ui.text(this, "什么时候不会变淡", 13, Ui.INK, true);
        TextView s = Ui.text(this,
                "面板、定位准星、抓按键、多键录制打开的时候，悬浮球保持不透明，免得调参数时看不见。"
                        + "改完立刻生效，正在运行的悬浮球也会按新参数计时。",
                10, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 4), 0, 0);
        card.addView(t);
        card.addView(s);
        return card;
    }
}
