package com.keyflow;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashMap;
import java.util.Map;

/* loaded from: classes.dex */
public final class Hotkeys {
    public static final int COMBO_SEQ = 1;
    public static final int COMBO_SIM = 0;
    public static final int TRIG_HOLD = 1;
    public static final int TRIG_TAP = 0;

    public static final class Hk {
        public int[] keys = new int[0];
        public int combo = 0;
        public int trig = 0;
        public int holdMs = 400;

        public boolean valid() {
            return this.keys != null && this.keys.length > 0;
        }

        public String label() {
            if (!valid()) {
                return "未设置";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < this.keys.length; i++) {
                if (i > 0) {
                    sb.append(this.combo == 1 ? " → " : " + ");
                }
                sb.append(Keys.name(this.keys[i]));
            }
            if (this.trig == 1) {
                sb.append(" · 长按 ").append(this.holdMs).append("ms");
            }
            return sb.toString();
        }

        public String encode() {
            if (!valid()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < this.keys.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(this.keys[i]);
            }
            sb.append('|').append(this.combo).append('|').append(this.trig).append('|').append(this.holdMs);
            return sb.toString();
        }

        public static Hk decode(String str) {
            String[] split;
            Hk hk = new Hk();
            if (str == null || str.length() == 0) {
                return hk;
            }
            try {
                split = str.split("\\|");
            } catch (Throwable th) {
                return hk;
            }
            if (split != null && split.length >= 1) {
                if (split[0].length() != 0) {
                    String[] split2 = split[0].split(",");
                    int[] iArr = new int[split2.length];
                    for (int i = 0; i < split2.length; i++) {
                        iArr[i] = Integer.parseInt(split2[i].trim());
                    }
                    hk.keys = iArr;
                    if (split.length > 1) {
                        hk.combo = Integer.parseInt(split[1]);
                    }
                    if (split.length > 2) {
                        hk.trig = Integer.parseInt(split[2]);
                    }
                    if (split.length > 3) {
                        hk.holdMs = Cfg.clamp(Integer.parseInt(split[3]), 150, 1200);
                    }
                    return hk;
                }
            }
            return hk;
        }
    }

    private Hotkeys() {
    }

    private static String prefKey(String str, String str2) {
        StringBuilder append = new StringBuilder().append("hk|");
        if (str == null) {
            str = "";
        }
        StringBuilder append2 = append.append(str).append("|");
        if (str2 == null) {
            str2 = "";
        }
        return append2.append(str2).toString();
    }

    public static Hk get(Context context, String str, String str2) {
        return Hk.decode(Cfg.sp(context).getString(prefKey(str, str2), ""));
    }

    public static void set(Context context, String str, String str2, Hk hk) {
        Cfg.sp(context).edit().putString(prefKey(str, str2), hk == null ? "" : hk.encode()).apply();
    }

    public static void clear(Context context, String str, String str2) {
        Cfg.sp(context).edit().remove(prefKey(str, str2)).apply();
    }

    public static void rename(Context context, String str, String str2, String str3) {
        if (str2 == null || str3 == null || str2.equals(str3)) {
            return;
        }
        Hk hk = get(context, str, str2);
        if (hk.valid()) {
            set(context, str, str3, hk);
        }
        clear(context, str, str2);
    }

    public static void clearPackage(Context context, String str) {
        if (str == null) {
            return;
        }
        String str2 = "hk|" + str + "|";
        try {
            SharedPreferences.Editor editor = null;
            for (String str3 : Cfg.sp(context).getAll().keySet()) {
                if (str3 != null && str3.startsWith(str2)) {
                    if (editor == null) {
                        editor = Cfg.sp(context).edit();
                    }
                    editor.remove(str3);
                }
            }
            if (editor != null) {
                editor.apply();
            }
        } catch (Throwable th) {
        }
    }

    public static Map<String, Hk> all(Context context, String str) {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        if (str == null || str.length() == 0) {
            return linkedHashMap;
        }
        for (String str2 : Cfg.layouts(context, str)) {
            Hk hk = get(context, str, str2);
            if (hk.valid()) {
                linkedHashMap.put(str2, hk);
            }
        }
        return linkedHashMap;
    }
}
