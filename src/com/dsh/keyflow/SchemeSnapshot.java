package com.dsh.keyflow;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 每个应用方案的「第一次键位」快照，用于方案重置。 */
public final class SchemeSnapshot {
    private static final String KEY = "scheme_first";
    private SchemeSnapshot() {}

    private static String slot(String pkg, String layout) {
        String p = pkg == null ? "" : pkg;
        String l = (layout == null || layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : layout;
        return p + "\n" + l;
    }

    private static JSONObject root(Context c) {
        try {
            String s = Cfg.sp(c).getString(KEY, "{}");
            return new JSONObject(s == null ? "{}" : s);
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    /** 第一次打开/修改某方案时，把当前键位记为这个方案的初始键位。 */
    public static void ensure(Context c, String pkg, String layout) {
        try {
            String k = slot(pkg, layout);
            JSONObject r = root(c);
            if (r.has(k)) return;
            List<MapItem> snap = new ArrayList<>();
            String lay = (layout == null || layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : layout;
            for (MapItem m : Cfg.items(c)) {
                String ml = (m.layout == null || m.layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : m.layout;
                if (!Cfg.inPkg(m, pkg) || !lay.equals(ml)) continue;
                snap.add(m);
            }
            if (snap.isEmpty()) return;
            JSONArray a = new JSONArray();
            for (MapItem m : snap) a.put(m.toJson());
            r.put(k, a);
            Cfg.sp(c).edit().putString(KEY, r.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static boolean has(Context c, String pkg, String layout) {
        try {
            return root(c).has(slot(pkg, layout));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void forget(Context c, String pkg, String layout) {
        try {
            JSONObject r = root(c);
            String k = slot(pkg, layout);
            if (!r.has(k)) return;
            r.remove(k);
            Cfg.sp(c).edit().putString(KEY, r.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static void rename(Context c, String pkg, String from, String to) {
        try {
            JSONObject r = root(c);
            String a = slot(pkg, from);
            String b = slot(pkg, to);
            if (!r.has(a)) return;
            if (!r.has(b)) r.put(b, r.opt(a));
            r.remove(a);
            Cfg.sp(c).edit().putString(KEY, r.toString()).apply();
        } catch (Throwable ignored) {}
    }

    /** 把当前方案恢复为第一次键位快照，返回恢复数量；没有快照返回 -1。 */
    public static int reset(Context c, String pkg, String layout) {
        try {
            String lay = (layout == null || layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : layout;
            JSONObject r = root(c);
            String k = slot(pkg, lay);
            if (!r.has(k)) return -1;
            JSONArray a = r.optJSONArray(k);
            if (a == null) return -1;
            List<MapItem> snap = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                MapItem m = MapItem.from(a.optJSONObject(i));
                if (m != null) snap.add(m);
            }
            List<MapItem> all = Cfg.items(c);
            for (int i = all.size() - 1; i >= 0; i--) {
                MapItem m = all.get(i);
                String ml = (m.layout == null || m.layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : m.layout;
                if (!lay.equals(ml) || !Cfg.inPkg(m, pkg)) continue;
                String remain = removePkg(m.pkgs, pkg);
                if (remain.length() == 0) all.remove(i);
                else m.pkgs = remain;
            }
            int next = Cfg.nextId(c);
            for (MapItem m : snap) {
                m.id = next++;
                m.layout = lay;
                m.pkgs = pkg == null ? "" : pkg;
                all.add(m);
            }
            Cfg.saveItems(c, all);
            Cfg.switchLayout(c, pkg == null ? "" : pkg, lay);
            return snap.size();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String removePkg(String pkgs, String pkg) {
        StringBuilder b = new StringBuilder();
        if (pkgs == null) return "";
        for (String s : pkgs.split(",")) {
            String t = s.trim();
            if (t.length() == 0 || t.equals(pkg)) continue;
            if (b.length() > 0) b.append(',');
            b.append(t);
        }
        return b.toString();
    }
}
