package com.dsh.keyflow;

import android.view.KeyEvent;

/** 按键码 → 可读名字。 */
public final class Keys {
    private Keys() {}

    public static String name(int code) {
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
