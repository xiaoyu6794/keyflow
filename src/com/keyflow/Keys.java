package com.keyflow;

import android.view.KeyEvent;
import android.view.MotionEvent;

/* loaded from: classes.dex */
public final class Keys {
    public static final int M_BACK = -104;
    public static final int M_FORWARD = -105;
    public static final int M_LEFT = -101;
    public static final int M_MIDDLE = -103;
    public static final int M_RIGHT = -102;

    private Keys() {
    }

    public static boolean isMouse(int i) {
        return i <= -101 && i >= -105;
    }

    public static boolean isGamepad(int i) {
        return (i >= 96 && i <= 110) || (i >= 188 && i <= 203);
    }

    public static int codeOfEvent(MotionEvent motionEvent) {
        if (motionEvent == null || (motionEvent.getSource() & 8194) == 0) {
            return 0;
        }
        if (motionEvent.getActionMasked() == 11) {
            return mouseCode(motionEvent.getActionButton());
        }
        int buttonState = motionEvent.getButtonState();
        if ((buttonState & 1) != 0) {
            return M_LEFT;
        }
        if ((buttonState & 2) != 0) {
            return M_RIGHT;
        }
        if ((buttonState & 4) != 0) {
            return M_MIDDLE;
        }
        if ((buttonState & 8) != 0) {
            return M_BACK;
        }
        if ((buttonState & 16) != 0) {
            return M_FORWARD;
        }
        return 0;
    }

    public static int mouseCode(int i) {
        switch (i) {
            case 1:
                return M_LEFT;
            case 2:
                return M_RIGHT;
            case 4:
                return M_MIDDLE;
            case Ico.SHIELD /* 8 */:
                return M_BACK;
            case Ico.SUN /* 16 */:
                return M_FORWARD;
            default:
                return 0;
        }
    }

    public static String name(int i) {
        if (isMouse(i)) {
            switch (i) {
                case M_FORWARD /* -105 */:
                    return "鼠标侧2";
                case M_BACK /* -104 */:
                    return "鼠标侧1";
                case M_MIDDLE /* -103 */:
                    return "鼠标中键";
                case M_RIGHT /* -102 */:
                    return "鼠标右键";
                case M_LEFT /* -101 */:
                    return "鼠标左键";
            }
        }
        switch (i) {
            case Ico.CODE /* 19 */:
                return "↑";
            case Ico.HOTKEY /* 20 */:
                return "↓";
            case Ico.EYE /* 21 */:
                return "←";
            case Ico.REC /* 22 */:
                return "→";
            case Ico.RESET /* 23 */:
                return "确定";
            case Ico.FLAKE /* 24 */:
                return "音量+";
            case Ico.GRAIN /* 25 */:
                return "音量-";
            case 55:
                return ",";
            case 56:
                return ".";
            case 57:
                return "左Alt";
            case 58:
                return "右Alt";
            case 59:
                return "左Shift";
            case 60:
                return "右Shift";
            case 61:
                return "Tab";
            case 62:
                return "空格";
            case 66:
                return "回车";
            case 67:
                return "退格";
            case 68:
                return "`";
            case 69:
                return "-";
            case 70:
                return "=";
            case 71:
                return "[";
            case 72:
                return "]";
            case 73:
                return "\\";
            case 74:
                return ";";
            case 75:
                return "'";
            case 76:
                return "/";
            case 85:
                return "播放/暂停";
            case 87:
                return "下一曲";
            case 88:
                return "上一曲";
            case 92:
                return "PgUp";
            case 93:
                return "PgDn";
            case 111:
                return "Esc";
            case 112:
                return "Del";
            case 113:
                return "左Ctrl";
            case 114:
                return "右Ctrl";
            case 115:
                return "Caps";
            case 117:
                return "左Win";
            case 118:
                return "右Win";
            case 122:
                return "Home";
            case 123:
                return "End";
            case 124:
                return "Ins";
            case 164:
                return "静音";
            default:
                try {
                    String keyCodeToString = KeyEvent.keyCodeToString(i);
                    if (keyCodeToString == null) {
                        return "KEY" + i;
                    }
                    if (keyCodeToString.startsWith("KEYCODE_")) {
                        keyCodeToString = keyCodeToString.substring(8);
                    }
                    return keyCodeToString.replace('_', ' ');
                } catch (Throwable th) {
                    return "KEY" + i;
                }
        }
    }

    public static String modeName(int i) {
        switch (i) {
            case 1:
                return "按住";
            case 2:
                return "连点";
            case 3:
                return "拖动";
            default:
                return "点击";
        }
    }
}
