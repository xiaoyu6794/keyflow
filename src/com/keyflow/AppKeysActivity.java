package com.keyflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 单个应用下的键位列表。 */
public class AppKeysActivity extends ZoomActivity {
    private static final int REQ_EDIT = 61;
    private String pkg = "";
    private LinearLayout listCol;
    private TextView countView;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        String p = getIntent().getStringExtra("pkg");
        pkg = p == null ? "" : p;
        Ui.sysBars(this);
        setContentView(build());
    }

    @Override protected void onResume() {
        super.onResume();
        fill();
    }

    private View build() {
        // 底色放在外层宿主上，粒子层才能夹在底色和内容之间
        android.widget.FrameLayout host = new android.widget.FrameLayout(this);
        host.setBackground(Ui.bg(this));
        host.setFitsSystemWindows(true);
        LinearLayout root = Ui.col(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.leftMargin = Ui.sidePad(this);
        tlp.rightMargin = Ui.sidePad(this);
        tlp.topMargin = Ui.dp(this, 6);
        root.addView(topBar(), tlp);

        ScrollView sc = Ui.scroll(this);
        sc.setElevation(0);
        sc.setClipToPadding(false);
        listCol = Ui.col(this);
        int side = Ui.sidePad(this);
        listCol.setPadding(side, Ui.dp(this, 4), side, Ui.dp(this, 24));
        sc.addView(listCol, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(bottomBar());
        host.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));
        ParticleView.attach(host);
        return host;
    }

    /** 页头：悬浮卡片，压在滚动内容之上，颜色取应用图标主色的淡染。 */
    private View topBar() {
        LinearLayout card = Ui.col(this);
        // 暗色下不能再刷半透明白，否则整条标题栏在深底上闪一块白；底色跟主题卡片走，只用图标主色轻微染色。
        int base = Ui.dark ? 0xFF1B1B22 : 0xFFFFFFFF;
        int tinted = Ui.blend(Ui.lighten(iconTint(), Ui.dark ? 0.72f : 0.90f), base, Ui.dark ? 0.12f : 0.30f);
        card.setBackground(Ui.round(0xF2000000 | (tinted & 0x00FFFFFF),
                20, this, Ui.dark ? 0x24FFFFFF : 0x40FFFFFF, Ui.dark ? 1 : 0));
        card.setElevation(Ui.dp(this, 12));
        card.setClipChildren(false);
        card.addView(topBarRow());
        return card;
    }

    /** 应用图标主色：跳过黑白灰，取饱和度高的像素平均。 */
    private int iconTint = 0;

    private int iconTint() {
        if (iconTint != 0) return iconTint;
        try {
            android.graphics.drawable.Drawable d = getPackageManager()
                    .getApplicationIcon(pkg == null || pkg.length() == 0 ? getPackageName() : pkg);
            int n = 30;
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(
                    n, n, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, n, n);
            d.draw(cv);
            long r = 0, g = 0, b = 0;
            int cnt = 0;
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    int p = bm.getPixel(x, y);
                    if (((p >>> 24) & 0xFF) < 170) continue;
                    int rr = (p >> 16) & 0xFF, gg = (p >> 8) & 0xFF, bb = p & 0xFF;
                    int mx = Math.max(rr, Math.max(gg, bb));
                    int mn = Math.min(rr, Math.min(gg, bb));
                    if (mx - mn < 30) continue;      // 灰/白/黑不要
                    r += rr;
                    g += gg;
                    b += bb;
                    cnt++;
                }
            }
            if (cnt > 20) iconTint = 0xFF000000 | ((int) (r / cnt) << 16) | ((int) (g / cnt) << 8) | (int) (b / cnt);
        } catch (Throwable ignored) {
        }
        if (iconTint == 0) iconTint = Ui.ACCENT;
        return iconTint;
    }

    private View topBarRow() {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK).color(Ui.INK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);

        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42));
        ilp.leftMargin = Ui.dp(this, 6);
        bar.addView(appIcon(), ilp);

        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 10), 0, 0, 0);
        TextView t = Ui.text(this, label(), 18, Ui.INK, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        countView = Ui.text(this, "", 10.5f, Ui.SUB, false);
        countView.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(t);
        col.addView(countView);
        bar.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        TextView clear = Ui.text(this, "清空", 12, Ui.RED, true);
        clear.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                KfDialog.message(AppKeysActivity.this, false, "清空这个应用的键位？",
                        (pkg.length() == 0 ? "全部应用" : label()) + " 下的键位会全部删除，不可恢复。",
                        "清空", new KfDialog.Action() {
                            @Override public void run() {
                                List<MapItem> all = Cfg.items(AppKeysActivity.this);
                                for (int i = all.size() - 1; i >= 0; i--) {
                                    if (Cfg.inPkg(all.get(i), pkg)) all.remove(i);
                                }
                                Cfg.saveItems(AppKeysActivity.this, all);
                                Cfg.removeKnown(AppKeysActivity.this, pkg);
                                if (MapService.I != null) MapService.I.reload();
                                fill();
                                Notif.toast(AppKeysActivity.this, "已清空");
                            }
                        }, "取消", null);
            }
        });
        bar.addView(clear);
        return bar;
    }

    private View bottomBar() {
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        // 常驻底栏：按钮不再随滚动冒出／消失，也不让列表从半透明按钮底下透出来
        android.graphics.drawable.GradientDrawable fade = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG & 0x00FFFFFF, (Ui.BG & 0x00FFFFFF) | 0xB4000000, Ui.BG});
        box.setBackground(fade);
        TextView add = Ui.button(this, "＋ 添加键位", true, 52);
        add.setTextColor(Ui.ACCENT_DEEP);
        add.setBackground(Ui.ripple(this, Ui.accentGlassBg(this, 26)));
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(AppKeysActivity.this, v, new Intent(AppKeysActivity.this, EditActivity.class)
                        .putExtra("id", -1)
                        .putExtra("pkgs", pkg), REQ_EDIT);
            }
        });
        int sw = getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(Ui.dp(this, 420), sw - Ui.dp(this, 48));
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                w, Ui.dp(this, 54), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = Ui.dp(this, 16);
        box.addView(add, lp);
        box.setPadding(0, 0, 0, Ui.dp(this, 6));
        return box;
    }

    private void fill() {
        if (listCol == null) return;
        SchemeSnapshot.ensure(this, pkg, Cfg.activeLayout(this, pkg));
        listCol.removeAllViews();
        List<MapItem> items = new ArrayList<>();
        for (MapItem m : Cfg.items(this)) {
            if (!targets(m)) continue;
            if (m.kind == MapItem.KIND_WHEEL) continue;
            if (m.kind != MapItem.KIND_KEY || m.dir > 0) continue;
            items.add(m);
        }
        boolean hasWheel = wheelFor() != null;
        int shown = items.size() + (hasWheel ? 1 : 0);
        if (countView != null) {
            countView.setText(shown + " 个键位 · " + (pkg.length() == 0 ? "所有应用" : "只在这个应用")
                    + " · " + Cfg.activeLayout(this, pkg));
        }
        listCol.addView(layoutBar());
        // 下面这一组是「功能」区域：键位码 / 方案热键 / 视野滑动
        listCol.addView(section("功能"));
        listCol.addView(codeCard());
        listCol.addView(hotkeyCard());
        listCol.addView(viewCard());

        listCol.addView(section("键位 " + (shown == 0 ? "" : "· " + shown)));
        listCol.addView(wheelRow());
        if (items.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 26));
            empty.addView(new Ico(this, Ico.KEY).color(0xFFC9C5E2),
                    new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
            TextView t = Ui.text(this, "这个应用还没有键位", 15, Ui.INK, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 10), 0, 0);
            empty.addView(t);
            listCol.addView(empty);
        } else {
            for (MapItem m : items) listCol.addView(mapCard(m));
        }
    }

    private boolean targets(MapItem m) {
        if (!inPkg(m)) return false;
        return inLayout(m);
    }

    private boolean inPkg(MapItem m) {
        if (m.pkgs == null || m.pkgs.trim().length() == 0) return pkg.length() == 0;
        if (pkg.length() == 0) return false;
        for (String s : m.pkgs.split(",")) {
            if (s.trim().equals(pkg)) return true;
        }
        return false;
    }

    private boolean inLayout(MapItem m) {
        String act = Cfg.activeLayout(this, pkg);
        return m.layout == null || m.layout.length() == 0 || m.layout.equals(act);
    }

    private String label() {
        if (pkg.length() == 0) return "全部应用";
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    private View appIcon() {
        if (pkg.length() == 0) {
            TextView tv = Ui.text(this, "全", 17, Ui.onGlass(Ui.ACCENT), true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGlassBg(this, 12));
            return tv;
        }
        try {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return iv;
        } catch (Throwable t) {
            String s = label();
            TextView tv = Ui.text(this, s.length() > 0 ? s.substring(0, 1) : "?", 17, Ui.onGlass(Ui.ACCENT), true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGlassBg(this, 12));
            return tv;
        }
    }

    private int modeColor(int mode) {
        if (mode == MapItem.MODE_TAP) return 0xFF15803D;
        if (mode == MapItem.MODE_REPEAT) return 0xFFA16207;
        return Ui.ACCENT;
    }

    private String dirName(int d) {
        switch (d) {
            case 1: return "上";
            case 2: return "下";
            case 3: return "左";
            case 4: return "右";
            default: return "";
        }
    }

    // ---------------- 多套方案 ----------------

    /** 分组标题：比默认 section 收一点上下留白，让「功能」「键位」和卡片贴得更近。 */
    private TextView section(String s) {
        TextView t = Ui.section(this, s);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) t.getLayoutParams();
        lp.topMargin = Ui.dp(this, 12);
        lp.bottomMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        return t;
    }

    private View layoutBar() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 4);
        card.setLayoutParams(lp);

        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "键位方案", 15, Ui.INK, true));
        TextView hint = Ui.text(this, "长按方案可复制 / 重命名 / 删除", 9.5f, Ui.FAINT, false);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setGravity(Gravity.END);
        head.addView(hint, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(head);

        WrapRow chips = new WrapRow(this);
        chips.setPadding(0, Ui.dp(this, 8), 0, 0);
        final String act = Cfg.activeLayout(this, pkg);
        for (final String name : Cfg.layouts(this, pkg)) {
            boolean on = name.equals(act);
            TextView chip = Ui.pill(this, name, on ? Ui.onGlass(Ui.ACCENT) : (Ui.dark ? 0xFFB9B9C9 : 0xFF4B4B5A),
                    on ? Ui.ACCENT : (Ui.dark ? 0xFF26262E : 0xFFF1EFF9));
            if (on) chip.setBackground(Ui.accentGlassBg(this, 9));
            chip.setTextSize(12);
            chip.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.rightMargin = Ui.dp(this, 6);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (name.equals(act)) return;
                    Cfg.switchLayout(AppKeysActivity.this, pkg, name);
                    fill();
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { layoutMenu(name); return true; }
            });
            chips.addView(chip, clp);
        }
        TextView add = Ui.pill(this, "＋ 新方案", Ui.dark ? 0xFF9FB6FF : 0xFF3F6FE0,
                Ui.dark ? 0xFF1E2740 : 0xFFEAEDFF);
        add.setTextSize(12);
        add.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newLayout(); }
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-2, -2);
        addLp.leftMargin = Ui.dp(this, 6);
        chips.addView(add, addLp);
        card.addView(chips);
        return card;
    }

    private void newLayout() {
        String name = Cfg.nextLayoutName(this, pkg);
        Cfg.addLayout(this, pkg, name);
        Cfg.switchLayout(this, pkg, name);
        fill();
        Notif.toast(this, "已新建「" + name + "」，往里面加键位就行");
    }

    private void copyLayout(String from) {
        String to = Cfg.nextLayoutName(this, pkg);
        int n = Cfg.copyLayout(this, pkg, from, to);
        Cfg.switchLayout(this, pkg, to);
        fill();
        Notif.toast(this, "已复制 " + n + " 个键位到「" + to + "」");
    }

    private void layoutMenu(final String name) {
        final ArrayList<String> ops = new ArrayList<>();
        ops.add("复制到新方案");
        ops.add("重命名");
        ops.add("删除方案");
        KfDialog.items(this, false, "「" + name + "」",
                ops.toArray(new String[ops.size()]), new KfDialog.OnItem() {
                    @Override public void onItem(int i) {
                        String op = ops.get(i);
                        if (op.equals("复制到新方案")) copyLayout(name);
                        else if (op.equals("重命名")) renameLayout(name);
                        else deleteLayout(name);
                    }
                }, "取消");
    }

    private View codeCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 7);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(icoBadge(Ico.CODE, badgeBg(), badgeFg(), 38));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, 0, 0);
        col.addView(Ui.text(this, "键位码", 15, Ui.INK, true));
        TextView sub = Ui.text(this, "备份 / 跨设备迁移当前方案", 10, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        // 重置：红色圆形箭头，不再用文字
        FrameLayout reset = new FrameLayout(this);
        reset.setBackground(Ui.round(Ui.dark ? 0xFF2E1719 : 0xFFFDECEC, 15, this, 0, 0));
        int rs = Ui.dp(this, 16);
        reset.addView(new Ico(this, Ico.RESET).color(Ui.dark ? 0xFFE0878A : 0xFFE5484D),
                new FrameLayout.LayoutParams(rs, rs, Gravity.CENTER));
        reset.setClickable(true);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmResetLayout(); }
        });
        row.addView(reset, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        card.addView(row);
        LinearLayout opts = Ui.row(this);
        opts.setPadding(0, Ui.dp(this, 10), 0, 0);
        TextView gen = greyButton("生成键位码");
        gen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showLayoutCode(Cfg.activeLayout(AppKeysActivity.this, pkg));
            }
        });
        TextView imp = greyButton("导入键位码");
        imp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { importLayoutCode(); }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1);
        ilp.leftMargin = Ui.dp(this, 8);
        opts.addView(gen, glp);
        opts.addView(imp, ilp);
        card.addView(opts);
        return card;
    }

    /** 方案热键：每个方案一条，按下就切过去。 */
    private View hotkeyCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 7);
        card.setLayoutParams(lp);
        final String lay = Cfg.activeLayout(this, pkg);
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(icoBadge(Ico.HOTKEY, badgeBg(), badgeFg(), 38));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);
        // 标题和热键状态放同一行：状态贴右上；没设置=红底，设置了=绿底
        Hotkeys.Hk hk = Hotkeys.get(this, pkg, lay);
        LinearLayout titleRow = Ui.row(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(Ui.text(this, "方案热键", 15, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView cur = Ui.text(this, hk.valid() ? hk.label() : "未设置", 11.5f,
                hk.valid() ? (Ui.dark ? 0xFF7BE0A8 : 0xFF1F7A47) : (Ui.dark ? 0xFFFF9A9C : 0xFFD93C40), true);
        cur.setGravity(Gravity.CENTER);
        cur.setBackground(Ui.round(hk.valid()
                        ? (Ui.dark ? 0xFF17381F : 0xFFE4F6EB)
                        : (Ui.dark ? 0xFF3A1A1C : 0xFFFDE7E8),
                10, this, 0, 0));
        cur.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
        titleRow.addView(cur, new LinearLayout.LayoutParams(-2, -2));
        col.addView(titleRow);
        TextView sub = Ui.text(this, "按下就切到「" + lay + "」，游戏中不用开面板", 10, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(this, 3), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                HotkeySheet.show(AppKeysActivity.this, false, pkg, lay, new Runnable() {
                    @Override public void run() { fill(); }
                });
            }
        });
        return card;
    }

    /** 功能图标：圆角底 + 线条图案，一眼看得出是什么功能，不用文字首字代替。 */
    private View icoBadge(int type, int bg, int fg, int sizeDp) {
        FrameLayout box = new FrameLayout(this);
        box.setBackground(Ui.round(bg, 12, this, 0, 0));
        int inner = Ui.dp(this, sizeDp - 18);
        Ico ico = new Ico(this, type).color(fg);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(inner, inner, Gravity.CENTER);
        box.addView(ico, p);
        box.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, sizeDp), Ui.dp(this, sizeDp)));
        return box;
    }

    private int badgeBg() { return Ui.dark ? 0xFF232838 : 0xFFEDF1FF; }

    private int badgeFg() { return Ui.dark ? 0xFF9FB8FF : 0xFF3F6FE0; }

    private TextView greyButton(String label) {
        int fg = Ui.dark ? 0xFFC7C7D2 : 0xFF55555F;
        int bg = Ui.dark ? 0xFF2C2C34 : 0xFFE7E7EE;
        TextView b = Ui.text(this, label, 14.5f, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.ripple(this, Ui.round(bg, 15, this, 0, 0)));
        b.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 42)));
        b.setClickable(true);
        return b;
    }

    private void confirmResetLayout() {
        final String lay = Cfg.activeLayout(this, pkg);
        if (!SchemeSnapshot.has(this, pkg, lay)) {
            Notif.toast(this, "这个方案还没有可重置的初始键位");
            return;
        }
        KfDialog.message(this, false, "重置方案「" + lay + "」？",
                "将把该方案键位恢复为第一次的键位，当前键位会被覆盖。",
                "重置", new KfDialog.Action() {
                    @Override public void run() {
                        int n = SchemeSnapshot.reset(AppKeysActivity.this, pkg, lay);
                        if (n < 0) { Notif.toast(AppKeysActivity.this, "没有可用的初始键位"); return; }
                        fill();
                        Notif.toast(AppKeysActivity.this, "已重置为第一次键位，共 " + n + " 个");
                    }
                }, "取消", null);
    }

    private void showLayoutCode(final String name) {
        try {
            final String code = LayoutCode.encode(this, pkg, name);
            LayoutCode.copyToClipboard(this, code);
            Notif.toast(this, "键位码已复制");
            KfDialog.message(this, false, "键位码 · " + name, code,
                    "再复制一次", new KfDialog.Action() {
                        @Override public void run() {
                            LayoutCode.copyToClipboard(AppKeysActivity.this, code);
                            Notif.toast(AppKeysActivity.this, "键位码已复制");
                        }
                    }, "关闭", null, 0.5f);
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(this, false, "生成失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable t) {
            KfDialog.message(this, false, "生成失败", "生成键位码失败，请重试", "知道了", null, null, null);
        }
    }

    private void importLayoutCode() {
        KfDialog.codeInput(this, false, "导入键位码",
                "粘贴 KF1- 开头的键位码", "导入", new KfDialog.InputAction() {
                    @Override public void onText(String text) {
                        try {
                            final LayoutCode.Layout decoded = LayoutCode.decode(text);
                            applyImportedCode(decoded);
                        } catch (LayoutCode.CodeException e) {
                            KfDialog.message(AppKeysActivity.this, false, "导入失败",
                                    e.getMessage(), "知道了", null, null, null);
                        } catch (Throwable t) {
                            KfDialog.message(AppKeysActivity.this, false, "导入失败",
                                    "导入键位码失败，请重试", "知道了", null, null, null);
                        }
                    }
                });
    }

    private void applyImportedCode(final LayoutCode.Layout decoded) {
        try {
            String target = Cfg.activeLayout(this, pkg);
            SchemeSnapshot.ensure(this, pkg, target);
            LayoutCode.ImportResult r = LayoutCode.apply(this, pkg, decoded);
            fill();
            Notif.toast(this, "已导入到方案「" + r.layout + "」，共 " + r.count + " 个键位");
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(this, false, "导入失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable t) {
            KfDialog.message(this, false, "导入失败", "导入键位码失败，请重试", "知道了", null, null, null);
        }
    }

    private void renameLayout(final String from) {
        KfDialog.input(this, false, "重命名方案", from, "", "保存", new KfDialog.InputAction() {
            @Override public void onText(String to) {
                if (to.length() == 0 || to.equals(from)) return;
                if (Cfg.layouts(AppKeysActivity.this, pkg).contains(to)) {
                    Notif.toast(AppKeysActivity.this, "已经有同名方案");
                    return;
                }
                Cfg.renameLayout(AppKeysActivity.this, pkg, from, to);
                fill();
            }
        });
    }

    private void deleteLayout(final String name) {
        if (Cfg.layouts(this, pkg).size() <= 1) {
            Notif.toast(this, "只剩这一套方案了，先新建一套再删");
            return;
        }
        KfDialog.message(this, false, "删除方案「" + name + "」？",
                "这一套里的键位会一起删掉，其他方案不受影响。",
                "删除", new KfDialog.Action() {
                    @Override public void run() {
                        int n = Cfg.deleteLayout(AppKeysActivity.this, pkg, name);
                        if (n < 0) {
                            Notif.toast(AppKeysActivity.this, "只剩这一套方案了");
                            return;
                        }
                        Cfg.switchLayout(AppKeysActivity.this, pkg, Cfg.activeLayout(AppKeysActivity.this, pkg));
                        fill();
                        Notif.toast(AppKeysActivity.this, "已删除 " + n + " 个键位");
                    }
                }, "取消", null);
    }

    private View wheelRow() {
        final MapItem w = wheelFor();
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.keyBadge(this, "🕹", 0xFFE5484D, 42, 18));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(Ui.text(this, "摇杆", 15, Ui.INK, true));
        addDeviceTag(titleRow, w);
        col.addView(titleRow);
        LinearLayout subRow = Ui.row(this);
        subRow.setPadding(0, Ui.dp(this, 3), 0, 0);
        if (w == null) {
            subRow.addView(Ui.pill(this, "未设置", Ui.AMBER, Ui.AMBER_BG));
            subRow.addView(Ui.text(this, "  点这里添加摇杆", 10, Ui.AMBER, false));
        } else {
            subRow.addView(Ui.pill(this, "摇杆", 0xFF3F6FE0, 0xFFEAEDFF));
            String where = w.positioned() ? w.x + ", " + w.y : "未定位";
            subRow.addView(Ui.text(this, "  " + where, 10, w.positioned() ? Ui.SUB : Ui.AMBER, false));
        }
        col.addView(subRow);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openWheel(); }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (w != null) askDelete(w);
                return true;
            }
        });
        return card;
    }

    private View antiCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "防干扰", 15, Ui.INK, true));
        TextView s = Ui.text(this, "只对两边已识别的方向键生效：后按的那套接管，直到它全部松开，先按的才恢复响应", 10, Ui.SUB, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(Cfg.antiOn(this));
        Ui.tintSwitch(sw);
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !sw.isChecked();
                sw.setChecked(on);
                Cfg.setBool(AppKeysActivity.this, "anti_dir", on);
            }
        });
        card.addView(row);
        return card;
    }

    private View viewCard() {
        final MapItem v = viewFor();
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 4);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        row.addView(icoBadge(Ico.EYE, Ui.dark ? 0xFF2C2440 : 0xFFF0E9FF,
                Ui.dark ? 0xFFC4A8FF : 0xFF8B5CF6, 42));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        col.addView(Ui.text(this, "视野滑动", 15, Ui.INK, true));
        int ccx = Cfg.viewCx(this), ccy = Cfg.viewCy(this);
        String where = v == null ? "未设置"
                : (v.vinput == 1 ? "鼠标滑动"
                : (ccx >= 0 && ccy >= 0 ? ("圆心 " + ccx + ", " + ccy) : "圆心默认屏幕中心"));
        TextView s = Ui.text(this, where, 10,
                v != null && (v.vinput == 1 || (ccx >= 0 && ccy >= 0)) ? Ui.SUB : Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);

        String mode = v == null ? "点进来设置：先选方向键，再在悬浮球面板定圆心"
                : (v.vinput == 1 ? "鼠标滑动 · 按鼠标移动方向转视角"
                : "键盘滑动 · 按住方向键，越久滑得越远");
        TextView mt = Ui.text(this, mode, 10, Ui.FAINT, false);
        mt.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(mt);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v2) { openView(); }
        });
        return card;
    }

    private MapItem viewFor() {
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_VIEW && targets(m)) return m;
        }
        return null;
    }

    private void openView() {
        MapItem v = viewFor();
        Intent i = new Intent(AppKeysActivity.this, EditActivity.class);
        if (v != null) {
            i.putExtra("id", v.id);
        } else {
            i.putExtra("id", -1);
            i.putExtra("kind", MapItem.KIND_VIEW);
            i.putExtra("pkgs", pkg);
        }
        startActivityForResult(i, REQ_EDIT);
    }

    private void openWheel() {
        MapItem w = wheelFor();
        Intent i = new Intent(AppKeysActivity.this, EditActivity.class);
        if (w != null) {
            i.putExtra("id", w.id);
        } else {
            i.putExtra("id", -1);
            i.putExtra("kind", MapItem.KIND_WHEEL);
            i.putExtra("pkgs", pkg);
        }
        startActivityForResult(i, REQ_EDIT);
    }

    private MapItem wheelFor() {
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_WHEEL && targets(m) && inLayout(m)) return m;
        }
        return null;
    }

    private MapItem dirKey(int d) {
        MapItem w = wheelFor();
        if (w != null && w.dirKey(d) >= 0) {
            MapItem stub = new MapItem();
            stub.keyCode = w.dirKey(d);
            return stub;
        }
        for (MapItem m : Cfg.items(this)) {
            if (m.kind != MapItem.KIND_KEY || m.dir != d) continue;
            if (!inLayout(m)) continue;
            if (pkg.length() == 0) {
                if (m.pkgs == null || m.pkgs.trim().length() == 0) return m;
            } else if (m.matches(pkg)) {
                return m;
            }
        }
        return null;
    }

    private int dirForKey(int code) {
        if (code == android.view.KeyEvent.KEYCODE_W || code == android.view.KeyEvent.KEYCODE_DPAD_UP) return 1;
        if (code == android.view.KeyEvent.KEYCODE_S || code == android.view.KeyEvent.KEYCODE_DPAD_DOWN) return 2;
        if (code == android.view.KeyEvent.KEYCODE_A || code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) return 3;
        if (code == android.view.KeyEvent.KEYCODE_D || code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return 4;
        return 0;
    }

    private void autoTagDirs() {
        MapItem w = wheelFor();
        if (w == null) {
            Notif.toast(this, "先设置摇杆位置");
            return;
        }
        w.ku = KeyEvent.KEYCODE_W;
        w.kd = KeyEvent.KEYCODE_S;
        w.kl = KeyEvent.KEYCODE_A;
        w.kr = KeyEvent.KEYCODE_D;
        Cfg.upsert(this, w);
        // 方向和摇杆页保持一致：键位里没有的 W/A/S/D 自动补上，列表里立刻能看到
        String lay = (w.layout == null || w.layout.length() == 0) ? Cfg.activeLayout(this, pkg) : w.layout;
        int added = Cfg.ensureDirKeys(this, w, w.pkgs, lay);
        if (MapService.I != null) MapService.I.reload();
        Notif.toast(this, added > 0 ? "已识别 W/A/S/D，已补 " + added + " 个键位" : "已识别 W/A/S/D");
        fill();
    }

    private View mapCard(final MapItem m) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        TextView key = Ui.keyBadge(this, m.title(), m.isSwipe() ? 0xFF8B5CF6 : modeColor(m.mode), 44, m.title().length() > 3 ? 12 : 16);
        row.addView(key);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, m.title(), 15, Ui.INK, true);
        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(t);
        addDeviceTag(titleRow, m);
        col.addView(titleRow);
        LinearLayout subRow = Ui.row(this);
        subRow.setPadding(0, Ui.dp(this, 3), 0, 0);
        if (m.isSwipe()) {
            subRow.addView(Ui.pill(this, "滑动", 0xFF8B5CF6, 0xFFF1EBFE));
        } else {
            subRow.addView(Ui.pill(this, Keys.modeName(m.mode),
                    m.mode == MapItem.MODE_HOLD ? 0xFF3F6FE0 : (m.mode == MapItem.MODE_TAP ? 0xFF15803D : 0xFFA16207),
                    m.mode == MapItem.MODE_HOLD ? 0xFFEAEDFF : (m.mode == MapItem.MODE_TAP ? Ui.GREEN_BG : Ui.AMBER_BG)));
        }
        String where = m.positioned() ? m.x + ", " + m.y : "未定位";
        String dirTag = m.dir > 0 ? "方向·" + dirName(m.dir) + " · " : "";
        TextView s = Ui.text(this, "  " + dirTag + where, 10, m.positioned() ? Ui.SUB : Ui.AMBER, false);
        s.setSingleLine(true);
        subRow.addView(s);
        col.addView(subRow);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(AppKeysActivity.this, v, new Intent(AppKeysActivity.this, EditActivity.class)
                        .putExtra("id", m.id), REQ_EDIT);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                askDelete(m);
                return true;
            }
        });
        return card;
    }

    private void addDeviceTag(LinearLayout row, MapItem m) {
        if (m == null) return;
        if (m.kind == MapItem.KIND_KEY || m.kind == MapItem.KIND_WHEEL
                || m.kind == MapItem.KIND_JOY) {
            DeviceLabel.add(row, this, m);
        }
    }

    private void askActions(final MapItem m) {
        final String[] ops = m.isSwipe()
                ? new String[]{"改回普通按键", "删除"}
                : new String[]{"设为滑动按键", "删除"};
        KfDialog.items(this, false, "「" + m.title() + "」", ops, new KfDialog.OnItem() {
            @Override public void onItem(int i) {
                if (i == 0) toggleSwipe(m);
                else askDelete(m);
            }
        }, "取消");
    }

    private void toggleSwipe(MapItem m) {
        if (m.isSwipe()) {
            m.sx = -1;
            m.sy = -1;
            Notif.toast(this, "已改回普通按键");
        } else {
            m.sx = -2;
            m.sy = -2;
            Notif.toast(this, "已设为滑动，去游戏里长按这个键设置起点和终点");
        }
        Cfg.upsert(this, m);
        if (MapService.I != null) MapService.I.reload();
        fill();
    }

    private void askDelete(final MapItem m) {
        KfDialog.message(this, false, "删除「" + m.title() + "」？",
                "只删除这个键位，不影响其他应用。",
                "删除", new KfDialog.Action() {
                    @Override public void run() {
                        Cfg.remove(AppKeysActivity.this, m.id);
                        fill();
                    }
                }, "取消", null);
    }

}
