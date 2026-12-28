package com.keyflow;

import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class MapItem {
    public static final int KIND_JOY = 1;
    public static final int KIND_KEY = 0;
    public static final int KIND_VIEW = 3;
    public static final int KIND_WHEEL = 2;
    public static final int MODE_DRAG = 3;
    public static final int MODE_HOLD = 1;
    public static final int MODE_REPEAT = 2;
    public static final int MODE_TAP = 0;
    public int id;
    public int kind = 0;
    public int radius = 120;
    public int wheelRadius = 0;
    public int padX = -1;
    public int padY = -1;
    public int padR = 90;
    public int keyCode = -1;
    public int deviceId = -1;
    public String deviceName = "";
    public boolean deviceIsMouse = false;
    public int[] comboKeys = null;
    public int combo = 0;
    public String label = "";
    public int mode = 1;
    public int dir = 0;
    public int ku = -1;
    public int kd = -1;
    public int kl = -1;
    public int kr = -1;
    public int x = -1;
    public int y = -1;
    public int sx = -1;
    public int sy = -1;
    public int viewMode = 0;
    public int vdist = 260;
    public int vspeed = 900;
    public int vinput = 0;
    public int vsens = 100;
    public int mouseLock = 0;
    public int jitter = 0;
    public int trigHold = 0;
    public int size = 0;
    public int mrad = 0;
    public int repeatMs = 90;
    public int dragDelay = 120;
    public int dragMs = 120;
    public int ox = 0;
    public int oy = 0;
    public int screenW = 0;
    public int screenH = 0;
    public String pkgs = "";
    public String layout = Cfg.DEFAULT_LAYOUT;
    public boolean enabled = true;

    public String title() {
        return this.kind == 1 ? "触摸摇杆" : this.kind == 2 ? "摇杆" : this.kind == 3 ? "视野滑动" : (this.label == null || this.label.length() <= 0) ? hasCombo() ? comboText("+") : this.keyCode == -1 ? "未设置" : Keys.name(this.keyCode) : this.label;
    }

    public boolean hasCombo() {
        return this.comboKeys != null && this.comboKeys.length >= 2;
    }

    public String comboText(String str) {
        if (this.comboKeys == null || this.comboKeys.length == 0) {
            return this.keyCode == -1 ? "未设置" : Keys.name(this.keyCode);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < this.comboKeys.length; i++) {
            if (i > 0) {
                sb.append(str);
            }
            sb.append(Keys.name(this.comboKeys[i]));
        }
        return sb.toString();
    }

    public String comboModeName() {
        return this.combo == 1 ? "顺序按" : "同时按";
    }

    public static boolean has(int[] iArr, int i) {
        if (iArr == null) {
            return false;
        }
        for (int i2 : iArr) {
            if (i2 == i) {
                return true;
            }
        }
        return false;
    }

    public boolean positioned() {
        return this.x >= 0 && this.y >= 0;
    }

    public boolean isSwipe() {
        return this.sx >= 0 && this.sy >= 0;
    }

    public int dirFor(int i) {
        if (i < 0) {
            return 0;
        }
        if (i == this.ku) {
            return 1;
        }
        if (i == this.kd) {
            return 2;
        }
        if (i == this.kl) {
            return 3;
        }
        return i == this.kr ? 4 : 0;
    }

    public int wheelRadiusPx() {
        if (this.wheelRadius > 0) {
            return this.wheelRadius;
        }
        return 170;
    }

    public int dirKey(int i) {
        switch (i) {
            case 1:
                return this.ku;
            case 2:
                return this.kd;
            case 3:
                return this.kl;
            case 4:
                return this.kr;
            default:
                return -1;
        }
    }

    public void setDirKey(int i, int i2) {
        switch (i) {
            case 1:
                this.ku = i2;
                break;
            case 2:
                this.kd = i2;
                break;
            case 3:
                this.kl = i2;
                break;
            case 4:
                this.kr = i2;
                break;
        }
    }

    public boolean matches(String str) {
        if (this.pkgs == null || this.pkgs.trim().length() == 0) {
            return true;
        }
        if (str == null) {
            return false;
        }
        for (String str2 : this.pkgs.split(",")) {
            if (str2.trim().equals(str)) {
                return true;
            }
        }
        return false;
    }

    public int pkgCount() {
        if (this.pkgs == null || this.pkgs.trim().length() == 0) {
            return 0;
        }
        int i = 0;
        for (String str : this.pkgs.split(",")) {
            if (str.trim().length() > 0) {
                i++;
            }
        }
        return i;
    }

    public JSONObject toJson() {
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("id", this.id);
            jSONObject.put("kind", this.kind);
            jSONObject.put("rad", this.radius);
            jSONObject.put("wrad", this.wheelRadius);
            jSONObject.put("dev", this.deviceId);
            String str = "";
            jSONObject.put("devn", this.deviceName == null ? "" : this.deviceName);
            jSONObject.put("devm", this.deviceIsMouse);
            jSONObject.put("padx", this.padX);
            jSONObject.put("pady", this.padY);
            jSONObject.put("padr", this.padR);
            jSONObject.put("key", this.keyCode);
            if (hasCombo()) {
                JSONArray jSONArray = new JSONArray();
                for (int i : this.comboKeys) {
                    jSONArray.put(i);
                }
                jSONObject.put("ck", jSONArray);
            }
            jSONObject.put("cb", this.combo);
            jSONObject.put("label", this.label == null ? "" : this.label);
            jSONObject.put("mode", this.mode);
            jSONObject.put("dir", this.dir);
            jSONObject.put("x", this.x);
            jSONObject.put("y", this.y);
            jSONObject.put("sx", this.sx);
            jSONObject.put("sy", this.sy);
            jSONObject.put("vm", this.viewMode);
            jSONObject.put("vd", this.vdist);
            jSONObject.put("vs", this.vspeed);
            jSONObject.put("vi", this.vinput);
            jSONObject.put("vsn", this.vsens);
            jSONObject.put("ml", this.mouseLock);
            jSONObject.put("jt", this.jitter);
            jSONObject.put("th", this.trigHold);
            jSONObject.put("sz", this.size);
            jSONObject.put("mr", this.mrad);
            jSONObject.put("ku", this.ku);
            jSONObject.put("kd", this.kd);
            jSONObject.put("kl", this.kl);
            jSONObject.put("kr", this.kr);
            jSONObject.put("rep", this.repeatMs);
            jSONObject.put("dd", this.dragDelay);
            jSONObject.put("dm", this.dragMs);
            jSONObject.put("ox", this.ox);
            jSONObject.put("oy", this.oy);
            jSONObject.put("sw", this.screenW);
            jSONObject.put("sh", this.screenH);
            if (this.pkgs != null) {
                str = this.pkgs;
            }
            jSONObject.put(AppPickerActivity.EXTRA_PKGS, str);
            jSONObject.put("lyt", this.layout == null ? Cfg.DEFAULT_LAYOUT : this.layout);
            jSONObject.put("on", this.enabled);
        } catch (Throwable th) {
        }
        return jSONObject;
    }

    public static MapItem from(JSONObject jSONObject) {
        if (jSONObject == null) {
            return null;
        }
        MapItem mapItem = new MapItem();
        try {
            mapItem.id = jSONObject.optInt("id", 0);
            mapItem.kind = jSONObject.optInt("kind", 0);
            mapItem.radius = jSONObject.optInt("rad", 120);
            mapItem.wheelRadius = jSONObject.optInt("wrad", 0);
            mapItem.deviceId = jSONObject.optInt("dev", -1);
            mapItem.deviceName = jSONObject.optString("devn", "");
            mapItem.deviceIsMouse = jSONObject.optBoolean("devm", false);
            mapItem.padX = jSONObject.optInt("padx", -1);
            mapItem.padY = jSONObject.optInt("pady", -1);
            mapItem.padR = jSONObject.optInt("padr", 90);
            mapItem.keyCode = jSONObject.optInt("key", -1);
            JSONArray optJSONArray = jSONObject.optJSONArray("ck");
            if (optJSONArray != null && optJSONArray.length() > 0) {
                int[] iArr = new int[optJSONArray.length()];
                for (int i = 0; i < optJSONArray.length(); i++) {
                    iArr[i] = optJSONArray.optInt(i, -1);
                }
                mapItem.comboKeys = iArr;
            }
            mapItem.combo = jSONObject.optInt("cb", 0);
            mapItem.label = jSONObject.optString("label", "");
            mapItem.mode = jSONObject.optInt("mode", 1);
            mapItem.dir = jSONObject.optInt("dir", 0);
            mapItem.x = jSONObject.optInt("x", -1);
            mapItem.y = jSONObject.optInt("y", -1);
            mapItem.sx = jSONObject.optInt("sx", -1);
            mapItem.sy = jSONObject.optInt("sy", -1);
            mapItem.viewMode = jSONObject.optInt("vm", 0);
            mapItem.vdist = jSONObject.optInt("vd", 260);
            mapItem.vspeed = jSONObject.optInt("vs", 900);
            mapItem.vinput = jSONObject.optInt("vi", 0);
            mapItem.vsens = jSONObject.optInt("vsn", 100);
            mapItem.mouseLock = jSONObject.optInt("ml", 0);
            mapItem.jitter = jSONObject.optInt("jt", 0);
            mapItem.trigHold = jSONObject.optInt("th", 0);
            mapItem.size = jSONObject.optInt("sz", 0);
            mapItem.mrad = jSONObject.optInt("mr", 0);
            mapItem.ku = jSONObject.optInt("ku", -1);
            mapItem.kd = jSONObject.optInt("kd", -1);
            mapItem.kl = jSONObject.optInt("kl", -1);
            mapItem.kr = jSONObject.optInt("kr", -1);
            mapItem.repeatMs = jSONObject.optInt("rep", 90);
            mapItem.dragDelay = Math.max(0, Math.min(2000, jSONObject.optInt("dd", 120)));
            mapItem.dragMs = Math.max(80, Math.min(1200, jSONObject.optInt("dm", 220)));
            mapItem.ox = jSONObject.optInt("ox", 0);
            mapItem.oy = jSONObject.optInt("oy", 0);
            mapItem.screenW = jSONObject.optInt("sw", 0);
            mapItem.screenH = jSONObject.optInt("sh", 0);
            mapItem.pkgs = jSONObject.optString(AppPickerActivity.EXTRA_PKGS, "");
            mapItem.layout = jSONObject.optString("lyt", Cfg.DEFAULT_LAYOUT);
            if (mapItem.layout == null || mapItem.layout.length() == 0) {
                mapItem.layout = Cfg.DEFAULT_LAYOUT;
            }
            mapItem.enabled = jSONObject.optBoolean("on", true);
            return mapItem;
        } catch (Throwable th) {
            return null;
        }
    }
}
