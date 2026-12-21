package com.dsh.keyflow;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 按键设备标签：按键类型优先；键盘/鼠标/手柄使用固定且互不相同的颜色。 */
public final class DeviceLabel {
    public static final int COLOR_KEYBOARD = 0xFF6D4C41;
    public static final int COLOR_MOUSE = 0xFFC62828;
    public static final int COLOR_GAMEPAD = 0xFF455A64;

    private DeviceLabel() {}

    public static String text(MapItem m) {
        if (m == null) return "";
        if (Keys.isMouse(m.keyCode)) return "鼠标";
        if (Keys.isGamepad(m.keyCode)) return "手柄";
        return "键盘";
    }

    public static int color(MapItem m) {
        if (m != null && Keys.isMouse(m.keyCode)) return COLOR_MOUSE;
        if (m != null && Keys.isGamepad(m.keyCode)) return COLOR_GAMEPAD;
        return COLOR_KEYBOARD;
    }

    public static void add(LinearLayout row, Context c, MapItem m) {
        if (row == null || c == null || m == null) return;
        String label = text(m);
        int color = color(m);
        TextView tag = Ui.text(c, label, 9.5f, color, true);
        tag.setBackground(Ui.round(0x00FFFFFF, 9, c, color, 1f));
        tag.setPadding(Ui.dp(c, 6), Ui.dp(c, 2), Ui.dp(c, 6), Ui.dp(c, 2));
        tag.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(c, 6);
        row.addView(tag, lp);
    }
}
