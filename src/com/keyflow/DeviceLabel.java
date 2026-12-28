package com.keyflow;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes.dex */
public final class DeviceLabel {
    public static final int COLOR_GAMEPAD = -12232092;
    public static final int COLOR_KEYBOARD = -9614271;
    public static final int COLOR_MOUSE = -3790808;

    private DeviceLabel() {
    }

    public static String text(MapItem mapItem) {
        return mapItem == null ? "" : Keys.isMouse(mapItem.keyCode) ? "鼠标" : Keys.isGamepad(mapItem.keyCode) ? "手柄" : "键盘";
    }

    public static int color(MapItem mapItem) {
        boolean z = Ui.dark;
        if (mapItem != null && Keys.isMouse(mapItem.keyCode)) {
            if (z) {
                return -24925;
            }
            return COLOR_MOUSE;
        }
        if (mapItem == null || !Keys.isGamepad(mapItem.keyCode)) {
            if (z) {
                return -2707046;
            }
            return COLOR_KEYBOARD;
        }
        if (z) {
            return -5717796;
        }
        return COLOR_GAMEPAD;
    }

    public static void add(LinearLayout linearLayout, Context context, MapItem mapItem) {
        if (linearLayout == null || context == null || mapItem == null) {
            return;
        }
        String text = text(mapItem);
        int color = color(mapItem);
        TextView text2 = Ui.text(context, text, 9.5f, color, true);
        text2.setBackground(Ui.round(16777215, 9.0f, context, color, 1.0f));
        text2.setPadding(Ui.dp(context, 6.0f), Ui.dp(context, 2.0f), Ui.dp(context, 6.0f), Ui.dp(context, 2.0f));
        text2.setSingleLine(true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.leftMargin = Ui.dp(context, 6.0f);
        linearLayout.addView(text2, layoutParams);
    }
}
