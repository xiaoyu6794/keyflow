package com.keyflow;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** SharedPreferences 配置。键位用一段 JSON 保存。 */
public final class Cfg {
    public static final String PREFS = "keyflow";
    /** 每个应用默认就有的一套键位。 */
    public static final String DEFAULT_LAYOUT = "方案1";
    public static final String ACT_A11Y = "a11y";
    public static final String ACT_SHIZUKU = "shizuku";
    private Cfg() {}

    private static boolean migrated = false;

    public static SharedPreferences sp(Context c) {
        SharedPreferences s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!migrated) {
            migrated = true;
            try { migrateDefaultLayout(s); } catch (Throwable ignored) {}
        }
        return s;
    }

    /** 老版本的默认方案叫「默认」，2.4.3 起叫「方案1」：一次性把存量键位和方案名改过来。 */
    private static void migrateDefaultLayout(SharedPreferences s) {
        if (s.getBoolean("mig_layout_name", false)) return;
        SharedPreferences.Editor ed = s.edit();
        String raw = s.getString("items", "[]");
        try {
            JSONArray a = new JSONArray(raw == null ? "[]" : raw);
            boolean ch = false;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && "默认".equals(o.optString("lyt", ""))) {
                    o.put("lyt", DEFAULT_LAYOUT);
                    ch = true;
                }
            }
            if (ch) ed.putString("items", a.toString());
        } catch (Throwable ignored) {}
        Map<String, ?> all = s.getAll();
        for (String k : all.keySet()) {
            Object v = all.get(k);
            if (!(v instanceof String)) continue;
            if (!k.startsWith("ly_") && !k.startsWith("lya_")) continue;
            if ("默认".equals(v)) {
                ed.putString(k, DEFAULT_LAYOUT);
                continue;
            }
            if (!k.startsWith("ly_")) continue;
            try {
                JSONArray la = new JSONArray((String) v);
                boolean ch = false;
                for (int i = 0; i < la.length(); i++) {
                    if ("默认".equals(la.optString(i, ""))) {
                        la.put(i, DEFAULT_LAYOUT);
                        ch = true;
                    }
                }
                if (ch) ed.putString(k, la.toString());
            } catch (Throwable ignored) {}
        }
        ed.putBoolean("mig_layout_name", true).apply();
    }

    public static int tapMs(Context c) { return clamp(sp(c).getInt("tap_ms", 28), 8, 150); }
    public static int repeatMs(Context c) { return clamp(sp(c).getInt("rep_ms", 90), 35, 400); }
    public static int watchdogSec(Context c) { return clamp(sp(c).getInt("dog_s", 90), 20, 600); }
    public static int rebuildMs(Context c) { return clamp(sp(c).getInt("rebuild_ms", 0), 0, 80); }
    /** 长按触发的判定时长（ms）：按住够久才触发。 */
    public static int trigHoldMs(Context c) { return clamp(sp(c).getInt("trig_hold_ms", 350), 100, 1200); }

    /** 鼠标视角的圆形活动范围：屏幕短边的百分比，0 = 不限。 */
    public static int mouseRangePct(Context c) { return clamp(sp(c).getInt("mouse_range_pct", 0), 0, 45); }
    /** 鼠标视角圆圈的圆心（屏幕像素）；-1 = 没定位过，用视野键位/屏幕中心。 */
    public static int viewRangePct(Context c) { return clamp(sp(c).getInt("view_range_pct", 0), 0, 45); }

    public static int viewCx(Context c) { return sp(c).getInt("view_cx", -1); }

    public static int viewCy(Context c) { return sp(c).getInt("view_cy", -1); }

    public static int mouseCx(Context c) { return sp(c).getInt("mouse_cx", -1); }
    public static int mouseCy(Context c) { return sp(c).getInt("mouse_cy", -1); }

    // ---- 卡键策略 ----
    public static boolean scanOn(Context c) { return sp(c).getBoolean("st_scan", true); }
    public static int scanMs(Context c) { return clamp(sp(c).getInt("st_scan_ms", 150), 50, 1000); }
    public static boolean timeoutOn(Context c) { return sp(c).getBoolean("st_timeout", false); }
    public static int timeoutMs(Context c) { return clamp(sp(c).getInt("st_timeout_ms", 5000), 1000, 30000); }
    public static boolean dark(Context c) { return sp(c).getBoolean("dark_mode", false); }
    public static boolean antiOn(Context c) { return sp(c).getBoolean("anti_dir", false); }
    public static int resetKey(Context c) { return sp(c).getInt("reset_key", -1); }
    public static boolean cleanOn(Context c) { return sp(c).getBoolean("st_clean", false); }
    public static int cleanGapMs(Context c) { return clamp(sp(c).getInt("st_clean_ms", 16), 8, 80); }
    public static boolean debounceOn(Context c) { return sp(c).getBoolean("st_db", true); }
    public static int debounceMs(Context c) { return clamp(sp(c).getInt("st_db_ms", 40), 0, 300); }
    public static int holdStyle(Context c) { return sp(c).getInt("hold_style", 0); }
    /** 卡片动画：固定 Q 弹（设置项已移除，旧配置一律按 Q 弹）。 */
    public static int cardAnim(Context c) { return 1; }

    /** 页面动画：叠化（默认）/ 滑入 / 续接（共享元素转场）。 */
    public static final String ANIM_FADE = "fade";
    public static final String ANIM_SLIDE = "slide";
    public static final String ANIM_CONTINUATION = "continuation";

    /** 页面动画模式。旧版本只存过 fade/slide，未知值一律按默认的叠化处理。 */
    /** 页面动画不再给用户选：优先续接（共享元素），不支持共享元素的页面回落叠化。 */
    public static String pageAnim(Context c) {
        return ANIM_CONTINUATION;
    }

    public static void setPageAnim(Context c, String v) {
        sp(c).edit().putString("anim", v == null ? ANIM_FADE : v).apply();
    }
    /** 输入注入方式：0=官方原版（只看激活方式，默认），1=只用无障碍。 */
    public static int injectMode(Context c) { return clamp(sp(c).getInt("inject_mode", 0), 0, 1); }
    public static void setInjectMode(Context c, int v) { sp(c).edit().putInt("inject_mode", clamp(v, 0, 1)).apply(); }

    /** 激活方式：a11y=手动开启无障碍，shizuku=用 Shizuku 自动开启无障碍服务。 */
    public static String actMode(Context c) {
        String v = sp(c).getString("act_mode", ACT_A11Y);
        return ACT_SHIZUKU.equals(v) ? ACT_SHIZUKU : ACT_A11Y;
    }
    public static boolean actShizuku(Context c) { return ACT_SHIZUKU.equals(actMode(c)); }
    public static int offsetX(Context c) { return sp(c).getInt("off_x", 0); }
    public static int offsetY(Context c) { return sp(c).getInt("off_y", 0); }
    public static boolean showMarkers(Context c) { return sp(c).getBoolean("markers", true); }
    public static boolean autoHideMarkers(Context c) { return sp(c).getBoolean("auto_hide", true); }
    public static boolean overlayOn(Context c) { return sp(c).getBoolean("overlay_on", false); }
    /** 打开已配置的应用（游戏进前台）时自动开启悬浮定位球。 */
    public static boolean autoFgOverlay(Context c) {
        android.content.SharedPreferences p = sp(c);
        if (!p.contains("auto_fg_overlay")) return p.getBoolean("auto_bg_overlay", true);
        return p.getBoolean("auto_fg_overlay", true);
    }
    public static int bubbleX(Context c) { return sp(c).getInt("bubble_x", -1); }
    public static int bubbleY(Context c) { return sp(c).getInt("bubble_y", -1); }
    public static int bubbleAlpha(Context c) { return clamp(sp(c).getInt("bubble_alpha", 92), 30, 100); }

    /** 自定义按键色；0 表示用默认蓝。 */
    public static int accent(Context c) { return sp(c).getInt("accent", 0); }

    // ---- 悬浮球闲置变淡 ----
    public static boolean idleDimOn(Context c) { return sp(c).getBoolean("idle_dim", true); }
    public static int idleDimSec(Context c) { return clamp(sp(c).getInt("idle_dim_s", 30), 5, 120); }
    public static int idleDimAlpha(Context c) { return clamp(sp(c).getInt("idle_dim_a", 45), 20, 90); }

    public static void setInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    public static void setBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }
    public static void setString(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }

    public static List<MapItem> items(Context c) {
        ArrayList<MapItem> out = new ArrayList<>();
        String s = sp(c).getString("items", "[]");
        try {
            JSONArray a = new JSONArray(s == null ? "[]" : s);
            for (int i = 0; i < a.length(); i++) {
                MapItem m = MapItem.from(a.optJSONObject(i));
                if (m != null) out.add(m);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static void saveItems(Context c, List<MapItem> items) {
        JSONArray a = new JSONArray();
        for (MapItem m : items) a.put(m.toJson());
        sp(c).edit().putString("items", a.toString()).apply();
        Backup.save(c);
    }

    public static MapItem find(List<MapItem> list, int id) {
        for (MapItem m : list) if (m.id == id) return m;
        return null;
    }

    public static MapItem find(Context c, int id) {
        return find(items(c), id);
    }

    public static void upsert(Context c, MapItem item) {
        List<MapItem> list = items(c);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == item.id) { list.set(i, item); found = true; break; }
        }
        if (!found) list.add(item);
        saveItems(c, list);
    }

    /** 包名串归一化：拆开、去空、去重、排序，方便比较两个「目标应用」是不是同一组。 */
    private static String normPkgs(String p) {
        if (p == null) return "";
        ArrayList<String> out = new ArrayList<>();
        for (String s : p.split(",")) {
            String t = s.trim();
            if (t.length() > 0 && !out.contains(t)) out.add(t);
        }
        java.util.Collections.sort(out);
        StringBuilder b = new StringBuilder();
        for (String s : out) {
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        return b.toString();
    }

    /**
     * 摇杆配置的方向键（ku/kd/kl/kr）同步进键位列表：
     * 同一个目标应用、同一个方案下没有就补一条「按住 + 方向」，已有就把方向标对。
     * 返回新补了几条。
     */
    public static int ensureDirKeys(Context c, MapItem wheel, String scopePkgs, String layout) {
        if (wheel == null) return 0;
        String scope = normPkgs(scopePkgs);
        String lay = (layout == null || layout.length() == 0) ? DEFAULT_LAYOUT : layout;
        List<MapItem> all = items(c);
        int next = 1;
        for (MapItem m : all) if (m.id >= next) next = m.id + 1;
        int created = 0;
        boolean changed = false;
        for (int d = 1; d <= 4; d++) {
            int code = wheel.dirKey(d);
            if (code < 0) continue;
            MapItem found = null;
            for (MapItem m : all) {
                if (m.kind != MapItem.KIND_KEY || m.keyCode != code) continue;
                if (!lay.equals(m.layout) || !scope.equals(normPkgs(m.pkgs))) continue;
                found = m;
                break;
            }
            // 同一个方向只留一个键
            for (MapItem m : all) {
                if (m == found || m.kind != MapItem.KIND_KEY || m.dir != d) continue;
                if (!lay.equals(m.layout) || !scope.equals(normPkgs(m.pkgs))) continue;
                m.dir = 0;
                changed = true;
            }
            if (found == null) {
                MapItem m = new MapItem();
                m.id = next++;
                m.kind = MapItem.KIND_KEY;
                m.keyCode = code;
                m.mode = MapItem.MODE_HOLD;
                m.dir = d;
                m.pkgs = scope;
                m.layout = lay;
                m.enabled = true;
                all.add(m);
                created++;
                changed = true;
            } else {
                if (found.dir != d) { found.dir = d; changed = true; }
                if (found.mode != MapItem.MODE_HOLD) { found.mode = MapItem.MODE_HOLD; changed = true; }
                if (!found.enabled) { found.enabled = true; changed = true; }
            }
        }
        if (changed) saveItems(c, all);
        return created;
    }

    /** 摇杆移动后，把它对应的四个方向键位置同步到圆心上下左右。 */
    public static void syncWheelDirPositions(Context c, MapItem wheel) {
        if (c == null || wheel == null || wheel.kind != MapItem.KIND_WHEEL) return;
        List<MapItem> all = items(c);
        int R = wheel.wheelRadiusPx();
        String wl = (wheel.layout == null || wheel.layout.length() == 0) ? DEFAULT_LAYOUT : wheel.layout;
        String ws = normPkgs(wheel.pkgs);
        boolean changed = false;
        for (MapItem d : all) {
            if (d.kind != MapItem.KIND_KEY || d.dir <= 0) continue;
            int code = wheel.dirKey(d.dir);
            if (code < 0 || d.keyCode != code) continue;
            String dl = (d.layout == null || d.layout.length() == 0) ? DEFAULT_LAYOUT : d.layout;
            if (!wl.equals(dl) || !ws.equals(normPkgs(d.pkgs))) continue;
            int x = wheel.x + wheel.ox - d.ox;
            int y = wheel.y + wheel.oy - d.oy;
            if (d.dir == 1) y -= R;
            else if (d.dir == 2) y += R;
            else if (d.dir == 3) x -= R;
            else x += R;
            if (d.x != x || d.y != y || d.screenW != wheel.screenW || d.screenH != wheel.screenH) {
                d.x = x;
                d.y = y;
                d.screenW = wheel.screenW;
                d.screenH = wheel.screenH;
                changed = true;
            }
        }
        if (changed) saveItems(c, all);
    }

    public static void remove(Context c, int id) {
        List<MapItem> list = items(c);
        MapItem gone = null;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) {
                gone = list.remove(i);
                break;
            }
        }
        // 方向键是摇杆的内部键位，删掉摇杆时一并清掉，避免它们藏在列表外继续生效。
        if (gone != null && gone.kind == MapItem.KIND_WHEEL) {
            String scope = normPkgs(gone.pkgs);
            String lay = (gone.layout == null || gone.layout.length() == 0)
                    ? DEFAULT_LAYOUT : gone.layout;
            for (int i = list.size() - 1; i >= 0; i--) {
                MapItem m = list.get(i);
                if (m.kind != MapItem.KIND_KEY || m.dir <= 0) continue;
                String ml = (m.layout == null || m.layout.length() == 0) ? DEFAULT_LAYOUT : m.layout;
                if (!lay.equals(ml) || !scope.equals(normPkgs(m.pkgs))) continue;
                int code = gone.dirKey(m.dir);
                if (code >= 0 && m.keyCode == code) list.remove(i);
            }
        }
        saveItems(c, list);
    }

    public static int nextId(Context c) {
        int max = 0;
        for (MapItem m : items(c)) if (m.id > max) max = m.id;
        return max + 1;
    }

    public static int clamp(int v, int a, int b) { return v < a ? a : (v > b ? b : v); }

    // ---------------- 多套键位（每个应用可以有多套布局） ----------------

    private static String lk(String pkg) { return "ly_" + (pkg == null ? "" : pkg); }
    private static String lak(String pkg) { return "lya_" + (pkg == null ? "" : pkg); }

    private static final String KNOWN = "known_pkgs";

    /** 配置过的应用（哪怕还没放键位）。前台识别也认它。 */
    public static List<String> knownPkgs(Context c) {
        ArrayList<String> out = new ArrayList<>();
        String s = sp(c).getString(KNOWN, "");
        if (s == null) return out;
        for (String p : s.split(",")) {
            String t = p.trim();
            if (t.length() > 0 && !out.contains(t)) out.add(t);
        }
        return out;
    }

    public static void addKnown(Context c, String pkg) {
        if (pkg == null || pkg.trim().length() == 0) return;
        String p = pkg.trim();
        if (p.equals(c.getPackageName())) return;
        List<String> ks = knownPkgs(c);
        if (ks.contains(p)) return;
        ks.add(p);
        StringBuilder b = new StringBuilder();
        for (String s : ks) {
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        sp(c).edit().putString(KNOWN, b.toString()).apply();
        Backup.save(c);
    }

    public static void removeKnown(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return;
        List<String> ks = knownPkgs(c);
        if (!ks.remove(pkg.trim())) return;
        StringBuilder b = new StringBuilder();
        for (String s : ks) {
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        sp(c).edit().putString(KNOWN, b.toString()).apply();
        Backup.save(c);
    }

    /** 认前台用：这个包名算不算「已配置」——登记过，或者已经有键位。 */
    public static boolean hasConfig(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        if (knownPkgs(c).contains(pkg)) return true;
        for (MapItem m : items(c)) if (m.matches(pkg)) return true;
        return false;
    }

    public static boolean inPkg(MapItem m, String pkg) {
        String p = m.pkgs == null ? "" : m.pkgs.trim();
        if (pkg == null || pkg.length() == 0) return p.length() == 0;
        if (p.length() == 0) return false;
        for (String s : p.split(",")) if (s.trim().equals(pkg)) return true;
        return false;
    }

    /**
     * 这个应用的布局名字列表。方案1 正常情况下排第一；
     * 用户把它删掉或改名后（见 defaultGone），就不再塞回来。
     */
    public static List<String> layouts(Context c, String pkg) {
        ArrayList<String> out = new ArrayList<>();
        if (!defaultGone(c, pkg)) out.add(DEFAULT_LAYOUT);
        try {
            JSONArray a = new JSONArray(sp(c).getString(lk(pkg), "[]"));
            for (int i = 0; i < a.length(); i++) {
                String n = a.optString(i, "");
                if (n.length() > 0 && !out.contains(n)) out.add(n);
            }
        } catch (Throwable ignored) {}
        if (out.isEmpty()) out.add(DEFAULT_LAYOUT);   // 兜底：任何应用至少有一套方案
        return out;
    }

    /** 新格式标记：写过这个标记才会相信 lhg 的"方案1已移除"，老数据一律当方案1还在。 */
    private static String lv(String pkg) { return "lyv_" + (pkg == null ? "" : pkg); }
    private static String lhg(String pkg) { return "lhg_" + (pkg == null ? "" : pkg); }

    /** 方案1 是不是已经被用户删掉/改名了。 */
    public static boolean defaultGone(Context c, String pkg) {
        if (!sp(c).getBoolean(lv(pkg), false)) return false;
        return sp(c).getBoolean(lhg(pkg), false);
    }

    private static void saveLayouts(Context c, String pkg, List<String> ls) {
        JSONArray a = new JSONArray();
        boolean hasDefault = false;
        for (String s : ls) {
            if (s == null || s.length() == 0) continue;
            if (DEFAULT_LAYOUT.equals(s)) hasDefault = true;
            a.put(s);
        }
        sp(c).edit().putString(lk(pkg), a.toString())
                .putBoolean(lv(pkg), true)
                .putBoolean(lhg(pkg), !hasDefault)
                .apply();
        Backup.save(c);
    }

    public static String activeLayout(Context c, String pkg) {
        List<String> ls = layouts(c, pkg);
        String v = sp(c).getString(lak(pkg), DEFAULT_LAYOUT);
        if (v != null && v.length() > 0 && ls.contains(v)) return v;
        // 当前方案被删/改名了：落到列表第一套，而不是硬回到可能已经不存在的「方案1」
        return ls.isEmpty() ? DEFAULT_LAYOUT : ls.get(0);
    }

    public static void setActiveLayout(Context c, String pkg, String name) {
        sp(c).edit().putString(lak(pkg), name == null || name.length() == 0 ? DEFAULT_LAYOUT : name).apply();
        Backup.save(c);
    }

    public static void addLayout(Context c, String pkg, String name) {
        if (name == null || name.trim().length() == 0) return;
        List<String> ls = layouts(c, pkg);
        if (ls.contains(name)) return;
        ls.add(name);
        saveLayouts(c, pkg, ls);
    }

    public static void renameLayout(Context c, String pkg, String from, String to) {
        if (from == null || to == null || from.equals(to)) return;
        if (to.trim().length() == 0) return;
        List<String> ls = layouts(c, pkg);
        int i = ls.indexOf(from);
        if (i < 0 || ls.contains(to)) return;
        ls.set(i, to);
        saveLayouts(c, pkg, ls);
        List<MapItem> all = items(c);
        for (MapItem m : all) if (from.equals(m.layout) && inPkg(m, pkg)) m.layout = to;
        saveItems(c, all);
        if (from.equals(activeLayout(c, pkg))) setActiveLayout(c, pkg, to);
        SchemeSnapshot.rename(c, pkg, from, to);
    }

    /**
     * 删除布局：这个应用里属于它的键位一起删掉（多应用共用的键位只摘掉当前应用）。
     * 返回删掉的键位数；-1 表示只剩这一套，不能删。
     */
    public static int deleteLayout(Context c, String pkg, String name) {
        List<String> ls = layouts(c, pkg);
        if (name == null || !ls.contains(name)) return 0;
        if (ls.size() <= 1) return -1;
        ls.remove(name);
        saveLayouts(c, pkg, ls);
        List<MapItem> all = items(c);
        int removed = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            MapItem m = all.get(i);
            if (!name.equals(m.layout) || !inPkg(m, pkg)) continue;
            StringBuilder sb = new StringBuilder();
            String pk = m.pkgs == null ? "" : m.pkgs;
            for (String s : pk.split(",")) {
                String t = s.trim();
                if (t.length() == 0 || t.equals(pkg)) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(t);
            }
            if (sb.length() == 0) all.remove(i);
            else m.pkgs = sb.toString();
            removed++;
        }
        saveItems(c, all);
        if (name.equals(sp(c).getString(lak(pkg), DEFAULT_LAYOUT))) setActiveLayout(c, pkg, ls.get(0));
        SchemeSnapshot.forget(c, pkg, name);
        return removed;
    }

    /** 复制一套键位到新布局。 */
    public static int copyLayout(Context c, String pkg, String from, String to) {
        if (from == null || to == null || from.equals(to)) return 0;
        addLayout(c, pkg, to);
        List<MapItem> all = items(c);
        int id = nextId(c);
        ArrayList<MapItem> add = new ArrayList<>();
        for (MapItem m : all) {
            if (!from.equals(m.layout) || !inPkg(m, pkg)) continue;
            MapItem n = MapItem.from(m.toJson());
            if (n == null) continue;
            n.id = id++;
            n.layout = to;
            add.add(n);
        }
        all.addAll(add);
        saveItems(c, all);
        return add.size();
    }

    public static int layoutKeyCount(Context c, String pkg, String layout) {
        int n = 0;
        for (MapItem m : items(c)) {
            if (m.kind == MapItem.KIND_WHEEL) continue;
            if (!inPkg(m, pkg)) continue;
            if (!layout.equals(m.layout)) continue;
            n++;
        }
        return n;
    }

    /** 运行时的判定：这条键位在当前前台应用、当前方案下是否生效。 */
    public static boolean active(MapItem m, Context c, String fg) {
        if (m == null || !m.enabled) return false;
        if (!m.matches(fg)) return false;
        if (m.layout == null || m.layout.length() == 0) return true;
        String bucket = (m.pkgs == null || m.pkgs.trim().length() == 0) ? "" : fg;
        return m.layout.equals(activeLayout(c, bucket));
    }

    /** 下一个可用方案名：方案 2、方案 3 … */
    public static String nextLayoutName(Context c, String pkg) {
        List<String> ls = layouts(c, pkg);
        for (int i = 2; i < 999; i++) {
            String n = "方案" + i;
            if (!ls.contains(n)) return n;
        }
        return "方案" + System.currentTimeMillis();
    }

    /** 切换方案：键位立即换一套，正在按的键先松开。 */
    public static void switchLayout(Context c, String pkg, String name) {
        setActiveLayout(c, pkg, name);
        if (MapService.I != null) {
            MapService.I.releaseAll();
            MapService.I.reload();
        }
        if (OverlayService.I != null) OverlayService.I.refreshAll();
    }
}
