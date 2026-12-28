package com.keyflow;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class Backup {
    public static final String FILE = "last_backup.json";

    public static final class Info {
        public int count;
        public String layouts;
        public long time;
    }

    private Backup() {
    }

    public static File file(Context context) {
        return new File(context.getFilesDir(), FILE);
    }

    public static synchronized void save(Context context) {
        synchronized (Backup.class) {
            if (context == null) {
                return;
            }
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("v", 1);
                jSONObject.put("time", System.currentTimeMillis());
                JSONArray jSONArray = new JSONArray();
                Iterator<MapItem> it = Cfg.items(context).iterator();
                while (it.hasNext()) {
                    jSONArray.put(it.next().toJson());
                }
                jSONObject.put("items", jSONArray);
                JSONObject jSONObject2 = new JSONObject();
                JSONObject jSONObject3 = new JSONObject();
                for (Map.Entry<String, ?> entry : Cfg.sp(context).getAll().entrySet()) {
                    String key = entry.getKey();
                    if (key != null && (entry.getValue() instanceof String)) {
                        if (key.startsWith("ly_")) {
                            jSONObject2.put(key.substring(3), entry.getValue());
                        } else if (key.startsWith("lya_")) {
                            jSONObject3.put(key.substring(4), entry.getValue());
                        }
                    }
                }
                jSONObject.put("layouts", jSONObject2);
                jSONObject.put("active", jSONObject3);
                JSONArray jSONArray2 = new JSONArray();
                Iterator<String> it2 = Cfg.knownPkgs(context).iterator();
                while (it2.hasNext()) {
                    jSONArray2.put(it2.next());
                }
                jSONObject.put("known", jSONArray2);
                File file = file(context);
                File file2 = new File(context.getFilesDir(), "last_backup.json.tmp");
                FileOutputStream fileOutputStream = new FileOutputStream(file2);
                try {
                    fileOutputStream.write(jSONObject.toString().getBytes(StandardCharsets.UTF_8));
                    fileOutputStream.flush();
                    fileOutputStream.close();
                    if (file.exists()) {
                        file.delete();
                    }
                    file2.renameTo(file);
                } catch (Throwable th) {
                    fileOutputStream.close();
                    throw th;
                }
            } catch (Throwable th2) {
            }
        }
    }

    public static Info info(Context context) {
        JSONObject parse;
        try {
            File file = file(context);
            if (!file.isFile() || file.length() == 0 || (parse = parse(context)) == null) {
                return null;
            }
            Info info = new Info();
            JSONArray optJSONArray = parse.optJSONArray("items");
            info.count = optJSONArray == null ? 0 : optJSONArray.length();
            info.time = parse.optLong("time", 0L);
            JSONObject optJSONObject = parse.optJSONObject("layouts");
            info.layouts = optJSONObject == null ? "" : optJSONObject.toString();
            return info;
        } catch (Throwable th) {
            return null;
        }
    }

    public static boolean exists(Context context) {
        try {
            File file = file(context);
            if (file.isFile()) {
                return file.length() > 0;
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    public static int restore(Context context) throws Exception {
        JSONObject parse = parse(context);
        if (parse == null) {
            throw new Exception("没有可恢复的备份");
        }
        if (parse.optInt("v", 0) != 1) {
            throw new Exception("备份版本不兼容");
        }
        JSONArray optJSONArray = parse.optJSONArray("items");
        if (optJSONArray == null) {
            throw new Exception("备份文件损坏");
        }
        JSONObject optJSONObject = parse.optJSONObject("layouts");
        JSONObject optJSONObject2 = parse.optJSONObject("active");
        for (int i = 0; i < optJSONArray.length(); i++) {
            if (MapItem.from(optJSONArray.optJSONObject(i)) == null) {
                throw new Exception("备份文件损坏");
            }
        }
        SharedPreferences.Editor edit = Cfg.sp(context).edit();
        edit.putString("items", optJSONArray.toString());
        for (String str : Cfg.sp(context).getAll().keySet()) {
            if (str != null && (str.startsWith("ly_") || str.startsWith("lya_"))) {
                edit.remove(str);
            }
        }
        if (optJSONObject != null) {
            Iterator<String> keys = optJSONObject.keys();
            while (keys.hasNext()) {
                String next = keys.next();
                edit.putString("ly_" + next, optJSONObject.optString(next, "[]"));
            }
        }
        if (optJSONObject2 != null) {
            Iterator<String> keys2 = optJSONObject2.keys();
            while (keys2.hasNext()) {
                String next2 = keys2.next();
                edit.putString("lya_" + next2, optJSONObject2.optString(next2, Cfg.DEFAULT_LAYOUT));
            }
        }
        JSONArray optJSONArray2 = parse.optJSONArray("known");
        if (optJSONArray2 != null) {
            StringBuilder sb = new StringBuilder();
            for (int i2 = 0; i2 < optJSONArray2.length(); i2++) {
                String trim = optJSONArray2.optString(i2, "").trim();
                if (trim.length() != 0) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(trim);
                }
            }
            edit.putString("known_pkgs", sb.toString());
        }
        edit.apply();
        if (MapService.I != null) {
            MapService.I.releaseAll();
            MapService.I.reload();
        }
        if (OverlayService.I != null) {
            OverlayService.I.refreshAll();
        }
        return optJSONArray.length();
    }

    private static JSONObject parse(Context context) throws Exception {
        FileInputStream fileInputStream = new FileInputStream(file(context));
        try {
            byte[] bArr = new byte[1024];
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            while (true) {
                int read = fileInputStream.read(bArr);
                if (read <= 0) {
                    return new JSONObject(new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8));
                }
                byteArrayOutputStream.write(bArr, 0, read);
            }
        } finally {
            fileInputStream.close();
        }
    }
}
