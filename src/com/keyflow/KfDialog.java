package com.keyflow;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 统一键流风格的弹窗，替代系统默认的 AlertDialog。 */
public final class KfDialog {
    public interface OnItem { void onItem(int which); }
    public interface Action { void run(); }
    public interface InputAction { void onText(String text); }
    public interface IntAction { void onValue(int v); }

    // 悬浮窗里弹出来的这些窗都挂在一级面板上：面板一关，它们必须一起走，不能留孤儿
    private static final java.util.List<Dialog> LIVE = new java.util.ArrayList<>();

    public static void track(Dialog d) {
        if (d == null) return;
        if (LIVE.size() > 16) LIVE.clear();
        LIVE.add(d);
    }

    public static void dismissAll() {
        for (Dialog d : new java.util.ArrayList<>(LIVE)) {
            try {
                if (d.isShowing()) d.dismiss();
            } catch (Throwable ignored) {
            }
        }
        LIVE.clear();
    }

    private KfDialog() {}

    public static Dialog message(Context c, boolean overlay, String title, String msg,
                                 String positive, final Action posAction,
                                 String negative, final Action negAction) {
        return message(c, overlay, title, msg, positive, posAction, negative, negAction, 0f);
    }

    public static Dialog message(Context c, boolean overlay, String title, String msg,
                                 String positive, final Action posAction,
                                 String negative, final Action negAction, float hRatio) {
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = card(c, title);
        if (msg != null && msg.length() > 0) {
            TextView tv = Ui.text(c, msg, 12, Ui.SUB, false);
            tv.setLineSpacing(Ui.dp(c, 2), 1f);
            tv.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 4));
            card.addView(tv);
        }
        LinearLayout btns = Ui.row(c);
        btns.setPadding(0, Ui.dp(c, 12), 0, 0);
        if (negative != null) {
            TextView neg = Ui.button(c, negative, false, 44);
            neg.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    if (negAction != null) negAction.run();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1);
            btns.addView(neg, lp);
        }
        if (positive != null) {
            TextView pos = Ui.button(c, positive, true, 44);
            pos.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    if (posAction != null) posAction.run();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1);
            if (negative != null) lp.leftMargin = Ui.dp(c, 8);
            btns.addView(pos, lp);
        }
        if (btns.getChildCount() > 0) card.addView(btns);
        d.setContentView(scroll(c, card, hRatio));
        show(c, d, overlay, hRatio);
        return d;
    }

    public static Dialog items(Context c, boolean overlay, String title, String[] items,
                               final OnItem cb, String cancel) {
        return items(c, overlay, title, items, cb, cancel, 0f);
    }

    public static Dialog items(Context c, boolean overlay, String title, String[] items,
                               final OnItem cb, String cancel, float hRatio) {
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = card(c, title);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            String item = items[i];
            boolean danger = item.contains("删除") || item.contains("清空");
            TextView row = Ui.text(c, item, 14, danger ? Ui.RED : Ui.INK, true);
            row.setPadding(Ui.dp(c, 14), Ui.dp(c, 13), Ui.dp(c, 14), Ui.dp(c, 13));
            // 列表项要能和弹窗底色分得开：底色比弹窗亮一档 + 一圈细描边，
            // 之前 LAV 和 CARD 只差 4 个色阶，堆在一起像一整块（更新日志那种长列表尤其明显）
            row.setBackground(Ui.chip(c, 14));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    if (cb != null) cb.onItem(idx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(c, i == 0 ? 10 : 9);
            card.addView(row, lp);
        }
        if (cancel != null) {
            TextView close = Ui.text(c, cancel, 13, Ui.ACCENT, true);
            close.setGravity(android.view.Gravity.END);
            close.setPadding(0, Ui.dp(c, 12), 0, 0);
            close.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { d.dismiss(); }
            });
            card.addView(close);
        }
        d.setContentView(scroll(c, card, hRatio));
        show(c, d, overlay, hRatio);
        return d;
    }

    public static Dialog input(Context c, boolean overlay, String title, String initial,
                               String hint, String positive, final InputAction cb) {
        return input(c, overlay, title, initial, hint, positive, null, cb);
    }

    public static Dialog input(Context c, boolean overlay, String title, String initial,
                               String hint, String positive, final Action cancelAction,
                               final InputAction cb) {
        return input(c, overlay, title, initial, hint, positive, cancelAction, cb, false);
    }

    public static Dialog codeInput(Context c, boolean overlay, String title, String hint,
                                   String positive, final InputAction cb) {
        return input(c, overlay, title, "", hint, positive, null, cb, true);
    }

    private static Dialog input(Context c, boolean overlay, String title, String initial,
                                String hint, String positive, final Action cancelAction,
                                final InputAction cb, boolean multiline) {
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = card(c, title);
        final EditText et = new EditText(c);
        et.setSingleLine(!multiline);
        if (initial != null) et.setText(initial);
        if (hint != null) et.setHint(hint);
        et.setTextColor(Ui.INK);
        et.setHintTextColor(Ui.FAINT);
        et.setInputType(InputType.TYPE_CLASS_TEXT
                | (multiline ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        if (multiline) {
            et.setMinLines(4);
            et.setMaxLines(8);
            et.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        }
        et.setBackground(Ui.round(Ui.LAV, 14, c, 0, 0));
        et.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.topMargin = Ui.dp(c, 8);
        card.addView(et, elp);
        LinearLayout btns = Ui.row(c);
        btns.setPadding(0, Ui.dp(c, 12), 0, 0);
        TextView neg = Ui.button(c, "取消", false, 44);
        neg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                if (cancelAction != null) cancelAction.run();
            }
        });
        btns.addView(neg, new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1));
        TextView pos = Ui.button(c, positive, true, 44);
        pos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = et.getText().toString().trim();
                d.dismiss();
                if (cb != null) cb.onText(s);
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1);
        plp.leftMargin = Ui.dp(c, 8);
        btns.addView(pos, plp);
        card.addView(btns);
        d.setContentView(scroll(c, card, 0f));
        show(c, d, overlay, 0f);
        return d;
    }

    /** 数字输入：键流风格卡片（标题 + 一句范围说明 + 数字输入 + 取消/确认），不用系统弹窗。 */
    public static Dialog number(Context c, boolean overlay, String title, String hint,
                                int initial, final int min, final int max, final IntAction cb) {
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = card(c, title);
        if (hint != null && hint.length() > 0) {
            TextView tv = Ui.text(c, hint, 12, Ui.SUB, false);
            tv.setPadding(0, Ui.dp(c, 6), 0, 0);
            card.addView(tv);
        }
        final EditText et = new EditText(c);
        et.setSingleLine(true);
        et.setText(String.valueOf(initial));
        et.setSelection(et.getText().length());
        et.setTextColor(Ui.INK);
        et.setTextSize(20f);
        et.setGravity(android.view.Gravity.CENTER);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setBackground(Ui.round(Ui.LAV, 14, c, 0, 0));
        et.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.topMargin = Ui.dp(c, 12);
        card.addView(et, elp);
        LinearLayout btns = Ui.row(c);
        btns.setPadding(0, Ui.dp(c, 14), 0, 0);
        TextView neg = Ui.button(c, "取消", false, 46);
        neg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        btns.addView(neg, new LinearLayout.LayoutParams(0, Ui.dp(c, 46), 1));
        TextView pos = Ui.button(c, "确认", true, 46);
        pos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = et.getText().toString().trim();
                int num;
                try {
                    num = Integer.parseInt(s);
                } catch (Throwable t) {
                    num = min;
                }
                if (num < min) num = min;
                if (num > max) num = max;
                d.dismiss();
                if (cb != null) cb.onValue(num);
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, Ui.dp(c, 46), 1);
        plp.leftMargin = Ui.dp(c, 10);
        btns.addView(pos, plp);
        card.addView(btns);
        d.setContentView(scroll(c, card, 0f));
        show(c, d, overlay, 0f);
        return d;
    }

    private static LinearLayout card(Context c, String title) {
        LinearLayout card = Ui.col(c);
        card.setBackground(Ui.sheet(c, 26));          // 和页面卡片同一套玻璃材质
        card.setPadding(Ui.dp(c, 18), Ui.dp(c, 16), Ui.dp(c, 18), Ui.dp(c, 12));
        if (title != null && title.length() > 0) {
            card.addView(Ui.text(c, title, 18, Ui.INK, true));
        }
        return card;
    }

    private static ScrollView scroll(Context c, LinearLayout card, float hRatio) {
        LimitScrollView sv = new LimitScrollView(c);
        if (hRatio > 0f) {
            int screenH = c.getResources().getDisplayMetrics().heightPixels;
            sv.maxHeight = Math.max(Ui.dp(c, 160), Math.round(screenH * hRatio));
        }
        sv.setBackground(card.getBackground());
        sv.setClipToOutline(true);
        card.setBackground(null);
        sv.addView(card);
        return sv;
    }

    private static void show(Context c, Dialog d, boolean overlay, float hRatio) {
        Window w = d.getWindow();
        if (w != null && overlay) {
            try { w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY); } catch (Throwable ignored) {}
        }
        d.setCanceledOnTouchOutside(true);
        d.show();
        if (overlay) track(d);
        try { Ui.noScrollbars(d.getWindow().getDecorView()); } catch (Throwable ignored) {}
        try {
            w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                int max = Ui.dp(c, 430);
                int width = Math.min(max, c.getResources().getDisplayMetrics().widthPixels - Ui.dp(c, 28));
                int height = WindowManager.LayoutParams.WRAP_CONTENT;
                if (hRatio > 0f) {
                    w.setGravity(android.view.Gravity.CENTER);
                }
                w.setLayout(width, height);
                w.setDimAmount(0.45f);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            }
        } catch (Throwable ignored) {}
    }
}
