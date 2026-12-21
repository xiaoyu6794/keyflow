package com.dsh.keyflow;

import android.view.KeyEvent;

/** 按键码 → 可读名字。 */
public final class Keys {
    /** 鼠标按键的伪键码（接管鼠标后由捕获事件喂进来）。 */
    public static final int M_LEFT = -101;
    public static final int M_RIGHT = -102;
    public static final int M_MIDDLE = -103;
    public static final int M_BACK = -104;
    public static final int M_FORWARD = -105;

    private Keys() {}

    public static boolean isMouse(int code) {
        return code <= M_LEFT && code >= M_FORWARD;
    }

    public static boolean isGamepad(int code) {
        return (code >= KeyEvent.KEYCODE_BUTTON_A && code <= KeyEvent.KEYCODE_BUTTON_MODE)
                || (code >= KeyEvent.KEYCODE_BUTTON_1 && code <= KeyEvent.KEYCODE_BUTTON_16);
    }

    /** 从指针事件里认出鼠标按键（点上面那个输入框就行）；认不出返回 0。 */
    public static int codeOfEvent(android.view.MotionEvent e) {
        if (e == null) return 0;
        if ((e.getSource() & android.view.InputDevice.SOURCE_MOUSE) == 0) return 0;
        int a = e.getActionMasked();
        if (a == android.view.MotionEvent.ACTION_BUTTON_PRESS) return mouseCode(e.getActionButton());
        int st = e.getButtonState();
        if ((st & android.view.MotionEvent.BUTTON_PRIMARY) != 0) return M_LEFT;
        if ((st & android.view.MotionEvent.BUTTON_SECONDARY) != 0) return M_RIGHT;
        if ((st & android.view.MotionEvent.BUTTON_TERTIARY) != 0) return M_MIDDLE;
        if ((st & android.view.MotionEvent.BUTTON_BACK) != 0) return M_BACK;
        if ((st & android.view.MotionEvent.BUTTON_FORWARD) != 0) return M_FORWARD;
        return 0;
    }

    /** MotionEvent 的按键位 → 伪键码；不是鼠标键返回 0。 */
    public static int mouseCode(int button) {
        switch (button) {
            case android.view.MotionEvent.BUTTON_PRIMARY: return M_LEFT;
            case android.view.MotionEvent.BUTTON_SECONDARY: return M_RIGHT;
            case android.view.MotionEvent.BUTTON_TERTIARY: return M_MIDDLE;
            case android.view.MotionEvent.BUTTON_BACK: return M_BACK;
            case android.view.MotionEvent.BUTTON_FORWARD: return M_FORWARD;
            default: return 0;
        }
    }

    public static String name(int code) {
        if (isMouse(code)) {
            switch (code) {
                case M_LEFT: return "鼠标左键";
                case M_RIGHT: return "鼠标右键";
                case M_MIDDLE: return "鼠标中键";
                case M_BACK: return "鼠标侧1";
                case M_FORWARD: return "鼠标侧2";
                default: break;
            }
        }
        switch (code) {
            case KeyEvent.KEYCODE_SPACE: return "空格";
            case KeyEvent.KEYCODE_ENTER: return "回车";
            case KeyEvent.KEYCODE_TAB: return "Tab";
            case KeyEvent.KEYCODE_DEL: return "退格";
            case KeyEvent.KEYCODE_ESCAPE: return "Esc";
            case KeyEvent.KEYCODE_SHIFT_LEFT: return "左Shift";
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return "右Shift";
            case KeyEvent.KEYCODE_CTRL_LEFT: return "左Ctrl";
            case KeyEvent.KEYCODE_CTRL_RIGHT: return "右Ctrl";
            case KeyEvent.KEYCODE_ALT_LEFT: return "左Alt";
            case KeyEvent.KEYCODE_ALT_RIGHT: return "右Alt";
            case KeyEvent.KEYCODE_META_LEFT: return "左Win";
            case KeyEvent.KEYCODE_META_RIGHT: return "右Win";
            case KeyEvent.KEYCODE_DPAD_UP: return "↑";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "↓";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "←";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "→";
            case KeyEvent.KEYCODE_DPAD_CENTER: return "确定";
            case KeyEvent.KEYCODE_MINUS: return "-";
            case KeyEvent.KEYCODE_EQUALS: return "=";
            case KeyEvent.KEYCODE_LEFT_BRACKET: return "[";
            case KeyEvent.KEYCODE_RIGHT_BRACKET: return "]";
            case KeyEvent.KEYCODE_BACKSLASH: return "\\";
            case KeyEvent.KEYCODE_SEMICOLON: return ";";
            case KeyEvent.KEYCODE_APOSTROPHE: return "'";
            case KeyEvent.KEYCODE_COMMA: return ",";
            case KeyEvent.KEYCODE_PERIOD: return ".";
            case KeyEvent.KEYCODE_SLASH: return "/";
            case KeyEvent.KEYCODE_GRAVE: return "`";
            case KeyEvent.KEYCODE_CAPS_LOCK: return "Caps";
            case KeyEvent.KEYCODE_INSERT: return "Ins";
            case KeyEvent.KEYCODE_MOVE_HOME: return "Home";
            case KeyEvent.KEYCODE_MOVE_END: return "End";
            case KeyEvent.KEYCODE_PAGE_UP: return "PgUp";
            case KeyEvent.KEYCODE_PAGE_DOWN: return "PgDn";
            case KeyEvent.KEYCODE_FORWARD_DEL: return "Del";
            case KeyEvent.KEYCODE_VOLUME_UP: return "音量+";
            case KeyEvent.KEYCODE_VOLUME_DOWN: return "音量-";
            case KeyEvent.KEYCODE_VOLUME_MUTE: return "静音";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: return "播放/暂停";
            case KeyEvent.KEYCODE_MEDIA_NEXT: return "下一曲";
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: return "上一曲";
            default: break;
        }
        String s;
        try { s = KeyEvent.keyCodeToString(code); } catch (Throwable t) { return "KEY" + code; }
        if (s == null) return "KEY" + code;
        if (s.startsWith("KEYCODE_")) s = s.substring(8);
        return s.replace('_', ' ');
    }

    public static String modeName(int mode) {
        switch (mode) {
            case MapItem.MODE_HOLD: return "按住";
            case MapItem.MODE_REPEAT: return "连点";
            case MapItem.MODE_DRAG: return "拖动";
            default: return "点击";
        }
    }
}
