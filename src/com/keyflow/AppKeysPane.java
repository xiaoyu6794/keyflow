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
/** 单个应用下的键位列表：可以被 AppKeysActivity 承载，也可以直接铺进 MainActivity 的 overlay。 */
public class AppKeysPane {
    private static final int REQ_EDIT = 61;
    private final Activity act;
    private final android.content.Context c;
    private final String pkg;
    private final Runnable onClose;
    /** 粒子层由谁挂：Activity 路径自己挂；overlay 路径由 HeroOverlay 挂（全窗口只留一份）。 */
    private final boolean ownParticles;
    private View paneView;
    private LinearLayout listCol;
    private ScrollView pageSc;
    private TextView countView;
    /** 续接用的头卡 / 宿主 / 一起淡入淡出的滚动列表与底栏。 */
    private View heroCard;
    private View heroHost;
    private final java.util.List<View> heroFade = new ArrayList<>();

    public AppKeysPane(Activity act, String pkg, Runnable onClose) {
        this(act, pkg, onClose, true);
    }

    public AppKeysPane(Activity act, String pkg, Runnable onClose, boolean ownParticles) {
        this.act = act;
        this.c = act;
        this.pkg = pkg == null ? "" : pkg;
        this.onClose = onClose;
        this.ownParticles = ownParticles;
        this.paneView = build();
        fill();
    }

    /** overlay / Activity 都拿这一个 View 显示。 */
    public View getView() { return paneView; }
    public View heroCard() { return heroCard; }
    public View heroHost() { return heroHost; }
    public java.util.List<View> heroFades() { return heroFade; }

    /** 数据变了（编辑页返回 / 方案切换）就重排列表。 */
    public void refresh() { fill(); }

    /** 关闭：由宿主决定是 finish 还是移除 overlay。 */
    public void close() { if (onClose != null) onClose.run(); }

    private View build() {
        // 底色放在外层宿主上，粒子层才能夹在底色和内容之间
        android.widget.FrameLayout host = new android.widget.FrameLayout(c);
        // overlay 路径：底色和粒子都由 HeroOverlay 的根承担（同一个窗口里只留一份粒子层）
        if (ownParticles) host.setBackground(Ui.bg(c));
        else host.setBackgroundColor(0x00000000);
        heroHost = host;
        host.setFitsSystemWindows(true);
        host.setClipChildren(false);
        LinearLayout root = Ui.col(c);
        root.setClipChildren(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.leftMargin = Ui.sidePad(c);
        tlp.rightMargin = Ui.sidePad(c);
        tlp.topMargin = Ui.dp(c, 6);
        root.addView(topBar(), tlp);

        ScrollView sc = Ui.scroll(c);
        pageSc = sc;
        sc.setElevation(0);
        sc.setClipToPadding(false);
        // 列表到顶/到底继续拉都不再有任何越界反馈，底部按钮容器不受影响
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listCol = Ui.col(c);
        int side = Ui.sidePad(c);
        // 列表铺满整个 body、一直可以滚到底；底部留出按钮的高度，滚到底时最后一张卡刚好被按钮让开
        listCol.setPadding(side, Ui.dp(c, 4), side, Ui.dp(c, 98));
        sc.addView(listCol, new ScrollView.LayoutParams(-1, -2));
        // 叠层：列表占满、按钮容器悬浮在底部。容器背景全透明，不铺任何底板，
        // 所以键位卡从按钮底下穿过去也不会露出黑条/硬切矩形；按钮自己是不透明胶囊。
        android.widget.FrameLayout body = new android.widget.FrameLayout(c);
        body.setClipChildren(false);
        body.addView(sc, new android.widget.FrameLayout.LayoutParams(-1, -1));
        View heroBottom = bottomBar();
        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                -1, -2, Gravity.BOTTOM);
        body.addView(heroBottom, blp);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        // 内容一起淡入淡出（overlay 与 Activity 两条路都用同一套）
        heroFade.add(sc);
        heroFade.add(heroBottom);
        host.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));
        if (ownParticles) ParticleView.attach(host);
        return host;
    }

    /** 页头：悬浮卡片，压在滚动内容之上，颜色取应用图标主色的淡染。 */
    private View topBar() {
        LinearLayout card = Ui.col(c);
        heroCard = card;   // 「续接」：这张头卡就是接力对象，两端 key 必须一致才启用
        // 头卡跟下面的列表卡用同一套玻璃材质：不再刷整块纯白（亮色）或半透明白（暗色），
        // 只用应用图标主色在左上透一抹很淡的彩光，保留一点应用身份。
        android.graphics.drawable.GradientDrawable glow = new android.graphics.drawable.GradientDrawable();
        glow.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.22f, 0.20f);
        glow.setGradientRadius(Ui.dp(c, 230));
        glow.setColors(new int[]{(iconTint() & 0x00FFFFFF) | 0x2E000000, 0x00FFFFFF});
        glow.setCornerRadius(Ui.dp(c, 20));
        card.setBackground(new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{Ui.glass(c, 20), glow}));
        card.setElevation(Ui.dp(c, 12));
        card.setClipChildren(false);
        card.addView(topBarRow());
        return card;
    }

    /** 应用图标主色：跳过黑白灰，取饱和度高的像素平均。 */
    private int iconTint = 0;

    private int iconTint() {
        if (iconTint != 0) return iconTint;
        try {
            android.graphics.drawable.Drawable d = act.getPackageManager()
                    .getApplicationIcon(pkg == null || pkg.length() == 0 ? act.getPackageName() : pkg);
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
        LinearLayout bar = Ui.row(c);
        bar.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 8));
        Ico back = new Ico(c, Ico.BACK).color(Ui.INK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        bar.addView(back);

        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(c, 42), Ui.dp(c, 42));
        ilp.leftMargin = Ui.dp(c, 6);
        bar.addView(appIcon(), ilp);

        LinearLayout col = Ui.col(c);
        col.setPadding(Ui.dp(c, 10), 0, 0, 0);
        TextView t = Ui.text(c, label(), 18, Ui.INK, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        countView = Ui.text(c, "", 10.5f, Ui.SUB, false);
        countView.setPadding(0, Ui.dp(c, 2), 0, 0);
        col.addView(t);
        col.addView(countView);
        bar.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        TextView clear = Ui.text(c, "清空", 12, Ui.RED, true);
        clear.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                KfDialog.message(act, false, "清空这个应用的键位？",
                        (pkg.length() == 0 ? "全部应用" : label()) + " 下的键位会全部删除，不可恢复。",
                        "清空", new KfDialog.Action() {
                            @Override public void run() {
                                List<MapItem> all = Cfg.items(act);
                                for (int i = all.size() - 1; i >= 0; i--) {
                                    if (Cfg.inPkg(all.get(i), pkg)) all.remove(i);
                                }
                                Cfg.saveItems(act, all);
                                Cfg.removeKnown(act, pkg);
                                if (MapService.I != null) MapService.I.reload();
                                fill();
                                Notif.toast(act, "已清空");
                            }
                        }, "取消", null);
            }
        });
        bar.addView(clear);
        return bar;
    }

    private View bottomBar() {
        LinearLayout box = Ui.col(c);
        // 背景透明：这一条不铺任何底色，透出页面自己的星空底（含粒子层）和滚上来的卡片，
        // 没有死黑横条也不会有硬切口。
        box.setBackgroundColor(0x00000000);
        // 上留 14dp：最后一张卡到按钮正好一口呼吸，不贴死
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 14), Ui.dp(c, 20), Ui.dp(c, 20));
        TextView add = Ui.button(c, "＋ 添加键位", true, 52);
        add.setTextColor(Ui.dark ? 0xFFD6E0FF : Ui.ACCENT_DEEP);
        // 不透明蓝灰胶囊 + 轻微亮边（暗色 #2B3548→#303C52），外层只套 ripple
        add.setBackground(Ui.ripple(c, Ui.dockSolid(c, 24)));
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(act, v, new Intent(act, EditActivity.class)
                        .putExtra("id", -1)
                        .putExtra("pkgs", pkg), REQ_EDIT);
            }
        });
        int sw = act.getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(Ui.dp(c, 420), sw - Ui.dp(c, 40));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, Ui.dp(c, 52));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(add, lp);
        return box;
    }

    private void fill() {
        if (listCol == null) return;
        SchemeSnapshot.ensure(c, pkg, Cfg.activeLayout(c, pkg));
        listCol.removeAllViews();
        List<MapItem> items = new ArrayList<>();
        for (MapItem m : Cfg.items(c)) {
            if (!targets(m)) continue;
            if (m.kind == MapItem.KIND_WHEEL) continue;
            if (m.kind != MapItem.KIND_KEY || m.dir > 0) continue;
            items.add(m);
        }
        boolean hasWheel = wheelFor() != null;
        int shown = items.size() + (hasWheel ? 1 : 0);
        if (countView != null) {
            countView.setText(shown + " 个键位 · " + (pkg.length() == 0 ? "所有应用" : "只在这个应用")
                    + " · " + Cfg.activeLayout(c, pkg));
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
            LinearLayout empty = Ui.card(c);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(c, 26), 0, Ui.dp(c, 26));
            empty.addView(new Ico(c, Ico.KEY).color(0xFFC9C5E2),
                    new LinearLayout.LayoutParams(Ui.dp(c, 34), Ui.dp(c, 34)));
            TextView t = Ui.text(c, "这个应用还没有键位", 15, Ui.INK, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(c, 10), 0, 0);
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
        String act = Cfg.activeLayout(c, pkg);
        return m.layout == null || m.layout.length() == 0 || m.layout.equals(act);
    }

    private String label() {
        if (pkg.length() == 0) return "全部应用";
        try {
            android.content.pm.PackageManager pm = act.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    private View appIcon() {
        if (pkg.length() == 0) {
            TextView tv = Ui.text(c, "全", 17, Ui.onGlass(Ui.ACCENT), true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGlassBg(c, 12));
            return tv;
        }
        try {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(act.getPackageManager().getApplicationIcon(pkg));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return iv;
        } catch (Throwable t) {
            String s = label();
            TextView tv = Ui.text(c, s.length() > 0 ? s.substring(0, 1) : "?", 17, Ui.onGlass(Ui.ACCENT), true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGlassBg(c, 12));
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
        TextView t = Ui.section(c, s);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) t.getLayoutParams();
        lp.topMargin = Ui.dp(c, 12);
        lp.bottomMargin = Ui.dp(c, 6);
        t.setLayoutParams(lp);
        return t;
    }

    private View layoutBar() {
        LinearLayout card = Ui.card(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 4);
        card.setLayoutParams(lp);
        layoutCard = card;

        LinearLayout head = Ui.row(c);
        head.addView(Ui.text(c, "键位方案", 15, Ui.INK, true));
        TextView hint = Ui.text(c, "长按方案可复制 / 重命名 / 删除", 9.5f, Ui.FAINT, false);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setGravity(Gravity.END);
        head.addView(hint, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(head);

        WrapRow chips = new WrapRow(c);
        chips.setPadding(0, Ui.dp(c, 8), 0, 0);
        final String cur = Cfg.activeLayout(c, pkg);
        for (final String name : Cfg.layouts(c, pkg)) {
            boolean on = name.equals(cur);
            TextView chip = Ui.pill(c, name, on ? Ui.onGlass(Ui.ACCENT) : (Ui.dark ? 0xFFB9B9C9 : 0xFF4B4B5A),
                    on ? Ui.ACCENT : (Ui.dark ? 0xFF26262E : 0xFFF1EFF9));
            if (on) chip.setBackground(Ui.accentGlassBg(c, 9));
            chip.setTextSize(12);
            chip.setPadding(Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.rightMargin = Ui.dp(c, 6);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (name.equals(cur)) return;
                    Cfg.switchLayout(c, pkg, name);
                    fill();
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { layoutMenu(name); return true; }
            });
            chips.addView(chip, clp);
        }
        TextView add = Ui.pill(c, "＋ 新方案", Ui.dark ? 0xFF9FB6FF : 0xFF3F6FE0,
                Ui.dark ? 0xFF1E2740 : 0xFFEAEDFF);
        add.setTextSize(12);
        add.setPadding(Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newLayout(); }
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-2, -2);
        addLp.leftMargin = Ui.dp(c, 6);
        chips.addView(add, addLp);
        card.addView(chips);
        return card;
    }

    private void newLayout() {
        String name = Cfg.nextLayoutName(c, pkg);
        Cfg.addLayout(c, pkg, name);
        Cfg.switchLayout(c, pkg, name);
        fill();
        Notif.toast(c, "已新建「" + name + "」，往里面加键位就行");
    }

    private void copyLayout(String from) {
        String to = Cfg.nextLayoutName(c, pkg);
        int n = Cfg.copyLayout(c, pkg, from, to);
        Cfg.switchLayout(c, pkg, to);
        fill();
        Notif.toast(c, "已复制 " + n + " 个键位到「" + to + "」");
    }

    private void layoutMenu(final String name) {
        schemeForMenu = name;
        ArrayList<Accordion.Item> its = new ArrayList<>();
        its.add(new Accordion.Item("复制到新方案", "把「" + name + "」整份复制成一个新方案"));
        its.add(new Accordion.Item("重命名", "只改名字，不动里面的键位"));
        if (!Cfg.DEFAULT_LAYOUT.equals(name)) {
            its.add(new Accordion.Item("删除方案", "这个方案下的键位会一起删掉"));
        }
        if (schemeAcc == null) {
            schemeAcc = new Accordion(act, pageSc, "「" + name + "」", "点一项执行", its, -1,
                    new Accordion.OnPick() {
                        @Override public String onPick(int i) {
                            String n = schemeForMenu;
                            if (i == 0) copyLayout(n);
                            else if (i == 1) renameLayout(n);
                            else if (i == 2) deleteLayout(n);
                            return null;
                        }
                    });
            if (layoutCard != null) layoutCard.addView(schemeAcc.view());
            else listCol.addView(schemeAcc.view());
        } else {
            schemeAcc.setItems(its);
            schemeAcc.setTitle("「" + name + "」");
        }
        schemeAcc.expand();
    }

    /** 方案长按菜单：改成在方案条下面原地展开（一次只开一组）。 */
    private Accordion schemeAcc;
    private LinearLayout layoutCard;
    private String schemeForMenu = "";

    private View codeCard() {
        LinearLayout card = Ui.card(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 7);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(icoBadge(Ico.CODE, badgeBg(), badgeFg(), 38));
        LinearLayout col = Ui.col(c);
        col.setPadding(Ui.dp(c, 12), 0, 0, 0);
        col.addView(Ui.text(c, "键位码", 15, Ui.INK, true));
        TextView sub = Ui.text(c, "备份 / 跨设备迁移当前方案", 10, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(c, 2), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        // 重置：红色圆形箭头，不再用文字
        FrameLayout reset = new FrameLayout(c);
        reset.setBackground(Ui.round(Ui.dark ? 0xFF2E1719 : 0xFFFDECEC, 15, c, 0, 0));
        int rs = Ui.dp(c, 16);
        reset.addView(new Ico(c, Ico.RESET).color(Ui.dark ? 0xFFE0878A : 0xFFE5484D),
                new FrameLayout.LayoutParams(rs, rs, Gravity.CENTER));
        reset.setClickable(true);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmResetLayout(); }
        });
        row.addView(reset, new LinearLayout.LayoutParams(Ui.dp(c, 30), Ui.dp(c, 30)));
        card.addView(row);
        LinearLayout opts = Ui.row(c);
        opts.setPadding(0, Ui.dp(c, 10), 0, 0);
        TextView gen = greyButton("生成键位码");
        gen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showLayoutCode(Cfg.activeLayout(act, pkg));
            }
        });
        TextView imp = greyButton("导入键位码");
        imp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { importLayoutCode(); }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1);
        ilp.leftMargin = Ui.dp(c, 8);
        opts.addView(gen, glp);
        opts.addView(imp, ilp);
        card.addView(opts);
        return card;
    }

    /** 方案热键：每个方案一条，按下就切过去。 */
    private View hotkeyCard() {
        LinearLayout card = Ui.card(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 7);
        card.setLayoutParams(lp);
        final String lay = Cfg.activeLayout(c, pkg);
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(icoBadge(Ico.HOTKEY, badgeBg(), badgeFg(), 38));
        LinearLayout col = Ui.col(c);
        col.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 4), 0);
        // 标题和热键状态放同一行：状态贴右上；没设置=红底，设置了=绿底
        Hotkeys.Hk hk = Hotkeys.get(c, pkg, lay);
        LinearLayout titleRow = Ui.row(c);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(Ui.text(c, "方案热键", 15, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView cur = Ui.text(c, hk.valid() ? hk.label() : "未设置", 11.5f,
                hk.valid() ? (Ui.dark ? 0xFF7BE0A8 : 0xFF1F7A47) : (Ui.dark ? 0xFFFF9A9C : 0xFFD93C40), true);
        cur.setGravity(Gravity.CENTER);
        cur.setBackground(Ui.round(hk.valid()
                        ? (Ui.dark ? 0xFF17381F : 0xFFE4F6EB)
                        : (Ui.dark ? 0xFF3A1A1C : 0xFFFDE7E8),
                10, c, 0, 0));
        cur.setPadding(Ui.dp(c, 9), Ui.dp(c, 4), Ui.dp(c, 9), Ui.dp(c, 4));
        titleRow.addView(cur, new LinearLayout.LayoutParams(-2, -2));
        col.addView(titleRow);
        TextView sub = Ui.text(c, "按下就切到「" + lay + "」，游戏中不用开面板", 10, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(c, 3), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                HotkeySheet.show(act, false, pkg, lay, new Runnable() {
                    @Override public void run() { fill(); }
                });
            }
        });
        return card;
    }

    /** 功能图标：圆角底 + 线条图案，一眼看得出是什么功能，不用文字首字代替。 */
    private View icoBadge(int type, int bg, int fg, int sizeDp) {
        FrameLayout box = new FrameLayout(c);
        box.setBackground(Ui.round(bg, 12, c, 0, 0));
        int inner = Ui.dp(c, sizeDp - 18);
        Ico ico = new Ico(c, type).color(fg);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(inner, inner, Gravity.CENTER);
        box.addView(ico, p);
        box.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        return box;
    }

    private int badgeBg() { return Ui.dark ? 0xFF232838 : 0xFFEDF1FF; }

    private int badgeFg() { return Ui.dark ? 0xFF9FB8FF : 0xFF3F6FE0; }

    private TextView greyButton(String label) {
        int fg = Ui.dark ? 0xFFC7C7D2 : 0xFF55555F;
        int bg = Ui.dark ? 0xFF2C2C34 : 0xFFE7E7EE;
        TextView b = Ui.text(c, label, 14.5f, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.ripple(c, Ui.round(bg, 15, c, 0, 0)));
        b.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(c, 42)));
        b.setClickable(true);
        return b;
    }

    private void confirmResetLayout() {
        final String lay = Cfg.activeLayout(c, pkg);
        if (!SchemeSnapshot.has(c, pkg, lay)) {
            Notif.toast(c, "这个方案还没有可重置的初始键位");
            return;
        }
        KfDialog.message(act, false, "重置方案「" + lay + "」？",
                "将把该方案键位恢复为第一次的键位，当前键位会被覆盖。",
                "重置", new KfDialog.Action() {
                    @Override public void run() {
                        int n = SchemeSnapshot.reset(act, pkg, lay);
                        if (n < 0) { Notif.toast(act, "没有可用的初始键位"); return; }
                        fill();
                        Notif.toast(act, "已重置为第一次键位，共 " + n + " 个");
                    }
                }, "取消", null);
    }

    private void showLayoutCode(final String name) {
        try {
            final String code = LayoutCode.encode(c, pkg, name);
            LayoutCode.copyToClipboard(c, code);
            Notif.toast(c, "键位码已复制");
            KfDialog.message(act, false, "键位码 · " + name, code,
                    "再复制一次", new KfDialog.Action() {
                        @Override public void run() {
                            LayoutCode.copyToClipboard(act, code);
                            Notif.toast(act, "键位码已复制");
                        }
                    }, "关闭", null, 0.5f);
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(act, false, "生成失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable t) {
            KfDialog.message(act, false, "生成失败", "生成键位码失败，请重试", "知道了", null, null, null);
        }
    }

    private void importLayoutCode() {
        KfDialog.codeInput(act, false, "导入键位码",
                "粘贴 KF1- 开头的键位码", "导入", new KfDialog.InputAction() {
                    @Override public void onText(String text) {
                        try {
                            final LayoutCode.Layout decoded = LayoutCode.decode(text);
                            applyImportedCode(decoded);
                        } catch (LayoutCode.CodeException e) {
                            KfDialog.message(act, false, "导入失败",
                                    e.getMessage(), "知道了", null, null, null);
                        } catch (Throwable t) {
                            KfDialog.message(act, false, "导入失败",
                                    "导入键位码失败，请重试", "知道了", null, null, null);
                        }
                    }
                });
    }

    private void applyImportedCode(final LayoutCode.Layout decoded) {
        try {
            String target = Cfg.activeLayout(c, pkg);
            SchemeSnapshot.ensure(c, pkg, target);
            LayoutCode.ImportResult r = LayoutCode.apply(c, pkg, decoded);
            fill();
            Notif.toast(c, "已导入到方案「" + r.layout + "」，共 " + r.count + " 个键位");
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(act, false, "导入失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable t) {
            KfDialog.message(act, false, "导入失败", "导入键位码失败，请重试", "知道了", null, null, null);
        }
    }

    private void renameLayout(final String from) {
        KfDialog.input(act, false, "重命名方案", from, "", "保存", new KfDialog.InputAction() {
            @Override public void onText(String to) {
                if (to.length() == 0 || to.equals(from)) return;
                if (Cfg.layouts(act, pkg).contains(to)) {
                    Notif.toast(act, "已经有同名方案");
                    return;
                }
                Cfg.renameLayout(act, pkg, from, to);
                fill();
            }
        });
    }

    private void deleteLayout(final String name) {
        if (Cfg.layouts(c, pkg).size() <= 1) {
            Notif.toast(c, "只剩这一套方案了，先新建一套再删");
            return;
        }
        KfDialog.message(act, false, "删除方案「" + name + "」？",
                "这一套里的键位会一起删掉，其他方案不受影响。",
                "删除", new KfDialog.Action() {
                    @Override public void run() {
                        int n = Cfg.deleteLayout(act, pkg, name);
                        if (n < 0) {
                            Notif.toast(act, "只剩这一套方案了");
                            return;
                        }
                        Cfg.switchLayout(act, pkg, Cfg.activeLayout(act, pkg));
                        fill();
                        Notif.toast(act, "已删除 " + n + " 个键位");
                    }
                }, "取消", null);
    }

    private View wheelRow() {
        final MapItem w = wheelFor();
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(c);
        row.addView(Ui.keyBadge(c, "🕹", 0xFFE5484D, 42, 18));
        LinearLayout col = Ui.col(c);
        col.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 6), 0);
        LinearLayout titleRow = Ui.row(c);
        titleRow.addView(Ui.text(c, "摇杆", 15, Ui.INK, true));
        addDeviceTag(titleRow, w);
        col.addView(titleRow);
        LinearLayout subRow = Ui.row(c);
        subRow.setPadding(0, Ui.dp(c, 3), 0, 0);
        if (w == null) {
            subRow.addView(Ui.pill(c, "未设置", Ui.AMBER, Ui.AMBER_BG));
            subRow.addView(Ui.text(c, "  点这里添加摇杆", 10, Ui.AMBER, false));
        } else {
            subRow.addView(Ui.pill(c, "摇杆", 0xFF3F6FE0, 0xFFEAEDFF));
            String where = w.positioned() ? w.x + ", " + w.y : "未定位";
            subRow.addView(Ui.text(c, "  " + where, 10, w.positioned() ? Ui.SUB : Ui.AMBER, false));
        }
        col.addView(subRow);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(c, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(c, 15), Ui.dp(c, 15)));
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
        LinearLayout card = Ui.card(c);
        LinearLayout row = Ui.row(c);
        LinearLayout col = Ui.col(c);
        col.addView(Ui.text(c, "防干扰", 15, Ui.INK, true));
        TextView s = Ui.text(c, "只对两边已识别的方向键生效：后按的那套接管，直到它全部松开，先按的才恢复响应", 10, Ui.SUB, false);
        s.setPadding(0, Ui.dp(c, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final android.widget.Switch sw = new android.widget.Switch(c);
        sw.setChecked(Cfg.antiOn(c));
        Ui.tintSwitch(sw);
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !sw.isChecked();
                sw.setChecked(on);
                Cfg.setBool(act, "anti_dir", on);
            }
        });
        card.addView(row);
        return card;
    }

    private View viewCard() {
        final MapItem v = viewFor();
        LinearLayout card = Ui.card(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 4);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(c);
        row.addView(icoBadge(Ico.EYE, Ui.dark ? 0xFF2C2440 : 0xFFF0E9FF,
                Ui.dark ? 0xFFC4A8FF : 0xFF8B5CF6, 42));
        LinearLayout col = Ui.col(c);
        col.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 6), 0);
        col.addView(Ui.text(c, "视野滑动", 15, Ui.INK, true));
        int ccx = Cfg.viewCx(c), ccy = Cfg.viewCy(c);
        String where = v == null ? "未设置"
                : (v.vinput == 1 ? "鼠标滑动"
                : (ccx >= 0 && ccy >= 0 ? ("圆心 " + ccx + ", " + ccy) : "圆心默认屏幕中心"));
        TextView s = Ui.text(c, where, 10,
                v != null && (v.vinput == 1 || (ccx >= 0 && ccy >= 0)) ? Ui.SUB : Ui.FAINT, false);
        s.setPadding(0, Ui.dp(c, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(c, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(c, 15), Ui.dp(c, 15)));
        card.addView(row);

        String mode = v == null ? "点进来设置：先选方向键，再在悬浮球面板定圆心"
                : (v.vinput == 1 ? "鼠标滑动 · 按鼠标移动方向转视角"
                : "键盘滑动 · 按住方向键，越久滑得越远");
        TextView mt = Ui.text(c, mode, 10, Ui.FAINT, false);
        mt.setPadding(0, Ui.dp(c, 6), 0, 0);
        card.addView(mt);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v2) { openView(); }
        });
        return card;
    }

    private MapItem viewFor() {
        for (MapItem m : Cfg.items(c)) {
            if (m.kind == MapItem.KIND_VIEW && targets(m)) return m;
        }
        return null;
    }

    private void openView() {
        MapItem v = viewFor();
        Intent i = new Intent(act, EditActivity.class);
        if (v != null) {
            i.putExtra("id", v.id);
        } else {
            i.putExtra("id", -1);
            i.putExtra("kind", MapItem.KIND_VIEW);
            i.putExtra("pkgs", pkg);
        }
        act.startActivityForResult(i, REQ_EDIT);
    }

    private void openWheel() {
        MapItem w = wheelFor();
        Intent i = new Intent(act, EditActivity.class);
        if (w != null) {
            i.putExtra("id", w.id);
        } else {
            i.putExtra("id", -1);
            i.putExtra("kind", MapItem.KIND_WHEEL);
            i.putExtra("pkgs", pkg);
        }
        act.startActivityForResult(i, REQ_EDIT);
    }

    private MapItem wheelFor() {
        for (MapItem m : Cfg.items(c)) {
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
        for (MapItem m : Cfg.items(c)) {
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
            Notif.toast(c, "先设置摇杆位置");
            return;
        }
        w.ku = KeyEvent.KEYCODE_W;
        w.kd = KeyEvent.KEYCODE_S;
        w.kl = KeyEvent.KEYCODE_A;
        w.kr = KeyEvent.KEYCODE_D;
        Cfg.upsert(c, w);
        // 方向和摇杆页保持一致：键位里没有的 W/A/S/D 自动补上，列表里立刻能看到
        String lay = (w.layout == null || w.layout.length() == 0) ? Cfg.activeLayout(c, pkg) : w.layout;
        int added = Cfg.ensureDirKeys(c, w, w.pkgs, lay);
        if (MapService.I != null) MapService.I.reload();
        Notif.toast(c, added > 0 ? "已识别 W/A/S/D，已补 " + added + " 个键位" : "已识别 W/A/S/D");
        fill();
    }

    private View mapCard(final MapItem m) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(c);
        TextView key = Ui.keyBadge(c, m.title(), m.isSwipe() ? 0xFF8B5CF6 : modeColor(m.mode), 44, m.title().length() > 3 ? 12 : 16);
        row.addView(key);
        LinearLayout col = Ui.col(c);
        col.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 6), 0);
        TextView t = Ui.text(c, m.title(), 15, Ui.INK, true);
        LinearLayout titleRow = Ui.row(c);
        titleRow.addView(t);
        addDeviceTag(titleRow, m);
        col.addView(titleRow);
        LinearLayout subRow = Ui.row(c);
        subRow.setPadding(0, Ui.dp(c, 3), 0, 0);
        if (m.isSwipe()) {
            subRow.addView(Ui.pill(c, "滑动", 0xFF8B5CF6, 0xFFF1EBFE));
        } else {
            subRow.addView(Ui.pill(c, Keys.modeName(m.mode),
                    m.mode == MapItem.MODE_HOLD ? 0xFF3F6FE0 : (m.mode == MapItem.MODE_TAP ? 0xFF15803D : 0xFFA16207),
                    m.mode == MapItem.MODE_HOLD ? 0xFFEAEDFF : (m.mode == MapItem.MODE_TAP ? Ui.GREEN_BG : Ui.AMBER_BG)));
        }
        String where = m.positioned() ? m.x + ", " + m.y : "未定位";
        String dirTag = m.dir > 0 ? "方向·" + dirName(m.dir) + " · " : "";
        TextView s = Ui.text(c, "  " + dirTag + where, 10, m.positioned() ? Ui.SUB : Ui.AMBER, false);
        s.setSingleLine(true);
        subRow.addView(s);
        col.addView(subRow);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(c, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(c, 15), Ui.dp(c, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(act, v, new Intent(act, EditActivity.class)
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
            DeviceLabel.add(row, c, m);
        }
    }

    private void askActions(final MapItem m) {
        final String[] ops = m.isSwipe()
                ? new String[]{"改回普通按键", "删除"}
                : new String[]{"设为滑动按键", "删除"};
        KfDialog.items(act, false, "「" + m.title() + "」", ops, new KfDialog.OnItem() {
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
            Notif.toast(c, "已改回普通按键");
        } else {
            m.sx = -2;
            m.sy = -2;
            Notif.toast(c, "已设为滑动，去游戏里长按这个键设置起点和终点");
        }
        Cfg.upsert(c, m);
        if (MapService.I != null) MapService.I.reload();
        fill();
    }

    private void askDelete(final MapItem m) {
        KfDialog.message(act, false, "删除「" + m.title() + "」？",
                "只删除这个键位，不影响其他应用。",
                "删除", new KfDialog.Action() {
                    @Override public void run() {
                        Cfg.remove(act, m.id);
                        fill();
                    }
                }, "取消", null);
    }

}
