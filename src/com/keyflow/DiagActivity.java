package com.keyflow;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/* loaded from: classes.dex */
public class DiagActivity extends ZoomActivity {
    private LinearLayout devBox;
    private TextView log;
    private TextView mouseState;
    private Pad pad;
    private TextView status;
    private TextView touchLog;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final StringBuilder events = new StringBuilder();
    private final LinkedHashMap<Integer, TextView> keyViews = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, TextView> padViews = new LinkedHashMap<>();
    private final HashSet<Integer> lit = new HashSet<>();
    private int ticks = 0;
    private final Runnable tick = new Runnable() { // from class: com.keyflow.DiagActivity.1
        @Override // java.lang.Runnable
        public void run() {
            DiagActivity.this.paintKeys();
            DiagActivity.access$108(DiagActivity.this);
            if (DiagActivity.this.ticks % 5 == 0) {
                DiagActivity.this.update();
            }
            if (DiagActivity.this.ticks % 20 == 0) {
                DiagActivity.this.fillDevices();
            }
            DiagActivity.this.h.postDelayed(this, 120L);
        }
    };

    static /* synthetic */ int access$108(DiagActivity diagActivity) {
        int i = diagActivity.ticks;
        diagActivity.ticks = i + 1;
        return i;
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        setContentView(build());
    }

    @Override // com.keyflow.ZoomActivity, android.app.Activity
    protected void onResume() {
        super.onResume();
        this.h.post(this.tick);
    }

    @Override // android.app.Activity
    protected void onPause() {
        super.onPause();
        this.h.removeCallbacks(this.tick);
    }

    private View build() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.bg(this));
        col.setFitsSystemWindows(true);
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 14.0f), Ui.dp(this, 8.0f));
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.DiagActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                DiagActivity.this.finish();
            }
        });
        row.addView(ico);
        row.addView(Ui.text(this, "诊断", 20.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = Ui.text(this, "复制日志", 12.0f, Ui.ACCENT, true);
        text.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), 0, Ui.dp(this, 8.0f));
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.DiagActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ((ClipboardManager) DiagActivity.this.getSystemService("clipboard")).setPrimaryClip(ClipData.newPlainText("keyflow-log", Diag.dump()));
                Notif.toast(DiagActivity.this, "日志已复制");
            }
        });
        row.addView(text);
        col.addView(row);
        ScrollView scroll = Ui.scroll(this);
        LinearLayout col2 = Ui.col(this);
        int sidePad = Ui.sidePad(this);
        col2.setPadding(sidePad, 0, sidePad, Ui.dp(this, 24.0f));
        scroll.addView(col2, new FrameLayout.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        col2.addView(Ui.section(this, "键盘"));
        col2.addView(keyboardCard());
        col2.addView(Ui.section(this, "手柄"));
        col2.addView(gamepadCard());
        col2.addView(Ui.section(this, "鼠标"));
        LinearLayout card = Ui.card(this);
        this.mouseState = Ui.text(this, "读取中…", 11.5f, Ui.INK, false);
        this.mouseState.setTypeface(Typeface.MONOSPACE);
        this.mouseState.setLineSpacing(Ui.dp(this, 4.0f), 1.0f);
        card.addView(this.mouseState);
        TextView text2 = Ui.text(this, "移动数据来自「接管鼠标」；鼠标键（左右中侧键）要在接管状态下按才会记到这里。没接管的鼠标由游戏自己处理。", 9.5f, Ui.FAINT, false);
        text2.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text2.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        card.addView(text2);
        col2.addView(card);
        col2.addView(Ui.section(this, "外设"));
        LinearLayout card2 = Ui.card(this);
        this.devBox = Ui.col(this);
        card2.addView(this.devBox);
        col2.addView(card2);
        col2.addView(Ui.section(this, "状态"));
        LinearLayout card3 = Ui.card(this);
        this.status = Ui.text(this, "读取中…", 11.5f, Ui.INK, false);
        this.status.setTypeface(Typeface.MONOSPACE);
        this.status.setLineSpacing(Ui.dp(this, 4.0f), 1.0f);
        card3.addView(this.status);
        col2.addView(card3);
        col2.addView(Ui.section(this, "触摸测试"));
        LinearLayout card4 = Ui.card(this);
        TextView text3 = Ui.text(this, "下面这块区域会记录收到的触摸事件。点按钮模拟一次注入，看是不是 DOWN → 保持 → UP。", 10.5f, Ui.FAINT, false);
        text3.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        card4.addView(text3);
        this.pad = new Pad(this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 130.0f));
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        card4.addView(this.pad, layoutParams);
        LinearLayout row2 = Ui.row(this);
        TextView button = Ui.button(this, "注入一次点击", false, 44);
        TextView button2 = Ui.button(this, "按住 1.2 秒", true, 44);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 44.0f), 1.0f);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, Ui.dp(this, 44.0f), 1.0f);
        layoutParams3.leftMargin = Ui.dp(this, 8.0f);
        row2.addView(button, layoutParams2);
        row2.addView(button2, layoutParams3);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.topMargin = Ui.dp(this, 10.0f);
        card4.addView(row2, layoutParams4);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.DiagActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                DiagActivity.this.inject(false);
            }
        });
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.DiagActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                DiagActivity.this.inject(true);
            }
        });
        col2.addView(card4);
        col2.addView(Ui.section(this, "触摸事件"));
        LinearLayout card5 = Ui.card(this);
        this.touchLog = Ui.text(this, "（还没收到触摸）", 10.0f, -11909280, false);
        this.touchLog.setTypeface(Typeface.MONOSPACE);
        this.touchLog.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        card5.addView(this.touchLog);
        col2.addView(card5);
        col2.addView(Ui.section(this, "日志"));
        LinearLayout card6 = Ui.card(this);
        this.log = Ui.text(this, "…", 9.5f, -11909280, false);
        this.log.setTypeface(Typeface.MONOSPACE);
        this.log.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        card6.addView(this.log);
        col2.addView(card6);
        return col;
    }

    private LinearLayout keyboardCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f));
        addRow(card, new int[]{8, 9, 10, 11, 12, 13, 14, 15, 16, 7}, new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"}, this.keyViews);
        addLetters(card, "QWERTYUIOP");
        addLetters(card, "ASDFGHJKL");
        addLetters(card, "ZXCVBNM");
        addRow(card, new int[]{61, 59, 62, 66, 111, 113, 57}, new String[]{"Tab", "Shift", "空格", "回车", "Esc", "Ctrl", "Alt"}, this.keyViews);
        addRow(card, new int[]{19, 20, 21, 22}, new String[]{"↑", "↓", "←", "→"}, this.keyViews);
        TextView text = Ui.text(this, "按下键盘上的键，对应的方块会变深蓝；松开会恢复。", 9.5f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        card.addView(text);
        return card;
    }

    private LinearLayout gamepadCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f));
        addRow(card, new int[]{96, 97, 99, 100, 102, 103, 104, 105}, new String[]{"A", "B", "X", "Y", "L1", "R1", "L2", "R2"}, this.padViews);
        addRow(card, new int[]{106, 107, 108, 109}, new String[]{"L3", "R3", "Start", "Select"}, this.padViews);
        TextView text = Ui.text(this, "蓝牙手柄的按键也会被拦截；这里能看到它到底有没有把按下/抬起传上来。", 9.5f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        card.addView(text);
        return card;
    }

    private void addLetters(LinearLayout linearLayout, String str) {
        int length = str.length();
        int[] iArr = new int[length];
        String[] strArr = new String[length];
        for (int i = 0; i < length; i++) {
            char charAt = str.charAt(i);
            iArr[i] = (charAt - 'A') + 29;
            strArr[i] = String.valueOf(charAt);
        }
        addRow(linearLayout, iArr, strArr, this.keyViews);
    }

    private void addRow(LinearLayout linearLayout, int[] iArr, String[] strArr, LinkedHashMap<Integer, TextView> linkedHashMap) {
        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 4.0f);
        row.setLayoutParams(layoutParams);
        for (int i = 0; i < iArr.length; i++) {
            TextView text = Ui.text(this, strArr[i], 9.5f, Ui.SUB, true);
            text.setGravity(17);
            text.setSingleLine(true);
            text.setBackground(Ui.round(-790022, 7.0f, this, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 30.0f), 1.0f);
            layoutParams2.rightMargin = Ui.dp(this, 3.0f);
            row.addView(text, layoutParams2);
            linkedHashMap.put(Integer.valueOf(iArr[i]), text);
        }
        linearLayout.addView(row);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void paintKeys() {
        MapService mapService = MapService.I;
        HashSet<Integer> hashSet = new HashSet<>();
        if (mapService != null) {
            try {
                List<Integer> pressedKeys = mapService.pressedKeys();
                if (pressedKeys != null) {
                    hashSet.addAll(pressedKeys);
                }
            } catch (Throwable th) {
            }
        }
        if (!hashSet.equals(this.lit) || this.keyViews.isEmpty()) {
            this.lit.clear();
            this.lit.addAll(hashSet);
            paint(this.keyViews, hashSet);
            paint(this.padViews, hashSet);
        }
    }

    private void paint(LinkedHashMap<Integer, TextView> linkedHashMap, HashSet<Integer> hashSet) {
        for (Integer num : linkedHashMap.keySet()) {
            TextView textView = linkedHashMap.get(num);
            if (textView != null) {
                boolean contains = hashSet.contains(num);
                textView.setTextColor(contains ? -1 : Ui.SUB);
                textView.setBackground(Ui.round(contains ? -12619808 : -790022, 7.0f, this, 0, 0.0f));
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fillDevices() {
        int i;
        if (this.devBox == null) {
            return;
        }
        this.devBox.removeAllViews();
        try {
            InputManager inputManager = (InputManager) getSystemService("input");
            if (inputManager == null) {
                i = 0;
            } else {
                i = 0;
                for (int i2 : inputManager.getInputDeviceIds()) {
                    InputDevice inputDevice = inputManager.getInputDevice(i2);
                    if (inputDevice != null && !inputDevice.isVirtual()) {
                        int sources = inputDevice.getSources();
                        String str = "手柄";
                        if ((sources & 1025) != 1025 && (sources & 16777232) != 16777232) {
                            if ((sources & 8194) == 8194) {
                                str = "鼠标";
                            } else if ((sources & 1048584) == 1048584) {
                                str = "触控板";
                            } else {
                                str = (sources & 257) == 257 ? "键盘" : null;
                            }
                        }
                        if (str != null) {
                            i++;
                            LinearLayout row = Ui.row(this);
                            row.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
                            row.addView(Ui.pill(this, str, -12619808, -1380865));
                            TextView text = Ui.text(this, "  " + inputDevice.getName(), 11.5f, Ui.INK, false);
                            text.setSingleLine(true);
                            row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
                            row.addView(Ui.text(this, "#" + i2, 10.0f, Ui.FAINT, false));
                            this.devBox.addView(row);
                        }
                    }
                }
            }
            if (i == 0) {
                this.devBox.addView(Ui.text(this, "没有识别到外接键盘 / 鼠标 / 手柄（手机自带触摸屏不算）。", 10.5f, Ui.FAINT, false));
            }
        } catch (Throwable th) {
            this.devBox.addView(Ui.text(this, "读取外设失败：" + th, 10.5f, Ui.AMBER, false));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void inject(boolean z) {
        MapService mapService = MapService.I;
        if (mapService == null) {
            Notif.toast(this, "无障碍服务未开启");
            return;
        }
        int[] iArr = new int[2];
        this.pad.getLocationOnScreen(iArr);
        int width = iArr[0] + (this.pad.getWidth() / 2);
        int height = iArr[1] + (this.pad.getHeight() / 2);
        if (!z) {
            mapService.testTap(width, height);
        } else {
            mapService.testHold(width, height, 1200);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void update() {
        MapService mapService = MapService.I;
        StringBuilder sb = new StringBuilder();
        sb.append("无障碍    ").append(mapService == null ? "未连接" : "已连接").append('\n');
        sb.append("悬浮球    ").append(OverlayService.I == null ? "未开启" : "运行中").append('\n');
        sb.append("注入后端  ").append(MapService.backendName()).append('\n');
        sb.append("前台      ").append(mapService == null ? "—" : MapService.fgStatic()).append('\n');
        sb.append("最近按键  ").append(Diag.lastKey).append('\n');
        sb.append("按住手指  ").append(mapService == null ? "—" : mapService.chain()).append('\n');
        sb.append("注入次数  ").append(Diag.taps).append(" 点击 / 失败 ").append(Diag.fails).append('\n');
        sb.append("最近注入  ").append(Diag.lastInject).append('\n');
        if (this.status != null) {
            this.status.setText(sb.toString());
        }
        if (this.log != null) {
            String dump = Diag.dump();
            if (dump.length() > 2600) {
                dump = dump.substring(0, 2600) + "…";
            }
            this.log.setText(dump);
        }
        if (this.touchLog != null) {
            this.touchLog.setText(this.events.length() == 0 ? "（还没收到触摸）" : this.events.toString());
        }
        if (this.mouseState != null) {
            StringBuilder sb2 = new StringBuilder();
            sb2.append("接管      ").append(OverlayService.mouseCapturedNow() ? "已接管" : "未接管（悬浮面板 → 接管鼠标）").append('\n');
            String str = OverlayService.mouseLastAt != 0 ? ((SystemClock.uptimeMillis() - OverlayService.mouseLastAt) / 1000) + " 秒前" : "—";
            sb2.append("移动      ").append(OverlayService.mouseEventCount).append(" 次 · 最近 dx ").append(Math.round(OverlayService.mouseLastDx)).append(" dy ").append(Math.round(OverlayService.mouseLastDy)).append('\n');
            sb2.append("最后移动  ").append(str).append('\n');
            int i = MapService.lastMouseCode;
            sb2.append("鼠标键    ").append(i == 0 ? "还没按过" : Keys.name(i)).append(" · 共 ").append(MapService.mousePressCount).append(" 次").append('\n');
            sb2.append("左键      ").append(MapService.mouseLeftDown ? "按着" : "松开");
            this.mouseState.setText(sb2.toString());
        }
    }

    private void recordTouch(MotionEvent motionEvent) {
        String str;
        switch (motionEvent.getActionMasked()) {
            case 0:
                str = "DOWN";
                break;
            case 1:
                str = "UP";
                break;
            case 2:
                str = "MOVE";
                break;
            case 3:
                str = "CANCEL";
                break;
            case 4:
            default:
                str = "?" + motionEvent.getActionMasked();
                break;
            case 5:
                str = "PTR_DOWN";
                break;
            case Ico.CLOSE /* 6 */:
                str = "PTR_UP";
                break;
        }
        this.events.insert(0, str + "  p=" + motionEvent.getPointerCount() + "  " + ((int) motionEvent.getX()) + "," + ((int) motionEvent.getY()) + "\n");
        if (this.events.length() > 900) {
            this.events.setLength(900);
        }
    }

    class Pad extends View {
        private boolean down;
        private final Paint p;

        Pad(Context context) {
            super(context);
            this.p = new Paint(1);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(this.down ? -1775105 : -723974);
            canvas.drawRoundRect(0.0f, 0.0f, width, height, Ui.dp(getContext(), 18.0f), Ui.dp(getContext(), 18.0f), this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(Ui.dp(getContext(), 1.2f));
            this.p.setColor(-2303760);
            canvas.drawRoundRect(0.0f, 0.0f, width, height, Ui.dp(getContext(), 18.0f), Ui.dp(getContext(), 18.0f), this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(this.down ? Ui.ACCENT : -2435346);
            float f = width / 2.0f;
            float f2 = height / 2.0f;
            canvas.drawCircle(f, f2, Math.min(width, height) * 0.18f, this.p);
            this.p.setColor(this.down ? -1 : -7698776);
            this.p.setTextSize(Ui.dp(getContext(), 11.0f));
            this.p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(this.down ? "按住中" : "触摸测试区", f, f2 + (Math.min(width, height) * 0.34f), this.p);
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            this.down = motionEvent.getActionMasked() == 0 || motionEvent.getActionMasked() == 2 || motionEvent.getActionMasked() == 5;
            DiagActivity.this.onTouchEventLog(motionEvent);
            invalidate();
            return true;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void onTouchEventLog(MotionEvent motionEvent) {
        recordTouch(motionEvent);
        if (this.touchLog != null) {
            this.touchLog.setText(this.events.length() == 0 ? "（还没收到触摸）" : this.events.toString());
        }
    }
}
