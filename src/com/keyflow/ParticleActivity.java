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
 *
 * 总开关亮暗共用；颜色/密度/大小/速度/样式/动画亮暗各存一套，
 * 页面上用「编辑模式」分段切换当前在改哪一套（不改系统主题）。
 */
public class ParticleActivity extends ZoomActivity {

    private static final String[] SHAPE_KEYS = {
            ParticleView.SHAPE_DOT, ParticleView.SHAPE_FLAKE, ParticleView.SHAPE_GRAIN,
            ParticleView.SHAPE_FLUFF, ParticleView.SHAPE_FIREWORK };
    private static final String[] SHAPE_LABEL = {"柔圆点", "极简雪花", "雪粒", "柔絮", "烟花"};
    private static final String[] SHAPE_DESC = {
            "径向渐变圆，安静飘落（默认）", "六瓣冰晶，线条柔和不细碎",
            "柔边小椭圆，轻微拉长", "更虚更淡的柔边圆团", "专属上升炸开动画"};
    private static final int[] SHAPE_ICO = {
            Ico.DOT, Ico.FLAKE, Ico.GRAIN, Ico.FLUFF, Ico.FIREWORK };

    private static final String[] ANIM_KEYS = {
            ParticleView.ANIM_SNOW, ParticleView.ANIM_DUST, ParticleView.ANIM_BUBBLE, ParticleView.ANIM_STAR };
    private static final String[] ANIM_LABEL = {"飘雪", "浮尘", "气泡", "星点"};
    private static final String[] ANIM_DESC = {
            "从上到下，左右轻摆，三层景深", "极慢悬浮，几乎不动",
            "从下到上缓慢上升", "原地呼吸闪烁，几乎不位移"};
    private static final int[] ANIM_ICO = { Ico.SNOW, Ico.DUST, Ico.BUBBLE, Ico.STAR };

    private FrameLayout host;
    private LinearLayout content;
    private ParticleView pageLayer;
    private boolean editDark;
    private TextView hexView;
    private TextView followPill;
    private ColorWheel wheelRef;
    private boolean building;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        Ui.sysBars(this);
        editDark = Ui.dark;
        setContentView(buildShell());
        renderContent();
        syncLayer();
    }

    private View buildShell() {
        host = new FrameLayout(this);
        host.setBackground(Ui.bg(this));
        host.setFitsSystemWindows(true);

        LinearLayout root = Ui.col(this);

        LinearLayout topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topBar.addView(back);
        topBar.addView(Ui.text(this, "背景粒子", 20, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        // 应用里现成的亮暗切换控件（和首页右上角同一个）
        ThemeToggleView tt = new ThemeToggleView(this);
        tt.setOnToggleListener(new ThemeToggleView.OnToggleListener() {
            @Override public void onToggleConfirmed(ThemeToggleView v, float rot, float remainDeg,
                                                    long remainMs, float progress) {
                boolean toDark = !Ui.dark;
                Cfg.setBool(ParticleActivity.this, "dark_mode", toDark);
                Ui.dark = toDark;
                recreate();
            }
        });
        topBar.addView(tt, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        root.addView(topBar);

        ScrollView sc = Ui.scroll(this);
        content = Ui.col(this);
        content.setPadding(Ui.sidePad(this), Ui.dp(this, 4), Ui.sidePad(this), Ui.dp(this, 26));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        host.addView(root, new FrameLayout.LayoutParams(-1, -1));
        return host;
    }

    // ================= 内容（随编辑模式整体重建） =================

    private void renderContent() {
        building = true;
        content.removeAllViews();
        final boolean d = editDark;
        String mode = d ? "暗色" : "亮色";
        String other = d ? "亮色" : "暗色";

        // 1. 总开关 + 编辑模式
        LinearLayout card = Ui.card(this);
        LinearLayout onRow = Ui.row(this);
        onRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout onCol = Ui.col(this);
        onCol.addView(Ui.text(this, "显示背景粒子", 13.5f, Ui.INK, true));
        TextView onSub = Ui.text(this, "总开关 · 亮暗共用", 10, Ui.FAINT, false);
        onSub.setPadding(0, Ui.dp(this, 2), 0, 0);
        onCol.addView(onSub);
        onRow.addView(onCol, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(ParticleView.enabled(this));
        onRow.addView(sw);
        card.addView(onRow);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (building) return;
                ParticleView.setEnabled(ParticleActivity.this, on);
                syncLayer();          // 立刻出现 / 立刻消失
            }
        });

        LinearLayout segRow = Ui.row(this);
        segRow.setGravity(Gravity.CENTER_VERTICAL);
        segRow.setPadding(0, Ui.dp(this, 14), 0, 0);
        segRow.addView(Ui.text(this, "编辑模式", 12.5f, Ui.SUB, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout seg = Ui.row(this);
        seg.setBackground(Ui.round(Ui.dark ? 0xFF26262E : 0xFFF1EFF9, 10, this, 0, 0));
        seg.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        seg.addView(segChip("暗色", d));
        seg.addView(segChip("亮色", !d));
        segRow.addView(seg);
        card.addView(segRow);

        TextView hint = Ui.text(this, "当前编辑：" + mode + "模式 · 下方参数只保存到" + mode, 10, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        card.addView(hint);
        content.addView(card);

        // 2. 颜色
        content.addView(Ui.section(this, mode + "粒子颜色"));
        LinearLayout cCard = Ui.card(this);
        LinearLayout cHead = Ui.row(this);
        cHead.setGravity(Gravity.CENTER_VERTICAL);
        boolean follow = ParticleView.color(this, d) == 0;
        cHead.addView(Ui.text(this, "粒子颜色", 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        final TextView pill = Ui.pill(this, follow ? "跟随主题色 · 已开" : "跟随主题色",
                follow ? 0xFFFFFFFF : Ui.SUB,
                follow ? Ui.ACCENT : (Ui.dark ? 0xFF26262E : 0xFFF1EFF9));
        pill.setTextSize(11);
        pill.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        followPill = pill;
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.setColor(ParticleActivity.this, d, 0);
                int c0 = ParticleView.resolveColor(ParticleActivity.this, d);
                if (wheelRef != null) wheelRef.setColor(c0);
                if (hexView != null) hexView.setText(String.format("#%06X", 0xFFFFFF & c0));
                updatePill();
                reloadLayer();
            }
        });
        cHead.addView(pill);
        cCard.addView(cHead);

        final ColorWheel wheel = new ColorWheel(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Ui.dp(this, 208), Ui.dp(this, 208));
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        wlp.topMargin = Ui.dp(this, 10);
        cCard.addView(wheel, wlp);
        int col = ParticleView.resolveColor(this, d);
        wheel.setColor(col);
        wheelRef = wheel;
        hexView = Ui.text(this, String.format("#%06X", 0xFFFFFF & col), 11, Ui.FAINT, true);
        hexView.setGravity(Gravity.CENTER);
        hexView.setPadding(0, Ui.dp(this, 8), 0, 0);
        cCard.addView(hexView);
        wheel.setOnChange(new ColorWheel.OnChange() {
            @Override public void onChange(int color) {
                ParticleView.setColor(ParticleActivity.this, d, color);
                hexView.setText(String.format("#%06X", 0xFFFFFF & color));
                updatePill();
                reloadLayer();
            }
        });
        content.addView(cCard);

        // 3. 密度
        int den = ParticleView.density(this, d);
        content.addView(Ui.section(this, mode + "粒子密度"));
        content.addView(seekCard("粒子密度", den, 0, 100,
                d ? ParticleView.DEF_DENSITY_DARK : ParticleView.DEF_DENSITY_LIGHT,
                "越高越密（6~72 颗）；分远中近三层，小的慢、大的快。", 0));

        // 4. 大小
        int sz = ParticleView.sizeScale(this, d);
        content.addView(Ui.section(this, mode + "粒子大小"));
        content.addView(seekCard("粒子大小", sz, 40, 200,
                d ? 161 : 100,
                "40%~200%，三层一起放大；默认暗色 161%、亮色 100%。", 1));

        // 5. 速度
        int sp = ParticleView.speed(this, d);
        content.addView(Ui.section(this, mode + "粒子速度"));
        content.addView(seekCard("飘落速度", sp, 30, 250,
                100,
                "30%~250%，同时带动左右摆动；默认 100%。", 2));

        // 6. 样式
        content.addView(Ui.section(this, mode + "粒子样式"));
        LinearLayout shapeCard = Ui.card(this);
        String curShape = ParticleView.shape(this, d);
        for (int i = 0; i < SHAPE_KEYS.length; i++) {
            final String k = SHAPE_KEYS[i];
            shapeCard.addView(optionRow(SHAPE_ICO[i], SHAPE_LABEL[i], SHAPE_DESC[i],
                    k.equals(curShape), true, new Runnable() {
                @Override public void run() {
                    ParticleView.setShape(ParticleActivity.this, d, k);
                    renderContent();
                    syncLayer();
                }
            }));
        }
        content.addView(shapeCard);

        // 7. 动画（烟花时置灰）
        boolean fire = ParticleView.isFirework(this, d);
        content.addView(Ui.section(this, mode + "粒子动画"));
        LinearLayout animCard = Ui.card(this);
        String curAnim = ParticleView.anim(this, d);
        for (int i = 0; i < ANIM_KEYS.length; i++) {
            final String k = ANIM_KEYS[i];
            animCard.addView(optionRow(ANIM_ICO[i], ANIM_LABEL[i], ANIM_DESC[i],
                    !fire && k.equals(curAnim), !fire, new Runnable() {
                @Override public void run() {
                    ParticleView.setAnim(ParticleActivity.this, d, k);
                    renderContent();
                    syncLayer();
                }
            }));
        }
        content.addView(animCard);
        if (fire) {
            TextView t = Ui.text(this, "烟花为专属动画，无需选择", 10, 0xFFE8A33C, false);
            t.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), 0);
            content.addView(t);
        }

        // 8. 复制到另一模式
        TextView copy = Ui.button(this, "复制到" + other + "模式", false, 46);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        clp.topMargin = Ui.dp(this, 16);
        copy.setLayoutParams(clp);
        final boolean to = !d;
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.copyTo(ParticleActivity.this, d, to);
                Notif.toast(ParticleActivity.this, "已复制到" + (to ? "暗色" : "亮色") + "模式");
                renderContent();
                syncLayer();
            }
        });
        content.addView(copy);

        // 9. 重置当前模式
        TextView reset = Ui.button(this, "重置" + mode + "模式", true, 46);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        rlp.topMargin = Ui.dp(this, 10);
        reset.setLayoutParams(rlp);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ParticleView.resetMode(ParticleActivity.this, d);
                renderContent();
                syncLayer();
            }
        });
        content.addView(reset);

        building = false;
    }

    private TextView segChip(final String text, boolean on) {
        final boolean isDarkChip = "暗色".equals(text);
        TextView t = Ui.text(this, text, 12, on ? Ui.INK : Ui.FAINT, true);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 28)));
        if (on) {
            t.setBackground(Ui.round(Ui.dark ? 0xFF3A3A46 : Ui.ACCENT, 8, this, 0, 0));
            t.setTextColor(Ui.dark ? 0xFFFFFFFF : 0xFFFFFFFF);
        }
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (editDark == isDarkChip) return;
                editDark = isDarkChip;      // 只切设置页展示，不动系统主题
                renderContent();
                syncLayer();
            }
        });
        return t;
    }

    /** 一块「标题 + 滑条 + 重置 + 说明」卡片。kind: 0 密度 / 1 大小 / 2 速度。 */
    private LinearLayout seekCard(String name, int value, int min, int max, int def,
                                  String foot, final int kind) {
        final boolean d = editDark;
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, name, 13.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        final TextView tv = Ui.text(this, valueText(kind, value), 12, Ui.ACCENT, true);
        row.addView(tv);
        card.addView(row);

        final android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(max - min);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setProgress(Math.max(0, Math.min(max - min, value - min)));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean fromUser) {
                int real = p + min;
                tv.setText(valueText(kind, real));
                if (fromUser) { saveSeek(kind, d, real); reloadLayer(); }
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        barRow.addView(sb, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        TextView reset = Ui.text(this, "↺", 14, Ui.SUB, true);
        reset.setGravity(Gravity.CENTER);
        reset.setBackground(Ui.round(Ui.LAV, 15, this, 0, 0));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveSeek(kind, d, def);
                sb.setProgress(Math.max(0, Math.min(sb.getMax(), def - min)));
                tv.setText(valueText(kind, def));
                reloadLayer();
            }
        });
        barRow.addView(reset, rlp);
        card.addView(barRow);

        TextView f = Ui.text(this, foot, 10, Ui.FAINT, false);
        f.setPadding(0, Ui.dp(this, 4), 0, 0);
        card.addView(f);
        return card;
    }

    private String valueText(int kind, int real) {
        if (kind == 0) return real + "%  ·  " + ParticleView.countFor(real) + " 颗";
        return real + "%";
    }

    private void saveSeek(int kind, boolean dark, int real) {
        if (kind == 0) ParticleView.setDensity(this, dark, real);
        else if (kind == 1) ParticleView.setSizeScale(this, dark, real);
        else ParticleView.setSpeed(this, dark, real);
    }

    private void updatePill() {
        if (followPill == null) return;
        boolean follow = ParticleView.color(this, editDark) == 0;
        followPill.setText(follow ? "跟随主题色 · 已开" : "跟随主题色");
        followPill.setTextColor(follow ? 0xFFFFFFFF : Ui.SUB);
        followPill.setBackground(follow
                ? Ui.accentGrad(this, 9)
                : Ui.round(Ui.dark ? 0xFF26262E : 0xFFF1EFF9, 9, this, 0, 0));
    }

    private void reloadLayer() {
        if (pageLayer != null) pageLayer.reload();
    }

    private LinearLayout optionRow(int ico, String label, String desc,
                                   boolean selected, boolean enabled, final Runnable onPick) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = Ui.dp(this, 6);
        row.setLayoutParams(rlp);
        row.setBackground(Ui.round(selected
                ? (Ui.dark ? 0x22FFFFFF : 0x143F6FE0)
                : (Ui.dark ? 0xFF26262E : 0xFFF1EFF9), 12, this, 0, 0));

        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        boxLp.rightMargin = Ui.dp(this, 12);
        Ico ic = new Ico(this, ico);
        ic.color(selected ? Ui.ACCENT : Ui.SUB);
        row.addView(ic, boxLp);

        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, label, 13, selected ? Ui.INK : Ui.SUB, true));
        TextView dsc = Ui.text(this, desc, 10, Ui.FAINT, false);
        dsc.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(dsc);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        if (selected) {
            Ico check = new Ico(this, Ico.CHECK);
            check.color(Ui.ACCENT);
            row.addView(check, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        }

        if (!enabled) {
            row.setAlpha(0.45f);
        } else {
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { onPick.run(); }
            });
        }
        return row;
    }

    /** 开关/样式变化后，本页那层粒子立刻出现或立刻撤掉。 */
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
}
