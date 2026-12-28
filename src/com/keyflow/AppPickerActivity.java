package com.keyflow;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/* loaded from: classes.dex */
public class AppPickerActivity extends ZoomActivity {
    public static final String EXTRA_PKGS = "pkgs";
    private AppAdapter adapter;
    private TextView count;
    private TextView loading;
    private boolean single;
    private final List<App> all = new ArrayList();
    private final List<App> shown = new ArrayList();
    private final Set<String> sel = new HashSet();
    private String query = "";

    static class App {
        ApplicationInfo ai;
        Drawable icon;
        String name;
        String pkg;

        App() {
        }
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        this.single = getIntent().getBooleanExtra("single", false);
        String stringExtra = getIntent().getStringExtra(EXTRA_PKGS);
        if (stringExtra != null) {
            for (String str : stringExtra.split(",")) {
                if (str.trim().length() > 0) {
                    this.sel.add(str.trim());
                }
            }
        }
        setContentView(build());
        loadAsync();
    }

    private void loadAsync() {
        new Thread(new Runnable() { // from class: com.keyflow.AppPickerActivity.1
            @Override // java.lang.Runnable
            public void run() {
                final List queryApps = AppPickerActivity.this.queryApps();
                AppPickerActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.AppPickerActivity.1.1
                    @Override // java.lang.Runnable
                    public void run() {
                        AppPickerActivity.this.all.clear();
                        AppPickerActivity.this.all.addAll(queryApps);
                        if (AppPickerActivity.this.loading != null) {
                            AppPickerActivity.this.loading.setVisibility(8);
                        }
                        AppPickerActivity.this.filter(AppPickerActivity.this.query);
                        if (queryApps.isEmpty()) {
                            Notif.toast(AppPickerActivity.this, "没读到应用列表");
                        }
                    }
                });
            }
        }, "app-list").start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public List<App> queryApps() {
        ArrayList arrayList = new ArrayList();
        PackageManager packageManager = getPackageManager();
        List<ResolveInfo> queryIntentActivities = packageManager.queryIntentActivities(new Intent("android.intent.action.MAIN").addCategory("android.intent.category.LAUNCHER"), 0);
        HashSet hashSet = new HashSet();
        for (ResolveInfo resolveInfo : queryIntentActivities) {
            if (resolveInfo.activityInfo != null && resolveInfo.activityInfo.packageName != null) {
                String str = resolveInfo.activityInfo.packageName;
                if (!str.equals(getPackageName()) && hashSet.add(str)) {
                    try {
                        ApplicationInfo applicationInfo = packageManager.getApplicationInfo(str, 0);
                        App app = new App();
                        app.pkg = str;
                        app.ai = applicationInfo;
                        app.name = packageManager.getApplicationLabel(applicationInfo).toString();
                        arrayList.add(app);
                    } catch (Throwable th) {
                    }
                }
            }
        }
        Collections.sort(arrayList, new Comparator<App>() { // from class: com.keyflow.AppPickerActivity.2
            @Override // java.util.Comparator
            public int compare(App app2, App app3) {
                return app2.name.compareToIgnoreCase(app3.name);
            }
        });
        return arrayList;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void filter(String str) {
        this.query = str == null ? "" : str.trim().toLowerCase();
        this.shown.clear();
        for (App app : this.all) {
            if (this.query.length() == 0 || app.name.toLowerCase().contains(this.query) || app.pkg.toLowerCase().contains(this.query)) {
                this.shown.add(app);
            }
        }
        if (this.adapter != null) {
            this.adapter.notifyDataSetChanged();
        }
    }

    private View build() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.bg(this));
        col.setFitsSystemWindows(true);
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 18.0f), Ui.dp(this, 8.0f));
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppPickerActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppPickerActivity.this.finish();
            }
        });
        row.addView(ico);
        row.addView(Ui.text(this, "选择应用", 20.0f, Ui.INK, true));
        col.addView(row);
        TextView text = Ui.text(this, this.single ? "点一个应用，直接跳进去并打开悬浮球" : "只在勾选的应用里生效；不选就是全部应用", 11.5f, Ui.SUB, false);
        text.setPadding(Ui.dp(this, 20.0f), 0, Ui.dp(this, 20.0f), Ui.dp(this, 10.0f));
        col.addView(text);
        EditText editText = new EditText(this);
        editText.setHint("搜索应用名或包名");
        editText.setTextSize(15.0f);
        editText.setSingleLine(true);
        editText.setBackground(Ui.round(Ui.CARD, 14.0f, this, Ui.LINE, 1.0f));
        editText.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 10.0f), Ui.dp(this, 16.0f), Ui.dp(this, 10.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.leftMargin = Ui.dp(this, 20.0f);
        layoutParams.rightMargin = Ui.dp(this, 20.0f);
        layoutParams.bottomMargin = Ui.dp(this, 8.0f);
        col.addView(editText, layoutParams);
        editText.addTextChangedListener(new TextWatcher() { // from class: com.keyflow.AppPickerActivity.4
            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
                AppPickerActivity.this.filter(charSequence.toString());
            }

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
            }
        });
        this.loading = Ui.text(this, "正在读取应用列表…", 11.5f, Ui.FAINT, false);
        this.loading.setPadding(Ui.dp(this, 22.0f), 0, Ui.dp(this, 22.0f), Ui.dp(this, 8.0f));
        col.addView(this.loading);
        ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setPadding(Ui.dp(this, 20.0f), 0, Ui.dp(this, 20.0f), Ui.dp(this, 8.0f));
        listView.setClipToPadding(false);
        this.adapter = new AppAdapter();
        listView.setAdapter((ListAdapter) this.adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: com.keyflow.AppPickerActivity.5
            @Override // android.widget.AdapterView.OnItemClickListener
            public void onItemClick(AdapterView<?> adapterView, View view, int i, long j) {
                App app = (App) AppPickerActivity.this.shown.get(i);
                if (AppPickerActivity.this.single) {
                    AppPickerActivity.this.jumpTo(app.pkg);
                    return;
                }
                if (!AppPickerActivity.this.sel.add(app.pkg)) {
                    AppPickerActivity.this.sel.remove(app.pkg);
                }
                AppPickerActivity.this.adapter.notifyDataSetChanged();
                AppPickerActivity.this.updateCount();
            }
        });
        col.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout row2 = Ui.row(this);
        if (this.single) {
            row2.setVisibility(8);
        }
        row2.setBackgroundColor(-1);
        row2.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 10.0f), Ui.dp(this, 20.0f), Ui.dp(this, 14.0f));
        TextView text2 = Ui.text(this, "全部应用", 13.0f, Ui.SUB, true);
        text2.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 10.0f), Ui.dp(this, 10.0f), Ui.dp(this, 10.0f));
        text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppPickerActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppPickerActivity.this.sel.clear();
                AppPickerActivity.this.adapter.notifyDataSetChanged();
                AppPickerActivity.this.updateCount();
            }
        });
        row2.addView(text2);
        row2.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
        TextView text3 = Ui.text(this, "", 14.5f, Ui.onGlass(Ui.ACCENT), true);
        text3.setGravity(17);
        text3.setBackground(Ui.ripple(this, Ui.accentGlassBg(this, 14.0f)));
        text3.setPadding(Ui.dp(this, 22.0f), Ui.dp(this, 12.0f), Ui.dp(this, 22.0f), Ui.dp(this, 12.0f));
        text3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppPickerActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                StringBuilder sb = new StringBuilder();
                for (String str : AppPickerActivity.this.sel) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(str);
                }
                Intent intent = new Intent();
                intent.putExtra(AppPickerActivity.EXTRA_PKGS, sb.toString());
                AppPickerActivity.this.setResult(-1, intent);
                AppPickerActivity.this.finish();
            }
        });
        row2.addView(text3);
        col.addView(row2);
        this.count = text3;
        updateCount();
        return col;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void jumpTo(String str) {
        Intent launchIntentForPackage = getPackageManager().getLaunchIntentForPackage(str);
        if (launchIntentForPackage == null) {
            Notif.toast(this, "这个应用打不开");
            return;
        }
        launchIntentForPackage.addFlags(268435456);
        Cfg.addKnown(this, str);
        try {
            OverlayService.start(this);
        } catch (Throwable th) {
        }
        try {
            startActivity(launchIntentForPackage);
            Notif.toast(this, "已跳转，点悬浮球添加键位");
        } catch (Throwable th2) {
            Notif.toast(this, "启动失败：" + th2);
        }
        finish();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateCount() {
        if (this.count == null) {
            return;
        }
        this.count.setText(this.sel.isEmpty() ? "全部应用" : "确定 · " + this.sel.size() + " 个");
    }

    private class AppAdapter extends BaseAdapter {
        private AppAdapter() {
        }

        @Override // android.widget.Adapter
        public int getCount() {
            return AppPickerActivity.this.shown.size();
        }

        @Override // android.widget.Adapter
        public Object getItem(int i) {
            return AppPickerActivity.this.shown.get(i);
        }

        @Override // android.widget.Adapter
        public long getItemId(int i) {
            return i;
        }

        @Override // android.widget.Adapter
        public View getView(int i, View view, ViewGroup viewGroup) {
            LinearLayout row = Ui.row(AppPickerActivity.this);
            if (view instanceof LinearLayout) {
                row = (LinearLayout) view;
            } else {
                row.setBackground(Ui.round(Ui.CARD, 14.0f, AppPickerActivity.this, Ui.LINE, 1.0f));
                row.setPadding(Ui.dp(AppPickerActivity.this, 12.0f), Ui.dp(AppPickerActivity.this, 9.0f), Ui.dp(AppPickerActivity.this, 12.0f), Ui.dp(AppPickerActivity.this, 9.0f));
            }
            row.removeAllViews();
            App app = (App) AppPickerActivity.this.shown.get(i);
            ImageView imageView = new ImageView(AppPickerActivity.this);
            if (app.icon == null && app.ai != null) {
                try {
                    app.icon = AppPickerActivity.this.getPackageManager().getApplicationIcon(app.ai);
                } catch (Throwable th) {
                }
            }
            if (app.icon != null) {
                imageView.setImageDrawable(app.icon);
            }
            row.addView(imageView, new LinearLayout.LayoutParams(Ui.dp(AppPickerActivity.this, 38.0f), Ui.dp(AppPickerActivity.this, 38.0f)));
            LinearLayout col = Ui.col(AppPickerActivity.this);
            col.setPadding(Ui.dp(AppPickerActivity.this, 12.0f), 0, 0, 0);
            TextView text = Ui.text(AppPickerActivity.this, app.name, 14.0f, Ui.INK, true);
            TextView text2 = Ui.text(AppPickerActivity.this, app.pkg, 10.0f, Ui.FAINT, false);
            text2.setSingleLine(true);
            col.addView(text);
            col.addView(text2);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
            if (AppPickerActivity.this.single) {
                TextView text3 = Ui.text(AppPickerActivity.this, "跳转 ›", 12.5f, Ui.ACCENT, true);
                text3.setPadding(Ui.dp(AppPickerActivity.this, 8.0f), 0, Ui.dp(AppPickerActivity.this, 4.0f), 0);
                row.addView(text3);
            } else {
                CheckBox checkBox = new CheckBox(AppPickerActivity.this);
                checkBox.setChecked(AppPickerActivity.this.sel.contains(app.pkg));
                checkBox.setClickable(false);
                checkBox.setFocusable(false);
                checkBox.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
                row.addView(checkBox);
            }
            return row;
        }
    }
}
