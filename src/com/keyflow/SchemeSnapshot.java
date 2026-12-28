package com.keyflow;

import android.content.Context;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class SchemeSnapshot {
    private static final String KEY = "scheme_first";

    private SchemeSnapshot() {
    }

    private static String slot(String str, String str2) {
        if (str == null) {
            str = "";
        }
        if (str2 == null || str2.length() == 0) {
            str2 = Cfg.DEFAULT_LAYOUT;
        }
        return str + "\n" + str2;
    }

    private static JSONObject root(Context context) {
        String str = "{}";
        try {
            String string = Cfg.sp(context).getString(KEY, "{}");
            if (string != null) {
                str = string;
            }
            return new JSONObject(str);
        } catch (Throwable th) {
            return new JSONObject();
        }
    }

    public static void ensure(Context context, String str, String str2) {
        String str3;
        try {
            String slot = slot(str, str2);
            JSONObject root = root(context);
            if (root.has(slot)) {
                return;
            }
            ArrayList arrayList = new ArrayList();
            if (str2 == null || str2.length() == 0) {
                str2 = Cfg.DEFAULT_LAYOUT;
            }
            for (MapItem mapItem : Cfg.items(context)) {
                if (mapItem.layout != null && mapItem.layout.length() != 0) {
                    str3 = mapItem.layout;
                    if (Cfg.inPkg(mapItem, str) && str2.equals(str3)) {
                        arrayList.add(mapItem);
                    }
                }
                str3 = Cfg.DEFAULT_LAYOUT;
                if (Cfg.inPkg(mapItem, str)) {
                    arrayList.add(mapItem);
                }
            }
            if (arrayList.isEmpty()) {
                return;
            }
            JSONArray jSONArray = new JSONArray();
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                jSONArray.put(((MapItem) it.next()).toJson());
            }
            root.put(slot, jSONArray);
            Cfg.sp(context).edit().putString(KEY, root.toString()).apply();
        } catch (Throwable th) {
        }
    }

    public static boolean has(Context context, String str, String str2) {
        try {
            return root(context).has(slot(str, str2));
        } catch (Throwable th) {
            return false;
        }
    }

    public static void forget(Context context, String str, String str2) {
        try {
            JSONObject root = root(context);
            String slot = slot(str, str2);
            if (root.has(slot)) {
                root.remove(slot);
                Cfg.sp(context).edit().putString(KEY, root.toString()).apply();
            }
        } catch (Throwable th) {
        }
    }

    public static void rename(Context context, String str, String str2, String str3) {
        try {
            JSONObject root = root(context);
            String slot = slot(str, str2);
            String slot2 = slot(str, str3);
            if (root.has(slot)) {
                if (!root.has(slot2)) {
                    root.put(slot2, root.opt(slot));
                }
                root.remove(slot);
                Cfg.sp(context).edit().putString(KEY, root.toString()).apply();
            }
        } catch (Throwable th) {
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:14:0x0032 A[Catch: all -> 0x000c, TryCatch #0 {all -> 0x000c, blocks: (B:67:0x0005, B:4:0x0010, B:8:0x001f, B:11:0x0026, B:12:0x002c, B:14:0x0032, B:16:0x003c, B:18:0x003f, B:21:0x0042, B:23:0x004e, B:25:0x0058, B:28:0x0061, B:29:0x0065, B:31:0x006b, B:36:0x0072, B:38:0x007e, B:40:0x0082, B:35:0x0084, B:45:0x0087, B:46:0x008f, B:49:0x0097, B:53:0x00a7, B:57:0x00ae, B:60:0x00b4), top: B:66:0x0005 }] */
    /* JADX WARN: Removed duplicated region for block: B:23:0x004e A[Catch: all -> 0x000c, TryCatch #0 {all -> 0x000c, blocks: (B:67:0x0005, B:4:0x0010, B:8:0x001f, B:11:0x0026, B:12:0x002c, B:14:0x0032, B:16:0x003c, B:18:0x003f, B:21:0x0042, B:23:0x004e, B:25:0x0058, B:28:0x0061, B:29:0x0065, B:31:0x006b, B:36:0x0072, B:38:0x007e, B:40:0x0082, B:35:0x0084, B:45:0x0087, B:46:0x008f, B:49:0x0097, B:53:0x00a7, B:57:0x00ae, B:60:0x00b4), top: B:66:0x0005 }] */
    /* JADX WARN: Removed duplicated region for block: B:38:0x007e A[Catch: all -> 0x000c, TryCatch #0 {all -> 0x000c, blocks: (B:67:0x0005, B:4:0x0010, B:8:0x001f, B:11:0x0026, B:12:0x002c, B:14:0x0032, B:16:0x003c, B:18:0x003f, B:21:0x0042, B:23:0x004e, B:25:0x0058, B:28:0x0061, B:29:0x0065, B:31:0x006b, B:36:0x0072, B:38:0x007e, B:40:0x0082, B:35:0x0084, B:45:0x0087, B:46:0x008f, B:49:0x0097, B:53:0x00a7, B:57:0x00ae, B:60:0x00b4), top: B:66:0x0005 }] */
    /* JADX WARN: Removed duplicated region for block: B:40:0x0082 A[Catch: all -> 0x000c, TryCatch #0 {all -> 0x000c, blocks: (B:67:0x0005, B:4:0x0010, B:8:0x001f, B:11:0x0026, B:12:0x002c, B:14:0x0032, B:16:0x003c, B:18:0x003f, B:21:0x0042, B:23:0x004e, B:25:0x0058, B:28:0x0061, B:29:0x0065, B:31:0x006b, B:36:0x0072, B:38:0x007e, B:40:0x0082, B:35:0x0084, B:45:0x0087, B:46:0x008f, B:49:0x0097, B:53:0x00a7, B:57:0x00ae, B:60:0x00b4), top: B:66:0x0005 }] */
    /* JADX WARN: Removed duplicated region for block: B:49:0x0097 A[Catch: all -> 0x000c, TRY_ENTER, TryCatch #0 {all -> 0x000c, blocks: (B:67:0x0005, B:4:0x0010, B:8:0x001f, B:11:0x0026, B:12:0x002c, B:14:0x0032, B:16:0x003c, B:18:0x003f, B:21:0x0042, B:23:0x004e, B:25:0x0058, B:28:0x0061, B:29:0x0065, B:31:0x006b, B:36:0x0072, B:38:0x007e, B:40:0x0082, B:35:0x0084, B:45:0x0087, B:46:0x008f, B:49:0x0097, B:53:0x00a7, B:57:0x00ae, B:60:0x00b4), top: B:66:0x0005 }] */
    /* JADX WARN: Removed duplicated region for block: B:56:0x00ae A[EDGE_INSN: B:56:0x00ae->B:57:0x00ae BREAK  A[LOOP:2: B:46:0x008f->B:53:0x00a7], SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:59:0x00b3  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static int reset(Context context, String str, String str2) {
        try {
            if (str2 == null || str2.length() == 0) {
                str2 = Cfg.DEFAULT_LAYOUT;
            }
            JSONObject root = root(context);
            String slot = slot(str, str2);
            if (!root.has(slot)) {
                return -1;
            }
            JSONArray optJSONArray = root.optJSONArray(slot);
            if (optJSONArray == null) {
                return -1;
            }
            ArrayList<MapItem> arrayList = new ArrayList<>();
            for (int i = 0; i < optJSONArray.length(); i++) {
                MapItem from = MapItem.from(optJSONArray.optJSONObject(i));
                if (from != null) {
                    arrayList.add(from);
                }
            }
            List<MapItem> items = Cfg.items(context);
            for (int size = items.size() - 1; size >= 0; size--) {
                MapItem mapItem = items.get(size);
                String lay = (mapItem.layout != null && mapItem.layout.length() != 0) ? mapItem.layout : Cfg.DEFAULT_LAYOUT;
                if (str2.equals(lay) && Cfg.inPkg(mapItem, str)) {
                    String removePkg = removePkg(mapItem.pkgs, str);
                    if (removePkg.length() == 0) {
                        items.remove(size);
                    } else {
                        mapItem.pkgs = removePkg;
                    }
                }
            }
            int nextId = Cfg.nextId(context);
            for (MapItem mapItem2 : arrayList) {
                mapItem2.id = nextId++;
                mapItem2.layout = str2;
                mapItem2.pkgs = str == null ? "" : str;
                items.add(mapItem2);
            }
            Cfg.saveItems(context, items);
            if (str == null) {
                str = "";
            }
            Cfg.switchLayout(context, str, str2);
            return arrayList.size();
        } catch (Throwable th) {
            return -1;
        }
    }

    private static String removePkg(String str, String str2) {
        StringBuilder sb = new StringBuilder();
        if (str == null) {
            return "";
        }
        for (String str3 : str.split(",")) {
            String trim = str3.trim();
            if (trim.length() != 0 && !trim.equals(str2)) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(trim);
            }
        }
        return sb.toString();
    }
}
