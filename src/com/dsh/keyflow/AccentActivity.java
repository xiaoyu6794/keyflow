package com.dsh.keyflow;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 按键颜色：拖调色盘选色，全应用的主色跟着变。 */
public class AccentActivity extends ZoomActivity {

    private ColorWheel wheel;
    private View swatch;
    private TextView hex;
    private TextView sample;
    private TextView chip;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(build());
        refresh();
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
        bar.addView(Ui.text(this, "按键颜色", 20, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);

        ScrollView sc = new ScrollView(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, Ui.dp(this, 4), sp, Ui.dp(this, 26));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView intro = Ui.text(this,
                "圈里按住拖到想要的颜色就行，松手即保存。所有按钮、开关、滑杆的主色都会跟着变；暗色模式下会自动提亮一点，保证看得清。",
                10.5f, Ui.FAINT, false);
        intro.setLineSpacing(Ui.dp(this, 3), 1f);
        intro.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 12));
        content.addView(intro);

        LinearLayout card = Ui.card(this);
        wheel = new ColorWheel(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Ui.dp(this, 236), Ui.dp(this, 236));
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        wlp.topMargin = Ui.dp(this, 8);
        wlp.bottomMargin = Ui.dp(this, 8);
        card.addView(wheel, wlp);
        wheel.setOnChange(new ColorWheel.OnChange() {
            @Override public void onChange(int color) {
                Cfg.setInt(AccentActivity.this, "accent", color);
                Ui.applyTheme(AccentActivity.this);
                refresh();
            }
        });
        wheel.setColor(Cfg.accent(this) == 0 ? 0xFF3D5AFE : Cfg.accent(this));
        content.addView(withGap(card));

        LinearLayout pv = Ui.card(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "预览", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        swatch = new View(this);
        head.addView(swatch, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        pv.addView(head);
        sample = Ui.text(this, "保存", 14.5f, 0xFFFFFFFF, true);
        sample.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        slp.topMargin = Ui.dp(this, 12);
        pv.addView(sample, slp);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, 0);
        chip = Ui.text(this, "连点", 12, 0xFFFFFFFF, true);
        chip.setGravity(Gravity.CENTER);
        row.addView(chip, new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1));
        hex = Ui.text(this, "", 11, Ui.FAINT, true);
        hex.setGravity(Gravity.CENTER | Gravity.RIGHT);
        row.addView(hex, new LinearLayout.LayoutParams(0, -2, 1));
        pv.addView(row);
        content.addView(withGap(pv));

        TextView reset = Ui.button(this, "恢复默认", false, 46);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        rlp.topMargin = Ui.dp(this, 14);
        reset.setLayoutParams(rlp);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(AccentActivity.this, "accent", 0);
                Ui.applyTheme(AccentActivity.this);
                wheel.setColor(0xFF3D5AFE);
                refresh();
            }
        });
        content.addView(reset);
        return root;
    }

    private View withGap(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 10);
        v.setLayoutParams(lp);
        return v;
    }

    private void refresh() {
        int c = Ui.ACCENT;
        sample.setBackground(Ui.round(c, 15, this, 0, 0));
        chip.setBackground(Ui.round(c, 12, this, 0, 0));
        swatch.setBackground(Ui.round(c, 8, this, 0, 0));
        hex.setText("#" + String.format("%06X", c & 0xFFFFFF)
                + (Ui.dark ? " 暗色提亮" : ""));
    }
}
