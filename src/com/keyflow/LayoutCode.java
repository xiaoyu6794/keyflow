package com.keyflow;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Point;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class LayoutCode {
    private static final String B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int MAX_JSON = 2097152;
    public static final String VERSION_TAG = "KF1";

    public static final class Layout {
        public int height;
        public final List<MapItem> items = new ArrayList();
        public String name;
        public int width;
    }

    public static final class CodeException extends Exception {
        public CodeException(String str) {
            super(str);
        }
    }

    public static final class ImportResult {
        public final int count;
        public final String layout;
        public final boolean overwrote;

        ImportResult(String str, int i, boolean z) {
            this.layout = str;
            this.count = i;
            this.overwrote = z;
        }
    }

    private LayoutCode() {
    }

    public static String encode(Context context, String str, String str2) throws CodeException {
        boolean z;
        boolean z2;
        String str3;
        if (context == null) {
            throw new CodeException("无法读取键位");
        }
        if (str2 == null || str2.length() == 0) {
            str2 = Cfg.DEFAULT_LAYOUT;
        }
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("v", 1);
            jSONObject.put("n", str2);
            ArrayList<MapItem> arrayList = new ArrayList();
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
            boolean z3 = false;
            int i = 0;
            int i2 = 0;
            for (MapItem mapItem2 : arrayList) {
                if (mapItem2.x >= 0) {
                    i = Math.max(i, mapItem2.x);
                }
                if (mapItem2.y >= 0) {
                    i2 = Math.max(i2, mapItem2.y);
                }
            }
            int[] displaySize = displaySize(context);
            int max = Math.max(displaySize[0], displaySize[1]);
            int min = Math.min(displaySize[0], displaySize[1]);
            Iterator it = arrayList.iterator();
            while (true) {
                if (!it.hasNext()) {
                    z = false;
                    z2 = false;
                    break;
                }
                MapItem mapItem3 = (MapItem) it.next();
                if (mapItem3.positioned() && mapItem3.screenW > 0 && mapItem3.screenH > 0) {
                    z = mapItem3.screenW > mapItem3.screenH;
                    z2 = true;
                }
            }
            if (!z2) {
                z = displaySize[0] > displaySize[1];
            }
            if (i > min && i2 <= min) {
                z3 = true;
            } else if (i2 <= min || i > min) {
                z3 = z;
            }
            int i3 = z3 ? max : min;
            if (z3) {
                max = min;
            }
            jSONObject.put("w", Math.max(1, i3));
            jSONObject.put("h", Math.max(1, max));
            JSONArray jSONArray = new JSONArray();
            Iterator it2 = arrayList.iterator();
            while (it2.hasNext()) {
                jSONArray.put(itemToJson((MapItem) it2.next()));
            }
            jSONObject.put("i", jSONArray);
            return format(Base64.encodeToString(gzip(jSONObject.toString().getBytes("UTF-8")), 3));
        } catch (Throwable th) {
            throw new CodeException("生成键位码失败，请重试");
        }
    }

    public static Layout decode(String str) throws CodeException {
        try {
            return decodeImpl(str);
        } catch (CodeException e) {
            throw e;
        } catch (Throwable th) {
            throw new CodeException("键位码内容损坏或格式错误");
        }
    }

    private static Layout decodeImpl(String str) throws CodeException, java.io.IOException, org.json.JSONException {
        if (str == null || str.trim().length() == 0) {
            throw new CodeException("键位码为空，请先粘贴键位码");
        }
        String replaceAll = str.replaceAll("\\s+", "");
        if (!replaceAll.startsWith("KF1-")) {
            if (replaceAll.startsWith("KF")) {
                throw new CodeException("键位码版本不兼容，请使用 KF1 版本");
            }
            throw new CodeException("键位码格式错误，应以 KF1- 开头");
        }
        String replace = replaceAll.substring(VERSION_TAG.length() + 1).replace("-", "");
        if (replace.length() < 5) {
            throw new CodeException("键位码格式错误，内容过短");
        }
        String substring = replace.substring(0, replace.length() - 4);
        String substring2 = replace.substring(replace.length() - 4);
        for (int i = 0; i < substring.length(); i++) {
            char charAt = substring.charAt(i);
            if ((charAt < 'A' || charAt > 'Z') && ((charAt < 'a' || charAt > 'z') && ((charAt < '0' || charAt > '9') && charAt != '+' && charAt != '/'))) {
                throw new CodeException("键位码格式错误，包含非法字符");
            }
        }
        for (int i2 = 0; i2 < substring2.length(); i2++) {
            if (B32.indexOf(substring2.charAt(i2)) < 0) {
                throw new CodeException("键位码格式错误，校验码非法");
            }
        }
        if (!checksum(substring).equals(substring2)) {
            throw new CodeException("键位码校验失败，可能漏字符或输错字符");
        }
        while (substring.length() % 4 != 0) {
            substring = substring + "=";
        }
        JSONObject jSONObject = new JSONObject(new String(gunzip(Base64.decode(substring, 2)), "UTF-8"));
        if (jSONObject.optInt("v", 0) != 1) {
            throw new CodeException("键位码版本不兼容，请使用 KF1 版本");
        }
        String trim = jSONObject.optString("n", "").trim();
        int optInt = jSONObject.optInt("w", 0);
        int optInt2 = jSONObject.optInt("h", 0);
        if (trim.length() == 0 || optInt <= 0 || optInt2 <= 0) {
            throw new CodeException("键位码内容损坏，缺少方案名或分辨率");
        }
        JSONArray optJSONArray = jSONObject.optJSONArray("i");
        if (optJSONArray == null) {
            throw new CodeException("键位码内容损坏，缺少键位列表");
        }
        Layout layout = new Layout();
        layout.name = trim;
        layout.width = optInt;
        layout.height = optInt2;
        for (int i3 = 0; i3 < optJSONArray.length(); i3++) {
            JSONObject optJSONObject = optJSONArray.optJSONObject(i3);
            if (optJSONObject == null) {
                throw new CodeException("键位码内容损坏，键位格式错误");
            }
            layout.items.add(itemFromJson(optJSONObject));
        }
        return layout;
    }

    /* JADX WARN: Code restructure failed: missing block: B:65:0x00a1, code lost:
    
        if (r14 > r11) goto L43;
     */
    /* JADX WARN: Removed duplicated region for block: B:23:0x0054 A[Catch: all -> 0x000b, TryCatch #0 {all -> 0x000b, blocks: (B:6:0x0010, B:8:0x0023, B:10:0x002d, B:13:0x0036, B:14:0x003b, B:16:0x0041, B:21:0x0048, B:23:0x0054, B:25:0x0058, B:20:0x005a, B:30:0x005d, B:31:0x0077, B:33:0x007d, B:35:0x0087, B:36:0x008d, B:38:0x0091, B:53:0x00ba, B:54:0x00ca, B:56:0x00d0, B:58:0x00eb), top: B:5:0x0010 }] */
    /* JADX WARN: Removed duplicated region for block: B:25:0x0058 A[Catch: all -> 0x000b, TryCatch #0 {all -> 0x000b, blocks: (B:6:0x0010, B:8:0x0023, B:10:0x002d, B:13:0x0036, B:14:0x003b, B:16:0x0041, B:21:0x0048, B:23:0x0054, B:25:0x0058, B:20:0x005a, B:30:0x005d, B:31:0x0077, B:33:0x007d, B:35:0x0087, B:36:0x008d, B:38:0x0091, B:53:0x00ba, B:54:0x00ca, B:56:0x00d0, B:58:0x00eb), top: B:5:0x0010 }] */
    /* JADX WARN: Removed duplicated region for block: B:48:0x00ab  */
    /* JADX WARN: Removed duplicated region for block: B:50:0x00b0  */
    /* JADX WARN: Removed duplicated region for block: B:52:0x00b5  */
    /* JADX WARN: Removed duplicated region for block: B:56:0x00d0 A[Catch: all -> 0x000b, LOOP:2: B:54:0x00ca->B:56:0x00d0, LOOP_END, TryCatch #0 {all -> 0x000b, blocks: (B:6:0x0010, B:8:0x0023, B:10:0x002d, B:13:0x0036, B:14:0x003b, B:16:0x0041, B:21:0x0048, B:23:0x0054, B:25:0x0058, B:20:0x005a, B:30:0x005d, B:31:0x0077, B:33:0x007d, B:35:0x0087, B:36:0x008d, B:38:0x0091, B:53:0x00ba, B:54:0x00ca, B:56:0x00d0, B:58:0x00eb), top: B:5:0x0010 }] */
    /* JADX WARN: Removed duplicated region for block: B:62:0x00b2  */
    /* JADX WARN: Removed duplicated region for block: B:63:0x00ad  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static ImportResult apply(Context context, String str, Layout layout) throws CodeException {
        if (layout == null) {
            throw new CodeException("键位码为空");
        }
        if (str == null) {
            str = "";
        }
        try {
            String activeLayout = Cfg.activeLayout(context, str);
            Cfg.addLayout(context, str, activeLayout);
            List<MapItem> items = Cfg.items(context);
            for (int size = items.size() - 1; size >= 0; size--) {
                MapItem mapItem = items.get(size);
                String lay = (mapItem.layout != null && mapItem.layout.length() != 0) ? mapItem.layout : Cfg.DEFAULT_LAYOUT;
                if (activeLayout.equals(lay) && Cfg.inPkg(mapItem, str)) {
                    String removePkg = removePkg(mapItem.pkgs, str);
                    if (removePkg.length() == 0) {
                        items.remove(size);
                    } else {
                        mapItem.pkgs = removePkg;
                    }
                }
            }
            int nextId = Cfg.nextId(context);
            int[] displaySize = displaySize(context);
            int sw = displaySize[0];
            int sh = displaySize[1];
            int w = layout.width;
            int h = layout.height;
            int maxX = 0;
            int maxY = 0;
            for (MapItem mapItem2 : layout.items) {
                if (mapItem2.x >= 0) {
                    maxX = Math.max(maxX, mapItem2.x);
                }
                if (mapItem2.y >= 0) {
                    maxY = Math.max(maxY, mapItem2.y);
                }
            }
            boolean swap = (w < h && maxX > w) || (h < w && maxY > h);
            int lw = swap ? h : w;
            int lh = swap ? w : h;
            if ((sw > sh) != (lw > lh)) {
                int t = sw;
                sw = sh;
                sh = t;
            }
            float fx = (float) sw / lw;
            float fy = (float) sh / lh;
            float min = Math.min(fx, fy);
            for (MapItem mapItem3 : layout.items) {
                mapItem3.id = nextId++;
                mapItem3.layout = activeLayout;
                mapItem3.pkgs = str;
                mapItem3.screenW = sw;
                mapItem3.screenH = sh;
                scaleItem(mapItem3, fx, fy, min);
                items.add(mapItem3);
            }
            Cfg.saveItems(context, items);
            Cfg.switchLayout(context, str, activeLayout);
            return new ImportResult(activeLayout, layout.items.size(), false);
        } catch (Throwable th) {
            throw new CodeException("导入键位码失败，请重试");
        }
    }

    private static void scaleItem(MapItem mapItem, float f, float f2, float f3) {
        mapItem.x = scaleCoord(mapItem.x, f);
        mapItem.y = scaleCoord(mapItem.y, f2);
        mapItem.sx = scaleCoord(mapItem.sx, f);
        mapItem.sy = scaleCoord(mapItem.sy, f2);
        mapItem.padX = scaleCoord(mapItem.padX, f);
        mapItem.padY = scaleCoord(mapItem.padY, f2);
        mapItem.ox = Math.round(mapItem.ox * f);
        mapItem.oy = Math.round(mapItem.oy * f2);
        if (mapItem.radius > 0) {
            mapItem.radius = Math.max(1, Math.round(mapItem.radius * f3));
        }
        if (mapItem.kind == 2) {
            mapItem.wheelRadius = Math.max(1, Math.round((mapItem.wheelRadius > 0 ? mapItem.wheelRadius : 170) * f3));
        }
        if (mapItem.padR > 0) {
            mapItem.padR = Math.max(1, Math.round(mapItem.padR * f3));
        }
        if (mapItem.vdist > 0) {
            mapItem.vdist = Math.max(1, Math.round(mapItem.vdist * f3));
        }
        if (mapItem.mrad > 0) {
            mapItem.mrad = Math.max(1, Math.round(mapItem.mrad * f3));
        }
        if (mapItem.jitter > 0) {
            mapItem.jitter = Math.max(1, Math.round(mapItem.jitter * f3));
        }
    }

    private static int scaleCoord(int i, float f) {
        return i < 0 ? i : Math.max(0, Math.round(i * f));
    }

    private static int[] displaySize(Context context) {
        int i;
        int i2 = 0;
        try {
            WindowManager windowManager = (WindowManager) context.getSystemService("window");
            Point point = new Point();
            windowManager.getDefaultDisplay().getRealSize(point);
            i = point.x;
            try {
                i2 = point.y;
            } catch (Throwable th) {
            }
        } catch (Throwable th2) {
            i = 0;
        }
        if (i <= 0 || i2 <= 0) {
            DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
            i = displayMetrics.widthPixels;
            i2 = displayMetrics.heightPixels;
        }
        return new int[]{Math.max(1, i), Math.max(1, i2)};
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

    private static String format(String str) {
        StringBuilder append = new StringBuilder(VERSION_TAG).append('-');
        for (int i = 0; i < str.length(); i++) {
            if (i > 0 && i % 4 == 0) {
                append.append('-');
            }
            append.append(str.charAt(i));
        }
        append.append('-').append(checksum(str));
        return append.toString();
    }

    private static String checksum(String str) {
        CRC32 crc32 = new CRC32();
        try {
            crc32.update(str.getBytes("UTF-8"));
        } catch (Throwable th) {
        }
        long value = crc32.getValue() & 1048575;
        StringBuilder sb = new StringBuilder();
        for (int i = 3; i >= 0; i--) {
            sb.append(B32.charAt((int) ((value >> (i * 5)) & 31)));
        }
        return sb.toString();
    }

    private static byte[] gzip(byte[] bArr) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        GZIPOutputStream gZIPOutputStream = new GZIPOutputStream(byteArrayOutputStream);
        try {
            gZIPOutputStream.write(bArr);
            gZIPOutputStream.finish();
            gZIPOutputStream.close();
            return byteArrayOutputStream.toByteArray();
        } catch (Throwable th) {
            gZIPOutputStream.close();
            throw th;
        }
    }

    private static byte[] gunzip(byte[] bArr) throws IOException {
        GZIPInputStream gZIPInputStream = new GZIPInputStream(new ByteArrayInputStream(bArr));
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr2 = new byte[1024];
        int i = 0;
        while (true) {
            try {
                int read = gZIPInputStream.read(bArr2);
                if (read > 0) {
                    i += read;
                    if (i > MAX_JSON) {
                        throw new IOException("too large");
                    }
                    byteArrayOutputStream.write(bArr2, 0, read);
                } else {
                    gZIPInputStream.close();
                    return byteArrayOutputStream.toByteArray();
                }
            } catch (Throwable th) {
                gZIPInputStream.close();
                throw th;
            }
        }
    }

    public static void copyToClipboard(Context context, String str) {
        try {
            ClipboardManager clipboardManager = (ClipboardManager) context.getSystemService("clipboard");
            if (clipboardManager != null) {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("键流键位码", str));
            }
        } catch (Throwable th) {
        }
    }

    private static JSONObject itemToJson(MapItem mapItem) {
        JSONObject jSONObject = new JSONObject();
        try {
            if (mapItem.kind != 0) {
                jSONObject.put("k", mapItem.kind);
            }
            if (mapItem.keyCode != -1) {
                jSONObject.put("c", mapItem.keyCode);
            }
            if (mapItem.mode != 1) {
                jSONObject.put("m", mapItem.mode);
            }
            if (mapItem.dir != 0) {
                jSONObject.put("d", mapItem.dir);
            }
            if (mapItem.label != null && mapItem.label.length() > 0) {
                jSONObject.put("l", mapItem.label);
            }
            if (mapItem.comboKeys != null && mapItem.comboKeys.length > 0) {
                JSONArray jSONArray = new JSONArray();
                for (int i : mapItem.comboKeys) {
                    jSONArray.put(i);
                }
                jSONObject.put("ck", jSONArray);
            }
            if (mapItem.combo != 0) {
                jSONObject.put("co", mapItem.combo);
            }
            if (mapItem.x != -1) {
                jSONObject.put("x", mapItem.x);
            }
            if (mapItem.y != -1) {
                jSONObject.put("y", mapItem.y);
            }
            if (mapItem.sx != -1) {
                jSONObject.put("sx", mapItem.sx);
            }
            if (mapItem.sy != -1) {
                jSONObject.put("sy", mapItem.sy);
            }
            if (mapItem.radius != 120) {
                jSONObject.put("r", mapItem.radius);
            }
            if (mapItem.wheelRadius != 0) {
                jSONObject.put("wr", mapItem.wheelRadius);
            }
            if (mapItem.padX != -1) {
                jSONObject.put("px", mapItem.padX);
            }
            if (mapItem.padY != -1) {
                jSONObject.put("py", mapItem.padY);
            }
            if (mapItem.padR != 90) {
                jSONObject.put("pr", mapItem.padR);
            }
            if (mapItem.ku != -1) {
                jSONObject.put("ku", mapItem.ku);
            }
            if (mapItem.kd != -1) {
                jSONObject.put("kd", mapItem.kd);
            }
            if (mapItem.kl != -1) {
                jSONObject.put("kl", mapItem.kl);
            }
            if (mapItem.kr != -1) {
                jSONObject.put("kr", mapItem.kr);
            }
            if (mapItem.viewMode != 0) {
                jSONObject.put("vm", mapItem.viewMode);
            }
            if (mapItem.vdist != 260) {
                jSONObject.put("vd", mapItem.vdist);
            }
            if (mapItem.vspeed != 900) {
                jSONObject.put("vs", mapItem.vspeed);
            }
            if (mapItem.vinput != 0) {
                jSONObject.put("vi", mapItem.vinput);
            }
            if (mapItem.vsens != 100) {
                jSONObject.put("vsn", mapItem.vsens);
            }
            if (mapItem.mouseLock != 0) {
                jSONObject.put("ml", mapItem.mouseLock);
            }
            if (mapItem.jitter != 0) {
                jSONObject.put("jt", mapItem.jitter);
            }
            if (mapItem.trigHold != 0) {
                jSONObject.put("th", mapItem.trigHold);
            }
            if (mapItem.mrad != 0) {
                jSONObject.put("mr", mapItem.mrad);
            }
            if (mapItem.repeatMs != 90) {
                jSONObject.put("rep", mapItem.repeatMs);
            }
            if (mapItem.dragDelay != 120) {
                jSONObject.put("dd", mapItem.dragDelay);
            }
            if (mapItem.dragMs != 120) {
                jSONObject.put("dm", mapItem.dragMs);
            }
            if (mapItem.ox != 0) {
                jSONObject.put("ox", mapItem.ox);
            }
            if (mapItem.oy != 0) {
                jSONObject.put("oy", mapItem.oy);
            }
            if (!mapItem.enabled) {
                jSONObject.put("en", false);
            }
        } catch (Throwable th) {
        }
        return jSONObject;
    }

    private static MapItem itemFromJson(JSONObject jSONObject) throws CodeException {
        MapItem mapItem = new MapItem();
        mapItem.kind = jSONObject.optInt("k", 0);
        mapItem.keyCode = jSONObject.optInt("c", -1);
        mapItem.mode = jSONObject.optInt("m", 1);
        mapItem.dir = jSONObject.optInt("d", 0);
        mapItem.label = jSONObject.optString("l", "");
        JSONArray optJSONArray = jSONObject.optJSONArray("ck");
        if (optJSONArray != null && optJSONArray.length() > 0) {
            mapItem.comboKeys = new int[optJSONArray.length()];
            for (int i = 0; i < optJSONArray.length(); i++) {
                mapItem.comboKeys[i] = optJSONArray.optInt(i, -1);
            }
        }
        mapItem.combo = jSONObject.optInt("co", 0);
        mapItem.x = jSONObject.optInt("x", -1);
        mapItem.y = jSONObject.optInt("y", -1);
        mapItem.sx = jSONObject.optInt("sx", -1);
        mapItem.sy = jSONObject.optInt("sy", -1);
        mapItem.radius = jSONObject.optInt("r", 120);
        mapItem.wheelRadius = jSONObject.optInt("wr", 0);
        mapItem.padX = jSONObject.optInt("px", -1);
        mapItem.padY = jSONObject.optInt("py", -1);
        mapItem.padR = jSONObject.optInt("pr", 90);
        mapItem.ku = jSONObject.optInt("ku", -1);
        mapItem.kd = jSONObject.optInt("kd", -1);
        mapItem.kl = jSONObject.optInt("kl", -1);
        mapItem.kr = jSONObject.optInt("kr", -1);
        mapItem.viewMode = jSONObject.optInt("vm", 0);
        mapItem.vdist = jSONObject.optInt("vd", 260);
        mapItem.vspeed = jSONObject.optInt("vs", 900);
        mapItem.vinput = jSONObject.optInt("vi", 0);
        mapItem.vsens = jSONObject.optInt("vsn", 100);
        mapItem.mouseLock = jSONObject.optInt("ml", 0);
        mapItem.jitter = jSONObject.optInt("jt", 0);
        mapItem.trigHold = jSONObject.optInt("th", 0);
        mapItem.mrad = jSONObject.optInt("mr", 0);
        mapItem.repeatMs = jSONObject.optInt("rep", 90);
        mapItem.dragDelay = jSONObject.optInt("dd", 120);
        mapItem.dragMs = jSONObject.optInt("dm", 120);
        mapItem.ox = jSONObject.optInt("ox", 0);
        mapItem.oy = jSONObject.optInt("oy", 0);
        mapItem.enabled = jSONObject.optBoolean("en", true);
        if (mapItem.kind < 0 || mapItem.kind > 3 || mapItem.mode < 0 || mapItem.mode > 3) {
            throw new CodeException("键位码内容损坏，键位类型或模式非法");
        }
        return mapItem;
    }
}
