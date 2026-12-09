package com.dsh.keyflow;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.List;

/** 滑动按键设置：左侧小窗，按蓝牙键依次配置 上/下/左/右。 */
public class SlideActivity extends Activity {
    private static final String[] DIR = {"上", "下", "左", "右"};
    private final TextView[] rows = new TextView[5];
    private TextView tip;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(build());
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private View build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);

        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(0xF4FFFFFF, 18, this, 0x33FFFFFF, 0));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));

        LinearLayout bar = Ui.row(this);
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        LinearLayout t = Ui.col(this);
        t.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), 0, 0);
        t.addView(Ui.text(this, "滑动按键", 16, Ui.INK, true));
        tip = Ui.text(this, "点一行，再按蓝牙设备上的按键", 10.5f, Ui.SUB, false);
        t.addView(tip);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(bar);

        for (int d = 1; d <= 4; d++) {
            final int dir = d;
            TextView row = Ui.text(this, "", 13, Ui.INK, true);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            row.setBackground(Ui.round(0xFFF3F1FB, 12, this, 0x22FFFFFF, 0));
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { capture(dir); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(this, 8);
            card.addView(row, lp);
            rows[d] = row;
        }

        TextView sp = Ui.text(this, "滑动灵敏度", 11, Ui.SUB, true);
        sp.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(sp);
        final SeekBar sb = Ui.slider(this);
        sb.setMax(22);
        sb.setProgress(Math.max(0, Math.min(22, (speed() - 200) / 100)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean fromUser) {
                if (fromUser) setSpeed(200 + p * 100);
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        card.addView(sb);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                Math.min(Ui.dp(this, 300), (int) (getResources().getDisplayMetrics().widthPixels * 0.42)),
                -2, Gravity.START | Gravity.CENTER_VERTICAL);
        clp.leftMargin = Ui.dp(this, 12);
        root.addView(card, clp);
        return root;
    }

    private int dirKeyCode(int dir) {
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_KEY && m.dir == dir) return m.keyCode;
        }
        return 0;
    }

    private void capture(final int dir) {
        tip.setText("请按「" + DIR[dir - 1] + "」对应的键…");
        MapService.capture = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                runOnUiThread(new Runnable() {
                    @Override public void run() { assign(dir, code); }
                });
            }
        };
        Notif.toast(this, "请按蓝牙设备上「" + DIR[dir - 1] + "」那个键");
    }

    private void assign(int dir, int code) {
        List<MapItem> all = Cfg.items(this);
        MapItem hit = null;
        for (MapItem m : all) {
            if (m.kind == MapItem.KIND_KEY && m.dir == dir) { hit = m; break; }
        }
        if (hit == null) {
            hit = new MapItem();
            hit.id = Cfg.nextId(this);
            hit.kind = MapItem.KIND_KEY;
            hit.dir = dir;
        }
        hit.keyCode = code;
        hit.mode = MapItem.MODE_HOLD;
        hit.enabled = true;
        if (!hit.positioned()) {
            hit.x = Math.round(getResources().getDisplayMetrics().widthPixels * 0.5f);
            hit.y = Math.round(getResources().getDisplayMetrics().heightPixels * 0.5f);
        }
        Cfg.upsert(this, hit);
        ensureView();
        if (MapService.I != null) MapService.I.reload();
        tip.setText("点一行，再按蓝牙设备上的按键");
        refresh();
        Notif.toast(this, DIR[dir - 1] + " = " + Keys.name(code));
    }

    /** 没有视野滑动键位时补一个，方向滑动的圆心就用它。 */
    private void ensureView() {
        for (MapItem m : Cfg.items(this)) if (m.kind == MapItem.KIND_VIEW) return;
        MapItem v = new MapItem();
        v.id = Cfg.nextId(this);
        v.kind = MapItem.KIND_VIEW;
        v.x = Math.round(getResources().getDisplayMetrics().widthPixels * 0.55f);
        v.y = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
        v.vdist = 260;
        v.vspeed = speed();
        Cfg.upsert(this, v);
    }

    private int speed() {
        for (MapItem m : Cfg.items(this)) if (m.kind == MapItem.KIND_VIEW) return m.vspeed;
        return 900;
    }

    private void setSpeed(int v) {
        List<MapItem> all = Cfg.items(this);
        boolean any = false;
        for (MapItem m : all) if (m.kind == MapItem.KIND_VIEW) { m.vspeed = v; any = true; }
        if (any) Cfg.saveItems(this, all);
        Cfg.setInt(this, "slide_speed", v);
        if (MapService.I != null) MapService.I.reload();
    }

    private void refresh() {
        for (int d = 1; d <= 4; d++) {
            if (rows[d] == null) continue;
            int c = dirKeyCode(d);
            rows[d].setText(DIR[d - 1] + "　" + (c == 0 ? "未设置（点这里）" : Keys.name(c)));
        }
    }
}
