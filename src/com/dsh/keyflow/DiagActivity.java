package com.dsh.keyflow;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/** 诊断页：键盘/手柄按键实时高亮、外设列表、服务状态、触摸测试和日志。 */
public class DiagActivity extends ZoomActivity {
    private TextView status;
    private TextView log;
    private TextView touchLog;
    private TextView mouseState;
    private LinearLayout devBox;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final StringBuilder events = new StringBuilder();
    private Pad pad;

    private final LinkedHashMap<Integer, TextView> keyViews = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, TextView> padViews = new LinkedHashMap<>();
    private final HashSet<Integer> lit = new HashSet<>();
    private int ticks = 0;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            paintKeys();
            ticks++;
            if (ticks % 5 == 0) update();
            if (ticks % 20 == 0) fillDevices();
            h.postDelayed(this, 120);
        }
    };

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(build());
    }

    @Override protected void onResume() {
        super.onResume();
        h.post(tick);
    }

    @Override protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    private View build() {
        LinearLayout root = Ui.col(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, "诊断", 20, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView copy = Ui.text(this, "复制日志", 12, Ui.ACCENT, true);
        copy.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("keyflow-log", Diag.dump()));
                Notif.toast(DiagActivity.this, "日志已复制");
            }
        });
        bar.addView(copy);
        root.addView(bar);

        ScrollView sc = new ScrollView(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, 0, sp, Ui.dp(this, 24));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        content.addView(Ui.section(this, "键盘"));
        content.addView(keyboardCard());

        content.addView(Ui.section(this, "手柄"));
        content.addView(gamepadCard());

        content.addView(Ui.section(this, "鼠标"));
        LinearLayout mouseCard = Ui.card(this);
        mouseState = Ui.text(this, "读取中…", 11.5f, Ui.INK, false);
        mouseState.setTypeface(Typeface.MONOSPACE);
        mouseState.setLineSpacing(Ui.dp(this, 4), 1f);
        mouseCard.addView(mouseState);
        TextView mHint = Ui.text(this, "移动数据来自「接管鼠标」；鼠标键（左右中侧键）要在接管状态下按才会记到这里。没接管的鼠标由游戏自己处理。", 9.5f, Ui.FAINT, false);
        mHint.setLineSpacing(Ui.dp(this, 2), 1f);
        mHint.setPadding(0, Ui.dp(this, 8), 0, 0);
        mouseCard.addView(mHint);
        content.addView(mouseCard);

        content.addView(Ui.section(this, "外设"));
        LinearLayout devCard = Ui.card(this);
        devBox = Ui.col(this);
        devCard.addView(devBox);
        content.addView(devCard);

        content.addView(Ui.section(this, "状态"));
        LinearLayout st = Ui.card(this);
        status = Ui.text(this, "读取中…", 11.5f, Ui.INK, false);
        status.setTypeface(Typeface.MONOSPACE);
        status.setLineSpacing(Ui.dp(this, 4), 1f);
        st.addView(status);
        content.addView(st);

        content.addView(Ui.section(this, "触摸测试"));
        LinearLayout test = Ui.card(this);
        TextView tip = Ui.text(this, "下面这块区域会记录收到的触摸事件。点按钮模拟一次注入，看是不是 DOWN → 保持 → UP。", 10.5f, Ui.FAINT, false);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        test.addView(tip);
        pad = new Pad(this);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 130));
        plp.topMargin = Ui.dp(this, 10);
        test.addView(pad, plp);
        LinearLayout btns = Ui.row(this);
        TextView tap = Ui.button(this, "注入一次点击", false, 44);
        TextView hold = Ui.button(this, "按住 1.2 秒", true, 44);
        LinearLayout.LayoutParams blp1 = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1);
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1);
        blp2.leftMargin = Ui.dp(this, 8);
        btns.addView(tap, blp1);
        btns.addView(hold, blp2);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(-1, -2);
        btlp.topMargin = Ui.dp(this, 10);
        test.addView(btns, btlp);
        tap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(false); }
        });
        hold.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(true); }
        });
        content.addView(test);

        content.addView(Ui.section(this, "触摸事件"));
        LinearLayout tl = Ui.card(this);
        touchLog = Ui.text(this, "（还没收到触摸）", 10, 0xFF4A4760, false);
        touchLog.setTypeface(Typeface.MONOSPACE);
        touchLog.setLineSpacing(Ui.dp(this, 2), 1f);
        tl.addView(touchLog);
        content.addView(tl);

        content.addView(Ui.section(this, "日志"));
        LinearLayout lg = Ui.card(this);
        log = Ui.text(this, "…", 9.5f, 0xFF4A4760, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setLineSpacing(Ui.dp(this, 2), 1f);
        lg.addView(log);
        content.addView(lg);

        return root;
    }

    private LinearLayout keyboardCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));

        int[] d1 = {KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4,
                KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8,
                KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_0};
        String[] l1 = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
        addRow(card, d1, l1, keyViews);

        addLetters(card, "QWERTYUIOP");
        addLetters(card, "ASDFGHJKL");
        addLetters(card, "ZXCVBNM");

        int[] d5 = {KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SPACE,
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_CTRL_LEFT,
                KeyEvent.KEYCODE_ALT_LEFT};
        String[] l5 = {"Tab", "Shift", "空格", "回车", "Esc", "Ctrl", "Alt"};
        addRow(card, d5, l5, keyViews);

        int[] d6 = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
        String[] l6 = {"↑", "↓", "←", "→"};
        addRow(card, d6, l6, keyViews);

        TextView hint = Ui.text(this, "按下键盘上的键，对应的方块会变深蓝；松开会恢复。", 9.5f, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(hint);
        return card;
    }

    private LinearLayout gamepadCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));

        int[] d1 = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2};
        String[] l1 = {"A", "B", "X", "Y", "L1", "R1", "L2", "R2"};
        addRow(card, d1, l1, padViews);

        int[] d2 = {KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
                KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT};
        String[] l2 = {"L3", "R3", "Start", "Select"};
        addRow(card, d2, l2, padViews);

        TextView hint = Ui.text(this, "蓝牙手柄的按键也会被拦截；这里能看到它到底有没有把按下/抬起传上来。", 9.5f, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(hint);
        return card;
    }

    private void addLetters(LinearLayout card, String letters) {
        int n = letters.length();
        int[] codes = new int[n];
        String[] labels = new String[n];
        for (int i = 0; i < n; i++) {
            char ch = letters.charAt(i);
            codes[i] = KeyEvent.KEYCODE_A + (ch - 'A');
            labels[i] = String.valueOf(ch);
        }
        addRow(card, codes, labels, keyViews);
    }

    private void addRow(LinearLayout card, int[] codes, String[] labels,
                        LinkedHashMap<Integer, TextView> into) {
        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = Ui.dp(this, 4);
        row.setLayoutParams(rlp);
        for (int i = 0; i < codes.length; i++) {
            TextView t = Ui.text(this, labels[i], 9.5f, Ui.SUB, true);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setBackground(Ui.round(0xFFF3F1FA, 7, this, 0, 0));
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0, Ui.dp(this, 30), 1f);
            lp.rightMargin = Ui.dp(this, 3);
            row.addView(t, lp);
            into.put(codes[i], t);
        }
        card.addView(row);
    }

    private void paintKeys() {
        MapService s = MapService.I;
        HashSet<Integer> on = new HashSet<>();
        if (s != null) {
            try {
                List<Integer> ks = s.pressedKeys();
                if (ks != null) on.addAll(ks);
            } catch (Throwable ignored) {}
        }
        if (on.equals(lit) && !keyViews.isEmpty()) return;
        lit.clear();
        lit.addAll(on);
        paint(keyViews, on);
        paint(padViews, on);
    }

    private void paint(LinkedHashMap<Integer, TextView> map, HashSet<Integer> on) {
        for (Integer code : map.keySet()) {
            TextView t = map.get(code);
            if (t == null) continue;
            boolean down = on.contains(code);
            t.setTextColor(down ? Color.WHITE : Ui.SUB);
            t.setBackground(Ui.round(down ? 0xFF3F6FE0 : 0xFFF3F1FA, 7, this, 0, 0));
        }
    }

    private void fillDevices() {
        if (devBox == null) return;
        devBox.removeAllViews();
        int n = 0;
        try {
            android.hardware.input.InputManager im =
                    (android.hardware.input.InputManager) getSystemService(Context.INPUT_SERVICE);
            if (im != null) {
                for (int id : im.getInputDeviceIds()) {
                    InputDevice d = im.getInputDevice(id);
                    if (d == null || d.isVirtual()) continue;
                    int src = d.getSources();
                    String kind = null;
                    if ((src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) kind = "手柄";
                    else if ((src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) kind = "手柄";
                    else if ((src & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) kind = "鼠标";
                    else if ((src & InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD) kind = "触控板";
                    else if ((src & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) kind = "键盘";
                    if (kind == null) continue;
                    n++;
                    LinearLayout row = Ui.row(this);
                    row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                    row.addView(Ui.pill(this, kind, 0xFF3F6FE0, 0xFFEAEDFF));
                    TextView name = Ui.text(this, "  " + d.getName(), 11.5f, Ui.INK, false);
                    name.setSingleLine(true);
                    row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                    row.addView(Ui.text(this, "#" + id, 10, Ui.FAINT, false));
                    devBox.addView(row);
                }
            }
        } catch (Throwable t) {
            devBox.addView(Ui.text(this, "读取外设失败：" + t, 10.5f, Ui.AMBER, false));
            return;
        }
        if (n == 0) {
            devBox.addView(Ui.text(this, "没有识别到外接键盘 / 鼠标 / 手柄（手机自带触摸屏不算）。", 10.5f, Ui.FAINT, false));
        }
    }

    private void inject(boolean hold) {
        MapService s = MapService.I;
        if (s == null) {
            Notif.toast(this, "无障碍服务未开启");
            return;
        }
        int[] loc = new int[2];
        pad.getLocationOnScreen(loc);
        int x = loc[0] + pad.getWidth() / 2;
        int y = loc[1] + pad.getHeight() / 2;
        if (hold) s.testHold(x, y, 1200);
        else s.testTap(x, y);
    }

    private void update() {
        MapService s = MapService.I;
        StringBuilder b = new StringBuilder();
        b.append("无障碍    ").append(s == null ? "未连接" : "已连接").append('\n');
        b.append("悬浮球    ").append(OverlayService.I == null ? "未开启" : "运行中").append('\n');
        b.append("前台      ").append(s == null ? "—" : MapService.fgStatic()).append('\n');
        b.append("最近按键  ").append(Diag.lastKey).append('\n');
        b.append("按住手指  ").append(s == null ? "—" : s.chain()).append('\n');
        b.append("注入次数  ").append(Diag.taps).append(" 点击 / 失败 ").append(Diag.fails).append('\n');
        b.append("最近注入  ").append(Diag.lastInject).append('\n');
        if (status != null) status.setText(b.toString());
        if (log != null) {
            String d = Diag.dump();
            if (d.length() > 2600) d = d.substring(0, 2600) + "…";
            log.setText(d);
        }
        if (touchLog != null) {
            String e = events.length() == 0 ? "（还没收到触摸）" : events.toString();
            touchLog.setText(e);
        }
        if (mouseState != null) {
            StringBuilder m = new StringBuilder();
            boolean cap = OverlayService.mouseCapturedNow();
            m.append("接管      ").append(cap ? "已接管" : "未接管（悬浮面板 → 接管鼠标）").append('\n');
            long now = android.os.SystemClock.uptimeMillis();
            String ago = OverlayService.mouseLastAt == 0 ? "—"
                    : ((now - OverlayService.mouseLastAt) / 1000) + " 秒前";
            m.append("移动      ").append(OverlayService.mouseEventCount).append(" 次 · 最近 dx ")
                    .append(Math.round(OverlayService.mouseLastDx)).append(" dy ")
                    .append(Math.round(OverlayService.mouseLastDy)).append('\n');
            m.append("最后移动  ").append(ago).append('\n');
            int mc = MapService.lastMouseCode;
            m.append("鼠标键    ").append(mc == 0 ? "还没按过" : Keys.name(mc))
                    .append(" · 共 ").append(MapService.mousePressCount).append(" 次").append('\n');
            m.append("左键      ").append(MapService.mouseLeftDown ? "按着" : "松开");
            mouseState.setText(m.toString());
        }
    }

    private void recordTouch(MotionEvent e) {
        String name;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: name = "DOWN"; break;
            case MotionEvent.ACTION_POINTER_DOWN: name = "PTR_DOWN"; break;
            case MotionEvent.ACTION_MOVE: name = "MOVE"; break;
            case MotionEvent.ACTION_UP: name = "UP"; break;
            case MotionEvent.ACTION_POINTER_UP: name = "PTR_UP"; break;
            case MotionEvent.ACTION_CANCEL: name = "CANCEL"; break;
            default: name = "?" + e.getActionMasked(); break;
        }
        int x = (int) e.getX(), y = (int) e.getY();
        events.insert(0, name + "  p=" + e.getPointerCount() + "  " + x + "," + y + "\n");
        if (events.length() > 900) events.setLength(900);
    }

    class Pad extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean down;
        Pad(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(down ? 0xFFE4E9FF : 0xFFF4F3FA);
            canvas.drawRoundRect(0, 0, w, h, Ui.dp(getContext(), 18), Ui.dp(getContext(), 18), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dp(getContext(), 1.2f));
            p.setColor(0xFFDCD8F0);
            canvas.drawRoundRect(0, 0, w, h, Ui.dp(getContext(), 18), Ui.dp(getContext(), 18), p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(down ? Ui.ACCENT : 0xFFDAD6EE);
            canvas.drawCircle(w / 2, h / 2, Math.min(w, h) * 0.18f, p);
            p.setColor(down ? 0xFFFFFFFF : 0xFF8A86A8);
            p.setTextSize(Ui.dp(getContext(), 11));
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(down ? "按住中" : "触摸测试区", w / 2, h / 2 + Math.min(w, h) * 0.34f, p);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            down = e.getActionMasked() == MotionEvent.ACTION_DOWN
                    || e.getActionMasked() == MotionEvent.ACTION_MOVE
                    || e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN;
            onTouchEventLog(e);
            invalidate();
            return true;
        }
    }

    private void onTouchEventLog(MotionEvent e) {
        recordTouch(e);
        if (touchLog != null) {
            String s = events.length() == 0 ? "（还没收到触摸）" : events.toString();
            touchLog.setText(s);
        }
    }

}
