package com.dsh.keyflow;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** SharedPreferences 配置。键位用一段 JSON 保存。 */
public final class Cfg {
    public static final String PREFS = "keyflow";
    private Cfg() {}

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int tapMs(Context c) { return clamp(sp(c).getInt("tap_ms", 28), 8, 150); }
    public static int repeatMs(Context c) { return clamp(sp(c).getInt("rep_ms", 90), 35, 400); }
    public static int watchdogSec(Context c) { return clamp(sp(c).getInt("dog_s", 90), 20, 600); }
    public static int rebuildMs(Context c) { return clamp(sp(c).getInt("rebuild_ms", 16), 0, 80); }
    public static int holdStyle(Context c) { return sp(c).getInt("hold_style", 0); }
    public static int offsetX(Context c) { return sp(c).getInt("off_x", 0); }
    public static int offsetY(Context c) { return sp(c).getInt("off_y", 0); }
    public static boolean showMarkers(Context c) { return sp(c).getBoolean("markers", true); }
    public static boolean autoHideMarkers(Context c) { return sp(c).getBoolean("auto_hide", true); }
    public static boolean overlayOn(Context c) { return sp(c).getBoolean("overlay_on", false); }
    public static int bubbleX(Context c) { return sp(c).getInt("bubble_x", -1); }
    public static int bubbleY(Context c) { return sp(c).getInt("bubble_y", -1); }
    public static int bubbleAlpha(Context c) { return clamp(sp(c).getInt("bubble_alpha", 92), 30, 100); }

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

    public static void remove(Context c, int id) {
        List<MapItem> list = items(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) list.remove(i);
        saveItems(c, list);
    }

    public static int nextId(Context c) {
        int max = 0;
        for (MapItem m : items(c)) if (m.id > max) max = m.id;
        return max + 1;
    }

    public static int clamp(int v, int a, int b) { return v < a ? a : (v > b ? b : v); }
}
