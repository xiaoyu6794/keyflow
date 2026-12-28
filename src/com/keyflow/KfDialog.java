package com.keyflow;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public final class KfDialog {
    private static final List<Dialog> LIVE = new ArrayList();

    public interface Action {
        void run();
    }

    public interface InputAction {
        void onText(String str);
    }

    public interface IntAction {
        void onValue(int i);
    }

    public interface OnItem {
        void onItem(int i);
    }

    public static void track(Dialog dialog) {
        if (dialog == null) {
            return;
        }
        if (LIVE.size() > 16) {
            LIVE.clear();
        }
        LIVE.add(dialog);
    }

    public static void dismissAll() {
        Iterator it = new ArrayList(LIVE).iterator();
        while (it.hasNext()) {
            Dialog dialog = (Dialog) it.next();
            try {
                if (dialog.isShowing()) {
                    dialog.dismiss();
                }
            } catch (Throwable th) {
            }
        }
        LIVE.clear();
    }

    private KfDialog() {
    }

    public static Dialog message(Context context, boolean z, String str, String str2, String str3, Action action, String str4, Action action2) {
        return message(context, z, str, str2, str3, action, str4, action2, 0.0f);
    }

    public static Dialog message(Context context, boolean z, String str, String str2, String str3, final Action action, String str4, final Action action2, float f) {
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(1);
        LinearLayout card = card(context, str);
        if (str2 != null && str2.length() > 0) {
            TextView text = Ui.text(context, str2, 12.0f, Ui.SUB, false);
            text.setLineSpacing(Ui.dp(context, 2.0f), 1.0f);
            text.setPadding(0, Ui.dp(context, 8.0f), 0, Ui.dp(context, 4.0f));
            card.addView(text);
        }
        LinearLayout row = Ui.row(context);
        row.setPadding(0, Ui.dp(context, 12.0f), 0, 0);
        if (str4 != null) {
            TextView button = Ui.button(context, str4, false, 44);
            button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.1
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialog.dismiss();
                    if (action2 != null) {
                        action2.run();
                    }
                }
            });
            row.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(context, 44.0f), 1.0f));
        }
        if (str3 != null) {
            TextView button2 = Ui.button(context, str3, true, 44);
            button2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.2
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialog.dismiss();
                    if (action != null) {
                        action.run();
                    }
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, Ui.dp(context, 44.0f), 1.0f);
            if (str4 != null) {
                layoutParams.leftMargin = Ui.dp(context, 8.0f);
            }
            row.addView(button2, layoutParams);
        }
        if (row.getChildCount() > 0) {
            card.addView(row);
        }
        dialog.setContentView(scroll(context, card, f));
        show(context, dialog, z, f);
        return dialog;
    }

    public static Dialog items(Context context, boolean z, String str, String[] strArr, OnItem onItem, String str2) {
        return items(context, z, str, strArr, onItem, str2, 0.0f);
    }

    public static Dialog items(Context context, boolean z, String str, String[] strArr, final OnItem onItem, String str2, float f) {
        boolean z2;
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(1);
        LinearLayout card = card(context, str);
        int i = 0;
        while (i < strArr.length) {
            final int idx = i;
            String str3 = strArr[i];
            if (str3.contains("删除") || str3.contains("清空")) {
                z2 = true;
            } else {
                z2 = false;
            }
            TextView text = Ui.text(context, str3, 14.0f, z2 ? Ui.RED : Ui.INK, true);
            text.setPadding(Ui.dp(context, 14.0f), Ui.dp(context, 13.0f), Ui.dp(context, 14.0f), Ui.dp(context, 13.0f));
            text.setBackground(Ui.chip(context, 14.0f));
            text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.3
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialog.dismiss();
                    if (onItem != null) {
                        onItem.onItem(idx);
                    }
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = Ui.dp(context, i == 0 ? 10.0f : 9.0f);
            card.addView(text, layoutParams);
            i++;
        }
        if (str2 != null) {
            TextView text2 = Ui.text(context, str2, 13.0f, Ui.ACCENT, true);
            text2.setGravity(8388613);
            text2.setPadding(0, Ui.dp(context, 12.0f), 0, 0);
            text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialog.dismiss();
                }
            });
            card.addView(text2);
        }
        dialog.setContentView(scroll(context, card, f));
        show(context, dialog, z, f);
        return dialog;
    }

    public static Dialog input(Context context, boolean z, String str, String str2, String str3, String str4, InputAction inputAction) {
        return input(context, z, str, str2, str3, str4, null, inputAction);
    }

    public static Dialog input(Context context, boolean z, String str, String str2, String str3, String str4, Action action, InputAction inputAction) {
        return input(context, z, str, str2, str3, str4, action, inputAction, false);
    }

    public static Dialog codeInput(Context context, boolean z, String str, String str2, String str3, InputAction inputAction) {
        return input(context, z, str, "", str2, str3, null, inputAction, true);
    }

    private static Dialog input(Context context, boolean z, String str, String str2, String str3, String str4, final Action action, final InputAction inputAction, boolean z2) {
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(1);
        LinearLayout card = card(context, str);
        final EditText editText = new EditText(context);
        editText.setSingleLine(!z2);
        if (str2 != null) {
            editText.setText(str2);
        }
        if (str3 != null) {
            editText.setHint(str3);
        }
        editText.setTextColor(Ui.INK);
        editText.setHintTextColor(Ui.FAINT);
        editText.setInputType((z2 ? 131072 : 0) | 1);
        if (z2) {
            editText.setMinLines(4);
            editText.setMaxLines(8);
            editText.setGravity(8388659);
        }
        editText.setBackground(Ui.round(Ui.LAV, 14.0f, context, 0, 0.0f));
        editText.setPadding(Ui.dp(context, 14.0f), Ui.dp(context, 12.0f), Ui.dp(context, 14.0f), Ui.dp(context, 12.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(context, 8.0f);
        card.addView(editText, layoutParams);
        LinearLayout row = Ui.row(context);
        row.setPadding(0, Ui.dp(context, 12.0f), 0, 0);
        TextView button = Ui.button(context, "取消", false, 44);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialog.dismiss();
                if (action != null) {
                    action.run();
                }
            }
        });
        row.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(context, 44.0f), 1.0f));
        TextView button2 = Ui.button(context, str4, true, 44);
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String trim = editText.getText().toString().trim();
                dialog.dismiss();
                if (inputAction != null) {
                    inputAction.onText(trim);
                }
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(context, 44.0f), 1.0f);
        layoutParams2.leftMargin = Ui.dp(context, 8.0f);
        row.addView(button2, layoutParams2);
        card.addView(row);
        dialog.setContentView(scroll(context, card, 0.0f));
        show(context, dialog, z, 0.0f);
        return dialog;
    }

    public static Dialog number(Context context, boolean z, String str, String str2, int i, final int i2, final int i3, final IntAction intAction) {
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(1);
        LinearLayout card = card(context, str);
        if (str2 != null && str2.length() > 0) {
            TextView text = Ui.text(context, str2, 12.0f, Ui.SUB, false);
            text.setPadding(0, Ui.dp(context, 6.0f), 0, 0);
            card.addView(text);
        }
        final EditText editText = new EditText(context);
        editText.setSingleLine(true);
        editText.setText(String.valueOf(i));
        editText.setSelection(editText.getText().length());
        editText.setTextColor(Ui.INK);
        editText.setTextSize(20.0f);
        editText.setGravity(17);
        editText.setInputType(2);
        editText.setBackground(Ui.round(Ui.LAV, 14.0f, context, 0, 0.0f));
        editText.setPadding(Ui.dp(context, 14.0f), Ui.dp(context, 10.0f), Ui.dp(context, 14.0f), Ui.dp(context, 10.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(context, 12.0f);
        card.addView(editText, layoutParams);
        LinearLayout row = Ui.row(context);
        row.setPadding(0, Ui.dp(context, 14.0f), 0, 0);
        TextView button = Ui.button(context, "取消", false, 46);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialog.dismiss();
            }
        });
        row.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(context, 46.0f), 1.0f));
        TextView button2 = Ui.button(context, "确认", true, 46);
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.KfDialog.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                int i4;
                try {
                    i4 = Integer.parseInt(editText.getText().toString().trim());
                } catch (Throwable th) {
                    i4 = i2;
                }
                if (i4 < i2) {
                    i4 = i2;
                }
                if (i4 > i3) {
                    i4 = i3;
                }
                dialog.dismiss();
                if (intAction != null) {
                    intAction.onValue(i4);
                }
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(context, 46.0f), 1.0f);
        layoutParams2.leftMargin = Ui.dp(context, 10.0f);
        row.addView(button2, layoutParams2);
        card.addView(row);
        dialog.setContentView(scroll(context, card, 0.0f));
        show(context, dialog, z, 0.0f);
        return dialog;
    }

    private static LinearLayout card(Context context, String str) {
        LinearLayout col = Ui.col(context);
        col.setBackground(Ui.sheet(context, 26.0f));
        col.setPadding(Ui.dp(context, 18.0f), Ui.dp(context, 16.0f), Ui.dp(context, 18.0f), Ui.dp(context, 12.0f));
        if (str != null && str.length() > 0) {
            col.addView(Ui.text(context, str, 18.0f, Ui.INK, true));
        }
        return col;
    }

    private static ScrollView scroll(Context context, LinearLayout linearLayout, float f) {
        LimitScrollView limitScrollView = new LimitScrollView(context);
        if (f > 0.0f) {
            limitScrollView.maxHeight = Math.max(Ui.dp(context, 160.0f), Math.round(context.getResources().getDisplayMetrics().heightPixels * f));
        }
        limitScrollView.setBackground(linearLayout.getBackground());
        limitScrollView.setClipToOutline(true);
        linearLayout.setBackground(null);
        limitScrollView.addView(linearLayout);
        return limitScrollView;
    }

    private static void show(Context context, Dialog dialog, boolean z, float f) {
        Window window = dialog.getWindow();
        if (window != null && z) {
            try {
                window.setType(2038);
            } catch (Throwable th) {
            }
        }
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (z) {
            track(dialog);
        }
        try {
            Ui.noScrollbars(dialog.getWindow().getDecorView());
        } catch (Throwable th2) {
        }
        try {
            Window window2 = dialog.getWindow();
            if (window2 != null) {
                window2.setBackgroundDrawable(new ColorDrawable(0));
                int min = Math.min(Ui.dp(context, 430.0f), context.getResources().getDisplayMetrics().widthPixels - Ui.dp(context, 28.0f));
                if (f > 0.0f) {
                    window2.setGravity(17);
                }
                window2.setLayout(min, -2);
                window2.setDimAmount(0.45f);
                window2.addFlags(2);
            }
        } catch (Throwable th3) {
        }
    }
}
