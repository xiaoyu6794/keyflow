package com.keyflow;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.MainActivity;

/* loaded from: classes.dex */
public class IdleDimActivity extends ZoomActivity {
    private View preview;
    private TextView previewTag;
    private TextView state;

    private interface Cb {
        void on(int i);
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        setContentView(build());
    }

    private View build() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.bg(this));
        col.setFitsSystemWindows(true);
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 16.0f), Ui.dp(this, 8.0f));
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.IdleDimActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                IdleDimActivity.this.finish();
            }
        });
        row.addView(ico);
        row.addView(Ui.text(this, "闲置变淡", 20.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        col.addView(row);
        ScrollView scroll = Ui.scroll(this);
        LinearLayout col2 = Ui.col(this);
        int sidePad = Ui.sidePad(this);
        col2.setPadding(sidePad, Ui.dp(this, 4.0f), sidePad, Ui.dp(this, 26.0f));
        scroll.addView(col2, new FrameLayout.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        TextView text = Ui.text(this, "悬浮球一直摆在游戏画面上容易挡视线。静置一段时间后自动调淡，摸一下马上恢复原来的样子。", 10.5f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, Ui.dp(this, 12.0f));
        col2.addView(text);
        col2.addView(withGap(switchCard()));
        col2.addView(withGap(previewCard()));
        col2.addView(withGap(sliderCard("静置多久开始变淡", "最后摸过悬浮球之后，安静这么久才开始变淡", 5, 120, Cfg.idleDimSec(this), 30, " 秒", new Cb() { // from class: com.keyflow.IdleDimActivity.2
            @Override // com.keyflow.IdleDimActivity.Cb
            public void on(int i) {
                Cfg.setInt(IdleDimActivity.this, "idle_dim_s", i);
                IdleDimActivity.this.applyPreview();
                OverlayService.reloadIdleDim();
            }
        })));
        col2.addView(withGap(sliderCard("变淡后的透明度", "数值越小越透；40% 左右既省眼，也还找得到球", 20, 90, Cfg.idleDimAlpha(this), 45, "%", new Cb() { // from class: com.keyflow.IdleDimActivity.3
            @Override // com.keyflow.IdleDimActivity.Cb
            public void on(int i) {
                Cfg.setInt(IdleDimActivity.this, "idle_dim_a", i);
                IdleDimActivity.this.applyPreview();
                OverlayService.reloadIdleDim();
            }
        })));
        col2.addView(hintCard());
        applyPreview();
        return col;
    }

    private View withGap(View view) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        view.setLayoutParams(layoutParams);
        return view;
    }

    private LinearLayout switchCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "闲置自动降低透明度", 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, "关掉后悬浮球一直保持不透明", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r2 = new Switch(this);
        Ui.tintSwitch(r2);
        r2.setChecked(Cfg.idleDimOn(this));
        r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.IdleDimActivity.4
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(IdleDimActivity.this, "idle_dim", z);
                IdleDimActivity.this.applyPreview();
                OverlayService.reloadIdleDim();
            }
        });
        row.addView(r2);
        card.addView(row);
        return card;
    }

    private LinearLayout previewCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, "效果预览", 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.state = Ui.text(this, "", 10.0f, Ui.FAINT, false);
        row.addView(this.state);
        card.addView(row);
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row2.addView(previewCol(null), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row2.addView(previewCol(new MainActivity.BubbleDot(this, 46)), new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(row2);
        return card;
    }

    private LinearLayout previewCol(MainActivity.BubbleDot bubbleDot) {
        LinearLayout col = Ui.col(this);
        col.setGravity(17);
        MainActivity.BubbleDot bubbleDot2 = bubbleDot != null ? bubbleDot : new MainActivity.BubbleDot(this, 46);
        col.addView(bubbleDot2, new LinearLayout.LayoutParams(Ui.dp(this, 46.0f), Ui.dp(this, 46.0f)));
        TextView text = Ui.text(this, bubbleDot == null ? "正常" : "变淡后", 10.0f, Ui.FAINT, false);
        text.setGravity(17);
        text.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        col.addView(text);
        if (bubbleDot != null) {
            this.preview = bubbleDot2;
            this.previewTag = text;
        }
        return col;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyPreview() {
        boolean idleDimOn = Cfg.idleDimOn(this);
        int idleDimSec = Cfg.idleDimSec(this);
        int idleDimAlpha = Cfg.idleDimAlpha(this);
        if (this.preview != null) {
            this.preview.setAlpha(idleDimOn ? idleDimAlpha / 100.0f : 1.0f);
        }
        if (this.previewTag != null) {
            this.previewTag.setText(idleDimOn ? "变淡后 " + idleDimAlpha + "%" : "保持不透明");
        }
        if (this.state != null) {
            this.state.setText(idleDimOn ? "闲置 " + idleDimSec + " 秒后变淡" : "已关闭");
            this.state.setTextColor(idleDimOn ? Ui.FAINT : Ui.SUB);
        }
    }

    private LinearLayout sliderCard(String str, String str2, final int i, int i2, int i3, int i4, final String str3, final Cb cb) {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, str, 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView text2 = Ui.text(this, i3 + str3, 13.0f, Ui.ACCENT, true);
        row.addView(text2);
        card.addView(row);
        SeekBar slider = Ui.slider(this);
        int i5 = i2 - i;
        slider.setMax(i5);
        slider.setProgress(Math.max(0, Math.min(i5, i3 - i)));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.IdleDimActivity.5
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i6, boolean z) {
                int i7 = i + i6;
                text2.setText(i7 + str3);
                cb.on(i7);
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        LinearLayout row2 = Ui.row(this);
        row2.addView(slider, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 30.0f), Ui.dp(this, 30.0f));
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        row2.addView(Ui.resetSeek(this, slider, i4 - i), layoutParams);
        card.addView(row2);
        return card;
    }

    private LinearLayout hintCard() {
        LinearLayout card = Ui.card(this);
        TextView text = Ui.text(this, "什么时候不会变淡", 13.0f, Ui.INK, true);
        TextView text2 = Ui.text(this, "面板、定位准星、抓按键、多键录制打开的时候，悬浮球保持不透明，免得调参数时看不见。改完立刻生效，正在运行的悬浮球也会按新参数计时。", 10.0f, Ui.FAINT, false);
        text2.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text2.setPadding(0, Ui.dp(this, 4.0f), 0, 0);
        card.addView(text);
        card.addView(text2);
        return card;
    }
}
