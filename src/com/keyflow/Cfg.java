package com.keyflow;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class Cfg {
    public static final String ACT_A11Y = "a11y";
    public static final String ACT_SHIZUKU = "shizuku";
    public static final String ANIM_CONTINUATION = "continuation";
    public static final String ANIM_FADE = "fade";
    public static final String ANIM_SLIDE = "slide";
    public static final String DEFAULT_LAYOUT = "方案1";
    private static final String KNOWN = "known_pkgs";
    public static final String PREFS = "keyflow";
    private static boolean migrated = false;

    private Cfg() {
    }

    public static SharedPreferences sp(Context context) {
        SharedPreferences sharedPreferences = context.getSharedPreferences(PREFS, 0);
        if (!migrated) {
            migrated = true;
            try {
                migrateDefaultLayout(sharedPreferences);
            } catch (Throwable th) {
            }
        }
        return sharedPreferences;
    }

    private static void migrateDefaultLayout(SharedPreferences sharedPreferences) {
        if (sharedPreferences.getBoolean("mig_layout_name", false)) {
            return;
        }
        SharedPreferences.Editor edit = sharedPreferences.edit();
        String str = "[]";
        String string = sharedPreferences.getString("items", "[]");
        try {
            if (string != null) {
                str = string;
            }
            JSONArray jSONArray = new JSONArray(str);
            boolean z = false;
            for (int i = 0; i < jSONArray.length(); i++) {
                JSONObject optJSONObject = jSONArray.optJSONObject(i);
                if (optJSONObject != null && "默认".equals(optJSONObject.optString("lyt", ""))) {
                    optJSONObject.put("lyt", DEFAULT_LAYOUT);
                    z = true;
                }
            }
            if (z) {
                edit.putString("items", jSONArray.toString());
            }
        } catch (Throwable th) {
        }
        Map<String, ?> all = sharedPreferences.getAll();
        for (String str2 : all.keySet()) {
            Object obj = all.get(str2);
            if ((obj instanceof String) && (str2.startsWith("ly_") || str2.startsWith("lya_"))) {
                if ("默认".equals(obj)) {
                    edit.putString(str2, DEFAULT_LAYOUT);
                } else if (str2.startsWith("ly_")) {
                    try {
                        JSONArray jSONArray2 = new JSONArray((String) obj);
                        boolean z2 = false;
                        for (int i2 = 0; i2 < jSONArray2.length(); i2++) {
                            if ("默认".equals(jSONArray2.optString(i2, ""))) {
                                jSONArray2.put(i2, DEFAULT_LAYOUT);
                                z2 = true;
                            }
                        }
                        if (z2) {
                            edit.putString(str2, jSONArray2.toString());
                        }
                    } catch (Throwable th2) {
                    }
                }
            }
        }
        edit.putBoolean("mig_layout_name", true).apply();
    }

    public static int tapMs(Context context) {
        return clamp(sp(context).getInt("tap_ms", 28), 8, 150);
    }

    public static int repeatMs(Context context) {
        return clamp(sp(context).getInt("rep_ms", 90), 35, 400);
    }

    public static int watchdogSec(Context context) {
        return clamp(sp(context).getInt("dog_s", 90), 20, 600);
    }

    public static int rebuildMs(Context context) {
        return clamp(sp(context).getInt("rebuild_ms", 0), 0, 80);
    }

    public static int trigHoldMs(Context context) {
        return clamp(sp(context).getInt("trig_hold_ms", 350), 100, 1200);
    }

    public static int mouseRangePct(Context context) {
        return clamp(sp(context).getInt("mouse_range_pct", 0), 0, 45);
    }

    public static int viewRangePct(Context context) {
        return clamp(sp(context).getInt("view_range_pct", 0), 0, 45);
    }

    public static int viewCx(Context context) {
        return sp(context).getInt("view_cx", -1);
    }

    public static int viewCy(Context context) {
        return sp(context).getInt("view_cy", -1);
    }

    public static int mouseCx(Context context) {
        return sp(context).getInt("mouse_cx", -1);
    }

    public static int mouseCy(Context context) {
        return sp(context).getInt("mouse_cy", -1);
    }

    public static boolean scanOn(Context context) {
        return sp(context).getBoolean("st_scan", true);
    }

    public static int scanMs(Context context) {
        return clamp(sp(context).getInt("st_scan_ms", 150), 50, 1000);
    }

    public static boolean timeoutOn(Context context) {
        return sp(context).getBoolean("st_timeout", false);
    }

    public static int timeoutMs(Context context) {
        return clamp(sp(context).getInt("st_timeout_ms", 5000), 1000, 30000);
    }

    public static boolean dark(Context context) {
        return sp(context).getBoolean("dark_mode", false);
    }

    public static boolean antiOn(Context context) {
        return sp(context).getBoolean("anti_dir", false);
    }

    public static int resetKey(Context context) {
        return sp(context).getInt("reset_key", -1);
    }

    public static boolean cleanOn(Context context) {
        return sp(context).getBoolean("st_clean", false);
    }

    public static int cleanGapMs(Context context) {
        return clamp(sp(context).getInt("st_clean_ms", 16), 8, 80);
    }

    public static boolean debounceOn(Context context) {
        return sp(context).getBoolean("st_db", true);
    }

    public static int debounceMs(Context context) {
        return clamp(sp(context).getInt("st_db_ms", 40), 0, 300);
    }

    public static int holdStyle(Context context) {
        return sp(context).getInt("hold_style", 0);
    }

    public static int cardAnim(Context context) {
        return 1;
    }

    public static String pageAnim(Context context) {
        return ANIM_CONTINUATION;
    }

    public static void setPageAnim(Context context, String str) {
        SharedPreferences.Editor edit = sp(context).edit();
        if (str == null) {
            str = ANIM_FADE;
        }
        edit.putString("anim", str).apply();
    }

    public static int injectMode(Context context) {
        return clamp(sp(context).getInt("inject_mode", 0), 0, 1);
    }

    public static void setInjectMode(Context context, int i) {
        sp(context).edit().putInt("inject_mode", clamp(i, 0, 1)).apply();
    }

    public static String actMode(Context context) {
        return ACT_SHIZUKU.equals(sp(context).getString("act_mode", ACT_A11Y)) ? ACT_SHIZUKU : ACT_A11Y;
    }

    public static boolean actShizuku(Context context) {
        return ACT_SHIZUKU.equals(actMode(context));
    }

    public static int offsetX(Context context) {
        return sp(context).getInt("off_x", 0);
    }

    public static int offsetY(Context context) {
        return sp(context).getInt("off_y", 0);
    }

    public static boolean showMarkers(Context context) {
        return sp(context).getBoolean("markers", true);
    }

    public static boolean autoHideMarkers(Context context) {
        return sp(context).getBoolean("auto_hide", true);
    }

    public static boolean overlayOn(Context context) {
        return sp(context).getBoolean("overlay_on", false);
    }

    public static boolean autoFgOverlay(Context context) {
        SharedPreferences sp = sp(context);
        return !sp.contains("auto_fg_overlay") ? sp.getBoolean("auto_bg_overlay", true) : sp.getBoolean("auto_fg_overlay", true);
    }

    public static int bubbleX(Context context) {
        return sp(context).getInt("bubble_x", -1);
    }

    public static int bubbleY(Context context) {
        return sp(context).getInt("bubble_y", -1);
    }

    public static int accent(Context context) {
        return sp(context).getInt("accent", 0);
    }

    public static boolean idleDimOn(Context context) {
        return sp(context).getBoolean("idle_dim", true);
    }

    public static int idleDimSec(Context context) {
        return clamp(sp(context).getInt("idle_dim_s", 30), 5, 120);
    }

    public static int idleDimAlpha(Context context) {
        return clamp(sp(context).getInt("idle_dim_a", 45), 20, 90);
    }

    public static void setInt(Context context, String str, int i) {
        sp(context).edit().putInt(str, i).apply();
    }

    public static void setBool(Context context, String str, boolean z) {
        sp(context).edit().putBoolean(str, z).apply();
    }

    public static void setString(Context context, String str, String str2) {
        sp(context).edit().putString(str, str2).apply();
    }

    public static List<MapItem> items(Context context) {
        ArrayList arrayList = new ArrayList();
        String str = "[]";
        String string = sp(context).getString("items", "[]");
        try {
            if (string != null) {
                str = string;
            }
            JSONArray jSONArray = new JSONArray(str);
            for (int i = 0; i < jSONArray.length(); i++) {
                MapItem from = MapItem.from(jSONArray.optJSONObject(i));
                if (from != null) {
                    arrayList.add(from);
                }
            }
        } catch (Throwable th) {
        }
        return arrayList;
    }

    public static void saveItems(Context context, List<MapItem> list) {
        JSONArray jSONArray = new JSONArray();
        Iterator<MapItem> it = list.iterator();
        while (it.hasNext()) {
            jSONArray.put(it.next().toJson());
        }
        sp(context).edit().putString("items", jSONArray.toString()).apply();
        Backup.save(context);
    }

    public static MapItem find(List<MapItem> list, int i) {
        for (MapItem mapItem : list) {
            if (mapItem.id == i) {
                return mapItem;
            }
        }
        return null;
    }

    public static MapItem find(Context context, int i) {
        return find(items(context), i);
    }

    public static void upsert(Context context, MapItem mapItem) {
        List<MapItem> items = items(context);
        boolean z = false;
        int i = 0;
        while (true) {
            if (i >= items.size()) {
                break;
            }
            if (items.get(i).id == mapItem.id) {
                items.set(i, mapItem);
                z = true;
                break;
            }
            i++;
        }
        if (!z) {
            items.add(mapItem);
        }
        saveItems(context, items);
    }

    private static String normPkgs(String str) {
        if (str == null) {
            return "";
        }
        ArrayList arrayList = new ArrayList();
        for (String str2 : str.split(",")) {
            String trim = str2.trim();
            if (trim.length() > 0 && !arrayList.contains(trim)) {
                arrayList.add(trim);
            }
        }
        Collections.sort(arrayList);
        StringBuilder sb = new StringBuilder();
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            String str3 = (String) it.next();
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(str3);
        }
        return sb.toString();
    }

    public static int ensureDirKeys(Context context, MapItem mapItem, String str, String str2) {
        MapItem mapItem2;
        if (mapItem == null) {
            return 0;
        }
        String normPkgs = normPkgs(str);
        if (str2 == null || str2.length() == 0) {
            str2 = DEFAULT_LAYOUT;
        }
        List<MapItem> items = items(context);
        int i = 1;
        for (MapItem mapItem3 : items) {
            if (mapItem3.id >= i) {
                i = mapItem3.id + 1;
            }
        }
        boolean z = false;
        int i2 = 0;
        for (int i3 = 1; i3 <= 4; i3++) {
            int dirKey = mapItem.dirKey(i3);
            if (dirKey >= 0) {
                Iterator<MapItem> it = items.iterator();
                while (true) {
                    if (!it.hasNext()) {
                        mapItem2 = null;
                        break;
                    }
                    mapItem2 = it.next();
                    if (mapItem2.kind == 0 && mapItem2.keyCode == dirKey && str2.equals(mapItem2.layout) && normPkgs.equals(normPkgs(mapItem2.pkgs))) {
                        break;
                    }
                }
                for (MapItem mapItem4 : items) {
                    if (mapItem4 != mapItem2 && mapItem4.kind == 0 && mapItem4.dir == i3 && str2.equals(mapItem4.layout) && normPkgs.equals(normPkgs(mapItem4.pkgs))) {
                        mapItem4.dir = 0;
                        z = true;
                    }
                }
                if (mapItem2 == null) {
                    MapItem mapItem5 = new MapItem();
                    mapItem5.id = i;
                    mapItem5.kind = 0;
                    mapItem5.keyCode = dirKey;
                    mapItem5.mode = 1;
                    mapItem5.dir = i3;
                    mapItem5.pkgs = normPkgs;
                    mapItem5.layout = str2;
                    mapItem5.enabled = true;
                    items.add(mapItem5);
                    i2++;
                    z = true;
                    i++;
                } else {
                    if (mapItem2.dir != i3) {
                        mapItem2.dir = i3;
                        z = true;
                    }
                    if (mapItem2.mode != 1) {
                        mapItem2.mode = 1;
                        z = true;
                    }
                    if (!mapItem2.enabled) {
                        mapItem2.enabled = true;
                        z = true;
                    }
                }
            }
        }
        if (z) {
            saveItems(context, items);
        }
        return i2;
    }

    public static void syncWheelDirPositions(Context context, MapItem mapItem) {
        int dirKey;
        if (context == null || mapItem == null || mapItem.kind != 2) {
            return;
        }
        List<MapItem> items = items(context);
        int wheelRadiusPx = mapItem.wheelRadiusPx();
        String str = (mapItem.layout == null || mapItem.layout.length() == 0) ? DEFAULT_LAYOUT : mapItem.layout;
        String normPkgs = normPkgs(mapItem.pkgs);
        boolean z = false;
        for (MapItem mapItem2 : items) {
            if (mapItem2.kind == 0 && mapItem2.dir > 0 && (dirKey = mapItem.dirKey(mapItem2.dir)) >= 0 && mapItem2.keyCode == dirKey) {
                if (str.equals((mapItem2.layout == null || mapItem2.layout.length() == 0) ? DEFAULT_LAYOUT : mapItem2.layout) && normPkgs.equals(normPkgs(mapItem2.pkgs))) {
                    int i = (mapItem.x + mapItem.ox) - mapItem2.ox;
                    int i2 = (mapItem.y + mapItem.oy) - mapItem2.oy;
                    if (mapItem2.dir == 1) {
                        i2 -= wheelRadiusPx;
                    } else if (mapItem2.dir == 2) {
                        i2 += wheelRadiusPx;
                    } else {
                        i = mapItem2.dir == 3 ? i - wheelRadiusPx : i + wheelRadiusPx;
                    }
                    if (mapItem2.x != i || mapItem2.y != i2 || mapItem2.screenW != mapItem.screenW || mapItem2.screenH != mapItem.screenH) {
                        mapItem2.x = i;
                        mapItem2.y = i2;
                        mapItem2.screenW = mapItem.screenW;
                        mapItem2.screenH = mapItem.screenH;
                        z = true;
                    }
                }
            }
        }
        if (z) {
            saveItems(context, items);
        }
    }

    public static void remove(Context context, int i) {
        MapItem mapItem;
        int dirKey;
        List<MapItem> items = items(context);
        int size = items.size() - 1;
        while (true) {
            if (size >= 0) {
                if (items.get(size).id == i) {
                    mapItem = items.remove(size);
                    break;
                }
                size--;
            } else {
                mapItem = null;
                break;
            }
        }
        if (mapItem != null && mapItem.kind == 2) {
            String normPkgs = normPkgs(mapItem.pkgs);
            String str = (mapItem.layout == null || mapItem.layout.length() == 0) ? DEFAULT_LAYOUT : mapItem.layout;
            for (int size2 = items.size() - 1; size2 >= 0; size2--) {
                MapItem mapItem2 = items.get(size2);
                if (mapItem2.kind == 0 && mapItem2.dir > 0) {
                    if (str.equals((mapItem2.layout == null || mapItem2.layout.length() == 0) ? DEFAULT_LAYOUT : mapItem2.layout) && normPkgs.equals(normPkgs(mapItem2.pkgs)) && (dirKey = mapItem.dirKey(mapItem2.dir)) >= 0 && mapItem2.keyCode == dirKey) {
                        items.remove(size2);
                    }
                }
            }
        }
        saveItems(context, items);
    }

    public static int nextId(Context context) {
        int i = 0;
        for (MapItem mapItem : items(context)) {
            if (mapItem.id > i) {
                i = mapItem.id;
            }
        }
        return i + 1;
    }

    public static int clamp(int i, int i2, int i3) {
        return i < i2 ? i2 : i > i3 ? i3 : i;
    }

    private static String lk(String str) {
        StringBuilder append = new StringBuilder().append("ly_");
        if (str == null) {
            str = "";
        }
        return append.append(str).toString();
    }

    private static String lak(String str) {
        StringBuilder append = new StringBuilder().append("lya_");
        if (str == null) {
            str = "";
        }
        return append.append(str).toString();
    }

    public static List<String> knownPkgs(Context context) {
        ArrayList arrayList = new ArrayList();
        String string = sp(context).getString(KNOWN, "");
        if (string == null) {
            return arrayList;
        }
        for (String str : string.split(",")) {
            String trim = str.trim();
            if (trim.length() > 0 && !arrayList.contains(trim)) {
                arrayList.add(trim);
            }
        }
        return arrayList;
    }

    public static void addKnown(Context context, String str) {
        if (str == null || str.trim().length() == 0) {
            return;
        }
        String trim = str.trim();
        if (trim.equals(context.getPackageName())) {
            return;
        }
        List<String> knownPkgs = knownPkgs(context);
        if (knownPkgs.contains(trim)) {
            return;
        }
        knownPkgs.add(trim);
        StringBuilder sb = new StringBuilder();
        for (String str2 : knownPkgs) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(str2);
        }
        sp(context).edit().putString(KNOWN, sb.toString()).apply();
        Backup.save(context);
    }

    public static void removeKnown(Context context, String str) {
        if (str == null || str.length() == 0) {
            return;
        }
        Hotkeys.clearPackage(context, str);
        List<String> knownPkgs = knownPkgs(context);
        if (knownPkgs.remove(str.trim())) {
            StringBuilder sb = new StringBuilder();
            for (String str2 : knownPkgs) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(str2);
            }
            sp(context).edit().putString(KNOWN, sb.toString()).apply();
            Backup.save(context);
        }
    }

    public static boolean hasConfig(Context context, String str) {
        if (str == null || str.length() == 0) {
            return false;
        }
        if (knownPkgs(context).contains(str)) {
            return true;
        }
        Iterator<MapItem> it = items(context).iterator();
        while (it.hasNext()) {
            if (it.next().matches(str)) {
                return true;
            }
        }
        return false;
    }

    public static boolean inPkg(MapItem mapItem, String str) {
        String trim = mapItem.pkgs == null ? "" : mapItem.pkgs.trim();
        if (str == null || str.length() == 0) {
            return trim.length() == 0;
        }
        if (trim.length() == 0) {
            return false;
        }
        for (String str2 : trim.split(",")) {
            if (str2.trim().equals(str)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> layouts(Context context, String str) {
        ArrayList arrayList = new ArrayList();
        if (!defaultGone(context, str)) {
            arrayList.add(DEFAULT_LAYOUT);
        }
        try {
            JSONArray jSONArray = new JSONArray(sp(context).getString(lk(str), "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                String optString = jSONArray.optString(i, "");
                if (optString.length() > 0 && !arrayList.contains(optString)) {
                    arrayList.add(optString);
                }
            }
        } catch (Throwable th) {
        }
        if (arrayList.isEmpty()) {
            arrayList.add(DEFAULT_LAYOUT);
        }
        return arrayList;
    }

    private static String lv(String str) {
        StringBuilder append = new StringBuilder().append("lyv_");
        if (str == null) {
            str = "";
        }
        return append.append(str).toString();
    }

    private static String lhg(String str) {
        StringBuilder append = new StringBuilder().append("lhg_");
        if (str == null) {
            str = "";
        }
        return append.append(str).toString();
    }

    public static boolean defaultGone(Context context, String str) {
        if (sp(context).getBoolean(lv(str), false)) {
            return sp(context).getBoolean(lhg(str), false);
        }
        return false;
    }

    private static void saveLayouts(Context context, String str, List<String> list) {
        JSONArray jSONArray = new JSONArray();
        boolean z = false;
        for (String str2 : list) {
            if (str2 != null && str2.length() != 0) {
                if (DEFAULT_LAYOUT.equals(str2)) {
                    z = true;
                }
                jSONArray.put(str2);
            }
        }
        sp(context).edit().putString(lk(str), jSONArray.toString()).putBoolean(lv(str), true).putBoolean(lhg(str), !z).apply();
        Backup.save(context);
    }

    public static String activeLayout(Context context, String str) {
        List<String> layouts = layouts(context, str);
        String string = sp(context).getString(lak(str), DEFAULT_LAYOUT);
        return (string == null || string.length() <= 0 || !layouts.contains(string)) ? layouts.isEmpty() ? DEFAULT_LAYOUT : layouts.get(0) : string;
    }

    public static void setActiveLayout(Context context, String str, String str2) {
        SharedPreferences.Editor edit = sp(context).edit();
        String lak = lak(str);
        if (str2 == null || str2.length() == 0) {
            str2 = DEFAULT_LAYOUT;
        }
        edit.putString(lak, str2).apply();
        Backup.save(context);
    }

    public static void addLayout(Context context, String str, String str2) {
        if (str2 == null || str2.trim().length() == 0) {
            return;
        }
        List<String> layouts = layouts(context, str);
        if (layouts.contains(str2)) {
            return;
        }
        layouts.add(str2);
        saveLayouts(context, str, layouts);
    }

    public static void renameLayout(Context context, String str, String str2, String str3) {
        List<String> layouts;
        int indexOf;
        if (str2 == null || str3 == null || str2.equals(str3) || str3.trim().length() == 0 || (indexOf = (layouts = layouts(context, str)).indexOf(str2)) < 0 || layouts.contains(str3)) {
            return;
        }
        layouts.set(indexOf, str3);
        saveLayouts(context, str, layouts);
        List<MapItem> items = items(context);
        for (MapItem mapItem : items) {
            if (str2.equals(mapItem.layout) && inPkg(mapItem, str)) {
                mapItem.layout = str3;
            }
        }
        saveItems(context, items);
        if (str2.equals(activeLayout(context, str))) {
            setActiveLayout(context, str, str3);
        }
        SchemeSnapshot.rename(context, str, str2, str3);
        Hotkeys.rename(context, str, str2, str3);
    }

    public static int deleteLayout(Context context, String str, String str2) {
        List<String> layouts = layouts(context, str);
        if (str2 == null || !layouts.contains(str2)) {
            return 0;
        }
        if (layouts.size() <= 1) {
            return -1;
        }
        layouts.remove(str2);
        saveLayouts(context, str, layouts);
        List<MapItem> items = items(context);
        int i = 0;
        for (int size = items.size() - 1; size >= 0; size--) {
            MapItem mapItem = items.get(size);
            if (str2.equals(mapItem.layout) && inPkg(mapItem, str)) {
                StringBuilder sb = new StringBuilder();
                for (String str3 : (mapItem.pkgs == null ? "" : mapItem.pkgs).split(",")) {
                    String trim = str3.trim();
                    if (trim.length() != 0 && !trim.equals(str)) {
                        if (sb.length() > 0) {
                            sb.append(',');
                        }
                        sb.append(trim);
                    }
                }
                if (sb.length() == 0) {
                    items.remove(size);
                } else {
                    mapItem.pkgs = sb.toString();
                }
                i++;
            }
        }
        saveItems(context, items);
        if (str2.equals(sp(context).getString(lak(str), DEFAULT_LAYOUT))) {
            setActiveLayout(context, str, layouts.get(0));
        }
        SchemeSnapshot.forget(context, str, str2);
        Hotkeys.clear(context, str, str2);
        return i;
    }

    public static int copyLayout(Context context, String str, String str2, String str3) {
        MapItem from;
        if (str2 == null || str3 == null || str2.equals(str3)) {
            return 0;
        }
        addLayout(context, str, str3);
        List<MapItem> items = items(context);
        int nextId = nextId(context);
        ArrayList arrayList = new ArrayList();
        for (MapItem mapItem : items) {
            if (str2.equals(mapItem.layout) && inPkg(mapItem, str) && (from = MapItem.from(mapItem.toJson())) != null) {
                from.id = nextId;
                from.layout = str3;
                arrayList.add(from);
                nextId++;
            }
        }
        items.addAll(arrayList);
        saveItems(context, items);
        return arrayList.size();
    }

    public static boolean active(MapItem mapItem, Context context, String str) {
        if (mapItem == null || !mapItem.enabled || !mapItem.matches(str)) {
            return false;
        }
        if (mapItem.layout == null || mapItem.layout.length() == 0) {
            return true;
        }
        if (mapItem.pkgs == null || mapItem.pkgs.trim().length() == 0) {
            str = "";
        }
        return mapItem.layout.equals(activeLayout(context, str));
    }

    public static String nextLayoutName(Context context, String str) {
        List<String> layouts = layouts(context, str);
        for (int i = 2; i < 999; i++) {
            String str2 = "方案" + i;
            if (!layouts.contains(str2)) {
                return str2;
            }
        }
        return "方案" + System.currentTimeMillis();
    }

    public static void switchLayout(Context context, String str, String str2) {
        setActiveLayout(context, str, str2);
        if (MapService.I != null) {
            MapService.I.releaseAll();
            MapService.I.reload();
        }
        if (OverlayService.I != null) {
            OverlayService.I.refreshAll();
        }
    }
}
