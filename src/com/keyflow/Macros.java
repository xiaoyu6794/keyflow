package com.keyflow;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 宏：一串录好的点按 / 滑动，按顺序回放。按应用分开存。 */
public final class Macros {
    public static final int STEP_TAP = 0;
    public static final int STEP_SWIPE = 1;

    public static final class Step {
        public int type = STEP_TAP;
        public int x, y, x2, y2;
        public int dur = 40;      // 按住 / 滑动时长
        public int gap = 120;     // 相对上一步结束后的等待

        public JSONObject json() {
            JSONObject o = new JSONObject();
            try {
                o.put("t", type);
                o.put("x", x);
                o.put("y", y);
                o.put("x2", x2);
                o.put("y2", y2);
                o.put("d", dur);
                o.put("g", gap);
            } catch (Throwable ignored) {}
            return o;
        }

        public static Step from(JSONObject o) {
            if (o == null) return null;
            Step s = new Step();
            s.type = o.optInt("t", 0);
            s.x = o.optInt("x", 0);
            s.y = o.optInt("y", 0);
            s.x2 = o.optInt("x2", s.x);
            s.y2 = o.optInt("y2", s.y);
            s.dur = o.optInt("d", 40);
            s.gap = o.optInt("g", 120);
            return s;
        }
    }

    public static final class Macro {
        public int id;
        public String name = "";
        public boolean on = true;
        public int times = 1;
        public int speed = 100;    // 百分比，越大越快
        public int key = -1;       // 触发键，-1 表示还没绑
        public String layout = ""; // 录在哪套方案下，仅作提示
        public List<Step> steps = new ArrayList<>();

        public String sub() {
            String k = key < 0 ? "未绑键" : Keys.name(key);
            return steps.size() + " 步 · " + times + " 次 · " + key2(k);
        }

        private static String key2(String k) { return k; }

        public JSONObject json() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("n", name == null ? "" : name);
                o.put("on", on);
                o.put("t", times);
                o.put("sp", speed);
                o.put("k", key);
                o.put("ly", layout == null ? "" : layout);
                JSONArray a = new JSONArray();
                for (Step s : steps) a.put(s.json());
                o.put("s", a);
            } catch (Throwable ignored) {}
            return o;
        }

        public static Macro from(JSONObject o) {
            if (o == null) return null;
            Macro m = new Macro();
            m.id = o.optInt("id", 0);
            m.name = o.optString("n", "");
            m.on = o.optBoolean("on", true);
            m.times = Cfg.clamp(o.optInt("t", 1), 1, 999);
            m.speed = Cfg.clamp(o.optInt("sp", 100), 30, 300);
            m.key = o.optInt("k", -1);
            m.layout = o.optString("ly", "");
            JSONArray a = o.optJSONArray("s");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    Step s = Step.from(a.optJSONObject(i));
                    if (s != null) m.steps.add(s);
                }
            }
            return m;
        }
    }

    private Macros() {}

    private static String prefKey(String pkg) { return "mac|" + (pkg == null ? "" : pkg); }

    public static List<Macro> list(Context c, String pkg) {
        List<Macro> out = new ArrayList<>();
        String s = Cfg.sp(c).getString(prefKey(pkg), "");
        if (s == null || s.length() == 0) return out;
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                Macro m = Macro.from(a.optJSONObject(i));
                if (m != null) out.add(m);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static void save(Context c, String pkg, List<Macro> list) {
        JSONArray a = new JSONArray();
        for (Macro m : list) a.put(m.json());
        Cfg.sp(c).edit().putString(prefKey(pkg), a.toString()).apply();
    }

    public static Macro byId(Context c, String pkg, int id) {
        for (Macro m : list(c, pkg)) if (m.id == id) return m;
        return null;
    }

    public static void upsert(Context c, String pkg, Macro macro) {
        List<Macro> list = list(c, pkg);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == macro.id) { list.set(i, macro); found = true; break; }
        }
        if (!found) list.add(macro);
        save(c, pkg, list);
    }

    public static void remove(Context c, String pkg, int id) {
        List<Macro> list = list(c, pkg);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) list.remove(i);
        save(c, pkg, list);
    }

    public static int nextId(Context c, String pkg) {
        int n = 1;
        for (Macro m : list(c, pkg)) if (m.id >= n) n = m.id + 1;
        return n;
    }

    /** 这个键当前绑的是哪个宏（只认开着的）。 */
    public static Macro byKey(Context c, String pkg, int code) {
        for (Macro m : list(c, pkg)) if (m.on && m.key == code && !m.steps.isEmpty()) return m;
        return null;
    }
}
