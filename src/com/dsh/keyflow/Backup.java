package com.dsh.keyflow;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 自动备份：内部存储 last_backup.json，保存全部键位、方案名和当前方案。 */
public final class Backup {
    public static final String FILE = "last_backup.json";
    private Backup() {}

    public static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    /** 写备份到内部存储。失败不抛异常，不影响配置保存。 */
    public static synchronized void save(Context c) {
        if (c == null) return;
        try {
            JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("time", System.currentTimeMillis());
            JSONArray items = new JSONArray();
            for (MapItem m : Cfg.items(c)) items.put(m.toJson());
            root.put("items", items);
            JSONObject layouts = new JSONObject();
            JSONObject active = new JSONObject();
            Map<String, ?> all = Cfg.sp(c).getAll();
            for (Map.Entry<String, ?> e : all.entrySet()) {
                String k = e.getKey();
                if (k == null || !(e.getValue() instanceof String)) continue;
                if (k.startsWith("ly_")) layouts.put(k.substring(3), e.getValue());
                else if (k.startsWith("lya_")) active.put(k.substring(4), e.getValue());
            }
            root.put("layouts", layouts);
            root.put("active", active);
            JSONArray known = new JSONArray();
            for (String p : Cfg.knownPkgs(c)) known.put(p);
            root.put("known", known);
            File f = file(c);
            File tmp = new File(c.getFilesDir(), FILE + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(root.toString().getBytes(StandardCharsets.UTF_8));
                out.flush();
            } finally {
                out.close();
            }
            if (f.exists() && !f.delete()) {
                // 某些文件系统不能直接 rename 覆盖，先删旧文件；失败也继续尝试。
            }
            tmp.renameTo(f);
        } catch (Throwable ignored) {}
    }

    public static final class Info {
        public int count;
        public long time;
        public String layouts;
    }

    public static Info info(Context c) {
        try {
            File f = file(c);
            if (!f.isFile() || f.length() == 0) return null;
            JSONObject o = parse(c);
            if (o == null) return null;
            Info i = new Info();
            JSONArray items = o.optJSONArray("items");
            i.count = items == null ? 0 : items.length();
            i.time = o.optLong("time", 0L);
            JSONObject layouts = o.optJSONObject("layouts");
            i.layouts = layouts == null ? "" : layouts.toString();
            return i;
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean exists(Context c) {
        try {
            File f = file(c);
            return f.isFile() && f.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static int restore(Context c) throws Exception {
        JSONObject o = parse(c);
        if (o == null) throw new Exception("没有可恢复的备份");
        int v = o.optInt("v", 0);
        if (v != 1) throw new Exception("备份版本不兼容");
        JSONArray items = o.optJSONArray("items");
        if (items == null) throw new Exception("备份文件损坏");
        JSONObject layouts = o.optJSONObject("layouts");
        JSONObject active = o.optJSONObject("active");
        // 校验 items 都能解析，避免恢复一半。
        for (int i = 0; i < items.length(); i++) {
            if (MapItem.from(items.optJSONObject(i)) == null) throw new Exception("备份文件损坏");
        }
        SharedPreferences.Editor ed = Cfg.sp(c).edit();
        ed.putString("items", items.toString());
        Map<String, ?> all = Cfg.sp(c).getAll();
        for (String k : all.keySet()) {
            if (k != null && (k.startsWith("ly_") || k.startsWith("lya_"))) ed.remove(k);
        }
        if (layouts != null) {
            for (java.util.Iterator<String> it = layouts.keys(); it.hasNext(); ) {
                String k = it.next();
                ed.putString("ly_" + k, layouts.optString(k, "[]"));
            }
        }
        if (active != null) {
            for (java.util.Iterator<String> it = active.keys(); it.hasNext(); ) {
                String k = it.next();
                ed.putString("lya_" + k, active.optString(k, Cfg.DEFAULT_LAYOUT));
            }
        }
        JSONArray known = o.optJSONArray("known");
        if (known != null) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < known.length(); i++) {
                String p = known.optString(i, "").trim();
                if (p.length() == 0) continue;
                if (b.length() > 0) b.append(',');
                b.append(p);
            }
            ed.putString("known_pkgs", b.toString());
        }
        ed.apply();
        // 恢复后重新载入服务；不调用 Cfg.saveItems，避免把旧备份覆盖成当前状态。
        if (MapService.I != null) {
            MapService.I.releaseAll();
            MapService.I.reload();
        }
        if (OverlayService.I != null) OverlayService.I.refreshAll();
        return items.length();
    }

    private static JSONObject parse(Context c) throws Exception {
        File f = file(c);
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[1024];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            in.close();
        }
    }
}
