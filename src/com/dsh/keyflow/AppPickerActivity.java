package com.dsh.keyflow;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 多选目标应用。 */
public class AppPickerActivity extends ZoomActivity {
    public static final String EXTRA_PKGS = "pkgs";

    static class App {
        String pkg;
        String name;
        Drawable icon;
        ApplicationInfo ai;
    }

    private final List<App> all = new ArrayList<>();
    private final List<App> shown = new ArrayList<>();
    private final Set<String> sel = new HashSet<>();
    private AppAdapter adapter;
    private TextView count;
    private TextView loading;
    private String query = "";
    private boolean single;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        single = getIntent().getBooleanExtra("single", false);
        String init = getIntent().getStringExtra(EXTRA_PKGS);
        if (init != null) {
            for (String s : init.split(",")) if (s.trim().length() > 0) sel.add(s.trim());
        }
        // 先把页面显示出来，应用列表在后台线程读，避免点进来先白屏等好几秒
        setContentView(build());
        loadAsync();
    }

    private void loadAsync() {
        new Thread(new Runnable() {
            @Override public void run() {
                final List<App> list = queryApps();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        all.clear();
                        all.addAll(list);
                        if (loading != null) loading.setVisibility(View.GONE);
                        filter(query);
                        if (list.isEmpty()) Notif.toast(AppPickerActivity.this, "没读到应用列表");
                    }
                });
            }
        }, "app-list").start();
    }

    private List<App> queryApps() {
        List<App> out = new ArrayList<>();
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null || ri.activityInfo.packageName == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            if (!seen.add(pkg)) continue;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                App a = new App();
                a.pkg = pkg;
                a.ai = ai;
                a.name = pm.getApplicationLabel(ai).toString();
                out.add(a);   // 图标不在这里读，等滚动到那一行再读
            } catch (Throwable ignored) {}
        }
        Collections.sort(out, new Comparator<App>() {
            @Override public int compare(App a, App b) { return a.name.compareToIgnoreCase(b.name); }
        });
        return out;
    }

    private void filter(String q) {
        query = q == null ? "" : q.trim().toLowerCase();
        shown.clear();
        for (App a : all) {
            if (query.length() == 0 || a.name.toLowerCase().contains(query) || a.pkg.toLowerCase().contains(query)) {
                shown.add(a);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private View build() {
        LinearLayout root = Ui.col(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        TextView t = Ui.text(this, "选择应用", 20, Ui.INK, true);
        bar.addView(t);
        root.addView(bar);

        TextView tip = Ui.text(this, single ? "点一个应用，直接跳进去并打开悬浮球" : "只在勾选的应用里生效；不选就是全部应用", 11.5f, Ui.SUB, false);
        tip.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), Ui.dp(this, 10));
        root.addView(tip);

        EditText search = new EditText(this);
        search.setHint("搜索应用名或包名");
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setBackground(Ui.round(Ui.CARD, 14, this, Ui.LINE, 1));
        search.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.leftMargin = Ui.dp(this, 20); slp.rightMargin = Ui.dp(this, 20); slp.bottomMargin = Ui.dp(this, 8);
        root.addView(search, slp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { filter(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });

        loading = Ui.text(this, "正在读取应用列表…", 11.5f, Ui.FAINT, false);
        loading.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), Ui.dp(this, 8));
        root.addView(loading);

        ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), Ui.dp(this, 8));
        lv.setClipToPadding(false);
        adapter = new AppAdapter();
        lv.setAdapter(adapter);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                App a = shown.get(pos);
                if (single) {
                    jumpTo(a.pkg);
                    return;
                }
                if (!sel.add(a.pkg)) sel.remove(a.pkg);
                adapter.notifyDataSetChanged();
                updateCount();
            }
        });
        root.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = Ui.row(this);
        if (single) bottom.setVisibility(View.GONE);
        bottom.setBackgroundColor(Color.WHITE);
        bottom.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 14));
        TextView allBtn = Ui.text(this, "全部应用", 13, Ui.SUB, true);
        allBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        allBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sel.clear();
                adapter.notifyDataSetChanged();
                updateCount();
            }
        });
        bottom.addView(allBtn);
        View spacer = new View(this);
        bottom.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        final TextView ok = Ui.text(this, "", 14.5f, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(Ui.ripple(this, Ui.accentGrad(this, 14)));
        ok.setPadding(Ui.dp(this, 22), Ui.dp(this, 12), Ui.dp(this, 22), Ui.dp(this, 12));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                StringBuilder sb = new StringBuilder();
                for (String s : sel) {
                    if (sb.length() > 0) sb.append(',');
                    sb.append(s);
                }
                Intent out = new Intent();
                out.putExtra(EXTRA_PKGS, sb.toString());
                setResult(RESULT_OK, out);
                finish();
            }
        });
        bottom.addView(ok);
        root.addView(bottom);

        count = ok;
        updateCount();
        return root;
    }

    /** 直接跳到这个应用，并把悬浮球打开，进去就能定位。 */
    private void jumpTo(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Notif.toast(this, "这个应用打不开");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Cfg.addKnown(this, pkg);   // 还没放键位也先登记成「已配置」，前台才认得出
        try {
            OverlayService.start(this);
        } catch (Throwable ignored) {}
        try {
            startActivity(i);
            Notif.toast(this, "已跳转，点悬浮球添加键位");
        } catch (Throwable t) {
            Notif.toast(this, "启动失败：" + t);
        }
        finish();
    }

    private void updateCount() {
        if (count == null) return;
        count.setText(sel.isEmpty() ? "全部应用" : "确定 · " + sel.size() + " 个");
    }

    private class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout row = Ui.row(AppPickerActivity.this);
            if (convert instanceof LinearLayout) row = (LinearLayout) convert;
            else {
                row.setBackground(Ui.round(Ui.CARD, 14, AppPickerActivity.this, Ui.LINE, 1));
                row.setPadding(Ui.dp(AppPickerActivity.this, 12), Ui.dp(AppPickerActivity.this, 9),
                        Ui.dp(AppPickerActivity.this, 12), Ui.dp(AppPickerActivity.this, 9));
            }
            row.removeAllViews();
            App a = shown.get(pos);
            ImageView iv = new ImageView(AppPickerActivity.this);
            if (a.icon == null && a.ai != null) {
                try { a.icon = getPackageManager().getApplicationIcon(a.ai); } catch (Throwable ignored) {}
            }
            if (a.icon != null) iv.setImageDrawable(a.icon);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(AppPickerActivity.this, 38), Ui.dp(AppPickerActivity.this, 38));
            row.addView(iv, ilp);
            LinearLayout mid = Ui.col(AppPickerActivity.this);
            mid.setPadding(Ui.dp(AppPickerActivity.this, 12), 0, 0, 0);
            TextView n = Ui.text(AppPickerActivity.this, a.name, 14, Ui.INK, true);
            TextView p = Ui.text(AppPickerActivity.this, a.pkg, 10, Ui.FAINT, false);
            p.setSingleLine(true);
            mid.addView(n);
            mid.addView(p);
            row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
            if (single) {
                TextView go = Ui.text(AppPickerActivity.this, "跳转 ›", 12.5f, Ui.ACCENT, true);
                go.setPadding(Ui.dp(AppPickerActivity.this, 8), 0, Ui.dp(AppPickerActivity.this, 4), 0);
                row.addView(go);
            } else {
                CheckBox cb = new CheckBox(AppPickerActivity.this);
                cb.setChecked(sel.contains(a.pkg));
                cb.setClickable(false);
                cb.setFocusable(false);
                cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
                row.addView(cb);
            }
            return row;
        }
    }

}
