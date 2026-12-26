package com.keyflow;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 方案热键的录制 / 修改弹窗，应用页和悬浮窗共用；悬浮窗里贴着左侧面板出现。 */
public final class HotkeySheet {

    private HotkeySheet() {}

    public static void show(final Context c, final boolean overlay,
                            final String pkg, final String layout, final Runnable onDone) {
        showAt(c, overlay, 0, 0, 0, pkg, layout, onDone);
    }

    /** x/y/width 传 0 就居中；传面板的位置就贴着悬浮面板长，宽高也和面板一致。 */
    public static void showAt(final Context c, final boolean overlay,
                              final int ax, final int ay, final int aw,
                              final String pkg, final String layout, final Runnable onDone) {
        if (pkg == null || pkg.length() == 0) return;
        final Handler h = new Handler(Looper.getMainLooper());
        final Hotkeys.Hk cur = Hotkeys.get(c, pkg, layout);
        final List<Integer> keys = new ArrayList<>();
        for (int k : cur.keys) keys.add(k);
        final int[] combo = {cur.combo};
        final int[] trig = {cur.trig};
        final int[] hold = {cur.holdMs};

        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = Ui.col(c);
        card.setBackground(Ui.round(Ui.CARD, 22, c, Ui.LINE, 1));
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 10));

        card.addView(Ui.text(c, "方案热键", 15, Ui.INK, true));
        TextView sub = Ui.text(c, "「" + layout + "」· 按下就切到这套方案", 10, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(c, 3), 0, Ui.dp(c, 8));
        card.addView(sub);

        final TextView keysView = Ui.text(c, "", 13, Ui.ACCENT, true);
        keysView.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        keysView.setBackground(Ui.round(Ui.LAV, 12, c, 0, 0));
        card.addView(keysView);

        // 组合方式：录了多个键才出现
        final LinearLayout comboBox = Ui.col(c);
        TextView comboTitle = Ui.text(c, "组合方式", 10, Ui.FAINT, false);
        comboTitle.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 4));
        comboBox.addView(comboTitle);
        final LinearLayout comboRow = Ui.row(c);
        final TextView simChip = Ui.pill(c, "同时按", 0, 0);
        final TextView seqChip = Ui.pill(c, "顺序按", 0, 0);
        simChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { combo[0] = Hotkeys.COMBO_SIM; styleChip(c, simChip, true); styleChip(c, seqChip, false); }
        });
        seqChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { combo[0] = Hotkeys.COMBO_SEQ; styleChip(c, simChip, false); styleChip(c, seqChip, true); }
        });
        comboRow.addView(simChip);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.leftMargin = Ui.dp(c, 6);
        comboRow.addView(seqChip, slp);
        comboBox.addView(comboRow);

        // 长按时长：只有「长按才切」才出现
        final LinearLayout holdBox = Ui.col(c);
        final TextView holdVal = Ui.text(c, "长按时长 " + hold[0] + " ms", 10, Ui.FAINT, false);
        holdVal.setPadding(0, Ui.dp(c, 8), 0, 0);
        holdBox.addView(holdVal);
        final android.widget.SeekBar sb = Ui.slider(c);
        sb.setMax((1200 - 150) / 50);
        sb.setProgress(Math.max(0, (hold[0] - 150) / 50));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                hold[0] = 150 + progress * 50;
                holdVal.setText("长按时长 " + hold[0] + " ms");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {}
        });
        holdBox.addView(sb);

        // 触发方式
        TextView trigTitle = Ui.text(c, "触发方式", 10, Ui.FAINT, false);
        trigTitle.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 4));
        final LinearLayout trigRow = Ui.row(c);
        final TextView tapChip = Ui.pill(c, "短按即切", 0, 0);
        final TextView holdChip = Ui.pill(c, "长按才切", 0, 0);

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                if (keys.isEmpty()) {
                    keysView.setText("未设置");
                } else {
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < keys.size(); i++) {
                        if (i > 0) b.append(combo[0] == Hotkeys.COMBO_SEQ ? " → " : " + ");
                        b.append(Keys.name(keys.get(i)));
                    }
                    if (trig[0] == Hotkeys.TRIG_HOLD) b.append(" · 长按 ").append(hold[0]).append("ms");
                    keysView.setText(b.toString());
                }
                comboBox.setVisibility(keys.size() > 1 ? View.VISIBLE : View.GONE);
                holdBox.setVisibility(trig[0] == Hotkeys.TRIG_HOLD ? View.VISIBLE : View.GONE);
                styleChip(c, tapChip, trig[0] == Hotkeys.TRIG_TAP);
                styleChip(c, holdChip, trig[0] == Hotkeys.TRIG_HOLD);
                styleChip(c, simChip, combo[0] == Hotkeys.COMBO_SIM);
                styleChip(c, seqChip, combo[0] == Hotkeys.COMBO_SEQ);
            }
        };
        tapChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { trig[0] = Hotkeys.TRIG_TAP; refresh.run(); }
        });
        holdChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { trig[0] = Hotkeys.TRIG_HOLD; refresh.run(); }
        });
        trigRow.addView(tapChip);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
        hlp.leftMargin = Ui.dp(c, 6);
        trigRow.addView(holdChip, hlp);

        card.addView(trigTitle);
        card.addView(trigRow);
        card.addView(holdBox);
        card.addView(comboBox);

        // 录制 / 清除
        LinearLayout ops = Ui.row(c);
        ops.setPadding(0, Ui.dp(c, 10), 0, 0);
        final TextView rec = Ui.button(c, "录制按键", false, 42);
        final TextView clear = Ui.button(c, "清除", false, 42);
        ops.addView(rec, new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1);
        clp.leftMargin = Ui.dp(c, 8);
        ops.addView(clear, clp);
        card.addView(ops);

        final MapService.KeyCapture[] holder = new MapService.KeyCapture[1];
        final Runnable stopRec = new Runnable() {
            @Override public void run() {
                if (holder[0] != null) {
                    if (MapService.liveCapture == holder[0]) MapService.liveCapture = null;
                    holder[0] = null;
                }
                rec.setText("录制按键");
            }
        };
        rec.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (holder[0] != null) { stopRec.run(); return; }
                if (MapService.I == null) { Notif.toast(c, "先开启无障碍服务"); return; }
                keys.clear();
                refresh.run();
                rec.setText("按任意键…（3 秒）");
                MapService.KeyCapture cap = new MapService.KeyCapture() {
                    @Override public void onCaptured(final int code) {
                        h.post(new Runnable() {
                            @Override public void run() {
                                if (code == KeyEvent.KEYCODE_BACK) { stopRec.run(); return; }
                                if (keys.size() >= 4) return;
                                if (!keys.contains(code)) keys.add(code);
                                refresh.run();
                            }
                        });
                    }
                };
                holder[0] = cap;
                MapService.liveCapture = cap;
                h.postDelayed(new Runnable() {
                    @Override public void run() { if (holder[0] == cap) stopRec.run(); }
                }, 3000);
            }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { keys.clear(); refresh.run(); }
        });

        LinearLayout btns = Ui.row(c);
        btns.setPadding(0, Ui.dp(c, 12), 0, 0);
        TextView cancel = Ui.button(c, "取消", false, 42);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        btns.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1));
        TextView save = Ui.button(c, "保存", true, 42);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Hotkeys.Hk hk = new Hotkeys.Hk();
                int[] arr = new int[keys.size()];
                for (int i = 0; i < arr.length; i++) arr[i] = keys.get(i);
                hk.keys = arr;
                hk.combo = combo[0];
                hk.trig = trig[0];
                hk.holdMs = hold[0];
                if (hk.valid()) Hotkeys.set(c, pkg, layout, hk);
                else Hotkeys.clear(c, pkg, layout);
                d.dismiss();
                Notif.toast(c, hk.valid() ? "热键：" + hk.label() : "已清除热键");
                if (onDone != null) onDone.run();
            }
        });
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1);
        svlp.leftMargin = Ui.dp(c, 8);
        btns.addView(save, svlp);
        card.addView(btns);

        refresh.run();

        LimitScrollView sv = new LimitScrollView(c);
        sv.maxHeight = Math.round(c.getResources().getDisplayMetrics().heightPixels * 0.72f);
        sv.addView(card);
        d.setContentView(sv);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface di) {
                if (holder[0] != null && MapService.liveCapture == holder[0]) MapService.liveCapture = null;
            }
        });

        Window w = d.getWindow();
        if (w != null) {
            try { w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); } catch (Throwable ignored) {}
            if (overlay) {
                try { w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY); } catch (Throwable ignored) {}
            }
        }
        d.setCanceledOnTouchOutside(true);
        d.show();
        KfDialog.track(d);
        try {
            w = d.getWindow();
            if (w != null) {
                int width = aw > 0 ? aw : Math.min(Ui.dp(c, 400),
                        c.getResources().getDisplayMetrics().widthPixels - Ui.dp(c, 30));
                w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
                if (aw > 0) {
                    w.setGravity(Gravity.TOP | Gravity.START);
                    WindowManager.LayoutParams at = w.getAttributes();
                    at.x = ax;
                    at.y = ay;
                    at.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
                    w.setAttributes(at);
                } else {
                    w.setGravity(Gravity.CENTER);
                }
                w.setDimAmount(0.35f);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            }
        } catch (Throwable ignored) {}
        Ui.noScrollbars(d.getWindow().getDecorView());
    }

    private static void styleChip(Context c, TextView chip, boolean on) {
        chip.setTextColor(on ? Ui.onGlass(Ui.ACCENT) : (Ui.dark ? 0xFFB9B9C9 : 0xFF55555F));
        chip.setBackground(on ? Ui.accentGlassBg(c, 12)
                : Ui.round(Ui.dark ? 0xFF2C2C34 : 0xFFF0EEFA, 12, c, 0, 0));
    }
}
