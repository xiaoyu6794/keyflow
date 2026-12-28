package com.keyflow;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.keyflow.MapService;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public class SlideActivity extends Activity {
    private static final String[] DIR = {"上", "下", "左", "右"};
    private final TextView[] rows = new TextView[5];
    private TextView tip;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(build());
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private View build() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackground(Ui.bg(this));
        frameLayout.setFitsSystemWindows(true);
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.round(-184549377, 18.0f, this, 872415231, 0.0f));
        col.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f), Ui.dp(this, 14.0f), Ui.dp(this, 12.0f));
        LinearLayout row = Ui.row(this);
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 36.0f), Ui.dp(this, 36.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.SlideActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SlideActivity.this.finish();
            }
        });
        row.addView(ico);
        LinearLayout col2 = Ui.col(this);
        col2.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 2.0f), 0, 0);
        col2.addView(Ui.text(this, "滑动按键", 16.0f, Ui.INK, true));
        this.tip = Ui.text(this, "点一行，再按蓝牙设备上的按键", 10.5f, Ui.SUB, false);
        col2.addView(this.tip);
        row.addView(col2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        col.addView(row);
        for (int i = 1; i <= 4; i++) {
            final int idx = i;
            TextView text = Ui.text(this, "", 13.0f, Ui.INK, true);
            text.setGravity(16);
            text.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f));
            text.setBackground(Ui.round(-790021, 12.0f, this, 587202559, 0.0f));
            text.setClickable(true);
            text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.SlideActivity.2
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    SlideActivity.this.capture(idx);
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = Ui.dp(this, 8.0f);
            col.addView(text, layoutParams);
            this.rows[i] = text;
        }
        TextView text2 = Ui.text(this, "滑动灵敏度", 11.0f, Ui.SUB, true);
        text2.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        col.addView(text2);
        SeekBar slider = Ui.slider(this);
        slider.setMax(22);
        slider.setProgress(Math.max(0, Math.min(22, (speed() - 200) / 100)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.SlideActivity.3
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i2, boolean z) {
                if (z) {
                    SlideActivity.this.setSpeed((i2 * 100) + 200);
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        col.addView(slider);
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(Math.min(Ui.dp(this, 300.0f), (int) (getResources().getDisplayMetrics().widthPixels * 0.42d)), -2, 8388627);
        layoutParams2.leftMargin = Ui.dp(this, 12.0f);
        frameLayout.addView(col, layoutParams2);
        return frameLayout;
    }

    private int dirKeyCode(int i) {
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 0 && mapItem.dir == i) {
                return mapItem.keyCode;
            }
        }
        return 0;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void capture(final int i) {
        int i2 = i - 1;
        this.tip.setText("请按「" + DIR[i2] + "」对应的键…");
        MapService.capture = new MapService.KeyCapture() { // from class: com.keyflow.SlideActivity.4
            @Override // com.keyflow.MapService.KeyCapture
            public void onCaptured(final int i3) {
                SlideActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.SlideActivity.4.1
                    @Override // java.lang.Runnable
                    public void run() {
                        SlideActivity.this.assign(i, i3);
                    }
                });
            }
        };
        Notif.toast(this, "请按蓝牙设备上「" + DIR[i2] + "」那个键");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void assign(int i, int i2) {
        MapItem mapItem;
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (true) {
            if (!it.hasNext()) {
                mapItem = null;
                break;
            }
            mapItem = it.next();
            if (mapItem.kind == 0 && mapItem.dir == i) {
                break;
            }
        }
        if (mapItem == null) {
            mapItem = new MapItem();
            mapItem.id = Cfg.nextId(this);
            mapItem.kind = 0;
            mapItem.dir = i;
        }
        mapItem.keyCode = i2;
        mapItem.mode = 1;
        mapItem.enabled = true;
        if (!mapItem.positioned()) {
            mapItem.x = Math.round(getResources().getDisplayMetrics().widthPixels * 0.5f);
            mapItem.y = Math.round(getResources().getDisplayMetrics().heightPixels * 0.5f);
        }
        Cfg.upsert(this, mapItem);
        ensureView();
        if (MapService.I != null) {
            MapService.I.reload();
        }
        this.tip.setText("点一行，再按蓝牙设备上的按键");
        refresh();
        Notif.toast(this, DIR[i - 1] + " = " + Keys.name(i2));
    }

    private void ensureView() {
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (it.hasNext()) {
            if (it.next().kind == 3) {
                return;
            }
        }
        MapItem mapItem = new MapItem();
        mapItem.id = Cfg.nextId(this);
        mapItem.kind = 3;
        mapItem.x = Math.round(getResources().getDisplayMetrics().widthPixels * 0.55f);
        mapItem.y = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
        mapItem.vdist = 260;
        mapItem.vspeed = speed();
        Cfg.upsert(this, mapItem);
    }

    private int speed() {
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 3) {
                return mapItem.vspeed;
            }
        }
        return 900;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setSpeed(int i) {
        List<MapItem> items = Cfg.items(this);
        boolean z = false;
        for (MapItem mapItem : items) {
            if (mapItem.kind == 3) {
                mapItem.vspeed = i;
                z = true;
            }
        }
        if (z) {
            Cfg.saveItems(this, items);
        }
        Cfg.setInt(this, "slide_speed", i);
        if (MapService.I != null) {
            MapService.I.reload();
        }
    }

    private void refresh() {
        for (int i = 1; i <= 4; i++) {
            if (this.rows[i] != null) {
                int dirKeyCode = dirKeyCode(i);
                this.rows[i].setText(DIR[i - 1] + "\u3000" + (dirKeyCode == 0 ? "未设置（点这里）" : Keys.name(dirKeyCode)));
            }
        }
    }
}
