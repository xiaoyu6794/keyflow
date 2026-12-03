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
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 诊断页：服务状态、按键码、注入结果，以及触摸测试区。 */
public class DiagActivity extends Activity {
    private TextView status;
    private TextView log;
    private TextView touchLog;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final StringBuilder events = new StringBuilder();
    private Pad pad;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            h.postDelayed(this, 700);
        }
    };

    @Override protected void onCreate(Bundle b) {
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
        root.setBackgroundColor(Ui.BG);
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
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 150));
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
            p.setColor(down ? 0xFF3D5AFE : 0xFFDAD6EE);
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
