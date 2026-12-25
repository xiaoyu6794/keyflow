package com.keyflow;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 方案热键：每个（应用 + 方案）各存一条，按下（或按组合）就切到那套方案。
 * 存储串格式：key,key,key|组合方式|触发方式|长按时长
 */
public final class Hotkeys {
    public static final int COMBO_SIM = 0;   // 同时按
    public static final int COMBO_SEQ = 1;   // 顺序按
    public static final int TRIG_TAP = 0;    // 短按即切
    public static final int TRIG_HOLD = 1;   // 按住够久才切

    public static final class Hk {
        public int[] keys = new int[0];
        public int combo = COMBO_SIM;
        public int trig = TRIG_TAP;
        public int holdMs = 400;

        public boolean valid() { return keys != null && keys.length > 0; }

        public String label() {
            if (!valid()) return "未设置";
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < keys.length; i++) {
                if (i > 0) b.append(combo == COMBO_SEQ ? " → " : " + ");
                b.append(Keys.name(keys[i]));
            }
            if (trig == TRIG_HOLD) b.append(" · 长按 ").append(holdMs).append("ms");
            return b.toString();
        }

        public String encode() {
            if (!valid()) return "";
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < keys.length; i++) {
                if (i > 0) b.append(',');
                b.append(keys[i]);
            }
            b.append('|').append(combo).append('|').append(trig).append('|').append(holdMs);
            return b.toString();
        }

        public static Hk decode(String s) {
            Hk hk = new Hk();
            if (s == null || s.length() == 0) return hk;
            try {
                String[] part = s.split("\\|");
                if (part.length < 1 || part[0].length() == 0) return hk;
                String[] ks = part[0].split(",");
                int[] arr = new int[ks.length];
                for (int i = 0; i < ks.length; i++) arr[i] = Integer.parseInt(ks[i].trim());
                hk.keys = arr;
                if (part.length > 1) hk.combo = Integer.parseInt(part[1]);
                if (part.length > 2) hk.trig = Integer.parseInt(part[2]);
                if (part.length > 3) hk.holdMs = Cfg.clamp(Integer.parseInt(part[3]), 150, 1200);
            } catch (Throwable ignored) {}
            return hk;
        }
    }

    private Hotkeys() {}

    private static String prefKey(String pkg, String layout) {
        return "hk|" + (pkg == null ? "" : pkg) + "|" + (layout == null ? "" : layout);
    }

    public static Hk get(Context c, String pkg, String layout) {
        return Hk.decode(Cfg.sp(c).getString(prefKey(pkg, layout), ""));
    }

    public static void set(Context c, String pkg, String layout, Hk hk) {
        Cfg.sp(c).edit().putString(prefKey(pkg, layout), hk == null ? "" : hk.encode()).apply();
    }

    public static void clear(Context c, String pkg, String layout) {
        Cfg.sp(c).edit().remove(prefKey(pkg, layout)).apply();
    }

    /** 该应用下所有已设热键的方案：方案名 → 热键。 */
    public static Map<String, Hk> all(Context c, String pkg) {
        Map<String, Hk> out = new LinkedHashMap<>();
        if (pkg == null || pkg.length() == 0) return out;
        for (String layout : Cfg.layouts(c, pkg)) {
            Hk hk = get(c, pkg, layout);
            if (hk.valid()) out.put(layout, hk);
        }
        return out;
    }
}
