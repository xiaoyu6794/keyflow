package com.keyflow;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.keyflow.Hotkeys;
import com.keyflow.MapService;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
public final class HotkeySheet {
    private HotkeySheet() {
    }

    public static void show(Context context, boolean z, String str, String str2, Runnable runnable) {
        showAt(context, z, 0, 0, 0, str, str2, runnable);
    }

    public static void showAt(final Context context, boolean z, int i, int i2, int i3, final String str, final String str2, final Runnable runnable) {
        if (str == null || str.length() == 0) {
            return;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        Hotkeys.Hk hk = Hotkeys.get(context, str, str2);
        final ArrayList arrayList = new ArrayList();
        for (int i4 : hk.keys) {
            arrayList.add(Integer.valueOf(i4));
        }
        final int[] iArr = {hk.combo};
        final int[] iArr2 = {hk.trig};
        final int[] iArr3 = {hk.holdMs};
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(1);
        LinearLayout col = Ui.col(context);
        col.setBackground(Ui.sheet(context, 22.0f));
        col.setPadding(Ui.dp(context, 14.0f), Ui.dp(context, 12.0f), Ui.dp(context, 14.0f), Ui.dp(context, 10.0f));
        col.addView(Ui.text(context, "方案热键", 15.0f, Ui.INK, true));
        TextView text = Ui.text(context, "「" + str2 + "」· 按下就切到这套方案", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(context, 3.0f), 0, Ui.dp(context, 8.0f));
        col.addView(text);
        final TextView text2 = Ui.text(context, "", 13.0f, Ui.ACCENT, true);
        text2.setPadding(Ui.dp(context, 12.0f), Ui.dp(context, 10.0f), Ui.dp(context, 12.0f), Ui.dp(context, 10.0f));
        text2.setBackground(Ui.round(Ui.LAV, 12.0f, context, 0, 0.0f));
        col.addView(text2);
        final LinearLayout col2 = Ui.col(context);
        TextView text3 = Ui.text(context, "组合方式", 10.0f, Ui.FAINT, false);
        text3.setPadding(0, Ui.dp(context, 10.0f), 0, Ui.dp(context, 4.0f));
        col2.addView(text3);
        LinearLayout row = Ui.row(context);
        final TextView pill = Ui.pill(context, "同时按", 0, 0);
        final TextView pill2 = Ui.pill(context, "顺序按", 0, 0);
        pill.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = 0;
                HotkeySheet.styleChip(context, pill, true);
                HotkeySheet.styleChip(context, pill2, false);
            }
        });
        pill2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = 1;
                HotkeySheet.styleChip(context, pill, false);
                HotkeySheet.styleChip(context, pill2, true);
            }
        });
        row.addView(pill);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.leftMargin = Ui.dp(context, 6.0f);
        row.addView(pill2, layoutParams);
        col2.addView(row);
        final LinearLayout col3 = Ui.col(context);
        final TextView text4 = Ui.text(context, "长按时长 " + iArr3[0] + " ms", 10.0f, Ui.FAINT, false);
        text4.setPadding(0, Ui.dp(context, 8.0f), 0, 0);
        col3.addView(text4);
        SeekBar slider = Ui.slider(context);
        slider.setMax(21);
        slider.setProgress(Math.max(0, (iArr3[0] - 150) / 50));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.HotkeySheet.3
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i5, boolean z2) {
                iArr3[0] = (i5 * 50) + 150;
                text4.setText("长按时长 " + iArr3[0] + " ms");
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        col3.addView(slider);
        TextView text5 = Ui.text(context, "触发方式", 10.0f, Ui.FAINT, false);
        text5.setPadding(0, Ui.dp(context, 10.0f), 0, Ui.dp(context, 4.0f));
        LinearLayout row2 = Ui.row(context);
        final TextView pill3 = Ui.pill(context, "短按即切", 0, 0);
        final TextView pill4 = Ui.pill(context, "长按才切", 0, 0);
        final Runnable runnable2 = new Runnable() { // from class: com.keyflow.HotkeySheet.4
            @Override // java.lang.Runnable
            public void run() {
                if (arrayList.isEmpty()) {
                    text2.setText("未设置");
                } else {
                    StringBuilder sb = new StringBuilder();
                    for (int i5 = 0; i5 < arrayList.size(); i5++) {
                        if (i5 > 0) {
                            sb.append(iArr[0] == 1 ? " → " : " + ");
                        }
                        sb.append(Keys.name(((Integer) arrayList.get(i5)).intValue()));
                    }
                    if (iArr2[0] == 1) {
                        sb.append(" · 长按 ").append(iArr3[0]).append("ms");
                    }
                    text2.setText(sb.toString());
                }
                col2.setVisibility(arrayList.size() > 1 ? 0 : 8);
                col3.setVisibility(iArr2[0] == 1 ? 0 : 8);
                HotkeySheet.styleChip(context, pill3, iArr2[0] == 0);
                HotkeySheet.styleChip(context, pill4, iArr2[0] == 1);
                HotkeySheet.styleChip(context, pill, iArr[0] == 0);
                HotkeySheet.styleChip(context, pill2, iArr[0] == 1);
            }
        };
        pill3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr2[0] = 0;
                runnable2.run();
            }
        });
        pill4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr2[0] = 1;
                runnable2.run();
            }
        });
        row2.addView(pill3);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.leftMargin = Ui.dp(context, 6.0f);
        row2.addView(pill4, layoutParams2);
        col.addView(text5);
        col.addView(row2);
        col.addView(col3);
        col.addView(col2);
        LinearLayout row3 = Ui.row(context);
        row3.setPadding(0, Ui.dp(context, 10.0f), 0, 0);
        final TextView button = Ui.button(context, "录制按键", false, 42);
        TextView button2 = Ui.button(context, "清除", false, 42);
        row3.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(context, 42.0f), 1.0f));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, Ui.dp(context, 42.0f), 1.0f);
        layoutParams3.leftMargin = Ui.dp(context, 8.0f);
        row3.addView(button2, layoutParams3);
        col.addView(row3);
        final MapService.KeyCapture[] keyCaptureArr = new MapService.KeyCapture[1];
        button.setOnClickListener(new AnonymousClass8(keyCaptureArr, new Runnable() { // from class: com.keyflow.HotkeySheet.7
            @Override // java.lang.Runnable
            public void run() {
                if (keyCaptureArr[0] != null) {
                    if (MapService.liveCapture == keyCaptureArr[0]) {
                        MapService.liveCapture = null;
                    }
                    keyCaptureArr[0] = null;
                }
                button.setText("录制按键");
            }
        }, context, arrayList, runnable2, button, handler));
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                arrayList.clear();
                runnable2.run();
            }
        });
        LinearLayout row4 = Ui.row(context);
        row4.setPadding(0, Ui.dp(context, 12.0f), 0, 0);
        TextView button3 = Ui.button(context, "取消", false, 42);
        button3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialog.dismiss();
            }
        });
        row4.addView(button3, new LinearLayout.LayoutParams(0, Ui.dp(context, 42.0f), 1.0f));
        TextView button4 = Ui.button(context, "保存", true, 42);
        button4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.HotkeySheet.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Hotkeys.Hk hk2 = new Hotkeys.Hk();
                int size = arrayList.size();
                int[] iArr4 = new int[size];
                for (int i5 = 0; i5 < size; i5++) {
                    iArr4[i5] = ((Integer) arrayList.get(i5)).intValue();
                }
                hk2.keys = iArr4;
                hk2.combo = iArr[0];
                hk2.trig = iArr2[0];
                hk2.holdMs = iArr3[0];
                if (hk2.valid()) {
                    Hotkeys.set(context, str, str2, hk2);
                } else {
                    Hotkeys.clear(context, str, str2);
                }
                dialog.dismiss();
                Notif.toast(context, hk2.valid() ? "热键：" + hk2.label() : "已清除热键");
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(0, Ui.dp(context, 42.0f), 1.0f);
        layoutParams4.leftMargin = Ui.dp(context, 8.0f);
        row4.addView(button4, layoutParams4);
        col.addView(row4);
        runnable2.run();
        LimitScrollView limitScrollView = new LimitScrollView(context);
        limitScrollView.maxHeight = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.72f);
        limitScrollView.addView(col);
        dialog.setContentView(limitScrollView);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.keyflow.HotkeySheet.12
            @Override // android.content.DialogInterface.OnDismissListener
            public void onDismiss(DialogInterface dialogInterface) {
                if (keyCaptureArr[0] == null || MapService.liveCapture != keyCaptureArr[0]) {
                    return;
                }
                MapService.liveCapture = null;
            }
        });
        Window window = dialog.getWindow();
        if (window != null) {
            try {
                window.setBackgroundDrawable(new ColorDrawable(0));
            } catch (Throwable th) {
            }
            if (z) {
                try {
                    window.setType(2038);
                } catch (Throwable th2) {
                }
            }
        }
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        KfDialog.track(dialog);
        try {
            Window window2 = dialog.getWindow();
            if (window2 != null) {
                window2.setLayout(i3 > 0 ? i3 : Math.min(Ui.dp(context, 400.0f), context.getResources().getDisplayMetrics().widthPixels - Ui.dp(context, 30.0f)), -2);
                if (i3 > 0) {
                    window2.setGravity(8388659);
                    WindowManager.LayoutParams attributes = window2.getAttributes();
                    attributes.x = i;
                    attributes.y = i2;
                    attributes.flags |= 512;
                    window2.setAttributes(attributes);
                } else {
                    window2.setGravity(17);
                }
                window2.setDimAmount(0.35f);
                window2.addFlags(2);
            }
        } catch (Throwable th3) {
        }
        Ui.noScrollbars(dialog.getWindow().getDecorView());
    }

    /* renamed from: com.keyflow.HotkeySheet$8, reason: invalid class name */
    static class AnonymousClass8 implements View.OnClickListener {
        final /* synthetic */ Context val$c;
        final /* synthetic */ Handler val$h;
        final /* synthetic */ MapService.KeyCapture[] val$holder;
        final /* synthetic */ List val$keys;
        final /* synthetic */ TextView val$rec;
        final /* synthetic */ Runnable val$refresh;
        final /* synthetic */ Runnable val$stopRec;

        AnonymousClass8(MapService.KeyCapture[] keyCaptureArr, Runnable runnable, Context context, List list, Runnable runnable2, TextView textView, Handler handler) {
            this.val$holder = keyCaptureArr;
            this.val$stopRec = runnable;
            this.val$c = context;
            this.val$keys = list;
            this.val$refresh = runnable2;
            this.val$rec = textView;
            this.val$h = handler;
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            if (this.val$holder[0] != null) {
                this.val$stopRec.run();
                return;
            }
            if (MapService.I == null) {
                Notif.toast(this.val$c, "先开启无障碍服务");
                return;
            }
            this.val$keys.clear();
            this.val$refresh.run();
            this.val$rec.setText("按任意键…（3 秒）");
            final MapService.KeyCapture keyCapture = new MapService.KeyCapture() { // from class: com.keyflow.HotkeySheet.8.1
                @Override // com.keyflow.MapService.KeyCapture
                public void onCaptured(final int i) {
                    AnonymousClass8.this.val$h.post(new Runnable() { // from class: com.keyflow.HotkeySheet.8.1.1
                        @Override // java.lang.Runnable
                        public void run() {
                            if (i == 4) {
                                AnonymousClass8.this.val$stopRec.run();
                            } else {
                                if (AnonymousClass8.this.val$keys.size() >= 4) {
                                    return;
                                }
                                if (!AnonymousClass8.this.val$keys.contains(Integer.valueOf(i))) {
                                    AnonymousClass8.this.val$keys.add(Integer.valueOf(i));
                                }
                                AnonymousClass8.this.val$refresh.run();
                            }
                        }
                    });
                }
            };
            this.val$holder[0] = keyCapture;
            MapService.liveCapture = keyCapture;
            this.val$h.postDelayed(new Runnable() { // from class: com.keyflow.HotkeySheet.8.2
                @Override // java.lang.Runnable
                public void run() {
                    if (AnonymousClass8.this.val$holder[0] == keyCapture) {
                        AnonymousClass8.this.val$stopRec.run();
                    }
                }
            }, 3000L);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void styleChip(Context context, TextView textView, boolean z) {
        Drawable round;
        textView.setTextColor(z ? Ui.onGlass(Ui.ACCENT) : Ui.dark ? -4605495 : -11184801);
        if (z) {
            round = Ui.accentGlassBg(context, 12.0f);
        } else {
            round = Ui.round(Ui.dark ? -13882316 : -987398, 12.0f, context, 0, 0.0f);
        }
        textView.setBackground(round);
    }
}
