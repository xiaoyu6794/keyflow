package com.keyflow;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.Accordion;
import com.keyflow.Hotkeys;
import com.keyflow.KfDialog;
import com.keyflow.LayoutCode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public class AppKeysPane {
    private static final int REQ_EDIT = 61;
    private final Activity act;
    private final Context c;
    private TextView countView;
    private View heroCard;
    private final List<View> heroFade;
    private View heroHost;
    private int iconTint;
    private LinearLayout layoutCard;
    private LinearLayout listCol;
    private final Runnable onClose;
    private final boolean ownParticles;
    private ScrollView pageSc;
    private View paneView;
    private final String pkg;
    private Accordion schemeAcc;
    private String schemeForMenu;

    public AppKeysPane(Activity activity, String str, Runnable runnable) {
        this(activity, str, runnable, true);
    }

    public AppKeysPane(Activity activity, String str, Runnable runnable, boolean z) {
        this.heroFade = new ArrayList();
        this.iconTint = 0;
        this.schemeForMenu = "";
        this.act = activity;
        this.c = activity;
        this.pkg = str == null ? "" : str;
        this.onClose = runnable;
        this.ownParticles = z;
        this.paneView = build();
        fill();
    }

    public View getView() {
        return this.paneView;
    }

    public View heroCard() {
        return this.heroCard;
    }

    public View heroHost() {
        return this.heroHost;
    }

    public List<View> heroFades() {
        return this.heroFade;
    }

    public void refresh() {
        fill();
    }

    public void close() {
        if (this.onClose != null) {
            this.onClose.run();
        }
    }

    private View build() {
        FrameLayout frameLayout = new FrameLayout(this.c);
        if (this.ownParticles) {
            frameLayout.setBackground(Ui.bg(this.c));
        } else {
            frameLayout.setBackgroundColor(0);
        }
        this.heroHost = frameLayout;
        frameLayout.setFitsSystemWindows(true);
        frameLayout.setClipChildren(false);
        LinearLayout col = Ui.col(this.c);
        col.setClipChildren(false);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.leftMargin = Ui.sidePad(this.c);
        layoutParams.rightMargin = Ui.sidePad(this.c);
        layoutParams.topMargin = Ui.dp(this.c, 6.0f);
        col.addView(topBar(), layoutParams);
        ScrollView scroll = Ui.scroll(this.c);
        this.pageSc = scroll;
        scroll.setElevation(0.0f);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(2);
        this.listCol = Ui.col(this.c);
        int sidePad = Ui.sidePad(this.c);
        this.listCol.setPadding(sidePad, Ui.dp(this.c, 4.0f), sidePad, Ui.dp(this.c, 98.0f));
        scroll.addView(this.listCol, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout frameLayout2 = new FrameLayout(this.c);
        frameLayout2.setClipChildren(false);
        frameLayout2.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        View bottomBar = bottomBar();
        frameLayout2.addView(bottomBar, new FrameLayout.LayoutParams(-1, -2, 80));
        col.addView(frameLayout2, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.heroFade.add(scroll);
        this.heroFade.add(bottomBar);
        frameLayout.addView(col, new FrameLayout.LayoutParams(-1, -1));
        if (this.ownParticles) {
            ParticleView.attach(frameLayout);
        }
        return frameLayout;
    }

    private View topBar() {
        LinearLayout col = Ui.col(this.c);
        this.heroCard = col;
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setGradientType(1);
        gradientDrawable.setGradientCenter(0.22f, 0.2f);
        gradientDrawable.setGradientRadius(Ui.dp(this.c, 230.0f));
        gradientDrawable.setColors(new int[]{(iconTint() & 16777215) | 771751936, 16777215});
        gradientDrawable.setCornerRadius(Ui.dp(this.c, 20.0f));
        col.setBackground(new LayerDrawable(new Drawable[]{Ui.glass(this.c, 20.0f), gradientDrawable}));
        col.setElevation(Ui.dp(this.c, 12.0f));
        col.setClipChildren(false);
        col.addView(topBarRow());
        return col;
    }

    /* JADX WARN: Removed duplicated region for block: B:15:0x0048  */
    /* JADX WARN: Removed duplicated region for block: B:33:0x0092 A[Catch: all -> 0x00a5, TRY_LEAVE, TryCatch #0 {all -> 0x00a5, blocks: (B:7:0x0009, B:9:0x0013, B:12:0x001c, B:13:0x0025, B:17:0x004b, B:21:0x0081, B:22:0x0058, B:26:0x0078, B:29:0x0087, B:33:0x0092, B:40:0x001f), top: B:6:0x0009 }] */
    /* JADX WARN: Removed duplicated region for block: B:37:0x00aa  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private int iconTint() {
        if (this.iconTint != 0) {
            return this.iconTint;
        }
        PackageManager packageManager = this.act.getPackageManager();
        String packageName = (this.pkg != null && this.pkg.length() != 0) ? this.pkg : this.act.getPackageName();
        try {
            Drawable applicationIcon = packageManager.getApplicationIcon(packageName);
            int i = 30;
            Bitmap createBitmap = Bitmap.createBitmap(30, 30, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(createBitmap);
            applicationIcon.setBounds(0, 0, 30, 30);
            applicationIcon.draw(canvas);
            long j = 0;
            int i2 = 0;
            int i3 = 0;
            long j2 = 0;
            long j3 = 0;
            while (i2 < i) {
                for (int i5 = 0; i5 < i; i5++) {
                    int pixel = createBitmap.getPixel(i5, i2);
                    if (((pixel >>> 24) & 255) >= 170) {
                        int i6 = (pixel >> 16) & 255;
                        int i7 = (pixel >> 8) & 255;
                        int i8 = pixel & 255;
                        if (Math.max(i6, Math.max(i7, i8)) - Math.min(i6, Math.min(i7, i8)) >= 30) {
                            j += i6;
                            j2 += i7;
                            j3 += i8;
                            i3++;
                        }
                    }
                }
                i2++;
            }
            if (i3 > 20) {
                long j4 = i3;
                this.iconTint = (((int) (j / j4)) << 16) | (-16777216) | (((int) (j2 / j4)) << 8) | ((int) (j3 / j4));
            }
            if (this.iconTint == 0) {
                this.iconTint = Ui.ACCENT;
            }
            return this.iconTint;
        } catch (Throwable th) {
            this.iconTint = Ui.ACCENT;
            return this.iconTint;
        }
    }

    private View topBarRow() {
        LinearLayout row = Ui.row(this.c);
        row.setPadding(Ui.dp(this.c, 10.0f), Ui.dp(this.c, 10.0f), Ui.dp(this.c, 16.0f), Ui.dp(this.c, 8.0f));
        Ico color = new Ico(this.c, 10).color(Ui.INK);
        color.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this.c, 40.0f), Ui.dp(this.c, 40.0f)));
        color.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.close();
            }
        });
        row.addView(color);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this.c, 42.0f), Ui.dp(this.c, 42.0f));
        layoutParams.leftMargin = Ui.dp(this.c, 6.0f);
        row.addView(appIcon(), layoutParams);
        LinearLayout col = Ui.col(this.c);
        col.setPadding(Ui.dp(this.c, 10.0f), 0, 0, 0);
        TextView text = Ui.text(this.c, label(), 18.0f, Ui.INK, true);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        this.countView = Ui.text(this.c, "", 10.5f, Ui.SUB, false);
        this.countView.setPadding(0, Ui.dp(this.c, 2.0f), 0, 0);
        col.addView(text);
        col.addView(this.countView);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text2 = Ui.text(this.c, "清空", 12.0f, Ui.RED, true);
        text2.setPadding(Ui.dp(this.c, 10.0f), Ui.dp(this.c, 10.0f), Ui.dp(this.c, 4.0f), Ui.dp(this.c, 10.0f));
        text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KfDialog.message(AppKeysPane.this.act, false, "清空这个应用的键位？", (AppKeysPane.this.pkg.length() == 0 ? "全部应用" : AppKeysPane.this.label()) + " 下的键位会全部删除，不可恢复。", "清空", new KfDialog.Action() { // from class: com.keyflow.AppKeysPane.2.1
                    @Override // com.keyflow.KfDialog.Action
                    public void run() {
                        List<MapItem> items = Cfg.items(AppKeysPane.this.act);
                        for (int size = items.size() - 1; size >= 0; size--) {
                            if (Cfg.inPkg(items.get(size), AppKeysPane.this.pkg)) {
                                items.remove(size);
                            }
                        }
                        Cfg.saveItems(AppKeysPane.this.act, items);
                        Cfg.removeKnown(AppKeysPane.this.act, AppKeysPane.this.pkg);
                        if (MapService.I != null) {
                            MapService.I.reload();
                        }
                        AppKeysPane.this.fill();
                        Notif.toast(AppKeysPane.this.act, "已清空");
                    }
                }, "取消", null);
            }
        });
        row.addView(text2);
        return row;
    }

    private View bottomBar() {
        LinearLayout col = Ui.col(this.c);
        col.setBackgroundColor(0);
        col.setPadding(Ui.dp(this.c, 20.0f), Ui.dp(this.c, 14.0f), Ui.dp(this.c, 20.0f), Ui.dp(this.c, 20.0f));
        TextView button = Ui.button(this.c, "＋ 添加键位", true, 52);
        button.setTextColor(Ui.dark ? -2694913 : Ui.ACCENT_DEEP);
        button.setBackground(Ui.ripple(this.c, Ui.dockSolid(this.c, 24.0f)));
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Zoom.startForResult(AppKeysPane.this.act, view, new Intent(AppKeysPane.this.act, (Class<?>) EditActivity.class).putExtra("id", -1).putExtra(AppPickerActivity.EXTRA_PKGS, AppKeysPane.this.pkg), AppKeysPane.REQ_EDIT);
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Math.min(Ui.dp(this.c, 420.0f), this.act.getResources().getDisplayMetrics().widthPixels - Ui.dp(this.c, 40.0f)), Ui.dp(this.c, 52.0f));
        layoutParams.gravity = 1;
        col.addView(button, layoutParams);
        return col;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fill() {
        if (this.listCol == null) {
            return;
        }
        SchemeSnapshot.ensure(this.c, this.pkg, Cfg.activeLayout(this.c, this.pkg));
        this.listCol.removeAllViews();
        ArrayList arrayList = new ArrayList();
        for (MapItem mapItem : Cfg.items(this.c)) {
            if (targets(mapItem) && mapItem.kind != 2 && mapItem.kind == 0 && mapItem.dir <= 0) {
                arrayList.add(mapItem);
            }
        }
        int size = arrayList.size() + (wheelFor() != null ? 1 : 0);
        if (this.countView != null) {
            this.countView.setText(size + " 个键位 · " + (this.pkg.length() == 0 ? "所有应用" : "只在这个应用") + " · " + Cfg.activeLayout(this.c, this.pkg));
        }
        this.listCol.addView(layoutBar());
        this.listCol.addView(section("功能"));
        this.listCol.addView(codeCard());
        this.listCol.addView(hotkeyCard());
        this.listCol.addView(viewCard());
        this.listCol.addView(section("键位 " + (size == 0 ? "" : "· " + size)));
        this.listCol.addView(wheelRow());
        if (arrayList.isEmpty()) {
            LinearLayout card = Ui.card(this.c);
            card.setGravity(17);
            card.setPadding(0, Ui.dp(this.c, 26.0f), 0, Ui.dp(this.c, 26.0f));
            card.addView(new Ico(this.c, 12).color(-3553822), new LinearLayout.LayoutParams(Ui.dp(this.c, 34.0f), Ui.dp(this.c, 34.0f)));
            TextView text = Ui.text(this.c, "这个应用还没有键位", 15.0f, Ui.INK, true);
            text.setGravity(17);
            text.setPadding(0, Ui.dp(this.c, 10.0f), 0, 0);
            card.addView(text);
            this.listCol.addView(card);
            return;
        }
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            this.listCol.addView(mapCard((MapItem) it.next()));
        }
    }

    private boolean targets(MapItem mapItem) {
        if (inPkg(mapItem)) {
            return inLayout(mapItem);
        }
        return false;
    }

    private boolean inPkg(MapItem mapItem) {
        if (mapItem.pkgs == null || mapItem.pkgs.trim().length() == 0) {
            return this.pkg.length() == 0;
        }
        if (this.pkg.length() == 0) {
            return false;
        }
        for (String str : mapItem.pkgs.split(",")) {
            if (str.trim().equals(this.pkg)) {
                return true;
            }
        }
        return false;
    }

    private boolean inLayout(MapItem mapItem) {
        return mapItem.layout == null || mapItem.layout.length() == 0 || mapItem.layout.equals(Cfg.activeLayout(this.c, this.pkg));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String label() {
        if (this.pkg.length() == 0) {
            return "全部应用";
        }
        try {
            PackageManager packageManager = this.act.getPackageManager();
            return packageManager.getApplicationLabel(packageManager.getApplicationInfo(this.pkg, 0)).toString();
        } catch (Throwable th) {
            return this.pkg;
        }
    }

    private View appIcon() {
        if (this.pkg.length() == 0) {
            TextView text = Ui.text(this.c, "全", 17.0f, Ui.onGlass(Ui.ACCENT), true);
            text.setGravity(17);
            text.setBackground(Ui.accentGlassBg(this.c, 12.0f));
            return text;
        }
        try {
            ImageView imageView = new ImageView(this.c);
            imageView.setImageDrawable(this.act.getPackageManager().getApplicationIcon(this.pkg));
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return imageView;
        } catch (Throwable th) {
            String label = label();
            TextView text2 = Ui.text(this.c, label.length() > 0 ? label.substring(0, 1) : "?", 17.0f, Ui.onGlass(Ui.ACCENT), true);
            text2.setGravity(17);
            text2.setBackground(Ui.accentGlassBg(this.c, 12.0f));
            return text2;
        }
    }

    private int modeColor(int i) {
        if (i == 0) {
            return -15368131;
        }
        if (i == 2) {
            return -6200825;
        }
        return Ui.ACCENT;
    }

    private String dirName(int i) {
        switch (i) {
            case 1:
                return "上";
            case 2:
                return "下";
            case 3:
                return "左";
            case 4:
                return "右";
            default:
                return "";
        }
    }

    private TextView section(String str) {
        TextView section = Ui.section(this.c, str);
        LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) section.getLayoutParams();
        layoutParams.topMargin = Ui.dp(this.c, 12.0f);
        layoutParams.bottomMargin = Ui.dp(this.c, 6.0f);
        section.setLayoutParams(layoutParams);
        return section;
    }

    private View layoutBar() {
        int i;
        LinearLayout card = Ui.card(this.c);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this.c, 4.0f);
        card.setLayoutParams(layoutParams);
        this.layoutCard = card;
        LinearLayout row = Ui.row(this.c);
        row.addView(Ui.text(this.c, "键位方案", 15.0f, Ui.INK, true));
        TextView text = Ui.text(this.c, "长按方案可复制 / 重命名 / 删除", 9.5f, Ui.FAINT, false);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setGravity(8388613);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(row);
        WrapRow wrapRow = new WrapRow(this.c);
        wrapRow.setPadding(0, Ui.dp(this.c, 8.0f), 0, 0);
        final String activeLayout = Cfg.activeLayout(this.c, this.pkg);
        for (final String str : Cfg.layouts(this.c, this.pkg)) {
            boolean equals = str.equals(activeLayout);
            Context context = this.c;
            int onGlass = equals ? Ui.onGlass(Ui.ACCENT) : Ui.softInk();
            if (equals) {
                i = Ui.ACCENT;
            } else {
                boolean z = Ui.dark;
                i = 0;
            }
            TextView pill = Ui.pill(context, str, onGlass, i);
            pill.setBackground(equals ? Ui.accentGlassBg(this.c, 9.0f) : Ui.softSurface(this.c, 9.0f));
            pill.setTextSize(12.0f);
            pill.setPadding(Ui.dp(this.c, 12.0f), Ui.dp(this.c, 6.0f), Ui.dp(this.c, 12.0f), Ui.dp(this.c, 6.0f));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.rightMargin = Ui.dp(this.c, 6.0f);
            pill.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    if (str.equals(activeLayout)) {
                        return;
                    }
                    Cfg.switchLayout(AppKeysPane.this.c, AppKeysPane.this.pkg, str);
                    AppKeysPane.this.fill();
                }
            });
            pill.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.AppKeysPane.5
                @Override // android.view.View.OnLongClickListener
                public boolean onLongClick(View view) {
                    AppKeysPane.this.layoutMenu(str);
                    return true;
                }
            });
            wrapRow.addView(pill, layoutParams2);
        }
        TextView pill2 = Ui.pill(this.c, "＋ 新方案", Ui.dark ? -6310145 : -12619808, 0);
        pill2.setBackground(Ui.softSurface(this.c, 9.0f));
        pill2.setTextSize(12.0f);
        pill2.setPadding(Ui.dp(this.c, 12.0f), Ui.dp(this.c, 6.0f), Ui.dp(this.c, 12.0f), Ui.dp(this.c, 6.0f));
        pill2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.newLayout();
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams3.leftMargin = Ui.dp(this.c, 6.0f);
        wrapRow.addView(pill2, layoutParams3);
        card.addView(wrapRow);
        return card;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void newLayout() {
        String nextLayoutName = Cfg.nextLayoutName(this.c, this.pkg);
        Cfg.addLayout(this.c, this.pkg, nextLayoutName);
        Cfg.switchLayout(this.c, this.pkg, nextLayoutName);
        fill();
        Notif.toast(this.c, "已新建「" + nextLayoutName + "」，往里面加键位就行");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void copyLayout(String str) {
        String nextLayoutName = Cfg.nextLayoutName(this.c, this.pkg);
        int copyLayout = Cfg.copyLayout(this.c, this.pkg, str, nextLayoutName);
        Cfg.switchLayout(this.c, this.pkg, nextLayoutName);
        fill();
        Notif.toast(this.c, "已复制 " + copyLayout + " 个键位到「" + nextLayoutName + "」");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void layoutMenu(String str) {
        this.schemeForMenu = str;
        ArrayList arrayList = new ArrayList();
        arrayList.add(new Accordion.Item("复制到新方案", "把「" + str + "」整份复制成一个新方案"));
        arrayList.add(new Accordion.Item("重命名", "只改名字，不动里面的键位"));
        if (!Cfg.DEFAULT_LAYOUT.equals(str)) {
            arrayList.add(new Accordion.Item("删除方案", "这个方案下的键位会一起删掉"));
        }
        if (this.schemeAcc == null) {
            this.schemeAcc = new Accordion(this.act, this.pageSc, "「" + str + "」", "点一项执行", arrayList, -1, new Accordion.OnPick() { // from class: com.keyflow.AppKeysPane.7
                @Override // com.keyflow.Accordion.OnPick
                public String onPick(int i) {
                    String str2 = AppKeysPane.this.schemeForMenu;
                    if (i == 0) {
                        AppKeysPane.this.copyLayout(str2);
                        return null;
                    }
                    if (i == 1) {
                        AppKeysPane.this.renameLayout(str2);
                        return null;
                    }
                    if (i == 2) {
                        AppKeysPane.this.deleteLayout(str2);
                        return null;
                    }
                    return null;
                }
            });
            if (this.layoutCard != null) {
                this.layoutCard.addView(this.schemeAcc.view());
            } else {
                this.listCol.addView(this.schemeAcc.view());
            }
        } else {
            this.schemeAcc.setItems(arrayList);
            this.schemeAcc.setTitle("「" + str + "」");
        }
        this.schemeAcc.expand();
    }

    private View codeCard() {
        LinearLayout card = Ui.card(this.c);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this.c, 7.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this.c);
        row.setGravity(16);
        row.addView(icoBadge(19, badgeBg(), badgeFg(), 38));
        LinearLayout col = Ui.col(this.c);
        col.setPadding(Ui.dp(this.c, 12.0f), 0, 0, 0);
        col.addView(Ui.text(this.c, "键位码", 15.0f, Ui.INK, true));
        TextView text = Ui.text(this.c, "备份 / 跨设备迁移当前方案", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this.c, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        FrameLayout frameLayout = new FrameLayout(this.c);
        frameLayout.setBackground(Ui.round(Ui.dark ? -13756647 : -135956, 15.0f, this.c, 0, 0.0f));
        int dp = Ui.dp(this.c, 16.0f);
        frameLayout.addView(new Ico(this.c, 23).color(Ui.dark ? -2062454 : -1750963), new FrameLayout.LayoutParams(dp, dp, 17));
        frameLayout.setClickable(true);
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.confirmResetLayout();
            }
        });
        row.addView(frameLayout, new LinearLayout.LayoutParams(Ui.dp(this.c, 30.0f), Ui.dp(this.c, 30.0f)));
        card.addView(row);
        LinearLayout row2 = Ui.row(this.c);
        row2.setPadding(0, Ui.dp(this.c, 10.0f), 0, 0);
        TextView greyButton = greyButton("生成键位码");
        greyButton.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.showLayoutCode(Cfg.activeLayout(AppKeysPane.this.act, AppKeysPane.this.pkg));
            }
        });
        TextView greyButton2 = greyButton("导入键位码");
        greyButton2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.importLayoutCode();
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(this.c, 42.0f), 1.0f);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, Ui.dp(this.c, 42.0f), 1.0f);
        layoutParams3.leftMargin = Ui.dp(this.c, 8.0f);
        row2.addView(greyButton, layoutParams2);
        row2.addView(greyButton2, layoutParams3);
        card.addView(row2);
        return card;
    }

    private View hotkeyCard() {
        int i;
        LinearLayout card = Ui.card(this.c);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this.c, 7.0f);
        card.setLayoutParams(layoutParams);
        final String activeLayout = Cfg.activeLayout(this.c, this.pkg);
        LinearLayout row = Ui.row(this.c);
        row.setGravity(16);
        row.addView(icoBadge(20, badgeBg(), badgeFg(), 38));
        LinearLayout col = Ui.col(this.c);
        col.setPadding(Ui.dp(this.c, 12.0f), 0, Ui.dp(this.c, 4.0f), 0);
        Hotkeys.Hk hk = Hotkeys.get(this.c, this.pkg, activeLayout);
        LinearLayout row2 = Ui.row(this.c);
        row2.setGravity(16);
        row2.addView(Ui.text(this.c, "方案热键", 15.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = Ui.text(this.c, hk.valid() ? hk.label() : "未设置", 11.5f, hk.valid() ? Ui.dark ? -8658776 : -14714297 : Ui.dark ? -25956 : -2540480, true);
        text.setGravity(17);
        if (hk.valid()) {
            i = Ui.dark ? -15255521 : -1771797;
        } else {
            i = Ui.dark ? -12969444 : -137240;
        }
        text.setBackground(Ui.round(i, 10.0f, this.c, 0, 0.0f));
        text.setPadding(Ui.dp(this.c, 9.0f), Ui.dp(this.c, 4.0f), Ui.dp(this.c, 9.0f), Ui.dp(this.c, 4.0f));
        row2.addView(text, new LinearLayout.LayoutParams(-2, -2));
        col.addView(row2);
        TextView text2 = Ui.text(this.c, "按下就切到「" + activeLayout + "」，游戏中不用开面板", 10.0f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this.c, 3.0f), 0, 0);
        col.addView(text2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                HotkeySheet.show(AppKeysPane.this.act, false, AppKeysPane.this.pkg, activeLayout, new Runnable() { // from class: com.keyflow.AppKeysPane.11.1
                    @Override // java.lang.Runnable
                    public void run() {
                        AppKeysPane.this.fill();
                    }
                });
            }
        });
        return card;
    }

    private View icoBadge(int i, int i2, int i3, int i4) {
        FrameLayout frameLayout = new FrameLayout(this.c);
        frameLayout.setBackground(Ui.round(i2, 12.0f, this.c, 0, 0.0f));
        int dp = Ui.dp(this.c, i4 - 18);
        frameLayout.addView(new Ico(this.c, i).color(i3), new FrameLayout.LayoutParams(dp, dp, 17));
        float f = i4;
        frameLayout.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this.c, f), Ui.dp(this.c, f)));
        return frameLayout;
    }

    private int badgeBg() {
        return Ui.dark ? 713733368 : 524251104;
    }

    private int badgeFg() {
        return Ui.dark ? -6309633 : -12619808;
    }

    private TextView greyButton(String str) {
        TextView text = Ui.text(this.c, str, 14.5f, Ui.softInk(), true);
        text.setGravity(17);
        text.setBackground(Ui.ripple(this.c, Ui.softSurface(this.c, 15.0f)));
        text.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this.c, 42.0f)));
        text.setClickable(true);
        return text;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void confirmResetLayout() {
        final String activeLayout = Cfg.activeLayout(this.c, this.pkg);
        if (!SchemeSnapshot.has(this.c, this.pkg, activeLayout)) {
            Notif.toast(this.c, "这个方案还没有可重置的初始键位");
        } else {
            KfDialog.message(this.act, false, "重置方案「" + activeLayout + "」？", "将把该方案键位恢复为第一次的键位，当前键位会被覆盖。", "重置", new KfDialog.Action() { // from class: com.keyflow.AppKeysPane.12
                @Override // com.keyflow.KfDialog.Action
                public void run() {
                    int reset = SchemeSnapshot.reset(AppKeysPane.this.act, AppKeysPane.this.pkg, activeLayout);
                    if (reset < 0) {
                        Notif.toast(AppKeysPane.this.act, "没有可用的初始键位");
                    } else {
                        AppKeysPane.this.fill();
                        Notif.toast(AppKeysPane.this.act, "已重置为第一次键位，共 " + reset + " 个");
                    }
                }
            }, "取消", null);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showLayoutCode(String str) {
        try {
            final String encode = LayoutCode.encode(this.c, this.pkg, str);
            LayoutCode.copyToClipboard(this.c, encode);
            Notif.toast(this.c, "键位码已复制");
            KfDialog.message(this.act, false, "键位码 · " + str, encode, "再复制一次", new KfDialog.Action() { // from class: com.keyflow.AppKeysPane.13
                @Override // com.keyflow.KfDialog.Action
                public void run() {
                    LayoutCode.copyToClipboard(AppKeysPane.this.act, encode);
                    Notif.toast(AppKeysPane.this.act, "键位码已复制");
                }
            }, "关闭", null, 0.5f);
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(this.act, false, "生成失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable th) {
            KfDialog.message(this.act, false, "生成失败", "生成键位码失败，请重试", "知道了", null, null, null);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void importLayoutCode() {
        KfDialog.codeInput(this.act, false, "导入键位码", "粘贴 KF1- 开头的键位码", "导入", new KfDialog.InputAction() { // from class: com.keyflow.AppKeysPane.14
            @Override // com.keyflow.KfDialog.InputAction
            public void onText(String str) {
                try {
                    AppKeysPane.this.applyImportedCode(LayoutCode.decode(str));
                } catch (LayoutCode.CodeException e) {
                    KfDialog.message(AppKeysPane.this.act, false, "导入失败", e.getMessage(), "知道了", null, null, null);
                } catch (Throwable th) {
                    KfDialog.message(AppKeysPane.this.act, false, "导入失败", "导入键位码失败，请重试", "知道了", null, null, null);
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyImportedCode(LayoutCode.Layout layout) {
        try {
            SchemeSnapshot.ensure(this.c, this.pkg, Cfg.activeLayout(this.c, this.pkg));
            LayoutCode.ImportResult apply = LayoutCode.apply(this.c, this.pkg, layout);
            fill();
            Notif.toast(this.c, "已导入到方案「" + apply.layout + "」，共 " + apply.count + " 个键位");
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(this.act, false, "导入失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable th) {
            KfDialog.message(this.act, false, "导入失败", "导入键位码失败，请重试", "知道了", null, null, null);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renameLayout(final String str) {
        KfDialog.input(this.act, false, "重命名方案", str, "", "保存", new KfDialog.InputAction() { // from class: com.keyflow.AppKeysPane.15
            @Override // com.keyflow.KfDialog.InputAction
            public void onText(String str2) {
                if (str2.length() != 0 && !str2.equals(str)) {
                    if (Cfg.layouts(AppKeysPane.this.act, AppKeysPane.this.pkg).contains(str2)) {
                        Notif.toast(AppKeysPane.this.act, "已经有同名方案");
                    } else {
                        Cfg.renameLayout(AppKeysPane.this.act, AppKeysPane.this.pkg, str, str2);
                        AppKeysPane.this.fill();
                    }
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void deleteLayout(final String str) {
        if (Cfg.layouts(this.c, this.pkg).size() <= 1) {
            Notif.toast(this.c, "只剩这一套方案了，先新建一套再删");
        } else {
            KfDialog.message(this.act, false, "删除方案「" + str + "」？", "这一套里的键位会一起删掉，其他方案不受影响。", "删除", new KfDialog.Action() { // from class: com.keyflow.AppKeysPane.16
                @Override // com.keyflow.KfDialog.Action
                public void run() {
                    int deleteLayout = Cfg.deleteLayout(AppKeysPane.this.act, AppKeysPane.this.pkg, str);
                    if (deleteLayout < 0) {
                        Notif.toast(AppKeysPane.this.act, "只剩这一套方案了");
                        return;
                    }
                    Cfg.switchLayout(AppKeysPane.this.act, AppKeysPane.this.pkg, Cfg.activeLayout(AppKeysPane.this.act, AppKeysPane.this.pkg));
                    AppKeysPane.this.fill();
                    Notif.toast(AppKeysPane.this.act, "已删除 " + deleteLayout + " 个键位");
                }
            }, "取消", null);
        }
    }

    private View wheelRow() {
        final MapItem wheelFor = wheelFor();
        LinearLayout card = Ui.card(this.c);
        card.setPadding(Ui.dp(this.c, 14.0f), Ui.dp(this.c, 12.0f), Ui.dp(this.c, 10.0f), Ui.dp(this.c, 12.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this.c, 8.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this.c);
        row.addView(Ui.keyBadge(this.c, "🕹", -1750963, 42, 18.0f));
        LinearLayout col = Ui.col(this.c);
        col.setPadding(Ui.dp(this.c, 12.0f), 0, Ui.dp(this.c, 6.0f), 0);
        LinearLayout row2 = Ui.row(this.c);
        row2.addView(Ui.text(this.c, "摇杆", 15.0f, Ui.INK, true));
        addDeviceTag(row2, wheelFor);
        col.addView(row2);
        LinearLayout row3 = Ui.row(this.c);
        row3.setPadding(0, Ui.dp(this.c, 3.0f), 0, 0);
        if (wheelFor == null) {
            row3.addView(Ui.pill(this.c, "未设置", Ui.AMBER, Ui.AMBER_BG));
            row3.addView(Ui.text(this.c, "  点这里添加摇杆", 10.0f, Ui.AMBER, false));
        } else {
            row3.addView(Ui.pill(this.c, "摇杆", -12619808, -1380865));
            row3.addView(Ui.text(this.c, "  " + (wheelFor.positioned() ? wheelFor.x + ", " + wheelFor.y : "未定位"), 10.0f, wheelFor.positioned() ? Ui.SUB : Ui.AMBER, false));
        }
        col.addView(row3);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this.c, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this.c, 15.0f), Ui.dp(this.c, 15.0f)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.17
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.openWheel();
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.AppKeysPane.18
            @Override // android.view.View.OnLongClickListener
            public boolean onLongClick(View view) {
                if (wheelFor != null) {
                    AppKeysPane.this.askDelete(wheelFor);
                    return true;
                }
                return true;
            }
        });
        return card;
    }

    private View antiCard() {
        LinearLayout card = Ui.card(this.c);
        LinearLayout row = Ui.row(this.c);
        LinearLayout col = Ui.col(this.c);
        col.addView(Ui.text(this.c, "防干扰", 15.0f, Ui.INK, true));
        TextView text = Ui.text(this.c, "只对两边已识别的方向键生效：后按的那套接管，直到它全部松开，先按的才恢复响应", 10.0f, Ui.SUB, false);
        text.setPadding(0, Ui.dp(this.c, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final Switch r2 = new Switch(this.c);
        r2.setChecked(Cfg.antiOn(this.c));
        Ui.tintSwitch(r2);
        row.addView(r2);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.19
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                boolean z = !r2.isChecked();
                r2.setChecked(z);
                Cfg.setBool(AppKeysPane.this.act, "anti_dir", z);
            }
        });
        card.addView(row);
        return card;
    }

    private View viewCard() {
        String str;
        String str2;
        MapItem viewFor = viewFor();
        LinearLayout card = Ui.card(this.c);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this.c, 4.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this.c);
        row.addView(icoBadge(21, badgeBg(), badgeFg(), 42));
        LinearLayout col = Ui.col(this.c);
        col.setPadding(Ui.dp(this.c, 12.0f), 0, Ui.dp(this.c, 6.0f), 0);
        col.addView(Ui.text(this.c, "视野滑动", 15.0f, Ui.INK, true));
        int viewCx = Cfg.viewCx(this.c);
        int viewCy = Cfg.viewCy(this.c);
        if (viewFor == null) {
            str = "未设置";
        } else if (viewFor.vinput == 1) {
            str = "鼠标滑动";
        } else {
            str = (viewCx < 0 || viewCy < 0) ? "圆心默认屏幕中心" : "圆心 " + viewCx + ", " + viewCy;
        }
        TextView text = Ui.text(this.c, str, 10.0f, (viewFor == null || (viewFor.vinput != 1 && (viewCx < 0 || viewCy < 0))) ? Ui.FAINT : Ui.SUB, false);
        text.setPadding(0, Ui.dp(this.c, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this.c, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this.c, 15.0f), Ui.dp(this.c, 15.0f)));
        card.addView(row);
        if (viewFor == null) {
            str2 = "点进来设置：先选方向键，再在悬浮球面板定圆心";
        } else {
            str2 = viewFor.vinput == 1 ? "鼠标滑动 · 按鼠标移动方向转视角" : "键盘滑动 · 按住方向键，越久滑得越远";
        }
        TextView text2 = Ui.text(this.c, str2, 10.0f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this.c, 6.0f), 0, 0);
        card.addView(text2);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.20
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                AppKeysPane.this.openView();
            }
        });
        return card;
    }

    private MapItem viewFor() {
        for (MapItem mapItem : Cfg.items(this.c)) {
            if (mapItem.kind == 3 && targets(mapItem)) {
                return mapItem;
            }
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openView() {
        MapItem viewFor = viewFor();
        Intent intent = new Intent(this.act, (Class<?>) EditActivity.class);
        if (viewFor != null) {
            intent.putExtra("id", viewFor.id);
        } else {
            intent.putExtra("id", -1);
            intent.putExtra("kind", 3);
            intent.putExtra(AppPickerActivity.EXTRA_PKGS, this.pkg);
        }
        this.act.startActivityForResult(intent, REQ_EDIT);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openWheel() {
        MapItem wheelFor = wheelFor();
        Intent intent = new Intent(this.act, (Class<?>) EditActivity.class);
        if (wheelFor != null) {
            intent.putExtra("id", wheelFor.id);
        } else {
            intent.putExtra("id", -1);
            intent.putExtra("kind", 2);
            intent.putExtra(AppPickerActivity.EXTRA_PKGS, this.pkg);
        }
        this.act.startActivityForResult(intent, REQ_EDIT);
    }

    private MapItem wheelFor() {
        for (MapItem mapItem : Cfg.items(this.c)) {
            if (mapItem.kind == 2 && targets(mapItem) && inLayout(mapItem)) {
                return mapItem;
            }
        }
        return null;
    }

    private MapItem dirKey(int i) {
        MapItem wheelFor = wheelFor();
        if (wheelFor != null && wheelFor.dirKey(i) >= 0) {
            MapItem mapItem = new MapItem();
            mapItem.keyCode = wheelFor.dirKey(i);
            return mapItem;
        }
        for (MapItem mapItem2 : Cfg.items(this.c)) {
            if (mapItem2.kind == 0 && mapItem2.dir == i && inLayout(mapItem2)) {
                if (this.pkg.length() == 0) {
                    if (mapItem2.pkgs == null || mapItem2.pkgs.trim().length() == 0) {
                        return mapItem2;
                    }
                } else if (mapItem2.matches(this.pkg)) {
                    return mapItem2;
                }
            }
        }
        return null;
    }

    private int dirForKey(int i) {
        if (i == 51 || i == 19) {
            return 1;
        }
        if (i == 47 || i == 20) {
            return 2;
        }
        if (i == 29 || i == 21) {
            return 3;
        }
        if (i == 32 || i == 22) {
            return 4;
        }
        return 0;
    }

    private void autoTagDirs() {
        MapItem wheelFor = wheelFor();
        if (wheelFor == null) {
            Notif.toast(this.c, "先设置摇杆位置");
            return;
        }
        wheelFor.ku = 51;
        wheelFor.kd = 47;
        wheelFor.kl = 29;
        wheelFor.kr = 32;
        Cfg.upsert(this.c, wheelFor);
        int ensureDirKeys = Cfg.ensureDirKeys(this.c, wheelFor, wheelFor.pkgs, (wheelFor.layout == null || wheelFor.layout.length() == 0) ? Cfg.activeLayout(this.c, this.pkg) : wheelFor.layout);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        Notif.toast(this.c, ensureDirKeys > 0 ? "已识别 W/A/S/D，已补 " + ensureDirKeys + " 个键位" : "已识别 W/A/S/D");
        fill();
    }

    private View mapCard(final MapItem mapItem) {
        LinearLayout card = Ui.card(this.c);
        card.setPadding(Ui.dp(this.c, 14.0f), Ui.dp(this.c, 12.0f), Ui.dp(this.c, 10.0f), Ui.dp(this.c, 12.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this.c, 8.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this.c);
        row.addView(Ui.keyBadge(this.c, mapItem.title(), mapItem.isSwipe() ? -7643914 : modeColor(mapItem.mode), 44, mapItem.title().length() > 3 ? 12.0f : 16.0f));
        LinearLayout col = Ui.col(this.c);
        col.setPadding(Ui.dp(this.c, 12.0f), 0, Ui.dp(this.c, 6.0f), 0);
        TextView text = Ui.text(this.c, mapItem.title(), 15.0f, Ui.INK, true);
        LinearLayout row2 = Ui.row(this.c);
        row2.addView(text);
        addDeviceTag(row2, mapItem);
        col.addView(row2);
        LinearLayout row3 = Ui.row(this.c);
        row3.setPadding(0, Ui.dp(this.c, 3.0f), 0, 0);
        if (mapItem.isSwipe()) {
            row3.addView(Ui.pill(this.c, "滑动", -7643914, -922626));
        } else {
            row3.addView(Ui.pill(this.c, Keys.modeName(mapItem.mode), mapItem.mode == 1 ? -12619808 : mapItem.mode == 0 ? -15368131 : -6200825, mapItem.mode == 1 ? -1380865 : mapItem.mode == 0 ? Ui.GREEN_BG : Ui.AMBER_BG));
        }
        TextView text2 = Ui.text(this.c, "  " + (mapItem.dir > 0 ? "方向·" + dirName(mapItem.dir) + " · " : "") + (mapItem.positioned() ? mapItem.x + ", " + mapItem.y : "未定位"), 10.0f, mapItem.positioned() ? Ui.SUB : Ui.AMBER, false);
        text2.setSingleLine(true);
        row3.addView(text2);
        col.addView(row3);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this.c, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this.c, 15.0f), Ui.dp(this.c, 15.0f)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.AppKeysPane.21
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Zoom.startForResult(AppKeysPane.this.act, view, new Intent(AppKeysPane.this.act, (Class<?>) EditActivity.class).putExtra("id", mapItem.id), AppKeysPane.REQ_EDIT);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.AppKeysPane.22
            @Override // android.view.View.OnLongClickListener
            public boolean onLongClick(View view) {
                AppKeysPane.this.askDelete(mapItem);
                return true;
            }
        });
        return card;
    }

    private void addDeviceTag(LinearLayout linearLayout, MapItem mapItem) {
        if (mapItem == null) {
            return;
        }
        if (mapItem.kind == 0 || mapItem.kind == 2 || mapItem.kind == 1) {
            DeviceLabel.add(linearLayout, this.c, mapItem);
        }
    }

    private void askActions(final MapItem mapItem) {
        String[] strArr;
        if (mapItem.isSwipe()) {
            strArr = new String[]{"改回普通按键", "删除"};
        } else {
            strArr = new String[]{"设为滑动按键", "删除"};
        }
        KfDialog.items(this.act, false, "「" + mapItem.title() + "」", strArr, new KfDialog.OnItem() { // from class: com.keyflow.AppKeysPane.23
            @Override // com.keyflow.KfDialog.OnItem
            public void onItem(int i) {
                if (i == 0) {
                    AppKeysPane.this.toggleSwipe(mapItem);
                } else {
                    AppKeysPane.this.askDelete(mapItem);
                }
            }
        }, "取消");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggleSwipe(MapItem mapItem) {
        if (mapItem.isSwipe()) {
            mapItem.sx = -1;
            mapItem.sy = -1;
            Notif.toast(this.c, "已改回普通按键");
        } else {
            mapItem.sx = -2;
            mapItem.sy = -2;
            Notif.toast(this.c, "已设为滑动，去游戏里长按这个键设置起点和终点");
        }
        Cfg.upsert(this.c, mapItem);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        fill();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void askDelete(final MapItem mapItem) {
        KfDialog.message(this.act, false, "删除「" + mapItem.title() + "」？", "只删除这个键位，不影响其他应用。", "删除", new KfDialog.Action() { // from class: com.keyflow.AppKeysPane.24
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                Cfg.remove(AppKeysPane.this.act, mapItem.id);
                AppKeysPane.this.fill();
            }
        }, "取消", null);
    }
}
