package com.dsh.keyflow;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Point;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 键位方案分享码：KF1-<base64url 分组>-<4 位校验>。
 * 内容含方案名、创建屏幕宽高、键位数组；数据压缩后再 Base64，校验位用 CRC32 低 20 位。
 */
public final class LayoutCode {
    public static final String VERSION_TAG = "KF1";
    private static final String B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int MAX_JSON = 2048 * 1024;

    public static final class CodeException extends Exception {
        public CodeException(String message) { super(message); }
    }

    public static final class Layout {
        public String name;
        public int width;
        public int height;
        public final List<MapItem> items = new ArrayList<>();
    }

    public static final class ImportResult {
        public final String layout;
        public final int count;
        public final boolean overwrote;
        ImportResult(String layout, int count, boolean overwrote) {
            this.layout = layout;
            this.count = count;
            this.overwrote = overwrote;
        }
    }

    private LayoutCode() {}

    public static String encode(Context c, String pkg, String layout) throws CodeException {
        if (c == null) throw new CodeException("无法读取键位");
        String lay = (layout == null || layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : layout;
        try {
            JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("n", lay);
            List<MapItem> selected = new ArrayList<>();
            for (MapItem m : Cfg.items(c)) {
                String ml = (m.layout == null || m.layout.length() == 0) ? Cfg.DEFAULT_LAYOUT : m.layout;
                if (!Cfg.inPkg(m, pkg) || !lay.equals(ml)) continue;
                selected.add(m);
            }
            int maxX = 0, maxY = 0;
            for (MapItem m : selected) {
                if (m.x >= 0) maxX = Math.max(maxX, m.x);
                if (m.y >= 0) maxY = Math.max(maxY, m.y);
            }
            // 基准用“导出时当前设备的真实屏幕尺寸”，只按键位实际方向选横/竖；
            // 旧数据里的 item.screenW/H 可能是历史残留，不能拿来当分辨率基准。
            int[] sz = displaySize(c);
            int longDim = Math.max(sz[0], sz[1]);
            int shortDim = Math.min(sz[0], sz[1]);
            boolean landscape = false;
            boolean orientKnown = false;
            for (MapItem m : selected) {
                if (!m.positioned() || m.screenW <= 0 || m.screenH <= 0) continue;
                landscape = m.screenW > m.screenH;
                orientKnown = true;
                break;
            }
            if (!orientKnown) landscape = sz[0] > sz[1];
            if (maxX > shortDim && maxY <= shortDim) landscape = true;
            else if (maxY > shortDim && maxX <= shortDim) landscape = false;
            int baseW = landscape ? longDim : shortDim;
            int baseH = landscape ? shortDim : longDim;
            root.put("w", Math.max(1, baseW));
            root.put("h", Math.max(1, baseH));
            JSONArray arr = new JSONArray();
            for (MapItem m : selected) arr.put(itemToJson(m));
            root.put("i", arr);
            byte[] data = root.toString().getBytes("UTF-8");
            byte[] gz = gzip(data);
            String payload = Base64.encodeToString(gz, Base64.NO_WRAP | Base64.NO_PADDING);
            return format(payload);
        } catch (Throwable t) {
            throw new CodeException("生成键位码失败，请重试");
        }
    }

    public static Layout decode(String raw) throws CodeException {
        if (raw == null || raw.trim().length() == 0) {
            throw new CodeException("键位码为空，请先粘贴键位码");
        }
        String s = raw.replaceAll("\\s+", "");
        if (!s.startsWith(VERSION_TAG + "-")) {
            if (s.startsWith("KF")) {
                throw new CodeException("键位码版本不兼容，请使用 KF1 版本");
            }
            throw new CodeException("键位码格式错误，应以 KF1- 开头");
        }
        String body = s.substring(VERSION_TAG.length() + 1).replace("-", "");
        if (body.length() < 5) {
            throw new CodeException("键位码格式错误，内容过短");
        }
        String payload = body.substring(0, body.length() - 4);
        String chk = body.substring(body.length() - 4);
        for (int i = 0; i < payload.length(); i++) {
            char ch = payload.charAt(i);
            if (!((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')
                    || (ch >= '0' && ch <= '9') || ch == '+' || ch == '/')) {
                throw new CodeException("键位码格式错误，包含非法字符");
            }
        }
        for (int i = 0; i < chk.length(); i++) {
            if (B32.indexOf(chk.charAt(i)) < 0) {
                throw new CodeException("键位码格式错误，校验码非法");
            }
        }
        if (!checksum(payload).equals(chk)) {
            throw new CodeException("键位码校验失败，可能漏字符或输错字符");
        }
        try {
            String padded = payload;
            while (padded.length() % 4 != 0) padded += "=";
            byte[] gz = Base64.decode(padded, Base64.NO_WRAP);
            byte[] data = gunzip(gz);
            JSONObject root = new JSONObject(new String(data, "UTF-8"));
            int v = root.optInt("v", 0);
            if (v != 1) throw new CodeException("键位码版本不兼容，请使用 KF1 版本");
            String name = root.optString("n", "").trim();
            int w = root.optInt("w", 0);
            int h = root.optInt("h", 0);
            if (name.length() == 0 || w <= 0 || h <= 0) {
                throw new CodeException("键位码内容损坏，缺少方案名或分辨率");
            }
            JSONArray arr = root.optJSONArray("i");
            if (arr == null) throw new CodeException("键位码内容损坏，缺少键位列表");
            Layout out = new Layout();
            out.name = name;
            out.width = w;
            out.height = h;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) throw new CodeException("键位码内容损坏，键位格式错误");
                out.items.add(itemFromJson(o));
            }
            return out;
        } catch (CodeException e) {
            throw e;
        } catch (Throwable t) {
            throw new CodeException("键位码内容损坏或格式错误");
        }
    }

    public static ImportResult apply(Context c, String pkg, Layout code) throws CodeException {
        if (code == null) throw new CodeException("键位码为空");
        try {
            String scope = pkg == null ? "" : pkg;
            // 键位码整张卡片对应当前选中的方案：导入到当前方案，而不是新建方案。
            String target = Cfg.activeLayout(c, scope);
            Cfg.addLayout(c, scope, target);

            List<MapItem> all = Cfg.items(c);
            for (int i = all.size() - 1; i >= 0; i--) {
                MapItem m = all.get(i);
                String ml = (m.layout == null || m.layout.length() == 0)
                        ? Cfg.DEFAULT_LAYOUT : m.layout;
                if (!target.equals(ml) || !Cfg.inPkg(m, scope)) continue;
                String remain = removePkg(m.pkgs, scope);
                if (remain.length() == 0) all.remove(i);
                else m.pkgs = remain;
            }
            int nextId = Cfg.nextId(c);
            int[] sz = displaySize(c);
            int cw = sz[0];
            int ch = sz[1];
            int baseW = code.width;
            int baseH = code.height;
            int maxX = 0, maxY = 0;
            for (MapItem m : code.items) {
                if (m.x >= 0) maxX = Math.max(maxX, m.x);
                if (m.y >= 0) maxY = Math.max(maxY, m.y);
            }
            // 兼容旧版从竖屏应用页生成、实为横屏坐标的键位码。
            if (baseW < baseH && maxX > baseW) {
                int t = baseW; baseW = baseH; baseH = t;
            } else if (baseH < baseW && maxY > baseH) {
                int t = baseW; baseW = baseH; baseH = t;
            }
            // 以码里的横竖方向为准，取当前屏幕同方向的宽高。
            if ((cw > ch) != (baseW > baseH)) {
                int t = cw; cw = ch; ch = t;
            }
            float scaleX = cw / (float) baseW;
            float scaleY = ch / (float) baseH;
            float scaleR = Math.min(scaleX, scaleY);
            for (MapItem src : code.items) {
                MapItem m = src;
                m.id = nextId++;
                m.layout = target;
                m.pkgs = scope;
                m.screenW = cw;
                m.screenH = ch;
                scaleItem(m, scaleX, scaleY, scaleR);
                all.add(m);
            }
            Cfg.saveItems(c, all);
            Cfg.switchLayout(c, scope, target);
            return new ImportResult(target, code.items.size(), false);
        } catch (Throwable t) {
            throw new CodeException("导入键位码失败，请重试");
        }
    }

    private static void scaleItem(MapItem m, float sx, float sy, float sr) {
        m.x = scaleCoord(m.x, sx);
        m.y = scaleCoord(m.y, sy);
        m.sx = scaleCoord(m.sx, sx);
        m.sy = scaleCoord(m.sy, sy);
        m.padX = scaleCoord(m.padX, sx);
        m.padY = scaleCoord(m.padY, sy);
        m.ox = Math.round(m.ox * sx);
        m.oy = Math.round(m.oy * sy);
        if (m.radius > 0) m.radius = Math.max(1, Math.round(m.radius * sr));
        if (m.kind == MapItem.KIND_WHEEL) {
            int wr = m.wheelRadius > 0 ? m.wheelRadius : 170;
            m.wheelRadius = Math.max(1, Math.round(wr * sr));
        }
        if (m.padR > 0) m.padR = Math.max(1, Math.round(m.padR * sr));
        if (m.vdist > 0) m.vdist = Math.max(1, Math.round(m.vdist * sr));
        if (m.mrad > 0) m.mrad = Math.max(1, Math.round(m.mrad * sr));
        if (m.jitter > 0) m.jitter = Math.max(1, Math.round(m.jitter * sr));
    }

    private static int scaleCoord(int v, float scale) {
        if (v < 0) return v;
        return Math.max(0, Math.round(v * scale));
    }

    private static int[] displaySize(Context c) {
        int w = 0, h = 0;
        try {
            WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            Point p = new Point();
            wm.getDefaultDisplay().getRealSize(p);
            w = p.x;
            h = p.y;
        } catch (Throwable ignored) {}
        if (w <= 0 || h <= 0) {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            w = dm.widthPixels;
            h = dm.heightPixels;
        }
        return new int[]{Math.max(1, w), Math.max(1, h)};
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

    private static String format(String payload) {
        StringBuilder b = new StringBuilder(VERSION_TAG).append('-');
        for (int i = 0; i < payload.length(); i++) {
            if (i > 0 && i % 4 == 0) b.append('-');
            b.append(payload.charAt(i));
        }
        b.append('-').append(checksum(payload));
        return b.toString();
    }

    private static String checksum(String payload) {
        CRC32 crc = new CRC32();
        try {
            crc.update(payload.getBytes("UTF-8"));
        } catch (Throwable ignored) {}
        long v = crc.getValue() & 0xFFFFF;
        StringBuilder b = new StringBuilder();
        for (int i = 3; i >= 0; i--) b.append(B32.charAt((int) ((v >> (i * 5)) & 31)));
        return b.toString();
    }

    private static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        GZIPOutputStream go = new GZIPOutputStream(bo);
        try {
            go.write(data);
            go.finish();
        } finally {
            go.close();
        }
        return bo.toByteArray();
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n, total = 0;
        try {
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_JSON) throw new IOException("too large");
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
        }
        return out.toByteArray();
    }

    public static void copyToClipboard(Context c, String code) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("键流键位码", code));
            }
        } catch (Throwable ignored) {}
    }

    private static JSONObject itemToJson(MapItem m) {
        JSONObject o = new JSONObject();
        try {
            if (m.kind != MapItem.KIND_KEY) o.put("k", m.kind);
            if (m.keyCode != -1) o.put("c", m.keyCode);
            if (m.mode != MapItem.MODE_HOLD) o.put("m", m.mode);
            if (m.dir != 0) o.put("d", m.dir);
            if (m.label != null && m.label.length() > 0) o.put("l", m.label);
            if (m.comboKeys != null && m.comboKeys.length > 0) {
                JSONArray a = new JSONArray();
                for (int k : m.comboKeys) a.put(k);
                o.put("ck", a);
            }
            if (m.combo != 0) o.put("co", m.combo);
            if (m.x != -1) o.put("x", m.x);
            if (m.y != -1) o.put("y", m.y);
            if (m.sx != -1) o.put("sx", m.sx);
            if (m.sy != -1) o.put("sy", m.sy);
            if (m.radius != 120) o.put("r", m.radius);
            if (m.wheelRadius != 0) o.put("wr", m.wheelRadius);
            if (m.padX != -1) o.put("px", m.padX);
            if (m.padY != -1) o.put("py", m.padY);
            if (m.padR != 90) o.put("pr", m.padR);
            if (m.ku != -1) o.put("ku", m.ku);
            if (m.kd != -1) o.put("kd", m.kd);
            if (m.kl != -1) o.put("kl", m.kl);
            if (m.kr != -1) o.put("kr", m.kr);
            if (m.viewMode != 0) o.put("vm", m.viewMode);
            if (m.vdist != 260) o.put("vd", m.vdist);
            if (m.vspeed != 900) o.put("vs", m.vspeed);
            if (m.vinput != 0) o.put("vi", m.vinput);
            if (m.vsens != 100) o.put("vsn", m.vsens);
            if (m.mouseLock != 0) o.put("ml", m.mouseLock);
            if (m.jitter != 0) o.put("jt", m.jitter);
            if (m.trigHold != 0) o.put("th", m.trigHold);
            if (m.mrad != 0) o.put("mr", m.mrad);
            if (m.repeatMs != 90) o.put("rep", m.repeatMs);
            if (m.dragDelay != 120) o.put("dd", m.dragDelay);
            if (m.dragMs != 120) o.put("dm", m.dragMs);
            if (m.ox != 0) o.put("ox", m.ox);
            if (m.oy != 0) o.put("oy", m.oy);
            if (!m.enabled) o.put("en", false);
        } catch (Throwable ignored) {}
        return o;
    }

    private static MapItem itemFromJson(JSONObject o) throws CodeException {
        MapItem m = new MapItem();
        m.kind = o.optInt("k", MapItem.KIND_KEY);
        m.keyCode = o.optInt("c", -1);
        m.mode = o.optInt("m", MapItem.MODE_HOLD);
        m.dir = o.optInt("d", 0);
        m.label = o.optString("l", "");
        JSONArray ck = o.optJSONArray("ck");
        if (ck != null && ck.length() > 0) {
            m.comboKeys = new int[ck.length()];
            for (int i = 0; i < ck.length(); i++) m.comboKeys[i] = ck.optInt(i, -1);
        }
        m.combo = o.optInt("co", 0);
        m.x = o.optInt("x", -1);
        m.y = o.optInt("y", -1);
        m.sx = o.optInt("sx", -1);
        m.sy = o.optInt("sy", -1);
        m.radius = o.optInt("r", 120);
        m.wheelRadius = o.optInt("wr", 0);
        m.padX = o.optInt("px", -1);
        m.padY = o.optInt("py", -1);
        m.padR = o.optInt("pr", 90);
        m.ku = o.optInt("ku", -1);
        m.kd = o.optInt("kd", -1);
        m.kl = o.optInt("kl", -1);
        m.kr = o.optInt("kr", -1);
        m.viewMode = o.optInt("vm", 0);
        m.vdist = o.optInt("vd", 260);
        m.vspeed = o.optInt("vs", 900);
        m.vinput = o.optInt("vi", 0);
        m.vsens = o.optInt("vsn", 100);
        m.mouseLock = o.optInt("ml", 0);
        m.jitter = o.optInt("jt", 0);
        m.trigHold = o.optInt("th", 0);
        m.mrad = o.optInt("mr", 0);
        m.repeatMs = o.optInt("rep", 90);
        m.dragDelay = o.optInt("dd", 120);
        m.dragMs = o.optInt("dm", 120);
        m.ox = o.optInt("ox", 0);
        m.oy = o.optInt("oy", 0);
        m.enabled = o.optBoolean("en", true);
        if (m.kind < 0 || m.kind > 3 || m.mode < 0 || m.mode > 3) {
            throw new CodeException("键位码内容损坏，键位类型或模式非法");
        }
        return m;
    }
}
