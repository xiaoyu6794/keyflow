package com.keyflow;

import org.json.JSONArray;
import org.json.JSONObject;

/** 一条键位映射。坐标是屏幕像素，所见即所得。 */
public class MapItem {
    public static final int MODE_TAP = 0;
    public static final int MODE_HOLD = 1;
    public static final int MODE_REPEAT = 2;
    public static final int MODE_DRAG = 3;
    public static final int KIND_KEY = 0;
    public static final int KIND_JOY = 1;
    public static final int KIND_WHEEL = 2;
    public static final int KIND_VIEW = 3;

    public int kind = KIND_KEY;     // 0 普通键位；1 滑动摇杆
    public int radius = 120;        // 游戏摇杆的注入半径（像素）
    /** 摇杆方向键的默认半径（像素）；0 表示沿用旧默认 170。 */
    public int wheelRadius = 0;
    public int padX = -1, padY = -1; // 手柄圆心（屏幕像素）
    public int padR = 90;            // 手柄半径（像素）
    public int id;
    public int keyCode = -1;
    /** 录制这个键位时所用的输入设备（蓝牙键盘/手柄）；旧数据为 -1 / 空。 */
    public int deviceId = -1;
    public String deviceName = "";
    /** 设备标注是否来自鼠标，用于避免把鼠标键位误标成键盘设备。 */
    public boolean deviceIsMouse = false;
    /** 组合键：录制顺序的多个键。长度 ≥ 2 时这一条由组合触发，keyCode 仍记第一个键。 */
    public int[] comboKeys = null;
    /** 组合触发方式：0 同时按；1 顺序按。 */
    public int combo = 0;
    public String label = "";
    public int mode = MODE_HOLD;
    public int dir = 0;             // 0 普通键；1 上 2 下 3 左 4 右（摇杆方向）
    /** 轮盘 / 视野滑动自己的四个方向键（直接存键码，不需要先在键位里建）。 */
    public int ku = -1, kd = -1, kl = -1, kr = -1;
    public int x = -1, y = -1;
    /** 滑动按键的起点；-1 表示不是滑动键。终点用 x,y。 */
    public int sx = -1, sy = -1;
    /** 视野滑动：0 平滑（按住持续外移）；1 间隔（点一次滑一段）。 */
    public int viewMode = 0;
    public int vdist = 260;
    public int vspeed = 900;
    /** 视野滑动输入：0 键盘滑动；1 鼠标滑动。 */
    public int vinput = 0;
    /** 鼠标滑动灵敏度（百分比）。 */
    public int vsens = 100;
    /** 鼠标滑动：1 = 必须按住左键才转视角。 */
    public int mouseLock = 0;
    /** 自动偏移：0 = 关；否则为随机半径（像素），每次点击落点都不同。 */
    public int jitter = 0;
    /** 触发方式：0 = 短按（按下即触发）；>0 = 长按，需按住这么久（ms）才触发。 */
    public int trigHold = 0;
    /** 按钮大小（屏幕上覆盖区域的半径，像素）；0 = 默认大小。 */
    public int size = 0;
    /** 鼠标视角的活动圆半径（像素，0=不限）；超出就绕到对面续接。 */
    public int mrad = 0;
    public int repeatMs = 90;
    /** 拖动：按下后多久才开始滑到终点（ms）。 */
    public int dragDelay = 120;
    /** 拖动：从起点滑到终点用多久（ms）。 */
    public int dragMs = 120;
    public int ox = 0, oy = 0;
    public int screenW = 0, screenH = 0;
    public String pkgs = "";
    public String layout = Cfg.DEFAULT_LAYOUT;
    public boolean enabled = true;

    public String title() {
        if (kind == KIND_JOY) return "触摸摇杆";
        if (kind == KIND_WHEEL) return "摇杆";
        if (kind == KIND_VIEW) return "视野滑动";
        if (label != null && label.length() > 0) return label;
        if (hasCombo()) return comboText("+");
        return keyCode == -1 ? "未设置" : Keys.name(keyCode);
    }

    /** 至少两个键才算组合。 */
    public boolean hasCombo() { return comboKeys != null && comboKeys.length >= 2; }

    /** 组合按录制顺序显示，如 Ctrl+C。 */
    public String comboText(String sep) {
        if (comboKeys == null || comboKeys.length == 0)
            return keyCode == -1 ? "未设置" : Keys.name(keyCode);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < comboKeys.length; i++) {
            if (i > 0) b.append(sep);
            b.append(Keys.name(comboKeys[i]));
        }
        return b.toString();
    }

    public String comboModeName() { return combo == 1 ? "顺序按" : "同时按"; }

    /** 这一条认的所有键（组合键或单键）。 */
    public int[] allKeys() {
        if (comboKeys != null && comboKeys.length > 0) return comboKeys;
        return new int[]{keyCode};
    }

    public static boolean has(int[] arr, int code) {
        if (arr == null) return false;
        for (int v : arr) if (v == code) return true;
        return false;
    }

    public boolean positioned() { return x >= 0 && y >= 0; }

    /** 滑动按键：按下去，从起点滑到终点再抬起。 */
    public boolean isSwipe() { return sx >= 0 && sy >= 0; }

    public int dirFor(int code) {
        if (code < 0) return 0;
        if (code == ku) return 1;
        if (code == kd) return 2;
        if (code == kl) return 3;
        if (code == kr) return 4;
        return 0;
    }

    /** 摇杆有没有指定方向键（没指定时运行时会退化成直接用 W/A/S/D）。 */
    public boolean hasDirs() { return ku >= 0 || kd >= 0 || kl >= 0 || kr >= 0; }

    /** 摇杆方向键的默认半径：新版可调，旧数据回退 170。 */
    public int wheelRadiusPx() { return wheelRadius > 0 ? wheelRadius : 170; }

    public int dirKey(int d) {
        switch (d) {
            case 1: return ku;
            case 2: return kd;
            case 3: return kl;
            case 4: return kr;
            default: return -1;
        }
    }

    public void setDirKey(int d, int code) {
        switch (d) {
            case 1: ku = code; break;
            case 2: kd = code; break;
            case 3: kl = code; break;
            case 4: kr = code; break;
            default: break;
        }
    }

    public boolean matches(String pkg) {
        if (pkgs == null || pkgs.trim().length() == 0) return true;
        if (pkg == null) return false;
        for (String s : pkgs.split(",")) {
            if (s.trim().equals(pkg)) return true;
        }
        return false;
    }

    public int pkgCount() {
        if (pkgs == null || pkgs.trim().length() == 0) return 0;
        int n = 0;
        for (String s : pkgs.split(",")) if (s.trim().length() > 0) n++;
        return n;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("kind", kind);
            o.put("rad", radius);
            o.put("wrad", wheelRadius);
            o.put("dev", deviceId);
            o.put("devn", deviceName == null ? "" : deviceName);
            o.put("devm", deviceIsMouse);
            o.put("padx", padX);
            o.put("pady", padY);
            o.put("padr", padR);
            o.put("key", keyCode);
            if (hasCombo()) {
                JSONArray a = new JSONArray();
                for (int k : comboKeys) a.put(k);
                o.put("ck", a);
            }
            o.put("cb", combo);
            o.put("label", label == null ? "" : label);
            o.put("mode", mode);
            o.put("dir", dir);
            o.put("x", x);
            o.put("y", y);
            o.put("sx", sx);
            o.put("sy", sy);
            o.put("vm", viewMode);
            o.put("vd", vdist);
            o.put("vs", vspeed);
            o.put("vi", vinput);
            o.put("vsn", vsens);
            o.put("ml", mouseLock);
            o.put("jt", jitter);
            o.put("th", trigHold);
            o.put("sz", size);
            o.put("mr", mrad);
            o.put("ku", ku);
            o.put("kd", kd);
            o.put("kl", kl);
            o.put("kr", kr);
            o.put("rep", repeatMs);
            o.put("dd", dragDelay);
            o.put("dm", dragMs);
            o.put("ox", ox);
            o.put("oy", oy);
            o.put("sw", screenW);
            o.put("sh", screenH);
            o.put("pkgs", pkgs == null ? "" : pkgs);
            o.put("lyt", layout == null ? Cfg.DEFAULT_LAYOUT : layout);
            o.put("on", enabled);
        } catch (Throwable ignored) {}
        return o;
    }

    public static MapItem from(JSONObject o) {
        if (o == null) return null;
        MapItem m = new MapItem();
        try {
            m.id = o.optInt("id", 0);
            m.kind = o.optInt("kind", KIND_KEY);
            m.radius = o.optInt("rad", 120);
            m.wheelRadius = o.optInt("wrad", 0);
            m.deviceId = o.optInt("dev", -1);
            m.deviceName = o.optString("devn", "");
            m.deviceIsMouse = o.optBoolean("devm", false);
            m.padX = o.optInt("padx", -1);
            m.padY = o.optInt("pady", -1);
            m.padR = o.optInt("padr", 90);
            m.keyCode = o.optInt("key", -1);
            JSONArray a = o.optJSONArray("ck");
            if (a != null && a.length() > 0) {
                int[] ck = new int[a.length()];
                for (int i = 0; i < a.length(); i++) ck[i] = a.optInt(i, -1);
                m.comboKeys = ck;
            }
            m.combo = o.optInt("cb", 0);
            m.label = o.optString("label", "");
            m.mode = o.optInt("mode", MODE_HOLD);
            m.dir = o.optInt("dir", 0);
            m.x = o.optInt("x", -1);
            m.y = o.optInt("y", -1);
            m.sx = o.optInt("sx", -1);
            m.sy = o.optInt("sy", -1);
            m.viewMode = o.optInt("vm", 0);
            m.vdist = o.optInt("vd", 260);
            m.vspeed = o.optInt("vs", 900);
            m.vinput = o.optInt("vi", 0);
            m.vsens = o.optInt("vsn", 100);
            m.mouseLock = o.optInt("ml", 0);
            m.jitter = o.optInt("jt", 0);
            m.trigHold = o.optInt("th", 0);
            m.size = o.optInt("sz", 0);
            m.mrad = o.optInt("mr", 0);
            m.ku = o.optInt("ku", -1);
            m.kd = o.optInt("kd", -1);
            m.kl = o.optInt("kl", -1);
            m.kr = o.optInt("kr", -1);
            m.repeatMs = o.optInt("rep", 90);
            m.dragDelay = Math.max(0, Math.min(2000, o.optInt("dd", 120)));
            m.dragMs = Math.max(80, Math.min(1200, o.optInt("dm", 220)));
            m.ox = o.optInt("ox", 0);
            m.oy = o.optInt("oy", 0);
            m.screenW = o.optInt("sw", 0);
            m.screenH = o.optInt("sh", 0);
            m.pkgs = o.optString("pkgs", "");
            m.layout = o.optString("lyt", Cfg.DEFAULT_LAYOUT);
            if (m.layout == null || m.layout.length() == 0) m.layout = Cfg.DEFAULT_LAYOUT;
            m.enabled = o.optBoolean("on", true);
            return m;
        } catch (Throwable t) {
            return null;
        }
    }
}
