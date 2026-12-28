package com.keyflow;

import android.R;
import android.app.AlarmManager;
import android.app.Dialog;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.PointerIcon;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.KfDialog;
import com.keyflow.LayoutCode;
import com.keyflow.MapService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/* loaded from: classes.dex */
public class OverlayService extends Service {
    public static final String ACTION_POSITION = "com.keyflow.OVERLAY_POSITION";
    public static final String ACTION_REFRESH = "com.keyflow.OVERLAY_REFRESH";
    private static final String ACTION_RESTART = "com.keyflow.OVERLAY_RESTART";
    public static final String ACTION_START = "com.keyflow.OVERLAY_START";
    public static final String ACTION_STOP = "com.keyflow.OVERLAY_STOP";
    public static volatile OverlayService I = null;
    private static final int NOTIF_ID = 71;
    private JoystickView activeJoy;
    private FrameLayout batchBarHost;
    private TextView batchCoord;
    private String batchFg;
    private String batchLayout;
    private WindowManager.LayoutParams batchLp;
    private FrameLayout batchRoot;
    private BatchEditView batchView;
    private View bubble;
    private WindowManager.LayoutParams bubbleLp;
    private TextView capArrow;
    private LinearLayout capComboRow;
    private TextView capHint;
    private TextView capList;
    private WindowManager.LayoutParams capLp;
    private TextView capOk;
    private SeekBar capTrigBar;
    private LinearLayout capTrigBox;
    private TextView capTrigValue;
    private View capture;
    private View cross;
    private WindowManager.LayoutParams crossLp;
    private CrossView crossView;
    private View keyEdit;
    private WindowManager.LayoutParams keyEditLp;
    private MarkerLayer markerLayer;
    private View mousePad;
    private View multi;
    private FrameLayout multiCanvas;
    private String newKeyLayout;
    private View panel;
    private WindowManager.LayoutParams panelLp;
    private LinearLayout pickBar;
    private WindowManager.LayoutParams rangeLp;
    private View rangeRoot;
    private RangeView rangeView;
    private MapService.KeyCapture remapCapture;
    private LinearLayout selBar;
    private TextView selDel;
    private int sh;
    private View sheet;
    private WindowManager.LayoutParams sheetLp;
    private View sizePreview;
    private WindowManager.LayoutParams sizePreviewLp;
    private FrameLayout slideRoot;
    private TextView slideTip;
    private int sw;
    private MapService.KeyCapture wheelCapture;
    private View wheelEdit;
    private WindowManager.LayoutParams wheelEditLp;
    private WindowManager wm;
    static volatile int mouseEventCount = 0;
    static volatile float mouseLastDx = 0.0f;
    static volatile float mouseLastDy = 0.0f;
    static volatile long mouseLastAt = 0;
    static volatile boolean mouseCaptureOk = false;
    private static final String[] SLIDE_DIR = {"", "上", "下", "左", "右"};
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<View> joysticks = new ArrayList();
    private int pgX = -1;
    private int pgY = -1;
    private int pgW = 0;
    private int pgH = 0;
    private int pendingId = -1;
    private boolean captureLoop = false;
    private long lastMarkerAt = 0;
    private boolean bubbleDimmed = false;
    private final Runnable bubbleIdle = new Runnable() { // from class: com.keyflow.OverlayService.1
        @Override // java.lang.Runnable
        public void run() {
            if (OverlayService.this.bubble != null && Cfg.idleDimOn(OverlayService.this)) {
                if (OverlayService.this.panel != null || OverlayService.this.cross != null || OverlayService.this.rangeRoot != null || OverlayService.this.capture != null || OverlayService.this.sheet != null || OverlayService.this.multi != null || OverlayService.this.batchRoot != null) {
                    OverlayService.this.h.postDelayed(this, OverlayService.this.idleMs());
                    return;
                }
                OverlayService.this.bubbleDimmed = true;
                OverlayService.this.bubble.animate().cancel();
                OverlayService.this.bubble.animate().alpha(Cfg.idleDimAlpha(OverlayService.this) / 100.0f).setDuration(260L).start();
            }
        }
    };
    private String panelLayout = null;
    private boolean panelSelect = false;
    private final HashSet<Integer> panelSel = new HashSet<>();
    private final HashMap<Integer, TextView> selBoxes = new HashMap<>();
    private boolean mouseCaptured = false;
    private int posMode = 0;
    private final List<Chip> chips = new ArrayList();
    private final List<Integer> capKeys = new ArrayList();
    private int capCombo = 0;
    private int capMode = 1;
    private int capTrig = 0;
    private final TextView[] capChips = new TextView[2];
    private final TextView[] capModeChips = new TextView[2];
    private boolean captureSwipe = false;
    private final TextView[] slideRows = new TextView[5];

    private interface BatchEditListener {
        void onMove();

        void onSelect(int i);
    }

    private interface ValueSink {
        void on(int i);
    }

    public boolean uiShowing() {
        return (this.panel == null && this.keyEdit == null && this.wheelEdit == null && this.sizePreview == null && this.batchRoot == null) ? false : true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public long idleMs() {
        return Cfg.idleDimSec(this) * 1000;
    }

    public static void reloadIdleDim() {
        OverlayService overlayService = I;
        if (overlayService != null) {
            overlayService.wakeBubble();
        }
    }

    public static void start(Context context) {
        context.startForegroundService(new Intent(context, (Class<?>) OverlayService.class).setAction(ACTION_START));
    }

    public static void stop(Context context) {
        Cfg.setBool(context, "overlay_on", false);
        context.stopService(new Intent(context, (Class<?>) OverlayService.class));
    }

    public static void refresh(Context context) {
        try {
            context.startForegroundService(new Intent(context, (Class<?>) OverlayService.class).setAction(ACTION_REFRESH));
        } catch (Throwable th) {
        }
    }

    public static void position(Context context, int i, long j) {
        position(context, i, j, 0);
    }

    public static void position(Context context, int i, long j, int i2) {
        try {
            context.startForegroundService(new Intent(context, (Class<?>) OverlayService.class).setAction(ACTION_POSITION).putExtra("id", i).putExtra("delay", j).putExtra("mode", i2));
        } catch (Throwable th) {
        }
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        Ui.applyTheme(this);
        I = this;
        this.wm = (WindowManager) getSystemService("window");
        size();
        Cfg.setBool(this, "overlay_on", true);
        startForegroundCompat();
        if (!Settings.canDrawOverlays(this)) {
            Notif.toast(this, "没有悬浮窗权限");
            Cfg.setBool(this, "overlay_on", false);
            stopSelf();
        } else {
            addBubble();
            refreshMarkers();
            refreshJoysticks();
            MapService.refreshForeground("overlay-on");
            Diag.add("悬浮球已创建 " + this.sw + "x" + this.sh);
        }
    }

    private void startForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif(), 1073741824);
            } else {
                startForeground(NOTIF_ID, notif());
            }
        } catch (Throwable th) {
            Diag.add("前台通知失败 " + th);
            try {
                startForeground(NOTIF_ID, notif());
            } catch (Throwable th2) {
            }
        }
    }

    @Override // android.app.Service
    public void onTaskRemoved(Intent intent) {
        super.onTaskRemoved(intent);
        Diag.add("最近任务被划掉，悬浮窗继续运行");
        if (Cfg.overlayOn(this)) {
            startForegroundCompat();
            scheduleRestart(2500L);
        }
    }

    private void scheduleRestart(long j) {
        if (Cfg.overlayOn(this)) {
            try {
                long currentTimeMillis = System.currentTimeMillis();
                if (currentTimeMillis - Cfg.sp(this).getLong("overlay_restart_at", 0L) < 15000) {
                    return;
                }
                Cfg.sp(this).edit().putLong("overlay_restart_at", currentTimeMillis).apply();
                PendingIntent service = PendingIntent.getService(this, 9001, new Intent(this, (Class<?>) OverlayService.class).setAction(ACTION_RESTART), 201326592);
                AlarmManager alarmManager = (AlarmManager) getSystemService("alarm");
                if (alarmManager != null) {
                    alarmManager.set(0, currentTimeMillis + Math.max(0L, j), service);
                }
            } catch (Throwable th) {
                Diag.add("悬浮窗重启调度失败 " + th);
            }
        }
    }

    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            Cfg.setBool(this, "overlay_on", false);
            stopSelf();
            return 2;
        }
        if (ACTION_RESTART.equals(action)) {
            Cfg.setBool(this, "overlay_on", true);
            startForegroundCompat();
            refreshAll();
            return 1;
        }
        if (ACTION_REFRESH.equals(action)) {
            refreshAll();
            return 1;
        }
        if (ACTION_POSITION.equals(action) && intent != null) {
            final int intExtra = intent.getIntExtra("id", -1);
            final int intExtra2 = intent.getIntExtra("mode", 0);
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.OverlayService.2
                @Override // java.lang.Runnable
                public void run() {
                    OverlayService.this.startPositioning(intExtra, intExtra2);
                }
            }, Math.max(0L, intent.getLongExtra("delay", 0L)));
            return 1;
        }
        Cfg.setBool(this, "overlay_on", true);
        return 1;
    }

    @Override // android.app.Service
    public void onDestroy() {
        Diag.add("悬浮球关闭");
        boolean overlayOn = Cfg.overlayOn(this);
        if (this.mousePad != null) {
            try {
                this.mousePad.releasePointerCapture();
            } catch (Throwable th) {
            }
            remove(this.mousePad);
            this.mousePad = null;
        }
        this.mouseCaptured = false;
        if (!overlayOn) {
            Cfg.setBool(this, "overlay_on", false);
        }
        if (MapService.capture != null) {
            MapService.capture = null;
        }
        MapService.liveCapture = null;
        remove(this.multi);
        this.multi = null;
        this.multiCanvas = null;
        this.chips.clear();
        this.h.removeCallbacks(this.bubbleIdle);
        remove(this.bubble);
        this.bubble = null;
        remove(this.panel);
        this.panel = null;
        remove(this.cross);
        this.cross = null;
        closeWheelEdit();
        closeBatchEdit();
        closeSlideBox();
        remove(this.rangeRoot);
        this.rangeRoot = null;
        this.rangeView = null;
        remove(this.capture);
        this.capture = null;
        remove(this.sheet);
        this.sheet = null;
        clearJoysticks();
        clearMarkers();
        try {
            stopForeground(true);
        } catch (Throwable th2) {
        }
        if (overlayOn) {
            scheduleRestart(1500L);
        }
        I = null;
        super.onDestroy();
    }

    @Override // android.app.Service, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        size();
        if (this.bubble != null && this.bubbleLp != null) {
            this.bubbleLp.x = Cfg.clamp(this.bubbleLp.x, 0, Math.max(0, this.sw - this.bubbleLp.width));
            this.bubbleLp.y = Cfg.clamp(this.bubbleLp.y, 0, Math.max(0, this.sh - this.bubbleLp.height));
            safeUpdate(this.bubble, this.bubbleLp);
            saveBubblePos();
        }
        refreshAll();
        if (this.crossView != null) {
            this.crossView.clampIn();
        }
        if (this.rangeView != null) {
            this.rangeView.clampIn();
        }
    }

    private void size() {
        try {
            Point point = new Point();
            this.wm.getDefaultDisplay().getRealSize(point);
            this.sw = point.x;
            this.sh = point.y;
        } catch (Throwable th) {
            this.sw = getResources().getDisplayMetrics().widthPixels;
            this.sh = getResources().getDisplayMetrics().heightPixels;
        }
        if (this.sw <= 0) {
            this.sw = getResources().getDisplayMetrics().widthPixels;
        }
        if (this.sh <= 0) {
            this.sh = getResources().getDisplayMetrics().heightPixels;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int dp(float f) {
        return Math.round(f * getResources().getDisplayMetrics().density);
    }

    private int type() {
        return 2038;
    }

    private WindowManager.LayoutParams lp(int i, int i2, int i3) {
        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(i, i2, type(), i3, -3);
        layoutParams.gravity = 51;
        if (Build.VERSION.SDK_INT >= 28) {
            layoutParams.layoutInDisplayCutoutMode = 1;
        }
        return layoutParams;
    }

    private void remove(View view) {
        if (view == null) {
            return;
        }
        try {
            this.wm.removeView(view);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void safeUpdate(View view, WindowManager.LayoutParams layoutParams) {
        try {
            this.wm.updateViewLayout(view, layoutParams);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public GradientDrawable round(int i, float f, int i2, float f2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(f));
        if (i2 != 0) {
            gradientDrawable.setStroke(Math.max(1, dp(f2)), i2);
        }
        return gradientDrawable;
    }

    private TextView label(String str, float f, int i, boolean z) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(f);
        textView.setTextColor(i);
        if (z) {
            textView.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return textView;
    }

    private Notification notif() {
        Notif.ensureChannels(this);
        PendingIntent activity = PendingIntent.getActivity(this, 11, new Intent(this, (Class<?>) MainActivity.class).addFlags(268435456), 201326592);
        Notif.build(this, Notif.RUN_CHANNEL, "键流 · 悬浮窗运行中", "在游戏里点悬浮球定位键位", activity);
        PendingIntent service = PendingIntent.getService(this, 12, new Intent(this, (Class<?>) OverlayService.class).setAction(ACTION_STOP), 201326592);
        Notification.Builder builder = new Notification.Builder(this, Notif.RUN_CHANNEL);
        builder.setSmallIcon(R.drawable.ic_menu_mylocation).setContentTitle("键流 · 悬浮窗运行中").setContentText("在游戏里点悬浮球定位键位").setContentIntent(activity).setOngoing(true).setShowWhen(false).addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_menu_close_clear_cancel), "关闭悬浮窗", service).build());
        return builder.build();
    }

    private void addBubble() {
        final Bubble bubble = new Bubble(this);
        this.bubble = bubble;
        this.bubbleDimmed = false;
        bubble.setAlpha(1.0f);
        this.bubbleLp = lp(dp(44.0f), dp(44.0f), 520);
        int bubbleX = Cfg.bubbleX(this);
        int bubbleY = Cfg.bubbleY(this);
        if (bubbleX < 0) {
            bubbleX = this.sw - dp(72.0f);
        }
        if (bubbleY < 0) {
            bubbleY = (int) (this.sh * 0.36f);
        }
        this.bubbleLp.x = Cfg.clamp(bubbleX, 0, Math.max(0, this.sw - dp(58.0f)));
        this.bubbleLp.y = Cfg.clamp(bubbleY, 0, Math.max(0, this.sh - dp(58.0f)));
        bubble.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.OverlayService.3
            boolean moved;
            float ox;
            float oy;
            int sx;
            int sy;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.ox = motionEvent.getRawX();
                        this.oy = motionEvent.getRawY();
                        this.sx = OverlayService.this.bubbleLp.x;
                        this.sy = OverlayService.this.bubbleLp.y;
                        this.moved = false;
                        OverlayService.this.wakeBubble();
                        bubble.setPressed(true);
                        return true;
                    case 1:
                    case 3:
                        bubble.setPressed(false);
                        if (!this.moved) {
                            OverlayService.this.togglePanel();
                        } else {
                            OverlayService.this.saveBubblePos();
                        }
                        OverlayService.this.wakeBubble();
                        return true;
                    case 2:
                        int rawX = (int) (motionEvent.getRawX() - this.ox);
                        int rawY = (int) (motionEvent.getRawY() - this.oy);
                        if (!this.moved && (Math.abs(rawX) > OverlayService.this.dp(4.0f) || Math.abs(rawY) > OverlayService.this.dp(4.0f))) {
                            this.moved = true;
                            OverlayService.this.closePanel();
                        }
                        if (this.moved) {
                            OverlayService.this.bubbleLp.x = Cfg.clamp(this.sx + rawX, 0, Math.max(0, OverlayService.this.sw - OverlayService.this.bubbleLp.width));
                            OverlayService.this.bubbleLp.y = Cfg.clamp(this.sy + rawY, 0, Math.max(0, OverlayService.this.sh - OverlayService.this.bubbleLp.height));
                            OverlayService.this.safeUpdate(OverlayService.this.bubble, OverlayService.this.bubbleLp);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            this.wm.addView(this.bubble, this.bubbleLp);
            wakeBubble();
        } catch (Throwable th) {
            Diag.add("悬浮球添加失败 " + th);
            Notif.toast(this, "悬浮窗添加失败，请检查权限");
            Cfg.setBool(this, "overlay_on", false);
            stopSelf();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void wakeBubble() {
        this.h.removeCallbacks(this.bubbleIdle);
        if (this.bubble != null && this.bubbleDimmed) {
            this.bubbleDimmed = false;
            this.bubble.animate().cancel();
            this.bubble.animate().alpha(1.0f).setDuration(140L).start();
        }
        if (Cfg.idleDimOn(this)) {
            this.h.postDelayed(this.bubbleIdle, idleMs());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveBubblePos() {
        if (this.bubbleLp == null) {
            return;
        }
        Cfg.setInt(this, "bubble_x", this.bubbleLp.x);
        Cfg.setInt(this, "bubble_y", this.bubbleLp.y);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void togglePanel() {
        if (this.sheet != null) {
            closeSheet();
            this.panelLayout = null;
            this.panelSelect = false;
            this.panelSel.clear();
            closePanel();
            return;
        }
        if (this.panel != null) {
            this.panelLayout = null;
            this.panelSelect = false;
            this.panelSel.clear();
            closePanel();
            return;
        }
        openPanel();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openPanel() {
        boolean z;
        int i;
        GradientDrawable overAccentGrad;
        Ui.applyTheme(this);
        MapService.refreshForeground("panel");
        closePanel();
        int min = Math.min(dp(268.0f), this.sw - dp(24.0f));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(14.0f), dp(14.0f), dp(14.0f), dp(10.0f));
        String appName = appName(MapService.fgStatic());
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        float f = 12.0f;
        TextView label = label("●", 12.0f, -14829228, false);
        TextView label2 = label("键流", 14.0f, -15263972, true);
        StringBuilder append = new StringBuilder().append("  ");
        if (appName == null) {
            appName = "当前应用";
        }
        TextView label3 = label(append.append(appName).toString(), 11.0f, -9539974, false);
        label3.setSingleLine(true);
        linearLayout2.addView(label);
        linearLayout2.addView(label2);
        linearLayout2.addView(label3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (this.panelLayout != null) {
            TrashView trashView = new TrashView(this);
            trashView.setPadding(dp(6.0f), dp(2.0f), dp(2.0f), dp(2.0f));
            trashView.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.panelSelect = !OverlayService.this.panelSelect;
                    if (!OverlayService.this.panelSelect) {
                        OverlayService.this.panelSel.clear();
                    }
                    OverlayService.this.openPanel();
                }
            });
            linearLayout2.addView(trashView, new LinearLayout.LayoutParams(dp(34.0f), dp(34.0f)));
        }
        linearLayout.addView(linearLayout2);
        TextView label4 = label("只显示当前应用的键位；点一个定位；长按换模式或删除摇杆", 10.5f, -7697768, false);
        label4.setPadding(0, dp(4.0f), 0, dp(8.0f));
        linearLayout.addView(label4);
        final String fgStatic = MapService.fgStatic();
        if (fgStatic != null && fgStatic.length() > 0 && !fgStatic.equals(getPackageName())) {
            z = true;
        } else {
            z = false;
        }
        List<String> layouts = z ? Cfg.layouts(this, fgStatic) : null;
        final String activeLayout = z ? Cfg.activeLayout(this, fgStatic) : "";
        label4.setText(z ? "点一个键位定位；长按换模式 / 删除" : "已配置的应用，点一行直接跳过去");
        if (!z) {
            linearLayout.addView(appListRows());
        } else if (this.panelLayout == null) {
            WrapRow wrapRow = new WrapRow(this);
            wrapRow.setPadding(0, 0, 0, dp(2.0f));
            for (final String str : layouts) {
                boolean equals = str.equals(activeLayout);
                TextView pill = Ui.pill(this, str, equals ? -1 : -11842726, equals ? Ui.OVER_ACCENT : -921607);
                if (equals) {
                    pill.setBackground(Ui.overAccentGrad(this, 9.0f));
                }
                pill.setTextSize(f);
                pill.setPadding(dp(f), dp(6.0f), dp(f), dp(6.0f));
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
                layoutParams.rightMargin = dp(6.0f);
                pill.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.5
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        OverlayService.this.panelLayout = str;
                        OverlayService.this.panelSelect = false;
                        OverlayService.this.panelSel.clear();
                        OverlayService.this.openPanel();
                    }
                });
                pill.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.OverlayService.6
                    @Override // android.view.View.OnLongClickListener
                    public boolean onLongClick(View view) {
                        OverlayService.this.showLayoutMenu(fgStatic, str);
                        return true;
                    }
                });
                wrapRow.addView(pill, layoutParams);
                f = 12.0f;
            }
            TextView pill2 = Ui.pill(this, "＋ 新方案", -12619808, -1380865);
            pill2.setTextSize(12.0f);
            pill2.setPadding(dp(12.0f), dp(6.0f), dp(12.0f), dp(6.0f));
            pill2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.7
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.newLayoutPanel(fgStatic);
                }
            });
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.leftMargin = dp(6.0f);
            wrapRow.addView(pill2, layoutParams2);
            linearLayout.addView(wrapRow);
            TextView label5 = label("点一套方案进去看键位；长按可复制 / 重命名 / 删除", 10.0f, -7697768, false);
            label5.setPadding(dp(4.0f), dp(6.0f), 0, 0);
            linearLayout.addView(label5);
        } else {
            TextView label6 = label("‹ 方案列表", 12.0f, Ui.OVER_ACCENT, true);
            label6.setPadding(dp(4.0f), dp(4.0f), 0, dp(8.0f));
            label6.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.8
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.panelLayout = null;
                    OverlayService.this.panelSelect = false;
                    OverlayService.this.panelSel.clear();
                    OverlayService.this.openPanel();
                }
            });
            linearLayout.addView(label6);
            ArrayList arrayList = new ArrayList();
            ArrayList arrayList2 = new ArrayList();
            for (MapItem mapItem : Cfg.items(this)) {
                if (mapItem.kind != 1 && mapItem.kind != 3 && mapItem.enabled && (mapItem.kind != 0 || mapItem.dir <= 0)) {
                    if (mapItem.matches(fgStatic) && this.panelLayout.equals(mapItem.layout)) {
                        if (mapItem.kind == 2) {
                            if (arrayList.isEmpty()) {
                                arrayList.add(mapItem);
                            } else if (!((MapItem) arrayList.get(0)).positioned() && mapItem.positioned()) {
                                arrayList.set(0, mapItem);
                            }
                        } else {
                            arrayList2.add(mapItem);
                        }
                    }
                }
            }
            if (arrayList.isEmpty() && arrayList2.isEmpty()) {
                TextView label7 = label("这套方案还没有键位", 12.0f, -7697768, false);
                label7.setPadding(dp(4.0f), dp(8.0f), 0, dp(8.0f));
                linearLayout.addView(label7);
            } else {
                Iterator it = arrayList.iterator();
                while (it.hasNext()) {
                    linearLayout.addView(keyRow((MapItem) it.next()));
                }
                Iterator it2 = arrayList2.iterator();
                while (it2.hasNext()) {
                    linearLayout.addView(keyRow((MapItem) it2.next()));
                }
            }
        }
        View view = new View(this);
        view.setBackgroundColor(-1184778);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, dp(1.0f));
        layoutParams3.topMargin = dp(6.0f);
        layoutParams3.bottomMargin = dp(4.0f);
        linearLayout.addView(view, layoutParams3);
        linearLayout.addView(panelSection("按键"));
        if (z) {
            linearLayout.addView(actionRow("＋", "新增键位", "普通按键 / 摇杆 / 视野滑动", new View.OnClickListener() { // from class: com.keyflow.OverlayService.9
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    OverlayService.this.showAddChoiceSheet();
                }
            }));
            if (this.panelLayout == null) {
                linearLayout.addView(actionRow("▦", "批量修改键位", "拖动屏幕上的键位调整位置", new View.OnClickListener() { // from class: com.keyflow.OverlayService.10
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        OverlayService.this.startBatchEdit(fgStatic, OverlayService.this.panelLayout != null ? OverlayService.this.panelLayout : activeLayout);
                    }
                }));
            }
            if (this.panelLayout != null) {
                final String str2 = this.panelLayout;
                linearLayout.addView(actionRow("↗", "生成键位码", "备份 / 迁移「" + str2 + "」里的键位", new View.OnClickListener() { // from class: com.keyflow.OverlayService.11
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        OverlayService.this.exportLayoutCode(fgStatic, str2);
                    }
                }));
                linearLayout.addView(actionRow("↘", "导入键位码", "粘贴 KF1- 开头的码，写进「" + str2 + "」", new View.OnClickListener() { // from class: com.keyflow.OverlayService.12
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        OverlayService.this.importLayoutCode(fgStatic, str2);
                    }
                }));
                linearLayout.addView(actionRow("⌘", "方案热键", "当前：" + Hotkeys.get(this, fgStatic, str2).label() + " · 按下就切到「" + str2 + "」", new View.OnClickListener() { // from class: com.keyflow.OverlayService.13
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        int i2;
                        int i3;
                        int i4;
                        if (OverlayService.this.panelLp != null) {
                            i2 = OverlayService.this.panelLp.x;
                            i3 = Math.max(OverlayService.this.dp(8.0f), OverlayService.this.panelLp.y);
                            i4 = OverlayService.this.panelLp.width;
                        } else {
                            i2 = 0;
                            i3 = 0;
                            i4 = 0;
                        }
                        HotkeySheet.showAt(OverlayService.this, true, i2, i3, i4, fgStatic, str2, new Runnable() { // from class: com.keyflow.OverlayService.13.1
                            @Override // java.lang.Runnable
                            public void run() {
                                OverlayService.this.openPanel();
                                OverlayService.this.refreshAll();
                            }
                        });
                    }
                }));
            }
        }
        final MapItem findViewItem = findViewItem();
        boolean z2 = findViewItem != null && findViewItem.vinput == 1;
        if (this.panelLayout == null) {
            final Switch r5 = new Switch(this);
            Ui.tintSwitch(r5);
            r5.setChecked(Cfg.showMarkers(this));
            r5.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.OverlayService.14
                @Override // android.widget.CompoundButton.OnCheckedChangeListener
                public void onCheckedChanged(CompoundButton compoundButton, boolean z3) {
                    Cfg.setBool(OverlayService.this, "markers", z3);
                    Cfg.setBool(OverlayService.this, "auto_hide", !z3);
                    OverlayService.this.refreshMarkers();
                    if (z3) {
                        OverlayService.this.closePanel();
                    }
                }
            });
            LinearLayout actionRow = actionRow("◉", "显示键位点", "在屏幕上标出已定位的键位", null);
            actionRow.addView(r5, new LinearLayout.LayoutParams(-2, -2));
            actionRow.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.15
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    r5.setChecked(!r5.isChecked());
                }
            });
            linearLayout.addView(actionRow);
        }
        if (this.panelLayout == null && z && findViewItem != null) {
            linearLayout.addView(panelSection("鼠标"));
            boolean z3 = findViewItem.vinput == 1;
            linearLayout.addView(actionRow("⇄", "滑动模式：" + (z3 ? "鼠标滑动" : "键盘滑动"), "点一下切换键盘 / 鼠标", new View.OnClickListener() { // from class: com.keyflow.OverlayService.16
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    findViewItem.vinput = findViewItem.vinput == 1 ? 0 : 1;
                    Cfg.upsert(OverlayService.this, findViewItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    OverlayService.this.openPanel();
                    Notif.toast(OverlayService.this, findViewItem.vinput == 1 ? "当前为鼠标滑动模式" : "当前为键盘滑动模式");
                }
            }));
            if (!z3) {
                linearLayout.addView(actionRow("◎", "键盘滑动范围", "键盘滑动转视角的圆心和范围，越界会绕到圆心对面", new View.OnClickListener() { // from class: com.keyflow.OverlayService.17
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        OverlayService.this.startViewRangePos();
                    }
                }));
            }
            if (!z3) {
                linearLayout.addView(actionRow("⇢", "滑动按键", "在游戏里直接配方向和灵敏度，不跳出去", new View.OnClickListener() { // from class: com.keyflow.OverlayService.18
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        OverlayService.this.startSlideBox();
                    }
                }));
            }
        }
        if (this.panelLayout == null && z && z2) {
            linearLayout.addView(actionRow("▣", this.mouseCaptured ? "取消接管" : "接管鼠标", this.mouseCaptured ? "鼠标正被键流接管，点一下还给系统" : "点一下，移动鼠标转视角；游戏本身认鼠标的话不用接管", new View.OnClickListener() { // from class: com.keyflow.OverlayService.19
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    if (!OverlayService.this.mouseCaptured) {
                        OverlayService.this.startMouseCapture();
                    } else {
                        OverlayService.this.stopMouseCapture();
                    }
                }
            }));
            linearLayout.addView(actionRow("◎", "鼠标移动范围", "在屏幕上圈出鼠标能活动的范围，和按键重叠会变红", new View.OnClickListener() { // from class: com.keyflow.OverlayService.20
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    OverlayService.this.startMouseRangePos();
                }
            }));
        }
        if (this.panelLayout == null) {
            linearLayout.addView(panelSection("悬浮窗"));
        }
        if (this.panelLayout == null) {
            linearLayout.addView(actionRow("▸", "打开键流", "编辑模式、时序、诊断", new View.OnClickListener() { // from class: com.keyflow.OverlayService.21
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    OverlayService.this.startActivity(new Intent(OverlayService.this, (Class<?>) MainActivity.class).addFlags(268435456));
                    OverlayService.this.closePanel();
                    Cfg.setBool(OverlayService.this, "overlay_on", false);
                    OverlayService.this.stopSelf();
                }
            }));
        }
        if (this.panelLayout == null) {
            linearLayout.addView(actionRow("×", "关闭悬浮窗", "游戏里就不会再显示这个球", new View.OnClickListener() { // from class: com.keyflow.OverlayService.22
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    Cfg.setBool(OverlayService.this, "overlay_on", false);
                    OverlayService.this.stopSelf();
                }
            }));
        }
        this.selBar = null;
        this.selDel = null;
        this.pickBar = null;
        if (this.panelSelect) {
            LinearLayout linearLayout3 = new LinearLayout(this);
            linearLayout3.setOrientation(0);
            TextView label8 = label("取消", 13.0f, -9539974, true);
            label8.setGravity(17);
            label8.setBackground(round(-987398, 12.0f, 0, 0.0f));
            TextView label9 = label("删除 " + this.panelSel.size(), 13.0f, -1, true);
            label9.setGravity(17);
            label9.setBackground(round(-1750963, 12.0f, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(0, dp(42.0f), 1.0f);
            LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(0, dp(42.0f), 1.0f);
            layoutParams5.leftMargin = dp(8.0f);
            linearLayout3.addView(label8, layoutParams4);
            linearLayout3.addView(label9, layoutParams5);
            this.selBar = linearLayout3;
            this.selDel = label9;
            label8.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.23
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    OverlayService.this.panelSelect = false;
                    OverlayService.this.panelSel.clear();
                    OverlayService.this.openPanel();
                }
            });
            label9.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.24
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    int size = OverlayService.this.panelSel.size();
                    List<MapItem> items = Cfg.items(OverlayService.this);
                    for (int size2 = items.size() - 1; size2 >= 0; size2--) {
                        if (OverlayService.this.panelSel.contains(Integer.valueOf(items.get(size2).id))) {
                            items.remove(size2);
                        }
                    }
                    Cfg.saveItems(OverlayService.this, items);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    OverlayService.this.panelSelect = false;
                    OverlayService.this.panelSel.clear();
                    OverlayService.this.refreshAll();
                    OverlayService.this.openPanel();
                    Notif.toast(OverlayService.this, "已删除 " + size + " 个键位");
                }
            });
        }
        if (this.panelLayout != null && !this.panelSelect && z) {
            LinearLayout linearLayout4 = new LinearLayout(this);
            linearLayout4.setOrientation(0);
            TextView label10 = label("取消", 13.0f, -9539974, true);
            label10.setGravity(17);
            label10.setBackground(round(-987398, 12.0f, 0, 0.0f));
            final String str3 = this.panelLayout;
            boolean equals2 = str3.equals(activeLayout);
            TextView label11 = label(equals2 ? "当前方案" : "选择此方案", 13.0f, -1, true);
            label11.setGravity(17);
            if (equals2) {
                i = 0;
                overAccentGrad = round(-6643531, 12.0f, 0, 0.0f);
            } else {
                i = 0;
                overAccentGrad = Ui.overAccentGrad(this, 12.0f);
            }
            label11.setBackground(overAccentGrad);
            LinearLayout.LayoutParams layoutParams6 = new LinearLayout.LayoutParams(i, dp(42.0f), 1.0f);
            LinearLayout.LayoutParams layoutParams7 = new LinearLayout.LayoutParams(i, dp(42.0f), 2.0f);
            layoutParams7.leftMargin = dp(8.0f);
            linearLayout4.addView(label10, layoutParams6);
            linearLayout4.addView(label11, layoutParams7);
            label10.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.25
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    OverlayService.this.panelLayout = null;
                    OverlayService.this.openPanel();
                }
            });
            if (!equals2) {
                label11.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.26
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view2) {
                        Cfg.switchLayout(OverlayService.this, fgStatic, str3);
                        Notif.toast(OverlayService.this, "已切换到「" + str3 + "」");
                        OverlayService.this.openPanel();
                    }
                });
            }
            this.pickBar = linearLayout4;
        }
        ScrollView scroll = Ui.scroll(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
        linearLayout.measure(View.MeasureSpec.makeMeasureSpec(min, 1073741824), 0);
        int max = Math.max(dp(200.0f), this.sh - dp(24.0f));
        int measuredHeight = linearLayout.getMeasuredHeight();
        LinearLayout linearLayout5 = this.selBar != null ? this.selBar : this.pickBar;
        int dp = linearLayout5 != null ? dp(58.0f) : 0;
        if (measuredHeight > 0) {
            max = Math.min(measuredHeight + dp, max);
        }
        LinearLayout linearLayout6 = new LinearLayout(this);
        linearLayout6.setOrientation(1);
        linearLayout6.setBackground(round(-385875969, 22.0f, 1728053247, 1.0f));
        linearLayout6.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        if (linearLayout5 != null) {
            linearLayout5.setPadding(dp(12.0f), dp(4.0f), dp(12.0f), dp(10.0f));
            linearLayout6.addView(linearLayout5, new LinearLayout.LayoutParams(-1, -2));
        }
        this.panel = linearLayout6;
        this.panelLp = lp(min, max, 520);
        int i2 = this.bubbleLp.x;
        int i3 = this.bubbleLp.y;
        int i4 = this.bubbleLp.width;
        int i5 = this.bubbleLp.height;
        int dp2 = i2 + i4 + dp(10.0f);
        int dp3 = (i2 - min) - dp(10.0f);
        if (dp2 + min > this.sw - dp(8.0f)) {
            if (dp3 >= dp(8.0f)) {
                dp2 = dp3;
            } else {
                dp2 = (i2 + (i4 / 2)) - (min / 2);
                int i6 = i5 + i3;
                i3 = (dp(10.0f) + i6) + max <= this.sh - dp(8.0f) ? i6 + dp(10.0f) : (i3 - max) - dp(10.0f);
            }
        }
        this.panelLp.x = Cfg.clamp(dp2, dp(8.0f), Math.max(dp(8.0f), (this.sw - min) - dp(8.0f)));
        this.panelLp.y = Cfg.clamp(i3, dp(8.0f), Math.max(dp(8.0f), (this.sh - max) - dp(8.0f)));
        int i7 = this.panelLp.x;
        int i8 = this.panelLp.y;
        this.pgX = i7;
        this.pgY = i8;
        this.pgW = min;
        this.pgH = max;
        try {
            this.wm.addView(this.panel, this.panelLp);
        } catch (Throwable th) {
            Diag.add("面板添加失败 " + th);
            this.panel = null;
        }
        refreshMarkers();
        refreshMousePad();
    }

    void refreshAllAndPad() {
        refreshMousePad();
    }

    /* JADX WARN: Code restructure failed: missing block: B:14:0x0033, code lost:
    
        r2 = new com.keyflow.MapItem();
        r2.id = com.keyflow.Cfg.nextId(r5);
        r2.kind = 3;
        r2.keyCode = -1;
        r2.mode = 1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:15:0x0046, code lost:
    
        if (r0 == null) goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:17:0x004c, code lost:
    
        if (r0.length() <= 0) goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:19:0x0056, code lost:
    
        if (r0.equals(getPackageName()) != false) goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:20:0x0058, code lost:
    
        r2.pkgs = r0;
        r2.layout = com.keyflow.Cfg.activeLayout(r5, r0);
     */
    /* JADX WARN: Code restructure failed: missing block: B:21:0x0060, code lost:
    
        com.keyflow.Cfg.upsert(r5, r2);
     */
    /* JADX WARN: Code restructure failed: missing block: B:22:0x0065, code lost:
    
        if (com.keyflow.MapService.I == null) goto L27;
     */
    /* JADX WARN: Code restructure failed: missing block: B:23:0x0067, code lost:
    
        com.keyflow.MapService.I.reload();
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private void startView() {
        MapItem mapItem;
        String fgStatic = MapService.fgStatic();
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (true) {
            if (!it.hasNext()) {
                mapItem = null;
                break;
            }
            mapItem = it.next();
            if (mapItem.kind == 3 && (fgStatic == null || fgStatic.length() <= 0 || mapItem.matches(fgStatic))) {
                break;
            }
        }
        closePanel();
        startPositioning(mapItem.id);
        Notif.toast(this, "把准星拖到视野中心");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closePanel() {
        closeKeyEdit();
        closeWheelEdit();
        closeBatchEdit();
        closeSheet();
        KfDialog.dismissAll();
        if (this.panel != null) {
            remove(this.panel);
            this.panel = null;
        }
        refreshMarkers();
        refreshJoysticks();
    }

    private void pageGeometry(WindowManager.LayoutParams layoutParams, int i) {
        if (this.pgW > 0) {
            i = this.pgW;
        }
        layoutParams.width = i;
        layoutParams.x = this.pgX >= 0 ? this.pgX : Math.max(dp(8.0f), (this.sw - layoutParams.width) - dp(10.0f));
        layoutParams.y = this.pgY >= 0 ? this.pgY : Math.max(dp(10.0f), this.sh / 5);
        if (this.pgH > 0) {
            layoutParams.height = this.pgH;
        }
    }

    private void slideInPage(View view, WindowManager.LayoutParams layoutParams) {
        view.setTranslationX(layoutParams.width > 0 ? layoutParams.width : dp(280.0f));
        view.animate().cancel();
        view.animate().translationX(0.0f).setDuration(220L).setInterpolator(new DecelerateInterpolator(1.8f)).start();
    }

    private View appListRows() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind != 1 && mapItem.kind != 2 && mapItem.kind != 3) {
                String trim = (mapItem.pkgs == null || mapItem.pkgs.trim().length() == 0) ? "" : mapItem.pkgs.trim();
                Integer num = (Integer) linkedHashMap.get(trim);
                linkedHashMap.put(trim, Integer.valueOf(num == null ? 1 : num.intValue() + 1));
            }
        }
        for (String str : Cfg.knownPkgs(this)) {
            if (!str.equals(getPackageName()) && !linkedHashMap.containsKey(str)) {
                linkedHashMap.put(str, 0);
            }
        }
        if (linkedHashMap.isEmpty()) {
            TextView label = label("还没有配置过键位", 12.0f, -7697768, false);
            label.setPadding(dp(4.0f), dp(8.0f), 0, dp(8.0f));
            linearLayout.addView(label);
            return linearLayout;
        }
        for (String str2 : (java.util.Set<String>) (java.util.Set) linkedHashMap.keySet()) {
            LinearLayout linearLayout2 = new LinearLayout(this);
            linearLayout2.setOrientation(0);
            linearLayout2.setGravity(16);
            linearLayout2.setPadding(dp(8.0f), dp(10.0f), dp(8.0f), dp(10.0f));
            linearLayout2.setBackground(round(257002495, 10.0f, 0, 0.0f));
            TextView label2 = label(str2.length() == 0 ? "全部应用" : appName(str2), 13.0f, -15263972, true);
            label2.setSingleLine(true);
            linearLayout2.addView(label2, new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayout2.addView(label(linkedHashMap.get(str2) + " 个", 10.5f, -7697768, false));
            linearLayout2.addView(label("  跳转 ›", 11.0f, Ui.OVER_ACCENT, true));
            linearLayout2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.27
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.jumpApp(str2);
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.bottomMargin = dp(6.0f);
            linearLayout.addView(linearLayout2, layoutParams);
        }
        return linearLayout;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void jumpApp(String str) {
        closePanel();
        if (str.length() == 0) {
            Notif.toast(this, "「全部应用」不限应用，直接去游戏里用");
            return;
        }
        try {
            Intent launchIntentForPackage = getPackageManager().getLaunchIntentForPackage(str);
            if (launchIntentForPackage == null) {
                Notif.toast(this, "打不开这个应用");
            } else {
                launchIntentForPackage.addFlags(268435456);
                startActivity(launchIntentForPackage);
            }
        } catch (Throwable th) {
            Notif.toast(this, "启动失败");
        }
    }

    private TextView selBox(boolean z) {
        TextView label = label("", 15.0f, -1750963, true);
        label.setGravity(17);
        setSelBox(label, z);
        return label;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setSelBox(TextView textView, boolean z) {
        GradientDrawable round;
        if (textView == null) {
            return;
        }
        textView.setText(z ? "✓" : "");
        textView.setTextColor(-1750963);
        if (z) {
            round = round(585451597, 6.0f, -1750963, 1.0f);
        } else {
            round = round(0, 6.0f, -1722708993, 1.0f);
        }
        textView.setBackground(round);
    }

    private TextView panelSection(String str) {
        TextView label = label(str, 10.0f, -6645840, true);
        label.setLetterSpacing(0.08f);
        label.setPadding(dp(4.0f), dp(10.0f), 0, dp(1.0f));
        return label;
    }

    private LinearLayout actionRow(String str, String str2, String str3, View.OnClickListener onClickListener) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setPadding(dp(6.0f), dp(9.0f), dp(6.0f), dp(9.0f));
        TextView label = label(str, 15.0f, Ui.OVER_ACCENT, true);
        label.setGravity(17);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setGravity(17);
        linearLayout2.setBackground(round(-987398, 10.0f, 0, 0.0f));
        linearLayout2.addView(label, new LinearLayout.LayoutParams(dp(30.0f), dp(30.0f)));
        linearLayout.addView(linearLayout2);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(dp(10.0f), 0, dp(6.0f), 0);
        TextView label2 = label(str2, 13.0f, -15263972, true);
        TextView label3 = label(str3, 10.5f, -7697768, false);
        linearLayout3.addView(label2);
        linearLayout3.addView(label3);
        linearLayout.addView(linearLayout3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (onClickListener != null) {
            linearLayout.setOnClickListener(onClickListener);
        }
        return linearLayout;
    }

    void refreshMousePad() {
    }

    private MapItem findViewItem() {
        String fgStatic = MapService.fgStatic();
        if (fgStatic == null || fgStatic.length() == 0 || fgStatic.equals(getPackageName())) {
            return null;
        }
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 3 && mapItem.enabled && mapItem.matches(fgStatic) && mapItem.vinput == 1 && Cfg.active(mapItem, this, fgStatic)) {
                return mapItem;
            }
        }
        for (MapItem mapItem2 : Cfg.items(this)) {
            if (mapItem2.kind == 3 && mapItem2.enabled && mapItem2.matches(fgStatic)) {
                return mapItem2;
            }
        }
        return null;
    }

    void onForegroundChangedForCapture(String str) {
        if (this.mouseCaptured && findViewItem2(str) == null) {
            if (this.mousePad != null) {
                try {
                    this.mousePad.releasePointerCapture();
                } catch (Throwable th) {
                }
                remove(this.mousePad);
                this.mousePad = null;
            }
            this.mouseCaptured = false;
            Diag.add("离开目标应用，自动释放鼠标");
        }
    }

    private MapItem findViewItem2(String str) {
        if (str == null || str.length() == 0) {
            return null;
        }
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 3 && mapItem.vinput == 1 && mapItem.enabled && mapItem.matches(str)) {
                return mapItem;
            }
        }
        return null;
    }

    public static boolean mouseCapturedNow() {
        OverlayService overlayService = I;
        return overlayService != null && overlayService.mouseCaptured;
    }

    void stopMouseCapture() {
        if (this.mousePad != null) {
            try {
                this.mousePad.releasePointerCapture();
            } catch (Throwable th) {
            }
            try {
                this.mousePad.setPointerIcon(null);
            } catch (Throwable th2) {
            }
            remove(this.mousePad);
            this.mousePad = null;
        }
        this.mouseCaptured = false;
        mouseCaptureOk = false;
        Notif.toast(this, "已取消接管。鼠标会重新变成普通指针（游戏支持的话可以直接按住左键拖视野）");
        openPanel();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startMouseCapture() {
        if (findViewItem() == null) {
            Notif.toast(this, "没有视野滑动：鼠标按键能映射，但不会转视角");
        }
        closePanel();
        if (this.mousePad != null) {
            return;
        }
        mouseEventCount = 0;
        mouseLastDy = 0.0f;
        mouseLastDx = 0.0f;
        mouseLastAt = 0L;
        mouseCaptureOk = false;
        final MousePadView mousePadView = new MousePadView(this);
        mousePadView.setFocusable(true);
        mousePadView.setFocusableInTouchMode(true);
        WindowManager.LayoutParams lp = lp(dp(48.0f), dp(48.0f), 32);
        lp.gravity = 51;
        lp.x = this.sw - dp(60.0f);
        lp.y = (this.sh / 2) - dp(24.0f);
        try {
            this.wm.addView(mousePadView, lp);
            this.mousePad = mousePadView;
            mousePadView.post(new Runnable() { // from class: com.keyflow.OverlayService.28
                @Override // java.lang.Runnable
                public void run() {
                    mousePadView.requestFocus();
                    mousePadView.requestFocusFromTouch();
                }
            });
            tryCapture(mousePadView, 0);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void tryCapture(final MousePadView mousePadView, final int i) {
        this.h.postDelayed(new Runnable() { // from class: com.keyflow.OverlayService.29
            @Override // java.lang.Runnable
            public void run() {
                if (OverlayService.this.mousePad != mousePadView) {
                    return;
                }
                boolean ok;
                try {
                    mousePadView.requestFocus();
                    mousePadView.requestPointerCapture();
                    ok = mousePadView.hasPointerCapture();
                } catch (Throwable th) {
                    ok = false;
                    Diag.add("指针捕获失败(" + i + ") " + th);
                }
                if (ok) {
                    try {
                        mousePadView.setPointerIcon(PointerIcon.getSystemIcon(OverlayService.this, 0));
                    } catch (Throwable th) {
                    }
                }
                if (!ok && i < 3) {
                    OverlayService.this.tryCapture(mousePadView, i + 1);
                    return;
                }
                if (!ok) {
                    OverlayService.this.mouseCaptured = false;
                    Notif.toast(OverlayService.this, "这台设备不给捕获指针，只能用普通鼠标（按住左键拖视野）");
                    Diag.add("指针捕获没成功，已放弃");
                } else {
                    mousePadView.setAlpha(0.0f);
                    OverlayService.this.mouseCaptured = true;
                    Notif.toast(OverlayService.this, "已接管鼠标：移动鼠标转视角；没反应就再点一次取消接管");
                    Diag.add("已接管鼠标，等待移动事件");
                    OverlayService.this.h.postDelayed(new Runnable() { // from class: com.keyflow.OverlayService.29.1
                        @Override // java.lang.Runnable
                        public void run() {
                            if (OverlayService.this.mousePad != mousePadView || OverlayService.mouseEventCount > 0) {
                                return;
                            }
                            Diag.add("接管了鼠标但没收到任何移动数据");
                            Notif.toast(OverlayService.this, "没收到鼠标移动数据：这台设备的捕获指针可能不兼容，先取消接管试试");
                        }
                    }, 4000L);
                }
            }
        }, i == 0 ? 260L : 600L);
    }

    class MousePadView extends View {
        private boolean hasLast;
        private float lastX;
        private float lastY;
        private final Paint p;

        MousePadView(Context context) {
            super(context);
            this.p = new Paint(1);
            this.hasLast = false;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float min = Math.min(getWidth(), getHeight()) / 2.0f;
            this.p.setColor(-867070977);
            canvas.drawCircle(min, min, min, this.p);
            this.p.setColor(-1);
            this.p.setTextSize(0.85f * min);
            this.p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("鼠", min, (0.3f * min) + min, this.p);
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            if (motionEvent.getAction() == 1) {
                try {
                    requestPointerCapture();
                    setPointerIcon(PointerIcon.getSystemIcon(getContext(), 0));
                    Notif.toast(getContext(), "已接管鼠标，移动鼠标转视角；按返回键退出");
                } catch (Throwable th) {
                    Notif.toast(getContext(), "这台设备不支持接管鼠标");
                }
            }
            return true;
        }

        @Override // android.view.View
        public boolean onCapturedPointerEvent(MotionEvent motionEvent) {
            int mouseCode;
            int i;
            int actionMasked = motionEvent.getActionMasked();
            boolean z = actionMasked == 2 || actionMasked == 7;
            if ((actionMasked == 11 || actionMasked == 12) && (mouseCode = Keys.mouseCode(motionEvent.getActionButton())) != 0 && MapService.I != null) {
                String str = "鼠标";
                try {
                    i = motionEvent.getDeviceId();
                    try {
                        InputDevice device = InputDevice.getDevice(i);
                        if (device != null && device.getName() != null && device.getName().length() > 0) {
                            str = device.getName();
                        }
                    } catch (Throwable th) {
                    }
                } catch (Throwable th2) {
                    i = -1;
                }
                MapService.I.mouseButton(mouseCode, actionMasked == 11, i, str);
            }
            if (z || actionMasked == 11 || actionMasked == 12) {
                MapService.mouseLeftDown = (motionEvent.getButtonState() & 1) != 0;
            }
            float axisValue = motionEvent.getAxisValue(27);
            float axisValue2 = motionEvent.getAxisValue(28);
            if (z && axisValue == 0.0f && axisValue2 == 0.0f) {
                axisValue = motionEvent.getAxisValue(0);
                axisValue2 = motionEvent.getAxisValue(1);
            }
            if (z && axisValue == 0.0f && axisValue2 == 0.0f && this.hasLast) {
                axisValue = motionEvent.getX() - this.lastX;
                axisValue2 = motionEvent.getY() - this.lastY;
            }
            this.lastX = motionEvent.getX();
            this.lastY = motionEvent.getY();
            this.hasLast = true;
            if (z) {
                OverlayService.mouseEventCount++;
                OverlayService.mouseLastDx = axisValue;
                OverlayService.mouseLastDy = axisValue2;
                OverlayService.mouseLastAt = SystemClock.uptimeMillis();
                OverlayService.mouseCaptureOk = true;
            }
            if (z) {
                mousePanSafely(axisValue, axisValue2);
            } else if (MapService.I != null) {
                MapService.I.mousePan(0.0f, 0.0f);
            }
            return true;
        }

        private void mousePanSafely(float f, float f2) {
            if (MapService.I != null) {
                MapService.I.mousePan(f, f2);
            }
        }
    }

    static class TrashView extends View {
        private final Paint p;

        TrashView(Context context) {
            super(context);
            this.p = new Paint(1);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            this.p.setColor(-53971);
            this.p.setStyle(Paint.Style.FILL);
            float f = 0.52f * width;
            float f2 = (width - f) / 2.0f;
            float f3 = f2 + f;
            float f4 = 0.34f * height;
            float f5 = (0.56f * height) + f4;
            Path path = new Path();
            path.moveTo(f2, f4);
            path.lineTo(f3, f4);
            float f6 = f * 0.12f;
            path.lineTo(f3 - f6, f5);
            path.lineTo(f6 + f2, f5);
            path.close();
            canvas.drawPath(path, this.p);
            float f7 = width * 0.08f;
            float f8 = f4 - (0.08f * height);
            canvas.drawRect(f2 - f7, f8, f3 + f7, f4, this.p);
            canvas.drawRect(width * 0.36f, f4 - (height * 0.16f), width * 0.64f, f8, this.p);
        }
    }

    private View keyRow(final MapItem mapItem) {
        int modeColor;
        String str;
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setPadding(dp(6.0f), dp(6.0f), dp(6.0f), dp(6.0f));
        if (this.panelSelect) {
            TextView selBox = selBox(this.panelSel.contains(Integer.valueOf(mapItem.id)));
            this.selBoxes.put(Integer.valueOf(mapItem.id), selBox);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(22.0f), dp(22.0f));
            layoutParams.rightMargin = dp(10.0f);
            linearLayout.addView(selBox, layoutParams);
        }
        boolean z = mapItem.kind == 1;
        boolean z2 = mapItem.kind == 2;
        TextView label = label(z2 ? "🕹" : z ? "摇" : mapItem.title(), 12.0f, -1, true);
        label.setGravity(17);
        label.setSingleLine(true);
        if (z2) {
            modeColor = -1750963;
        } else {
            modeColor = z ? Ui.OVER_ACCENT : mapItem.isSwipe() ? -7643914 : modeColor(mapItem.mode);
        }
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Ui.lighten(modeColor, 0.3f), modeColor});
        gradientDrawable.setCornerRadius(dp(9.0f));
        gradientDrawable.setStroke(Math.max(1, dp(1.0f)), 2013265919);
        label.setBackground(gradientDrawable);
        linearLayout.addView(label, new LinearLayout.LayoutParams(dp(38.0f), dp(32.0f)));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(dp(10.0f), 0, dp(4.0f), 0);
        TextView label2 = label(mapItem.title(), 13.0f, -15263972, true);
        String str2 = mapItem.positioned() ? mapItem.x + "," + mapItem.y : "未定位";
        if (z2) {
            str = "摇杆 · " + str2 + " · " + (mapItem.pkgCount() != 0 ? mapItem.pkgCount() + " 个应用" : "全部应用");
        } else if (z) {
            str = "半径 " + mapItem.radius + " · " + str2;
        } else {
            str = (mapItem.isSwipe() ? "滑动" : Keys.modeName(mapItem.mode)) + " · " + str2 + " · " + (mapItem.pkgCount() != 0 ? mapItem.pkgCount() + " 个应用" : "全部应用");
        }
        TextView label3 = label(str, 10.0f, -7697768, false);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(0);
        linearLayout3.setGravity(16);
        linearLayout3.addView(label2);
        DeviceLabel.add(linearLayout3, this, mapItem);
        linearLayout2.addView(linearLayout3);
        linearLayout2.addView(label3);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayout.addView(label("›", 18.0f, -4606259, false));
        linearLayout.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.30
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (OverlayService.this.panelSelect) {
                    if (!OverlayService.this.panelSel.add(Integer.valueOf(mapItem.id))) {
                        OverlayService.this.panelSel.remove(Integer.valueOf(mapItem.id));
                    }
                    OverlayService.this.setSelBox((TextView) OverlayService.this.selBoxes.get(Integer.valueOf(mapItem.id)), OverlayService.this.panelSel.contains(Integer.valueOf(mapItem.id)));
                    if (OverlayService.this.selDel != null) {
                        OverlayService.this.selDel.setText("删除 " + OverlayService.this.panelSel.size());
                        return;
                    }
                    return;
                }
                OverlayService.this.startPositioning(mapItem.id);
            }
        });
        linearLayout.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.OverlayService.31
            @Override // android.view.View.OnLongClickListener
            public boolean onLongClick(View view) {
                if (mapItem.kind == 2) {
                    OverlayService.this.startPositioning(mapItem.id);
                } else if (mapItem.kind == 1) {
                    OverlayService.this.showJoySheet(mapItem);
                } else {
                    OverlayService.this.showModeSheet(mapItem);
                }
                return true;
            }
        });
        return linearLayout;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int modeColor(int i) {
        if (i == 0) {
            return -14829228;
        }
        if (i == 2) {
            return -680437;
        }
        return Ui.OVER_ACCENT;
    }

    private String appName(String str) {
        if (str == null || str.length() == 0) {
            return null;
        }
        if (str.equals(getPackageName())) {
            return "键流";
        }
        try {
            PackageManager packageManager = getPackageManager();
            return packageManager.getApplicationLabel(packageManager.getApplicationInfo(str, 0)).toString();
        } catch (Throwable th) {
            return str;
        }
    }

    public void onForegroundMaybeChanged(String str) {
        onForegroundChangedForCapture(str);
        long currentTimeMillis = System.currentTimeMillis();
        if (currentTimeMillis - this.lastMarkerAt < 600) {
            return;
        }
        this.lastMarkerAt = currentTimeMillis;
        this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.32
            @Override // java.lang.Runnable
            public void run() {
                OverlayService.this.refreshAll();
            }
        });
    }

    public void refreshAll() {
        refreshMarkers();
        refreshJoysticks();
    }

    public void refreshJoysticks() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.33
                @Override // java.lang.Runnable
                public void run() {
                    OverlayService.this.refreshJoysticks();
                }
            });
        } else {
            clearJoysticks();
        }
    }

    private void clearJoysticks() {
        Iterator<View> it = this.joysticks.iterator();
        while (it.hasNext()) {
            remove(it.next());
        }
        this.joysticks.clear();
        this.activeJoy = null;
        if (MapService.I != null) {
            MapService.I.joyUp();
        }
    }

    private void addJoystick(MapItem mapItem) {
        int clamp = Cfg.clamp(mapItem.padR > 0 ? mapItem.padR : 90, 60, 160);
        int i = mapItem.padX >= 0 ? mapItem.padX : mapItem.x + 300;
        int i2 = mapItem.padY >= 0 ? mapItem.padY : mapItem.y - 30;
        int i3 = clamp + 4;
        int clamp2 = Cfg.clamp(i, i3, Math.max(i3, (this.sw - clamp) - 4));
        int clamp3 = Cfg.clamp(i2, i3, Math.max(i3, (this.sh - clamp) - 4));
        JoystickView joystickView = new JoystickView(this, mapItem, clamp, clamp2, clamp3);
        int i4 = clamp * 2;
        WindowManager.LayoutParams lp = lp(i4, i4, 520);
        lp.x = clamp2 - clamp;
        lp.y = clamp3 - clamp;
        joystickView.lp = lp;
        try {
            this.wm.addView(joystickView, lp);
            this.joysticks.add(joystickView);
        } catch (Throwable th) {
            Diag.add("摇杆添加失败 " + th);
        }
    }

    public void refreshMarkers() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.34
                @Override // java.lang.Runnable
                public void run() {
                    OverlayService.this.refreshMarkers();
                }
            });
            return;
        }
        if (!Cfg.showMarkers(this) || this.cross != null || this.rangeRoot != null || this.batchRoot != null) {
            clearMarkers();
            return;
        }
        size();
        String fgStatic = MapService.fgStatic();
        boolean z = fgStatic == null || fgStatic.length() == 0 || fgStatic.equals(getPackageName());
        ArrayList arrayList = new ArrayList();
        int offsetX = Cfg.offsetX(this);
        int offsetY = Cfg.offsetY(this);
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind != 3 && (mapItem.kind != 0 || mapItem.dir <= 0)) {
                if (mapItem.positioned() && (z || Cfg.active(mapItem, this, fgStatic))) {
                    Dot dot = new Dot();
                    dot.x = mapItem.x + offsetX + mapItem.ox;
                    dot.y = mapItem.y + offsetY + mapItem.oy;
                    dot.color = modeColor(mapItem.mode);
                    if (mapItem.kind == 1 || mapItem.kind == 2) {
                        dot.kind = 1;
                        dot.radius = mapItem.kind == 1 ? Math.max(dp(52.0f), mapItem.radius) : mapItem.wheelRadiusPx();
                        dot.dirs = new String[]{mapItem.ku >= 0 ? Keys.name(mapItem.ku) : "上", mapItem.kd >= 0 ? Keys.name(mapItem.kd) : "下", mapItem.kl >= 0 ? Keys.name(mapItem.kl) : "左", mapItem.kr >= 0 ? Keys.name(mapItem.kr) : "右"};
                        dot.text = null;
                    } else {
                        dot.text = mapItem.title();
                        dot.radius = mapItem.size;
                    }
                    arrayList.add(dot);
                }
            }
        }
        if (arrayList.isEmpty()) {
            clearMarkers();
            return;
        }
        if (this.markerLayer == null) {
            this.markerLayer = new MarkerLayer(this);
            try {
                this.wm.addView(this.markerLayer, lp(this.sw, this.sh, 536));
            } catch (Throwable th) {
                this.markerLayer = null;
                return;
            }
        } else {
            WindowManager.LayoutParams layoutParams = (WindowManager.LayoutParams) this.markerLayer.getLayoutParams();
            if (layoutParams.width != this.sw || layoutParams.height != this.sh) {
                layoutParams.width = this.sw;
                layoutParams.height = this.sh;
                safeUpdate(this.markerLayer, layoutParams);
            }
        }
        this.markerLayer.setDots(arrayList);
    }

    private void clearMarkers() {
        if (this.markerLayer != null) {
            remove(this.markerLayer);
            this.markerLayer = null;
        }
    }

    static final class Dot {
        static final int KIND_DOT = 0;
        static final int KIND_JOY = 1;
        int color;
        String[] dirs;
        int kind = 0;
        int radius;
        String text;
        float x;
        float y;

        Dot() {
        }
    }

    static class SizeCircleView extends View {
        private final Paint fill;
        private final Paint line;
        int r;
        boolean red;

        SizeCircleView(Context context) {
            super(context);
            this.fill = new Paint(1);
            this.line = new Paint(1);
            this.r = 40;
            this.red = false;
            this.line.setStyle(Paint.Style.STROKE);
            this.line.setStrokeWidth(context.getResources().getDisplayMetrics().density * 1.6f);
            this.fill.setStyle(Paint.Style.FILL);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float f = getResources().getDisplayMetrics().density * 4.0f;
            float width = getWidth() / 2.0f;
            float height = getHeight() / 2.0f;
            this.fill.setColor(this.red ? 872369487 : 859795424);
            this.line.setColor(this.red ? -45745 : -12619808);
            canvas.drawCircle(width, height, this.r, this.fill);
            canvas.drawCircle(width, height, this.r, this.line);
            this.line.setColor(this.red ? -855683761 : -868257824);
            canvas.drawLine(width - f, height, width + f, height, this.line);
            canvas.drawLine(width, height - f, width, height + f, this.line);
        }
    }

    static class MarkerLayer extends View {
        private final List<Dot> dots;
        private final Paint fill;
        private final Paint line;
        private final float r;
        private final Paint text;

        MarkerLayer(Context context) {
            super(context);
            this.dots = new ArrayList();
            this.fill = new Paint(1);
            this.line = new Paint(1);
            this.text = new Paint(1);
            float f = context.getResources().getDisplayMetrics().density;
            this.r = 18.0f * f;
            this.line.setStyle(Paint.Style.STROKE);
            this.line.setStrokeWidth(f * 1.2f);
            this.line.setColor(-419430401);
            this.text.setColor(-1);
            this.text.setTextAlign(Paint.Align.CENTER);
            this.text.setTypeface(Typeface.DEFAULT_BOLD);
            this.text.setTextSize(context.getResources().getDisplayMetrics().scaledDensity * 9.5f);
        }

        void setDots(List<Dot> list) {
            this.dots.clear();
            this.dots.addAll(list);
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float f = getResources().getDisplayMetrics().density;
            for (Dot dot : this.dots) {
                if (dot.kind == 1) {
                    drawJoy(canvas, dot, f);
                } else {
                    float max = dot.radius > 0 ? Math.max(10.0f * f, dot.radius) : this.r;
                    this.fill.setColor(dot.color & (-419430401));
                    canvas.drawCircle(dot.x, dot.y, max, this.fill);
                    canvas.drawCircle(dot.x, dot.y, max, this.line);
                    if (dot.text != null && dot.text.length() > 0) {
                        canvas.drawText(dot.text, dot.x, dot.y - ((this.text.descent() + this.text.ascent()) / 2.0f), this.text);
                    }
                }
            }
        }

        private void drawJoy(Canvas canvas, Dot dot, float f) {
            float max = Math.max(28.0f * f, dot.radius);
            this.fill.setColor(536870911);
            canvas.drawCircle(dot.x, dot.y, max, this.fill);
            this.line.setColor(-1711276033);
            canvas.drawCircle(dot.x, dot.y, max, this.line);
            this.fill.setColor(-419430401);
            canvas.drawCircle(dot.x, dot.y, 4.5f * f, this.fill);
            if (dot.dirs == null) {
                return;
            }
            float min = Math.min(17.0f * f, 0.32f * max);
            float f2 = (max - min) - (f * 2.0f);
            float[][] fArr = {new float[]{0.0f, -1.0f}, new float[]{0.0f, 1.0f}, new float[]{-1.0f, 0.0f}, new float[]{1.0f, 0.0f}};
            for (int i = 0; i < 4 && i < dot.dirs.length; i++) {
                float f3 = dot.x + (fArr[i][0] * f2);
                float f4 = dot.y + (fArr[i][1] * f2);
                this.fill.setColor((dot.color & 16777215) | (-872415232));
                canvas.drawCircle(f3, f4, min, this.fill);
                canvas.drawCircle(f3, f4, min, this.line);
                String str = dot.dirs[i];
                if (str != null && str.length() != 0) {
                    if (str.length() > 2) {
                        str = str.substring(0, 2);
                    }
                    canvas.drawText(str, f3, f4 - ((this.text.descent() + this.text.ascent()) / 2.0f), this.text);
                }
            }
        }
    }

    private class BatchEditView extends View {
        final Paint axis;
        final int[] colors;
        final float d;
        int downMarker;
        float downRawX;
        float downRawY;
        int drag;
        final Paint fill;
        final List<MapItem> items;
        final String[] labels;
        float lastRawX;
        float lastRawY;
        final Paint line;
        BatchEditListener listener;
        boolean moved;
        final int offX;
        final int offY;
        final float r;
        int selected;
        final Paint text;
        int touchSlop;
        final float[] xs;
        final float[] ys;

        BatchEditView(Context context, List<MapItem> list) {
            super(context);
            String title;
            int modeColor;
            this.items = new ArrayList();
            this.drag = -1;
            this.selected = -1;
            this.downMarker = -1;
            this.fill = new Paint(1);
            this.line = new Paint(1);
            this.text = new Paint(1);
            this.axis = new Paint(1);
            this.items.addAll(list);
            this.d = context.getResources().getDisplayMetrics().density;
            this.r = this.d * 18.0f;
            this.xs = new float[this.items.size()];
            this.ys = new float[this.items.size()];
            this.labels = new String[this.items.size()];
            this.colors = new int[this.items.size()];
            this.offX = Cfg.offsetX(OverlayService.this);
            this.offY = Cfg.offsetY(OverlayService.this);
            for (int i = 0; i < this.items.size(); i++) {
                MapItem mapItem = this.items.get(i);
                this.xs[i] = mapItem.x + this.offX + mapItem.ox;
                this.ys[i] = mapItem.y + this.offY + mapItem.oy;
                String[] strArr = this.labels;
                if (mapItem.kind == 1) {
                    title = "摇";
                } else {
                    title = mapItem.kind == 2 ? "🕹" : mapItem.title();
                }
                strArr[i] = title;
                int[] iArr = this.colors;
                if (mapItem.kind == 2) {
                    modeColor = -1750963;
                } else {
                    modeColor = mapItem.kind == 1 ? Ui.OVER_ACCENT : OverlayService.this.modeColor(mapItem.mode);
                }
                iArr[i] = modeColor;
            }
            this.line.setStyle(Paint.Style.STROKE);
            this.line.setStrokeWidth(this.d * 1.2f);
            this.line.setColor(-419430401);
            this.text.setColor(-1);
            this.text.setTextAlign(Paint.Align.CENTER);
            this.text.setTypeface(Typeface.DEFAULT_BOLD);
            this.text.setTextSize(context.getResources().getDisplayMetrics().scaledDensity * 9.5f);
            this.axis.setStyle(Paint.Style.STROKE);
            this.axis.setStrokeWidth(this.d * 1.0f);
            this.axis.setColor(-2142139393);
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        }

        void setListener(BatchEditListener batchEditListener) {
            this.listener = batchEditListener;
        }

        int selectedIndex() {
            return this.selected;
        }

        void setLabel(int i, String str) {
            if (i >= 0 && i < this.labels.length) {
                this.labels[i] = str;
                invalidate();
            }
        }

        void removeAt(int i) {
            if (i < 0 || i >= this.items.size()) {
                return;
            }
            this.items.remove(i);
            int i2 = i;
            while (i2 < this.items.size()) {
                int i3 = i2 + 1;
                this.xs[i2] = this.xs[i3];
                this.ys[i2] = this.ys[i3];
                this.labels[i2] = this.labels[i3];
                this.colors[i2] = this.colors[i3];
                i2 = i3;
            }
            if (this.selected == i) {
                this.selected = -1;
            } else if (this.selected > i) {
                this.selected--;
            }
            this.drag = -1;
            invalidate();
        }

        void deselect() {
            if (this.selected == -1 && this.drag == -1) {
                return;
            }
            this.selected = -1;
            this.drag = -1;
            invalidate();
            if (this.listener != null) {
                this.listener.onSelect(-1);
            }
        }

        void writeBack() {
            for (int i = 0; i < this.items.size(); i++) {
                MapItem mapItem = this.items.get(i);
                mapItem.x = Cfg.clamp((Math.round(this.xs[i]) - this.offX) - mapItem.ox, 0, OverlayService.this.sw);
                mapItem.y = Cfg.clamp((Math.round(this.ys[i]) - this.offY) - mapItem.oy, 0, OverlayService.this.sh);
                mapItem.screenW = OverlayService.this.sw;
                mapItem.screenH = OverlayService.this.sh;
            }
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(771751936);
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            if (this.selected >= 0 && this.selected < this.items.size()) {
                float f = this.xs[this.selected] - loc[0];
                float f2 = this.ys[this.selected] - loc[1];
                canvas.drawLine(f, 0.0f, f, getHeight(), this.axis);
                canvas.drawLine(0.0f, f2, getWidth(), f2, this.axis);
            }
            for (int i = 0; i < this.items.size(); i++) {
                float f3 = this.xs[i] - loc[0];
                float f4 = this.ys[i] - loc[1];
                this.fill.setColor(this.colors[i] & (-419430401));
                canvas.drawCircle(f3, f4, this.r, this.fill);
                if (this.selected == i) {
                    this.line.setStrokeWidth(this.d * 2.5f);
                    this.line.setColor(-1);
                    canvas.drawCircle(f3, f4, this.r + (this.d * 4.0f), this.line);
                    this.line.setStrokeWidth(this.d * 1.2f);
                    this.line.setColor(-419430401);
                }
                canvas.drawCircle(f3, f4, this.r, this.line);
                String str = this.labels[i];
                if (str != null && str.length() > 0) {
                    canvas.drawText(str, f3, f4 - ((this.text.descent() + this.text.ascent()) / 2.0f), this.text);
                }
            }
            if (this.selected >= 0 && this.selected < this.items.size()) {
                MapItem mapItem = this.items.get(this.selected);
                if (mapItem.kind == 2) {
                    float f5 = this.xs[this.selected] - loc[0];
                    float f6 = this.ys[this.selected] - loc[1];
                    float max = Math.max(this.d * 30.0f, mapItem.wheelRadiusPx());
                    this.fill.setColor(-430863361);
                    this.line.setStrokeWidth(this.d * 1.2f);
                    this.line.setColor(-419430401);
                    drawDirMark(canvas, f5, f6 - max, mapItem.dirKey(1), "↑");
                    drawDirMark(canvas, f5, f6 + max, mapItem.dirKey(2), "↓");
                    drawDirMark(canvas, f5 - max, f6, mapItem.dirKey(3), "←");
                    drawDirMark(canvas, f5 + max, f6, mapItem.dirKey(4), "→");
                }
            }
        }

        private void drawDirMark(Canvas canvas, float f, float f2, int i, String str) {
            float f3 = this.d * 14.0f;
            canvas.drawCircle(f, f2, f3, this.fill);
            canvas.drawCircle(f, f2, f3, this.line);
            if (i >= 0) {
                str = Keys.name(i);
            }
            if (str.length() > 3) {
                str = str.substring(0, 3);
            }
            canvas.drawText(str, f, f2 - ((this.text.descent() + this.text.ascent()) / 2.0f), this.text);
        }

        private int markerAt(float f, float f2) {
            float f3 = this.r + (this.d * 12.0f);
            int i = -1;
            float f4 = Float.MAX_VALUE;
            for (int i2 = 0; i2 < this.items.size(); i2++) {
                float hypot = (float) Math.hypot(f - this.xs[i2], f2 - this.ys[i2]);
                if (hypot <= f3 && hypot < f4) {
                    i = i2;
                    f4 = hypot;
                }
            }
            return i;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            switch (motionEvent.getActionMasked()) {
                case 0:
                    this.downMarker = markerAt(motionEvent.getRawX(), motionEvent.getRawY());
                    this.moved = false;
                    this.downRawX = motionEvent.getRawX();
                    this.downRawY = motionEvent.getRawY();
                    this.lastRawX = this.downRawX;
                    this.lastRawY = this.downRawY;
                    if (this.selected < 0 && this.downMarker >= 0) {
                        this.selected = this.downMarker;
                        this.drag = this.downMarker;
                        invalidate();
                        if (this.listener != null) {
                            this.listener.onSelect(this.downMarker);
                            break;
                        }
                    } else {
                        this.drag = this.selected;
                        break;
                    }
                    break;
                case 1:
                case 3:
                    if (motionEvent.getActionMasked() == 1 && !this.moved) {
                        if (this.downMarker >= 0) {
                            if (this.selected != this.downMarker) {
                                this.selected = this.downMarker;
                                invalidate();
                                if (this.listener != null) {
                                    this.listener.onSelect(this.downMarker);
                                }
                            }
                        } else if (this.selected != -1) {
                            this.selected = -1;
                            invalidate();
                            if (this.listener != null) {
                                this.listener.onSelect(-1);
                            }
                        }
                    }
                    this.drag = -1;
                    this.downMarker = -1;
                    this.moved = false;
                    invalidate();
                    break;
                case 2:
                    if (!this.moved && (Math.abs(motionEvent.getRawX() - this.downRawX) > this.touchSlop || Math.abs(motionEvent.getRawY() - this.downRawY) > this.touchSlop)) {
                        this.moved = true;
                    }
                    if (this.moved && this.drag >= 0) {
                        float rawX = motionEvent.getRawX() - this.lastRawX;
                        float rawY = motionEvent.getRawY() - this.lastRawY;
                        this.xs[this.drag] = Math.max(6.0f, Math.min(OverlayService.this.sw - 6, this.xs[this.drag] + rawX));
                        this.ys[this.drag] = Math.max(6.0f, Math.min(OverlayService.this.sh - 6, this.ys[this.drag] + rawY));
                        invalidate();
                        if (this.listener != null) {
                            this.listener.onMove();
                        }
                    }
                    if (this.moved) {
                        this.lastRawX = motionEvent.getRawX();
                        this.lastRawY = motionEvent.getRawY();
                        break;
                    }
                    break;
            }
            return true;
        }
    }

    private TextView barAction(String str, int i) {
        TextView label = label(str, 12.0f, i, true);
        label.setGravity(17);
        label.setBackground(round(620756991, 16.0f, 0, 0.0f));
        label.setPadding(dp(8.0f), 0, dp(8.0f), 0);
        return label;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void clearRemapCapture() {
        if (this.remapCapture != null) {
            if (MapService.capture == this.remapCapture) {
                MapService.capture = null;
            }
            this.remapCapture = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void remapKey(final MapItem mapItem, final Runnable runnable) {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        if (mapItem == null || mapItem.kind != 0) {
            return;
        }
        clearRemapCapture();
        MapService.KeyCapture keyCapture = new MapService.KeyCapture() { // from class: com.keyflow.OverlayService.35
            @Override // com.keyflow.MapService.KeyCapture
            public void onCaptured(final int i) {
                OverlayService.this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.35.1
                    @Override // java.lang.Runnable
                    public void run() {
                        if (i == 4) {
                            OverlayService.this.clearRemapCapture();
                            Notif.toast(OverlayService.this, "已取消重映");
                            return;
                        }
                        mapItem.keyCode = i;
                        mapItem.deviceId = MapService.lastKeyDeviceId;
                        mapItem.deviceName = MapService.lastKeyDeviceName;
                        mapItem.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
                        mapItem.comboKeys = null;
                        mapItem.combo = 0;
                        Cfg.upsert(OverlayService.this, mapItem);
                        if (MapService.I != null) {
                            MapService.I.reload();
                        }
                        OverlayService.this.remapCapture = null;
                        Notif.toast(OverlayService.this, "已重映为 " + Keys.name(i));
                        if (runnable != null) {
                            runnable.run();
                        }
                    }
                });
            }
        };
        this.remapCapture = keyCapture;
        MapService.capture = keyCapture;
        Notif.toast(this, "请按新键（返回键取消）");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void deletePositionedItem(MapItem mapItem) {
        if (mapItem == null) {
            return;
        }
        String title = mapItem.title();
        clearRemapCapture();
        Cfg.remove(this, mapItem.id);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        closeCross();
        closeBatchEdit();
        refreshAll();
        this.pendingId = -1;
        this.captureLoop = false;
        Notif.toast(this, title + " 已删除");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void deleteBatchItem(int i) {
        int dirKey;
        if (this.batchView == null || i < 0 || i >= this.batchView.items.size()) {
            return;
        }
        MapItem mapItem = this.batchView.items.get(i);
        String title = mapItem.title();
        clearRemapCapture();
        ArrayList arrayList = new ArrayList();
        if (mapItem.kind == 2) {
            for (MapItem mapItem2 : this.batchView.items) {
                if (mapItem2.kind == 0 && mapItem2.dir > 0 && (dirKey = mapItem.dirKey(mapItem2.dir)) >= 0 && mapItem2.keyCode == dirKey) {
                    arrayList.add(mapItem2);
                }
            }
        }
        Cfg.remove(this, mapItem.id);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            int indexOf = this.batchView.items.indexOf((MapItem) it.next());
            if (indexOf >= 0) {
                this.batchView.removeAt(indexOf);
            }
        }
        int indexOf2 = this.batchView.items.indexOf(mapItem);
        if (indexOf2 >= 0) {
            this.batchView.removeAt(indexOf2);
        }
        if (this.batchView.items.isEmpty()) {
            closeBatchEdit();
            refreshAll();
        } else {
            showBatchOverviewBar();
        }
        Notif.toast(this, title + " 已删除");
    }

    private void addBatchBar(LinearLayout linearLayout) {
        if (this.batchBarHost == null) {
            return;
        }
        this.batchBarHost.removeAllViews();
        this.batchBarHost.addView(linearLayout, new FrameLayout.LayoutParams(-2, -2, 17));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateBatchCoord() {
        int selectedIndex;
        if (this.batchCoord == null || this.batchView == null || (selectedIndex = this.batchView.selectedIndex()) < 0 || selectedIndex >= this.batchView.items.size()) {
            return;
        }
        this.batchCoord.setText(Math.round(this.batchView.xs[selectedIndex]) + ", " + Math.round(this.batchView.ys[selectedIndex]));
    }

    private void showBatchOverviewBar() {
        this.batchCoord = null;
        if (this.batchBarHost == null) {
            return;
        }
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackground(round(-434825952, 22.0f, 872415231, 0.0f));
        linearLayout.setPadding(dp(7.0f), dp(6.0f), dp(7.0f), dp(6.0f));
        TextView label = label("取消", 13.0f, -1777166, true);
        label.setGravity(17);
        label.setBackground(round(620756991, 16.0f, 0, 0.0f));
        label.setPadding(dp(14.0f), 0, dp(14.0f), 0);
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.36
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeBatchEdit();
                OverlayService.this.refreshAll();
            }
        });
        linearLayout.addView(label, new LinearLayout.LayoutParams(-2, dp(34.0f)));
        TextView label2 = label("完成", 14.0f, -1, true);
        label2.setGravity(17);
        label2.setBackground(Ui.overAccentGrad(this, 16.0f));
        label2.setPadding(dp(18.0f), 0, dp(18.0f), 0);
        label2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.37
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (OverlayService.this.batchView != null) {
                    OverlayService.this.applyBatchPositions(OverlayService.this.batchView.items);
                }
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, dp(34.0f));
        layoutParams.leftMargin = dp(8.0f);
        linearLayout.addView(label2, layoutParams);
        addBatchBar(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showBatchKeyBar(final int i) {
        if (this.batchBarHost == null || this.batchView == null) {
            return;
        }
        if (i < 0 || i >= this.batchView.items.size()) {
            showBatchOverviewBar();
            return;
        }
        final MapItem mapItem = this.batchView.items.get(i);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackground(round(-434825952, 22.0f, 872415231, 0.0f));
        linearLayout.setPadding(dp(7.0f), dp(6.0f), dp(7.0f), dp(6.0f));
        TextView barAction = barAction("删除", -30070);
        barAction.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.38
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.deleteBatchItem(i);
            }
        });
        linearLayout.addView(barAction, new LinearLayout.LayoutParams(-2, dp(34.0f)));
        if (mapItem.kind == 0) {
            TextView barAction2 = barAction("编辑", -1);
            barAction2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.39
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.openKeyEdit(mapItem, new Runnable() { // from class: com.keyflow.OverlayService.39.1
                        @Override // java.lang.Runnable
                        public void run() {
                            if (OverlayService.this.batchView != null) {
                                OverlayService.this.batchView.setLabel(i, mapItem.title());
                            }
                        }
                    });
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, dp(34.0f));
            layoutParams.leftMargin = dp(4.0f);
            linearLayout.addView(barAction2, layoutParams);
        } else if (mapItem.kind == 2) {
            TextView barAction3 = barAction("编辑", -1);
            barAction3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.40
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.openWheelEdit(mapItem, null);
                }
            });
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, dp(34.0f));
            layoutParams2.leftMargin = dp(4.0f);
            linearLayout.addView(barAction3, layoutParams2);
        }
        this.batchCoord = label("", 11.0f, -1777166, true);
        this.batchCoord.setTypeface(Typeface.MONOSPACE);
        this.batchCoord.setGravity(17);
        this.batchCoord.setMinWidth(dp(72.0f));
        this.batchCoord.setPadding(dp(6.0f), 0, dp(6.0f), 0);
        this.batchCoord.setText(Math.round(this.batchView.xs[i]) + ", " + Math.round(this.batchView.ys[i]));
        linearLayout.addView(this.batchCoord, new LinearLayout.LayoutParams(-2, dp(34.0f)));
        TextView barAction4 = barAction("←", -1);
        barAction4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.41
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.clearRemapCapture();
                if (OverlayService.this.batchView != null) {
                    OverlayService.this.batchView.deselect();
                }
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(dp(36.0f), dp(34.0f));
        layoutParams3.leftMargin = dp(2.0f);
        linearLayout.addView(barAction4, layoutParams3);
        TextView label = label("✓", 17.0f, -1, true);
        label.setGravity(17);
        label.setBackground(Ui.overAccentGrad(this, 18.0f));
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.42
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (OverlayService.this.batchView != null) {
                    OverlayService.this.applyBatchPositions(OverlayService.this.batchView.items);
                }
            }
        });
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(dp(42.0f), dp(34.0f));
        layoutParams4.leftMargin = dp(6.0f);
        linearLayout.addView(label, layoutParams4);
        addBatchBar(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startBatchEdit(String str, String str2) {
        if (str == null || str.length() == 0 || str.equals(getPackageName())) {
            Notif.toast(this, "先进入要修改的应用");
            return;
        }
        clearRemapCapture();
        closePanel();
        closeSheet();
        closeCross();
        closeRange();
        closeBatchEdit();
        this.batchFg = str;
        this.batchLayout = str2;
        clearMarkers();
        clearJoysticks();
        ArrayList arrayList = new ArrayList();
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind != 3 && (mapItem.kind != 0 || mapItem.dir <= 0)) {
                if (mapItem.enabled && mapItem.positioned() && mapItem.matches(str) && str2.equals(mapItem.layout)) {
                    arrayList.add(mapItem);
                }
            }
        }
        if (arrayList.isEmpty()) {
            Notif.toast(this, "这套方案还没有已定位的键位");
            return;
        }
        FrameLayout frameLayout = new FrameLayout(this);
        this.batchView = new BatchEditView(this, arrayList);
        frameLayout.addView(this.batchView, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackground(round(-871033568, 14.0f, 654311423, 0.0f));
        linearLayout.setPadding(dp(12.0f), dp(7.0f), dp(12.0f), dp(7.0f));
        linearLayout.addView(label(appName(str), 12.0f, -1, true));
        TextView label = label(" · 点键位选中 / 拖动任意处移动", 10.5f, -3553572, false);
        label.setSingleLine(true);
        linearLayout.addView(label);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, 49);
        layoutParams.topMargin = dp(14.0f);
        frameLayout.addView(linearLayout, layoutParams);
        this.batchBarHost = new FrameLayout(this);
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(-1, -2, 80);
        layoutParams2.bottomMargin = dp(14.0f);
        frameLayout.addView(this.batchBarHost, layoutParams2);
        this.batchView.setListener(new BatchEditListener() { // from class: com.keyflow.OverlayService.43
            @Override // com.keyflow.OverlayService.BatchEditListener
            public void onSelect(int i) {
                OverlayService.this.clearRemapCapture();
                OverlayService.this.showBatchKeyBar(i);
            }

            @Override // com.keyflow.OverlayService.BatchEditListener
            public void onMove() {
                OverlayService.this.updateBatchCoord();
            }
        });
        showBatchOverviewBar();
        WindowManager.LayoutParams lp = lp(-1, -1, 776);
        try {
            this.wm.addView(frameLayout, lp);
            this.batchRoot = frameLayout;
            this.batchLp = lp;
            Diag.add("开始批量修改键位 " + arrayList.size() + " 个");
        } catch (Throwable th) {
            this.batchRoot = null;
            this.batchView = null;
            Diag.add("批量修改窗口添加失败 " + th);
            Notif.toast(this, "批量修改窗口打不开");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyBatchPositions(List<MapItem> list) {
        if (this.batchView != null) {
            this.batchView.writeBack();
        }
        List<MapItem> items = Cfg.items(this);
        int i = 0;
        for (MapItem mapItem : list) {
            Iterator<MapItem> it = items.iterator();
            while (true) {
                if (it.hasNext()) {
                    MapItem next = it.next();
                    if (next.id == mapItem.id) {
                        next.x = mapItem.x;
                        next.y = mapItem.y;
                        next.screenW = this.sw;
                        next.screenH = this.sh;
                        i++;
                        break;
                    }
                }
            }
        }
        Cfg.saveItems(this, items);
        for (MapItem mapItem2 : list) {
            if (mapItem2.kind == 2) {
                Cfg.syncWheelDirPositions(this, mapItem2);
            }
        }
        if (MapService.I != null) {
            MapService.I.reload();
        }
        closeBatchEdit();
        refreshAll();
        Notif.toast(this, "已更新 " + i + " 个键位位置");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeBatchEdit() {
        if (this.batchRoot != null) {
            remove(this.batchRoot);
            this.batchRoot = null;
        }
        this.batchView = null;
        this.batchLp = null;
        this.batchBarHost = null;
        this.batchCoord = null;
        this.batchFg = null;
        this.batchLayout = null;
        clearRemapCapture();
    }

    public void startPositioning(int i) {
        startPositioning(i, 0);
    }

    public void startPositioning(int i, int i2) {
        String str;
        this.posMode = i2;
        final MapItem find = Cfg.find(this, i);
        if (find == null) {
            Notif.toast(this, "键位不存在");
            return;
        }
        closePanel();
        closeCross();
        closeBatchEdit();
        this.pendingId = i;
        clearMarkers();
        clearJoysticks();
        FrameLayout frameLayout = new FrameLayout(this);
        final CrossView crossView = new CrossView(this, find);
        this.crossView = crossView;
        if (this.posMode == 1) {
            crossView.setBadge("起");
        } else if (this.posMode == 2) {
            crossView.setBadge("终");
        }
        frameLayout.addView(crossView, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackground(round(-871033568, 14.0f, 654311423, 0.0f));
        linearLayout.setPadding(dp(12.0f), dp(7.0f), dp(12.0f), dp(7.0f));
        final TextView label = label(find.title(), 12.0f, -1, true);
        boolean z = find.mode == 3;
        if (find.kind == 1) {
            str = " · 半径 " + find.radius + "    拖动圆心到游戏摇杆";
        } else if (find.kind == 2) {
            str = " · 拖到游戏摇杆位置";
        } else if (this.posMode == 1) {
            str = z ? " · 拖动起点    对准按下的位置" : " · 滑动起点    拖到滑动开始的位置";
        } else if (this.posMode == 2) {
            str = z ? " · 拖动终点    对准滑到的位置" : " · 滑动终点    拖到滑动结束的位置";
        } else {
            str = " · " + Keys.modeName(find.mode) + "    拖动屏幕移动准星";
        }
        TextView label2 = label(str, 10.5f, -3553572, false);
        label2.setSingleLine(true);
        label.setSingleLine(true);
        linearLayout.addView(label);
        linearLayout.addView(label2);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, 49);
        layoutParams.topMargin = dp(14.0f);
        frameLayout.addView(linearLayout, layoutParams);
        final TextView label3 = label("", 11.0f, -1777166, true);
        label3.setTypeface(Typeface.MONOSPACE);
        label3.setGravity(17);
        label3.setMinWidth(dp(72.0f));
        label3.setPadding(dp(6.0f), 0, dp(6.0f), 0);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackground(round(-434825952, 22.0f, 872415231, 0.0f));
        linearLayout2.setPadding(dp(7.0f), dp(6.0f), dp(7.0f), dp(6.0f));
        TextView barAction = barAction("删除", -30070);
        barAction.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.44
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.deletePositionedItem(find);
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, dp(34.0f));
        layoutParams2.leftMargin = dp(2.0f);
        linearLayout2.addView(barAction, layoutParams2);
        if (find.kind == 0) {
            TextView barAction2 = barAction("编辑", -1);
            barAction2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.45
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.openKeyEdit(find, new Runnable() { // from class: com.keyflow.OverlayService.45.1
                        @Override // java.lang.Runnable
                        public void run() {
                            label.setText(find.title());
                        }
                    });
                }
            });
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, dp(34.0f));
            layoutParams3.leftMargin = dp(4.0f);
            linearLayout2.addView(barAction2, layoutParams3);
        } else if (find.kind == 2) {
            TextView barAction3 = barAction("编辑", -1);
            barAction3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.46
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.openWheelEdit(find, crossView);
                }
            });
            LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-2, dp(34.0f));
            layoutParams4.leftMargin = dp(4.0f);
            linearLayout2.addView(barAction3, layoutParams4);
        }
        linearLayout2.addView(label3, new LinearLayout.LayoutParams(-2, dp(34.0f)));
        TextView label4 = label("←", 15.0f, -1777166, true);
        label4.setGravity(17);
        label4.setBackground(round(620756991, 18.0f, 0, 0.0f));
        label4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.47
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.captureLoop = false;
                OverlayService.this.clearRemapCapture();
                OverlayService.this.closeCross();
                OverlayService.this.refreshMarkers();
            }
        });
        LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(dp(36.0f), dp(34.0f));
        layoutParams5.leftMargin = dp(2.0f);
        linearLayout2.addView(label4, layoutParams5);
        TextView label5 = label("✓", 17.0f, -1, true);
        label5.setGravity(17);
        label5.setBackground(Ui.overAccentGrad(this, 18.0f));
        label5.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.48
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.savePosition(find, crossView);
            }
        });
        LinearLayout.LayoutParams layoutParams6 = new LinearLayout.LayoutParams(dp(42.0f), dp(34.0f));
        layoutParams6.leftMargin = dp(6.0f);
        linearLayout2.addView(label5, layoutParams6);
        FrameLayout.LayoutParams layoutParams7 = new FrameLayout.LayoutParams(-2, -2, 81);
        layoutParams7.bottomMargin = dp(14.0f);
        frameLayout.addView(linearLayout2, layoutParams7);
        crossView.setMoveListener(new CrossView.MoveListener() { // from class: com.keyflow.OverlayService.49
            @Override // com.keyflow.OverlayService.CrossView.MoveListener
            public void onMove() {
                label3.setText(crossView.screenX() + ", " + crossView.screenY());
            }
        });
        this.cross = frameLayout;
        this.crossLp = lp(-1, -1, 776);
        try {
            this.wm.addView(this.cross, this.crossLp);
        } catch (Throwable th) {
            Diag.add("准星添加失败 " + th);
            this.cross = null;
            this.crossView = null;
            Notif.toast(this, "准星显示失败");
        }
        this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.50
            @Override // java.lang.Runnable
            public void run() {
                label3.setText(crossView.screenX() + ", " + crossView.screenY());
            }
        });
        Diag.add("开始定位 " + find.title());
    }

    private TextView nudgeBtn(String str, final int i, final int i2, final CrossView crossView) {
        TextView label = label(str, 15.0f, -1, true);
        label.setGravity(17);
        label.setBackground(round(620756991, 9.0f, 0, 0.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(34.0f), dp(32.0f));
        layoutParams.leftMargin = dp(2.0f);
        layoutParams.rightMargin = dp(2.0f);
        label.setLayoutParams(layoutParams);
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.51
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                crossView.nudge(i, i2);
            }
        });
        return label;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void savePosition(MapItem mapItem, CrossView crossView) {
        int[] iArr = new int[2];
        crossView.getLocationOnScreen(iArr);
        int round = Math.round(crossView.cx) + iArr[0];
        int round2 = Math.round(crossView.cy) + iArr[1];
        if (this.posMode == 1) {
            mapItem.sx = round;
            mapItem.sy = round2;
            Cfg.upsert(this, mapItem);
            final int i = mapItem.id;
            closeCross();
            Notif.toast(this, "起点已保存，接着拖到终点");
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.OverlayService.52
                @Override // java.lang.Runnable
                public void run() {
                    OverlayService.this.startPositioning(i, 2);
                }
            }, 600L);
            return;
        }
        this.posMode = 0;
        mapItem.x = round;
        mapItem.y = round2;
        mapItem.screenW = this.sw;
        mapItem.screenH = this.sh;
        if (mapItem.kind == 1) {
            if (mapItem.padR <= 0) {
                mapItem.padR = 90;
            }
            if (mapItem.padX < 0 || mapItem.padY < 0) {
                int i2 = mapItem.padR;
                int i3 = round + 300;
                if (i3 > (this.sw - i2) - 8) {
                    i3 = round - 300;
                }
                int i4 = i2 + 8;
                mapItem.padX = Cfg.clamp(i3, i4, Math.max(i4, (this.sw - i2) - 8));
                mapItem.padY = Cfg.clamp(round2 - 30, i4, Math.max(i4, (this.sh - i2) - 8));
            }
        }
        Cfg.upsert(this, mapItem);
        if (mapItem.kind == 2) {
            Cfg.syncWheelDirPositions(this, mapItem);
        }
        if (MapService.I != null) {
            MapService.I.reload();
        }
        if (Cfg.autoHideMarkers(this) && !Cfg.sp(this).getBoolean("marker_lock", false)) {
            Cfg.setBool(this, "markers", false);
        }
        closeCross();
        refreshAll();
        if (mapItem.kind == 2) {
            Notif.toast(this, "摇杆位置已保存；确认 W/A/S/D 已设方向");
        } else {
            Notif.toast(this, mapItem.title() + " 已定位到 " + round + ", " + round2);
        }
        Diag.add("定位保存 " + mapItem.title() + " -> " + round + "," + round2);
        this.pendingId = -1;
        if (this.captureLoop && mapItem.kind == 0) {
            this.h.postDelayed(new Runnable() { // from class: com.keyflow.OverlayService.53
                @Override // java.lang.Runnable
                public void run() {
                    if (OverlayService.this.captureLoop) {
                        OverlayService.this.startCapture();
                    }
                }
            }, 700L);
        }
    }

    private String wheelDirName(MapItem mapItem, int i) {
        int dirKey = mapItem.dirKey(i);
        return dirKey >= 0 ? Keys.name(dirKey) : "未设置";
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void captureWheelDir(final MapItem mapItem, final int i, final TextView textView, final CrossView crossView) {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        if (this.wheelCapture != null && MapService.capture == this.wheelCapture) {
            MapService.capture = null;
        }
        MapService.KeyCapture keyCapture = new MapService.KeyCapture() { // from class: com.keyflow.OverlayService.54
            @Override // com.keyflow.MapService.KeyCapture
            public void onCaptured(final int i2) {
                OverlayService.this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.54.1
                    @Override // java.lang.Runnable
                    public void run() {
                        mapItem.setDirKey(i, i2);
                        Cfg.upsert(OverlayService.this, mapItem);
                        if (MapService.I != null) {
                            MapService.I.reload();
                        }
                        if (textView != null) {
                            textView.setText(Keys.name(i2));
                        }
                        if (crossView != null) {
                            crossView.invalidate();
                        }
                        OverlayService.this.wheelCapture = null;
                        Notif.toast(OverlayService.this, "方向键：" + Keys.name(i2));
                    }
                });
            }
        };
        this.wheelCapture = keyCapture;
        MapService.capture = keyCapture;
        Notif.toast(this, "请按「" + (i == 1 ? "上" : i == 2 ? "下" : i == 3 ? "左" : "右") + "」对应的键");
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r0v5, types: [android.view.View, android.widget.ScrollView] */
    /* JADX WARN: Type inference failed for: r10v0, types: [android.view.View, android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r14v0, types: [android.view.View, android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r1v35, types: [android.view.WindowManager] */
    /* JADX WARN: Type inference failed for: r1v36, types: [android.view.View, android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r6v0 */
    /* JADX WARN: Type inference failed for: r6v1, types: [int] */
    /* JADX WARN: Type inference failed for: r6v9 */
    public void openWheelEdit(final MapItem mapItem, final CrossView crossView) {
        closeWheelEdit();
        final int min = Math.min(dp(252.0f), Math.max(dp(210.0f), (int) (this.sw * 0.42f)));
        final int min2 = Math.min(dp(390.0f), Math.max(dp(240.0f), this.sh - dp(24.0f)));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-117440513, 20.0f, 872415231, 0.0f));
        linearLayout.setPadding(dp(14.0f), dp(12.0f), dp(14.0f), dp(12.0f));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        LinearLayout linearLayout3 = new LinearLayout(this);
        int r6 = 0;
        linearLayout3.setOrientation(0);
        int i = 16;
        linearLayout3.setGravity(16);
        linearLayout3.setClickable(true);
        linearLayout3.addView(label("摇杆设置", 15.0f, -15263972, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView label = label("✕", 13.0f, -9539974, true);
        label.setGravity(17);
        label.setBackground(round(-987398, 12.0f, 0, 0.0f));
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.55
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeWheelEdit();
            }
        });
        linearLayout3.addView(label, new LinearLayout.LayoutParams(dp(30.0f), dp(30.0f)));
        linearLayout.addView(linearLayout3);
        TextView label2 = label("按住标题可拖动 · 点方向键再按设备按键", 10.0f, -7697768, false);
        float f = 8.0f;
        label2.setPadding(0, dp(4.0f), 0, dp(8.0f));
        linearLayout.addView(label2);
        TextView[] textViewArr = new TextView[5];
        String[] strArr = {"", "上", "下", "左", "右"};
        int i2 = 1;
        while (i2 <= 4) {
            LinearLayout linearLayout4 = new LinearLayout(this);
            linearLayout4.setOrientation(0);
            linearLayout4.setGravity(i);
            linearLayout4.setPadding(dp(f), dp(4.0f), dp(f), dp(4.0f));
            linearLayout4.setBackground(round(-790021, 10.0f, 587202559, 0.0f));
            linearLayout4.setClickable(true);
            linearLayout4.addView(label(strArr[i2], 12.0f, -15263972, true), new LinearLayout.LayoutParams(dp(30.0f), -2));
            textViewArr[i2] = label(wheelDirName(mapItem, i2), 12.0f, Ui.OVER_ACCENT, true);
            linearLayout4.addView(textViewArr[i2], new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayout4.addView(label("选择", 11.5f, -9539974, true));
            final int i3 = i2;
            final TextView[] textViewArr2 = textViewArr;
            linearLayout4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.56
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.captureWheelDir(mapItem, i3, textViewArr2[i3], crossView);
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = dp(5.0f);
            linearLayout2.addView(linearLayout4, layoutParams);
            i2++;
            r6 = 0;
            strArr = strArr;
            linearLayout3 = linearLayout3;
            textViewArr = textViewArr;
            f = 8.0f;
            i = 16;
        }
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setOrientation(0);
        linearLayout5.setGravity(16);
        linearLayout5.setPadding(0, dp(10.0f), 0, 0);
        linearLayout5.addView(label("摇杆半径", 12.0f, -15263972, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView label3 = label(mapItem.wheelRadiusPx() + " px", 11.0f, Ui.OVER_ACCENT, true);
        linearLayout5.addView(label3);
        linearLayout2.addView(linearLayout5);
        SeekBar slider = Ui.slider(this);
        slider.setMax(340);
        slider.setProgress(Math.max(0, Math.min(340, mapItem.wheelRadiusPx() - 60)));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.OverlayService.57
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i4, boolean z2) {
                int i5 = i4 + 60;
                label3.setText(i5 + " px");
                mapItem.wheelRadius = i5;
                Cfg.upsert(OverlayService.this, mapItem);
                if (crossView != null) {
                    crossView.invalidate();
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (MapService.I != null) {
                    MapService.I.reload();
                }
            }
        });
        linearLayout2.addView(slider);
        TextView label4 = label("方向键没有单独定位时，会按这个半径从圆心向四个方向移动。", 9.5f, -7697768, false);
        label4.setPadding(0, dp(4.0f), 0, dp(6.0f));
        linearLayout2.addView(label4);
        TextView button = Ui.button(this, "完成", true, 40);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.58
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeWheelEdit();
            }
        });
        linearLayout2.addView(button, new LinearLayout.LayoutParams(-1, dp(40.0f)));
        ScrollView scroll = Ui.scroll(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(linearLayout2, new FrameLayout.LayoutParams(-1, -2));
        linearLayout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        final WindowManager.LayoutParams lp = lp(min, min2, 776);
        lp.x = Math.max(dp(8.0f), (this.sw - min) - dp(10.0f));
        lp.y = Math.max(dp(10.0f), (this.sh - min2) / 2);
        linearLayout3.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.OverlayService.59
            float downX;
            float downY;
            int sx;
            int sy;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.downX = motionEvent.getRawX();
                        this.downY = motionEvent.getRawY();
                        this.sx = lp.x;
                        this.sy = lp.y;
                        break;
                    case 2:
                        lp.x = Cfg.clamp(this.sx + Math.round(motionEvent.getRawX() - this.downX), 0, Math.max(0, OverlayService.this.sw - min));
                        lp.y = Cfg.clamp(this.sy + Math.round(motionEvent.getRawY() - this.downY), 0, Math.max(0, OverlayService.this.sh - min2));
                        if (OverlayService.this.wheelEdit != null) {
                            OverlayService.this.safeUpdate(OverlayService.this.wheelEdit, lp);
                            break;
                        }
                        break;
                }
                return true;
            }
        });
        try {
            this.wm.addView(linearLayout, lp);
            this.wheelEdit = linearLayout;
            this.wheelEditLp = lp;
        } catch (Throwable th) {
            Diag.add("摇杆设置面板打不开 " + th);
            Notif.toast(this, "摇杆设置面板打不开");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeWheelEdit() {
        if (this.wheelEdit != null) {
            remove(this.wheelEdit);
            this.wheelEdit = null;
        }
        this.wheelEditLp = null;
        if (this.wheelCapture != null) {
            if (MapService.capture == this.wheelCapture) {
                MapService.capture = null;
            }
            this.wheelCapture = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeCross() {
        if (this.cross != null) {
            remove(this.cross);
            this.cross = null;
        }
        clearRemapCapture();
        closeWheelEdit();
        closeKeyEdit();
        this.crossView = null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeKeyEdit() {
        hideSizePreview();
        if (this.keyEdit != null) {
            remove(this.keyEdit);
            this.keyEdit = null;
        }
        this.keyEditLp = null;
    }

    private TextView chip(String str, boolean z, View.OnClickListener onClickListener) {
        TextView label = label(str, 11.5f, z ? -1 : -11184801, true);
        label.setGravity(17);
        label.setBackground(z ? Ui.overAccentGrad(this, 12.0f) : round(-987398, 12.0f, 0, 0.0f));
        label.setPadding(dp(10.0f), dp(6.0f), dp(10.0f), dp(6.0f));
        if (onClickListener != null) {
            label.setOnClickListener(onClickListener);
        }
        return label;
    }

    private LinearLayout sliderRow(String str, final int i, int i2, int i3, final String str2, final int i4, final ValueSink valueSink, Runnable runnable) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(0, dp(8.0f), 0, 0);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.addView(label(str, 12.0f, -15263972, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView label = label(i3 + str2, 11.0f, Ui.OVER_ACCENT, true);
        linearLayout2.addView(label);
        linearLayout.addView(linearLayout2);
        SeekBar slider = Ui.slider(this);
        slider.setMax(Math.max(1, (i2 - i) / Math.max(1, i4)));
        slider.setProgress(Math.max(0, Math.min(slider.getMax(), (i3 - i) / Math.max(1, i4))));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.OverlayService.60
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i5, boolean z) {
                int i6 = i + (i5 * i4);
                label.setText(i6 + str2);
                valueSink.on(i6);
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (MapService.I != null) {
                    MapService.I.reload();
                }
            }
        });
        linearLayout.addView(slider);
        return linearLayout;
    }

    private TextView sectionTag(String str, int i) {
        TextView label = label(str, 9.5f, -6646098, false);
        label.setPadding(dp(2.0f), dp(i), 0, dp(3.0f));
        return label;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Multi-variable type inference failed */
    public void openKeyEdit(final MapItem mapItem, final Runnable runnable) {
        LinearLayout linearLayout;
        LinearLayout linearLayout2;
        int i;
        int i2;
        closeKeyEdit();
        final int min = Math.min(dp(258.0f), Math.max(dp(216.0f), (int) (this.sw * 0.44f)));
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setBackground(round(-117440513, 20.0f, 872415231, 0.0f));
        linearLayout3.setPadding(dp(14.0f), dp(12.0f), dp(14.0f), dp(12.0f));
        LinearLayout linearLayout4 = new LinearLayout(this);
        boolean z = false;
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        linearLayout4.addView(label("编辑「" + mapItem.title() + "」", 14.5f, -15263972, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView label = label("✕", 13.0f, -9539974, true);
        label.setGravity(17);
        label.setBackground(round(-987398, 12.0f, 0, 0.0f));
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.61
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.hideSizePreview();
                OverlayService.this.closeKeyEdit();
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        linearLayout4.addView(label, new LinearLayout.LayoutParams(dp(30.0f), dp(30.0f)));
        linearLayout3.addView(linearLayout4);
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setOrientation(1);
        LinearLayout linearLayout6 = new LinearLayout(this);
        linearLayout6.setOrientation(0);
        linearLayout6.setGravity(16);
        linearLayout6.setPadding(dp(10.0f), dp(8.0f), dp(10.0f), dp(8.0f));
        linearLayout6.setBackground(round(-790021, 12.0f, 0, 0.0f));
        linearLayout6.addView(label("按键", 12.0f, -15263972, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayout6.addView(label(mapItem.comboText("+"), 12.0f, Ui.OVER_ACCENT, true));
        TextView label2 = label("重映", 11.5f, -9539974, true);
        label2.setPadding(dp(10.0f), 0, 0, 0);
        linearLayout6.addView(label2);
        linearLayout6.setClickable(true);
        linearLayout6.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.62
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeKeyEdit();
                OverlayService.this.remapKey(mapItem, runnable);
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(8.0f);
        linearLayout5.addView(linearLayout6, layoutParams);
        linearLayout5.addView(sectionTag("按键功能", 10));
        LinearLayout linearLayout7 = new LinearLayout(this);
        linearLayout7.setOrientation(0);
        linearLayout7.setGravity(16);
        linearLayout5.addView(linearLayout7);
        String[] strArr = {"点击", "按住", "连点", "拖动"};
        int i3 = 0;
        while (i3 < 4) {
            final int idxMode = i3;
            TextView chip = chip(strArr[i3], mapItem.mode == i3 ? true : z, new View.OnClickListener() { // from class: com.keyflow.OverlayService.63
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    if (idxMode == 3 && mapItem.mode != 3) {
                        mapItem.mode = 3;
                        Cfg.upsert(OverlayService.this, mapItem);
                        if (MapService.I != null) {
                            MapService.I.reload();
                        }
                        OverlayService.this.hideSizePreview();
                        OverlayService.this.closeKeyEdit();
                        OverlayService.this.closePanel();
                        OverlayService.this.closeSheet();
                        OverlayService.this.closeWheelEdit();
                        OverlayService.this.closeBatchEdit();
                        OverlayService.this.startPositioning(mapItem.id, 1);
                        Notif.toast(OverlayService.this, "先拖到拖动起点");
                        return;
                    }
                    mapItem.mode = idxMode;
                    if (idxMode == 2 && mapItem.repeatMs < 35) {
                        mapItem.repeatMs = 90;
                    }
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    OverlayService.this.openKeyEdit(mapItem, runnable);
                }
            });
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.rightMargin = dp(5.0f);
            linearLayout7.addView(chip, layoutParams2);
            i3++;
            z = false;
        }
        if (mapItem.mode == 2) {
            LinearLayout linearLayout8 = linearLayout5;
            i = 0;
            linearLayout2 = linearLayout4;
            linearLayout8.addView(sliderRow("连点频率", 35, 400, mapItem.repeatMs, " ms", 5, new ValueSink() { // from class: com.keyflow.OverlayService.64
                @Override // com.keyflow.OverlayService.ValueSink
                public void on(int i4) {
                    mapItem.repeatMs = i4;
                }
            }, new Runnable() { // from class: com.keyflow.OverlayService.65
                @Override // java.lang.Runnable
                public void run() {
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                }
            }));
            linearLayout = linearLayout8;
        } else {
            linearLayout = linearLayout5;
            linearLayout2 = linearLayout4;
            i = 0;
        }
        linearLayout.addView(sectionTag("按键触发方式", 12));
        LinearLayout linearLayout9 = new LinearLayout(this);
        linearLayout9.setOrientation(0);
        linearLayout9.setGravity(16);
        linearLayout.addView(linearLayout9);
        linearLayout9.addView(chip("按下就触发", mapItem.trigHold <= 0, new View.OnClickListener() { // from class: com.keyflow.OverlayService.66
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                mapItem.trigHold = 0;
                Cfg.upsert(OverlayService.this, mapItem);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                OverlayService.this.openKeyEdit(mapItem, runnable);
            }
        }), new LinearLayout.LayoutParams(-2, -2));
        TextView chip2 = chip("长按才触发", mapItem.trigHold > 0, new View.OnClickListener() { // from class: com.keyflow.OverlayService.67
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (mapItem.trigHold <= 0) {
                    mapItem.trigHold = 300;
                }
                Cfg.upsert(OverlayService.this, mapItem);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                OverlayService.this.openKeyEdit(mapItem, runnable);
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams3.leftMargin = dp(5.0f);
        linearLayout9.addView(chip2, layoutParams3);
        if (mapItem.trigHold > 0) {
            i2 = 12;
            linearLayout.addView(sliderRow("触发时长", 100, 1200, mapItem.trigHold, " ms", 50, new ValueSink() { // from class: com.keyflow.OverlayService.68
                @Override // com.keyflow.OverlayService.ValueSink
                public void on(int i4) {
                    mapItem.trigHold = i4;
                }
            }, new Runnable() { // from class: com.keyflow.OverlayService.69
                @Override // java.lang.Runnable
                public void run() {
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                }
            }));
        } else {
            i2 = 12;
        }
        if (mapItem.mode == 3) {
            linearLayout.addView(sliderRow("拖动时长", 80, 1200, mapItem.dragMs, " ms", 20, new ValueSink() { // from class: com.keyflow.OverlayService.70
                @Override // com.keyflow.OverlayService.ValueSink
                public void on(int i4) {
                    mapItem.dragMs = i4;
                }
            }, new Runnable() { // from class: com.keyflow.OverlayService.71
                @Override // java.lang.Runnable
                public void run() {
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                }
            }));
            linearLayout.addView(sliderRow("拖动延迟", 0, 2000, mapItem.dragDelay, " ms", 50, new ValueSink() { // from class: com.keyflow.OverlayService.72
                @Override // com.keyflow.OverlayService.ValueSink
                public void on(int i4) {
                    mapItem.dragDelay = i4;
                }
            }, new Runnable() { // from class: com.keyflow.OverlayService.73
                @Override // java.lang.Runnable
                public void run() {
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                }
            }));
        }
        linearLayout.addView(sectionTag("按钮", i2));
        linearLayout.addView(sliderRow("按钮大小", 0, 200, mapItem.size, " px", 5, new ValueSink() { // from class: com.keyflow.OverlayService.74
            @Override // com.keyflow.OverlayService.ValueSink
            public void on(int i4) {
                mapItem.size = i4;
                OverlayService.this.showSizePreview(mapItem, i4);
            }
        }, new Runnable() { // from class: com.keyflow.OverlayService.75
            @Override // java.lang.Runnable
            public void run() {
                OverlayService.this.hideSizePreview();
                Cfg.upsert(OverlayService.this, mapItem);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                OverlayService.this.refreshMarkers();
            }
        }));
        LinearLayout linearLayout10 = new LinearLayout(this);
        linearLayout10.setOrientation(0);
        linearLayout10.setGravity(16);
        linearLayout10.setPadding(0, dp(10.0f), 0, 0);
        LinearLayout linearLayout11 = new LinearLayout(this);
        linearLayout11.setOrientation(1);
        linearLayout11.addView(label("按钮区域内随机点击", 12.0f, -15263972, true));
        final TextView label3 = label(mapItem.jitter != 0 ? "范围内随机落点，跟着按钮大小走" : "固定扎在按钮中心", 10.0f, -7697768, false);
        label3.setPadding(0, dp(2.0f), 0, 0);
        linearLayout11.addView(label3);
        linearLayout10.addView(linearLayout11, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final Switch r2 = new Switch(this);
        Ui.tintSwitch(r2);
        r2.setChecked(mapItem.jitter != 0);
        r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.OverlayService.76
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z2) {
                mapItem.jitter = z2 ? -1 : 0;
                label3.setText(z2 ? "范围内随机落点，跟着按钮大小走" : "固定扎在按钮中心");
                Cfg.upsert(OverlayService.this, mapItem);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
            }
        });
        linearLayout10.addView(r2);
        linearLayout10.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.77
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                r2.setChecked(!r2.isChecked());
            }
        });
        linearLayout.addView(linearLayout10);
        TextView button = Ui.button(this, "完成", true, 40);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.78
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.hideSizePreview();
                OverlayService.this.closeKeyEdit();
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, dp(40.0f));
        layoutParams4.topMargin = dp(12.0f);
        linearLayout.addView(button, layoutParams4);
        LimitScrollView limitScrollView = new LimitScrollView(this);
        limitScrollView.maxHeight = Math.max(dp(200.0f), (this.sh - dp(24.0f)) - dp(72.0f));
        limitScrollView.addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
        linearLayout3.addView(limitScrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        final WindowManager.LayoutParams lp = lp(min, -2, 776);
        pageGeometry(lp, min);
        linearLayout2.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.OverlayService.79
            private float dx;
            private float dy;
            private int sx;
            private int sy;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.dx = motionEvent.getRawX();
                        this.dy = motionEvent.getRawY();
                        this.sx = lp.x;
                        this.sy = lp.y;
                        break;
                    case 2:
                        if (OverlayService.this.keyEdit != null && OverlayService.this.keyEditLp != null) {
                            OverlayService.this.keyEditLp.x = Cfg.clamp(this.sx + Math.round(motionEvent.getRawX() - this.dx), (-min) / 2, Math.max(OverlayService.this.dp(8.0f), OverlayService.this.sw - (min / 2)));
                            OverlayService.this.keyEditLp.y = Cfg.clamp(this.sy + Math.round(motionEvent.getRawY() - this.dy), 0, Math.max(OverlayService.this.dp(8.0f), OverlayService.this.sh - OverlayService.this.dp(80.0f)));
                            try {
                                OverlayService.this.wm.updateViewLayout(OverlayService.this.keyEdit, OverlayService.this.keyEditLp);
                                break;
                            } catch (Throwable th) {
                                break;
                            }
                        }
                        break;
                }
                return true;
            }
        });
        try {
            this.wm.addView(linearLayout3, lp);
            this.keyEdit = linearLayout3;
            this.keyEditLp = lp;
            slideInPage(linearLayout3, lp);
        } catch (Throwable th) {
            Diag.add("键位编辑面板打不开 " + th);
            Notif.toast(this, "键位编辑面板打不开");
        }
    }

    private int keyRadiusPx(MapItem mapItem) {
        return mapItem.size > 0 ? Math.max(dp(10.0f), mapItem.size) : dp(18.0f);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showSizePreview(MapItem mapItem, int i) {
        boolean z;
        SizeCircleView sizeCircleView;
        if (mapItem.x < 0 || mapItem.y < 0) {
            return;
        }
        int max = i > 0 ? Math.max(dp(10.0f), i) : dp(18.0f);
        int offsetX = mapItem.x + Cfg.offsetX(this) + mapItem.ox;
        int offsetY = mapItem.y + Cfg.offsetY(this) + mapItem.oy;
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (true) {
            if (!it.hasNext()) {
                z = false;
                break;
            }
            MapItem next = it.next();
            if (next.id != mapItem.id && next.kind == 0 && next.positioned()) {
                if (Math.hypot(((next.x + Cfg.offsetX(this)) + next.ox) - offsetX, ((next.y + Cfg.offsetY(this)) + next.oy) - offsetY) < keyRadiusPx(next) + max) {
                    z = true;
                    break;
                }
            }
        }
        int dp = dp(4.0f);
        if (this.sizePreview instanceof SizeCircleView) {
            sizeCircleView = (SizeCircleView) this.sizePreview;
        } else {
            hideSizePreview();
            sizeCircleView = new SizeCircleView(this);
            this.sizePreview = sizeCircleView;
        }
        sizeCircleView.red = z;
        sizeCircleView.r = max;
        WindowManager.LayoutParams lp = this.sizePreviewLp != null ? this.sizePreviewLp : lp(1, 1, 536);
        int i2 = (max * 2) + (dp * 2);
        lp.width = i2;
        lp.height = i2;
        int i3 = -max;
        lp.x = Math.max(i3, (offsetX - max) - dp);
        lp.y = Math.max(i3, (offsetY - max) - dp);
        try {
            if (this.sizePreviewLp == null) {
                this.sizePreviewLp = lp;
                this.wm.addView(this.sizePreview, lp);
            } else {
                this.wm.updateViewLayout(this.sizePreview, lp);
            }
            sizeCircleView.invalidate();
        } catch (Throwable th) {
            Diag.add("大小预览失败 " + th);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void hideSizePreview() {
        if (this.sizePreview != null) {
            remove(this.sizePreview);
            this.sizePreview = null;
        }
        this.sizePreviewLp = null;
    }

    /* JADX WARN: Code restructure failed: missing block: B:14:0x0032, code lost:
    
        r2 = new com.keyflow.MapItem();
        r2.id = com.keyflow.Cfg.nextId(r5);
        r2.kind = 2;
        r2.keyCode = -1;
        r2.mode = 1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:15:0x0045, code lost:
    
        if (r0 == null) goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:17:0x004b, code lost:
    
        if (r0.length() <= 0) goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:19:0x0055, code lost:
    
        if (r0.equals(getPackageName()) != false) goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:20:0x0057, code lost:
    
        r2.pkgs = r0;
        r2.layout = com.keyflow.Cfg.activeLayout(r5, r0);
     */
    /* JADX WARN: Code restructure failed: missing block: B:21:0x005f, code lost:
    
        com.keyflow.Cfg.upsert(r5, r2);
     */
    /* JADX WARN: Code restructure failed: missing block: B:22:0x0064, code lost:
    
        if (com.keyflow.MapService.I == null) goto L27;
     */
    /* JADX WARN: Code restructure failed: missing block: B:23:0x0066, code lost:
    
        com.keyflow.MapService.I.reload();
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private void startWheel() {
        MapItem mapItem;
        String fgStatic = MapService.fgStatic();
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (true) {
            if (!it.hasNext()) {
                mapItem = null;
                break;
            }
            mapItem = it.next();
            if (mapItem.kind == 2 && (fgStatic == null || fgStatic.length() == 0 || mapItem.matches(fgStatic))) {
                break;
            }
        }
        closePanel();
        startPositioning(mapItem.id);
        Notif.toast(this, "把准星拖到游戏摇杆位置");
    }

    private void startJoystick() {
        MapItem mapItem = new MapItem();
        mapItem.id = Cfg.nextId(this);
        mapItem.kind = 1;
        mapItem.keyCode = -1;
        mapItem.mode = 1;
        mapItem.radius = 120;
        mapItem.padR = 90;
        String fgStatic = MapService.fgStatic();
        if (fgStatic != null && fgStatic.length() > 0 && !fgStatic.equals(getPackageName())) {
            mapItem.pkgs = fgStatic;
        }
        Cfg.upsert(this, mapItem);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        closePanel();
        startPositioning(mapItem.id);
        Notif.toast(this, "摇杆已添加，半径可在键流里调");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showAddChoiceSheet() {
        closeSheet();
        this.newKeyLayout = this.panelLayout;
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(-2013265920);
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.80
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
            }
        });
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-251658241, 22.0f, 1728053247, 1.0f));
        linearLayout.setPadding(dp(16.0f), dp(14.0f), dp(16.0f), dp(12.0f));
        linearLayout.setClickable(true);
        linearLayout.addView(label("新增键位", 16.0f, -15263972, true));
        TextView label = label("先选一种添加方式", 11.5f, -7697768, false);
        label.setPadding(0, dp(4.0f), 0, dp(12.0f));
        linearLayout.addView(label);
        LinearLayout choiceRow = choiceRow("单独配置", "只配置一个键位");
        choiceRow.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.81
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.captureLoop = false;
                OverlayService.this.closeSheet();
                OverlayService.this.startCapture();
            }
        });
        linearLayout.addView(choiceRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout choiceRow2 = choiceRow("连续配置", "配完一个自动接着配下一个");
        choiceRow2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.82
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.captureLoop = true;
                OverlayService.this.closeSheet();
                OverlayService.this.startCapture();
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(10.0f);
        linearLayout.addView(choiceRow2, layoutParams);
        TextView label2 = label("视野滑动在键流的应用页里添加", 10.0f, -7697768, false);
        label2.setPadding(dp(4.0f), dp(10.0f), 0, 0);
        linearLayout.addView(label2);
        TextView sheetRow = sheetRow("取消", -9539974, new View.OnClickListener() { // from class: com.keyflow.OverlayService.83
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = dp(6.0f);
        linearLayout.addView(sheetRow, layoutParams2);
        new FrameLayout.LayoutParams(Math.min(dp(320.0f), this.sw - dp(40.0f)), -2, 81).bottomMargin = dp(18.0f);
        showPanelSheet(linearLayout);
    }

    private LinearLayout choiceRow(String str, String str2) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-592388, 12.0f, -1908752, 1.0f));
        linearLayout.setPadding(dp(14.0f), dp(9.0f), dp(14.0f), dp(9.0f));
        linearLayout.addView(label(str, 14.0f, -15263972, true));
        TextView label = label(str2, 10.0f, -7697768, false);
        label.setPadding(0, dp(3.0f), 0, 0);
        linearLayout.addView(label);
        return linearLayout;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void newLayoutPanel(String str) {
        String nextLayoutName = Cfg.nextLayoutName(this, str);
        Cfg.addLayout(this, str, nextLayoutName);
        Cfg.switchLayout(this, str, nextLayoutName);
        this.panelLayout = null;
        openPanel();
        Notif.toast(this, "已新建「" + nextLayoutName + "」，往里面加键位就行");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showLayoutMenu(final String str, final String str2) {
        closeSheet();
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-1, 22.0f, 0, 0.0f));
        linearLayout.setPadding(dp(20.0f), dp(18.0f), dp(20.0f), dp(14.0f));
        linearLayout.setClickable(true);
        linearLayout.addView(label("「" + str2 + "」", 18.0f, -15263972, true));
        TextView label = label("和键流应用页里的方案菜单一样", 11.5f, -7697768, false);
        label.setPadding(0, dp(4.0f), 0, dp(10.0f));
        linearLayout.addView(label);
        linearLayout.addView(sheetRow("复制到新方案", Ui.OVER_ACCENT, new View.OnClickListener() { // from class: com.keyflow.OverlayService.84
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String nextLayoutName = Cfg.nextLayoutName(OverlayService.this, str);
                int copyLayout = Cfg.copyLayout(OverlayService.this, str, str2, nextLayoutName);
                Cfg.switchLayout(OverlayService.this, str, nextLayoutName);
                OverlayService.this.closeSheet();
                OverlayService.this.panelLayout = nextLayoutName;
                OverlayService.this.openPanel();
                Notif.toast(OverlayService.this, "已复制 " + copyLayout + " 个键位到「" + nextLayoutName + "」");
            }
        }));
        if (!Cfg.DEFAULT_LAYOUT.equals(str2)) {
            linearLayout.addView(sheetRow("重命名", -15263972, new View.OnClickListener() { // from class: com.keyflow.OverlayService.85
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.renameLayoutPanel(str, str2);
                }
            }));
            linearLayout.addView(sheetRow("删除方案", -1750963, new View.OnClickListener() { // from class: com.keyflow.OverlayService.86
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.deleteLayoutPanel(str, str2);
                }
            }));
        }
        linearLayout.addView(sheetRow("取消", -9539974, new View.OnClickListener() { // from class: com.keyflow.OverlayService.87
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
                OverlayService.this.openPanel();
            }
        }));
        showPanelSheet(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renameLayoutPanel(final String str, final String str2) {
        closeSheet();
        KfDialog.input(this, true, "重命名方案", str2, "", "保存", new KfDialog.Action() { // from class: com.keyflow.OverlayService.88
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                OverlayService.this.openPanel();
            }
        }, new KfDialog.InputAction() { // from class: com.keyflow.OverlayService.89
            @Override // com.keyflow.KfDialog.InputAction
            public void onText(String str3) {
                if (str3.length() == 0 || str3.equals(str2)) {
                    return;
                }
                if (Cfg.layouts(OverlayService.this, str).contains(str3)) {
                    Notif.toast(OverlayService.this, "已经有同名方案");
                    return;
                }
                Cfg.renameLayout(OverlayService.this, str, str2, str3);
                OverlayService.this.panelLayout = str3;
                OverlayService.this.openPanel();
                Notif.toast(OverlayService.this, "已重命名为「" + str3 + "」");
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void deleteLayoutPanel(final String str, final String str2) {
        closeSheet();
        KfDialog.message(this, true, "删除方案「" + str2 + "」？", "这一套里的键位会一起删掉，其他方案不受影响。", "删除", new KfDialog.Action() { // from class: com.keyflow.OverlayService.90
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                int deleteLayout = Cfg.deleteLayout(OverlayService.this, str, str2);
                Cfg.switchLayout(OverlayService.this, str, Cfg.activeLayout(OverlayService.this, str));
                OverlayService.this.panelLayout = null;
                OverlayService.this.openPanel();
                Notif.toast(OverlayService.this, "已删除 " + deleteLayout + " 个键位");
            }
        }, "取消", new KfDialog.Action() { // from class: com.keyflow.OverlayService.91
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                OverlayService.this.openPanel();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void exportLayoutCode(String str, String str2) {
        if (str2 == null || str2.length() == 0) {
            str2 = Cfg.activeLayout(this, str);
        }
        try {
            LayoutCode.copyToClipboard(this, LayoutCode.encode(this, str, str2));
            Notif.toast(this, "键位码已复制");
        } catch (LayoutCode.CodeException e) {
            KfDialog.message(this, true, "生成失败", e.getMessage(), "知道了", null, null, null);
        } catch (Throwable th) {
            KfDialog.message(this, true, "生成失败", "生成键位码失败，请重试", "知道了", null, null, null);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void importLayoutCode(String strA, String str2A) {
        final String str = strA == null ? "" : strA;
        final String str2 = (str2A == null || str2A.length() == 0) ? Cfg.activeLayout(this, str) : str2A;
        fitToPanel(KfDialog.codeInput(this, true, "导入键位码", "粘贴 KF1- 开头的键位码，会写进方案「" + str2 + "」", "导入", new KfDialog.InputAction() { // from class: com.keyflow.OverlayService.92
            @Override // com.keyflow.KfDialog.InputAction
            public void onText(String str3) {
                try {
                    LayoutCode.Layout decode = LayoutCode.decode(str3);
                    SchemeSnapshot.ensure(OverlayService.this, str, str2);
                    if (!str2.equals(Cfg.activeLayout(OverlayService.this, str))) {
                        Cfg.switchLayout(OverlayService.this, str, str2);
                    }
                    LayoutCode.ImportResult apply = LayoutCode.apply(OverlayService.this, str, decode);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    OverlayService.this.refreshAll();
                    OverlayService.this.panelLayout = apply.layout;
                    OverlayService.this.openPanel();
                    Notif.toast(OverlayService.this, "已导入到方案「" + apply.layout + "」，共 " + apply.count + " 个键位");
                } catch (LayoutCode.CodeException e) {
                    KfDialog.message(OverlayService.this, true, "导入失败", e.getMessage(), "知道了", null, null, null);
                } catch (Throwable th) {
                    KfDialog.message(OverlayService.this, true, "导入失败", "导入键位码失败，请重试", "知道了", null, null, null);
                }
            }
        }));
    }

    private void fitToPanel(Dialog dialog) {
        Window window;
        if (dialog == null || this.panelLp == null || (window = dialog.getWindow()) == null) {
            return;
        }
        try {
            int min = this.panelLp.width > 0 ? this.panelLp.width : Math.min(dp(268.0f), this.sw - dp(24.0f));
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setGravity(51);
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.x = this.panelLp.x;
            attributes.y = Math.max(dp(8.0f), this.panelLp.y);
            attributes.width = min;
            attributes.height = -2;
            attributes.dimAmount = 0.0f;
            attributes.flags &= -3;
            attributes.flags |= 512;
            if (Build.VERSION.SDK_INT >= 28) {
                attributes.layoutInDisplayCutoutMode = 1;
            }
            window.setAttributes(attributes);
            window.setLayout(min, -2);
        } catch (Throwable th) {
            Diag.add("键位码弹窗定位失败 " + th);
        }
    }

    private static final class Chip {
        int code;
        int deviceId;
        boolean deviceIsMouse;
        String deviceName;
        TextView view;

        private Chip() {
        }
    }

    private void startMultiCapture() {
        if (MapService.I == null) {
            Notif.toast(this, "无障碍服务未开启");
            try {
                startActivity(new Intent("android.settings.ACCESSIBILITY_SETTINGS").addFlags(268435456));
                return;
            } catch (Throwable th) {
                return;
            }
        }
        closePanel();
        closeCross();
        this.chips.clear();
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(1140850688);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-871033568, 14.0f, 654311423, 0.0f));
        linearLayout.setPadding(dp(14.0f), dp(8.0f), dp(14.0f), dp(8.0f));
        linearLayout.addView(label("连续配置", 13.0f, -1, true));
        linearLayout.addView(label("按键加入 · 拖动摆放 · 长按删除", 10.0f, -3553572, false));
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, 49);
        layoutParams.topMargin = dp(10.0f);
        frameLayout.addView(linearLayout, layoutParams);
        FrameLayout frameLayout2 = new FrameLayout(this);
        frameLayout.addView(frameLayout2, new FrameLayout.LayoutParams(-1, -1));
        this.multiCanvas = frameLayout2;
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackground(round(-434825952, 22.0f, 872415231, 0.0f));
        linearLayout2.setPadding(dp(7.0f), dp(6.0f), dp(7.0f), dp(6.0f));
        TextView label = label("←", 15.0f, -1777166, true);
        label.setGravity(17);
        label.setBackground(round(620756991, 18.0f, 0, 0.0f));
        TextView label2 = label("✓", 17.0f, -1, true);
        label2.setGravity(17);
        label2.setBackground(Ui.overAccentGrad(this, 18.0f));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(36.0f), dp(34.0f));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(dp(42.0f), dp(34.0f));
        layoutParams3.leftMargin = dp(2.0f);
        linearLayout2.addView(label, layoutParams2);
        linearLayout2.addView(label2, layoutParams3);
        FrameLayout.LayoutParams layoutParams4 = new FrameLayout.LayoutParams(-2, -2, 81);
        layoutParams4.bottomMargin = dp(14.0f);
        frameLayout.addView(linearLayout2, layoutParams4);
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.93
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.stopMulti();
            }
        });
        label2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.94
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.saveMulti();
            }
        });
        this.multi = frameLayout;
        MapService.liveCapture = new MapService.KeyCapture() { // from class: com.keyflow.OverlayService.95
            @Override // com.keyflow.MapService.KeyCapture
            public void onCaptured(final int i) {
                OverlayService.this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.95.1
                    @Override // java.lang.Runnable
                    public void run() {
                        if (OverlayService.this.multi != null) {
                            OverlayService.this.addChip(i);
                        }
                    }
                });
            }
        };
        try {
            this.wm.addView(frameLayout, lp(-1, -1, 776));
            Diag.add("连续配置开始");
        } catch (Throwable th2) {
            this.multi = null;
            MapService.liveCapture = null;
            Diag.add("连续配置面板失败 " + th2);
            Notif.toast(this, "面板显示失败");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void addChip(int i) {
        if (i == 4) {
            stopMulti();
            return;
        }
        Iterator<Chip> it = this.chips.iterator();
        while (it.hasNext()) {
            if (it.next().code == i) {
                return;
            }
        }
        final Chip chip = new Chip();
        chip.code = i;
        chip.deviceId = MapService.lastKeyDeviceId;
        chip.deviceName = MapService.lastKeyDeviceName;
        chip.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
        TextView label = label(Keys.name(i), 12.0f, -12619808, true);
        label.setGravity(17);
        label.setBackground(round(-1275068417, 999.0f, 0, 0.0f));
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(dp(54.0f), dp(54.0f));
        int max = Math.max(4, this.sw / dp(64.0f));
        int size = this.chips.size();
        layoutParams.leftMargin = dp(10.0f) + ((size % max) * dp(64.0f));
        layoutParams.topMargin = dp(56.0f) + ((size / max) * dp(60.0f));
        label.setLayoutParams(layoutParams);
        chip.view = label;
        this.chips.add(chip);
        label.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.OverlayService.96
            final Runnable del = new Runnable() { // from class: com.keyflow.OverlayService.96.1
                @Override // java.lang.Runnable
                public void run() {
                    OverlayService.this.removeChip(chip);
                }
            };
            float downX;
            float downY;
            boolean moved;
            int startX;
            int startY;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                FrameLayout.LayoutParams layoutParams2 = (FrameLayout.LayoutParams) view.getLayoutParams();
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.downX = motionEvent.getRawX();
                        this.downY = motionEvent.getRawY();
                        this.startX = layoutParams2.leftMargin;
                        this.startY = layoutParams2.topMargin;
                        this.moved = false;
                        OverlayService.this.h.postDelayed(this.del, 700L);
                        view.setAlpha(0.75f);
                        return true;
                    case 1:
                    case 3:
                        OverlayService.this.h.removeCallbacks(this.del);
                        view.setAlpha(1.0f);
                        return true;
                    case 2:
                        float rawX = motionEvent.getRawX() - this.downX;
                        float rawY = motionEvent.getRawY() - this.downY;
                        if (!this.moved && Math.hypot(rawX, rawY) > OverlayService.this.dp(6.0f)) {
                            this.moved = true;
                            OverlayService.this.h.removeCallbacks(this.del);
                        }
                        if (this.moved) {
                            layoutParams2.leftMargin = Cfg.clamp(this.startX + ((int) rawX), 0, Math.max(0, OverlayService.this.sw - layoutParams2.width));
                            layoutParams2.topMargin = Cfg.clamp(this.startY + ((int) rawY), 0, Math.max(0, OverlayService.this.sh - layoutParams2.height));
                            view.setLayoutParams(layoutParams2);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        this.multiCanvas.addView(label);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void removeChip(Chip chip) {
        this.chips.remove(chip);
        if (this.multiCanvas != null) {
            this.multiCanvas.removeView(chip.view);
        }
        Notif.toast(this, Keys.name(chip.code) + " 已移除");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveMulti() {
        if (this.chips.isEmpty()) {
            Notif.toast(this, "还没有按键");
            return;
        }
        String fgStatic = MapService.fgStatic();
        int i = 0;
        for (Chip chip : this.chips) {
            MapItem mapItem = new MapItem();
            mapItem.id = Cfg.nextId(this);
            mapItem.keyCode = chip.code;
            mapItem.deviceId = chip.deviceId;
            mapItem.deviceName = chip.deviceName;
            mapItem.deviceIsMouse = chip.deviceIsMouse;
            mapItem.mode = 1;
            if (fgStatic != null && fgStatic.length() > 0 && !fgStatic.equals(getPackageName())) {
                mapItem.pkgs = fgStatic;
                mapItem.layout = Cfg.activeLayout(this, fgStatic);
            }
            int[] iArr = new int[2];
            chip.view.getLocationOnScreen(iArr);
            mapItem.x = iArr[0] + (chip.view.getWidth() / 2);
            mapItem.y = iArr[1] + (chip.view.getHeight() / 2);
            mapItem.screenW = this.sw;
            mapItem.screenH = this.sh;
            Cfg.upsert(this, mapItem);
            i++;
        }
        if (MapService.I != null) {
            MapService.I.reload();
        }
        stopMulti();
        refreshAll();
        Notif.toast(this, "已添加 " + i + " 个键位，可到键流里改模式");
        Diag.add("连续配置保存 " + i + " 个");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void stopMulti() {
        MapService.liveCapture = null;
        if (this.multi != null) {
            remove(this.multi);
            this.multi = null;
        }
        this.multiCanvas = null;
        this.chips.clear();
        refreshMarkers();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startCapture() {
        float f;
        closePanel();
        if (MapService.I == null) {
            Notif.toast(this, "无障碍服务未开启");
            try {
                startActivity(new Intent("android.settings.ACCESSIBILITY_SETTINGS").addFlags(268435456));
                return;
            } catch (Throwable th) {
                return;
            }
        }
        closeCross();
        this.capKeys.clear();
        this.capCombo = 0;
        this.capMode = 1;
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(-1728053248);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        int i = 17;
        linearLayout.setGravity(17);
        linearLayout.setBackground(round(-1, 22.0f, 0, 0.0f));
        linearLayout.setPadding(dp(18.0f), dp(22.0f), dp(18.0f), dp(16.0f));
        TextView label = label(this.captureLoop ? "按下要映射的按键（连续配置）" : "按下要映射的按键", 18.0f, -15263972, true);
        label.setGravity(17);
        TextView label2 = label("可以连续按多个键，点「确定」才结束\n返回键 = 取消", 11.5f, -7697768, false);
        label2.setGravity(17);
        label2.setLineSpacing(dp(2.0f), 1.0f);
        label2.setPadding(0, dp(8.0f), 0, dp(12.0f));
        this.capList = label("等待输入…", 20.0f, Ui.OVER_ACCENT, true);
        this.capList.setGravity(17);
        TextView label3 = label("（鼠标可点击此区域进行配置）", 9.5f, -7697768, false);
        label3.setGravity(17);
        label3.setPadding(0, dp(6.0f), 0, 0);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.setGravity(17);
        linearLayout2.setBackground(round(-987398, 14.0f, 0, 0.0f));
        linearLayout2.setPadding(dp(16.0f), dp(24.0f), dp(16.0f), dp(22.0f));
        linearLayout2.addView(this.capList);
        linearLayout2.addView(label3);
        this.capHint = label("", 10.0f, -7697768, false);
        this.capHint.setGravity(17);
        this.capHint.setLineSpacing(dp(2.0f), 1.0f);
        this.capHint.setPadding(0, dp(8.0f), 0, 0);
        TextView label4 = label("按键触发方式", 9.5f, -7697768, false);
        label4.setPadding(0, dp(14.0f), 0, 0);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(0);
        linearLayout3.setPadding(0, dp(8.0f), 0, 0);
        String[] strArr = {"短按", "长按"};
        int i2 = 0;
        while (true) {
            f = 13.0f;
            if (i2 >= 2) {
                break;
            }
            final int idxTrig = i2;
            TextView label5 = label(strArr[i2], 13.0f, -9539974, true);
            label5.setGravity(i);
            label5.setBackground(round(-987398, 12.0f, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, dp(40.0f), 1.0f);
            if (i2 > 0) {
                layoutParams.leftMargin = dp(8.0f);
            }
            label5.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.97
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.capTrig = idxTrig == 0 ? 0 : Cfg.trigHoldMs(OverlayService.this);
                    OverlayService.this.refreshCapture();
                }
            });
            this.capModeChips[i2] = label5;
            linearLayout3.addView(label5, layoutParams);
            i2++;
            i = 17;
        }
        this.capTrigBox = new LinearLayout(this);
        this.capTrigBox.setOrientation(1);
        this.capTrigBox.setPadding(0, dp(6.0f), 0, 0);
        this.capTrigBox.setVisibility(8);
        LinearLayout linearLayout4 = new LinearLayout(this);
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        linearLayout4.addView(label("长按要按住多久", 9.5f, -7697768, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.capTrigValue = label("", 9.5f, Ui.OVER_ACCENT, true);
        linearLayout4.addView(this.capTrigValue);
        this.capTrigBox.addView(linearLayout4);
        this.capTrigBar = Ui.slider(this);
        this.capTrigBar.setMax(22);
        this.capTrigBar.setProgressTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        this.capTrigBar.setThumbTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        this.capTrigBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.OverlayService.98
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i3, boolean z) {
                if (z) {
                    OverlayService.this.capTrig = (i3 * 50) + 100;
                    Cfg.setInt(OverlayService.this, "trig_hold_ms", OverlayService.this.capTrig);
                    OverlayService.this.refreshCapture();
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        this.capTrigBox.addView(this.capTrigBar);
        this.capComboRow = new LinearLayout(this);
        this.capComboRow.setOrientation(0);
        this.capComboRow.setPadding(0, dp(8.0f), 0, 0);
        String[] strArr2 = {"同时按", "顺序按"};
        int i3 = 0;
        while (i3 < 2) {
            final int idxCombo = i3;
            TextView label6 = label(strArr2[i3], f, -9539974, true);
            label6.setGravity(17);
            label6.setBackground(round(-987398, 12.0f, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, dp(40.0f), 1.0f);
            if (i3 > 0) {
                layoutParams2.leftMargin = dp(8.0f);
            }
            label6.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.99
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.capCombo = idxCombo;
                    OverlayService.this.refreshCapture();
                }
            });
            this.capChips[i3] = label6;
            this.capComboRow.addView(label6, layoutParams2);
            i3++;
            f = 13.0f;
        }
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setOrientation(0);
        TextView label7 = label("重录", 12.0f, -9539974, true);
        label7.setGravity(17);
        label7.setBackground(round(-987398, 12.0f, 0, 0.0f));
        label7.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.100
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.capKeys.clear();
                OverlayService.this.capCombo = 0;
                OverlayService.this.refreshCapture();
            }
        });
        TextView label8 = label("取消", 12.0f, -9539974, true);
        label8.setGravity(17);
        label8.setBackground(round(-987398, 12.0f, 0, 0.0f));
        label8.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.101
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.capKeys.clear();
                OverlayService.this.captureSwipe = false;
                OverlayService.this.captureLoop = false;
                OverlayService.this.hideCapture();
                OverlayService.this.refreshMarkers();
            }
        });
        this.capOk = label("确定", 14.0f, -1, true);
        this.capOk.setGravity(17);
        this.capOk.setBackground(Ui.overAccentGrad(this, 12.0f));
        this.capOk.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.102
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.confirmCapture();
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, dp(44.0f), 1.0f);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(0, dp(44.0f), 1.0f);
        LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(0, dp(44.0f), 2.0f);
        layoutParams4.leftMargin = dp(6.0f);
        layoutParams5.leftMargin = dp(8.0f);
        linearLayout5.addView(label7, layoutParams3);
        linearLayout5.addView(label8, layoutParams4);
        linearLayout5.addView(this.capOk, layoutParams5);
        linearLayout.addView(label);
        linearLayout.addView(label2);
        linearLayout2.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.OverlayService.103
            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                int codeOfEvent;
                if (motionEvent.getActionMasked() == 0 && (codeOfEvent = Keys.codeOfEvent(motionEvent)) != 0 && !OverlayService.this.capKeys.contains(Integer.valueOf(codeOfEvent))) {
                    OverlayService.this.capKeys.add(Integer.valueOf(codeOfEvent));
                    OverlayService.this.refreshCapture();
                }
                return true;
            }
        });
        this.capArrow = label("↓", 13.0f, -7697768, true);
        this.capArrow.setGravity(17);
        this.capArrow.setPadding(0, dp(4.0f), 0, 0);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        linearLayout.addView(this.capHint);
        linearLayout.addView(label4);
        linearLayout.addView(linearLayout3);
        linearLayout.addView(this.capTrigBox);
        linearLayout.addView(this.capArrow);
        linearLayout.addView(this.capComboRow);
        LinearLayout.LayoutParams layoutParams6 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams6.topMargin = dp(14.0f);
        linearLayout.addView(linearLayout5, layoutParams6);
        int min = Math.min(dp(268.0f), this.sw - dp(24.0f));
        ScrollView scroll = Ui.scroll(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
        linearLayout.measure(View.MeasureSpec.makeMeasureSpec(min - dp(2.0f), 1073741824), 0);
        int min2 = Math.min(linearLayout.getMeasuredHeight(), Math.max(dp(220.0f), this.sh - dp(24.0f)));
        LinearLayout linearLayout6 = new LinearLayout(this);
        linearLayout6.setOrientation(1);
        linearLayout6.setBackground(round(-218103809, 22.0f, 1728053247, 1.0f));
        linearLayout6.setClickable(true);
        linearLayout6.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        int[] sideXY = sideXY(min, min2);
        FrameLayout.LayoutParams layoutParams7 = new FrameLayout.LayoutParams(min, min2, 51);
        layoutParams7.leftMargin = sideXY[0];
        layoutParams7.topMargin = sideXY[1];
        frameLayout.addView(linearLayout6, layoutParams7);
        this.capture = frameLayout;
        this.capLp = lp(-1, -1, 776);
        try {
            this.wm.addView(this.capture, this.capLp);
            MapService.liveCapture = new MapService.KeyCapture() { // from class: com.keyflow.OverlayService.104
                @Override // com.keyflow.MapService.KeyCapture
                public void onCaptured(final int i4) {
                    OverlayService.this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.104.1
                        @Override // java.lang.Runnable
                        public void run() {
                            if (OverlayService.this.capture == null) {
                                return;
                            }
                            if (i4 == 4 || i4 == 111) {
                                OverlayService.this.capKeys.clear();
                                OverlayService.this.captureSwipe = false;
                                OverlayService.this.captureLoop = false;
                                OverlayService.this.hideCapture();
                                OverlayService.this.refreshMarkers();
                                return;
                            }
                            if (!OverlayService.this.capKeys.contains(Integer.valueOf(i4))) {
                                OverlayService.this.capKeys.add(Integer.valueOf(i4));
                                OverlayService.this.refreshCapture();
                            }
                        }
                    });
                }
            };
            refreshCapture();
            Diag.add("等待按键捕获（多键）");
        } catch (Throwable th2) {
            this.capture = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshCapture() {
        String str;
        int i;
        if (this.capList == null) {
            return;
        }
        if (this.capKeys.isEmpty()) {
            this.capList.setText("等待输入…");
            this.capList.setTextSize(20.0f);
            this.capHint.setText("按一个键就是普通键位；按两个以上可以当组合键");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i2 = 0; i2 < this.capKeys.size(); i2++) {
                if (i2 > 0) {
                    sb.append(" + ");
                }
                sb.append(Keys.name(this.capKeys.get(i2).intValue()));
            }
            this.capList.setText(sb.toString());
            this.capList.setTextSize(this.capKeys.size() > 3 ? 12.0f : this.capKeys.size() > 1 ? 15 : 20);
            TextView textView = this.capHint;
            if (this.capKeys.size() >= 2) {
                str = "同时按：几个键一起按住才生效\n顺序按：按这个先后依次按下（1.5 秒内）";
            } else {
                str = "只有一个键：普通键位，不用选组合";
            }
            textView.setText(str);
        }
        boolean z = this.capKeys.size() >= 2;
        if (this.capTrigBox != null) {
            this.capTrigBox.setVisibility(this.capTrig > 0 ? 0 : 8);
        }
        if (this.capTrigValue != null) {
            this.capTrigValue.setText(this.capTrig + " ms");
        }
        if (this.capTrigBar != null && this.capTrig > 0 && this.capTrigBar.getProgress() != (i = (this.capTrig - 100) / 50)) {
            this.capTrigBar.setProgress(i);
        }
        if (this.capComboRow != null) {
            this.capComboRow.setVisibility(z ? 0 : 8);
        }
        if (this.capArrow != null) {
            this.capArrow.setVisibility(z ? 0 : 8);
        }
        int i3 = 0;
        while (true) {
            if (i3 >= this.capChips.length) {
                break;
            }
            if (this.capChips[i3] != null) {
                boolean z2 = z && i3 == this.capCombo;
                this.capChips[i3].setTextColor(z2 ? -1 : -9539974);
                this.capChips[i3].setBackground(z2 ? Ui.overAccentGrad(this, 12.0f) : round(-987398, 12.0f, 0, 0.0f));
            }
            i3++;
        }
        int i4 = 0;
        while (i4 < this.capModeChips.length) {
            if (this.capModeChips[i4] != null) {
                boolean z3 = (i4 == 0) == (this.capTrig == 0);
                this.capModeChips[i4].setTextColor(z3 ? -1 : -9539974);
                this.capModeChips[i4].setBackground(z3 ? Ui.overAccentGrad(this, 12.0f) : round(-987398, 12.0f, 0, 0.0f));
            }
            i4++;
        }
        if (this.capOk != null) {
            this.capOk.setAlpha(this.capKeys.isEmpty() ? 0.4f : 1.0f);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void confirmCapture() {
        if (this.capKeys.isEmpty()) {
            Notif.toast(this, "先按一个键");
            return;
        }
        int size = this.capKeys.size();
        int[] iArr = new int[size];
        for (int i = 0; i < size; i++) {
            iArr[i] = this.capKeys.get(i).intValue();
        }
        int i2 = this.capCombo;
        int i3 = this.capMode;
        int i4 = this.capTrig;
        this.capKeys.clear();
        hideCapture();
        if (size == 1 && this.captureSwipe) {
            createSwipeKey(iArr[0]);
        } else {
            this.captureSwipe = false;
            showNewKeySheet(iArr, i2, i3, i4);
        }
    }

    private void createSwipeKey(int i) {
        this.captureSwipe = false;
        MapItem mapItem = new MapItem();
        mapItem.id = Cfg.nextId(this);
        mapItem.keyCode = i;
        mapItem.deviceId = MapService.lastKeyDeviceId;
        mapItem.deviceName = MapService.lastKeyDeviceName;
        mapItem.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
        mapItem.mode = 1;
        String fgStatic = MapService.fgStatic();
        if (fgStatic != null && fgStatic.length() > 0 && !fgStatic.equals(getPackageName())) {
            mapItem.pkgs = fgStatic;
            mapItem.layout = this.newKeyLayout != null ? this.newKeyLayout : Cfg.activeLayout(this, fgStatic);
        }
        Cfg.upsert(this, mapItem);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        closeSheet();
        startPositioning(mapItem.id, 1);
        Notif.toast(this, "先拖到滑动起点");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void hideCapture() {
        if (this.capture != null) {
            remove(this.capture);
            this.capture = null;
        }
        MapService.capture = null;
        MapService.liveCapture = null;
        this.capList = null;
        this.capHint = null;
        this.capOk = null;
        this.capComboRow = null;
    }

    private void showNewKeySheet(final int[] iArr, final int i, int i2, final int i3) {
        closeSheet();
        final int i4 = iArr[0];
        StringBuilder sb = new StringBuilder();
        for (int i5 = 0; i5 < iArr.length; i5++) {
            if (i5 > 0) {
                sb.append("+");
            }
            sb.append(Keys.name(iArr[i5]));
        }
        String sb2 = iArr.length > 1 ? sb.toString() : Keys.name(i4);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(-2013265920);
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.105
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
                OverlayService.this.refreshMarkers();
            }
        });
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-1, 22.0f, 0, 0.0f));
        linearLayout.setPadding(dp(20.0f), dp(18.0f), dp(20.0f), dp(16.0f));
        linearLayout.setClickable(true);
        View label = label("新键位 · " + sb2, 18.0f, -15263972, true);
        TextView label2 = label(iArr.length >= 2 ? (i == 1 ? "顺序按" : "同时按") + " · 按键功能" : "按键功能", 11.5f, -7697768, false);
        label2.setPadding(0, dp(4.0f), 0, dp(12.0f));
        linearLayout.addView(label);
        linearLayout.addView(label2);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        final int[] iArr2 = {Math.max(0, Math.min(4, i2))};
        final TextView[] textViewArr = new TextView[5];
        String[] strArr = {"点击", "按住", "连点", "拖动", "摇杆"};
        int i6 = 0;
        for (int i7 = 5; i6 < i7; i7 = 5) {
            final int idxNew = i6;
            TextView label3 = label(strArr[i6], 12.5f, -9539974, true);
            label3.setGravity(17);
            label3.setBackground(round(-987398, 12.0f, 0, 0.0f));
            textViewArr[i6] = label3;
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, dp(44.0f), 1.0f);
            if (i6 > 0) {
                layoutParams.leftMargin = dp(6.0f);
            }
            linearLayout2.addView(label3, layoutParams);
            label3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.106
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    iArr2[0] = idxNew;
                    int i8 = 0;
                    while (i8 < textViewArr.length) {
                        textViewArr[i8].setTextColor(i8 == idxNew ? -1 : -9539974);
                        textViewArr[i8].setBackground(i8 == idxNew ? Ui.overAccentGrad(OverlayService.this, 12.0f) : OverlayService.this.round(-987398, 12.0f, 0, 0.0f));
                        i8++;
                    }
                }
            });
            i6++;
        }
        textViewArr[iArr2[0]].setTextColor(-1);
        textViewArr[iArr2[0]].setBackground(Ui.overAccentGrad(this, 12.0f));
        linearLayout.addView(linearLayout2);
        TextView label4 = label("下一步：定位", 14.0f, -1, true);
        label4.setGravity(17);
        label4.setBackground(Ui.overAccentGrad(this, 14.0f));
        label4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.107
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String activeLayout;
                String activeLayout2;
                MapItem mapItem = new MapItem();
                mapItem.id = Cfg.nextId(OverlayService.this);
                mapItem.deviceId = MapService.lastKeyDeviceId;
                mapItem.deviceName = MapService.lastKeyDeviceName;
                mapItem.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
                if (iArr2[0] == 4) {
                    mapItem.kind = 2;
                    mapItem.keyCode = -1;
                    mapItem.mode = 1;
                    mapItem.wheelRadius = 170;
                    mapItem.ku = 51;
                    mapItem.kd = 47;
                    mapItem.kl = 29;
                    mapItem.kr = 32;
                    String fgStatic = MapService.fgStatic();
                    if (fgStatic != null && fgStatic.length() > 0 && !fgStatic.equals(OverlayService.this.getPackageName())) {
                        mapItem.pkgs = fgStatic;
                        if (OverlayService.this.newKeyLayout != null) {
                            activeLayout2 = OverlayService.this.newKeyLayout;
                        } else {
                            activeLayout2 = Cfg.activeLayout(OverlayService.this, fgStatic);
                        }
                        mapItem.layout = activeLayout2;
                    }
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    OverlayService.this.closeSheet();
                    OverlayService.this.startPositioning(mapItem.id);
                    return;
                }
                mapItem.keyCode = i4;
                mapItem.mode = iArr2[0];
                mapItem.trigHold = i3;
                if (iArr.length >= 2) {
                    mapItem.comboKeys = iArr;
                    mapItem.combo = i;
                }
                String fgStatic2 = MapService.fgStatic();
                if (fgStatic2 != null && fgStatic2.length() > 0 && !fgStatic2.equals(OverlayService.this.getPackageName())) {
                    mapItem.pkgs = fgStatic2;
                    if (OverlayService.this.newKeyLayout != null) {
                        activeLayout = OverlayService.this.newKeyLayout;
                    } else {
                        activeLayout = Cfg.activeLayout(OverlayService.this, fgStatic2);
                    }
                    mapItem.layout = activeLayout;
                }
                Cfg.upsert(OverlayService.this, mapItem);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                OverlayService.this.closeSheet();
                OverlayService.this.startPositioning(mapItem.id, mapItem.mode == 3 ? 1 : 0);
            }
        });
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(0);
        TextView label5 = label("取消", 14.0f, -9539974, true);
        label5.setGravity(17);
        label5.setBackground(round(-987398, 14.0f, 0, 0.0f));
        label5.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.108
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.captureLoop = false;
                OverlayService.this.closeSheet();
                OverlayService.this.refreshMarkers();
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, dp(48.0f), 1.0f);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, dp(48.0f), 2.0f);
        layoutParams3.leftMargin = dp(8.0f);
        linearLayout3.addView(label5, layoutParams2);
        linearLayout3.addView(label4, layoutParams3);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, dp(48.0f));
        layoutParams4.topMargin = dp(16.0f);
        linearLayout.addView(linearLayout3, layoutParams4);
        showPanelSheet(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startSlideBox() {
        closeSlideBox();
        closePanel();
        closeSheet();
        closeCross();
        closeRange();
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(1711276032);
        frameLayout.setClickable(true);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-184549377, 18.0f, 872415231, 0.0f));
        linearLayout.setPadding(dp(14.0f), dp(14.0f), dp(14.0f), dp(12.0f));
        linearLayout.setClickable(true);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        int i = 16;
        linearLayout2.setGravity(16);
        int i2 = -15263972;
        linearLayout2.addView(label("滑动按键", 16.0f, -15263972, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        float f = 13.0f;
        TextView label = label("✕", 13.0f, -9539974, true);
        label.setGravity(17);
        label.setBackground(round(-987398, 12.0f, 0, 0.0f));
        label.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.109
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSlideBox();
            }
        });
        linearLayout2.addView(label, new LinearLayout.LayoutParams(dp(30.0f), dp(30.0f)));
        linearLayout.addView(linearLayout2);
        this.slideTip = label("点一行，再按蓝牙设备上的按键", 10.5f, -7697768, false);
        this.slideTip.setPadding(0, dp(4.0f), 0, 0);
        linearLayout.addView(this.slideTip);
        int i3 = 1;
        while (i3 <= 4) {
            final int idxSlide = i3;
            TextView label2 = label("", f, i2, true);
            label2.setGravity(i);
            label2.setPadding(dp(12.0f), dp(10.0f), dp(12.0f), dp(10.0f));
            label2.setBackground(round(-790021, 12.0f, 587202559, 0.0f));
            label2.setClickable(true);
            label2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.110
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.captureSlide(idxSlide);
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = dp(8.0f);
            linearLayout.addView(label2, layoutParams);
            this.slideRows[i3] = label2;
            i3++;
            i = 16;
            i2 = -15263972;
            f = 13.0f;
        }
        TextView label3 = label("滑动灵敏度", 11.0f, -7697768, true);
        label3.setPadding(0, dp(10.0f), 0, 0);
        linearLayout.addView(label3);
        SeekBar slider = Ui.slider(this);
        slider.setMax(22);
        slider.setProgress(Math.max(0, Math.min(22, (slideSpeed() - 200) / 100)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.OverlayService.111
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i4, boolean z) {
                if (z) {
                    OverlayService.this.setSlideSpeed((i4 * 100) + 200);
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        linearLayout.addView(slider);
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(Math.min(dp(300.0f), (int) (this.sw * 0.42f)), -2, 8388627);
        layoutParams2.leftMargin = dp(12.0f);
        frameLayout.addView(linearLayout, layoutParams2);
        try {
            this.wm.addView(frameLayout, lp(-1, -1, 776));
            this.slideRoot = frameLayout;
            slideRefresh();
            Diag.add("打开滑动按键小窗");
        } catch (Throwable th) {
            Notif.toast(this, "滑动按键窗口打不开");
            Diag.add("滑动按键窗口添加失败 " + th);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeSlideBox() {
        if (this.slideRoot != null) {
            remove(this.slideRoot);
            this.slideRoot = null;
        }
        for (int i = 0; i < this.slideRows.length; i++) {
            this.slideRows[i] = null;
        }
        this.slideTip = null;
        if (MapService.capture != null) {
            MapService.capture = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void captureSlide(final int i) {
        if (this.slideTip != null) {
            this.slideTip.setText("请按「" + SLIDE_DIR[i] + "」对应的键…");
        }
        MapService.capture = new MapService.KeyCapture() { // from class: com.keyflow.OverlayService.112
            @Override // com.keyflow.MapService.KeyCapture
            public void onCaptured(final int i2) {
                OverlayService.this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.112.1
                    @Override // java.lang.Runnable
                    public void run() {
                        OverlayService.this.slideAssign(i, i2);
                    }
                });
            }
        };
        Notif.toast(this, "请按蓝牙设备上「" + SLIDE_DIR[i] + "」那个键");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void slideAssign(int i, int i2) {
        MapItem mapItem;
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (true) {
            if (!it.hasNext()) {
                mapItem = null;
                break;
            }
            mapItem = it.next();
            if (mapItem.kind == 0 && mapItem.dir == i) {
                break;
            }
        }
        if (mapItem == null) {
            mapItem = new MapItem();
            mapItem.id = Cfg.nextId(this);
            mapItem.kind = 0;
            mapItem.dir = i;
        }
        mapItem.keyCode = i2;
        mapItem.mode = 1;
        mapItem.enabled = true;
        if (!mapItem.positioned()) {
            mapItem.x = this.sw / 2;
            mapItem.y = this.sh / 2;
        }
        Cfg.upsert(this, mapItem);
        ensureViewItem();
        if (MapService.I != null) {
            MapService.I.reload();
        }
        if (this.slideTip != null) {
            this.slideTip.setText("点一行，再按蓝牙设备上的按键");
        }
        slideRefresh();
        Notif.toast(this, SLIDE_DIR[i] + " = " + Keys.name(i2));
        Diag.add("滑动按键 " + SLIDE_DIR[i] + " = " + Keys.name(i2));
    }

    private void ensureViewItem() {
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (it.hasNext()) {
            if (it.next().kind == 3) {
                return;
            }
        }
        MapItem mapItem = new MapItem();
        mapItem.id = Cfg.nextId(this);
        mapItem.kind = 3;
        mapItem.x = Math.round(this.sw * 0.55f);
        mapItem.y = Math.round(this.sh * 0.55f);
        mapItem.vdist = 260;
        mapItem.vspeed = slideSpeed();
        Cfg.upsert(this, mapItem);
    }

    private int slideSpeed() {
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 3) {
                return mapItem.vspeed;
            }
        }
        return 900;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setSlideSpeed(int i) {
        List<MapItem> items = Cfg.items(this);
        boolean z = false;
        for (MapItem mapItem : items) {
            if (mapItem.kind == 3) {
                mapItem.vspeed = i;
                z = true;
            }
        }
        if (z) {
            Cfg.saveItems(this, items);
        }
        Cfg.setInt(this, "slide_speed", i);
        if (MapService.I != null) {
            MapService.I.reload();
        }
    }

    private int slideDirKey(int i) {
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 0 && mapItem.dir == i && mapItem.keyCode > 0) {
                return mapItem.keyCode;
            }
        }
        return 0;
    }

    private void slideRefresh() {
        for (int i = 1; i <= 4; i++) {
            TextView textView = this.slideRows[i];
            if (textView != null) {
                int slideDirKey = slideDirKey(i);
                textView.setText(SLIDE_DIR[i] + "\u3000" + (slideDirKey == 0 ? "未设置（点这里）" : Keys.name(slideDirKey)));
            }
        }
    }

    private int[] defaultMouseCenter() {
        String fgStatic = MapService.fgStatic();
        boolean z = fgStatic == null || fgStatic.length() == 0 || fgStatic.equals(getPackageName());
        int offsetX = Cfg.offsetX(this);
        int offsetY = Cfg.offsetY(this);
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 3 && mapItem.positioned() && (z || Cfg.active(mapItem, this, fgStatic))) {
                return new int[]{mapItem.x + offsetX + mapItem.ox, mapItem.y + offsetY + mapItem.oy};
            }
        }
        return new int[]{this.sw / 2, this.sh / 2};
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startMouseRangePos() {
        startRangePos(false);
    }

    private int[] defaultViewCenter() {
        return new int[]{getResources().getDisplayMetrics().widthPixels / 2, getResources().getDisplayMetrics().heightPixels / 2};
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startViewRangePos() {
        startRangePos(true);
    }

    private void startRangePos(final boolean z) {
        closePanel();
        closeCross();
        closeRange();
        clearMarkers();
        final RangeView rangeView = new RangeView(this);
        this.rangeView = rangeView;
        int viewCx = z ? Cfg.viewCx(this) : Cfg.mouseCx(this);
        int viewCy = z ? Cfg.viewCy(this) : Cfg.mouseCy(this);
        if (viewCx < 0 || viewCy < 0) {
            int[] defaultViewCenter = z ? defaultViewCenter() : defaultMouseCenter();
            int i = defaultViewCenter[0];
            viewCy = defaultViewCenter[1];
            viewCx = i;
        }
        rangeView.cx = viewCx;
        rangeView.cy = viewCy;
        rangeView.pct = z ? Cfg.viewRangePct(this) : Cfg.mouseRangePct(this);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.addView(rangeView, new FrameLayout.LayoutParams(-1, -1));
        int min = Math.min(this.sw - dp(24.0f), Math.max(dp(168.0f), (this.sw - dp(24.0f)) / 5));
        final TextView label = label("拖动屏幕选圆心", 10.0f, -3553572, true);
        label.setSingleLine(true);
        label.setGravity(17);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-434825952, 14.0f, 872415231, 0.0f));
        linearLayout.setPadding(dp(9.0f), dp(5.0f), dp(9.0f), dp(5.0f));
        final TextView label2 = label("", 10.5f, -1777166, true);
        label2.setSingleLine(true);
        linearLayout.addView(label2);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        SeekBar slider = Ui.slider(this);
        slider.setMax(45);
        slider.setProgress(rangeView.pct);
        slider.setProgressTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.OverlayService.113
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i2, boolean z2) {
                rangeView.setPct(i2);
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        linearLayout2.addView(slider, new LinearLayout.LayoutParams(0, dp(28.0f), 1.0f));
        TextView label3 = label("←", 11.0f, -1777166, true);
        label3.setGravity(17);
        label3.setBackground(round(620756991, 13.0f, 0, 0.0f));
        label3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.114
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeRange();
                OverlayService.this.refreshMarkers();
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(24.0f), dp(24.0f));
        layoutParams.leftMargin = dp(3.0f);
        linearLayout2.addView(label3, layoutParams);
        TextView label4 = label("✓", 12.0f, -1, true);
        label4.setGravity(17);
        label4.setBackground(Ui.overAccentGrad(this, 13.0f));
        label4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.115
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                int i2 = rangeView.pct;
                int screenX = rangeView.screenX();
                int screenY = rangeView.screenY();
                if (z) {
                    Cfg.setInt(OverlayService.this, "view_range_pct", i2);
                    Cfg.setInt(OverlayService.this, "view_cx", screenX);
                    Cfg.setInt(OverlayService.this, "view_cy", screenY);
                } else {
                    Cfg.setInt(OverlayService.this, "mouse_range_pct", i2);
                    Cfg.setInt(OverlayService.this, "mouse_cx", screenX);
                    Cfg.setInt(OverlayService.this, "mouse_cy", screenY);
                }
                OverlayService.this.closeRange();
                OverlayService.this.refreshMarkers();
                String str = z ? "键盘滑动" : "鼠标";
                Notif.toast(OverlayService.this, i2 <= 0 ? str + "移动范围已关闭" : str + "范围已保存：" + i2 + "% · " + screenX + "," + screenY);
                Diag.add(str + "范围保存 " + i2 + "% " + screenX + "," + screenY);
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(28.0f), dp(24.0f));
        layoutParams2.leftMargin = dp(4.0f);
        linearLayout2.addView(label4, layoutParams2);
        linearLayout.addView(linearLayout2);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setGravity(1);
        linearLayout3.addView(label, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(min, -2);
        layoutParams3.topMargin = dp(4.0f);
        linearLayout3.addView(linearLayout, layoutParams3);
        FrameLayout.LayoutParams layoutParams4 = new FrameLayout.LayoutParams(-1, -2, 80);
        layoutParams4.leftMargin = dp(12.0f);
        layoutParams4.rightMargin = dp(12.0f);
        layoutParams4.bottomMargin = dp(14.0f);
        frameLayout.addView(linearLayout3, layoutParams4);
        rangeView.setListener(new RangeView.Listener() { // from class: com.keyflow.OverlayService.116
            @Override // com.keyflow.OverlayService.RangeView.Listener
            public void onChanged() {
                OverlayService.this.updateRangeTip(label2, label, rangeView);
            }
        });
        updateRangeTip(label2, label, rangeView);
        this.rangeRoot = frameLayout;
        this.rangeLp = lp(-1, -1, 776);
        try {
            this.wm.addView(frameLayout, this.rangeLp);
            this.h.post(new Runnable() { // from class: com.keyflow.OverlayService.117
                @Override // java.lang.Runnable
                public void run() {
                    OverlayService.this.updateRangeTip(label2, label, rangeView);
                }
            });
            Diag.add("开始定位鼠标范围 pct=" + rangeView.pct);
        } catch (Throwable th) {
            Diag.add("范围定位添加失败 " + th);
            this.rangeRoot = null;
            this.rangeView = null;
            Notif.toast(this, "范围定位打不开");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateRangeTip(TextView textView, TextView textView2, RangeView rangeView) {
        if (textView == null || rangeView == null) {
            return;
        }
        int rangeConflicts = rangeConflicts(rangeView);
        rangeView.setWarn(rangeConflicts > 0);
        if (rangeView.pct <= 0) {
            textView.setText("已关闭");
            textView.setTextColor(-3553572);
            if (textView2 != null) {
                textView2.setText("拖动屏幕选圆心");
                textView2.setTextColor(-3553572);
                return;
            }
            return;
        }
        textView.setText("半径 " + rangeView.pct + "%");
        textView.setTextColor(-1777166);
        if (textView2 != null) {
            if (rangeConflicts > 0) {
                textView2.setText("⚠ 圈内有 " + rangeConflicts + " 个键位，可能互相干扰");
                textView2.setTextColor(-34182);
            } else {
                textView2.setText("拖动屏幕选圆心 · 圈内没有键位");
                textView2.setTextColor(-3553572);
            }
        }
    }

    private int rangeConflicts(RangeView rangeView) {
        boolean z;
        int i = 0;
        if (rangeView.radiusPx() <= 0) {
            return 0;
        }
        int screenX = rangeView.screenX();
        int screenY = rangeView.screenY();
        int offsetX = Cfg.offsetX(this);
        int offsetY = Cfg.offsetY(this);
        String fgStatic = MapService.fgStatic();
        if (fgStatic != null && fgStatic.length() != 0 && !fgStatic.equals(getPackageName())) {
            z = false;
        } else {
            z = true;
        }
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind != 2 && mapItem.kind != 3 && mapItem.positioned() && (z || Cfg.active(mapItem, this, fgStatic))) {
                if (Math.hypot(((mapItem.x + offsetX) + mapItem.ox) - screenX, ((mapItem.y + offsetY) + mapItem.oy) - screenY) <= (mapItem.kind == 1 ? Math.max(mapItem.radius, mapItem.padR) : dp(40.0f)) + rangeView.radiusPx()) {
                    i++;
                }
            }
        }
        return i;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeRange() {
        if (this.rangeRoot != null) {
            remove(this.rangeRoot);
            this.rangeRoot = null;
        }
        this.rangeView = null;
    }

    private void showPanelSheet(LinearLayout linearLayout) {
        closeSheet();
        int min = this.pgW > 0 ? this.pgW : Math.min(dp(268.0f), this.sw - dp(24.0f));
        ScrollView scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setHorizontalScrollBarEnabled(false);
        scrollView.setScrollbarFadingEnabled(false);
        scrollView.setClipToPadding(false);
        scrollView.addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.setBackgroundColor(0);
        linearLayout2.setClickable(true);
        linearLayout2.setClipChildren(true);
        linearLayout2.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        WindowManager.LayoutParams lp = lp(min, -2, 776);
        pageGeometry(lp, min);
        try {
            this.wm.addView(linearLayout2, lp);
            this.sheet = linearLayout2;
            this.sheetLp = lp;
            slideInPage(linearLayout2, lp);
        } catch (Throwable th) {
            this.sheet = null;
        }
    }

    private int[] sideXY(int i, int i2) {
        if (this.bubbleLp == null) {
            return new int[]{dp(8.0f), dp(8.0f)};
        }
        int i3 = this.bubbleLp.x;
        int i4 = this.bubbleLp.y;
        int i5 = this.bubbleLp.width;
        int i6 = this.bubbleLp.height;
        int dp = i3 + i5 + dp(10.0f);
        int dp2 = (i3 - i) - dp(10.0f);
        if (dp + i > this.sw - dp(8.0f)) {
            if (dp2 >= dp(8.0f)) {
                dp = dp2;
            } else {
                dp = (i3 + (i5 / 2)) - (i / 2);
                int i7 = i6 + i4;
                i4 = (dp(10.0f) + i7) + i2 <= this.sh - dp(8.0f) ? i7 + dp(10.0f) : (i4 - i2) - dp(10.0f);
            }
        }
        return new int[]{Cfg.clamp(dp, dp(8.0f), Math.max(dp(8.0f), (this.sw - i) - dp(8.0f))), Cfg.clamp(i4, dp(8.0f), Math.max(dp(8.0f), (this.sh - i2) - dp(8.0f)))};
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showModeSheet(final MapItem mapItem) {
        closeSheet();
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(-2013265920);
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.118
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
            }
        });
        LinearLayout linearLayout = new LinearLayout(this);
        boolean z = true;
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-1, 22.0f, 0, 0.0f));
        linearLayout.setPadding(dp(20.0f), dp(18.0f), dp(20.0f), dp(16.0f));
        linearLayout.setClickable(true);
        linearLayout.addView(label("「" + mapItem.title() + "」模式", 18.0f, -15263972, true));
        TextView label = label("按住：按下保持，松开立即松开；滑动要先定起点和终点", 11.5f, -7697768, false);
        label.setPadding(0, dp(4.0f), 0, dp(12.0f));
        linearLayout.addView(label);
        String[] strArr = {"点击", "按住", "连点", "滑动"};
        int i = 0;
        while (i < 4) {
            final int idxSheet = i;
            boolean isSwipe = i == 3 ? mapItem.isSwipe() : (mapItem.mode != i || mapItem.isSwipe()) ? false : z;
            TextView label2 = label(strArr[i] + (isSwipe ? "  ✓" : ""), 14.0f, isSwipe ? -1 : -15263972, z);
            label2.setPadding(dp(14.0f), dp(12.0f), dp(14.0f), dp(12.0f));
            label2.setBackground(isSwipe ? Ui.overAccentGrad(this, 12.0f) : round(-1, 12.0f, 0, 0.0f));
            label2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.119
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    if (idxSheet == 3) {
                        mapItem.mode = 1;
                        Cfg.upsert(OverlayService.this, mapItem);
                        if (MapService.I != null) {
                            MapService.I.reload();
                        }
                        OverlayService.this.closeSheet();
                        OverlayService.this.startPositioning(mapItem.id, 1);
                        Notif.toast(OverlayService.this, "先拖到滑动起点");
                        return;
                    }
                    mapItem.mode = idxSheet;
                    mapItem.sx = -1;
                    mapItem.sy = -1;
                    Cfg.upsert(OverlayService.this, mapItem);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    OverlayService.this.closeSheet();
                    OverlayService.this.refreshMarkers();
                    Notif.toast(OverlayService.this, mapItem.title() + " 改为 " + Keys.modeName(idxSheet));
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = dp(6.0f);
            linearLayout.addView(label2, layoutParams);
            i++;
            z = true;
        }
        if (mapItem.isSwipe()) {
            linearLayout.addView(sheetRow("重新设置起点 / 终点", -7643914, new View.OnClickListener() { // from class: com.keyflow.OverlayService.120
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    OverlayService.this.closeSheet();
                    OverlayService.this.startPositioning(mapItem.id, 1);
                }
            }));
        }
        linearLayout.addView(sheetRow("删除按键", -1750963, new View.OnClickListener() { // from class: com.keyflow.OverlayService.121
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String title = mapItem.title();
                Cfg.remove(OverlayService.this, mapItem.id);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                OverlayService.this.closeSheet();
                OverlayService.this.refreshAll();
                if (OverlayService.this.panel != null) {
                    OverlayService.this.openPanel();
                }
                Notif.toast(OverlayService.this, title + " 已删除");
            }
        }));
        linearLayout.addView(sheetRow("取消", -9539974, new View.OnClickListener() { // from class: com.keyflow.OverlayService.122
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
            }
        }));
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(-1, -2, 80);
        layoutParams2.leftMargin = dp(14.0f);
        layoutParams2.rightMargin = dp(14.0f);
        layoutParams2.bottomMargin = dp(18.0f);
        showPanelSheet(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showJoySheet(final MapItem mapItem) {
        closeSheet();
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(-2013265920);
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.OverlayService.123
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
            }
        });
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(round(-1, 22.0f, 0, 0.0f));
        linearLayout.setPadding(dp(20.0f), dp(18.0f), dp(20.0f), dp(16.0f));
        linearLayout.setClickable(true);
        linearLayout.addView(label("触摸摇杆", 18.0f, -15263972, true));
        TextView label = label("游戏圆心 " + (mapItem.positioned() ? mapItem.x + ", " + mapItem.y : "未定位") + " · 拖手柄右上角小点可移动", 11.5f, -7697768, false);
        label.setPadding(0, dp(4.0f), 0, dp(6.0f));
        linearLayout.addView(label);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.addView(label("游戏摇杆半径", 12.0f, -9539974, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView label2 = label(mapItem.radius + " px", 12.0f, Ui.OVER_ACCENT, true);
        linearLayout2.addView(label2);
        linearLayout.addView(linearLayout2);
        SeekBar slider = Ui.slider(this);
        slider.setMax(200);
        slider.setProgress(Cfg.clamp(mapItem.radius - 60, 0, 200));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.OVER_ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.OverlayService.124
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
                mapItem.radius = i + 60;
                label2.setText(mapItem.radius + " px");
                Cfg.upsert(OverlayService.this, mapItem);
                OverlayService.this.refreshJoysticks();
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        linearLayout.addView(slider);
        linearLayout.addView(sheetRow("重新定位", Ui.OVER_ACCENT, new View.OnClickListener() { // from class: com.keyflow.OverlayService.125
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
                OverlayService.this.startPositioning(mapItem.id);
            }
        }));
        linearLayout.addView(sheetRow("删除摇杆", -1750963, new View.OnClickListener() { // from class: com.keyflow.OverlayService.126
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Cfg.remove(OverlayService.this, mapItem.id);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                OverlayService.this.closeSheet();
                OverlayService.this.refreshAll();
                Notif.toast(OverlayService.this, "摇杆已删除");
            }
        }));
        linearLayout.addView(sheetRow("取消", -9539974, new View.OnClickListener() { // from class: com.keyflow.OverlayService.127
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OverlayService.this.closeSheet();
            }
        }));
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, -2, 80);
        layoutParams.leftMargin = dp(14.0f);
        layoutParams.rightMargin = dp(14.0f);
        layoutParams.bottomMargin = dp(18.0f);
        showPanelSheet(linearLayout);
    }

    private TextView sheetRow(String str, int i, View.OnClickListener onClickListener) {
        TextView label = label(str, 14.0f, i, true);
        label.setGravity(17);
        label.setPadding(0, dp(13.0f), 0, dp(13.0f));
        label.setOnClickListener(onClickListener);
        return label;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeSheet() {
        if (this.sheet != null) {
            remove(this.sheet);
            this.sheet = null;
        }
        refreshJoysticks();
    }

    static final class NotifyMode {
        static volatile boolean changed = false;

        NotifyMode() {
        }
    }

    private static class Bubble extends View {
        private final Paint p;
        private boolean pressed;

        Bubble(Context context) {
            super(context);
            this.p = new Paint(1);
        }

        @Override // android.view.View
        public void setPressed(boolean z) {
            this.pressed = z;
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            float f = width / 2.0f;
            float f2 = height / 2.0f;
            float min = Math.min(width, height) / 2.0f;
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(this.pressed ? -12619808 : -430863361);
            float f3 = min - 2.0f;
            canvas.drawCircle(f, f2, f3, this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(0.035f * width);
            this.p.setColor(1728053247);
            canvas.drawCircle(f, f2, f3, this.p);
            this.p.setColor(-1);
            this.p.setStrokeWidth(width * 0.055f);
            canvas.drawCircle(f, f2, 0.34f * min, this.p);
            float f4 = 0.62f * min;
            float f5 = 0.42f * min;
            canvas.drawLine(f, f2 - f4, f, f2 - f5, this.p);
            canvas.drawLine(f, f2 + f5, f, f2 + f4, this.p);
            canvas.drawLine(f - f4, f2, f - f5, f2, this.p);
            canvas.drawLine(f + f5, f2, f + f4, f2, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(-13318311);
            float f6 = 0.48f * min;
            canvas.drawCircle(f + f6, f2 - f6, min * 0.14f, this.p);
        }
    }

    private class JoystickView extends View {
        private boolean active;
        private float downX;
        private float downY;
        private int gx;
        private int gy;
        private final MapItem item;
        private float kx;
        private float ky;
        private long lastSent;
        WindowManager.LayoutParams lp;
        private boolean moving;
        private final Paint p;
        private int padX;
        private int padY;
        private final int pr;
        private int startX;
        private int startY;

        JoystickView(Context context, MapItem mapItem, int i, int i2, int i3) {
            super(context);
            this.p = new Paint(1);
            this.item = mapItem;
            this.pr = i;
            this.padX = i2;
            this.padY = i3;
            this.kx = this.pr;
            this.ky = this.pr;
        }

        private float gripX() {
            return this.pr + ((this.pr - OverlayService.this.dp(8.0f)) * 0.7f);
        }

        private float gripY() {
            return this.pr - ((this.pr - OverlayService.this.dp(8.0f)) * 0.7f);
        }

        private boolean blocked() {
            return Math.hypot((double) (this.gx - this.padX), (double) (this.gy - this.padY)) < ((double) (this.pr + OverlayService.this.dp(4.0f)));
        }

        private void compute(MotionEvent motionEvent) {
            int[] iArr = new int[2];
            getLocationOnScreen(iArr);
            float f = iArr[0] + this.pr;
            float f2 = iArr[1] + this.pr;
            float rawX = motionEvent.getRawX() - f;
            float rawY = motionEvent.getRawY() - f2;
            float hypot = (float) Math.hypot(rawX, rawY);
            float dp = this.pr - OverlayService.this.dp(6.0f);
            if (dp < 8.0f) {
                dp = 8.0f;
            }
            if (hypot > dp) {
                rawX = (rawX * dp) / hypot;
                rawY = (rawY * dp) / hypot;
            }
            this.kx = this.pr + rawX;
            this.ky = this.pr + rawY;
            float f3 = rawX / dp;
            float f4 = rawY / dp;
            float hypot2 = (float) Math.hypot(f3, f4);
            if (hypot2 > 1.0f) {
                f3 /= hypot2;
                f4 /= hypot2;
            }
            if (hypot2 < 0.08f) {
                f4 = 0.0f;
                f3 = 0.0f;
            }
            int offsetX = this.item.x + Cfg.offsetX(OverlayService.this) + this.item.ox;
            int offsetY = this.item.y + Cfg.offsetY(OverlayService.this) + this.item.oy;
            this.gx = Cfg.clamp(offsetX + Math.round(f3 * this.item.radius), 2, OverlayService.this.sw - 2);
            this.gy = Cfg.clamp(offsetY + Math.round(f4 * this.item.radius), 2, OverlayService.this.sh - 2);
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            MapService mapService = MapService.I;
            switch (motionEvent.getActionMasked()) {
                case 0:
                    int[] loc = new int[2];
                    getLocationOnScreen(loc);
                    if (Math.hypot(motionEvent.getRawX() - (loc[0] + gripX()), motionEvent.getRawY() - (loc[1] + gripY())) < OverlayService.this.dp(22.0f)) {
                        this.moving = true;
                        this.downX = motionEvent.getRawX();
                        this.downY = motionEvent.getRawY();
                        this.startX = this.padX;
                        this.startY = this.padY;
                        invalidate();
                        break;
                    } else {
                        this.active = true;
                        OverlayService.this.activeJoy = this;
                        compute(motionEvent);
                        if (mapService != null && !blocked()) {
                            mapService.joyDown(this.gx, this.gy);
                        }
                        this.lastSent = SystemClock.uptimeMillis();
                        invalidate();
                        break;
                    }
                case 1:
                case 3:
                    if (this.moving) {
                        this.moving = false;
                        this.item.padX = this.padX;
                        this.item.padY = this.padY;
                        MapItem find = Cfg.find(OverlayService.this, this.item.id);
                        if (find == null) {
                            find = this.item;
                        }
                        find.padX = this.padX;
                        find.padY = this.padY;
                        Cfg.upsert(OverlayService.this, find);
                        Notif.toast(OverlayService.this, "手柄位置已保存");
                        invalidate();
                        break;
                    } else {
                        if (mapService != null) {
                            mapService.joyUp();
                        }
                        this.active = false;
                        this.kx = this.pr;
                        this.ky = this.pr;
                        OverlayService.this.activeJoy = null;
                        invalidate();
                        break;
                    }
                case 2:
                    if (this.moving) {
                        int round = this.startX + Math.round(motionEvent.getRawX() - this.downX);
                        int round2 = this.startY + Math.round(motionEvent.getRawY() - this.downY);
                        this.padX = Cfg.clamp(round, this.pr + 4, Math.max(this.pr + 4, (OverlayService.this.sw - this.pr) - 4));
                        this.padY = Cfg.clamp(round2, this.pr + 4, Math.max(this.pr + 4, (OverlayService.this.sh - this.pr) - 4));
                        if (this.lp != null) {
                            this.lp.x = this.padX - this.pr;
                            this.lp.y = this.padY - this.pr;
                            try {
                                OverlayService.this.wm.updateViewLayout(this, this.lp);
                                break;
                            } catch (Throwable th) {
                                break;
                            }
                        }
                    } else if (this.active) {
                        compute(motionEvent);
                        long uptimeMillis = SystemClock.uptimeMillis();
                        if (uptimeMillis - this.lastSent >= 16) {
                            if (mapService != null && !blocked()) {
                                mapService.joyMove(this.gx, this.gy);
                            }
                            this.lastSent = uptimeMillis;
                        }
                        invalidate();
                        break;
                    }
                    break;
            }
            return true;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float f = this.pr;
            float f2 = this.pr;
            boolean z = this.active && blocked();
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(this.moving ? 1028754431 : this.active ? 855638016 : 436207616);
            canvas.drawCircle(f, f2, this.pr - 1, this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(OverlayService.this.dp(2.0f));
            this.p.setColor(z ? -1750963 : this.active ? -1275068417 : 1509949439);
            canvas.drawCircle(f, f2, this.pr - 1, this.p);
            this.p.setStrokeWidth(OverlayService.this.dp(1.5f));
            this.p.setColor(1716620287);
            canvas.drawCircle(f, f2, this.pr * 0.55f, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(z ? -1750963 : -430863361);
            canvas.drawCircle(this.kx, this.ky, OverlayService.this.dp(20.0f), this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(OverlayService.this.dp(2.0f));
            this.p.setColor(-419430401);
            canvas.drawCircle(this.kx, this.ky, OverlayService.this.dp(20.0f), this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(-855638017);
            canvas.drawCircle(gripX(), gripY(), OverlayService.this.dp(9.0f), this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(OverlayService.this.dp(1.5f));
            this.p.setColor(-1722708993);
            canvas.drawCircle(gripX(), gripY(), OverlayService.this.dp(9.0f), this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(Ui.OVER_ACCENT);
            for (int i = -1; i <= 1; i++) {
                canvas.drawCircle(gripX(), gripY() + (OverlayService.this.dp(3.0f) * i), OverlayService.this.dp(1.0f), this.p);
            }
            this.p.setColor(-1929379841);
            this.p.setTextSize(OverlayService.this.dp(10.0f));
            this.p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("摇杆", f, (this.pr * 2) - OverlayService.this.dp(8.0f), this.p);
            if (z) {
                this.p.setColor(-19276);
                this.p.setTextSize(OverlayService.this.dp(10.0f));
                canvas.drawText("挡住摇杆了", f, OverlayService.this.dp(16.0f), this.p);
            }
        }
    }

    private static class CrossView extends View {
        private String badge;
        float cx;
        float cy;
        private final float d;
        private final MapItem item;
        private boolean laid;
        private float lastX;
        private float lastY;
        private MoveListener move;
        private final Paint p;

        interface MoveListener {
            void onMove();
        }

        void setBadge(String str) {
            this.badge = str;
            invalidate();
        }

        CrossView(Context context, MapItem mapItem) {
            super(context);
            this.p = new Paint(1);
            this.item = mapItem;
            this.d = context.getResources().getDisplayMetrics().density;
            this.cx = getResources().getDisplayMetrics().widthPixels / 2.0f;
            this.cy = getResources().getDisplayMetrics().heightPixels / 2.0f;
            if (mapItem.positioned()) {
                this.cx = mapItem.x;
                this.cy = mapItem.y;
            }
        }

        void setMoveListener(MoveListener moveListener) {
            this.move = moveListener;
        }

        int screenX() {
            int[] iArr = new int[2];
            getLocationOnScreen(iArr);
            return Math.round(this.cx) + iArr[0];
        }

        int screenY() {
            int[] iArr = new int[2];
            getLocationOnScreen(iArr);
            return Math.round(this.cy) + iArr[1];
        }

        private void changed() {
            invalidate();
            if (this.move != null) {
                this.move.onMove();
            }
        }

        void clampIn() {
            this.cx = Math.max(6.0f, Math.min(getWidth() - 6, this.cx));
            this.cy = Math.max(6.0f, Math.min(getHeight() - 6, this.cy));
            changed();
        }

        @Override // android.view.View
        protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
            super.onLayout(z, i, i2, i3, i4);
            if (this.item.positioned() && !this.laid) {
                this.laid = true;
                int[] loc = new int[2];
                getLocationOnScreen(loc);
                this.cx = this.item.x - loc[0];
                this.cy = this.item.y - loc[1];
                clampIn();
            }
        }

        private void drawBadge(Canvas canvas) {
            if (this.badge == null) {
                return;
            }
            float f = this.cy - (this.d * 54.0f);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor("终".equals(this.badge) ? -218146209 : -229536769);
            canvas.drawCircle(this.cx, f, this.d * 15.0f, this.p);
            this.p.setColor(-1);
            this.p.setTextSize(this.d * 15.0f);
            this.p.setTextAlign(Paint.Align.CENTER);
            this.p.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText(this.badge, this.cx, f + ((-(this.p.descent() + this.p.ascent())) / 2.0f), this.p);
            this.p.setTextAlign(Paint.Align.LEFT);
            this.p.setTypeface(Typeface.DEFAULT);
        }

        private void drawWheelKey(Canvas canvas, float f, float f2, int i, String str) {
            float f3 = this.d * 15.0f;
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(-430863361);
            canvas.drawCircle(f, f2, f3, this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(this.d * 1.2f);
            this.p.setColor(-1);
            canvas.drawCircle(f, f2, f3, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(-1);
            this.p.setTextSize(this.d * 10.0f);
            this.p.setTextAlign(Paint.Align.CENTER);
            this.p.setTypeface(Typeface.DEFAULT_BOLD);
            if (i >= 0) {
                str = Keys.name(i);
            }
            if (str.length() > 3) {
                str = str.substring(0, 3);
            }
            canvas.drawText(str, f, f2 - ((this.p.descent() + this.p.ascent()) / 2.0f), this.p);
            this.p.setTextAlign(Paint.Align.LEFT);
            this.p.setTypeface(Typeface.DEFAULT);
        }

        private void drawWheel(Canvas canvas) {
            if (this.item == null || this.item.kind != 2) {
                return;
            }
            float wheelRadiusPx = this.item.wheelRadiusPx();
            if (wheelRadiusPx < this.d * 30.0f) {
                wheelRadiusPx = this.d * 30.0f;
            }
            float f = wheelRadiusPx;
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(340888575);
            canvas.drawCircle(this.cx, this.cy, f, this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(this.d * 1.5f);
            this.p.setColor(-1722708993);
            canvas.drawCircle(this.cx, this.cy, f, this.p);
            drawWheelKey(canvas, this.cx, this.cy - f, this.item.dirKey(1), "↑");
            drawWheelKey(canvas, this.cx, this.cy + f, this.item.dirKey(2), "↓");
            drawWheelKey(canvas, this.cx - f, this.cy, this.item.dirKey(3), "←");
            drawWheelKey(canvas, this.cx + f, this.cy, this.item.dirKey(4), "→");
        }

        void nudge(int i, int i2) {
            this.cx += i;
            this.cy += i2;
            clampIn();
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            switch (motionEvent.getActionMasked()) {
                case 0:
                    this.lastX = motionEvent.getRawX();
                    this.lastY = motionEvent.getRawY();
                    break;
                case 2:
                    this.cx += motionEvent.getRawX() - this.lastX;
                    this.cy += motionEvent.getRawY() - this.lastY;
                    this.lastX = motionEvent.getRawX();
                    this.lastY = motionEvent.getRawY();
                    clampIn();
                    break;
            }
            return true;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            canvas.drawColor(855638016);
            drawBadge(canvas);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(1.0f);
            this.p.setColor(-2142139393);
            canvas.drawLine(this.cx, 0.0f, this.cx, height, this.p);
            canvas.drawLine(0.0f, this.cy, width, this.cy, this.p);
            if (this.item != null && this.item.jitter > 0) {
                this.p.setStyle(Paint.Style.FILL);
                this.p.setColor(654291712);
                canvas.drawCircle(this.cx, this.cy, this.item.jitter, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                this.p.setStrokeWidth(this.d * 1.5f);
                this.p.setColor(-637553920);
                canvas.drawCircle(this.cx, this.cy, this.item.jitter, this.p);
                this.p.setStyle(Paint.Style.FILL);
                this.p.setColor(-19712);
                this.p.setTextSize(this.d * 11.0f);
                this.p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("±" + this.item.jitter + " px", this.cx, (this.cy - this.item.jitter) - (this.d * 6.0f), this.p);
                this.p.setTextAlign(Paint.Align.LEFT);
            }
            drawWheel(canvas);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(this.d * 2.0f);
            this.p.setColor(-855638017);
            canvas.drawCircle(this.cx, this.cy, this.d * 22.0f, this.p);
            this.p.setStrokeWidth(this.d * 1.5f);
            this.p.setColor(Ui.OVER_ACCENT);
            canvas.drawCircle(this.cx, this.cy, this.d * 30.0f, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(Ui.OVER_ACCENT);
            canvas.drawCircle(this.cx, this.cy, this.d * 3.5f, this.p);
        }
    }

    static class RangeView extends View {
        float cx;
        float cy;
        private final float d;
        private Listener l;
        private float lastX;
        private float lastY;
        private final Paint p;
        int pct;
        private boolean warn;

        interface Listener {
            void onChanged();
        }

        RangeView(Context context) {
            super(context);
            this.p = new Paint(1);
            this.d = context.getResources().getDisplayMetrics().density;
            this.cx = getResources().getDisplayMetrics().widthPixels / 2.0f;
            this.cy = getResources().getDisplayMetrics().heightPixels / 2.0f;
        }

        void setListener(Listener listener) {
            this.l = listener;
        }

        void setPct(int i) {
            this.pct = Math.max(0, Math.min(45, i));
            changed();
        }

        void setWarn(boolean z) {
            if (this.warn != z) {
                this.warn = z;
                invalidate();
            }
        }

        int radiusPx() {
            if (this.pct <= 0) {
                return 0;
            }
            return (Math.min(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels) * this.pct) / 100;
        }

        int screenX() {
            int[] iArr = new int[2];
            getLocationOnScreen(iArr);
            return Math.round(this.cx) + iArr[0];
        }

        int screenY() {
            int[] iArr = new int[2];
            getLocationOnScreen(iArr);
            return Math.round(this.cy) + iArr[1];
        }

        private void changed() {
            invalidate();
            if (this.l != null) {
                this.l.onChanged();
            }
        }

        void clampIn() {
            this.cx = Math.max(8.0f, Math.min(getWidth() - 8, this.cx));
            this.cy = Math.max(8.0f, Math.min(getHeight() - 8, this.cy));
            changed();
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            switch (motionEvent.getActionMasked()) {
                case 0:
                    this.lastX = motionEvent.getRawX();
                    this.lastY = motionEvent.getRawY();
                    break;
                case 2:
                    this.cx += motionEvent.getRawX() - this.lastX;
                    this.cy += motionEvent.getRawY() - this.lastY;
                    this.lastX = motionEvent.getRawX();
                    this.lastY = motionEvent.getRawY();
                    clampIn();
                    break;
            }
            return true;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            canvas.drawColor(855638016);
            int i = this.warn ? -42401 : Ui.OVER_ACCENT;
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(1.0f);
            this.p.setColor(1716620287);
            canvas.drawLine(this.cx, 0.0f, this.cx, height, this.p);
            canvas.drawLine(0.0f, this.cy, width, this.cy, this.p);
            int radiusPx = radiusPx();
            if (radiusPx > 0) {
                this.p.setStyle(Paint.Style.FILL);
                this.p.setColor((16777215 & i) | 570425344);
                float f = radiusPx;
                canvas.drawCircle(this.cx, this.cy, f, this.p);
                this.p.setStyle(Paint.Style.STROKE);
                this.p.setStrokeWidth(this.d * 2.0f);
                this.p.setColor(i);
                canvas.drawCircle(this.cx, this.cy, f, this.p);
                this.p.setStyle(Paint.Style.FILL);
                this.p.setTextSize(this.d * 11.0f);
                this.p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(this.pct + "%" + (this.warn ? "  有键位重叠" : ""), this.cx, (this.cy - f) - (this.d * 9.0f), this.p);
                this.p.setTextAlign(Paint.Align.LEFT);
            }
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(this.d * 2.0f);
            this.p.setColor(-855638017);
            canvas.drawCircle(this.cx, this.cy, this.d * 10.0f, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(i);
            canvas.drawCircle(this.cx, this.cy, this.d * 3.5f, this.p);
        }
    }
}
