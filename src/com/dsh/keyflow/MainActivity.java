package com.dsh.keyflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import rikka.shizuku.Shizuku;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private LinearLayout content;
    private LinearLayout nav;
    private final List<LinearLayout> navItems = new ArrayList<>();
    private final List<Ico> navIcons = new ArrayList<>();
    private final List<TextView> navLabels = new ArrayList<>();
    private int tab = 0;
    private static final int REQ_NOTIF = 41;
    private static final int REQ_APP = 42;
    private static final int REQ_EDIT = 43;
    private static final int REQ_APP_PICK = 44;
    private boolean shizukuBusy = false;
    private boolean shizukuListeners = false;

    private final Shizuku.OnRequestPermissionResultListener shizukuPermissionListener =
            new Shizuku.OnRequestPermissionResultListener() {
                @Override public void onRequestPermissionResult(final int requestCode, final int grantResult) {
                    if (requestCode != ShizukuActivation.REQUEST_CODE) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                                Notif.toast(MainActivity.this, "Shizuku 已授权，正在开启无障碍服务…");
                                enableByShizuku(true);
                            } else {
                                Notif.toast(MainActivity.this, "Shizuku 授权被拒绝");
                            }
                            render();
                        }
                    });
                }
            };

    private final Shizuku.OnBinderReceivedListener shizukuReceivedListener =
            new Shizuku.OnBinderReceivedListener() {
                @Override public void onBinderReceived() {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            render();
                            maybeAutoShizuku();
                        }
                    });
                }
            };

    private final Shizuku.OnBinderDeadListener shizukuDeadListener =
            new Shizuku.OnBinderDeadListener() {
                @Override public void onBinderDead() {
                    runOnUiThread(new Runnable() {
                        @Override public void run() { render(); }
                    });
                }
            };

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        
        tab = lastTab;
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if (b != null) tab = b.getInt("tab", 0);
        setContentView(buildRoot());
        registerShizukuListeners();
        render();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override protected void onStart() {
        super.onStart();
        Life.onStart(this);
    }

    @Override protected void onStop() {
        super.onStop();
        Life.onStop(this);
    }

    @Override protected void onDestroy() {
        if (shizukuListeners) {
            try { Shizuku.removeBinderReceivedListener(shizukuReceivedListener); } catch (Throwable ignored) {}
            try { Shizuku.removeBinderDeadListener(shizukuDeadListener); } catch (Throwable ignored) {}
            try { Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener); } catch (Throwable ignored) {}
            shizukuListeners = false;
        }
        super.onDestroy();
    }


    @Override protected void onResume() {
        super.onResume();
        Zoom.maybeRestore(this);
        if (OverlayService.I == null && Cfg.overlayOn(this)) {
            Cfg.setBool(this, "overlay_on", false);
        }
        if (!a11yOn() && Cfg.sp(this).getBoolean("svc_warn", true) && !warnedOnce) {
            warnedOnce = true;
            Notif.toast(this, Cfg.actShizuku(this)
                    ? "Shizuku 尚未完成激活，键位不会生效"
                    : "无障碍服务没开启，键位不会生效");
        }
        render();
        maybeAutoShizuku();
    }

    private boolean lastOv = false;
    private static boolean warnedOnce = false;
    private final Runnable ovRefresh = new Runnable() {
        @Override public void run() { render(); }
    };

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has) return;
        boolean on = OverlayService.I != null && Cfg.overlayOn(this);
        if (on != lastOv) {
            lastOv = on;
            render();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        final String p = data.getStringExtra(AppPickerActivity.EXTRA_PKGS);
        if (p == null || p.length() == 0) return;
        if (req == REQ_APP_PICK) {
            startActivity(new Intent(this, AppKeysActivity.class).putExtra("pkg", p));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        render();
    }

    private FrameLayout navBox;
    private View navThumb;
    private int navItemW = 0;
    private float navP = 0f;          // 滑块的连续位置，0..2
    private boolean navDragging = false;
    private boolean navMoved = false;
    private float navDownX = 0f;
    private float navStartP = 0f;
    /** 切暗色模式会重建页面，用它把当前标签留住。 */
    private static int lastTab = 0;

    private View buildRoot() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.bg(this));

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        sc.setClipToPadding(false);
        content = Ui.col(this);
        int pad = Ui.sidePad(this);
        content.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 278));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new FrameLayout.LayoutParams(-1, -1));

        NavBar bar = new NavBar(this);
        navBox = bar;
        bar.setClipChildren(false);      // 滑块按下会放大，超出部分要能画出来
        bar.setClipToPadding(false);
        bar.setBackground(Ui.glass(this, 24));
        bar.setElevation(Ui.dp(this, 10));
        navThumb = new View(this);
        navThumb.setBackground(Ui.dark
                ? Ui.round(0x30FFFFFF, 20, this, 0x55FFFFFF, 1)
                : Ui.round(0x66BFC3CC, 20, this, 0x99FFFFFF, 2));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(Ui.dp(this, 80), -1);
        tlp.setMargins(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        bar.addView(navThumb, tlp);
        // 整条导航自己接管触摸：子项不抢，按住才能拖着走
        bar.touch = new NavBar.Touch() {
            @Override public boolean on(android.view.MotionEvent e) {
                int a = e.getActionMasked();
                if (a == android.view.MotionEvent.ACTION_DOWN) {
                    bar.animate().cancel();
                    bar.animate().scaleX(0.93f).scaleY(0.93f).setDuration(170)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.1f)).start();
                } else if (a == android.view.MotionEvent.ACTION_UP
                        || a == android.view.MotionEvent.ACTION_CANCEL) {
                    bar.animate().cancel();
                    bar.animate().scaleX(1f).scaleY(1f).setDuration(340)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(2.8f)).start();
                }
                return navTouch(e);
            }
        };

        nav = Ui.row(this);
        String[] names = {"键位", "悬浮窗", "设置"};
        int[] icons = {Ico.GRID, Ico.TARGET, Ico.SLIDERS};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Ui.dp(this, 3), 0, 0);
            Ico ic = new Ico(this, icons[i]);
            item.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19)));
            TextView tv = Ui.text(this, names[i], 9.5f, Ui.FAINT, false);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, Ui.dp(this, 2), 0, 0);
            item.addView(tv);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { tab = idx; lastTab = idx; render(); }
            });

            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
            navItems.add(item);
            navIcons.add(ic);
            navLabels.add(tv);
        }
        navBox.addView(nav, new FrameLayout.LayoutParams(-1, -1));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int navW = Math.min(Ui.dp(this, 392), screenW - Ui.dp(this, 110));
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(navW, Ui.dp(this, 48),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        nlp.bottomMargin = Ui.dp(this, 16);
        // 只在胶囊底下留一点点渐隐
        View scrim = new View(this);
        android.graphics.drawable.GradientDrawable sg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG & 0x00FFFFFF, Ui.BG});
        scrim.setBackground(sg);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, Ui.dp(this, 44), Gravity.BOTTOM);
        root.addView(scrim, slp);
        root.setClipChildren(false);
        root.addView(navBox, nlp);
        return root;
    }

    private void updateNav() {
        for (int i = 0; i < navItems.size(); i++) {
            boolean on = i == tab;
            navIcons.get(i).color(on ? Ui.ACCENT : 0xFF9C99AF);
            navLabels.get(i).setTextColor(on ? Ui.ACCENT : 0xFF9C99AF);
            navLabels.get(i).setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (navThumb != null && nav != null) {
            nav.post(new Runnable() {
                @Override public void run() {
                    int total = nav.getWidth();
                    if (total <= 0 || navItems.isEmpty()) return;
                    navItemW = total / navItems.size();
                    ViewGroup.LayoutParams lp = navThumb.getLayoutParams();
                    int want = Math.max(1, navItemW - Ui.dp(MainActivity.this, 12));
                    if (lp.width != want) {
                        lp.width = want;
                        navThumb.setLayoutParams(lp);
                    }
                    navP = tab;
                    navThumb.animate().cancel();
                    navThumb.animate().scaleX(1f).scaleY(1f)
                            .translationX(tab * (float) navItemW)
                            .setDuration(240)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f))
                            .start();
                }
            });
        }
    }

    /** 底部导航的触摸：按下只放大，拖动才跟手，松手才挪到目标格子。 */
    private boolean navTouch(android.view.MotionEvent e) {
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                navDragging = false;
                navMoved = false;
                navDownX = e.getX();
                navStartP = navP;
                navThumb.animate().cancel();
                navThumb.animate().scaleX(1.42f).scaleY(1.42f)
                        .setDuration(210)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.7f))
                        .start();
                return true;
            case android.view.MotionEvent.ACTION_MOVE:
                if (!navMoved && Math.abs(e.getX() - navDownX) > Ui.dp(this, 6)) {
                    navMoved = true;
                    navDragging = true;
                }
                if (navDragging) {
                    navThumb.animate().cancel();
                    navThumb.setScaleX(1.42f);
                    navThumb.setScaleY(1.42f);
                    // 相对位移：从按下时的位置跟着手指走，不会瞬移
                    float p = navStartP + (e.getX() - navDownX) / navItemW;
                    p = Math.max(0f, Math.min(navItems.size() - 1, p));
                    navP = p;
                    navThumb.setTranslationX(p * navItemW);
                }
                return true;
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL: {
                int t;
                if (navDragging) {
                    t = Math.round(navP);
                } else {
                    float p = navItemW <= 0 ? 0f : (e.getX() - navItemW / 2f) / navItemW;
                    t = Math.round(Math.max(0f, Math.min(navItems.size() - 1, p)));
                }
                navDragging = false;
                navMoved = false;
                t = Math.max(0, Math.min(navItems.size() - 1, t));
                boolean changed = t != tab;
                tab = t;
                lastTab = t;
                if (changed) render();          // render -> updateNav 会带动画挪过去
                else settleThumb();
                return true;
            }
            default:
                return true;
        }
    }

    /** 底部导航容器：所有触摸都归自己，不派发给子项（否则子项一吃 DOWN 就没法拖动了）。 */
    static class NavBar extends FrameLayout {
        interface Touch { boolean on(android.view.MotionEvent e); }
        Touch touch;
        NavBar(Context c) { super(c); }
        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            if (touch != null) return touch.on(e);
            return super.dispatchTouchEvent(e);
        }
    }

    /** 手指位置换成滑块的 translationX；两端夹住，滑块不会越出导航条。 */
    private float thumbX(float x) {
        if (navItemW <= 0) return 0f;
        float p = (x - navItemW / 2f) / navItemW;
        p = Math.max(0f, Math.min(navItems.size() - 1, p));
        navP = p;
        return p * navItemW;
    }

    /** 松手后回到当前标签，顺便把放大的滑块收回去。 */
    private void settleThumb() {
        if (navThumb == null) return;
        navThumb.animate().cancel();
        navThumb.animate().scaleX(1f).scaleY(1f)
                .translationX(tab * (float) navItemW)
                .setDuration(200)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f))
                .start();
        navP = tab;
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        recreate();
    }

    private void render() {
        if (content == null) return;
        Ui.applyTheme(this);   // 从「按键颜色」回来时立刻换色
        content.removeAllViews();
        if (tab == 0) pageKeys();
        else if (tab == 1) pageOverlay();
        else pageSettings();
        updateNav();
        lastOv = OverlayService.I != null && Cfg.overlayOn(this);
    }

    // ---------------- 键位页 ----------------

    private void pageKeys() {
        pagePad(1400);
        boolean wide = Ui.wide(this);
        LinearLayout left = Ui.col(this);
        LinearLayout right = Ui.col(this);
        if (wide) {
            LinearLayout wrap = Ui.row(this);
            wrap.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1f);
            l2.leftMargin = Ui.dp(this, 16);
            wrap.addView(left, l1);
            wrap.addView(right, l2);
            content.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        } else {
            content.addView(left, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout a = left;
        LinearLayout b = wide ? right : left;

        header(a, "键位", "按住即按住 · 松开即松开");
        boolean a11y = a11yOn();
        boolean ov = Settings.canDrawOverlays(this);
        boolean no = notifOn();
        int missing = (a11y ? 0 : 1) + (ov ? 0 : 1) + (no ? 0 : 1);

        LinearLayout banner = Ui.col(this);
        boolean ready = missing == 0;
        banner.setBackground(Ui.round(ready ? Ui.GREEN_BG : Ui.AMBER_BG, 20, this,
                Ui.dark ? (ready ? 0x332A7F52 : 0x33A0761F) : (ready ? 0xFFC4EBD4 : 0xFFF3DFB8), 1));
        banner.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        LinearLayout brow = Ui.row(this);
        View badge = new View(this);
        badge.setBackground(Ui.round(ready ? Ui.GREEN : Ui.AMBER, 24, this, 0, 0));
        FrameWrap badgeWrap = new FrameWrap(this, badge, new Ico(this, ready ? Ico.CHECK : Ico.INFO).color(Color.WHITE));
        brow.addView(badgeWrap, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout bcol = Ui.col(this);
        bcol.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView bt = Ui.text(this, ready ? "全部就绪" : "还差 " + missing + " 项", 21, Ui.INK, true);
        TextView bs = Ui.text(this, ready ? "激活方式、悬浮窗、通知都开好了" : "点下面的卡片逐项开启", 11, ready ? 0xFF2E7D4E : 0xFF8A6A1F, false);
        bs.setPadding(0, Ui.dp(this, 2), 0, 0);
        bcol.addView(bt);
        bcol.addView(bs);
        brow.addView(bcol, new LinearLayout.LayoutParams(0, -2, 1));
        banner.addView(brow);
        a.addView(banner, new LinearLayout.LayoutParams(-1, -2));

        a.addView(permsCard(a11y, ov, no));
        if (!a11y && !Cfg.actShizuku(this)) a.addView(restrictedHint());

        a.addView(Ui.section(this, "悬浮窗"));
        a.addView(overlayQuickCard());

        List<MapItem> all = Cfg.items(this);
        Map<String, List<MapItem>> groups = new LinkedHashMap<>();
        for (MapItem m : all) {
            if (m.kind == MapItem.KIND_JOY || m.kind == MapItem.KIND_WHEEL || m.kind == MapItem.KIND_VIEW) continue;
            if (m.pkgs == null || m.pkgs.trim().length() == 0) {
                addGroup(groups, "", m);
            } else {
                for (String s : m.pkgs.split(",")) {
                    String p = s.trim();
                    if (p.length() > 0) addGroup(groups, p, m);
                }
            }
        }
        for (String k : Cfg.knownPkgs(this)) {
            if (k.equals(getPackageName())) continue;
            if (!groups.containsKey(k)) groups.put(k, new ArrayList<MapItem>());
        }
        final List<String> order = new ArrayList<>(groups.keySet());
        Collections.sort(order, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                if (a.length() == 0) return 1;
                if (b.length() == 0) return -1;
                return appLabel(a).compareToIgnoreCase(appLabel(b));
            }
        });
        b.addView(Ui.section(this, groups.isEmpty() ? "应用" : "应用 · " + groups.size()));
        if (groups.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 26));
            empty.addView(new Ico(this, Ico.KEY).color(0xFFC9C5E2),
                    new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
            TextView t = Ui.text(this, "还没有键位", 15, Ui.INK, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 10), 0, 0);
            TextView s = Ui.text(this, "在游戏里用悬浮球添加，或点下面选择一个应用", 11, Ui.SUB, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, Ui.dp(this, 3), 0, 0);
            empty.addView(t);
            empty.addView(s);
            b.addView(empty);
        } else {
            for (String p : order) b.addView(appGroupCard(p, groups.get(p)));
        }

        LinearLayout addRow = Ui.row(this);
        TextView addApp = Ui.button(this, "＋ 添加键位", true, 52);
        addApp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(MainActivity.this, v,
                        new Intent(MainActivity.this, AppPickerActivity.class).putExtra("single", true),
                        REQ_APP_PICK);
            }
        });
        addRow.addView(addApp, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = Ui.dp(this, 14);
        b.addView(addRow, alp);

        TextView tip = Ui.text(this, "仅限单机或自用，联机竞技有封号风险", 10.5f, Ui.RED, false);
        tip.setPadding(0, Ui.dp(this, 14), 0, 0);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        b.addView(tip);
    }


    private void addGroup(Map<String, List<MapItem>> g, String pkg, MapItem m) {
        List<MapItem> list = g.get(pkg);
        if (list == null) {
            list = new ArrayList<>();
            g.put(pkg, list);
        }
        list.add(m);
    }

    private View appGroupCard(final String pkg, final List<MapItem> all) {
        List<MapItem> list = new ArrayList<>();
        for (MapItem m : all) if (Cfg.active(m, this, pkg)) list.add(m);
        List<String> layers = Cfg.layouts(this, pkg);
        String actLayout = Cfg.activeLayout(this, pkg);
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        row.addView(appIcon(pkg), new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, pkg.length() == 0 ? "全部应用" : appLabel(pkg), 15, Ui.INK, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        TextView s = Ui.text(this, (list.isEmpty() ? "「" + actLayout + "」还是空的"
                : list.size() + " 个键位") + (layers.size() > 1 ? " · " + layers.size() + " 套方案" : ""),
                10.5f, Ui.SUB, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        LinearLayout chips = Ui.row(this);
        chips.setPadding(0, Ui.dp(this, 6), 0, 0);
        int max = Math.min(6, list.size());
        for (int i = 0; i < max; i++) {
            String label = list.get(i).title();
            if (label.length() > 3) label = label.substring(0, 3);
            TextView chip = Ui.pill(this, label, 0xFF4B4B5A, 0xFFF1EFF9);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.rightMargin = Ui.dp(this, 5);
            chips.addView(chip, clp);
        }
        if (list.size() > max) {
            chips.addView(Ui.pill(this, "+" + (list.size() - max), 0xFF4B4B5A, 0xFFF1EFF9));
        }
        col.addView(t);
        col.addView(s);
        col.addView(chips);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v,
                        new Intent(MainActivity.this, AppKeysActivity.class).putExtra("pkg", pkg));
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("删除「" + (pkg.length() == 0 ? "全部应用" : appLabel(pkg)) + "」的所有键位？")
                        .setMessage("只删这个应用下的键位，其他应用不受影响。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                List<MapItem> all = Cfg.items(MainActivity.this);
                                for (int i = all.size() - 1; i >= 0; i--) {
                                    if (Cfg.inPkg(all.get(i), pkg)) all.remove(i);
                                }
                                Cfg.saveItems(MainActivity.this, all);
                                Cfg.removeKnown(MainActivity.this, pkg);
                                if (MapService.I != null) MapService.I.reload();
                                render();
                            }
                        })
                        .show();
                return true;
            }
        });
        return card;
    }

    private View appIcon(String pkg) {
        if (pkg.length() == 0) {
            TextView tv = Ui.text(this, "全", 17, Color.WHITE, true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGrad(this, 12));
            return tv;
        }
        try {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return iv;
        } catch (Throwable t) {
            String s = appLabel(pkg);
            TextView tv = Ui.text(this, s.length() > 0 ? s.substring(0, 1) : "?", 17, Color.WHITE, true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGrad(this, 12));
            return tv;
        }
    }
    private String appLabel(String pkg) {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    /** 大屏时按最大宽度留白，手机沿用原来的居中列。 */
    private void pagePad(int maxDp) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int pad;
        if (Ui.wide(this)) {
            pad = Math.max(Ui.dp(this, 20), (sw - Ui.dp(this, maxDp)) / 2);
        } else {
            pad = Ui.sidePad(this);
        }
        content.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 110));
    }

    private void header(LinearLayout into, String title, String sub) {
        TextView t = Ui.text(this, title, 34, Ui.INK, true);
        t.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        into.addView(t);
        LinearLayout tag = Ui.row(this);
        tag.setBackground(Ui.round(Ui.dark ? 0xFF2A2A33 : 0xFFFFFFFF, 7, this, 0, 0));
        TextView s = Ui.text(this, sub, 10.5f, 0xFF6C6A86, true);
        s.setLetterSpacing(0.03f);
        s.setPadding(Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3));
        tag.addView(s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Ui.dp(this, 2);
        lp.bottomMargin = Ui.dp(this, 18);
        into.addView(tag, lp);
    }

    private void registerShizukuListeners() {
        if (shizukuListeners) return;
        try {
            Shizuku.addBinderReceivedListenerSticky(shizukuReceivedListener);
            Shizuku.addBinderDeadListener(shizukuDeadListener);
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener);
            shizukuListeners = true;
        } catch (Throwable ignored) {}
    }

    private String activationSubtitle(boolean a11y) {
        if (Cfg.actShizuku(this)) {
            if (a11y) return "Shizuku · 已自动开启无障碍服务";
            ShizukuActivation.State st = ShizukuActivation.state(this);
            if (st == ShizukuActivation.State.NOT_INSTALLED) return "Shizuku 未安装，点此查看安装方法";
            if (st == ShizukuActivation.State.NOT_RUNNING) return "Shizuku 未运行，点此查看启动方法";
            if (st == ShizukuActivation.State.NO_PERMISSION) return "Shizuku 待授权，点此授权";
            return shizukuBusy ? "Shizuku 激活中…" : "Shizuku 已就绪，点此自动开启无障碍";
        }
        return a11y ? "无障碍 · 已开启，按键会被拦截" : "无障碍 · 未开启，点此去开启";
    }

    private void showActivationDialog() {
        String[] items = {"Shizuku（自动开启无障碍）", "无障碍（去系统设置手动开启）"};
        final int[] selected = {Cfg.actShizuku(this) ? 0 : 1};
        new AlertDialog.Builder(this)
                .setTitle("激活方式")
                .setMessage("先选一种方式，再点「下一步」。\n\n"
                        + "Shizuku：需要先安装并启动 Shizuku；授权后键流会自动把无障碍服务打开。\n"
                        + "无障碍：跳到系统无障碍设置，手动开启键流。")
                .setSingleChoiceItems(items, selected[0],
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                selected[0] = which;
                            }
                        })
                .setPositiveButton("下一步", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (selected[0] == 0) chooseShizuku();
                        else chooseA11y();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void chooseA11y() {
        Cfg.setString(this, "act_mode", Cfg.ACT_A11Y);
        openA11ySettings();
        render();
    }

    private void openA11ySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Notif.toast(this, "在列表里找到「键流」并打开");
        } catch (Throwable t) {
            Notif.toast(this, "打不开设置页");
        }
    }

    private void chooseShizuku() {
        Cfg.setString(this, "act_mode", Cfg.ACT_SHIZUKU);
        render();
        if (a11yOn()) {
            Notif.toast(this, "无障碍服务已经开启，无需再次激活");
            return;
        }
        ShizukuActivation.State st = ShizukuActivation.state(this);
        if (st == ShizukuActivation.State.READY) {
            enableByShizuku(true);
        } else if (st == ShizukuActivation.State.NOT_INSTALLED) {
            showShizukuGuide(false);
        } else if (st == ShizukuActivation.State.NOT_RUNNING) {
            showShizukuGuide(true);
        } else {
            showShizukuPermissionGuide();
        }
    }

    private void showShizukuPermissionGuide() {
        new AlertDialog.Builder(this)
                .setTitle("下一步：允许键流使用 Shizuku")
                .setMessage("点「请求授权」后，Shizuku 会弹出确认框。请选择「始终允许」，然后回到键流；键流会自动开启无障碍服务。")
                .setPositiveButton("请求授权", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        try {
                            Shizuku.requestPermission(ShizukuActivation.REQUEST_CODE);
                            Notif.toast(MainActivity.this, "请在 Shizuku 弹窗里选择「始终允许」");
                        } catch (Throwable t) {
                            Notif.toast(MainActivity.this, "Shizuku 版本过旧，请更新到最新版");
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showShizukuGuide(final boolean installed) {
        new AlertDialog.Builder(this)
                .setTitle(installed ? "Shizuku 还没启动" : "需要先安装 Shizuku")
                .setMessage(installed
                        ? "请先打开 Shizuku，用无线调试或电脑 ADB 启动它，再回到这里选择「Shizuku」。重启手机后 Shizuku 需要重新启动。\n\n如果 Shizuku 的「应用管理」里没有键流，退出应用管理再进一次；还不行就彻底停止 Shizuku 服务再重新启动。"
                        : "Shizuku 可以让键流免 Root 自动开启无障碍服务。安装并启动 Shizuku 后，回到这里选择「Shizuku」即可。")
                .setPositiveButton(installed ? "打开 Shizuku" : "去下载", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (installed) ShizukuActivation.openShizuku(MainActivity.this);
                        else ShizukuActivation.openDownload(MainActivity.this);
                    }
                })
                .setNeutralButton("查看教程", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://shizuku.rikka.app/guide/setup/")));
                        } catch (Throwable ignored) {}
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void enableByShizuku(final boolean userInitiated) {
        if (shizukuBusy) return;
        if (a11yOn()) {
            if (userInitiated) Notif.toast(this, "无障碍服务已经开启");
            return;
        }
        shizukuBusy = true;
        if (userInitiated) Notif.toast(this, "正在通过 Shizuku 激活…");
        final Context app = getApplicationContext();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                // 等 Shizuku 的授权结果/确认页完全收尾，再调用 shell，避免和权限回调抢在一起
                try { Thread.sleep(600); } catch (InterruptedException ignored) {}
                if (!Cfg.actShizuku(app)) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            shizukuBusy = false;
                            render();
                        }
                    });
                    return;
                }
                final String err = ShizukuActivation.enableAccessibility(app);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        shizukuBusy = false;
                        if (err == null) {
                            Notif.toast(MainActivity.this, "已通过 Shizuku 开启无障碍服务");
                            Diag.add("Shizuku 激活成功");
                        } else {
                            Notif.toast(MainActivity.this, "Shizuku 激活失败：" + err);
                            Diag.add("Shizuku 激活失败: " + err);
                            showShizukuFailure(err);
                        }
                        render();
                        if (content != null) {
                            content.postDelayed(new Runnable() {
                                @Override public void run() { render(); }
                            }, 900);
                        }
                    }
                });
            }
        }, "kf-shizuku");
        t.setDaemon(true);
        t.start();
    }

    private void showShizukuFailure(String err) {
        new AlertDialog.Builder(this)
                .setTitle("Shizuku 激活失败")
                .setMessage("没有开启无障碍服务。\n\n" + err
                        + "\n\n可以重试；如果 Shizuku 总是自己退出，请先在 Shizuku 里确认服务已启动、键流已授权。")
                .setPositiveButton("重试", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        enableByShizuku(true);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void maybeAutoShizuku() {
        if (!Cfg.actShizuku(this) || a11yOn() || shizukuBusy) return;
        if (ShizukuActivation.state(this) != ShizukuActivation.State.READY) return;
        enableByShizuku(false);
    }

    private View permsCard(boolean a11y, boolean ov, boolean no) {
        LinearLayout card = Ui.card(this);
        card.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 12);
        card.setLayoutParams(lp);
        card.addView(permRow(Ico.SHIELD, "激活方式", activationSubtitle(a11y),
                a11y, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showActivationDialog();
                    }
                }));
        card.addView(divider());
        card.addView(permRow(Ico.LAYERS, "悬浮窗", ov ? "已授权 · 可以在游戏里显示" : "未授权，定位球显示不出来",
                ov, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { startActivity(Notif.overlayPermissionIntent(MainActivity.this)); }
                        catch (Throwable t) { Notif.toast(MainActivity.this, "打不开授权页"); }
                    }
                }));
        card.addView(divider());
        card.addView(permRow(Ico.BELL, "通知", no ? "已开启 · 常驻通知可见" : "未开启，后台容易被杀",
                no, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (Build.VERSION.SDK_INT >= 33 && !notifOn()) {
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                        } else {
                            try {
                                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                                startActivity(i);
                            } catch (Throwable t) {
                                Notif.guideA11y(MainActivity.this);
                            }
                        }
                    }
                }));
        return card;
    }

    private View permRow(int icon, String title, String sub, boolean ok, View.OnClickListener click) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
        Ico ic = new Ico(this, icon).color(0xFF5B55D6);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.round(Ui.LAV, 11, this, 0, 0));
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19)));
        row.addView(box, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, title, 13.5f, Ui.INK, true);
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(t);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(Ui.pill(this, ok ? "就绪" : "去开启", ok ? Ui.GREEN : Ui.AMBER,
                ok ? Ui.GREEN_BG : Ui.AMBER_BG));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14));
        alp.leftMargin = Ui.dp(this, 6);
        row.addView(arrow, alp);
        row.setOnClickListener(click);
        return row;
    }

    private View restrictedHint() {
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.round(0xFFFFF8EA, 16, this, 0xFFF0DFBC, 1));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 11), Ui.dp(this, 14), Ui.dp(this, 11));
        TextView t = Ui.text(this, "打不开无障碍？", 12.5f, 0xFF7A5A12, true);
        TextView s = Ui.text(this, "Android 13+ 会拦侧载应用的「受限制的设置」：点这里打开应用信息 → 右上角 ⋮ → 允许受限制的设置，再回无障碍服务里打开键流。", 10.5f, 0xFF8A6A1F, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        card.addView(t);
        card.addView(s);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                } catch (Throwable ignored) {}
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(lp);
        return card;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(Ui.dark ? 0x14FFFFFF : 0xFFF0EEF8);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    private View overlayQuickCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        BubbleDot dot = new BubbleDot(this, 46);
        row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        TextView t = Ui.text(this, "悬浮定位球", 14.5f, Ui.INK, true);
        TextView s = Ui.text(this, "在其他应用上点一下就能定位", 10.5f, Ui.SUB, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(t);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(Cfg.overlayOn(this) && Settings.canDrawOverlays(this));
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                if (checked) {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        b.setChecked(false);
                        Notif.toast(MainActivity.this, "先给悬浮窗权限");
                        try { startActivity(Notif.overlayPermissionIntent(MainActivity.this)); } catch (Throwable ignored) {}
                        return;
                    }
                    OverlayService.start(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", true);
                } else {
                    OverlayService.stop(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", false);
                }
                content.postDelayed(new Runnable() {
                    @Override public void run() { render(); }
                }, 450);
            }
        });
        row.addView(sw);
        card.addView(row);
        return card;
    }

    private View mapCard(final MapItem m) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        boolean joy = m.kind == MapItem.KIND_JOY;
        TextView key = joy ? Ui.keyBadge(this, "摇", Ui.ACCENT, 44, 16)
                : Ui.keyBadge(this, m.title(), modeColor(m.mode), 44, m.title().length() > 3 ? 12 : 16);
        row.addView(key);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, joy ? "触摸摇杆" : m.title(), 15, Ui.INK, true);
        LinearLayout subRow = Ui.row(this);
        subRow.setPadding(0, Ui.dp(this, 3), 0, 0);
        if (joy) {
            subRow.addView(Ui.pill(this, "滑动", 0xFF3F6FE0, 0xFFEAEDFF));
        } else {
            subRow.addView(Ui.pill(this, Keys.modeName(m.mode),
                    m.mode == MapItem.MODE_HOLD ? 0xFF3F6FE0 : (m.mode == MapItem.MODE_TAP ? 0xFF15803D : 0xFFA16207),
                    m.mode == MapItem.MODE_HOLD ? 0xFFEAEDFF : (m.mode == MapItem.MODE_TAP ? Ui.GREEN_BG : Ui.AMBER_BG)));
        }
        String where = m.positioned() ? m.x + ", " + m.y : "未定位";
        String dirTag = m.dir > 0 ? "方向·" + dirName(m.dir) + " · " : "";
        String info = joy ? ("半径 " + m.radius + " · " + where) : (dirTag + where);
        TextView s = Ui.text(this, "  " + info + " · " + targetText(m), 10, m.positioned() ? Ui.SUB : Ui.AMBER, false);
        s.setSingleLine(true);
        subRow.addView(s);
        col.addView(t);
        col.addView(subRow);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(MainActivity.this, v, new Intent(MainActivity.this, EditActivity.class)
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

    private String targetText(MapItem m) {
        if (m.pkgCount() == 0) return "全部应用";
        String first = m.pkgs.split(",")[0].trim();
        String name = appLabel(first);
        return m.pkgCount() > 1 ? name + " 等 " + m.pkgCount() + " 个" : name;
    }

    private int modeColor(int mode) {
        if (mode == MapItem.MODE_TAP) return Ui.GREEN;
        if (mode == MapItem.MODE_REPEAT) return 0xFFF59E0B;
        return Ui.ACCENT;
    }

    private void askDelete(final MapItem m) {
        new AlertDialog.Builder(this)
                .setTitle("删除「" + m.title() + "」？")
                .setMessage("删除后这个按键就不会再映射了。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Cfg.remove(MainActivity.this, m.id);
                        if (MapService.I != null) MapService.I.reload();
                        render();
                    }
                }).show();
    }

    // ---------------- 悬浮窗页 ----------------

    private void pageOverlay() {
        pagePad(900);
        header(content, "悬浮窗", "在游戏里所见即所得地定位");

        LinearLayout hero = Ui.card(this);
        LinearLayout top = Ui.row(this);
        BubbleDot dot = new BubbleDot(this, 62);
        top.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 62)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView t = Ui.text(this, "悬浮定位球", 17, Ui.INK, true);
        TextView s = Ui.text(this, "开着它，切到游戏点一下就能定位或添加键位", 10.5f, Ui.SUB, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        col.addView(t);
        col.addView(s);
        top.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        hero.addView(top);

        final android.widget.Switch ovSw = new android.widget.Switch(this);
        Ui.tintSwitch(ovSw);
        ovSw.setChecked(Cfg.overlayOn(this) && OverlayService.I != null);
        top.addView(ovSw, new LinearLayout.LayoutParams(-2, -2));
        ovSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (on) {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        b.setChecked(false);
                        Notif.toast(MainActivity.this, "先给悬浮窗权限");
                        try { startActivity(Notif.overlayPermissionIntent(MainActivity.this)); } catch (Throwable ignored) {}
                        return;
                    }
                    OverlayService.start(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", true);
                } else {
                    OverlayService.stop(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", false);
                }
                content.removeCallbacks(ovRefresh);
                content.postDelayed(ovRefresh, 450);
            }
        });
        content.addView(hero);

        LinearLayout bgCard = Ui.card(this);
        LinearLayout bgRow = Ui.row(this);
        LinearLayout bgCol = Ui.col(this);
        bgCol.addView(Ui.text(this, "游戏进入前台时自动开启", 14, Ui.INK, true));
        TextView bgSub = Ui.text(this, "打开已配置的应用时自动唤起悬浮定位球，回到键流再收起", 10, Ui.FAINT, false);
        bgSub.setPadding(0, Ui.dp(this, 2), 0, 0);
        bgSub.setLineSpacing(Ui.dp(this, 2), 1f);
        bgCol.addView(bgSub);
        bgRow.addView(bgCol, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch bgSw = new Switch(this);
        Ui.tintSwitch(bgSw);
        bgSw.setChecked(Cfg.autoFgOverlay(this));
        bgSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(MainActivity.this, "auto_fg_overlay", on);
            }
        });
        bgRow.addView(bgSw);
        bgCard.addView(bgRow);
        LinearLayout.LayoutParams bglp = new LinearLayout.LayoutParams(-1, -2);
        bglp.topMargin = Ui.dp(this, 10);
        content.addView(bgCard, bglp);

        content.addView(Ui.section(this, "显示"));
        LinearLayout show = Ui.card(this);
        LinearLayout srow = Ui.row(this);
        LinearLayout scol = Ui.col(this);
        scol.addView(Ui.text(this, "显示键位点", 14, Ui.INK, true));
        TextView ss = Ui.text(this, "已定位的键位会用彩色圆点浮在屏幕上", 10, Ui.FAINT, false);
        ss.setPadding(0, Ui.dp(this, 1), 0, 0);
        scol.addView(ss);
        srow.addView(scol, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch asw = new Switch(this);
        final boolean[] sync = {false};
        Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(Cfg.showMarkers(this));
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                if (sync[0]) return;
                // 显示键位点 = 开 -> 自动隐藏 = 关；显示键位点 = 关 -> 自动隐藏 = 开
                Cfg.setBool(MainActivity.this, "markers", checked);
                Cfg.setBool(MainActivity.this, "marker_lock", checked);
                Cfg.setBool(MainActivity.this, "auto_hide", !checked);
                sync[0] = true;
                if (asw.isChecked() == checked) asw.setChecked(!checked);
                sync[0] = false;
                if (OverlayService.I != null) OverlayService.I.refreshMarkers();
            }
        });
        srow.addView(sw);
        show.addView(srow);
        show.addView(divider());
        LinearLayout arow = Ui.row(this);
        arow.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        LinearLayout acol = Ui.col(this);
        acol.addView(Ui.text(this, "定位后自动隐藏键位点", 13.5f, Ui.INK, true));
        TextView as = Ui.text(this, "保存位置后不再把圆点留在游戏画面上", 10, Ui.FAINT, false);
        as.setPadding(0, Ui.dp(this, 1), 0, 0);
        acol.addView(as);
        arow.addView(acol, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.tintSwitch(asw);
        asw.setChecked(Cfg.autoHideMarkers(this));
        asw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                if (sync[0]) return;
                // 自动隐藏 = 开 -> 显示键位点 = 关；自动隐藏 = 关 -> 显示键位点 = 开
                Cfg.setBool(MainActivity.this, "auto_hide", checked);
                Cfg.setBool(MainActivity.this, "markers", !checked);
                Cfg.setBool(MainActivity.this, "marker_lock", !checked);
                sync[0] = true;
                if (sw.isChecked() == checked) sw.setChecked(!checked);
                sync[0] = false;
                if (OverlayService.I != null) OverlayService.I.refreshMarkers();
            }
        });
        arow.addView(asw);
        show.addView(arow);
        show.addView(divider());
        LinearLayout irow = Ui.row(this);
        irow.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        LinearLayout icol = Ui.col(this);
        icol.addView(Ui.text(this, "闲置自动降低透明度", 13.5f, Ui.INK, true));
        TextView isub = Ui.text(this, idleDimSub(), 10, Ui.FAINT, false);
        isub.setPadding(0, Ui.dp(this, 1), 0, 0);
        icol.addView(isub);
        irow.addView(icol, new LinearLayout.LayoutParams(0, -2, 1));
        irow.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        irow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, IdleDimActivity.class));
            }
        });
        show.addView(irow);
        content.addView(show);

        content.addView(Ui.section(this, "怎么用"));
        LinearLayout steps = Ui.card(this);
        steps.addView(stepRow("1", "打开目标游戏", "键流退到后台也没关系"));
        steps.addView(stepRow("2", "点一下悬浮球", "选中一个键位，或新增键位"));
        steps.addView(stepRow("3", "拖动准星对准按钮", "可点 ← ↑ ↓ → 做 1 像素微调"));
        steps.addView(stepRow("4", "保存位置", "以后按这个键就是按那个位置"));
        content.addView(steps);
    }

    /** 悬浮窗页那一行的小字：当前闲置变淡参数。 */
    private String idleDimSub() {
        if (!Cfg.idleDimOn(this)) return "已关闭 · 悬浮球一直不透明";
        return "闲置 " + Cfg.idleDimSec(this) + " 秒后变淡到 " + Cfg.idleDimAlpha(this)
                + "% · 点这里调";
    }

    private View offsetCard() {
        LinearLayout card = Ui.card(this);
        card.addView(offsetRow("X 偏移", true));
        card.addView(divider());
        card.addView(offsetRow("Y 偏移", false));
        TextView reset = Ui.text(this, "重置为 0", 11, Ui.ACCENT, true);
        reset.setPadding(0, Ui.dp(this, 10), 0, 0);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(MainActivity.this, "off_x", 0);
                Cfg.setInt(MainActivity.this, "off_y", 0);
                render();
            }
        });
        card.addView(reset);
        return card;
    }

    private View offsetRow(String name, final boolean isX) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        row.addView(Ui.text(this, name, 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = Ui.text(this, (isX ? Cfg.offsetX(this) : Cfg.offsetY(this)) + " px", 13, Ui.SUB, true);
        val.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        TextView minus = roundBtn("−");
        TextView plus = roundBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { bump(isX, -1); render(); }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { bump(isX, 1); render(); }
        });
        return row;
    }

    private void bump(boolean isX, int d) {
        String k = isX ? "off_x" : "off_y";
        int v = Cfg.sp(this).getInt(k, 0) + d;
        v = Math.max(-120, Math.min(120, v));
        Cfg.setInt(this, k, v);
    }

    private TextView roundBtn(String s) {
        TextView t = Ui.text(this, s, 16, Ui.ACCENT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.LAV, 10, this, 0, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        return t;
    }

    private View stepRow(String n, String title, String sub) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        TextView num = Ui.text(this, n, 12, Ui.ACCENT, true);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(0xFFEAEDFF, 12, this, 0, 0));
        row.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, 0, 0);
        col.addView(Ui.text(this, title, 13, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    // ---------------- 设置页 ----------------

    private void pageSettings() {
        pagePad(900);
        header(content, "设置", "调到手感对的参数");

        content.addView(Ui.section(this, "外观"));
        LinearLayout look = Ui.card(this);
        LinearLayout lrow = Ui.row(this);
        LinearLayout lcol = Ui.col(this);
        lcol.addView(Ui.text(this, "暗色模式", 13.5f, Ui.INK, true));
        TextView ls = Ui.text(this, "深色底 + 亮字，晚上玩不刺眼", 10, Ui.FAINT, false);
        ls.setPadding(0, Ui.dp(this, 2), 0, 0);
        lcol.addView(ls);
        lrow.addView(lcol, new LinearLayout.LayoutParams(0, -2, 1));
        Switch lsw = new Switch(this);
        Ui.tintSwitch(lsw);
        lsw.setChecked(Cfg.dark(this));
        lsw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(MainActivity.this, "dark_mode", on);
                recreate();
            }
        });
        lrow.addView(lsw);
        look.addView(lrow);
        look.addView(divider());
        LinearLayout animRow = Ui.row(this);
        animRow.setPadding(0, Ui.dp(this, 12), 0, 0);
        animRow.addView(Ui.text(this, "页面动画", 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        boolean isSlide = "slide".equals(Cfg.sp(this).getString("anim", "fade"));
        final TextView anFade = animChip("渐隐", !isSlide);
        final TextView anSlide = animChip("滑入", isSlide);
        animRow.addView(anFade);
        animRow.addView(anSlide);
        anFade.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.sp(MainActivity.this).edit().putString("anim", "fade").apply();
                anFade.setTextColor(Ui.ACCENT);
                anSlide.setTextColor(Ui.SUB);
            }
        });
        anSlide.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.sp(MainActivity.this).edit().putString("anim", "slide").apply();
                anSlide.setTextColor(Ui.ACCENT);
                anFade.setTextColor(Ui.SUB);
            }
        });
        look.addView(animRow);
        look.addView(divider());
        LinearLayout caRow = Ui.row(this);
        caRow.setPadding(0, Ui.dp(this, 12), 0, 0);
        LinearLayout caCol = Ui.col(this);
        caCol.addView(Ui.text(this, "卡片动画", 13.5f, Ui.INK, true));
        TextView cas = Ui.text(this, "点击卡片按钮时的动画效果", 10, Ui.FAINT, false);
        cas.setPadding(0, Ui.dp(this, 2), 0, 0);
        caCol.addView(cas);
        caRow.addView(caCol, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView caNone = cardAnimChip("无", Cfg.cardAnim(this) == 0);
        final TextView caQ = cardAnimChip("Q弹", Cfg.cardAnim(this) == 1);
        LinearLayout.LayoutParams caLp1 = new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 34));
        caLp1.leftMargin = Ui.dp(this, 8);
        LinearLayout.LayoutParams caLp2 = new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 34));
        caLp2.leftMargin = Ui.dp(this, 8);
        caRow.addView(caNone, caLp1);
        caRow.addView(caQ, caLp2);
        caNone.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(MainActivity.this, "card_anim", 0);
                caNone.setTextColor(Color.WHITE);
                caNone.setBackground(Ui.accentGrad(MainActivity.this, 10));
                caQ.setTextColor(Ui.SUB);
                caQ.setBackground(Ui.round(Ui.LAV, 10, MainActivity.this, 0, 0));
            }
        });
        caQ.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(MainActivity.this, "card_anim", 1);
                caQ.setTextColor(Color.WHITE);
                caQ.setBackground(Ui.accentGrad(MainActivity.this, 10));
                caNone.setTextColor(Ui.SUB);
                caNone.setBackground(Ui.round(Ui.LAV, 10, MainActivity.this, 0, 0));
            }
        });
        look.addView(caRow);
        look.addView(divider());
        LinearLayout crow = Ui.row(this);
        crow.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        LinearLayout ccol = Ui.col(this);
        ccol.addView(Ui.text(this, "主题色", 13.5f, Ui.INK, true));
        TextView cs = Ui.text(this, "按钮、开关、滑杆的主色都跟着变", 10, Ui.FAINT, false);
        cs.setPadding(0, Ui.dp(this, 2), 0, 0);
        ccol.addView(cs);
        crow.addView(ccol, new LinearLayout.LayoutParams(0, -2, 1));
        View dot = new View(this);
        dot.setBackground(Ui.round(Ui.ACCENT, 9, this, 0, 0));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        dlp.rightMargin = Ui.dp(this, 8);
        crow.addView(dot, dlp);
        crow.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        crow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, AccentActivity.class));
            }
        });
        look.addView(crow);
content.addView(look);

        content.addView(Ui.section(this, "时序"));
        LinearLayout tim = Ui.card(this);
        tim.addView(slider("点击按住时长", "太短游戏不认，太长会变成长按", 8, 120, Cfg.tapMs(this), 28, "ms",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(MainActivity.this, "tap_ms", v); } }));
        tim.addView(divider());
        tim.addView(slider("连点间隔", "连点模式下两次点击的间隔", 35, 300, Cfg.repeatMs(this), 90, "ms",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(MainActivity.this, "rep_ms", v); } }));
        tim.addView(divider());
        tim.addView(slider("丢键看门狗", "这么久没收到按键就自动全部松开", 20, 300, Cfg.watchdogSec(this), 90, "s",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(MainActivity.this, "dog_s", v); } }));
        tim.addView(divider());
        tim.addView(slider("多键重建间隔", "同时按多个键时先松再按的空隙；组合键失灵就调大，移动中按技能会停一下就调小", 0, 60, Cfg.rebuildMs(this), 0, "ms",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(MainActivity.this, "rebuild_ms", v); } }));
        content.addView(tim);

        LinearLayout note = Ui.card(this);
        note.setBackground(Ui.round(0xFFFFF8EA, 18, this, 0xFFF0DFBC, 1));
        TextView nt = Ui.text(this, "关于多键同时按住", 13, 0xFF7A5A12, true);
        TextView ns = Ui.text(this, "单键的按住/松开是精确的。两个键叠在一起时，Android 无障碍注入必须先取消手势再重按，先按住的键会有一次极短的中断——这是系统限制，不是键位的锅。",
                10.5f, 0xFF8A6A1F, false);
        ns.setLineSpacing(Ui.dp(this, 3), 1f);
        note.addView(nt);
        note.addView(ns);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.topMargin = Ui.dp(this, 12);
        content.addView(note, nlp);

        content.addView(Ui.section(this, "按住保持"));
        LinearLayout hold = Ui.card(this);
        hold.addView(Ui.text(this, "长按超过 60 秒时怎么续接", 13, Ui.INK, true));
        TextView hs = Ui.text(this, "续接式最稳；个别平板/鸿蒙设备如果松手不灵，再换 60 秒长笔画。", 10, Ui.FAINT, false);
        hs.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 10));
        hs.setLineSpacing(Ui.dp(this, 2), 1f);
        hold.addView(hs);
        LinearLayout chips = Ui.row(this);
        final TextView a = styleChip("续接（推荐）", Cfg.holdStyle(this) == 0);
        final TextView b = styleChip("60 秒长笔画（实验）", Cfg.holdStyle(this) == 1);
        b.setTextColor(Ui.FAINT);
        chips.addView(a, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1);
        blp.leftMargin = Ui.dp(this, 8);
        chips.addView(b, blp);
        a.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(MainActivity.this, "hold_style", 0);
                a.setTextColor(Color.WHITE); a.setBackground(Ui.accentGrad(MainActivity.this, 12));
                b.setTextColor(Ui.SUB); b.setBackground(Ui.round(Ui.LAV, 12, MainActivity.this, 0, 0));
            }
        });
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(MainActivity.this, "hold_style", 1);
                b.setTextColor(Color.WHITE); b.setBackground(Ui.accentGrad(MainActivity.this, 12));
                a.setTextColor(Ui.SUB); a.setBackground(Ui.round(Ui.LAV, 12, MainActivity.this, 0, 0));
            }
        });
        hold.addView(chips);
        content.addView(hold);

        content.addView(Ui.section(this, "服务"));
        LinearLayout svc = Ui.card(this);
        LinearLayout arow = Ui.row(this);
        arow.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        arow.addView(Ui.text(this, "无障碍服务", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        arow.addView(Ui.pill(this, a11yOn() ? "已开启" : "未开启", a11yOn() ? Ui.GREEN : Ui.AMBER,
                a11yOn() ? Ui.GREEN_BG : Ui.AMBER_BG));
        arow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Throwable ignored) {}
            }
        });
        svc.addView(arow);
        TextView guide = Ui.text(this, "无障碍不能程序化开启 → 发一条通知提醒我去开", 12, Ui.ACCENT, true);
        guide.setPadding(0, Ui.dp(this, 10), 0, 0);
        guide.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (notifOn()) Notif.guideA11y(MainActivity.this);
                else Notif.toast(MainActivity.this, "先开启通知权限");
            }
        });
        svc.addView(guide);
        content.addView(svc);

        content.addView(Ui.section(this, "提醒"));
        LinearLayout warn = Ui.card(this);
        LinearLayout wr = Ui.row(this);
        LinearLayout wc = Ui.col(this);
        wc.addView(Ui.text(this, "服务断开提醒", 13.5f, Ui.INK, true));
        TextView wsub = Ui.text(this, "无障碍被系统关掉时，回应用会提示一次", 10, Ui.FAINT, false);
        wsub.setPadding(0, Ui.dp(this, 2), 0, 0);
        wc.addView(wsub);
        wr.addView(wc, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Switch wsw = new android.widget.Switch(this);
        Ui.tintSwitch(wsw);
        wsw.setChecked(Cfg.sp(this).getBoolean("svc_warn", true));
        wsw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(MainActivity.this, "svc_warn", on);
            }
        });
        wr.addView(wsw);
        warn.addView(wr);
        content.addView(warn);

        content.addView(Ui.section(this, "更多"));
        LinearLayout more = Ui.card(this);
        more.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        more.addView(moreRow("检查更新", "从 GitHub 看有没有新版本 · 当前 v" + Updater.installed(this),
                new View.OnClickListener() {
            @Override public void onClick(View v) {
                Notif.toast(MainActivity.this, "正在检查…");
                Updater.check(MainActivity.this, new Updater.Cb() {
                    @Override public void onResult(Updater.Info info) {
                        if (info == null || info.tag == null || info.tag.length() == 0) {
                            Notif.toast(MainActivity.this, "检查失败，网络或 GitHub 不通");
                            return;
                        }
                        String cur = Updater.installed(MainActivity.this);
                        if (Updater.ver(info.tag) > Updater.ver(cur)) {
                            Updater.showDialog(MainActivity.this, info, cur);
                        } else {
                            Notif.toast(MainActivity.this, "已经是最新版 " + info.tag);
                        }
                    }
                });
            }
        }));
        more.addView(divider());
        more.addView(moreRow("更新日志", "所有版本改了什么", new View.OnClickListener() {
            @Override public void onClick(View v) { showChangelog(); }
        }));
        more.addView(divider());
        more.addView(moreRow("卡键解决", "对账 / 兜底释放 / 防抖 / 状态转储", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, StuckActivity.class));
            }
        }));
        more.addView(divider());
        more.addView(moreRow("诊断", "键盘高亮、外设、注入结果、触摸测试", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, DiagActivity.class));
            }
        }));
        content.addView(more);
    }

    /** 先列出 GitHub 上的历代版本号，点某个版本再看那一版的更新公告。 */
    private void showChangelog() {
        final AlertDialog loading = new AlertDialog.Builder(this)
                .setTitle("更新日志")
                .setMessage("正在从 GitHub 取版本列表…")
                .setNegativeButton("取消", null)
                .create();
        loading.show();
        Updater.releases(this, new Updater.ListCb() {
            @Override public void onResult(final java.util.List<Updater.Release> list) {
                try { loading.dismiss(); } catch (Throwable ignored) {}
                if (list == null || list.isEmpty()) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("取不到版本列表")
                            .setMessage("网络或 GitHub 不通，可以先去 Releases 页看。")
                            .setPositiveButton("去 GitHub", new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    Updater.openReleasesPage(MainActivity.this);
                                }
                            })
                            .setNegativeButton("关闭", null)
                            .show();
                    return;
                }
                String[] items = new String[list.size()];
                for (int i = 0; i < list.size(); i++) items[i] = list.get(i).tag;
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("更新日志")
                        .setItems(items, new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                showReleaseNote(list.get(which));
                            }
                        })
                        .setNegativeButton("关闭", null)
                        .show();
            }
        });
    }

    private void showReleaseNote(final Updater.Release r) {
        String body = r.body == null ? "" : r.body.trim();
        if (body.length() == 0) body = "这一版没有写更新说明。";
        TextView t = Ui.text(this, body, 12, Ui.SUB, false);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 8));
        android.widget.ScrollView scv = new android.widget.ScrollView(this);
        scv.addView(t);
        new AlertDialog.Builder(this)
                .setTitle(r.tag)
                .setView(scv)
                .setPositiveButton("在 GitHub 打开", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Updater.openUrl(MainActivity.this, r.url);
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void captureReset() {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        Notif.toast(this, "按一个键，设为复位热键");
        MapService.capture = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        Cfg.setInt(MainActivity.this, "reset_key", code);
                        render();
                        Notif.toast(MainActivity.this, "复位热键：" + Keys.name(code));
                    }
                });
            }
        };
    }

    private View joyCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "W/A/S/D → 摇杆方向", 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, "同一摇杆的方向共用一根手指；同时按两个方向会自动滑到斜向。也可以到单个键位里手动选方向。", 10, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        card.addView(s);
        TextView auto = Ui.text(this, "自动识别已有的 WASD / 方向键", 12.5f, Ui.ACCENT, true);
        auto.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        auto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { autoTagDirs(); }
        });
        card.addView(auto);
        return card;
    }

    private void autoTagDirs() {
        List<MapItem> items = Cfg.items(this);
        int n = 0;
        for (MapItem m : items) {
            if (m.kind == MapItem.KIND_JOY) continue;
            int d = dirForKey(m.keyCode);
            if (d > 0) {
                m.dir = d;
                m.mode = MapItem.MODE_HOLD;
                n++;
            }
        }
        if (n == 0) {
            Notif.toast(this, "没有找到 W/A/S/D 或方向键");
            return;
        }
        Cfg.saveItems(this, items);
        if (MapService.I != null) MapService.I.reload();
        Notif.toast(this, "已标记 " + n + " 个方向键");
        render();
    }

    private int dirForKey(int code) {
        if (code == KeyEvent.KEYCODE_W || code == KeyEvent.KEYCODE_DPAD_UP) return 1;
        if (code == KeyEvent.KEYCODE_S || code == KeyEvent.KEYCODE_DPAD_DOWN) return 2;
        if (code == KeyEvent.KEYCODE_A || code == KeyEvent.KEYCODE_DPAD_LEFT) return 3;
        if (code == KeyEvent.KEYCODE_D || code == KeyEvent.KEYCODE_DPAD_RIGHT) return 4;
        return 0;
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

    private View moreRow(String title, String sub, View.OnClickListener l) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        row.setOnClickListener(l);
        return row;
    }

    private TextView animChip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12, on ? Ui.ACCENT : Ui.SUB, true);
        t.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
        return t;
    }

    private TextView cardAnimChip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12.5f, on ? Color.WHITE : Ui.SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(on ? Ui.accentGrad(this, 10) : Ui.round(Ui.LAV, 10, this, 0, 0));
        return t;
    }

    private TextView styleChip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12.5f, on ? Color.WHITE : Ui.SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(on ? Ui.accentGrad(this, 12) : Ui.round(Ui.LAV, 12, this, 0, 0));
        return t;
    }

    private View slider(String title, String sub, final int min, final int max, int value,
                        final int def, final String unit, final IntCb cb) {
        LinearLayout box = Ui.col(this);
        box.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
        LinearLayout head = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(s);
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = Ui.text(this, value + " " + unit, 12, Ui.ACCENT, true);
        head.addView(val);
        box.addView(head);
        SeekBar sb = Ui.slider(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, value - min)));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                val.setText(v + " " + unit);
                cb.on(v);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.addView(sb, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        barRow.addView(Ui.resetSeek(this, sb, def - min), rlp);
        box.addView(barRow);
        return box;
    }

    private boolean a11yOn() {
        try {
            String s = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (s == null) return false;
            String me = getPackageName() + "/" + MapService.class.getName();
            for (String one : s.split(":")) {
                if (one.equalsIgnoreCase(me)) return true;
            }
        } catch (Throwable ignored) {}
        try {
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            if (am != null) {
                for (android.accessibilityservice.AccessibilityServiceInfo info :
                        am.getEnabledAccessibilityServiceList(
                                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                    if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null
                            && getPackageName().equals(info.getResolveInfo().serviceInfo.packageName)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean notifOn() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.areNotificationsEnabled();
        } catch (Throwable t) { return false; }
    }

    interface IntCb { void on(int v); }

    /** 两个 View 叠在一起的小工具（圆形底 + 图标）。 */
    static class FrameWrap extends android.widget.FrameLayout {
        FrameWrap(Context c, View bg, View fg) {
            super(c);
            addView(bg, new LayoutParams(-1, -1));
            LayoutParams lp = new LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER);
            addView(fg, lp);
        }
    }

    static class BubbleDot extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        /** 外围光晕：半径 = 球半径 × glowScale；glowAlpha 是最深处的透明度（0~255）。默认关。 */
        private boolean glow = false;
        private float glowScale = 1.8f;
        private int glowAlpha = 120;
        /** 呼吸系数，在 breatheFrom ~ 1 之间来回。 */
        private float breathe = 1f;
        private float breatheFrom = 0.55f;
        private android.animation.ValueAnimator anim;

        BubbleDot(Context c, int sizeDp) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
        }

        /** 调光晕：外扩倍数（1.4~2.4 比较自然）和最深透明度（0~255）。 */
        void glow(float scale, int alpha) {
            glowScale = Math.max(1.05f, scale);
            glowAlpha = Math.max(0, Math.min(255, alpha));
            invalidate();
        }

        /** 不要光晕（比如缩略图里）。 */
        void noGlow() {
            glow = false;
            stopBreathe();
            invalidate();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (glow) startBreathe();
        }

        @Override protected void onDetachedFromWindow() {
            stopBreathe();
            super.onDetachedFromWindow();
        }

        private void startBreathe() {
            if (anim != null) return;
            anim = android.animation.ValueAnimator.ofFloat(1f, breatheFrom);
            anim.setDuration(2400);
            anim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            anim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            anim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    breathe = (float) (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            anim.start();
        }

        private void stopBreathe() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            breathe = 1f;
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2;
            if (glow && r > 1) {
                float R = r * glowScale;
                int core = ((int) (glowAlpha * breathe) << 24) | (Ui.ACCENT & 0x00FFFFFF);
                gp.setShader(new android.graphics.RadialGradient(cx, cy, R,
                        new int[]{core, 0x00000000},
                        new float[]{0.42f, 1f},
                        android.graphics.Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, R, gp);
                gp.setShader(null);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xE6518BFF);
            canvas.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0x66FFFFFF);
            canvas.drawCircle(cx, cy, r - 1, p);
            p.setColor(Color.WHITE);
            p.setStrokeWidth(2f * d);
            canvas.drawCircle(cx, cy, r * 0.34f, p);
            canvas.drawLine(cx, cy - r * 0.62f, cx, cy - r * 0.42f, p);
            canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.62f, p);
            canvas.drawLine(cx - r * 0.62f, cy, cx - r * 0.42f, cy, p);
            canvas.drawLine(cx + r * 0.42f, cy, cx + r * 0.62f, cy, p);
        }
    }
}
