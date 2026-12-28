package com.keyflow;

import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.keyflow.ColorWheel;

/* loaded from: classes.dex */
public class AccentActivity extends ZoomActivity {
    private TextView chip;
    private TextView hex;
    private TextView sample;
    private View swatch;
    private ColorWheel wheel;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        setContentView(build());
        refresh();
    }

    private View build() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.bg(this));
        col.setFitsSystemWindows(true);
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 16.0f), Ui.dp(this, 8.0f));
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AccentActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AccentActivity.this.finish();
            }
        });
        row.addView(ico);
        row.addView(Ui.text(this, "主题色", 20.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        col.addView(row);
        ScrollView scroll = Ui.scroll(this);
        LinearLayout col2 = Ui.col(this);
        int sidePad = Ui.sidePad(this);
        col2.setPadding(sidePad, Ui.dp(this, 4.0f), sidePad, Ui.dp(this, 26.0f));
        scroll.addView(col2, new FrameLayout.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        TextView text = Ui.text(this, "圈里按住拖到想要的颜色就行，松手即保存。所有按钮、开关、滑杆的主色都会跟着变；暗色模式下会自动提亮一点，保证看得清。", 10.5f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, Ui.dp(this, 12.0f));
        col2.addView(text);
        LinearLayout card = Ui.card(this);
        this.wheel = new ColorWheel(this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 236.0f), Ui.dp(this, 236.0f));
        layoutParams.gravity = 1;
        layoutParams.topMargin = Ui.dp(this, 8.0f);
        layoutParams.bottomMargin = Ui.dp(this, 8.0f);
        card.addView(this.wheel, layoutParams);
        this.wheel.setOnChange(new ColorWheel.OnChange() { // from class: com.keyflow.AccentActivity.2
            @Override // com.keyflow.ColorWheel.OnChange
            public void onChange(int i) {
                Cfg.setInt(AccentActivity.this, "accent", i);
                Ui.applyTheme(AccentActivity.this);
                AccentActivity.this.refresh();
            }
        });
        this.wheel.setColor(Cfg.accent(this) == 0 ? Ui.OVER_ACCENT : Cfg.accent(this));
        col2.addView(withGap(card));
        LinearLayout card2 = Ui.card(this);
        LinearLayout row2 = Ui.row(this);
        row2.addView(Ui.text(this, "预览", 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.swatch = new View(this);
        row2.addView(this.swatch, new LinearLayout.LayoutParams(Ui.dp(this, 22.0f), Ui.dp(this, 22.0f)));
        card2.addView(row2);
        this.sample = Ui.text(this, "保存", 14.5f, -1, true);
        this.sample.setGravity(17);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f));
        layoutParams2.topMargin = Ui.dp(this, 12.0f);
        card2.addView(this.sample, layoutParams2);
        LinearLayout row3 = Ui.row(this);
        row3.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        this.chip = Ui.text(this, "连点", 12.0f, -1, true);
        this.chip.setGravity(17);
        row3.addView(this.chip, new LinearLayout.LayoutParams(0, Ui.dp(this, 34.0f), 1.0f));
        this.hex = Ui.text(this, "", 11.0f, Ui.FAINT, true);
        this.hex.setGravity(21);
        row3.addView(this.hex, new LinearLayout.LayoutParams(0, -2, 1.0f));
        card2.addView(row3);
        col2.addView(withGap(card2));
        TextView button = Ui.button(this, "恢复默认", false, 46);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f));
        layoutParams3.topMargin = Ui.dp(this, 14.0f);
        button.setLayoutParams(layoutParams3);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AccentActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Cfg.setInt(AccentActivity.this, "accent", 0);
                Ui.applyTheme(AccentActivity.this);
                AccentActivity.this.wheel.setColor(Ui.OVER_ACCENT);
                AccentActivity.this.refresh();
            }
        });
        col2.addView(button);
        return col;
    }

    private View withGap(View view) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        view.setLayoutParams(layoutParams);
        return view;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refresh() {
        int i = Ui.ACCENT;
        this.sample.setBackground(Ui.round(i, 15.0f, this, 0, 0.0f));
        this.chip.setBackground(Ui.round(i, 12.0f, this, 0, 0.0f));
        this.swatch.setBackground(Ui.round(i, 8.0f, this, 0, 0.0f));
        this.hex.setText("#" + String.format("%06X", Integer.valueOf(i & 16777215)) + (Ui.dark ? " 暗色提亮" : ""));
    }
}
