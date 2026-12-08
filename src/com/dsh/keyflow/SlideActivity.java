package com.dsh.keyflow;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.List;

/** 滑动按键设置：列出这个应用的滑动键位，底部调灵敏度，可以新增。 */
public class SlideActivity extends Activity {
    private LinearLayout listCol;
    private TextView sumView;
    private String pkg = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getIntent() != null) {
            String p = getIntent().getStringExtra("pkg");
            if (p != null) pkg = p;
        }
        setContentView(build());
    }

    @Override protected void onResume() {
        super.onResume();
        fill();
    }

    private View build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);

        LinearLayout col = Ui.col(this);
        int side = Ui.sidePad(this);
        col.setPadding(side, Ui.dp(this, 6), side, Ui.dp(this, 120));

        LinearLayout bar = Ui.row(this);
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        LinearLayout t = Ui.col(this);
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), 0, 0);
        t.addView(Ui.text(this, "滑动按键", 18, Ui.INK, true));
        sumView = Ui.text(this, "", 10.5f, Ui.SUB, false);
        t.addView(sumView);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(bar);

        TextView tip = Ui.text(this, "按住方向键，手指会从圆心朝那个方向滑；超出范围自动从对面继续，用法和鼠标滑动一样。",
                11, Ui.SUB, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        col.addView(tip);

        ScrollView sc = new ScrollView(this);
        sc.setClipToPadding(false);
        listCol = Ui.col(this);
        sc.addView(listCol, new ScrollView.LayoutParams(-1, -2));
        col.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // 底部：灵敏度 + 新增
        LinearLayout box = Ui.col(this);
        box.setBackground(Ui.round(0xF2FFFFFF, 18, this, 0x33FFFFFF, 0));
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 12));

        LinearLayout srow = Ui.row(this);
        srow.addView(Ui.text(this, "滑动灵敏度", 11.5f, Ui.INK, true));
        final TextView val = Ui.text(this, "", 11.5f, Ui.SUB, true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
        vlp.leftMargin = Ui.dp(this, 10);
        srow.addView(val, vlp);
        box.addView(srow);

        final SeekBar sb = Ui.slider(this);
        sb.setMax(22);
        sb.setProgress(Math.max(0, Math.min(22, (slideSpeed() - 200) / 100)));
        val.setText(slideSpeed() + " px/s");
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean fromUser) {
                int v = 200 + p * 100;
                val.setText(v + " px/s");
                if (fromUser) applySpeed(v);
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        box.addView(sb);

        TextView add = Ui.button(this, "＋ 添加滑动按键", true, 46);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        alp.topMargin = Ui.dp(this, 8);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { addSlide(); }
        });
        box.addView(add, alp);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        blp.leftMargin = side;
        blp.rightMargin = side;
        blp.bottomMargin = Ui.dp(this, 14);
        root.addView(box, blp);
        return root;
    }

    /** 灵敏度：取所有滑动键位的平均值，读不到就用默认 900。 */
    private int slideSpeed() {
        List<MapItem> all = Cfg.items(this);
        int n = 0, sum = 0;
        for (MapItem m : all) {
            if (m.kind != MapItem.KIND_VIEW) continue;
            sum += m.vspeed;
            n++;
        }
        return n == 0 ? 900 : Math.max(200, Math.min(2400, sum / n));
    }

    private void applySpeed(int v) {
        List<MapItem> all = Cfg.items(this);
        boolean any = false;
        for (MapItem m : all) {
            if (m.kind != MapItem.KIND_VIEW) continue;
            m.vspeed = v;
            any = true;
        }
        if (any) {
            Cfg.saveItems(this, all);
            if (MapService.I != null) MapService.I.reload();
        }
        Cfg.setInt(this, "slide_speed", v);
    }

    private void addSlide() {
        MapItem m = new MapItem();
        m.id = Cfg.nextId(this);
        m.kind = MapItem.KIND_VIEW;
        m.x = Ui.sidePad(this) + Ui.dp(this, 60);
        m.y = Math.round(getResources().getDisplayMetrics().heightPixels * 0.62f);
        m.vdist = 260;
        m.vspeed = slideSpeed();
        Cfg.upsert(this, m);
        if (MapService.I != null) MapService.I.reload();
        Notif.toast(this, "已新增滑动按键，接下来设置中心和方向");
        startActivity(new Intent(this, EditActivity.class).putExtra("id", m.id)
                .putExtra("pkgs", pkg));
        fill();
    }

    private void fill() {
        if (listCol == null) return;
        listCol.removeAllViews();
        List<MapItem> all = Cfg.items(this);
        int n = 0;
        for (final MapItem m : all) {
            if (m.kind != MapItem.KIND_VIEW) continue;
            n++;
            LinearLayout card = Ui.col(this);
            card.setBackground(Ui.round(0xFFFFFFFF, 18, this, 0x22FFFFFF, 0));
            card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
            card.setClickable(true);
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(SlideActivity.this, EditActivity.class)
                            .putExtra("id", m.id).putExtra("pkgs", pkg));
                }
            });
            LinearLayout r1 = Ui.row(this);
            r1.addView(Ui.keyBadge(this, "滑", Ui.ACCENT, 38, 14));
            LinearLayout info = Ui.col(this);
            info.setPadding(Ui.dp(this, 10), 0, 0, 0);
            info.addView(Ui.text(this, "滑动按键 " + n, 15.5f, Ui.INK, true));
            String sub = m.positioned() ? ("中心 " + m.x + ", " + m.y) : "还没设置中心";
            sub += " · " + (m.vinput == 1 ? "鼠标滑动" : "键盘滑动") + " · " + m.vspeed + " px/s";
            info.addView(Ui.text(this, sub, 11, Ui.SUB, false));
            r1.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(r1);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = Ui.dp(this, 10);
            listCol.addView(card, clp);
        }
        if (n == 0) {
            TextView empty = Ui.text(this, "还没有滑动按键，点下面「＋ 添加滑动按键」新增一个", 12, Ui.SUB, false);
            empty.setPadding(0, Ui.dp(this, 20), 0, 0);
            listCol.addView(empty);
        }
        if (sumView != null) sumView.setText(n + " 个 · 按住方向键从圆心滑出");
    }
}
