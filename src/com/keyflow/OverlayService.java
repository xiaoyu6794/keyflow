package com.keyflow;

import android.app.AlertDialog;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 悬浮球 + 游戏内定位准星 + 键位点。 */
public class OverlayService extends Service {
    public static volatile OverlayService I;

    public static final String ACTION_START = "com.keyflow.OVERLAY_START";
    public static final String ACTION_STOP = "com.keyflow.OVERLAY_STOP";
    public static final String ACTION_POSITION = "com.keyflow.OVERLAY_POSITION";
    public static final String ACTION_REFRESH = "com.keyflow.OVERLAY_REFRESH";
    private static final String ACTION_RESTART = "com.keyflow.OVERLAY_RESTART";
    private static final int NOTIF_ID = 71;

    private WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private MarkerLayer markerLayer;
    private final List<View> joysticks = new ArrayList<>();
    private JoystickView activeJoy;

    private View bubble;
    private WindowManager.LayoutParams bubbleLp;
    private View panel;
    private WindowManager.LayoutParams panelLp;
    // 一级悬浮面板的最终几何：所有二级页面（宏、键位编辑…）照抄这一份，等于原地进二级页
    private int pgX = -1, pgY = -1, pgW = 0, pgH = 0;
    private View cross;
    private WindowManager.LayoutParams crossLp;
    private CrossView crossView;
    private View rangeRoot;
    private WindowManager.LayoutParams rangeLp;
    private RangeView rangeView;
    private View capture;
    private WindowManager.LayoutParams capLp;
    private View sheet;
    private WindowManager.LayoutParams sheetLp;
    private FrameLayout batchRoot;
    private BatchEditView batchView;
    private WindowManager.LayoutParams batchLp;
    private FrameLayout batchBarHost;
    private TextView batchCoord;
    private String batchFg;
    private String batchLayout;
    private MapService.KeyCapture remapCapture;
    private String newKeyLayout;
    private View wheelEdit;
    private WindowManager.LayoutParams wheelEditLp;
    private View keyEdit;
    private WindowManager.LayoutParams keyEditLp;
    private View macroRoot;
    private WindowManager.LayoutParams macroLp;
    private String macroPkg = "";
    private int macroEditId = 0;
    private final List<Macros.Step> recSteps = new ArrayList<>();
    private volatile long recStartAt = 0;
    private volatile long recLastEnd = 0;
    private View recBar;
    private WindowManager.LayoutParams recBarLp;
    private TextView recTimeText, recCountText, recDoneBtn;
    private long recPendingDown = 0;
    private int recPendingStep = -1;
    private int recPendingCode = -1;
    /** 同时按住的多个键：code → 待补时长的步序号（多指同时按才不错配） */
    private final java.util.HashMap<Integer, Integer> recPending = new java.util.HashMap<>();
    private final java.util.HashMap<Integer, Long> recPendingAt = new java.util.HashMap<>();
    // 录制走「事件入队 + 独立线程消费」：输入回调里只打时间戳入队，绝不在这里建步 / 读配置 / 刷 UI
    private static final class RecEvent {
        MapItem it;
        long t;
        boolean down;
        boolean swipe;
        int code, dir;
        int x, y, sx, sy;
    }
    // 无界队列（永不因满而丢）；offer 的返回值仍然检查并计数，方便分诊时自证
    private final java.util.concurrent.LinkedBlockingQueue<RecEvent> recQ =
            new java.util.concurrent.LinkedBlockingQueue<>();
    private final java.util.ArrayList<RecEvent> recBuf = new java.util.ArrayList<>();
    private volatile boolean recStop;
    private Thread recThread;
    private final Object recLock = new Object();
    private long recUiPostAt = 0;
    private int recEnq = 0, recTaken = 0;
    private int recOfferFail = 0, recExCount = 0, recDefDur = 0, recDropped = 0;
    private int recOffX = 0, recOffY = 0;
    private final Runnable recUiRefresh = new Runnable() {
        @Override public void run() { refreshRecBar(); }
    };
    private volatile String recLastKeyName = "";
    private String recPkg = "";
    private int recEditId = 0;
    private Runnable recTick;
    private MapService.KeyCapture wheelCapture;
    /** 录制时的真实注入：注入那一刻先把录制层让开，游戏才收得到。 */
    private View sizePreview;
    private WindowManager.LayoutParams sizePreviewLp;

    private interface BatchEditListener {
        void onSelect(int index);
        void onMove();
    }

    private int pendingId = -1;
    /** 连续配置：定位保存后自动再弹一次录制面板。 */
    private boolean captureLoop = false;
    private long lastMarkerAt = 0;
    private int sw, sh;

    /** 悬浮球闲置后自动变淡（时长 / 透明度在「闲置变淡」页里调），摸一下立刻恢复。 */
    private boolean bubbleDimmed = false;
    private final Runnable bubbleIdle = new Runnable() {
        @Override public void run() {
            if (bubble == null || !Cfg.idleDimOn(OverlayService.this)) return;
            // 面板 / 定位 / 抓键 / 多键录制打开时先别变淡，等它们收起来再说
            if (panel != null || cross != null || rangeRoot != null || capture != null
                    || sheet != null || multi != null || batchRoot != null) {
                h.postDelayed(this, idleMs());
                return;
            }
            bubbleDimmed = true;
            bubble.animate().cancel();
            bubble.animate().alpha(Cfg.idleDimAlpha(OverlayService.this) / 100f)
                    .setDuration(260).start();
        }
    };

    private long idleMs() { return Cfg.idleDimSec(this) * 1000L; }

    /** 设置页改完闲置参数后调用：让正在运行的悬浮球立刻按新参数重新计时。 */
    public static void reloadIdleDim() {
        OverlayService s = I;
        if (s != null) s.wakeBubble();
    }

    public static void start(Context c) {
        Intent i = new Intent(c, OverlayService.class).setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    public static void stop(Context c) {
        Cfg.setBool(c, "overlay_on", false);
        c.stopService(new Intent(c, OverlayService.class));
    }

    public static void refresh(Context c) {
        Intent i = new Intent(c, OverlayService.class).setAction(ACTION_REFRESH);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {}
    }

    public static void position(Context c, int id, long delayMs) {
        position(c, id, delayMs, 0);
    }

    /** mode：0 普通；1 拖动起点；2 拖动终点。 */
    public static void position(Context c, int id, long delayMs, int mode) {
        Intent i = new Intent(c, OverlayService.class)
                .setAction(ACTION_POSITION)
                .putExtra("id", id)
                .putExtra("delay", delayMs)
                .putExtra("mode", mode);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {}
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Ui.applyTheme(this);
        I = this;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        size();
        Cfg.setBool(this, "overlay_on", true);
        startForegroundCompat();
        if (!Settings.canDrawOverlays(this)) {
            Notif.toast(this, "没有悬浮窗权限");
            Cfg.setBool(this, "overlay_on", false);
            stopSelf();
            return;
        }
        addBubble();
        refreshMarkers();
        refreshJoysticks();
        MapService.refreshForeground("overlay-on");
        Diag.add("悬浮球已创建 " + sw + "x" + sh);
    }

    private void startForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, notif());
            }
        } catch (Throwable t) {
            Diag.add("前台通知失败 " + t);
            try { startForeground(NOTIF_ID, notif()); } catch (Throwable t2) {}
        }
    }

    /** 任务被划掉时不要停服务；重新贴一次前台通知，并留一个低频拉起兜底。 */
    @Override public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        Diag.add("最近任务被划掉，悬浮窗继续运行");
        if (Cfg.overlayOn(this)) {
            startForegroundCompat();
            scheduleRestart(2500L);
        }
    }

    private void scheduleRestart(long delayMs) {
        if (!Cfg.overlayOn(this)) return;
        try {
            long now = System.currentTimeMillis();
            long last = Cfg.sp(this).getLong("overlay_restart_at", 0L);
            if (now - last < 15000L) return;
            Cfg.sp(this).edit().putLong("overlay_restart_at", now).apply();
            Intent i = new Intent(this, OverlayService.class).setAction(ACTION_RESTART);
            PendingIntent pi = PendingIntent.getService(this, 9001, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.set(AlarmManager.RTC_WAKEUP, now + Math.max(0L, delayMs), pi);
        } catch (Throwable t) {
            Diag.add("悬浮窗重启调度失败 " + t);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            Cfg.setBool(this, "overlay_on", false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_RESTART.equals(a)) {
            Cfg.setBool(this, "overlay_on", true);
            startForegroundCompat();
            refreshAll();
            return START_STICKY;
        }
        if (ACTION_REFRESH.equals(a)) {
            refreshAll();
            return START_STICKY;
        }
        if (ACTION_POSITION.equals(a) && intent != null) {
            final int id = intent.getIntExtra("id", -1);
            final int pMode = intent.getIntExtra("mode", 0);
            long delay = intent.getLongExtra("delay", 0);
            h.postDelayed(new Runnable() {
                @Override public void run() { startPositioning(id, pMode); }
            }, Math.max(0, delay));
            return START_STICKY;
        }
        Cfg.setBool(this, "overlay_on", true);
        return START_STICKY;
    }

    @Override public void onDestroy() {
        Diag.add("悬浮球关闭");
        boolean keepAlive = Cfg.overlayOn(this);
        if (mousePad != null) {
            try { mousePad.releasePointerCapture(); } catch (Throwable ignored) {}
            remove(mousePad);
            mousePad = null;
        }
        mouseCaptured = false;
        if (!keepAlive) Cfg.setBool(this, "overlay_on", false);
        if (MapService.capture != null) MapService.capture = null;
        MapService.liveCapture = null;
        MapService.macroHook = null;   // 录制钩子必须解绑，否则按键会被幽灵录制吃掉
        closeRecorder();
        remove(multi); multi = null;
        multiCanvas = null;
        chips.clear();
        h.removeCallbacks(bubbleIdle);
        remove(bubble); bubble = null;
        remove(panel); panel = null;
        remove(cross); cross = null;
        closeWheelEdit();
        closeBatchEdit();
        closeSlideBox();
        remove(rangeRoot); rangeRoot = null; rangeView = null;
        remove(capture); capture = null;
        remove(sheet); sheet = null;
        clearJoysticks();
        clearMarkers();
        try { stopForeground(true); } catch (Throwable ignored) {}
        if (keepAlive) scheduleRestart(1500L);
        I = null;
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        size();
        if (bubble != null && bubbleLp != null) {
            bubbleLp.x = Cfg.clamp(bubbleLp.x, 0, Math.max(0, sw - bubbleLp.width));
            bubbleLp.y = Cfg.clamp(bubbleLp.y, 0, Math.max(0, sh - bubbleLp.height));
            safeUpdate(bubble, bubbleLp);
            saveBubblePos();
        }
        refreshAll();
        if (crossView != null) crossView.clampIn();
        if (rangeView != null) rangeView.clampIn();
    }

    // ---------- 基础 ----------

    private void size() {
        try {
            Point p = new Point();
            wm.getDefaultDisplay().getRealSize(p);
            sw = p.x; sh = p.y;
        } catch (Throwable t) {
            sw = getResources().getDisplayMetrics().widthPixels;
            sh = getResources().getDisplayMetrics().heightPixels;
        }
        if (sw <= 0) sw = getResources().getDisplayMetrics().widthPixels;
        if (sh <= 0) sh = getResources().getDisplayMetrics().heightPixels;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private int type() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private WindowManager.LayoutParams lp(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, type(), flags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        // 横屏时刘海/挖孔会把窗口整体挤开，键位点就会偏；允许画进挖孔区
        if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return p;
    }

    private void remove(View v) {
        if (v == null) return;
        try { wm.removeView(v); } catch (Throwable ignored) {}
    }

    private void safeUpdate(View v, WindowManager.LayoutParams p) {
        try { wm.updateViewLayout(v, p); } catch (Throwable ignored) {}
    }

    private GradientDrawable round(int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return g;
    }

    private TextView label(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private Notification notif() {
        Notif.ensureChannels(this);
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 11, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = Notif.build(this, Notif.RUN_CHANNEL, "键流 · 悬浮窗运行中",
                "在游戏里点悬浮球定位键位", pi);
        Intent stop = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent sp = PendingIntent.getService(this, 12, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, Notif.RUN_CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("键流 · 悬浮窗运行中")
                .setContentText("在游戏里点悬浮球定位键位")
                .setContentIntent(pi)
                .setOngoing(true)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "关闭悬浮窗", sp).build());
        return b.build();
    }

    // ---------- 悬浮球 ----------

    private void addBubble() {
        final Bubble v = new Bubble(this);
        bubble = v;
        bubbleDimmed = false;
        v.setAlpha(1f);
        bubbleLp = lp(dp(44), dp(44), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        int x = Cfg.bubbleX(this);
        int y = Cfg.bubbleY(this);
        if (x < 0) x = sw - dp(72);
        if (y < 0) y = (int) (sh * 0.36f);
        bubbleLp.x = Cfg.clamp(x, 0, Math.max(0, sw - dp(58)));
        bubbleLp.y = Cfg.clamp(y, 0, Math.max(0, sh - dp(58)));
        v.setOnTouchListener(new View.OnTouchListener() {
            float ox, oy;
            int sx, sy;
            boolean moved;
            @Override public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        ox = e.getRawX(); oy = e.getRawY();
                        sx = bubbleLp.x; sy = bubbleLp.y;
                        moved = false;
                        wakeBubble();
                        v.setPressed(true);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) (e.getRawX() - ox);
                        int dy = (int) (e.getRawY() - oy);
                        if (!moved && (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4))) {
                            moved = true;
                            closePanel();
                        }
                        if (moved) {
                            bubbleLp.x = Cfg.clamp(sx + dx, 0, Math.max(0, sw - bubbleLp.width));
                            bubbleLp.y = Cfg.clamp(sy + dy, 0, Math.max(0, sh - bubbleLp.height));
                            safeUpdate(bubble, bubbleLp);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        if (!moved) togglePanel();
                        else saveBubblePos();
                        wakeBubble();
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            wm.addView(bubble, bubbleLp);
            wakeBubble();
        } catch (Throwable t) {
            Diag.add("悬浮球添加失败 " + t);
            Notif.toast(this, "悬浮窗添加失败，请检查权限");
            Cfg.setBool(this, "overlay_on", false);
            stopSelf();
        }
    }

    /** 触摸 / 新建时：恢复不透明，并按当前设置重新开始闲置计时。 */
    private void wakeBubble() {
        h.removeCallbacks(bubbleIdle);
        if (bubble != null && bubbleDimmed) {
            bubbleDimmed = false;
            bubble.animate().cancel();
            bubble.animate().alpha(1f).setDuration(140).start();
        }
        if (Cfg.idleDimOn(this)) h.postDelayed(bubbleIdle, idleMs());
    }

    private void saveBubblePos() {
        if (bubbleLp == null) return;
        Cfg.setInt(this, "bubble_x", bubbleLp.x);
        Cfg.setInt(this, "bubble_y", bubbleLp.y);
    }

    private void togglePanel() {
        // 二级页面 / 三级页面开着时，点球就是关掉，不再往上叠一层
        if (sheet != null) {
            closeSheet();
            panelLayout = null;
            panelSelect = false;
            panelSel.clear();
            closePanel();
            return;
        }
        if (panel != null) {
            panelLayout = null;
            panelSelect = false;
            panelSel.clear();
            closePanel();
            return;
        }
        openPanel();
    }

    private void openPanel() {
        Ui.applyTheme(this);   // 改了按键颜色，面板跟着换
        MapService.refreshForeground("panel");
        closePanel();
        final int width = Math.min(dp(268), sw - dp(24));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(10));

        String fg = MapService.fgStatic();
        String app = appName(fg);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView dot = label("●", 12, 0xFF1DB954, false);
        TextView t1 = label("键流", 14, 0xFF17171C, true);
        TextView t2 = label("  " + (app == null ? "当前应用" : app), 11, 0xFF6E6E7A, false);
        t2.setSingleLine(true);
        head.addView(dot);
        head.addView(t1);
        head.addView(t2, new LinearLayout.LayoutParams(0, -2, 1));
        if (panelLayout != null) {
            View trash = new TrashView(this);
            trash.setPadding(dp(6), dp(2), dp(2), dp(2));
            trash.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    panelSelect = !panelSelect;
                    if (!panelSelect) panelSel.clear();
                    openPanel();
                }
            });
            head.addView(trash, new LinearLayout.LayoutParams(dp(34), dp(34)));
        }
        card.addView(head);

        TextView sub = label("只显示当前应用的键位；点一个定位；长按换模式或删除摇杆", 10.5f, 0xFF8A8A98, false);
        sub.setPadding(0, dp(4), 0, dp(8));
        card.addView(sub);

        final String fgNow = MapService.fgStatic();
        final boolean scoped = fgNow != null && fgNow.length() > 0 && !fgNow.equals(getPackageName());
        final List<String> layers = scoped ? Cfg.layouts(this, fgNow) : null;
        final String actLayer = scoped ? Cfg.activeLayout(this, fgNow) : "";
        sub.setText(scoped ? "点一个键位定位；长按换模式 / 删除"
                : "已配置的应用，点一行直接跳过去");
        if (!scoped) {
            card.addView(appListRows());
        } else if (panelLayout == null) {
            // 方案改成自动换行胶囊，和键位页一致；不再把方案裁成半截
            WrapRow chips = new WrapRow(this);
            chips.setPadding(0, 0, 0, dp(2));
            for (final String ly : layers) {
                boolean on = ly.equals(actLayer);
                TextView chip = Ui.pill(this, ly, on ? 0xFFFFFFFF : 0xFF4B4B5A,
                        on ? Ui.ACCENT : 0xFFF1EFF9);
                if (on) chip.setBackground(Ui.accentGrad(this, 9));
                chip.setTextSize(12);
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                clp.rightMargin = dp(6);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        panelLayout = ly;
                        panelSelect = false;
                        panelSel.clear();
                        openPanel();
                    }
                });
                chip.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) {
                        showLayoutMenu(fgNow, ly);
                        return true;
                    }
                });
                chips.addView(chip, clp);
            }
            TextView addLy = Ui.pill(this, "＋ 新方案", 0xFF3F6FE0, 0xFFEAEDFF);
            addLy.setTextSize(12);
            addLy.setPadding(dp(12), dp(6), dp(12), dp(6));
            addLy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { newLayoutPanel(fgNow); }
            });
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-2, -2);
            addLp.leftMargin = dp(6);
            chips.addView(addLy, addLp);
            card.addView(chips);
            TextView tip = label("点一套方案进去看键位；长按可复制 / 重命名 / 删除", 10, 0xFF8A8A98, false);
            tip.setPadding(dp(4), dp(6), 0, 0);
            card.addView(tip);
        } else {
            TextView back = label("‹ 方案列表", 12, Ui.ACCENT, true);
            back.setPadding(dp(4), dp(4), 0, dp(8));
            back.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    panelLayout = null;
                    panelSelect = false;
                    panelSel.clear();
                    openPanel();
                }
            });
            card.addView(back);
            List<MapItem> wheels = new ArrayList<>();
            List<MapItem> items = new ArrayList<>();
            for (MapItem m : Cfg.items(this)) {
                if (m.kind == MapItem.KIND_JOY
                        || m.kind == MapItem.KIND_VIEW || !m.enabled) continue;
                if (m.kind == MapItem.KIND_KEY && m.dir > 0) continue;
                if (!m.matches(fgNow)) continue;
                if (!panelLayout.equals(m.layout)) continue;
                if (m.kind == MapItem.KIND_WHEEL) {
                    if (wheels.isEmpty()) wheels.add(m);
                    else if (!wheels.get(0).positioned() && m.positioned()) wheels.set(0, m);
                }
                else items.add(m);
            }
            if (wheels.isEmpty() && items.isEmpty()) {
                TextView empty = label("这套方案还没有键位", 12, 0xFF8A8A98, false);
                empty.setPadding(dp(4), dp(8), 0, dp(8));
                card.addView(empty);
            } else {
                for (final MapItem m : wheels) card.addView(keyRow(m));
                for (final MapItem m : items) card.addView(keyRow(m));
            }
        }

        View div = new View(this);
        div.setBackgroundColor(0xFFEDEBF6);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(1));
        dlp.topMargin = dp(6); dlp.bottomMargin = dp(4);
        card.addView(div, dlp);

        card.addView(panelSection("按键"));
        if (scoped) {
            card.addView(actionRow("＋", "新增键位", "普通按键 / 摇杆 / 视野滑动", new View.OnClickListener() {
                @Override public void onClick(View v) { showAddChoiceSheet(); }
            }));
            card.addView(actionRow("▷", "宏", "录一串点按，按一下整串回放", new View.OnClickListener() {
                @Override public void onClick(View v) { openMacroPanel(fgNow); }
            }));
            if (panelLayout == null) {
                card.addView(actionRow("▦", "批量修改键位", "拖动屏幕上的键位调整位置", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startBatchEdit(fgNow, panelLayout != null ? panelLayout : actLayer);
                    }
                }));
            }
            if (panelLayout != null) {
                final String codeLay = panelLayout;
                card.addView(actionRow("↗", "生成键位码", "备份 / 迁移「" + codeLay + "」里的键位",
                        new View.OnClickListener() {
                    @Override public void onClick(View v) { exportLayoutCode(fgNow, codeLay); }
                }));
                card.addView(actionRow("↘", "导入键位码", "粘贴 KF1- 开头的码，写进「" + codeLay + "」",
                        new View.OnClickListener() {
                    @Override public void onClick(View v) { importLayoutCode(fgNow, codeLay); }
                }));
                card.addView(actionRow("⌘", "方案热键",
                        "当前：" + Hotkeys.get(this, fgNow, codeLay).label()
                                + " · 按下就切到「" + codeLay + "」",
                        new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        // 贴着左侧面板长出来，不再屏幕居中
                        int hx = 0, hy = 0, hw = 0;
                        if (panelLp != null) {
                            hx = panelLp.x;
                            hy = Math.max(dp(8), panelLp.y);
                            hw = panelLp.width;
                        }
                        HotkeySheet.showAt(OverlayService.this, true, hx, hy, hw, fgNow, codeLay,
                                new Runnable() {
                            @Override public void run() { openPanel(); refreshAll(); }
                        });
                    }
                }));
            }
        }

        final MapItem viewItem = findViewItem();
        final boolean mouseMode = viewItem != null && viewItem.vinput == 1;

        if (panelLayout == null) {
            final Switch swView = new Switch(this);
            Ui.tintSwitch(swView);
            swView.setChecked(Cfg.showMarkers(this));
            swView.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                    Cfg.setBool(OverlayService.this, "markers", checked);
                    Cfg.setBool(OverlayService.this, "auto_hide", !checked);
                    refreshMarkers();
                    if (checked) closePanel();
                }
            });
            LinearLayout swRow = actionRow("◉", "显示键位点", "在屏幕上标出已定位的键位", null);
            swRow.addView(swView, new LinearLayout.LayoutParams(-2, -2));
            swRow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    swView.setChecked(!swView.isChecked());
                }
            });
            card.addView(swRow);
        }

        if (panelLayout == null && scoped && viewItem != null) {
            card.addView(panelSection("鼠标"));
            final boolean mouse = viewItem.vinput == 1;
            card.addView(actionRow("⇄", "滑动模式：" + (mouse ? "鼠标滑动" : "键盘滑动"),
                    "点一下切换键盘 / 鼠标", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    viewItem.vinput = viewItem.vinput == 1 ? 0 : 1;
                    Cfg.upsert(OverlayService.this, viewItem);
                    if (MapService.I != null) MapService.I.reload();
                    openPanel();
                    Notif.toast(OverlayService.this,
                            viewItem.vinput == 1 ? "当前为鼠标滑动模式" : "当前为键盘滑动模式");
                }
            }));
            if (!mouse) card.addView(actionRow("◎", "键盘滑动范围",
                    "键盘滑动转视角的圆心和范围，越界会绕到圆心对面", new View.OnClickListener() {
                @Override public void onClick(View v) { startViewRangePos(); }
            }));
            if (!mouse) card.addView(actionRow("⇢", "滑动按键",
                    "在游戏里直接配方向和灵敏度，不跳出去", new View.OnClickListener() {
                @Override public void onClick(View v) { startSlideBox(); }
            }));
        }

        if (panelLayout == null && scoped && mouseMode) {
            card.addView(actionRow("▣", mouseCaptured ? "取消接管" : "接管鼠标",
                    mouseCaptured ? "鼠标正被键流接管，点一下还给系统" : "点一下，移动鼠标转视角；游戏本身认鼠标的话不用接管",
                    new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mouseCaptured) stopMouseCapture();
                    else startMouseCapture();
                }
            }));
            card.addView(actionRow("◎", "鼠标移动范围",
                    "在屏幕上圈出鼠标能活动的范围，和按键重叠会变红", new View.OnClickListener() {
                @Override public void onClick(View v) { startMouseRangePos(); }
            }));

        }

        if (panelLayout == null) card.addView(panelSection("悬浮窗"));
        if (panelLayout == null) card.addView(actionRow("▸", "打开键流", "编辑模式、时序、诊断", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(OverlayService.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                closePanel();
                Cfg.setBool(OverlayService.this, "overlay_on", false);
                stopSelf();
            }
        }));

        if (panelLayout == null) card.addView(actionRow("×", "关闭悬浮窗", "游戏里就不会再显示这个球", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setBool(OverlayService.this, "overlay_on", false);
                stopSelf();
            }
        }));

        selBar = null;
        selDel = null;
        pickBar = null;
        if (panelSelect) {
            LinearLayout sel = new LinearLayout(this);
            sel.setOrientation(LinearLayout.HORIZONTAL);
            TextView cancelSel = label("取消", 13, 0xFF6E6E7A, true);
            cancelSel.setGravity(Gravity.CENTER);
            cancelSel.setBackground(round(0xFFF0EEFA, 12, 0, 0));
            TextView del = label("删除 " + panelSel.size(), 13, 0xFFFFFFFF, true);
            del.setGravity(Gravity.CENTER);
            del.setBackground(round(0xFFE5484D, 12, 0, 0));
            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, dp(42), 1);
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, dp(42), 1);
            c2.leftMargin = dp(8);
            sel.addView(cancelSel, c1);
            sel.addView(del, c2);
            selBar = sel;
            selDel = del;
            cancelSel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    panelSelect = false;
                    panelSel.clear();
                    openPanel();
                }
            });
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int n = panelSel.size();
                    List<MapItem> all = Cfg.items(OverlayService.this);
                    for (int i = all.size() - 1; i >= 0; i--) {
                        if (panelSel.contains(all.get(i).id)) all.remove(i);
                    }
                    Cfg.saveItems(OverlayService.this, all);
                    if (MapService.I != null) MapService.I.reload();
                    panelSelect = false;
                    panelSel.clear();
                    refreshAll();
                    openPanel();
                    Notif.toast(OverlayService.this, "已删除 " + n + " 个键位");
                }
            });
        }

        if (panelLayout != null && !panelSelect && scoped) {
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            TextView cancel = label("取消", 13, 0xFF6E6E7A, true);
            cancel.setGravity(Gravity.CENTER);
            cancel.setBackground(round(0xFFF0EEFA, 12, 0, 0));
            final String ly = panelLayout;
            final boolean cur = ly.equals(actLayer);
            TextView pick = label(cur ? "当前方案" : "选择此方案", 13, 0xFFFFFFFF, true);
            pick.setGravity(Gravity.CENTER);
            pick.setBackground(cur ? round(0xFF9AA0B5, 12, 0, 0) : Ui.accentGrad(this, 12));
            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, dp(42), 1);
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, dp(42), 2);
            c2.leftMargin = dp(8);
            bar.addView(cancel, c1);
            bar.addView(pick, c2);
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    panelLayout = null;
                    openPanel();
                }
            });
            if (!cur) {
                pick.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Cfg.switchLayout(OverlayService.this, fgNow, ly);
                        Notif.toast(OverlayService.this, "已切换到「" + ly + "」");
                        openPanel();
                    }
                });
            }
            pickBar = bar;
        }

        ScrollView sv = Ui.scroll(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setScrollbarFadingEnabled(false);
        sv.setClipToPadding(false);
        sv.addView(card, new ScrollView.LayoutParams(-1, -2));
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.UNSPECIFIED);
        int maxH = Math.max(dp(200), sh - dp(24));
        int contentH = card.getMeasuredHeight();
        final LinearLayout bottom = selBar != null ? selBar : pickBar;
        int barH = bottom != null ? dp(58) : 0;
        int h = (contentH > 0 ? Math.min(contentH + barH, maxH) : maxH);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(round(0xE8FFFFFF, 22, 0x66FFFFFF, 1));
        shell.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        if (bottom != null) {
            bottom.setPadding(dp(12), dp(4), dp(12), dp(10));
            shell.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
        }
        panel = shell;
        panelLp = lp(width, h, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        int bx = bubbleLp.x, by = bubbleLp.y, bw = bubbleLp.width, bh = bubbleLp.height;
        int right = bx + bw + dp(10);
        int left = bx - width - dp(10);
        int px, py = by;
        if (right + width <= sw - dp(8)) {
            px = right;
        } else if (left >= dp(8)) {
            px = left;
        } else {
            // 两侧都放不下：放到球的下面或上面，水平对齐球心，保证不压住球
            px = bx + bw / 2 - width / 2;
            if (by + bh + dp(10) + h <= sh - dp(8)) py = by + bh + dp(10);
            else py = by - h - dp(10);
        }
        px = Cfg.clamp(px, dp(8), Math.max(dp(8), sw - width - dp(8)));
        panelLp.x = px;
        panelLp.y = Cfg.clamp(py, dp(8), Math.max(dp(8), sh - h - dp(8)));
        final int keepX = panelLp.x, keepY = panelLp.y, keepW = width, keepH = h;
        // 先把二级页记下来，后面子页一律按这份几何摆，尺寸跟一级完全一样
        pgX = keepX;
        pgY = keepY;
        pgW = keepW;
        pgH = keepH;
        try {
            wm.addView(panel, panelLp);
        } catch (Throwable t) {
            Diag.add("面板添加失败 " + t);
            panel = null;
        }
        refreshMarkers();
        refreshMousePad();
    }

    void refreshAllAndPad() {
        refreshMousePad();
    }

    private void startView() {
        String fg = MapService.fgStatic();
        MapItem v = null;
        for (MapItem m : Cfg.items(this)) {
            if (m.kind != MapItem.KIND_VIEW) continue;
            if (fg != null && fg.length() > 0 && !m.matches(fg)) continue;
            v = m;
            break;
        }
        if (v == null) {
            v = new MapItem();
            v.id = Cfg.nextId(this);
            v.kind = MapItem.KIND_VIEW;
            v.keyCode = -1;
            v.mode = MapItem.MODE_HOLD;
            if (fg != null && fg.length() > 0 && !fg.equals(getPackageName())) {
                v.pkgs = fg;
                v.layout = Cfg.activeLayout(this, fg);
            }
            Cfg.upsert(this, v);
            if (MapService.I != null) MapService.I.reload();
        }
        closePanel();
        startPositioning(v.id);
        Notif.toast(this, "把准星拖到视野中心");
    }

    private void closePanel() {
        // 一级关闭时，挂在它上面的二级页面（宏、键位编辑、轮盘、批量修改…）一起收掉，不留孤儿窗口
        closeMacroPanel();
        closeKeyEdit();
        closeWheelEdit();
        closeBatchEdit();
        closeSheet();
        KfDialog.dismissAll();
        if (panel != null) {
            remove(panel);
            panel = null;
        }
        refreshMarkers();
        refreshJoysticks();
    }

    /** 二级页照抄一级面板的几何：同 x、同 y、同宽、同高。 */
    private void pageGeometry(WindowManager.LayoutParams p, int fallbackW) {
        p.width = pgW > 0 ? pgW : fallbackW;
        p.x = pgX >= 0 ? pgX : Math.max(dp(8), sw - p.width - dp(10));
        p.y = pgY >= 0 ? pgY : Math.max(dp(10), sh / 5);
        if (pgH > 0) p.height = pgH;
    }

    /**
     * 二级页的「滑入」：窗口本身已经贴在一级面板的位置，只让页面内容在窗口内做一次
     * 从右往左的位移（视图会被窗口边界裁掉），跟应用里「设置-外观-页面动画-滑入」一个感觉，
     * 不会先露出面板外面那块游戏画面。
     */
    private void slideInPage(final View v, final WindowManager.LayoutParams p) {
        final float w = p.width > 0 ? p.width : dp(280);
        v.setTranslationX(w);
        v.animate().cancel();
        v.animate().translationX(0f).setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f))
                .start();
    }

    /** 在键流自己界面里点悬浮球：列已配置的应用，点一个就跳过去。 */
    private View appListRows() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        java.util.LinkedHashMap<String, Integer> apps = new java.util.LinkedHashMap<>();
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_JOY || m.kind == MapItem.KIND_WHEEL || m.kind == MapItem.KIND_VIEW) continue;
            String p = (m.pkgs == null || m.pkgs.trim().length() == 0) ? "" : m.pkgs.trim();
            Integer c = apps.get(p);
            apps.put(p, c == null ? 1 : c + 1);
        }
        for (String k : Cfg.knownPkgs(this)) {
            if (k.equals(getPackageName())) continue;
            if (!apps.containsKey(k)) apps.put(k, 0);
        }
        if (apps.isEmpty()) {
            TextView empty = label("还没有配置过键位", 12, 0xFF8A8A98, false);
            empty.setPadding(dp(4), dp(8), 0, dp(8));
            box.addView(empty);
            return box;
        }
        for (final String p : apps.keySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setBackground(round(0x0F518BFF, 10, 0, 0));
            TextView t = label(p.length() == 0 ? "全部应用" : appName(p), 13, 0xFF17171C, true);
            t.setSingleLine(true);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(label(apps.get(p) + " 个", 10.5f, 0xFF8A8A98, false));
            row.addView(label("  跳转 ›", 11, Ui.ACCENT, true));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { jumpApp(p); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(6);
            box.addView(row, lp);
        }
        return box;
    }

    private void jumpApp(String pkg) {
        closePanel();
        if (pkg.length() == 0) {
            Notif.toast(this, "「全部应用」不限应用，直接去游戏里用");
            return;
        }
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) {
                Notif.toast(this, "打不开这个应用");
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Notif.toast(this, "启动失败");
        }
    }

    /** 删除模式下的勾选方格：选中是红底浅红 + 红勾，未选是空心蓝边。 */
    private TextView selBox(boolean on) {
        TextView t = label("", 15, 0xFFE5484D, true);
        t.setGravity(Gravity.CENTER);
        setSelBox(t, on);
        return t;
    }

    private void setSelBox(TextView t, boolean on) {
        if (t == null) return;
        t.setText(on ? "✓" : "");
        t.setTextColor(0xFFE5484D);
        t.setBackground(on ? round(0x22E5484D, 6, 0xFFE5484D, 1)
                : round(0x00000000, 6, 0x99518BFF, 1));
    }

    /** 面板里的小分区标题：按键 / 鼠标 / 悬浮窗。 */
    private TextView panelSection(String s) {
        TextView t = label(s, 10, 0xFF9A97B0, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(4), dp(10), 0, dp(1));
        return t;
    }

    private LinearLayout actionRow(String glyph, String title, String sub, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(9), dp(6), dp(9));
        TextView g = label(glyph, 15, Ui.ACCENT, true);
        g.setGravity(Gravity.CENTER);
        LinearLayout glyphBox = new LinearLayout(this);
        glyphBox.setGravity(Gravity.CENTER);
        glyphBox.setBackground(round(0xFFF0EEFA, 10, 0, 0));
        glyphBox.addView(g, new LinearLayout.LayoutParams(dp(30), dp(30)));
        row.addView(glyphBox);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(10), 0, dp(6), 0);
        TextView tt = label(title, 13, 0xFF17171C, true);
        TextView ss = label(sub, 10.5f, 0xFF8A8A98, false);
        texts.addView(tt);
        texts.addView(ss);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        if (l != null) row.setOnClickListener(l);
        return row;
    }

    private String panelLayout = null;
    private LinearLayout pickBar;
    private boolean panelSelect = false;
    private final java.util.HashSet<Integer> panelSel = new java.util.HashSet<>();
    private final java.util.HashMap<Integer, TextView> selBoxes = new java.util.HashMap<>();
    private LinearLayout selBar;
    private TextView selDel;

    private View mousePad;

    /** 有鼠标模式的视野滑动时，显示一个「鼠」小圆块，点一下接管鼠标。 */
    void refreshMousePad() {
        if (true) return;   // 接管窗口只由「接管鼠标」创建，打开面板不销毁
        MapItem v = null;
        if (v == null) {
            remove(mousePad);
            mousePad = null;
            return;
        }
        if (mousePad != null) return;
        MousePadView pad = new MousePadView(this);
        WindowManager.LayoutParams p = lp(dp(46), dp(46),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = sw - dp(62);
        p.y = sh / 2 - dp(23);
        try {
            wm.addView(pad, p);
            mousePad = pad;
        } catch (Throwable ignored) {}
    }

    private MapItem findViewItem() {
        String fg = MapService.fgStatic();
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) return null;
        for (MapItem m : Cfg.items(this)) {
            if (m.kind != MapItem.KIND_VIEW || !m.enabled || !m.matches(fg)) continue;
            // 只认当前方案里的那条：否则面板上显示「接管鼠标」，注入那条其实没生效
            if (m.vinput == 1 && Cfg.active(m, this, fg)) return m;
        }
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_VIEW && m.enabled && m.matches(fg)) return m;
        }
        return null;
    }

    private boolean mouseCaptured = false;

    /** 离开目标应用就自动放开鼠标，绝不把整台手机的输入占住。 */
    void onForegroundChangedForCapture(String fg) {
        if (!mouseCaptured) return;
        MapItem v = findViewItem2(fg);
        if (v == null) {
            if (mousePad != null) {
                try { mousePad.releasePointerCapture(); } catch (Throwable ignored) {}
                remove(mousePad);
                mousePad = null;
            }
            mouseCaptured = false;
            Diag.add("离开目标应用，自动释放鼠标");
        }
    }

    private MapItem findViewItem2(String fg) {
        if (fg == null || fg.length() == 0) return null;
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_VIEW && m.vinput == 1 && m.enabled && m.matches(fg)) return m;
        }
        return null;
    }

    static volatile int mouseEventCount = 0;

    /** 诊断页用：现在有没有接管鼠标。 */
    public static boolean mouseCapturedNow() {
        OverlayService s = I;
        return s != null && s.mouseCaptured;
    }
    static volatile float mouseLastDx = 0, mouseLastDy = 0;
    static volatile long mouseLastAt = 0;
    static volatile boolean mouseCaptureOk = false;

    void stopMouseCapture() {
        if (mousePad != null) {
            try { mousePad.releasePointerCapture(); } catch (Throwable ignored) {}
            try { mousePad.setPointerIcon(null); } catch (Throwable ignored) {}
            remove(mousePad);
            mousePad = null;
        }
        mouseCaptured = false;
        mouseCaptureOk = false;
        Notif.toast(this, "已取消接管。鼠标会重新变成普通指针（游戏支持的话可以直接按住左键拖视野）");
        openPanel();
    }

    /** 开一个可聚焦的小窗口承接指针捕获，之后鼠标移动就转视角。 */
    private void startMouseCapture() {
        MapItem v = findViewItem();
        if (v == null) {
            Notif.toast(this, "没有视野滑动：鼠标按键能映射，但不会转视角");
        }
        closePanel();
        if (mousePad != null) return;
        mouseEventCount = 0;
        mouseLastDx = mouseLastDy = 0;
        mouseLastAt = 0;
        mouseCaptureOk = false;
        final MousePadView pad = new MousePadView(this);
        // 指针捕获要求这个 view 能拿到焦点，否则拿到的永远是空事件
        pad.setFocusable(true);
        pad.setFocusableInTouchMode(true);
        WindowManager.LayoutParams p = lp(dp(48), dp(48),
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = sw - dp(60);
        p.y = sh / 2 - dp(24);
        try {
            wm.addView(pad, p);
            mousePad = pad;
            pad.post(new Runnable() {
                @Override public void run() {
                    pad.requestFocus();
                    pad.requestFocusFromTouch();
                }
            });
            tryCapture(pad, 0);
        } catch (Throwable ignored) {}
    }

    /** 捕获可能因为窗口还没焦点而失败，最多重试 3 次。 */
    private void tryCapture(final MousePadView pad, final int attempt) {
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (mousePad != pad) return;
                boolean ok = false;
                try {
                    pad.requestFocus();
                    pad.requestPointerCapture();
                    ok = pad.hasPointerCapture();
                    pad.setPointerIcon(android.view.PointerIcon.getSystemIcon(
                            OverlayService.this, android.view.PointerIcon.TYPE_NULL));
                } catch (Throwable t) {
                    Diag.add("指针捕获失败(" + attempt + ") " + t);
                }
                if (!ok && attempt < 3) {
                    tryCapture(pad, attempt + 1);
                    return;
                }
                if (!ok) {
                    mouseCaptured = false;
                    Notif.toast(OverlayService.this, "这台设备不给捕获指针，只能用普通鼠标（按住左键拖视野）");
                    Diag.add("指针捕获没成功，已放弃");
                    return;
                }
                pad.setAlpha(0f);   // 接管后不再显示小圆块
                mouseCaptured = true;
                Notif.toast(OverlayService.this, "已接管鼠标：移动鼠标转视角；没反应就再点一次取消接管");
                Diag.add("已接管鼠标，等待移动事件");
                h.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (mousePad != pad || mouseEventCount > 0) return;
                        Diag.add("接管了鼠标但没收到任何移动数据");
                        Notif.toast(OverlayService.this,
                                "没收到鼠标移动数据：这台设备的捕获指针可能不兼容，先取消接管试试");
                    }
                }, 4000);
            }
        }, attempt == 0 ? 260 : 600);
    }

    class MousePadView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lastX, lastY;
        private boolean hasLast = false;
        MousePadView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            float r = Math.min(getWidth(), getHeight()) / 2f;
            p.setColor(0xCC518BFF);
            canvas.drawCircle(r, r, r, p);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(r * 0.85f);
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("鼠", r, r + r * 0.3f, p);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                try {
                    requestPointerCapture();
                    setPointerIcon(android.view.PointerIcon.getSystemIcon(getContext(),
                            android.view.PointerIcon.TYPE_NULL));
                    Notif.toast(getContext(), "已接管鼠标，移动鼠标转视角；按返回键退出");
                } catch (Throwable t) {
                    Notif.toast(getContext(), "这台设备不支持接管鼠标");
                }
            }
            return true;
        }
        @Override public boolean onCapturedPointerEvent(MotionEvent e) {
            int a = e.getActionMasked();
            boolean move = a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_HOVER_MOVE;
            if (a == MotionEvent.ACTION_BUTTON_PRESS || a == MotionEvent.ACTION_BUTTON_RELEASE) {
                int code = Keys.mouseCode(e.getActionButton());
                if (code != 0 && MapService.I != null) {
                    int did = -1;
                    String dname = "鼠标";
                    try {
                        did = e.getDeviceId();
                        android.view.InputDevice dev = android.view.InputDevice.getDevice(did);
                        if (dev != null && dev.getName() != null && dev.getName().length() > 0) {
                            dname = dev.getName();
                        }
                    } catch (Throwable ignored) {}
                    MapService.I.mouseButton(code, a == MotionEvent.ACTION_BUTTON_PRESS, did, dname);
                }
            }
            if (move || a == MotionEvent.ACTION_BUTTON_PRESS
                    || a == MotionEvent.ACTION_BUTTON_RELEASE) {
                MapService.mouseLeftDown =
                        (e.getButtonState() & MotionEvent.BUTTON_PRIMARY) != 0;
            }
            float dx = e.getAxisValue(MotionEvent.AXIS_RELATIVE_X);
            float dy = e.getAxisValue(MotionEvent.AXIS_RELATIVE_Y);
            if (move && dx == 0f && dy == 0f) {
                // 有些设备在捕获模式下不填 RELATIVE 轴，退到绝对轴
                float ax = e.getAxisValue(MotionEvent.AXIS_X);
                float ay = e.getAxisValue(MotionEvent.AXIS_Y);
                dx = ax;
                dy = ay;
            }
            if (move && dx == 0f && dy == 0f && hasLast) {
                // 再退一步：用指针坐标差（被视图大小夹住，但动着总比不动好）
                dx = e.getX() - lastX;
                dy = e.getY() - lastY;
            }
            lastX = e.getX();
            lastY = e.getY();
            hasLast = true;
            if (move) {
                mouseEventCount++;
                mouseLastDx = dx;
                mouseLastDy = dy;
                mouseLastAt = SystemClock.uptimeMillis();
                mouseCaptureOk = true;
            }
            if (move) {
                mousePanSafely(dx, dy);
            } else if (MapService.I != null) {
                MapService.I.mousePan(0, 0);   // 只更新左键状态
            }
            return true;
        }

        private void mousePanSafely(float dx, float dy) {
            if (MapService.I != null) MapService.I.mousePan(dx, dy);
        }
    }

    /** 平面红色垃圾桶。 */
    static class TrashView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        TrashView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            p.setColor(0xFFFF2D2D);
            p.setStyle(Paint.Style.FILL);
            float bw = w * 0.52f, bh = h * 0.56f;
            float l = (w - bw) / 2, r = l + bw;
            float top = h * 0.34f, bottom = top + bh;
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(l, top);
            path.lineTo(r, top);
            path.lineTo(r - bw * 0.12f, bottom);
            path.lineTo(l + bw * 0.12f, bottom);
            path.close();
            canvas.drawPath(path, p);
            canvas.drawRect(l - w * 0.08f, top - h * 0.08f, r + w * 0.08f, top, p);
            canvas.drawRect(w * 0.36f, top - h * 0.16f, w * 0.64f, top - h * 0.08f, p);
        }
    }

    private View keyRow(final MapItem m) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        if (panelSelect) {
            TextView cb = selBox(panelSel.contains(m.id));
            selBoxes.put(m.id, cb);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(22), dp(22));
            blp.rightMargin = dp(10);
            row.addView(cb, blp);
        }
        boolean joy = m.kind == MapItem.KIND_JOY;
        boolean wheel = m.kind == MapItem.KIND_WHEEL;
        TextView key = label(wheel ? "🕹" : (joy ? "摇" : m.title()), 12, 0xFFFFFFFF, true);
        key.setGravity(Gravity.CENTER);
        key.setSingleLine(true);
        // 顶面高光 + 细亮边
        int baseColor = wheel ? 0xFFE5484D
                : (joy ? Ui.ACCENT : (m.isSwipe() ? 0xFF8B5CF6 : modeColor(m.mode)));
        android.graphics.drawable.GradientDrawable kg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.lighten(baseColor, 0.30f), baseColor});
        kg.setCornerRadius(dp(9));
        kg.setStroke(Math.max(1, dp(1)), 0x77FFFFFF);
        key.setBackground(kg);
        row.addView(key, new LinearLayout.LayoutParams(dp(38), dp(32)));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(dp(10), 0, dp(4), 0);
        TextView t = label(m.title(), 13, 0xFF17171C, true);
        String where = m.positioned() ? (m.x + "," + m.y) : "未定位";
        String info = wheel ? ("摇杆 · " + where + " · " + (m.pkgCount() == 0 ? "全部应用" : m.pkgCount() + " 个应用"))
                : (joy ? ("半径 " + m.radius + " · " + where)
                : ((m.isSwipe() ? "滑动" : Keys.modeName(m.mode)) + " · " + where + " · " + (m.pkgCount() == 0 ? "全部应用" : m.pkgCount() + " 个应用")));
        TextView s = label(info, 10, 0xFF8A8A98, false);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(t);
        DeviceLabel.add(titleRow, this, m);
        mid.addView(titleRow);
        mid.addView(s);
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = label("›", 18, 0xFFB9B6CD, false);
        row.addView(arrow);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (panelSelect) {
                    if (!panelSel.add(m.id)) panelSel.remove(m.id);
                    boolean on = panelSel.contains(m.id);
                    setSelBox(selBoxes.get(m.id), on);
                    if (selDel != null) selDel.setText("删除 " + panelSel.size());
                    return;
                }
                startPositioning(m.id);
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (m.kind == MapItem.KIND_WHEEL) startPositioning(m.id);
                else if (m.kind == MapItem.KIND_JOY) showJoySheet(m);
                else showModeSheet(m);
                return true;
            }
        });
        return row;
    }

    private int modeColor(int mode) {
        if (mode == MapItem.MODE_TAP) return 0xFF1DB954;
        if (mode == MapItem.MODE_REPEAT) return 0xFFF59E0B;
        return Ui.ACCENT;
    }

    private String appName(String pkg) {
        if (pkg == null || pkg.length() == 0) return null;
        if (pkg.equals(getPackageName())) return "键流";
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    public void onForegroundMaybeChanged(String pkg) {
        onForegroundChangedForCapture(pkg);
        long now = System.currentTimeMillis();
        if (now - lastMarkerAt < 600) return;
        lastMarkerAt = now;
        h.post(new Runnable() {
            @Override public void run() { refreshAll(); }
        });
    }

    // ---------- 键位点 ----------

    public void refreshAll() {
        refreshMarkers();
        refreshJoysticks();
    }

    public void refreshJoysticks() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            h.post(new Runnable() { @Override public void run() { refreshJoysticks(); } });
            return;
        }
        clearJoysticks();
    }

    private void clearJoysticks() {
        for (View v : joysticks) remove(v);
        joysticks.clear();
        activeJoy = null;
        if (MapService.I != null) MapService.I.joyUp();
    }

    private void addJoystick(MapItem m) {
        int pr = Cfg.clamp(m.padR > 0 ? m.padR : 90, 60, 160);
        int px = m.padX >= 0 ? m.padX : m.x + 300;
        int py = m.padY >= 0 ? m.padY : m.y - 30;
        px = Cfg.clamp(px, pr + 4, Math.max(pr + 4, sw - pr - 4));
        py = Cfg.clamp(py, pr + 4, Math.max(pr + 4, sh - pr - 4));
        JoystickView v = new JoystickView(this, m, pr, px, py);
        WindowManager.LayoutParams p = lp(pr * 2, pr * 2,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.x = px - pr;
        p.y = py - pr;
        v.lp = p;
        try {
            wm.addView(v, p);
            joysticks.add(v);
        } catch (Throwable t) {
            Diag.add("摇杆添加失败 " + t);
        }
    }

    public void refreshMarkers() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            h.post(new Runnable() { @Override public void run() { refreshMarkers(); } });
            return;
        }
        if (!Cfg.showMarkers(this) || cross != null || rangeRoot != null || batchRoot != null) {
            clearMarkers();
            return;
        }
        size();   // 转屏后宽高要重算，不然点会按旧尺寸摆
        String fg = MapService.fgStatic();
        // 在键流自己界面（或拿不到前台应用）时，把所有已定位的键位点都画出来；
        // 在别的应用里只画属于那个应用的键位。
        boolean all = fg == null || fg.length() == 0 || fg.equals(getPackageName());
        java.util.List<Dot> dots = new java.util.ArrayList<>();
        int offX = Cfg.offsetX(this), offY = Cfg.offsetY(this);
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_VIEW) continue;
            if (m.kind == MapItem.KIND_KEY && m.dir > 0) continue;   // 摇杆方向键由摇杆自己画
            if (!m.positioned()) continue;
            if (!all && !Cfg.active(m, this, fg)) continue;
            Dot dot = new Dot();
            dot.x = m.x + offX + m.ox;
            dot.y = m.y + offY + m.oy;
            dot.color = modeColor(m.mode);
            if (m.kind == MapItem.KIND_JOY || m.kind == MapItem.KIND_WHEEL) {
                // 摇杆也画出来：一个圈 + 中心 + 四个方向键，一眼能看出走位范围
                dot.kind = Dot.KIND_JOY;
                dot.radius = m.kind == MapItem.KIND_JOY
                        ? Math.max(dp(52), m.radius) : m.wheelRadiusPx();
                dot.dirs = new String[]{
                        m.ku >= 0 ? Keys.name(m.ku) : "上",
                        m.kd >= 0 ? Keys.name(m.kd) : "下",
                        m.kl >= 0 ? Keys.name(m.kl) : "左",
                        m.kr >= 0 ? Keys.name(m.kr) : "右"};
                dot.text = null;
            } else {
                dot.text = m.title();
                dot.radius = m.size;
            }
            dots.add(dot);
        }
        if (dots.isEmpty()) {
            clearMarkers();
            return;
        }
        if (markerLayer == null) {
            markerLayer = new MarkerLayer(this);
            WindowManager.LayoutParams p = lp(sw, sh, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            try {
                wm.addView(markerLayer, p);
            } catch (Throwable t) {
                markerLayer = null;
                return;
            }
        } else {
            WindowManager.LayoutParams p = (WindowManager.LayoutParams) markerLayer.getLayoutParams();
            if (p.width != sw || p.height != sh) {
                p.width = sw;
                p.height = sh;
                safeUpdate(markerLayer, p);
            }
        }
        markerLayer.setDots(dots);
    }

    private void clearMarkers() {
        if (markerLayer != null) {
            remove(markerLayer);
            markerLayer = null;
        }
    }

    static final class Dot {
        static final int KIND_DOT = 0;
        static final int KIND_JOY = 1;
        float x, y;
        int kind = KIND_DOT;
        int radius;
        int color;
        String text;
        String[] dirs;
    }

    /** 拖「按钮大小」时在键位位置画的预览圈：和别的按钮压上了就变红。 */
    static class SizeCircleView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        int r = 40;
        boolean red = false;

        SizeCircleView(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(c.getResources().getDisplayMetrics().density * 1.6f);
            fill.setStyle(Paint.Style.FILL);
        }

        @Override protected void onDraw(Canvas canvas) {
            final float pad = getResources().getDisplayMetrics().density * 4f;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            fill.setColor(red ? 0x33FF4D4F : 0x333F6FE0);
            line.setColor(red ? 0xFFFF4D4F : 0xFF3F6FE0);
            canvas.drawCircle(cx, cy, r, fill);
            canvas.drawCircle(cx, cy, r, line);
            // 虚线十字，方便对准
            line.setColor(red ? 0xCCFF4D4F : 0xCC3F6FE0);
            canvas.drawLine(cx - pad, cy, cx + pad, cy, line);
            canvas.drawLine(cx, cy - pad, cx, cy + pad, line);
        }
    }

    /** 所有键位点画在一层画布上，改状态只重绘，不再一个个加窗口。 */
    static class MarkerLayer extends View {
        private final java.util.List<Dot> dots = new java.util.ArrayList<>();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float r;

        MarkerLayer(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            r = 18f * d;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.2f * d);
            line.setColor(0xE6FFFFFF);
            text.setColor(Color.WHITE);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            text.setTextSize(9.5f * c.getResources().getDisplayMetrics().scaledDensity);
        }

        void setDots(java.util.List<Dot> list) {
            dots.clear();
            dots.addAll(list);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            final float d = getResources().getDisplayMetrics().density;
            for (Dot dot : dots) {
                if (dot.kind == Dot.KIND_JOY) {
                    drawJoy(canvas, dot, d);
                    continue;
                }
                float rr = dot.radius > 0 ? Math.max(10f * d, dot.radius) : r;
                fill.setColor(dot.color & 0xE6FFFFFF);
                canvas.drawCircle(dot.x, dot.y, rr, fill);
                canvas.drawCircle(dot.x, dot.y, rr, line);
                if (dot.text != null && dot.text.length() > 0) {
                    float ty = dot.y - (text.descent() + text.ascent()) / 2f;
                    canvas.drawText(dot.text, dot.x, ty, text);
                }
            }
        }

        /** 摇杆：半径圈 + 中心点 + 上下左右四个方向键。 */
        private void drawJoy(Canvas canvas, Dot dot, float d) {
            float R = Math.max(28f * d, dot.radius);
            fill.setColor(0x1FFFFFFF);
            canvas.drawCircle(dot.x, dot.y, R, fill);
            line.setColor(0x99FFFFFF);
            canvas.drawCircle(dot.x, dot.y, R, line);
            fill.setColor(0xE6FFFFFF);
            canvas.drawCircle(dot.x, dot.y, 4.5f * d, fill);
            if (dot.dirs == null) return;
            float rr = Math.min(17f * d, R * 0.32f);   // 方向键小圆
            float dist = R - rr - 2f * d;
            float[][] off = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
            for (int i = 0; i < 4 && i < dot.dirs.length; i++) {
                float cx = dot.x + off[i][0] * dist;
                float cy = dot.y + off[i][1] * dist;
                fill.setColor((dot.color & 0x00FFFFFF) | 0xCC000000);
                canvas.drawCircle(cx, cy, rr, fill);
                canvas.drawCircle(cx, cy, rr, line);
                String t = dot.dirs[i];
                if (t == null || t.length() == 0) continue;
                if (t.length() > 2) t = t.substring(0, 2);
                float ty = cy - (text.descent() + text.ascent()) / 2f;
                canvas.drawText(t, cx, ty, text);
            }
        }
    }

    /** 批量修改：整屏显示当前方案已定位的键位，直接拖动圆点。 */
    private class BatchEditView extends View {
        final List<MapItem> items = new ArrayList<>();
        final float[] xs, ys;
        final String[] labels;
        final int[] colors;
        final int offX, offY;
        final float d, r;
        int drag = -1;
        int selected = -1;
        int downMarker = -1;
        boolean moved;
        float lastRawX, lastRawY;
        float downRawX, downRawY;
        int touchSlop;
        BatchEditListener listener;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);

        BatchEditView(Context c, List<MapItem> list) {
            super(c);
            items.addAll(list);
            d = c.getResources().getDisplayMetrics().density;
            r = 18f * d;
            xs = new float[items.size()];
            ys = new float[items.size()];
            labels = new String[items.size()];
            colors = new int[items.size()];
            offX = Cfg.offsetX(OverlayService.this);
            offY = Cfg.offsetY(OverlayService.this);
            for (int i = 0; i < items.size(); i++) {
                MapItem m = items.get(i);
                xs[i] = m.x + offX + m.ox;
                ys[i] = m.y + offY + m.oy;
                labels[i] = m.kind == MapItem.KIND_JOY ? "摇"
                        : (m.kind == MapItem.KIND_WHEEL ? "🕹" : m.title());
                colors[i] = m.kind == MapItem.KIND_WHEEL ? 0xFFE5484D
                        : (m.kind == MapItem.KIND_JOY ? Ui.ACCENT : modeColor(m.mode));
            }
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.2f * d);
            line.setColor(0xE6FFFFFF);
            text.setColor(Color.WHITE);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            text.setTextSize(9.5f * c.getResources().getDisplayMetrics().scaledDensity);
            axis.setStyle(Paint.Style.STROKE);
            axis.setStrokeWidth(1f * d);
            axis.setColor(0x80518BFF);
            touchSlop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        }

        void setListener(BatchEditListener l) { listener = l; }

        int selectedIndex() { return selected; }

        void setLabel(int index, String s) {
            if (index >= 0 && index < labels.length) {
                labels[index] = s;
                invalidate();
            }
        }

        void removeAt(int index) {
            if (index < 0 || index >= items.size()) return;
            items.remove(index);
            for (int i = index; i < items.size(); i++) {
                xs[i] = xs[i + 1];
                ys[i] = ys[i + 1];
                labels[i] = labels[i + 1];
                colors[i] = colors[i + 1];
            }
            if (selected == index) selected = -1;
            else if (selected > index) selected--;
            drag = -1;
            invalidate();
        }

        void deselect() {
            if (selected == -1 && drag == -1) return;
            selected = -1;
            drag = -1;
            invalidate();
            if (listener != null) listener.onSelect(-1);
        }

        void writeBack() {
            for (int i = 0; i < items.size(); i++) {
                MapItem m = items.get(i);
                m.x = Cfg.clamp(Math.round(xs[i]) - offX - m.ox, 0, sw);
                m.y = Cfg.clamp(Math.round(ys[i]) - offY - m.oy, 0, sh);
                m.screenW = sw;
                m.screenH = sh;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0x2E000000);
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            if (selected >= 0 && selected < items.size()) {
                float sx = xs[selected] - loc[0];
                float sy = ys[selected] - loc[1];
                canvas.drawLine(sx, 0, sx, getHeight(), axis);
                canvas.drawLine(0, sy, getWidth(), sy, axis);
            }
            for (int i = 0; i < items.size(); i++) {
                float x = xs[i] - loc[0];
                float y = ys[i] - loc[1];
                fill.setColor(colors[i] & 0xE6FFFFFF);
                canvas.drawCircle(x, y, r, fill);
                if (selected == i) {
                    line.setStrokeWidth(2.5f * d);
                    line.setColor(0xFFFFFFFF);
                    canvas.drawCircle(x, y, r + 4 * d, line);
                    line.setStrokeWidth(1.2f * d);
                    line.setColor(0xE6FFFFFF);
                }
                canvas.drawCircle(x, y, r, line);
                String s = labels[i];
                if (s != null && s.length() > 0) {
                    float ty = y - (text.descent() + text.ascent()) / 2f;
                    canvas.drawText(s, x, ty, text);
                }
            }
            if (selected >= 0 && selected < items.size()) {
                MapItem m = items.get(selected);
                if (m.kind == MapItem.KIND_WHEEL) {
                    float sx = xs[selected] - loc[0];
                    float sy = ys[selected] - loc[1];
                    float R = Math.max(30f * d, m.wheelRadiusPx());
                    fill.setColor(0xE6518BFF);
                    line.setStrokeWidth(1.2f * d);
                    line.setColor(0xE6FFFFFF);
                    drawDirMark(canvas, sx, sy - R, m.dirKey(1), "↑");
                    drawDirMark(canvas, sx, sy + R, m.dirKey(2), "↓");
                    drawDirMark(canvas, sx - R, sy, m.dirKey(3), "←");
                    drawDirMark(canvas, sx + R, sy, m.dirKey(4), "→");
                }
            }
        }

        private void drawDirMark(Canvas canvas, float x, float y, int code, String def) {
            float rr = 14f * d;
            canvas.drawCircle(x, y, rr, fill);
            canvas.drawCircle(x, y, rr, line);
            String s = code >= 0 ? Keys.name(code) : def;
            if (s.length() > 3) s = s.substring(0, 3);
            float ty = y - (text.descent() + text.ascent()) / 2f;
            canvas.drawText(s, x, ty, text);
        }

        private int markerAt(float rawX, float rawY) {
            int best = -1;
            float bestD = Float.MAX_VALUE;
            float maxD = r + 12 * d;
            for (int i = 0; i < items.size(); i++) {
                float dx = rawX - xs[i];
                float dy = rawY - ys[i];
                float dist = (float) Math.hypot(dx, dy);
                if (dist <= maxD && dist < bestD) {
                    best = i;
                    bestD = dist;
                }
            }
            return best;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    downMarker = markerAt(e.getRawX(), e.getRawY());
                    moved = false;
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    lastRawX = downRawX;
                    lastRawY = downRawY;
                    if (selected < 0 && downMarker >= 0) {
                        selected = downMarker;
                        drag = downMarker;
                        invalidate();
                        if (listener != null) listener.onSelect(downMarker);
                    } else {
                        drag = selected;
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE:
                    if (!moved && (Math.abs(e.getRawX() - downRawX) > touchSlop
                            || Math.abs(e.getRawY() - downRawY) > touchSlop)) {
                        moved = true;
                    }
                    if (moved && drag >= 0) {
                        float dx = e.getRawX() - lastRawX;
                        float dy = e.getRawY() - lastRawY;
                        xs[drag] = Math.max(6, Math.min(sw - 6, xs[drag] + dx));
                        ys[drag] = Math.max(6, Math.min(sh - 6, ys[drag] + dy));
                        invalidate();
                        if (listener != null) listener.onMove();
                    }
                    if (moved) {
                        lastRawX = e.getRawX();
                        lastRawY = e.getRawY();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && !moved) {
                        if (downMarker >= 0) {
                            if (selected != downMarker) {
                                selected = downMarker;
                                invalidate();
                                if (listener != null) listener.onSelect(downMarker);
                            }
                        } else if (selected != -1) {
                            selected = -1;
                            invalidate();
                            if (listener != null) listener.onSelect(-1);
                        }
                    }
                    drag = -1;
                    downMarker = -1;
                    moved = false;
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
    }

    // ---------- 批量修改键位 ----------

    private TextView barAction(String s, int color) {
        TextView t = label(s, 12, color, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0x24FFFFFF, 16, 0, 0));
        t.setPadding(dp(8), 0, dp(8), 0);
        return t;
    }

    private void clearRemapCapture() {
        if (remapCapture != null) {
            if (MapService.capture == remapCapture) MapService.capture = null;
            remapCapture = null;
        }
    }

    private void remapKey(final MapItem item, final Runnable onDone) {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        if (item == null || item.kind != MapItem.KIND_KEY) return;
        clearRemapCapture();
        final MapService.KeyCapture cap = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                h.post(new Runnable() {
                    @Override public void run() {
                        if (code == KeyEvent.KEYCODE_BACK) {
                            clearRemapCapture();
                            Notif.toast(OverlayService.this, "已取消重映");
                            return;
                        }
                        item.keyCode = code;
                        item.deviceId = MapService.lastKeyDeviceId;
                        item.deviceName = MapService.lastKeyDeviceName;
                        item.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
                        item.comboKeys = null;
                        item.combo = 0;
                        Cfg.upsert(OverlayService.this, item);
                        if (MapService.I != null) MapService.I.reload();
                        remapCapture = null;
                        Notif.toast(OverlayService.this, "已重映为 " + Keys.name(code));
                        if (onDone != null) onDone.run();
                    }
                });
            }
        };
        remapCapture = cap;
        MapService.capture = cap;
        Notif.toast(this, "请按新键（返回键取消）");
    }

    private void deletePositionedItem(final MapItem item) {
        if (item == null) return;
        String name = item.title();
        clearRemapCapture();
        Cfg.remove(this, item.id);
        if (MapService.I != null) MapService.I.reload();
        closeCross();
        closeBatchEdit();
        refreshAll();
        pendingId = -1;
        captureLoop = false;
        Notif.toast(this, name + " 已删除");
    }

    private void deleteBatchItem(final int index) {
        if (batchView == null || index < 0 || index >= batchView.items.size()) return;
        final MapItem item = batchView.items.get(index);
        String name = item.title();
        clearRemapCapture();
        List<MapItem> dirs = new ArrayList<>();
        if (item.kind == MapItem.KIND_WHEEL) {
            for (MapItem m : batchView.items) {
                if (m.kind != MapItem.KIND_KEY || m.dir <= 0) continue;
                int code = item.dirKey(m.dir);
                if (code >= 0 && m.keyCode == code) dirs.add(m);
            }
        }
        Cfg.remove(this, item.id);
        if (MapService.I != null) MapService.I.reload();
        for (MapItem d : dirs) {
            int di = batchView.items.indexOf(d);
            if (di >= 0) batchView.removeAt(di);
        }
        int wi = batchView.items.indexOf(item);
        if (wi >= 0) batchView.removeAt(wi);
        if (batchView.items.isEmpty()) {
            closeBatchEdit();
            refreshAll();
        } else {
            showBatchOverviewBar();
        }
        Notif.toast(this, name + " 已删除");
    }

    private void addBatchBar(LinearLayout bar) {
        if (batchBarHost == null) return;
        batchBarHost.removeAllViews();
        batchBarHost.addView(bar, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }

    private void updateBatchCoord() {
        if (batchCoord == null || batchView == null) return;
        int i = batchView.selectedIndex();
        if (i < 0 || i >= batchView.items.size()) return;
        batchCoord.setText(Math.round(batchView.xs[i]) + ", " + Math.round(batchView.ys[i]));
    }

    private void showBatchOverviewBar() {
        batchCoord = null;
        if (batchBarHost == null) return;
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(round(0xE6151520, 22, 0x33FFFFFF, 0));
        bar.setPadding(dp(7), dp(6), dp(7), dp(6));
        TextView cancel = label("取消", 13, 0xFFE4E1F2, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0x24FFFFFF, 16, 0, 0));
        cancel.setPadding(dp(14), 0, dp(14), 0);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeBatchEdit();
                refreshAll();
            }
        });
        bar.addView(cancel, new LinearLayout.LayoutParams(-2, dp(34)));
        TextView done = label("完成", 14, 0xFFFFFFFF, true);
        done.setGravity(Gravity.CENTER);
        done.setBackground(Ui.accentGrad(this, 16));
        done.setPadding(dp(18), 0, dp(18), 0);
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (batchView != null) applyBatchPositions(batchView.items);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, dp(34));
        dlp.leftMargin = dp(8);
        bar.addView(done, dlp);
        addBatchBar(bar);
    }

    private void showBatchKeyBar(final int index) {
        if (batchBarHost == null || batchView == null) return;
        if (index < 0 || index >= batchView.items.size()) {
            showBatchOverviewBar();
            return;
        }
        final MapItem item = batchView.items.get(index);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(round(0xE6151520, 22, 0x33FFFFFF, 0));
        bar.setPadding(dp(7), dp(6), dp(7), dp(6));
        TextView del = barAction("删除", 0xFFFF8A8A);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { deleteBatchItem(index); }
        });
        bar.addView(del, new LinearLayout.LayoutParams(-2, dp(34)));
        if (item.kind == MapItem.KIND_KEY) {
            TextView edit = barAction("编辑", 0xFFFFFFFF);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openKeyEdit(item, new Runnable() {
                        @Override public void run() {
                            if (batchView != null) batchView.setLabel(index, item.title());
                        }
                    });
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, dp(34));
            rlp.leftMargin = dp(4);
            bar.addView(edit, rlp);
        } else if (item.kind == MapItem.KIND_WHEEL) {
            TextView edit = barAction("编辑", 0xFFFFFFFF);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openWheelEdit(item, null); }
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-2, dp(34));
            elp.leftMargin = dp(4);
            bar.addView(edit, elp);
        }
        batchCoord = label("", 11, 0xFFE4E1F2, true);
        batchCoord.setTypeface(android.graphics.Typeface.MONOSPACE);
        batchCoord.setGravity(Gravity.CENTER);
        batchCoord.setMinWidth(dp(72));
        batchCoord.setPadding(dp(6), 0, dp(6), 0);
        batchCoord.setText(Math.round(batchView.xs[index]) + ", " + Math.round(batchView.ys[index]));
        bar.addView(batchCoord, new LinearLayout.LayoutParams(-2, dp(34)));
        TextView back = barAction("←", 0xFFFFFFFF);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                clearRemapCapture();
                if (batchView != null) batchView.deselect();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(36), dp(34));
        blp.leftMargin = dp(2);
        bar.addView(back, blp);
        TextView save = label("✓", 17, 0xFFFFFFFF, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.accentGrad(this, 18));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (batchView != null) applyBatchPositions(batchView.items);
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(42), dp(34));
        slp.leftMargin = dp(6);
        bar.addView(save, slp);
        addBatchBar(bar);
    }

    private void startBatchEdit(String fg, String layout) {
        if (fg == null || fg.length() == 0 || fg.equals(getPackageName())) {
            Notif.toast(this, "先进入要修改的应用");
            return;
        }
        clearRemapCapture();
        closePanel();
        closeSheet();
        closeCross();
        closeRange();
        closeBatchEdit();
        batchFg = fg;
        batchLayout = layout;
        clearMarkers();
        clearJoysticks();
        List<MapItem> scoped = new ArrayList<>();
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_VIEW) continue;
            if (m.kind == MapItem.KIND_KEY && m.dir > 0) continue;
            if (!m.enabled || !m.positioned()) continue;
            if (!m.matches(fg)) continue;
            if (!layout.equals(m.layout)) continue;
            scoped.add(m);
        }
        if (scoped.isEmpty()) {
            Notif.toast(this, "这套方案还没有已定位的键位");
            return;
        }
        final FrameLayout root = new FrameLayout(this);
        batchView = new BatchEditView(this, scoped);
        root.addView(batchView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout hint = new LinearLayout(this);
        hint.setOrientation(LinearLayout.HORIZONTAL);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        hint.setBackground(round(0xCC151520, 14, 0x26FFFFFF, 0));
        hint.setPadding(dp(12), dp(7), dp(12), dp(7));
        hint.addView(label(appName(fg), 12, 0xFFFFFFFF, true));
        TextView hs = label(" · 点键位选中 / 拖动任意处移动", 10.5f, 0xFFC9C6DC, false);
        hs.setSingleLine(true);
        hint.addView(hs);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hlp.topMargin = dp(14);
        root.addView(hint, hlp);

        batchBarHost = new FrameLayout(this);
        FrameLayout.LayoutParams bhlp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bhlp.bottomMargin = dp(14);
        root.addView(batchBarHost, bhlp);
        batchView.setListener(new BatchEditListener() {
            @Override public void onSelect(int index) {
                clearRemapCapture();
                showBatchKeyBar(index);
            }
            @Override public void onMove() { updateBatchCoord(); }
        });
        showBatchOverviewBar();

        WindowManager.LayoutParams p = lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        try {
            wm.addView(root, p);
            batchRoot = root;
            batchLp = p;
        } catch (Throwable t) {
            batchRoot = null;
            batchView = null;
            Diag.add("批量修改窗口添加失败 " + t);
            Notif.toast(this, "批量修改窗口打不开");
            return;
        }
        Diag.add("开始批量修改键位 " + scoped.size() + " 个");
    }

    private void applyBatchPositions(List<MapItem> scoped) {
        if (batchView != null) batchView.writeBack();
        List<MapItem> all = Cfg.items(this);
        int n = 0;
        for (MapItem s : scoped) {
            for (MapItem m : all) {
                if (m.id != s.id) continue;
                m.x = s.x;
                m.y = s.y;
                m.screenW = sw;
                m.screenH = sh;
                n++;
                break;
            }
        }
        Cfg.saveItems(this, all);
        for (MapItem s : scoped) {
            if (s.kind == MapItem.KIND_WHEEL) Cfg.syncWheelDirPositions(this, s);
        }
        if (MapService.I != null) MapService.I.reload();
        closeBatchEdit();
        refreshAll();
        Notif.toast(this, "已更新 " + n + " 个键位位置");
    }

    private void closeBatchEdit() {
        if (batchRoot != null) {
            remove(batchRoot);
            batchRoot = null;
        }
        batchView = null;
        batchLp = null;
        batchBarHost = null;
        batchCoord = null;
        batchFg = null;
        batchLayout = null;
        clearRemapCapture();
    }

    // ---------- 定位准星 ----------

    private int posMode = 0;   // 0 普通；1 滑动起点；2 滑动终点

    public void startPositioning(int id) { startPositioning(id, 0); }

    public void startPositioning(int id, int mode) {
        posMode = mode;
        MapItem it = Cfg.find(this, id);
        if (it == null) {
            Notif.toast(this, "键位不存在");
            return;
        }
        closePanel();
        closeCross();
        closeBatchEdit();
        final MapItem item = it;
        pendingId = id;
        clearMarkers();
        clearJoysticks();

        final FrameLayout root = new FrameLayout(this);
        final CrossView cv = new CrossView(this, item);
        crossView = cv;
        if (posMode == 1) cv.setBadge("起");
        else if (posMode == 2) cv.setBadge("终");
        root.addView(cv, new FrameLayout.LayoutParams(-1, -1));

        // 顶部一行提示，能多小就多小
        LinearLayout hint = new LinearLayout(this);
        hint.setOrientation(LinearLayout.HORIZONTAL);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        hint.setBackground(round(0xCC151520, 14, 0x26FFFFFF, 0));
        hint.setPadding(dp(12), dp(7), dp(12), dp(7));
        TextView ht = label(item.title(), 12, 0xFFFFFFFF, true);
        String hintText;
        boolean drag = item.mode == MapItem.MODE_DRAG;
        if (item.kind == MapItem.KIND_JOY) {
            hintText = " · 半径 " + item.radius + "    拖动圆心到游戏摇杆";
        } else if (item.kind == MapItem.KIND_WHEEL) {
            hintText = " · 拖到游戏摇杆位置";
        } else if (posMode == 1) {
            hintText = drag ? " · 拖动起点    对准按下的位置" : " · 滑动起点    拖到滑动开始的位置";
        } else if (posMode == 2) {
            hintText = drag ? " · 拖动终点    对准滑到的位置" : " · 滑动终点    拖到滑动结束的位置";
        } else {
            hintText = " · " + Keys.modeName(item.mode) + "    拖动屏幕移动准星";
        }
        TextView hs = label(hintText, 10.5f, 0xFFC9C6DC, false);
        hs.setSingleLine(true);
        ht.setSingleLine(true);
        hint.addView(ht);
        hint.addView(hs);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hlp.topMargin = dp(14);
        root.addView(hint, hlp);

        final TextView coord = label("", 11, 0xFFE4E1F2, true);
        coord.setTypeface(android.graphics.Typeface.MONOSPACE);
        coord.setGravity(Gravity.CENTER);
        coord.setMinWidth(dp(72));
        coord.setPadding(dp(6), 0, dp(6), 0);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(round(0xE6151520, 22, 0x33FFFFFF, 0));
        bar.setPadding(dp(7), dp(6), dp(7), dp(6));

        TextView del = barAction("删除", 0xFFFF8A8A);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { deletePositionedItem(item); }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, dp(34));
        dlp.leftMargin = dp(2);
        bar.addView(del, dlp);

        if (item.kind == MapItem.KIND_KEY) {
            TextView edit = barAction("编辑", 0xFFFFFFFF);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openKeyEdit(item, new Runnable() {
                        @Override public void run() { ht.setText(item.title()); }
                    });
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, dp(34));
            rlp.leftMargin = dp(4);
            bar.addView(edit, rlp);
        } else if (item.kind == MapItem.KIND_WHEEL) {
            TextView edit = barAction("编辑", 0xFFFFFFFF);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openWheelEdit(item, cv); }
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-2, dp(34));
            elp.leftMargin = dp(4);
            bar.addView(edit, elp);
        }
        bar.addView(coord, new LinearLayout.LayoutParams(-2, dp(34)));

        TextView cancel = label("←", 15, 0xFFE4E1F2, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0x24FFFFFF, 18, 0, 0));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                captureLoop = false;
                clearRemapCapture();
                closeCross();
                refreshMarkers();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(36), dp(34));
        clp.leftMargin = dp(2);
        bar.addView(cancel, clp);

        TextView save = label("✓", 17, 0xFFFFFFFF, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.accentGrad(this, 18));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { savePosition(item, cv); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(42), dp(34));
        slp.leftMargin = dp(6);
        bar.addView(save, slp);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        blp.bottomMargin = dp(14);
        root.addView(bar, blp);

        cv.setMoveListener(new CrossView.MoveListener() {
            @Override public void onMove() { coord.setText(cv.screenX() + ", " + cv.screenY()); }
        });

        cross = root;
        crossLp = lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        try {
            wm.addView(cross, crossLp);
        } catch (Throwable t) {
            Diag.add("准星添加失败 " + t);
            cross = null;
            crossView = null;
            Notif.toast(this, "准星显示失败");
        }
        h.post(new Runnable() {
            @Override public void run() { coord.setText(cv.screenX() + ", " + cv.screenY()); }
        });
        Diag.add("开始定位 " + item.title());
    }

    private TextView nudgeBtn(String s, final int dx, final int dy, final CrossView cv) {
        TextView t = label(s, 15, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0x24FFFFFF, 9, 0, 0));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(34), dp(32));
        p.leftMargin = dp(2);
        p.rightMargin = dp(2);
        t.setLayoutParams(p);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cv.nudge(dx, dy); }
        });
        return t;
    }
    private void savePosition(MapItem item, CrossView cv) {
        int[] loc = new int[2];
        cv.getLocationOnScreen(loc);
        final int x = Math.round(cv.cx) + loc[0];
        final int y = Math.round(cv.cy) + loc[1];
        if (posMode == 1) {
            item.sx = x;
            item.sy = y;
            Cfg.upsert(this, item);
            final int id = item.id;
            closeCross();
            Notif.toast(this, "起点已保存，接着拖到终点");
            h.postDelayed(new Runnable() {
                @Override public void run() { startPositioning(id, 2); }
            }, 600);
            return;
        }
        posMode = 0;
        item.x = x;
        item.y = y;
        item.screenW = sw;
        item.screenH = sh;
        if (item.kind == MapItem.KIND_JOY) {
            if (item.padR <= 0) item.padR = 90;
            if (item.padX < 0 || item.padY < 0) {
                int pr = item.padR;
                int px = x + 300;
                if (px > sw - pr - 8) px = x - 300;
                item.padX = Cfg.clamp(px, pr + 8, Math.max(pr + 8, sw - pr - 8));
                item.padY = Cfg.clamp(y - 30, pr + 8, Math.max(pr + 8, sh - pr - 8));
            }
        }
        Cfg.upsert(this, item);
        if (item.kind == MapItem.KIND_WHEEL) Cfg.syncWheelDirPositions(this, item);
        if (MapService.I != null) MapService.I.reload();
        if (Cfg.autoHideMarkers(this) && !Cfg.sp(this).getBoolean("marker_lock", false)) {
            Cfg.setBool(this, "markers", false);
        }
        closeCross();
        refreshAll();
        if (item.kind == MapItem.KIND_WHEEL) {
            Notif.toast(this, "摇杆位置已保存；确认 W/A/S/D 已设方向");
        } else {
            Notif.toast(this, item.title() + " 已定位到 " + x + ", " + y);
        }
        Diag.add("定位保存 " + item.title() + " -> " + x + "," + y);
        pendingId = -1;
        // 连续配置：这个键配完，自动再弹一次录制面板
        if (captureLoop && item.kind == MapItem.KIND_KEY) {
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    if (captureLoop) startCapture();
                }
            }, 700);
        }
    }

    private String wheelDirName(MapItem item, int d) {
        int code = item.dirKey(d);
        return code >= 0 ? Keys.name(code) : "未设置";
    }

    private void captureWheelDir(final MapItem item, final int dir, final TextView out, final CrossView cv) {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        if (wheelCapture != null && MapService.capture == wheelCapture) MapService.capture = null;
        final MapService.KeyCapture cap = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                h.post(new Runnable() {
                    @Override public void run() {
                        item.setDirKey(dir, code);
                        Cfg.upsert(OverlayService.this, item);
                        if (MapService.I != null) MapService.I.reload();
                        if (out != null) out.setText(Keys.name(code));
                        if (cv != null) cv.invalidate();
                        wheelCapture = null;
                        Notif.toast(OverlayService.this, "方向键：" + Keys.name(code));
                    }
                });
            }
        };
        wheelCapture = cap;
        MapService.capture = cap;
        Notif.toast(this, "请按「" + (dir == 1 ? "上" : dir == 2 ? "下" : dir == 3 ? "左" : "右") + "」对应的键");
    }

    private void openWheelEdit(final MapItem item, final CrossView cv) {
        closeWheelEdit();
        final int width = Math.min(dp(252), Math.max(dp(210), (int) (sw * 0.42f)));
        final int height = Math.min(dp(390), Math.max(dp(240), sh - dp(24)));
        final LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(round(0xF8FFFFFF, 20, 0x33FFFFFF, 0));
        shell.setPadding(dp(14), dp(12), dp(14), dp(12));
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setClickable(true);
        TextView title = label("摇杆设置", 15, 0xFF17171C, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = label("✕", 13, 0xFF6E6E7A, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(0xFFF0EEFA, 12, 0, 0));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeWheelEdit(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(dp(30), dp(30)));
        shell.addView(head);
        TextView tip = label("按住标题可拖动 · 点方向键再按设备按键", 10, 0xFF8A8A98, false);
        tip.setPadding(0, dp(4), 0, dp(8));
        shell.addView(tip);

        final TextView[] keys = new TextView[5];
        String[] dirNames = {"", "上", "下", "左", "右"};
        for (int d = 1; d <= 4; d++) {
            final int dir = d;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(4), dp(8), dp(4));
            row.setBackground(round(0xFFF3F1FB, 10, 0x22FFFFFF, 0));
            row.setClickable(true);
            row.addView(label(dirNames[d], 12, 0xFF17171C, true), new LinearLayout.LayoutParams(dp(30), -2));
            keys[d] = label(wheelDirName(item, d), 12, Ui.ACCENT, true);
            row.addView(keys[d], new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(label("选择", 11.5f, 0xFF6E6E7A, true));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { captureWheelDir(item, dir, keys[dir], cv); }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(5);
            body.addView(row, rlp);
        }

        LinearLayout rrow = new LinearLayout(this);
        rrow.setOrientation(LinearLayout.HORIZONTAL);
        rrow.setGravity(Gravity.CENTER_VERTICAL);
        rrow.setPadding(0, dp(10), 0, 0);
        rrow.addView(label("摇杆半径", 12, 0xFF17171C, true), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView rv = label(item.wheelRadiusPx() + " px", 11, Ui.ACCENT, true);
        rrow.addView(rv);
        body.addView(rrow);
        final int rmin = 60, rmax = 400;
        android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(rmax - rmin);
        sb.setProgress(Math.max(0, Math.min(rmax - rmin, item.wheelRadiusPx() - rmin)));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                int v = rmin + progress;
                rv.setText(v + " px");
                item.wheelRadius = v;
                Cfg.upsert(OverlayService.this, item);
                if (cv != null) cv.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {
                if (MapService.I != null) MapService.I.reload();
            }
        });
        body.addView(sb);
        TextView hint = label("方向键没有单独定位时，会按这个半径从圆心向四个方向移动。", 9.5f, 0xFF8A8A98, false);
        hint.setPadding(0, dp(4), 0, dp(6));
        body.addView(hint);
        TextView done = Ui.button(this, "完成", true, 40);
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeWheelEdit(); }
        });
        body.addView(done, new LinearLayout.LayoutParams(-1, dp(40)));

        ScrollView sv = Ui.scroll(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        shell.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        final WindowManager.LayoutParams p = lp(width, height, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.x = Math.max(dp(8), sw - width - dp(10));
        p.y = Math.max(dp(10), (sh - height) / 2);
        head.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int sx, sy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        sx = p.x;
                        sy = p.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        p.x = Cfg.clamp(sx + Math.round(e.getRawX() - downX), 0, Math.max(0, sw - width));
                        p.y = Cfg.clamp(sy + Math.round(e.getRawY() - downY), 0, Math.max(0, sh - height));
                        if (wheelEdit != null) safeUpdate(wheelEdit, p);
                        return true;
                    default:
                        return true;
                }
            }
        });
        try {
            wm.addView(shell, p);
            wheelEdit = shell;
            wheelEditLp = p;
        } catch (Throwable t) {
            Diag.add("摇杆设置面板打不开 " + t);
            Notif.toast(this, "摇杆设置面板打不开");
        }
    }

    private void closeWheelEdit() {
        if (wheelEdit != null) {
            remove(wheelEdit);
            wheelEdit = null;
        }
        wheelEditLp = null;
        if (wheelCapture != null) {
            if (MapService.capture == wheelCapture) MapService.capture = null;
            wheelCapture = null;
        }
    }

    private void closeCross() {
        if (cross != null) {
            remove(cross);
            cross = null;
        }
        clearRemapCapture();
        closeWheelEdit();
        closeKeyEdit();
        crossView = null;
    }

    // ---------------- 键位编辑：大小 / 连点 / 随机 / 重映 ----------------

    private void closeKeyEdit() {
        hideSizePreview();
        if (keyEdit != null) {
            remove(keyEdit);
            keyEdit = null;
        }
        keyEditLp = null;
    }

    private TextView chip(String s, boolean on, View.OnClickListener l) {
        TextView t = label(s, 11.5f, on ? 0xFFFFFFFF : 0xFF55555F, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(on ? Ui.accentGrad(this, 12) : round(0xFFF0EEFA, 12, 0, 0));
        t.setPadding(dp(10), dp(6), dp(10), dp(6));
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    private LinearLayout sliderRow(String title, final int min, final int max, int value,
                                   final String suffix, final int step,
                                   final ValueSink sink, final Runnable commit) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, 0);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label(title, 12, 0xFF17171C, true), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = label(value + suffix, 11, Ui.ACCENT, true);
        head.addView(val);
        box.addView(head);
        android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(Math.max(1, (max - min) / Math.max(1, step)));
        sb.setProgress(Math.max(0, Math.min(sb.getMax(), (value - min) / Math.max(1, step))));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                int v = min + progress * step;
                val.setText(v + suffix);
                sink.on(v);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {
                if (MapService.I != null) MapService.I.reload();
            }
        });
        box.addView(sb);
        return box;
    }

    private interface ValueSink { void on(int v); }

    /** 分区小字标注：按键功能 / 按键触发方式 / 按钮。 */
    private TextView sectionTag(String s, int topDp) {
        TextView t = label(s, 9.5f, 0xFF9A96AE, false);
        t.setPadding(dp(2), dp(topDp), 0, dp(3));
        return t;
    }

    private void openKeyEdit(final MapItem item, final Runnable onDone) {
        closeKeyEdit();
        final int width = Math.min(dp(258), Math.max(dp(216), (int) (sw * 0.44f)));
        final LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(round(0xF8FFFFFF, 20, 0x33FFFFFF, 0));
        shell.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("编辑「" + item.title() + "」", 14.5f, 0xFF17171C, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = label("✕", 13, 0xFF6E6E7A, true);
        x.setGravity(Gravity.CENTER);
        x.setBackground(round(0xFFF0EEFA, 12, 0, 0));
        x.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideSizePreview();
                closeKeyEdit();
                if (onDone != null) onDone.run();
            }
        });
        head.addView(x, new LinearLayout.LayoutParams(dp(30), dp(30)));
        shell.addView(head);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        // 按键本身（原来的「重映」）
        LinearLayout keyRow = new LinearLayout(this);
        keyRow.setOrientation(LinearLayout.HORIZONTAL);
        keyRow.setGravity(Gravity.CENTER_VERTICAL);
        keyRow.setPadding(dp(10), dp(8), dp(10), dp(8));
        keyRow.setBackground(round(0xFFF3F1FB, 12, 0, 0));
        keyRow.addView(label("按键", 12, 0xFF17171C, true), new LinearLayout.LayoutParams(0, -2, 1));
        keyRow.addView(label(item.comboText("+"), 12, Ui.ACCENT, true));
        TextView re = label("重映", 11.5f, 0xFF6E6E7A, true);
        re.setPadding(dp(10), 0, 0, 0);
        keyRow.addView(re);
        keyRow.setClickable(true);
        keyRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeKeyEdit();
                remapKey(item, onDone);
            }
        });
        LinearLayout.LayoutParams krp = new LinearLayout.LayoutParams(-1, -2);
        krp.topMargin = dp(8);
        body.addView(keyRow, krp);

        // —— 按键功能 ——
        body.addView(sectionTag("按键功能", 10));
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(modeRow);
        final String[] modes = {"点击", "按住", "连点", "拖动"};
        for (int i = 0; i < modes.length; i++) {
            final int mv = i;
            TextView c = chip(modes[i], item.mode == mv, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mv == MapItem.MODE_DRAG && item.mode != MapItem.MODE_DRAG) {
                        // 换成拖动：先关掉所有弹窗，再走一遍「起点 → 终点」，和新加拖动键一样
                        item.mode = MapItem.MODE_DRAG;
                        Cfg.upsert(OverlayService.this, item);
                        if (MapService.I != null) MapService.I.reload();
                        hideSizePreview();
                        closeKeyEdit();
                        closePanel();
                        closeSheet();
                        closeWheelEdit();
                        closeBatchEdit();
                        startPositioning(item.id, 1);
                        Notif.toast(OverlayService.this, "先拖到拖动起点");
                        return;
                    }
                    item.mode = mv;
                    if (mv == MapItem.MODE_REPEAT && item.repeatMs < 35) item.repeatMs = 90;
                    Cfg.upsert(OverlayService.this, item);
                    if (MapService.I != null) MapService.I.reload();
                    openKeyEdit(item, onDone);      // 参数跟着模式出现/隐藏
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dp(5);
            modeRow.addView(c, cp);
        }
        if (item.mode == MapItem.MODE_REPEAT) {
            body.addView(sliderRow("连点频率", 35, 400, item.repeatMs, " ms", 5, new ValueSink() {
                @Override public void on(int v) { item.repeatMs = v; }
            }, new Runnable() {
                @Override public void run() {
                    Cfg.upsert(OverlayService.this, item);
                    if (MapService.I != null) MapService.I.reload();
                }
            }));
        }

        // —— 按键触发方式 ——
        body.addView(sectionTag("按键触发方式", 12));
        LinearLayout trigRow = new LinearLayout(this);
        trigRow.setOrientation(LinearLayout.HORIZONTAL);
        trigRow.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(trigRow);
        TextView tapTrig = chip("按下就触发", item.trigHold <= 0, new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.trigHold = 0;
                Cfg.upsert(OverlayService.this, item);
                if (MapService.I != null) MapService.I.reload();
                openKeyEdit(item, onDone);
            }
        });
        trigRow.addView(tapTrig, new LinearLayout.LayoutParams(-2, -2));
        TextView holdTrig = chip("长按才触发", item.trigHold > 0, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (item.trigHold <= 0) item.trigHold = 300;
                Cfg.upsert(OverlayService.this, item);
                if (MapService.I != null) MapService.I.reload();
                openKeyEdit(item, onDone);
            }
        });
        LinearLayout.LayoutParams htp = new LinearLayout.LayoutParams(-2, -2);
        htp.leftMargin = dp(5);
        trigRow.addView(holdTrig, htp);
        if (item.trigHold > 0) {
            body.addView(sliderRow("触发时长", 100, 1200, item.trigHold, " ms", 50, new ValueSink() {
                @Override public void on(int v) { item.trigHold = v; }
            }, new Runnable() {
                @Override public void run() {
                    Cfg.upsert(OverlayService.this, item);
                    if (MapService.I != null) MapService.I.reload();
                }
            }));
        }
        if (item.mode == MapItem.MODE_DRAG) {
            body.addView(sliderRow("拖动时长", 80, 1200, item.dragMs, " ms", 20, new ValueSink() {
                @Override public void on(int v) { item.dragMs = v; }
            }, new Runnable() {
                @Override public void run() {
                    Cfg.upsert(OverlayService.this, item);
                    if (MapService.I != null) MapService.I.reload();
                }
            }));
            body.addView(sliderRow("拖动延迟", 0, 2000, item.dragDelay, " ms", 50, new ValueSink() {
                @Override public void on(int v) { item.dragDelay = v; }
            }, new Runnable() {
                @Override public void run() {
                    Cfg.upsert(OverlayService.this, item);
                    if (MapService.I != null) MapService.I.reload();
                }
            }));
        }

        // —— 按钮 ——
        body.addView(sectionTag("按钮", 12));
        body.addView(sliderRow("按钮大小", 0, 200, item.size, " px", 5, new ValueSink() {
            @Override public void on(int v) {
                item.size = v;
                // 拖的时候在屏幕上画个圈，和别的按钮压上了就变红
                showSizePreview(item, v);
            }
        }, new Runnable() {
            @Override public void run() {
                hideSizePreview();
                Cfg.upsert(OverlayService.this, item);
                if (MapService.I != null) MapService.I.reload();
                refreshMarkers();
            }
        }));

        final LinearLayout jitRow = new LinearLayout(this);
        jitRow.setOrientation(LinearLayout.HORIZONTAL);
        jitRow.setGravity(Gravity.CENTER_VERTICAL);
        jitRow.setPadding(0, dp(10), 0, 0);
        LinearLayout jitCol = new LinearLayout(this);
        jitCol.setOrientation(LinearLayout.VERTICAL);
        jitCol.addView(label("按钮区域内随机点击", 12, 0xFF17171C, true));
        final TextView jitSub = label(item.jitter != 0
                ? "范围内随机落点，跟着按钮大小走" : "固定扎在按钮中心", 10, 0xFF8A8A98, false);
        jitSub.setPadding(0, dp(2), 0, 0);
        jitCol.addView(jitSub);
        jitRow.addView(jitCol, new LinearLayout.LayoutParams(0, -2, 1));
        final android.widget.Switch jitSw = new android.widget.Switch(this);
        Ui.tintSwitch(jitSw);
        jitSw.setChecked(item.jitter != 0);
        jitSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                // -1 = 区域内随机（半径跟着按钮大小走）；0 = 关
                item.jitter = on ? -1 : 0;
                jitSub.setText(on ? "范围内随机落点，跟着按钮大小走" : "固定扎在按钮中心");
                Cfg.upsert(OverlayService.this, item);
                if (MapService.I != null) MapService.I.reload();
            }
        });
        jitRow.addView(jitSw);
        jitRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { jitSw.setChecked(!jitSw.isChecked()); }
        });
        body.addView(jitRow);

        TextView done = Ui.button(this, "完成", true, 40);
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideSizePreview();
                closeKeyEdit();
                if (onDone != null) onDone.run();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(40));
        dlp.topMargin = dp(12);
        body.addView(done, dlp);

        LimitScrollView sv = new LimitScrollView(this);
        sv.maxHeight = Math.max(dp(200), sh - dp(24) - dp(72));
        sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        shell.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        final WindowManager.LayoutParams p = lp(width, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        pageGeometry(p, width);
        // 按住标题栏就能把整个弹窗拖走，免得挡住要调的那个键
        head.setOnTouchListener(new View.OnTouchListener() {
            private float dx, dy;
            private int sx, sy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX();
                        dy = e.getRawY();
                        sx = p.x;
                        sy = p.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (keyEdit == null || keyEditLp == null) return true;
                        keyEditLp.x = Cfg.clamp(sx + Math.round(e.getRawX() - dx),
                                -width / 2, Math.max(dp(8), sw - width / 2));
                        keyEditLp.y = Cfg.clamp(sy + Math.round(e.getRawY() - dy),
                                0, Math.max(dp(8), sh - dp(80)));
                        try { wm.updateViewLayout(keyEdit, keyEditLp); } catch (Throwable ignored) {}
                        return true;
                    default:
                        return true;
                }
            }
        });
        try {
            wm.addView(shell, p);
            keyEdit = shell;
            keyEditLp = p;
            slideInPage(shell, p);
        } catch (Throwable t) {
            Diag.add("键位编辑面板打不开 " + t);
            Notif.toast(this, "键位编辑面板打不开");
        }
    }

    // ---------- 按钮大小预览圈 ----------

    private int keyRadiusPx(MapItem m) {
        return m.size > 0 ? Math.max(dp(10), m.size) : dp(18);
    }

    private void showSizePreview(MapItem item, int size) {
        if (item.x < 0 || item.y < 0) return;
        final int r = size > 0 ? Math.max(dp(10), size) : dp(18);
        final int cx = item.x + Cfg.offsetX(this) + item.ox;
        final int cy = item.y + Cfg.offsetY(this) + item.oy;
        boolean hit = false;
        for (MapItem o : Cfg.items(this)) {
            if (o.id == item.id) continue;
            if (o.kind != MapItem.KIND_KEY) continue;
            if (!o.positioned()) continue;
            int ox = o.x + Cfg.offsetX(this) + o.ox;
            int oy = o.y + Cfg.offsetY(this) + o.oy;
            if (Math.hypot(ox - cx, oy - cy) < r + keyRadiusPx(o)) {
                hit = true;
                break;
            }
        }
        final int pad = dp(4);
        final boolean red = hit;
        SizeCircleView v;
        if (sizePreview instanceof SizeCircleView) {
            v = (SizeCircleView) sizePreview;
        } else {
            hideSizePreview();
            v = new SizeCircleView(this);
            sizePreview = v;
        }
        v.red = red;
        v.r = r;
        final WindowManager.LayoutParams p = sizePreviewLp != null ? sizePreviewLp
                : lp(1, 1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.width = r * 2 + pad * 2;
        p.height = r * 2 + pad * 2;
        p.x = Math.max(-r, cx - r - pad);
        p.y = Math.max(-r, cy - r - pad);
        try {
            if (sizePreviewLp == null) {
                sizePreviewLp = p;
                wm.addView(sizePreview, p);
            } else {
                wm.updateViewLayout(sizePreview, p);
            }
            v.invalidate();
        } catch (Throwable t) {
            Diag.add("大小预览失败 " + t);
        }
    }

    private void hideSizePreview() {
        if (sizePreview != null) {
            remove(sizePreview);
            sizePreview = null;
        }
        sizePreviewLp = null;
    }

    // ---------------- 宏：二级列表 / 三级编辑 / 录制 ----------------

    private static final int REC_ID = -70;

    private void closeMacroPanel() {
        macroPageShown = false;
        macroKeyValView = null;
        if (macroRoot != null) {
            remove(macroRoot);
            macroRoot = null;
        }
        macroLp = null;
    }

    /** 应用页点「宏」也走这里：直接把宏面板开在当前面板的位置上。 */
    public void openMacroFor(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            Notif.toast(this, "先选一个应用");
            return;
        }
        closeSheet();
        closeKeyEdit();
        closeBatchEdit();
        openMacroPanel(pkg);
    }

    private void openMacroPanel(String pkg) {
        macroPkg = pkg == null ? "" : pkg;
        macroEditId = 0;
        macroPageShown = false;    // 从面板进来才播一次滑入
        buildMacroPanel();
    }

    private void buildMacroPanel() {
        closeMacroPanel();
        if (macroPkg.length() == 0 || macroPkg.equals(getPackageName())) {
            Notif.toast(this, "先进入要加宏的应用");
            return;
        }
        final int width = pgW > 0 ? pgW
                : (panelLp != null && panelLp.width > 0 ? panelLp.width
                : Math.min(dp(268), Math.max(dp(220), (int) (sw * 0.46f))));
        final LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(round(0xF8FFFFFF, 22, 0x33FFFFFF, 0));
        shell.setPadding(dp(14), dp(12), dp(14), dp(12));
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Ico recIco = new Ico(this, Ico.REC).color(0xFF3F6FE0);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(19), dp(19));
        ilp.rightMargin = dp(7);
        head.addView(recIco, ilp);
        TextView title = label(macroEditId == 0 ? "宏" : "编辑宏", 15, 0xFF17171C, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (macroEditId != 0) {
            TextView back = label("←", 14, 0xFF6E6E7A, true);
            back.setGravity(Gravity.CENTER);
            back.setBackground(round(0xFFF0EEFA, 12, 0, 0));
            back.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { macroEditId = 0; buildMacroPanel(); }
            });
            head.addView(back, new LinearLayout.LayoutParams(dp(30), dp(30)));
        }
        TextView x = label("✕", 13, 0xFF6E6E7A, true);
        x.setGravity(Gravity.CENTER);
        x.setBackground(round(0xFFF0EEFA, 12, 0, 0));
        x.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeMacroPanel(); }
        });
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(30), dp(30));
        xlp.leftMargin = dp(6);
        head.addView(x, xlp);
        shell.addView(head);

        if (macroEditId == 0) buildMacroList(body);
        else buildMacroEdit(body);

        // 和一级面板一样大：内容区吃掉剩下的高度，底部固定一条「录制宏」，底下不会再留一大片白
        LimitScrollView sv = new LimitScrollView(this);
        sv.maxHeight = Math.max(dp(200), sh - dp(24) - dp(72));
        sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        shell.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        if (macroEditId == 0) {
            LinearLayout bottomBar = new LinearLayout(this);
            bottomBar.setOrientation(LinearLayout.HORIZONTAL);
            bottomBar.setPadding(0, dp(8), 0, 0);
            TextView add = Ui.button(this, "＋ 录制宏", true, 44);
            add.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { startMacroRecord(macroPkg, 0); }
            });
            bottomBar.addView(add, new LinearLayout.LayoutParams(-1, dp(44)));
            shell.addView(bottomBar, new LinearLayout.LayoutParams(-1, -2));
        }

        final WindowManager.LayoutParams p = lp(width, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        pageGeometry(p, width);
        try {
            wm.addView(shell, p);
            macroRoot = shell;
            macroLp = p;
            if (!macroPageShown) {          // 内容刷新时原地重画，别每次都从右边滑一下
                macroPageShown = true;
                slideInPage(shell, p);
            }
        } catch (Throwable t) {
            Diag.add("宏面板打不开 " + t);
            Notif.toast(this, "宏面板打不开");
        }
    }

    private void macroRowWrap(LinearLayout body, String title, String sub, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(10), dp(9));
        row.setBackground(round(0xFFF3F1FB, 12, 0, 0));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(label(title, 13, 0xFF17171C, true));
        TextView s = label(sub, 10, 0xFF8A8A98, false);
        s.setPadding(0, dp(2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        if (l != null) {
            row.setClickable(true);
            row.setOnClickListener(l);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        body.addView(row, lp);
    }

    private void buildMacroList(LinearLayout body) {
        List<Macros.Macro> list = Macros.list(this, macroPkg);
        if (list.isEmpty()) {
            LinearLayout emptyBox = new LinearLayout(this);
            emptyBox.setOrientation(LinearLayout.VERTICAL);
            emptyBox.setGravity(Gravity.CENTER);
            TextView empty = label("未录制操作", 12, 0xFF8A8A98, true);
            empty.setGravity(Gravity.CENTER);
            emptyBox.addView(empty);
            TextView tip = label("点下面的「录制宏」，在游戏里按几下就会记下来", 10, 0xFFB4B0C4, false);
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(0, dp(6), 0, 0);
            emptyBox.addView(tip);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, dp(110));
            body.addView(emptyBox, elp);
        }
        for (final Macros.Macro m : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(8), dp(8));
            row.setBackground(round(0xFFF3F1FB, 12, 0, 0));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(label(m.name == null || m.name.length() == 0 ? "未命名" : m.name,
                    13, 0xFF17171C, true));
            TextView sub = label(m.sub(), 10, 0xFF8A8A98, false);
            sub.setPadding(0, dp(2), 0, 0);
            col.addView(sub);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
            Switch sw = new Switch(this);
            Ui.tintSwitch(sw);
            sw.setChecked(m.on);
            sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                    m.on = checked;
                    Macros.upsert(OverlayService.this, macroPkg, m);
                }
            });
            row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    macroEditId = m.id;
                    buildMacroPanel();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(6);
            body.addView(row, lp);
        }
    }

    private void buildMacroEdit(LinearLayout body) {
        final Macros.Macro m = Macros.byId(this, macroPkg, macroEditId);
        if (m == null) {
            macroEditId = 0;
            buildMacroPanel();
            return;
        }
        // 顶部两颗并排按钮：重新录制 / 预览指令
        LinearLayout tops = new LinearLayout(this);
        tops.setOrientation(LinearLayout.HORIZONTAL);
        TextView re = Ui.button(this, "重新录制", false, 40);
        re.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startMacroRecord(macroPkg, m.id); }
        });
        TextView pv = Ui.button(this, "预览指令", false, 40);
        pv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MapService.I != null) MapService.I.playMacro(m);
            }
        });
        tops.addView(re, new LinearLayout.LayoutParams(0, dp(40), 1));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(40), 1);
        plp.leftMargin = dp(8);
        tops.addView(pv, plp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(2);
        body.addView(tops, tlp);

        // 指令名称 + 右侧「编辑」
        LinearLayout nameCard = macroCard();
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.addView(label("指令名称", 13, 0xFF17171C, true));
        TextView nameVal = label(m.name == null || m.name.length() == 0 ? "未命名" : m.name,
                10, 0xFF8A8A98, false);
        nameVal.setPadding(0, dp(2), 0, 0);
        nameCol.addView(nameVal);
        nameRow.addView(nameCol, new LinearLayout.LayoutParams(0, -2, 1));
        TextView edit = label("编辑", 12, Ui.ACCENT, true);
        edit.setPadding(dp(10), dp(6), dp(2), dp(6));
        edit.setClickable(true);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                KfDialog.input(OverlayService.this, true, "指令名称",
                        m.name == null ? "" : m.name, "给这个宏起个名字", "保存",
                        new KfDialog.InputAction() {
                            @Override public void onText(String text) {
                                if (text != null && text.length() > 0) m.name = text;
                                Macros.upsert(OverlayService.this, macroPkg, m);
                                nameVal.setText(m.name);
                            }
                        });
            }
        });
        nameRow.addView(edit);
        nameCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                KfDialog.input(OverlayService.this, true, "指令名称",
                        m.name == null ? "" : m.name, "给这个宏起个名字", "保存",
                        new KfDialog.InputAction() {
                            @Override public void onText(String text) {
                                if (text != null && text.length() > 0) m.name = text;
                                Macros.upsert(OverlayService.this, macroPkg, m);
                                nameVal.setText(m.name);
                            }
                        });
            }
        });
        nameCard.addView(nameRow);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.topMargin = dp(8);
        body.addView(nameCard, nlp);

        TextView setTag = Ui.section(this, "按键设置");
        setTag.setPadding(dp(2), 0, 0, 0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-2, -2);
        stlp.topMargin = dp(9);       // section 默认 20dp，这里跟上面那张卡贴紧
        stlp.bottomMargin = dp(4);
        body.addView(setTag, stlp);

        // 按键设置：执行次数（点开数值弹窗）+ 执行速率（滑杆）
        LinearLayout setCard = macroCard();
        LinearLayout timesRow = new LinearLayout(this);
        timesRow.setOrientation(LinearLayout.HORIZONTAL);
        timesRow.setGravity(Gravity.CENTER_VERTICAL);
        timesRow.setPadding(0, dp(2), 0, dp(2));
        timesRow.setClickable(true);
        timesRow.addView(label("执行次数", 13, 0xFF17171C, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        final TextView timesVal = label(m.times + " 次", 12, 0xFF6E6E7A, false);
        timesVal.setPadding(0, 0, dp(4), 0);
        timesRow.addView(timesVal);
        timesRow.addView(label("›", 15, 0xFFB6B4C6, true));
        timesRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                KfDialog.number(OverlayService.this, true, "执行次数", "请输入 1~999 内的整数",
                        m.times, 1, 999, new KfDialog.IntAction() {
                            @Override public void onValue(int v) {
                                m.times = v;
                                Macros.upsert(OverlayService.this, macroPkg, m);
                                timesVal.setText(v + " 次");
                            }
                        });
            }
        });
        setCard.addView(timesRow);

        View line = new View(this);
        line.setBackgroundColor(0x14000000);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f)));
        llp.topMargin = dp(8);
        llp.bottomMargin = dp(6);
        setCard.addView(line, llp);

        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.CENTER_VERTICAL);
        speedRow.addView(label("执行速率", 13, 0xFF17171C, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        final TextView speedVal = label(speedText(m.speed), 12, 0xFF6E6E7A, false);
        speedRow.addView(speedVal);
        setCard.addView(speedRow);

        SeekBar speed = Ui.slider(this);
        speed.setMax(250);
        speed.setProgress(Math.max(0, Math.min(250, m.speed - 50)));
        speed.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        speed.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        try {
            speed.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(0xFFE4E1F2));
        } catch (Throwable ignored) {
        }
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                m.speed = 50 + progress;
                speedVal.setText(speedText(m.speed));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                Macros.upsert(OverlayService.this, macroPkg, m);
            }
        });
        setCard.addView(speed, new LinearLayout.LayoutParams(-1, dp(34)));
        body.addView(setCard, new LinearLayout.LayoutParams(-1, -2));

        // 触发按键：按下这个键就在游戏里跑一遍
        LinearLayout keyCard = macroCard();
        LinearLayout keyRow = new LinearLayout(this);
        keyRow.setOrientation(LinearLayout.HORIZONTAL);
        keyRow.setGravity(Gravity.CENTER_VERTICAL);
        keyRow.setClickable(true);
        LinearLayout keyCol = new LinearLayout(this);
        keyCol.setOrientation(LinearLayout.VERTICAL);
        keyCol.addView(label("触发按键", 13, 0xFF17171C, true));
        TextView keyVal = label(m.key < 0 ? "未绑定（点一下选个键）" : Keys.name(m.key),
                10, 0xFF8A8A98, false);
        macroKeyValView = keyVal;
        keyVal.setPadding(0, dp(2), 0, 0);
        keyCol.addView(keyVal);
        keyRow.addView(keyCol, new LinearLayout.LayoutParams(0, -2, 1));
        keyRow.addView(label("›", 15, 0xFFB6B4C6, true));
        keyRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { captureMacroKey(m); }
        });
        keyCard.addView(keyRow);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, -2);
        klp.topMargin = dp(6);
        body.addView(keyCard, klp);

        // 底部：删除 / 保存
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        TextView del = Ui.button(this, "删除", false, 44);
        del.setTextColor(Ui.RED);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                KfDialog.message(OverlayService.this, true, "删除宏",
                        "确定删除「" + (m.name == null || m.name.length() == 0 ? "未命名" : m.name) + "」？",
                        "删除", new KfDialog.Action() {
                            @Override public void run() {
                                Macros.remove(OverlayService.this, macroPkg, m.id);
                                macroEditId = 0;
                                buildMacroPanel();
                                Notif.toast(OverlayService.this, "已删除");
                            }
                        }, "取消", null);
            }
        });
        TextView save = Ui.button(this, "保存", true, 44);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Macros.upsert(OverlayService.this, macroPkg, m);
                macroEditId = 0;
                buildMacroPanel();
                Notif.toast(OverlayService.this, "已保存");
            }
        });
        bottom.addView(del, new LinearLayout.LayoutParams(0, dp(44), 1));
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(0, dp(44), 1);
        slp2.leftMargin = dp(8);
        bottom.addView(save, slp2);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(12);
        body.addView(bottom, blp);
    }

    /** 宏二级页里的一张白卡片。 */
    private LinearLayout macroCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(11), dp(9), dp(10), dp(9));
        card.setBackground(round(0xFFF3F1FB, 12, 0, 0));
        return card;
    }

    private String speedText(int speed) {
        return String.format("%.1f倍", speed / 100f);
    }

    private MapService.KeyCapture macroKeyCapture;
    private boolean macroPageShown;
    private TextView macroKeyValView;

    private void captureMacroKey(final Macros.Macro m) {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        clearMacroKeyCapture();
        MapService.KeyCapture cap = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                h.post(new Runnable() {
                    @Override public void run() {
                        if (code == KeyEvent.KEYCODE_BACK) {
                            clearMacroKeyCapture();
                            Notif.toast(OverlayService.this, "已取消");
                            return;
                        }
                        m.key = code;
                        Macros.upsert(OverlayService.this, macroPkg, m);
                        macroKeyCapture = null;
                        Notif.toast(OverlayService.this, "执行键：" + Keys.name(code));
                        // 只把这一行的字换掉，别关窗重建（重建会重新播一遍滑入）
                        if (macroKeyValView != null) {
                            macroKeyValView.setText(Keys.name(code));
                        } else {
                            buildMacroPanel();
                        }
                    }
                });
            }
        };
        macroKeyCapture = cap;
        MapService.capture = cap;
        Notif.toast(this, "按一个键来执行这个宏（返回键取消）");
    }

    private void clearMacroKeyCapture() {
        if (macroKeyCapture != null) {
            if (MapService.capture == macroKeyCapture) MapService.capture = null;
            macroKeyCapture = null;
        }
    }

    /**
     * 录制：不再用全屏可触摸层拦屏幕——那样游戏收不到触摸，人也看不见动作。
     * 现在只挂一个小工具条，靠按键事件录制：每按一个已定位的键，正常注入给游戏（看得见），
     * 同时把这一步记下来。所以「录到的」和你「看到的」永远一致。
     */
    private void startMacroRecord(final String pkg, final int editId) {
        closeMacroPanel();
        closePanel();
        closeSheet();
        closeKeyEdit();
        closeWheelEdit();
        closeBatchEdit();
        clearMarkers();
        clearJoysticks();
        synchronized (recLock) {
            recSteps.clear();
            recPendingStep = -1;
            recPendingCode = -1;
            recPendingDown = 0;
            recPending.clear();
            recPendingAt.clear();
        }
        recStartAt = 0;
        recLastEnd = 0;
        recPkg = pkg == null ? "" : pkg;
        recEditId = editId;
        // 偏移量在这里读一次就够，录制过程中不再碰配置
        recOffX = Cfg.offsetX(this);
        recOffY = Cfg.offsetY(this);
        startRecConsumer();

        MapService.recMiss = 0;
        MapService.recEaten = 0;
        MapService.macroHook = new MapService.MacroHook() {
            @Override public void onKeyRecorded(MapItem it, int code, int d, int x, int y,
                                                int sx, int sy, long downAt, long upAt,
                                                boolean down) {
                handleRecordKey(it, code, d, x, y, sx, sy, downAt, upAt, down);
            }
        };
        buildRecBar();
        Notif.toast(this, "按下按键开始录制；按的每一步都会同步注入到游戏里");
        Diag.add("开始录制宏（按键录制 · 异步队列）");
    }

    private void startRecConsumer() {
        stopRecConsumer();          // 万一上一轮没收拾干净
        recQ.clear();
        recEnq = 0;
        recTaken = 0;
        recOfferFail = 0;
        recExCount = 0;
        recDefDur = 0;
        recDropped = 0;
        recUiPostAt = 0;
        recStop = false;
        Thread t = new Thread(new Runnable() {
            @Override public void run() { recLoop(); }
        }, "kf-rec");
        t.setDaemon(true);
        recThread = t;
        t.start();
    }

    /**
     * 输入回调侧：只做「读事件 → 打时间戳 → 入队 → 立即返回」。
     * 注入手势由 MapService 紧接着发出，这里但凡多做一点事，都会表现成「慢一拍」。
     */
    private void handleRecordKey(final MapItem it, final int code, final int dir,
                                 int x, int y, int sx, int sy,
                                 long downAt, long upAt, boolean down) {
        // 只要「按在哪儿」是明确的就录：普通键、滑动键、轮盘/摇杆/视野方向键都算
        if (!down && it == null) return;
        RecEvent ev = new RecEvent();
        ev.it = it;
        ev.code = code;
        ev.dir = dir;
        ev.down = down;
        ev.t = down ? downAt : upAt;
        if (ev.t <= 0) ev.t = android.os.SystemClock.uptimeMillis();
        if (down) {
            ev.swipe = (sx != 0 || sy != 0) || (it != null && it.isSwipe());
            ev.x = x;
            ev.y = y;
            ev.sx = sx;
            ev.sy = sy;
        }
        recEnq++;
        if (!recQ.offer(ev)) {          // 无界队列不会满；真满了必须记下来，别静默丢
            recOfferFail++;
            if (recOfferFail == 1) Diag.add("录制队列 offer 失败（第 1 次）");
        }
    }

    /** 消费线程：把事件变成步骤。绝对时间戳，回放时再算等待时长。 */
    private void recLoop() {
        while (true) {
            recBuf.clear();
            try {
                RecEvent first = recQ.poll(40, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (first != null) recBuf.add(first);
            } catch (InterruptedException e) {
                break;
            }
            if (recBuf.isEmpty()) {
                if (recStop) break;
                continue;
            }
            recQ.drainTo(recBuf);      // 一次把积压全取走：原来一次只取 1 个，快速连按必积压
            for (int i = 0, n = recBuf.size(); i < n; i++) {
                recTaken++;
                try {
                    applyRec(recBuf.get(i));
                } catch (Throwable t) {
                    recExCount++;      // 消费线程绝不能因为一次异常就静默死掉
                    Diag.add("录制消费异常：" + t);
                }
            }
            // UI 更新节流：最多每 120ms 刷一次字，别让主线程一直重排
            long now = android.os.SystemClock.uptimeMillis();
            if (now - recUiPostAt >= 120) {
                recUiPostAt = now;
                h.post(recUiRefresh);
            }
        }
        h.post(recUiRefresh);
    }

    /** 只在消费线程里跑：按下即建步，抬手只补按住时长（按 keyCode 配对，多键同按不错配）。 */
    private void applyRec(RecEvent ev) {
        synchronized (recLock) {
            if (ev.down) {
                if (recStartAt == 0) recStartAt = ev.t;
                Macros.Step st = new Macros.Step();
                long prevEnd = recLastEnd == 0 ? ev.t : recLastEnd;
                st.gap = (int) Math.max(0, Math.min(3000, ev.t - prevEnd));
                if (ev.swipe || ev.dir > 0) {
                    int sx = ev.sx, sy = ev.sy, ex = ev.x, ey = ev.y;
                    if (sx == 0 && sy == 0) {           // 没给起点就退一小段，保证是「滑动」
                        if (ev.dir == 1) { sx = ex; sy = ey + 120; }
                        else if (ev.dir == 2) { sx = ex; sy = ey - 120; }
                        else if (ev.dir == 3) { sx = ex + 120; sy = ey; }
                        else { sx = ex - 120; sy = ey; }
                    }
                    st.type = Macros.STEP_SWIPE;
                    st.x = sx;
                    st.y = sy;
                    st.x2 = ex;
                    st.y2 = ey;
                    st.dur = 140;
                } else {
                    st.type = Macros.STEP_TAP;
                    st.x = ev.x;
                    st.y = ev.y;
                    st.dur = 32;
                }
                recSteps.add(st);
                int idx = recSteps.size() - 1;
                recPending.put(ev.code, idx);
                recPendingAt.put(ev.code, ev.t);
                recPendingStep = idx;
                recPendingCode = ev.code;
                recPendingDown = ev.t;
                recLastEnd = ev.t;
                recLastKeyName = ev.it != null ? ev.it.title()
                        : (ev.dir > 0 ? "方向" + ev.dir : "按键 " + ev.code);
                return;
            }
            Integer idxObj = recPending.remove(ev.code);
            Long atObj = recPendingAt.remove(ev.code);
            if (idxObj == null) return;     // 抬手没配对：按下那步已经在了，不丢
            int idx = idxObj;
            long from = atObj == null ? ev.t : atObj;
            int dur = (int) Math.max(28, Math.min(2000, ev.t - from));
            if (idx >= 0 && idx < recSteps.size()) {
                Macros.Step st = recSteps.get(idx);
                st.dur = st.type == Macros.STEP_SWIPE ? Math.max(120, dur) : dur;
            }
            recLastEnd = ev.t;
            if (recPendingCode == ev.code) {
                recPendingStep = -1;
                recPendingCode = -1;
            }
        }
    }

    /** 收尾：停钩子 → 排空队列 → 合并最后一步 → 记录入队/写出计数。 */
    private void stopRecConsumer() {
        MapService.macroHook = null;
        recStop = true;
        Thread t = recThread;
        recThread = null;
        if (t != null) {
            try {
                t.join(500);         // 消费线程退出前会把队列排空
            } catch (InterruptedException ignored) {
            }
        }
        long waitUntil = android.os.SystemClock.uptimeMillis() + 2000;   // 极端情况最多再等 2s
        RecEvent left;
        while (true) {
            while ((left = recQ.poll()) != null) {   // 保险：join 超时也别丢
                recTaken++;
                try {
                    applyRec(left);
                } catch (Throwable ex) {
                    recExCount++;
                }
            }
            synchronized (recLock) {
                if (recPending.isEmpty()) break;
            }
            if (android.os.SystemClock.uptimeMillis() > waitUntil) break;
            try {
                Thread.sleep(10);
            } catch (InterruptedException ignored) {
                break;
            }
        }
        synchronized (recLock) {
            // 没等到抬手的那些步：按默认按住时长收尾，并单独计数（这就是抬手丢失率）
            for (java.util.Map.Entry<Integer, Integer> e : recPending.entrySet()) {
                int idx = e.getValue();
                if (idx >= 0 && idx < recSteps.size()) {
                    Macros.Step st = recSteps.get(idx);
                    if (st.dur <= 0) st.dur = 32;
                    if (st.dur <= 32) recDefDur++;
                }
            }
            recDropped = recPending.size();
            recPending.clear();
            recPendingAt.clear();
            recPendingStep = -1;
            recPendingCode = -1;
            Diag.add("录制收尾：入队 " + recEnq + " / 消费 " + recTaken
                    + " / 步数 " + recSteps.size());
            Diag.add("录制诊断：offer失败 " + recOfferFail + " · 消费异常 " + recExCount
                    + " · 默认时长收尾 " + recDefDur + " · 未等到抬手 " + recDropped
                    + " · 未映射按键 " + MapService.recMiss
                    + " · 被热键/宏/组合吃掉 " + MapService.recEaten);
        }
        h.removeCallbacks(recUiRefresh);
    }

    /** 顶部那一条：没录时只有「取消」，录起来之后才有步数、计时和「完成」。只建一次，后面改字。 */
    private void buildRecBar() {
        if (recBar != null) {
            refreshRecBar();
            return;
        }
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(round(0xE6151520, 22, 0x33FFFFFF, 0));
        bar.setPadding(dp(12), dp(7), dp(7), dp(7));
        bar.setClickable(true);
        bar.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent ev) { return true; }
        });
        recTimeText = label("按下按键开始录制", 12, 0xFFFFFFFF, true);
        bar.addView(recTimeText);
        recCountText = label("", 11, 0xFFC9C6DC, false);
        recCountText.setPadding(dp(8), 0, dp(8), 0);
        bar.addView(recCountText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancel = label("取消", 12, 0xFFE4E1F2, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0x24FFFFFF, 16, 0, 0));
        cancel.setPadding(dp(12), 0, dp(12), 0);
        cancel.setClickable(true);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeRecorder(); }
        });
        bar.addView(cancel, new LinearLayout.LayoutParams(-2, dp(32)));
        recDoneBtn = label("完成", 13, 0xFFFFFFFF, true);
        recDoneBtn.setGravity(Gravity.CENTER);
        recDoneBtn.setBackground(Ui.accentGrad(this, 16));
        recDoneBtn.setPadding(dp(14), 0, dp(14), 0);
        recDoneBtn.setClickable(true);
        recDoneBtn.setVisibility(View.GONE);
        recDoneBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finishMacroRecord(recPkg, recEditId); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, dp(32));
        slp.leftMargin = dp(8);
        bar.addView(recDoneBtn, slp);

        recBar = bar;
        WindowManager.LayoutParams p = lp(WindowManager.LayoutParams.WRAP_CONTENT, dp(46),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        // 横屏游戏顶栏那一条：水平居中、离顶边一点，别贴左上角
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(14);
        try {
            wm.addView(recBar, p);
            recBarLp = p;
        } catch (Throwable t) {
            recBar = null;
            Diag.add("录制条打不开 " + t);
        }
        refreshRecBar();
        if (recTick != null) h.removeCallbacks(recTick);
        recTick = new Runnable() {
            @Override public void run() {
                if (recBar == null) return;
                if (recStartAt > 0) refreshRecBar();
                h.postDelayed(this, 500);
            }
        };
        h.postDelayed(recTick, 500);
    }

    /** 只改字，不动窗口，避免每秒闪一下。 */
    private void refreshRecBar() {
        if (recBar == null || recTimeText == null) return;
        if (recStartAt > 0) {
            long s = (android.os.SystemClock.uptimeMillis() - recStartAt) / 1000;
            recTimeText.setText("● 录制中 " + String.format("%02d:%02d", s / 60, s % 60));
        } else {
            recTimeText.setText("按下按键开始录制");
        }
        String tail;
        int n;
        synchronized (recLock) {
            n = recSteps.size();
            tail = n == 0 ? (recLastKeyName.length() == 0 ? "" : recLastKeyName)
                    : (n + " 步" + (recLastKeyName.length() == 0 ? "" : " · " + recLastKeyName));
        }
        recCountText.setText(tail);
        if (recDoneBtn != null) {
            recDoneBtn.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        }
    }

    private void closeRecorder() {
        if (recTick != null) h.removeCallbacks(recTick);
        recTick = null;
        stopRecConsumer();
        recStartAt = 0;
        recLastEnd = 0;
        if (recBar != null) {
            remove(recBar);
            recBar = null;
        }
        recBarLp = null;
        recTimeText = null;
        recCountText = null;
        recDoneBtn = null;
        refreshMarkers();
    }

    private void finishMacroRecord(final String pkg, final int editId) {
        // 先停钩子并把队列排空，再取快照，保证最后一步和合并中的步骤都写进去
        if (recTick != null) h.removeCallbacks(recTick);
        recTick = null;
        stopRecConsumer();
        final List<Macros.Step> steps;
        synchronized (recLock) {
            steps = new ArrayList<>(recSteps);
            recSteps.clear();
        }
        closeRecorder();
        if (steps.isEmpty()) {
            Notif.toast(this, "什么都没录到");
            return;
        }
        if (editId > 0) {
            Macros.Macro m = Macros.byId(this, pkg, editId);
            if (m != null) {
                m.steps = steps;
                Macros.upsert(this, pkg, m);
                Notif.toast(this, "已更新「" + m.name + "」· " + steps.size() + " 步");
            }
            macroEditId = editId;
            buildMacroPanel();
            return;
        }
        KfDialog.input(this, true, "指令名称", "宏 " + (Macros.list(this, pkg).size() + 1),
                "给这个宏起个名字", "保存", new KfDialog.InputAction() {
                    @Override public void onText(String text) {
                        Macros.Macro m = new Macros.Macro();
                        m.id = Macros.nextId(OverlayService.this, pkg);
                        m.name = (text == null || text.length() == 0) ? "未命名" : text;
                        m.steps = steps;
                        m.layout = Cfg.activeLayout(OverlayService.this, pkg);
                        Macros.upsert(OverlayService.this, pkg, m);
                        Notif.toast(OverlayService.this, "已保存 · " + steps.size() + " 步，记得绑一个执行键");
                        macroEditId = m.id;
                        buildMacroPanel();
                    }
                });
    }

    // ---------- 按键捕获 / 新键位 ----------

    private void startWheel() {
        String fg = MapService.fgStatic();
        MapItem wheel = null;
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_WHEEL && (fg == null || fg.length() == 0 || m.matches(fg))) {
                wheel = m;
                break;
            }
        }
        if (wheel == null) {
            wheel = new MapItem();
            wheel.id = Cfg.nextId(this);
            wheel.kind = MapItem.KIND_WHEEL;
            wheel.keyCode = -1;
            wheel.mode = MapItem.MODE_HOLD;
            if (fg != null && fg.length() > 0 && !fg.equals(getPackageName())) {
                wheel.pkgs = fg;
                wheel.layout = Cfg.activeLayout(OverlayService.this, fg);
            }
            Cfg.upsert(this, wheel);
            if (MapService.I != null) MapService.I.reload();
        }
        closePanel();
        startPositioning(wheel.id);
        Notif.toast(this, "把准星拖到游戏摇杆位置");
    }

    private void startJoystick() {
        MapItem m = new MapItem();
        m.id = Cfg.nextId(this);
        m.kind = MapItem.KIND_JOY;
        m.keyCode = -1;
        m.mode = MapItem.MODE_HOLD;
        m.radius = 120;
        m.padR = 90;
        String fg = MapService.fgStatic();
        if (fg != null && fg.length() > 0 && !fg.equals(getPackageName())) m.pkgs = fg;
        Cfg.upsert(this, m);
        if (MapService.I != null) MapService.I.reload();
        closePanel();
        startPositioning(m.id);
        Notif.toast(this, "摇杆已添加，半径可在键流里调");
    }

    // ---------------- 新增键位：单独 / 连续 ----------------

    private void showAddChoiceSheet() {
        closeSheet();
        newKeyLayout = panelLayout;
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); }
        });
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xF0FFFFFF, 22, 0x66FFFFFF, 1));
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        card.setClickable(true);
        card.addView(label("新增键位", 16, 0xFF17171C, true));
        TextView s = label("先选一种添加方式", 11.5f, 0xFF8A8A98, false);
        s.setPadding(0, dp(4), 0, dp(12));
        card.addView(s);

        LinearLayout one = choiceRow("单独配置", "只配置一个键位");
        one.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { captureLoop = false; closeSheet(); startCapture(); }
        });
        card.addView(one, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout many = choiceRow("连续配置", "配完一个自动接着配下一个");
        many.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { captureLoop = true; closeSheet(); startCapture(); }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(10);
        card.addView(many, mlp);

        TextView tip2 = label("视野滑动在键流的应用页里添加", 10, 0xFF8A8A98, false);
        tip2.setPadding(dp(4), dp(10), 0, 0);
        card.addView(tip2);

        TextView cancel = sheetRow("取消", 0xFF6E6E7A, new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); }
        });
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(-1, -2);
        clp2.topMargin = dp(6);
        card.addView(cancel, clp2);

        int cw = Math.min(dp(320), sw - dp(40));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cw, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        clp.bottomMargin = dp(18);
        showPanelSheet(card);
    }

    private LinearLayout choiceRow(String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(round(0xFFF6F5FC, 12, 0xFFE2DFF0, 1));
        row.setPadding(dp(14), dp(9), dp(14), dp(9));
        row.addView(label(title, 14, 0xFF17171C, true));
        TextView t = label(sub, 10, 0xFF8A8A98, false);
        t.setPadding(0, dp(3), 0, 0);
        row.addView(t);
        return row;
    }

    // ---------------- 面板里的方案菜单 ----------------

    private void newLayoutPanel(String fg) {
        String name = Cfg.nextLayoutName(this, fg);
        Cfg.addLayout(this, fg, name);
        Cfg.switchLayout(this, fg, name);
        panelLayout = null;
        openPanel();
        Notif.toast(this, "已新建「" + name + "」，往里面加键位就行");
    }

    private void showLayoutMenu(final String fg, final String name) {
        closeSheet();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFFFFFFFF, 22, 0, 0));
        card.setPadding(dp(20), dp(18), dp(20), dp(14));
        card.setClickable(true);
        card.addView(label("「" + name + "」", 18, 0xFF17171C, true));
        TextView s = label("和键流应用页里的方案菜单一样", 11.5f, 0xFF8A8A98, false);
        s.setPadding(0, dp(4), 0, dp(10));
        card.addView(s);

        card.addView(sheetRow("复制到新方案", Ui.ACCENT, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String to = Cfg.nextLayoutName(OverlayService.this, fg);
                int n = Cfg.copyLayout(OverlayService.this, fg, name, to);
                Cfg.switchLayout(OverlayService.this, fg, to);
                closeSheet();
                panelLayout = to;
                openPanel();
                Notif.toast(OverlayService.this, "已复制 " + n + " 个键位到「" + to + "」");
            }
        }));
        if (!Cfg.DEFAULT_LAYOUT.equals(name)) {
            card.addView(sheetRow("重命名", 0xFF17171C, new View.OnClickListener() {
                @Override public void onClick(View v) { renameLayoutPanel(fg, name); }
            }));
            card.addView(sheetRow("删除方案", 0xFFE5484D, new View.OnClickListener() {
                @Override public void onClick(View v) { deleteLayoutPanel(fg, name); }
            }));
        }
        card.addView(sheetRow("取消", 0xFF6E6E7A, new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); openPanel(); }
        }));
        showPanelSheet(card);
    }

    private void renameLayoutPanel(final String fg, final String from) {
        closeSheet();
        KfDialog.input(this, true, "重命名方案", from, "", "保存",
                new KfDialog.Action() {
                    @Override public void run() { openPanel(); }
                }, new KfDialog.InputAction() {
            @Override public void onText(String to) {
                if (to.length() == 0 || to.equals(from)) return;
                if (Cfg.layouts(OverlayService.this, fg).contains(to)) {
                    Notif.toast(OverlayService.this, "已经有同名方案");
                    return;
                }
                Cfg.renameLayout(OverlayService.this, fg, from, to);
                panelLayout = to;
                openPanel();
                Notif.toast(OverlayService.this, "已重命名为「" + to + "」");
            }
        });
    }

    private void deleteLayoutPanel(final String fg, final String name) {
        closeSheet();
        KfDialog.message(this, true, "删除方案「" + name + "」？",
                "这一套里的键位会一起删掉，其他方案不受影响。",
                "删除", new KfDialog.Action() {
                    @Override public void run() {
                        int n = Cfg.deleteLayout(OverlayService.this, fg, name);
                        Cfg.switchLayout(OverlayService.this, fg, Cfg.activeLayout(OverlayService.this, fg));
                        panelLayout = null;
                        openPanel();
                        Notif.toast(OverlayService.this, "已删除 " + n + " 个键位");
                    }
                }, "取消", new KfDialog.Action() {
                    @Override public void run() { openPanel(); }
                });
    }

    /** 悬浮窗里导出当前方案的键位码，编码和应用页「生成键位码」完全同一套。 */
    private void exportLayoutCode(final String pkg, final String lay) {
        String name = (lay == null || lay.length() == 0) ? Cfg.activeLayout(this, pkg) : lay;
        final String code;
        try {
            code = LayoutCode.encode(this, pkg, name);
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(this, true, "生成失败", e.getMessage(), "知道了", null, null, null);
            return;
        } catch (Throwable t) {
            KfDialog.message(this, true, "生成失败", "生成键位码失败，请重试", "知道了", null, null, null);
            return;
        }
        // 悬浮窗里不弹长码，复制进剪贴板 + 一句提示就够了
        LayoutCode.copyToClipboard(this, code);
        Notif.toast(this, "键位码已复制");
    }

    /** 悬浮窗里导入键位码：先切到正在看的方案，再整体覆盖进去。 */
    private void importLayoutCode(final String pkg, final String lay) {
        final String scope = pkg == null ? "" : pkg;
        final String target = (lay == null || lay.length() == 0)
                ? Cfg.activeLayout(this, scope) : lay;
        android.app.Dialog dlg = KfDialog.codeInput(this, true, "导入键位码",
                "粘贴 KF1- 开头的键位码，会写进方案「" + target + "」", "导入",
                new KfDialog.InputAction() {
                    @Override public void onText(String text) {
                        try {
                            LayoutCode.Layout decoded = LayoutCode.decode(text);
                            // 和应用页一致：先给目标方案留一份初始快照，再覆盖
                            SchemeSnapshot.ensure(OverlayService.this, scope, target);
                            if (!target.equals(Cfg.activeLayout(OverlayService.this, scope))) {
                                Cfg.switchLayout(OverlayService.this, scope, target);
                            }
                            LayoutCode.ImportResult r =
                                    LayoutCode.apply(OverlayService.this, scope, decoded);
                            if (MapService.I != null) MapService.I.reload();
                            refreshAll();
                            panelLayout = r.layout;
                            openPanel();
                            Notif.toast(OverlayService.this,
                                    "已导入到方案「" + r.layout + "」，共 " + r.count + " 个键位");
                        } catch (LayoutCode.CodeException e) {
                            KfDialog.message(OverlayService.this, true, "导入失败",
                                    e.getMessage(), "知道了", null, null, null);
                        } catch (Throwable t) {
                            KfDialog.message(OverlayService.this, true, "导入失败",
                                    "导入键位码失败，请重试", "知道了", null, null, null);
                        }
                    }
                });
        fitToPanel(dlg);
    }

    /** 把悬浮窗里的弹窗压到左侧面板那块区域：同 x、同宽、同顶边，高度跟着内容走。 */
    private void fitToPanel(android.app.Dialog d) {
        if (d == null || panelLp == null) return;
        android.view.Window w = d.getWindow();
        if (w == null) return;
        try {
            int width = panelLp.width > 0 ? panelLp.width : Math.min(dp(268), sw - dp(24));
            w.setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setGravity(Gravity.TOP | Gravity.LEFT);
            WindowManager.LayoutParams p = w.getAttributes();
            p.x = panelLp.x;
            p.y = Math.max(dp(8), panelLp.y);
            p.width = width;
            // 高度交给内容，别把面板底下整块空白也撑出来
            p.height = WindowManager.LayoutParams.WRAP_CONTENT;
            p.dimAmount = 0f;
            p.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            // 面板用的是 NO_LIMITS + 短边裁切，弹窗要一样，否则会被状态栏/刘海往里挤，位置对不上
            p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
            if (Build.VERSION.SDK_INT >= 28) {
                p.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            w.setAttributes(p);
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        } catch (Throwable t) {
            Diag.add("键位码弹窗定位失败 " + t);
        }
    }

    private static final class Chip {
        int code;
        int deviceId;
        String deviceName;
        boolean deviceIsMouse;
        TextView view;
    }

    private View multi;
    private FrameLayout multiCanvas;
    private final List<Chip> chips = new ArrayList<>();

    private void startMultiCapture() {
        if (MapService.I == null) {
            Notif.toast(this, "无障碍服务未开启");
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {}
            return;
        }
        closePanel();
        closeCross();
        chips.clear();

        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x44000000);

        LinearLayout hint = new LinearLayout(this);
        hint.setOrientation(LinearLayout.VERTICAL);
        hint.setBackground(round(0xCC151520, 14, 0x26FFFFFF, 0));
        hint.setPadding(dp(14), dp(8), dp(14), dp(8));
        hint.addView(label("连续配置", 13, 0xFFFFFFFF, true));
        hint.addView(label("按键加入 · 拖动摆放 · 长按删除", 10, 0xFFC9C6DC, false));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hlp.topMargin = dp(10);
        root.addView(hint, hlp);

        FrameLayout canvas = new FrameLayout(this);
        root.addView(canvas, new FrameLayout.LayoutParams(-1, -1));
        multiCanvas = canvas;

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(round(0xE6151520, 22, 0x33FFFFFF, 0));
        bar.setPadding(dp(7), dp(6), dp(7), dp(6));
        TextView cancel = label("←", 15, 0xFFE4E1F2, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0x24FFFFFF, 18, 0, 0));
        TextView save = label("✓", 17, 0xFFFFFFFF, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.accentGrad(this, 18));
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(dp(36), dp(34));
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(dp(42), dp(34));
        c2.leftMargin = dp(2);
        bar.addView(cancel, c1);
        bar.addView(save, c2);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        blp.bottomMargin = dp(14);
        root.addView(bar, blp);

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopMulti(); }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveMulti(); }
        });

        multi = root;
        MapService.liveCapture = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                h.post(new Runnable() {
                    @Override public void run() { if (multi != null) addChip(code); }
                });
            }
        };
        try {
            wm.addView(root, lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS));
        } catch (Throwable t) {
            multi = null;
            MapService.liveCapture = null;
            Diag.add("连续配置面板失败 " + t);
            Notif.toast(this, "面板显示失败");
            return;
        }
        Diag.add("连续配置开始");
    }

    private void addChip(int code) {
        if (code == KeyEvent.KEYCODE_BACK) {
            stopMulti();
            return;
        }
        for (Chip c : chips) if (c.code == code) return;

        final Chip c = new Chip();
        c.code = code;
        c.deviceId = MapService.lastKeyDeviceId;
        c.deviceName = MapService.lastKeyDeviceName;
        c.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
        final TextView v = label(Keys.name(code), 12, 0xFF3F6FE0, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(round(0xB3FFFFFF, 999, 0, 0));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(54), dp(54));
        int cols = Math.max(4, sw / dp(64));
        int index = chips.size();
        lp.leftMargin = dp(10) + (index % cols) * dp(64);
        lp.topMargin = dp(56) + (index / cols) * dp(60);
        v.setLayoutParams(lp);
        c.view = v;
        chips.add(c);

        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;
            final Runnable del = new Runnable() {
                @Override public void run() { removeChip(c); }
            };
            @Override public boolean onTouch(View view, MotionEvent e) {
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) view.getLayoutParams();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = p.leftMargin;
                        startY = p.topMargin;
                        moved = false;
                        h.postDelayed(del, 700);
                        view.setAlpha(0.75f);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (!moved && Math.hypot(dx, dy) > dp(6)) {
                            moved = true;
                            h.removeCallbacks(del);
                        }
                        if (moved) {
                            p.leftMargin = Cfg.clamp(startX + (int) dx, 0, Math.max(0, sw - p.width));
                            p.topMargin = Cfg.clamp(startY + (int) dy, 0, Math.max(0, sh - p.height));
                            view.setLayoutParams(p);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(del);
                        view.setAlpha(1f);
                        return true;
                }
                return false;
            }
        });
        multiCanvas.addView(v);
    }

    private void removeChip(Chip c) {
        chips.remove(c);
        if (multiCanvas != null) multiCanvas.removeView(c.view);
        Notif.toast(this, Keys.name(c.code) + " 已移除");
    }

    private void saveMulti() {
        if (chips.isEmpty()) {
            Notif.toast(this, "还没有按键");
            return;
        }
        String fg = MapService.fgStatic();
        int n = 0;
        for (Chip c : chips) {
            MapItem m = new MapItem();
            m.id = Cfg.nextId(this);
            m.keyCode = c.code;
            m.deviceId = c.deviceId;
            m.deviceName = c.deviceName;
            m.deviceIsMouse = c.deviceIsMouse;
            m.mode = MapItem.MODE_HOLD;
            if (fg != null && fg.length() > 0 && !fg.equals(getPackageName())) {
                m.pkgs = fg;
                m.layout = Cfg.activeLayout(this, fg);
            }
            int[] loc = new int[2];
            c.view.getLocationOnScreen(loc);
            m.x = loc[0] + c.view.getWidth() / 2;
            m.y = loc[1] + c.view.getHeight() / 2;
            m.screenW = sw;
            m.screenH = sh;
            Cfg.upsert(this, m);
            n++;
        }
        if (MapService.I != null) MapService.I.reload();
        stopMulti();
        refreshAll();
        Notif.toast(this, "已添加 " + n + " 个键位，可到键流里改模式");
        Diag.add("连续配置保存 " + n + " 个");
    }

    private void stopMulti() {
        MapService.liveCapture = null;
        if (multi != null) {
            remove(multi);
            multi = null;
        }
        multiCanvas = null;
        chips.clear();
        refreshMarkers();
    }

    private final List<Integer> capKeys = new ArrayList<>();
    private int capCombo = 0;
    private int capMode = MapItem.MODE_HOLD;
    /** 0 = 短按触发；350 = 长按触发（和屏幕模式互不影响）。 */
    private int capTrig = 0;
    private LinearLayout capTrigBox;
    private TextView capTrigValue;
    private android.widget.SeekBar capTrigBar;
    private TextView capList, capHint, capOk, capArrow;
    private LinearLayout capComboRow;
    private final TextView[] capChips = new TextView[2];
    private final TextView[] capModeChips = new TextView[2];

    /** 录制面板：可以一直按键，点「确定」才结束。 */
    private void startCapture() {
        closePanel();
        if (MapService.I == null) {
            Notif.toast(this, "无障碍服务未开启");
            try {
                Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable ignored) {}
            return;
        }
        closeCross();
        capKeys.clear();
        capCombo = 0;
        capMode = MapItem.MODE_HOLD;

        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x99000000);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(round(0xFFFFFFFF, 22, 0, 0));
        card.setPadding(dp(18), dp(22), dp(18), dp(16));
        TextView t = label(captureLoop ? "按下要映射的按键（连续配置）" : "按下要映射的按键", 18, 0xFF17171C, true);
        t.setGravity(Gravity.CENTER);
        TextView s = label("可以连续按多个键，点「确定」才结束\n返回键 = 取消", 11.5f, 0xFF8A8A98, false);
        s.setGravity(Gravity.CENTER);
        s.setLineSpacing(dp(2), 1f);
        s.setPadding(0, dp(8), 0, dp(12));

        capList = label("等待输入…", 20, Ui.ACCENT, true);
        capList.setGravity(Gravity.CENTER);
        TextView capMouseTip = label("（鼠标可点击此区域进行配置）", 9.5f, 0xFF8A8A98, false);
        capMouseTip.setGravity(Gravity.CENTER);
        capMouseTip.setPadding(0, dp(6), 0, 0);
        final LinearLayout capBox = new LinearLayout(this);
        capBox.setOrientation(LinearLayout.VERTICAL);
        capBox.setGravity(Gravity.CENTER);
        capBox.setBackground(round(0xFFF0EEFA, 14, 0, 0));
        capBox.setPadding(dp(16), dp(24), dp(16), dp(22));
        capBox.addView(capList);
        capBox.addView(capMouseTip);

        capHint = label("", 10, 0xFF8A8A98, false);
        capHint.setGravity(Gravity.CENTER);
        capHint.setLineSpacing(dp(2), 1f);
        capHint.setPadding(0, dp(8), 0, 0);

        TextView capTrigLabel = label("按键触发方式", 9.5f, 0xFF8A8A98, false);
        capTrigLabel.setPadding(0, dp(14), 0, 0);

        // 长按 / 短按：和下面的同时按 / 顺序按是两回事，互相独立
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setPadding(0, dp(8), 0, 0);
        String[] mn = {"短按", "长按"};
        for (int i = 0; i < 2; i++) {
            final int mi = i;
            TextView chip = label(mn[i], 13, 0xFF6E6E7A, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(round(0xFFF0EEFA, 12, 0, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(40), 1);
            if (i > 0) p.leftMargin = dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    capTrig = mi == 0 ? 0 : Cfg.trigHoldMs(OverlayService.this);
                    refreshCapture();
                }
            });
            capModeChips[i] = chip;
            modeRow.addView(chip, p);
        }

        capTrigBox = new LinearLayout(this);
        capTrigBox.setOrientation(LinearLayout.VERTICAL);
        capTrigBox.setPadding(0, dp(6), 0, 0);
        capTrigBox.setVisibility(View.GONE);
        LinearLayout capTrigHead = new LinearLayout(this);
        capTrigHead.setOrientation(LinearLayout.HORIZONTAL);
        capTrigHead.setGravity(Gravity.CENTER_VERTICAL);
        capTrigHead.addView(label("长按要按住多久", 9.5f, 0xFF8A8A98, false),
                new LinearLayout.LayoutParams(0, -2, 1));
        capTrigValue = label("", 9.5f, Ui.ACCENT, true);
        capTrigHead.addView(capTrigValue);
        capTrigBox.addView(capTrigHead);
        capTrigBar = Ui.slider(this);
        capTrigBar.setMax(22);
        capTrigBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        capTrigBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        capTrigBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                capTrig = 100 + progress * 50;
                Cfg.setInt(OverlayService.this, "trig_hold_ms", capTrig);
                refreshCapture();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {}
        });
        capTrigBox.addView(capTrigBar);

        capComboRow = new LinearLayout(this);
        capComboRow.setOrientation(LinearLayout.HORIZONTAL);
        capComboRow.setPadding(0, dp(8), 0, 0);
        String[] cn = {"同时按", "顺序按"};
        for (int i = 0; i < 2; i++) {
            final int c = i;
            TextView chip = label(cn[i], 13, 0xFF6E6E7A, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(round(0xFFF0EEFA, 12, 0, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(40), 1);
            if (i > 0) p.leftMargin = dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    capCombo = c;
                    refreshCapture();
                }
            });
            capChips[i] = chip;
            capComboRow.addView(chip, p);
        }

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView retry = label("重录", 12, 0xFF6E6E7A, true);
        retry.setGravity(Gravity.CENTER);
        retry.setBackground(round(0xFFF0EEFA, 12, 0, 0));
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                capKeys.clear();
                capCombo = 0;
                refreshCapture();
            }
        });
        TextView cancel = label("取消", 12, 0xFF6E6E7A, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0xFFF0EEFA, 12, 0, 0));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                capKeys.clear();
                captureSwipe = false;
                captureLoop = false;
                hideCapture();
                refreshMarkers();
            }
        });
        capOk = label("确定", 14, 0xFFFFFFFF, true);
        capOk.setGravity(Gravity.CENTER);
        capOk.setBackground(Ui.accentGrad(this, 12));
        capOk.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmCapture(); }
        });
        LinearLayout.LayoutParams q1 = new LinearLayout.LayoutParams(0, dp(44), 1);
        LinearLayout.LayoutParams q2 = new LinearLayout.LayoutParams(0, dp(44), 1);
        LinearLayout.LayoutParams q3 = new LinearLayout.LayoutParams(0, dp(44), 2);
        q2.leftMargin = dp(6);
        q3.leftMargin = dp(8);
        btns.addView(retry, q1);
        btns.addView(cancel, q2);
        btns.addView(capOk, q3);

        card.addView(t);
        card.addView(s);
        capBox.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() != MotionEvent.ACTION_DOWN) return true;
                int code = Keys.codeOfEvent(e);
                if (code != 0 && !capKeys.contains(code)) {
                    capKeys.add(code);
                    refreshCapture();
                }
                return true;
            }
        });
        capArrow = label("↓", 13, 0xFF8A8A98, true);
        capArrow.setGravity(Gravity.CENTER);
        capArrow.setPadding(0, dp(4), 0, 0);

        card.addView(capBox, new LinearLayout.LayoutParams(-1, -2));
        card.addView(capHint);
        card.addView(capTrigLabel);
        card.addView(modeRow);
        card.addView(capTrigBox);
        card.addView(capArrow);
        card.addView(capComboRow);

        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(14);
        card.addView(btns, bp);

        // 和其它弹层一样：固定在悬浮球右侧（放不下就左侧），不再居中
        int width = Math.min(dp(268), sw - dp(24));
        ScrollView sv = Ui.scroll(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setScrollbarFadingEnabled(false);
        sv.setClipToPadding(false);
        sv.addView(card, new ScrollView.LayoutParams(-1, -2));
        card.measure(View.MeasureSpec.makeMeasureSpec(width - dp(2), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.UNSPECIFIED);
        int hMax = Math.max(dp(220), sh - dp(24));
        int cardH = Math.min(card.getMeasuredHeight(), hMax);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(round(0xF2FFFFFF, 22, 0x66FFFFFF, 1));
        shell.setClickable(true);
        shell.addView(sv, new LinearLayout.LayoutParams(-1, -1));
        int[] xy = sideXY(width, cardH);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(width, cardH, Gravity.TOP | Gravity.LEFT);
        clp.leftMargin = xy[0];
        clp.topMargin = xy[1];
        root.addView(shell, clp);
        capture = root;
        capLp = lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        try {
            wm.addView(capture, capLp);
        } catch (Throwable e) {
            capture = null;
            return;
        }
        MapService.liveCapture = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                h.post(new Runnable() {
                    @Override public void run() {
                        if (capture == null) return;
                        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
                            capKeys.clear();
                            captureSwipe = false;
                            captureLoop = false;
                            hideCapture();
                            refreshMarkers();
                            return;
                        }
                        if (!capKeys.contains(code)) {
                            capKeys.add(code);
                            refreshCapture();
                        }
                    }
                });
            }
        };
        refreshCapture();
        Diag.add("等待按键捕获（多键）");
    }

    private void refreshCapture() {
        if (capList == null) return;
        if (capKeys.isEmpty()) {
            capList.setText("等待输入…");
            capList.setTextSize(20);
            capHint.setText("按一个键就是普通键位；按两个以上可以当组合键");
        } else {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < capKeys.size(); i++) {
                if (i > 0) b.append(" + ");
                b.append(Keys.name(capKeys.get(i)));
            }
            capList.setText(b.toString());
            capList.setTextSize(capKeys.size() > 3 ? 12 : (capKeys.size() > 1 ? 15 : 20));
            capHint.setText(capKeys.size() >= 2
                    ? "同时按：几个键一起按住才生效\n顺序按：按这个先后依次按下（1.5 秒内）"
                    : "只有一个键：普通键位，不用选组合");
        }
        boolean multi = capKeys.size() >= 2;
        if (capTrigBox != null) capTrigBox.setVisibility(capTrig > 0 ? View.VISIBLE : View.GONE);
        if (capTrigValue != null) capTrigValue.setText(capTrig + " ms");
        if (capTrigBar != null && capTrig > 0) {
            int cp = (capTrig - 100) / 50;
            if (capTrigBar.getProgress() != cp) capTrigBar.setProgress(cp);
        }
        if (capComboRow != null) capComboRow.setVisibility(multi ? View.VISIBLE : View.GONE);
        if (capArrow != null) capArrow.setVisibility(multi ? View.VISIBLE : View.GONE);
        for (int i = 0; i < capChips.length; i++) {
            if (capChips[i] == null) continue;
            boolean sel = multi && i == capCombo;
            capChips[i].setTextColor(sel ? 0xFFFFFFFF : 0xFF6E6E7A);
            capChips[i].setBackground(sel ? Ui.accentGrad(this, 12) : round(0xFFF0EEFA, 12, 0, 0));
        }
        for (int i = 0; i < capModeChips.length; i++) {
            if (capModeChips[i] == null) continue;
            boolean sel = (i == 0) == (capTrig == 0);
            capModeChips[i].setTextColor(sel ? 0xFFFFFFFF : 0xFF6E6E7A);
            capModeChips[i].setBackground(sel ? Ui.accentGrad(this, 12)
                    : round(0xFFF0EEFA, 12, 0, 0));
        }
        if (capOk != null) capOk.setAlpha(capKeys.isEmpty() ? 0.4f : 1f);
    }

    private void confirmCapture() {
        if (capKeys.isEmpty()) {
            Notif.toast(this, "先按一个键");
            return;
        }
        int[] keys = new int[capKeys.size()];
        for (int i = 0; i < keys.length; i++) keys[i] = capKeys.get(i);
        int combo = capCombo;
        int mode = capMode;
        int trig = capTrig;
        capKeys.clear();
        hideCapture();
        if (keys.length == 1 && captureSwipe) {
            createSwipeKey(keys[0]);
            return;
        }
        captureSwipe = false;
        showNewKeySheet(keys, combo, mode, trig);
    }

    private boolean captureSwipe = false;

    /** 滑动按键：先定起点，再定终点。 */
    private void createSwipeKey(int code) {
        captureSwipe = false;
        MapItem m = new MapItem();
        m.id = Cfg.nextId(this);
        m.keyCode = code;
        m.deviceId = MapService.lastKeyDeviceId;
        m.deviceName = MapService.lastKeyDeviceName;
        m.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
        m.mode = MapItem.MODE_HOLD;
        String fg = MapService.fgStatic();
        if (fg != null && fg.length() > 0 && !fg.equals(getPackageName())) {
            m.pkgs = fg;
            m.layout = newKeyLayout != null ? newKeyLayout : Cfg.activeLayout(this, fg);
        }
        Cfg.upsert(this, m);
        if (MapService.I != null) MapService.I.reload();
        closeSheet();
        startPositioning(m.id, 1);
        Notif.toast(this, "先拖到滑动起点");
    }

    private void hideCapture() {
        if (capture != null) {
            remove(capture);
            capture = null;
        }
        MapService.capture = null;
        MapService.liveCapture = null;
        capList = null;
        capHint = null;
        capOk = null;
        capComboRow = null;
    }

    private void showNewKeySheet(final int[] keys, final int combo, int selMode, final int trigHoldMs) {
        closeSheet();
        final int code = keys[0];
        final StringBuilder kb = new StringBuilder();
        for (int i = 0; i < keys.length; i++) {
            if (i > 0) kb.append("+");
            kb.append(Keys.name(keys[i]));
        }
        final String keyName = keys.length > 1 ? kb.toString() : Keys.name(code);
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); refreshMarkers(); }
        });
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFFFFFFFF, 22, 0, 0));
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        card.setClickable(true);
        TextView t = label("新键位 · " + keyName, 18, 0xFF17171C, true);
        String trig = keys.length >= 2
                ? (combo == 1 ? "顺序按" : "同时按") + " · 按键功能"
                : "按键功能";
        TextView s = label(trig, 11.5f, 0xFF8A8A98, false);
        s.setPadding(0, dp(4), 0, dp(12));
        card.addView(t);
        card.addView(s);

        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        final int[] chosen = {Math.max(0, Math.min(4, selMode))};
        final TextView[] chips = new TextView[5];
        String[] names = {"点击", "按住", "连点", "拖动", "摇杆"};
        for (int i = 0; i < 5; i++) {
            final int mode = i;
            TextView c = label(names[i], 12.5f, 0xFF6E6E7A, true);
            c.setGravity(Gravity.CENTER);
            c.setBackground(round(0xFFF0EEFA, 12, 0, 0));
            chips[i] = c;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(44), 1);
            if (i > 0) p.leftMargin = dp(6);
            modes.addView(c, p);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    chosen[0] = mode;
                    for (int k = 0; k < chips.length; k++) {
                        chips[k].setTextColor(k == mode ? 0xFFFFFFFF : 0xFF6E6E7A);
                        chips[k].setBackground(k == mode ? Ui.accentGrad(OverlayService.this, 12)
                                : round(0xFFF0EEFA, 12, 0, 0));
                    }
                }
            });
        }
        chips[chosen[0]].setTextColor(0xFFFFFFFF);
        chips[chosen[0]].setBackground(Ui.accentGrad(this, 12));
        card.addView(modes);


        TextView next = label("下一步：定位", 14, 0xFFFFFFFF, true);
        next.setGravity(Gravity.CENTER);
        next.setBackground(Ui.accentGrad(this, 14));
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                MapItem m = new MapItem();
                m.id = Cfg.nextId(OverlayService.this);
                m.deviceId = MapService.lastKeyDeviceId;
                m.deviceName = MapService.lastKeyDeviceName;
                m.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
                if (chosen[0] == 4) {
                    m.kind = MapItem.KIND_WHEEL;
                    m.keyCode = -1;
                    m.mode = MapItem.MODE_HOLD;
                    m.wheelRadius = 170;
                    m.ku = KeyEvent.KEYCODE_W;
                    m.kd = KeyEvent.KEYCODE_S;
                    m.kl = KeyEvent.KEYCODE_A;
                    m.kr = KeyEvent.KEYCODE_D;
                    String fgJ = MapService.fgStatic();
                    if (fgJ != null && fgJ.length() > 0 && !fgJ.equals(getPackageName())) {
                        m.pkgs = fgJ;
                        m.layout = newKeyLayout != null ? newKeyLayout
                                : Cfg.activeLayout(OverlayService.this, fgJ);
                    }
                    Cfg.upsert(OverlayService.this, m);
                    if (MapService.I != null) MapService.I.reload();
                    closeSheet();
                    startPositioning(m.id);
                    return;
                }
                m.keyCode = code;
                m.mode = chosen[0];
                m.trigHold = trigHoldMs;
                if (keys.length >= 2) {
                    m.comboKeys = keys;
                    m.combo = combo;
                }
                String fg = MapService.fgStatic();
                if (fg != null && fg.length() > 0 && !fg.equals(getPackageName())) {
                    m.pkgs = fg;
                    m.layout = newKeyLayout != null ? newKeyLayout
                            : Cfg.activeLayout(OverlayService.this, fg);
                }
                Cfg.upsert(OverlayService.this, m);
                if (MapService.I != null) MapService.I.reload();
                closeSheet();
                startPositioning(m.id, m.mode == MapItem.MODE_DRAG ? 1 : 0);
            }
        });
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = label("取消", 14, 0xFF6E6E7A, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0xFFF0EEFA, 14, 0, 0));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                captureLoop = false;   // 在新键位弹层点取消 = 结束连续配置
                closeSheet();
                refreshMarkers();
            }
        });
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, dp(48), 1);
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, dp(48), 2);
        c2.leftMargin = dp(8);
        btns.addView(cancel, c1);
        btns.addView(next, c2);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, dp(48));
        np.topMargin = dp(16);
        card.addView(btns, np);


        showPanelSheet(card);
    }

    // ---------- 滑动按键小窗（游戏里直接配，不跳 Activity） ----------

    private static final String[] SLIDE_DIR = {"", "上", "下", "左", "右"};
    private FrameLayout slideRoot;
    private final TextView[] slideRows = new TextView[5];
    private TextView slideTip;

    /** 面板「滑动按键」：屏幕压暗，左侧小窗，按蓝牙键依次配 上/下/左/右。 */
    private void startSlideBox() {
        closeSlideBox();
        closePanel();
        closeSheet();
        closeCross();
        closeRange();

        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x66000000);      // 只压暗一点，游戏还在背后
        root.setClickable(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xF4FFFFFF, 18, 0x33FFFFFF, 0));
        card.setPadding(dp(14), dp(14), dp(14), dp(12));
        card.setClickable(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(label("滑动按键", 16, 0xFF17171C, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = label("✕", 13, 0xFF6E6E7A, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(0xFFF0EEFA, 12, 0, 0));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSlideBox(); }
        });
        bar.addView(close, new LinearLayout.LayoutParams(dp(30), dp(30)));
        card.addView(bar);

        slideTip = label("点一行，再按蓝牙设备上的按键", 10.5f, 0xFF8A8A98, false);
        slideTip.setPadding(0, dp(4), 0, 0);
        card.addView(slideTip);

        for (int d = 1; d <= 4; d++) {
            final int dir = d;
            TextView row = label("", 13, 0xFF17171C, true);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(round(0xFFF3F1FB, 12, 0x22FFFFFF, 0));
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { captureSlide(dir); }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(8);
            card.addView(row, rlp);
            slideRows[d] = row;
        }

        TextView sp = label("滑动灵敏度", 11, 0xFF8A8A98, true);
        sp.setPadding(0, dp(10), 0, 0);
        card.addView(sp);
        android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(22);
        sb.setProgress(Math.max(0, Math.min(22, (slideSpeed() - 200) / 100)));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int p, boolean fromUser) {
                if (fromUser) setSlideSpeed(200 + p * 100);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {}
        });
        card.addView(sb);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                Math.min(dp(300), (int) (sw * 0.42f)), -2, Gravity.START | Gravity.CENTER_VERTICAL);
        clp.leftMargin = dp(12);
        root.addView(card, clp);

        WindowManager.LayoutParams p = lp(-1, -1,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        try {
            wm.addView(root, p);
        } catch (Throwable t) {
            Notif.toast(this, "滑动按键窗口打不开");
            Diag.add("滑动按键窗口添加失败 " + t);
            return;
        }
        slideRoot = root;
        slideRefresh();
        Diag.add("打开滑动按键小窗");
    }

    private void closeSlideBox() {
        if (slideRoot != null) {
            remove(slideRoot);
            slideRoot = null;
        }
        for (int i = 0; i < slideRows.length; i++) slideRows[i] = null;
        slideTip = null;
        if (MapService.capture != null) MapService.capture = null;
    }

    private void captureSlide(final int dir) {
        if (slideTip != null) slideTip.setText("请按「" + SLIDE_DIR[dir] + "」对应的键…");
        MapService.capture = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                h.post(new Runnable() {
                    @Override public void run() { slideAssign(dir, code); }
                });
            }
        };
        Notif.toast(this, "请按蓝牙设备上「" + SLIDE_DIR[dir] + "」那个键");
    }

    /** 写/更新 dir=1..4 的键位；没有视野滑动键位时补一个当圆心。 */
    private void slideAssign(int dir, int code) {
        MapItem hit = null;
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_KEY && m.dir == dir) { hit = m; break; }
        }
        if (hit == null) {
            hit = new MapItem();
            hit.id = Cfg.nextId(this);
            hit.kind = MapItem.KIND_KEY;
            hit.dir = dir;
        }
        hit.keyCode = code;
        hit.mode = MapItem.MODE_HOLD;
        hit.enabled = true;
        if (!hit.positioned()) {
            hit.x = sw / 2;
            hit.y = sh / 2;
        }
        Cfg.upsert(this, hit);
        ensureViewItem();
        if (MapService.I != null) MapService.I.reload();
        if (slideTip != null) slideTip.setText("点一行，再按蓝牙设备上的按键");
        slideRefresh();
        Notif.toast(this, SLIDE_DIR[dir] + " = " + Keys.name(code));
        Diag.add("滑动按键 " + SLIDE_DIR[dir] + " = " + Keys.name(code));
    }

    private void ensureViewItem() {
        for (MapItem m : Cfg.items(this)) if (m.kind == MapItem.KIND_VIEW) return;
        MapItem v = new MapItem();
        v.id = Cfg.nextId(this);
        v.kind = MapItem.KIND_VIEW;
        v.x = Math.round(sw * 0.55f);
        v.y = Math.round(sh * 0.55f);
        v.vdist = 260;
        v.vspeed = slideSpeed();
        Cfg.upsert(this, v);
    }

    private int slideSpeed() {
        for (MapItem m : Cfg.items(this)) if (m.kind == MapItem.KIND_VIEW) return m.vspeed;
        return 900;
    }

    private void setSlideSpeed(int v) {
        List<MapItem> all = Cfg.items(this);
        boolean any = false;
        for (MapItem m : all) if (m.kind == MapItem.KIND_VIEW) { m.vspeed = v; any = true; }
        if (any) Cfg.saveItems(this, all);
        Cfg.setInt(this, "slide_speed", v);
        if (MapService.I != null) MapService.I.reload();
    }

    private int slideDirKey(int dir) {
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_KEY && m.dir == dir && m.keyCode > 0) return m.keyCode;
        }
        return 0;
    }

    private void slideRefresh() {
        for (int d = 1; d <= 4; d++) {
            TextView row = slideRows[d];
            if (row == null) continue;
            int c = slideDirKey(d);
            row.setText(SLIDE_DIR[d] + "　" + (c == 0 ? "未设置（点这里）" : Keys.name(c)));
        }
    }

    // ---------- 鼠标视角范围定位 ----------

    /** 没定位过圆心时：优先用视野滑动键位的位置，再不行用屏幕中心。 */
    private int[] defaultMouseCenter() {
        String fg = MapService.fgStatic();
        boolean all = fg == null || fg.length() == 0 || fg.equals(getPackageName());
        int offX = Cfg.offsetX(this), offY = Cfg.offsetY(this);
        for (MapItem m : Cfg.items(this)) {
            if (m.kind != MapItem.KIND_VIEW || !m.positioned()) continue;
            if (!all && !Cfg.active(m, this, fg)) continue;
            return new int[]{m.x + offX + m.ox, m.y + offY + m.oy};
        }
        return new int[]{sw / 2, sh / 2};
    }

    /** 和定位键位一样：拖动屏幕选圆心，底部滑杆调半径，勾保存、叉取消。 */
    private void startMouseRangePos() {
        startRangePos(false);
    }

    /** 键盘滑动范围默认圆心：屏幕中心。 */
    private int[] defaultViewCenter() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        return new int[]{sw / 2, sh / 2};
    }

    private void startViewRangePos() {
        startRangePos(true);
    }

    /** 范围设置：forView=false 鼠标滑动，true 键盘滑动。界面和交互完全一样。 */
    private void startRangePos(final boolean forView) {
        closePanel();
        closeCross();
        closeRange();
        clearMarkers();

        final RangeView rv = new RangeView(this);
        rangeView = rv;
        int mcx = forView ? Cfg.viewCx(this) : Cfg.mouseCx(this);
        int mcy = forView ? Cfg.viewCy(this) : Cfg.mouseCy(this);
        if (mcx < 0 || mcy < 0) {
            int[] c = forView ? defaultViewCenter() : defaultMouseCenter();
            mcx = c[0];
            mcy = c[1];
        }
        rv.cx = mcx;
        rv.cy = mcy;
        rv.pct = forView ? Cfg.viewRangePct(this) : Cfg.mouseRangePct(this);

        final FrameLayout root = new FrameLayout(this);
        root.addView(rv, new FrameLayout.LayoutParams(-1, -1));

        // 底部调节框：小一号，宽度约为屏幕的 1/5，居中
        int barW = Math.min(sw - dp(24), Math.max(dp(168), (sw - dp(24)) / 5));

        final TextView hint = label("拖动屏幕选圆心", 10, 0xFFC9C6DC, true);
        hint.setSingleLine(true);
        hint.setGravity(Gravity.CENTER);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(round(0xE6151520, 14, 0x33FFFFFF, 0));
        bar.setPadding(dp(9), dp(5), dp(9), dp(5));

        final TextView tip = label("", 10.5f, 0xFFE4E1F2, true);
        tip.setSingleLine(true);
        bar.addView(tip);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        final android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(45);
        sb.setProgress(rv.pct);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                rv.setPct(progress);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {}
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, dp(28), 1);
        row.addView(sb, sbLp);

        TextView cancel = label("←", 11, 0xFFE4E1F2, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0x24FFFFFF, 13, 0, 0));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeRange(); refreshMarkers(); }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(24), dp(24));
        clp.leftMargin = dp(3);
        row.addView(cancel, clp);

        TextView save = label("✓", 12, 0xFFFFFFFF, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.accentGrad(this, 13));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int pct = rv.pct;
                int x = rv.screenX(), y = rv.screenY();
                if (forView) {
                    Cfg.setInt(OverlayService.this, "view_range_pct", pct);
                    Cfg.setInt(OverlayService.this, "view_cx", x);
                    Cfg.setInt(OverlayService.this, "view_cy", y);
                } else {
                    Cfg.setInt(OverlayService.this, "mouse_range_pct", pct);
                    Cfg.setInt(OverlayService.this, "mouse_cx", x);
                    Cfg.setInt(OverlayService.this, "mouse_cy", y);
                }
                closeRange();
                refreshMarkers();
                String who = forView ? "键盘滑动" : "鼠标";
                Notif.toast(OverlayService.this, pct <= 0 ? who + "移动范围已关闭"
                        : who + "范围已保存：" + pct + "% · " + x + "," + y);
                Diag.add(who + "范围保存 " + pct + "% " + x + "," + y);
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(28), dp(24));
        slp.leftMargin = dp(4);
        row.addView(save, slp);

        bar.addView(row);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(hint, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(barW, -2);
        barLp.topMargin = dp(4);
        box.addView(bar, barLp);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        blp.leftMargin = dp(12);
        blp.rightMargin = dp(12);
        blp.bottomMargin = dp(14);
        root.addView(box, blp);

        rv.setListener(new RangeView.Listener() {
            @Override public void onChanged() { updateRangeTip(tip, hint, rv); }
        });
        updateRangeTip(tip, hint, rv);

        rangeRoot = root;
        rangeLp = lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        try {
            wm.addView(root, rangeLp);
        } catch (Throwable t) {
            Diag.add("范围定位添加失败 " + t);
            rangeRoot = null;
            rangeView = null;
            Notif.toast(this, "范围定位打不开");
            return;
        }
        h.post(new Runnable() {
            @Override public void run() { updateRangeTip(tip, hint, rv); }
        });
        Diag.add("开始定位鼠标范围 pct=" + rv.pct);
    }

    private void updateRangeTip(TextView tip, TextView hint, RangeView rv) {
        if (tip == null || rv == null) return;
        int n = rangeConflicts(rv);
        rv.setWarn(n > 0);
        if (rv.pct <= 0) {
            tip.setText("已关闭");
            tip.setTextColor(0xFFC9C6DC);
            if (hint != null) {
                hint.setText("拖动屏幕选圆心");
                hint.setTextColor(0xFFC9C6DC);
            }
            return;
        }
        tip.setText("半径 " + rv.pct + "%");
        tip.setTextColor(0xFFE4E1F2);
        if (hint != null) {
            if (n > 0) {
                hint.setText("⚠ 圈内有 " + n + " 个键位，可能互相干扰");
                hint.setTextColor(0xFFFF7A7A);
            } else {
                hint.setText("拖动屏幕选圆心 · 圈内没有键位");
                hint.setTextColor(0xFFC9C6DC);
            }
        }
    }

    /** 圆范围内压到了几个键位（只算当前应用、已定位的）。 */
    private int rangeConflicts(RangeView rv) {
        int r = rv.radiusPx();
        if (r <= 0) return 0;
        int cx = rv.screenX(), cy = rv.screenY();
        int offX = Cfg.offsetX(this), offY = Cfg.offsetY(this);
        String fg = MapService.fgStatic();
        boolean all = fg == null || fg.length() == 0 || fg.equals(getPackageName());
        int n = 0;
        for (MapItem m : Cfg.items(this)) {
            if (m.kind == MapItem.KIND_WHEEL || m.kind == MapItem.KIND_VIEW) continue;
            if (!m.positioned()) continue;
            if (!all && !Cfg.active(m, this, fg)) continue;
            float mx = m.x + offX + m.ox;
            float my = m.y + offY + m.oy;
            int reach = m.kind == MapItem.KIND_JOY ? Math.max(m.radius, m.padR) : dp(40);
            if (Math.hypot(mx - cx, my - cy) <= r + reach) n++;
        }
        return n;
    }

    private void closeRange() {
        if (rangeRoot != null) {
            remove(rangeRoot);
            rangeRoot = null;
        }
        rangeView = null;
    }

    /** 面板里点出来的选择页 / 菜单页：和宏页一样整块盖住一级面板，从右滑入。 */
    private void showPanelSheet(final LinearLayout card) {
        closeSheet();
        int width = pgW > 0 ? pgW : Math.min(dp(268), sw - dp(24));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setScrollbarFadingEnabled(false);
        sv.setClipToPadding(false);
        sv.addView(card, new android.widget.ScrollView.LayoutParams(-1, -2));
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(0x00000000);
        shell.setClickable(true);
        shell.setClipChildren(true);
        shell.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        WindowManager.LayoutParams p = lp(width, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        pageGeometry(p, width);
        try {
            wm.addView(shell, p);
            sheet = shell;
            sheetLp = p;
            slideInPage(shell, p);
        } catch (Throwable t) {
            sheet = null;
        }
    }

    /** 二级 / 三级页面统一位置：贴在悬浮球右边，右边放不下就放左边。 */
    private int[] sideXY(int width, int h) {
        if (bubbleLp == null) return new int[]{dp(8), dp(8)};
        int bx = bubbleLp.x, by = bubbleLp.y, bw = bubbleLp.width, bh = bubbleLp.height;
        int right = bx + bw + dp(10);
        int left = bx - width - dp(10);
        int px, py = by;
        if (right + width <= sw - dp(8)) {
            px = right;
        } else if (left >= dp(8)) {
            px = left;
        } else {
            px = bx + bw / 2 - width / 2;
            if (by + bh + dp(10) + h <= sh - dp(8)) py = by + bh + dp(10);
            else py = by - h - dp(10);
        }
        px = Cfg.clamp(px, dp(8), Math.max(dp(8), sw - width - dp(8)));
        py = Cfg.clamp(py, dp(8), Math.max(dp(8), sh - h - dp(8)));
        return new int[]{px, py};
    }

    private void showModeSheet(final MapItem m) {
        closeSheet();
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); }
        });
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFFFFFFFF, 22, 0, 0));
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        card.setClickable(true);
        card.addView(label("「" + m.title() + "」模式", 18, 0xFF17171C, true));
        TextView s = label("按住：按下保持，松开立即松开；滑动要先定起点和终点", 11.5f, 0xFF8A8A98, false);
        s.setPadding(0, dp(4), 0, dp(12));
        card.addView(s);
        String[] names = {"点击", "按住", "连点", "滑动"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            boolean on = idx == 3 ? m.isSwipe() : (m.mode == idx && !m.isSwipe());
            TextView c = label(names[idx] + (on ? "  ✓" : ""), 14,
                    on ? 0xFFFFFFFF : 0xFF17171C, true);
            c.setPadding(dp(14), dp(12), dp(14), dp(12));
            c.setBackground(on ? Ui.accentGrad(this, 12) : round(0xFFFFFFFF, 12, 0, 0));
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (idx == 3) {
                        m.mode = MapItem.MODE_HOLD;
                        Cfg.upsert(OverlayService.this, m);
                        if (MapService.I != null) MapService.I.reload();
                        closeSheet();
                        startPositioning(m.id, 1);
                        Notif.toast(OverlayService.this, "先拖到滑动起点");
                        return;
                    }
                    m.mode = idx;
                    m.sx = -1;
                    m.sy = -1;
                    Cfg.upsert(OverlayService.this, m);
                    if (MapService.I != null) MapService.I.reload();
                    closeSheet();
                    refreshMarkers();
                    Notif.toast(OverlayService.this, m.title() + " 改为 " + Keys.modeName(idx));
                }
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.topMargin = dp(6);
            card.addView(c, rowLp);
        }
        if (m.isSwipe()) {
            card.addView(sheetRow("重新设置起点 / 终点", 0xFF8B5CF6, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    closeSheet();
                    startPositioning(m.id, 1);
                }
            }));
        }
        card.addView(sheetRow("删除按键", 0xFFE5484D, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = m.title();
                Cfg.remove(OverlayService.this, m.id);
                if (MapService.I != null) MapService.I.reload();
                closeSheet();
                refreshAll();
                if (panel != null) openPanel();
                Notif.toast(OverlayService.this, name + " 已删除");
            }
        }));
        card.addView(sheetRow("取消", 0xFF6E6E7A, new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); }
        }));

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        clp.leftMargin = dp(14); clp.rightMargin = dp(14); clp.bottomMargin = dp(18);
        showPanelSheet(card);
    }

    private void showJoySheet(final MapItem m) {
        closeSheet();
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); }
        });
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFFFFFFFF, 22, 0, 0));
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        card.setClickable(true);
        card.addView(label("触摸摇杆", 18, 0xFF17171C, true));
        String where = m.positioned() ? (m.x + ", " + m.y) : "未定位";
        TextView sub = label("游戏圆心 " + where + " · 拖手柄右上角小点可移动", 11.5f, 0xFF8A8A98, false);
        sub.setPadding(0, dp(4), 0, dp(6));
        card.addView(sub);

        LinearLayout rr = new LinearLayout(this);
        rr.setOrientation(LinearLayout.HORIZONTAL);
        rr.setGravity(Gravity.CENTER_VERTICAL);
        rr.addView(label("游戏摇杆半径", 12, 0xFF6E6E7A, true), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView rv = label(m.radius + " px", 12, Ui.ACCENT, true);
        rr.addView(rv);
        card.addView(rr);
        android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(200);
        sb.setProgress(Cfg.clamp(m.radius - 60, 0, 200));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        final TextView subRef = sub;
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                m.radius = 60 + progress;
                rv.setText(m.radius + " px");
                Cfg.upsert(OverlayService.this, m);
                refreshJoysticks();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {}
        });
        card.addView(sb);
        card.addView(sheetRow("重新定位", Ui.ACCENT, new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); startPositioning(m.id); }
        }));
        card.addView(sheetRow("删除摇杆", 0xFFE5484D, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.remove(OverlayService.this, m.id);
                if (MapService.I != null) MapService.I.reload();
                closeSheet();
                refreshAll();
                Notif.toast(OverlayService.this, "摇杆已删除");
            }
        }));
        card.addView(sheetRow("取消", 0xFF6E6E7A, new View.OnClickListener() {
            @Override public void onClick(View v) { closeSheet(); }
        }));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        clp.leftMargin = dp(14);
        clp.rightMargin = dp(14);
        clp.bottomMargin = dp(18);
        showPanelSheet(card);
    }

    private TextView sheetRow(String s, int color, View.OnClickListener l) {
        TextView t = label(s, 14, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(13), 0, dp(13));
        t.setOnClickListener(l);
        return t;
    }

    private void closeSheet() {
        if (sheet != null) {
            remove(sheet);
            sheet = null;
        }
        refreshJoysticks();
    }

    // ---------- 自绘 ----------

    static final class NotifyMode { static volatile boolean changed = false; }

    private static class Bubble extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean pressed;
        Bubble(Context c) { super(c); }
        public void setPressed(boolean b) { pressed = b; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(pressed ? 0xFF3F6FE0 : 0xE6518BFF);
            canvas.drawCircle(cx, cy, r - 2, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.035f);
            p.setColor(0x66FFFFFF);
            canvas.drawCircle(cx, cy, r - 2, p);
            p.setColor(Color.WHITE);
            p.setStrokeWidth(w * 0.055f);
            canvas.drawCircle(cx, cy, r * 0.34f, p);
            canvas.drawLine(cx, cy - r * 0.62f, cx, cy - r * 0.42f, p);
            canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.62f, p);
            canvas.drawLine(cx - r * 0.62f, cy, cx - r * 0.42f, cy, p);
            canvas.drawLine(cx + r * 0.42f, cy, cx + r * 0.62f, cy, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF34C759);
            canvas.drawCircle(cx + r * 0.48f, cy - r * 0.48f, r * 0.14f, p);
        }
    }

    private class JoystickView extends View {
        private final MapItem item;
        private final int pr;
        private int padX, padY;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float kx, ky;
        private boolean active, moving;
        private long lastSent;
        private int gx, gy;
        private float downX, downY;
        private int startX, startY;
        WindowManager.LayoutParams lp;

        JoystickView(Context c, MapItem m, int padR, int padX, int padY) {
            super(c);
            item = m;
            pr = padR;
            this.padX = padX;
            this.padY = padY;
            kx = pr;
            ky = pr;
        }

        private float gripX() { return pr + (pr - dp(8)) * 0.70f; }

        private float gripY() { return pr - (pr - dp(8)) * 0.70f; }

        private boolean blocked() {
            return Math.hypot(gx - padX, gy - padY) < pr + dp(4);
        }

        private void compute(MotionEvent e) {
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            float cx = loc[0] + pr;
            float cy = loc[1] + pr;
            float dx = e.getRawX() - cx;
            float dy = e.getRawY() - cy;
            float len = (float) Math.hypot(dx, dy);
            float max = pr - dp(6);
            if (max < 8) max = 8;
            if (len > max) {
                dx = dx * max / len;
                dy = dy * max / len;
            }
            kx = pr + dx;
            ky = pr + dy;
            float ux = dx / max;
            float uy = dy / max;
            float ul = (float) Math.hypot(ux, uy);
            if (ul > 1f) {
                ux /= ul;
                uy /= ul;
            }
            if (ul < 0.08f) {
                ux = 0;
                uy = 0;
            }
            int cxg = item.x + Cfg.offsetX(OverlayService.this) + item.ox;
            int cyg = item.y + Cfg.offsetY(OverlayService.this) + item.oy;
            gx = Cfg.clamp(cxg + Math.round(ux * item.radius), 2, sw - 2);
            gy = Cfg.clamp(cyg + Math.round(uy * item.radius), 2, sh - 2);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            MapService s = MapService.I;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    int[] loc = new int[2];
                    getLocationOnScreen(loc);
                    float gtx = loc[0] + gripX();
                    float gty = loc[1] + gripY();
                    if (Math.hypot(e.getRawX() - gtx, e.getRawY() - gty) < dp(22)) {
                        moving = true;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = padX;
                        startY = padY;
                        invalidate();
                        return true;
                    }
                    active = true;
                    activeJoy = this;
                    compute(e);
                    if (s != null && !blocked()) s.joyDown(gx, gy);
                    lastSent = SystemClock.uptimeMillis();
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_MOVE:
                    if (moving) {
                        int nx = startX + Math.round(e.getRawX() - downX);
                        int ny = startY + Math.round(e.getRawY() - downY);
                        padX = Cfg.clamp(nx, pr + 4, Math.max(pr + 4, sw - pr - 4));
                        padY = Cfg.clamp(ny, pr + 4, Math.max(pr + 4, sh - pr - 4));
                        if (lp != null) {
                            lp.x = padX - pr;
                            lp.y = padY - pr;
                            try { wm.updateViewLayout(this, lp); } catch (Throwable ignored) {}
                        }
                        return true;
                    }
                    if (!active) return true;
                    compute(e);
                    long now = SystemClock.uptimeMillis();
                    if (now - lastSent >= 16) {
                        if (s != null && !blocked()) s.joyMove(gx, gy);
                        lastSent = now;
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (moving) {
                        moving = false;
                        item.padX = padX;
                        item.padY = padY;
                        MapItem cur = Cfg.find(OverlayService.this, item.id);
                        if (cur == null) cur = item;
                        cur.padX = padX;
                        cur.padY = padY;
                        Cfg.upsert(OverlayService.this, cur);
                        Notif.toast(OverlayService.this, "手柄位置已保存");
                        invalidate();
                        return true;
                    }
                    if (s != null) s.joyUp();
                    active = false;
                    kx = pr;
                    ky = pr;
                    activeJoy = null;
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = pr, cy = pr;
            boolean bad = active && blocked();
            p.setStyle(Paint.Style.FILL);
            p.setColor(moving ? 0x3D518BFF : (active ? 0x33000000 : 0x1A000000));
            canvas.drawCircle(cx, cy, pr - 1, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(bad ? 0xFFE5484D : (active ? 0xB3FFFFFF : 0x59FFFFFF));
            canvas.drawCircle(cx, cy, pr - 1, p);
            p.setStrokeWidth(dp(1.5f));
            p.setColor(0x66518BFF);
            canvas.drawCircle(cx, cy, pr * 0.55f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(bad ? 0xFFE5484D : 0xE6518BFF);
            canvas.drawCircle(kx, ky, dp(20), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(0xE6FFFFFF);
            canvas.drawCircle(kx, ky, dp(20), p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xCCFFFFFF);
            canvas.drawCircle(gripX(), gripY(), dp(9), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.5f));
            p.setColor(0x99518BFF);
            canvas.drawCircle(gripX(), gripY(), dp(9), p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.ACCENT);
            for (int i = -1; i <= 1; i++) {
                canvas.drawCircle(gripX(), gripY() + i * dp(3), dp(1), p);
            }
            p.setColor(0x8CFFFFFF);
            p.setTextSize(dp(10));
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("摇杆", cx, pr * 2 - dp(8), p);
            if (bad) {
                p.setColor(0xFFFFB4B4);
                p.setTextSize(dp(10));
                canvas.drawText("挡住摇杆了", cx, dp(16), p);
            }
        }
    }

    private static class CrossView extends View {
        interface MoveListener { void onMove(); }

        float cx, cy;
        private final MapItem item;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lastX, lastY;
        private final float d;
        private MoveListener move;
        private boolean laid;
        private String badge;

        void setBadge(String s) {
            badge = s;
            invalidate();
        }

        CrossView(Context c, MapItem it) {
            super(c);
            item = it;
            d = c.getResources().getDisplayMetrics().density;
            cx = getResources().getDisplayMetrics().widthPixels / 2f;
            cy = getResources().getDisplayMetrics().heightPixels / 2f;
            if (it.positioned()) { cx = it.x; cy = it.y; }
        }

        void setMoveListener(MoveListener l) { move = l; }

        int screenX() {
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            return Math.round(cx) + loc[0];
        }

        int screenY() {
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            return Math.round(cy) + loc[1];
        }

        private void changed() {
            invalidate();
            if (move != null) move.onMove();
        }

        void clampIn() {
            cx = Math.max(6, Math.min(getWidth() - 6, cx));
            cy = Math.max(6, Math.min(getHeight() - 6, cy));
            changed();
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (item.positioned() && !laid) {
                laid = true;
                int[] loc = new int[2];
                getLocationOnScreen(loc);
                cx = item.x - loc[0];
                cy = item.y - loc[1];
                clampIn();
            }
        }

        private void drawBadge(Canvas canvas) {
            if (badge == null) return;
            float by = cy - 54 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor("终".equals(badge) ? 0xF2FF5A5F : 0xF2518BFF);
            canvas.drawCircle(cx, by, 15 * d, p);
            p.setColor(Color.WHITE);
            p.setTextSize(15 * d);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            float th = -(p.descent() + p.ascent()) / 2f;
            canvas.drawText(badge, cx, by + th, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(android.graphics.Typeface.DEFAULT);
        }

        private void drawWheelKey(Canvas canvas, float x, float y, int code, String def) {
            float rr = 15 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xE6518BFF);
            canvas.drawCircle(x, y, rr, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * d);
            p.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, y, rr, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            p.setTextSize(10 * d);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            String txt = code >= 0 ? Keys.name(code) : def;
            if (txt.length() > 3) txt = txt.substring(0, 3);
            float ty = y - (p.descent() + p.ascent()) / 2f;
            canvas.drawText(txt, x, ty, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(android.graphics.Typeface.DEFAULT);
        }

        private void drawWheel(Canvas canvas) {
            if (item == null || item.kind != MapItem.KIND_WHEEL) return;
            float R = item.wheelRadiusPx();
            if (R < 30 * d) R = 30 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x14518BFF);
            canvas.drawCircle(cx, cy, R, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0x99518BFF);
            canvas.drawCircle(cx, cy, R, p);
            drawWheelKey(canvas, cx, cy - R, item.dirKey(1), "↑");
            drawWheelKey(canvas, cx, cy + R, item.dirKey(2), "↓");
            drawWheelKey(canvas, cx - R, cy, item.dirKey(3), "←");
            drawWheelKey(canvas, cx + R, cy, item.dirKey(4), "→");
        }

        void nudge(int dx, int dy) {
            cx += dx;
            cy += dy;
            clampIn();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    cx += e.getRawX() - lastX;
                    cy += e.getRawY() - lastY;
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    clampIn();
                    return true;
                default:
                    return true;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            canvas.drawColor(0x33000000);
            drawBadge(canvas);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(0x80518BFF);
            canvas.drawLine(cx, 0, cx, h, p);
            canvas.drawLine(0, cy, w, cy, p);

            // 自动偏移开着时，把范围画出来（琥珀色和主题色区分），半径就是实际随机范围
            if (item != null && item.jitter > 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x26FFB300);
                canvas.drawCircle(cx, cy, item.jitter, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * d);
                p.setColor(0xD9FFB300);
                canvas.drawCircle(cx, cy, item.jitter, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFB300);
                p.setTextSize(11 * d);
                p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("±" + item.jitter + " px", cx, cy - item.jitter - 6 * d, p);
                p.setTextAlign(Paint.Align.LEFT);
            }
            drawWheel(canvas);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f * d);
            p.setColor(0xCCFFFFFF);
            canvas.drawCircle(cx, cy, 22 * d, p);
            p.setStrokeWidth(1.5f * d);
            p.setColor(Ui.ACCENT);
            canvas.drawCircle(cx, cy, 30 * d, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.ACCENT);
            canvas.drawCircle(cx, cy, 3.5f * d, p);
        }
    }

    /** 鼠标视角范围：整屏拖动选圆心，圆环随滑杆变大小；和键位重叠时整圈变红。 */
    static class RangeView extends View {
        interface Listener { void onChanged(); }

        float cx, cy;
        int pct;
        private boolean warn;
        private final float d;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lastX, lastY;
        private Listener l;

        RangeView(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            cx = getResources().getDisplayMetrics().widthPixels / 2f;
            cy = getResources().getDisplayMetrics().heightPixels / 2f;
        }

        void setListener(Listener x) { l = x; }

        void setPct(int v) {
            pct = Math.max(0, Math.min(45, v));
            changed();
        }

        void setWarn(boolean w) {
            if (warn != w) {
                warn = w;
                invalidate();
            }
        }

        int radiusPx() {
            if (pct <= 0) return 0;
            return Math.min(getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels) * pct / 100;
        }

        int screenX() {
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            return Math.round(cx) + loc[0];
        }

        int screenY() {
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            return Math.round(cy) + loc[1];
        }

        private void changed() {
            invalidate();
            if (l != null) l.onChanged();
        }

        void clampIn() {
            cx = Math.max(8, Math.min(getWidth() - 8, cx));
            cy = Math.max(8, Math.min(getHeight() - 8, cy));
            changed();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    cx += e.getRawX() - lastX;
                    cy += e.getRawY() - lastY;
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    clampIn();
                    return true;
                default:
                    return true;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            canvas.drawColor(0x33000000);
            int color = warn ? 0xFFFF5A5F : Ui.ACCENT;

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(0x66518BFF);
            canvas.drawLine(cx, 0, cx, h, p);
            canvas.drawLine(0, cy, w, cy, p);

            int r = radiusPx();
            if (r > 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor((color & 0x00FFFFFF) | 0x22000000);
                canvas.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f * d);
                p.setColor(color);
                canvas.drawCircle(cx, cy, r, p);

                p.setStyle(Paint.Style.FILL);
                p.setTextSize(11 * d);
                p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(pct + "%" + (warn ? "  有键位重叠" : ""), cx, cy - r - 9 * d, p);
                p.setTextAlign(Paint.Align.LEFT);
            }

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f * d);
            p.setColor(0xCCFFFFFF);
            canvas.drawCircle(cx, cy, 10 * d, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            canvas.drawCircle(cx, cy, 3.5f * d, p);
        }
    }
}
