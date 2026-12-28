package com.keyflow;

import android.R;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.Accordion;
import com.keyflow.GlassThumb;
import com.keyflow.KfDialog;
import com.keyflow.MapService;
import com.keyflow.ShizukuActivation;
import com.keyflow.ThemeToggleView;
import com.keyflow.Updater;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rikka.shizuku.Shizuku;

/* loaded from: classes.dex */
public class MainActivity extends Activity {
    private static final int REQ_APP = 42;
    private static final int REQ_APP_PICK = 44;
    private static final int REQ_BT = 45;
    private static final int REQ_EDIT = 43;
    private static final int REQ_NOTIF = 41;
    private static final long THEME_MS = 450;
    private static WeakReference<MainActivity> live;
    private static List<Updater.Release> releases;
    private static boolean releasesLoading;
    private Dialog actDialog;
    private BroadcastReceiver batReceiver;
    private Dialog checklistDialog;
    private LinearLayout content;
    private FrameLayout devCardHost;
    private Dialog keepDialog;
    private Accordion logAcc;
    private LinearLayout nav;
    private NavBar navBox;
    private Drawable navFillDark;
    private Drawable navFillLight;
    private boolean navGlassPending;
    private GlassThumb navGlassView;
    private Animator navRevealAnim;
    private View navScrim;
    private Drawable navStrokeDark;
    private Drawable navStrokeLight;
    private GlassThumb navThumb;
    private FrameLayout.LayoutParams navThumbLp;
    private VelocityTracker navVt;
    private FrameLayout pageHost;
    private ScrollView pageScroll;
    private ParticleView particleLayer;
    private View pendingFresh;
    private boolean rebuilding;
    private FrameLayout stage;
    private Animator themeAnim;
    private View themeOrigin;
    private boolean ttEnter;
    private float ttProgress;
    private float ttRemainDeg;
    private long ttRemainMs;
    private float ttRot;
    private static final int[] heldScroll = {-1, -1, -1};
    static boolean themeBusy = false;
    private static boolean warnedOnce = false;
    private static boolean svcLostShown = false;
    private static float navSlideFromP = 0.0f;
    private static int lastTab = 0;
    private final Handler navGlassH = new Handler(Looper.getMainLooper());
    private int navGlassDelay = 32;
    private final Runnable navGlassTick = new Runnable() { // from class: com.keyflow.MainActivity.1
        @Override // java.lang.Runnable
        public void run() {
            MainActivity.this.navGlassPending = false;
            MainActivity.this.invalidateNavGlassNow();
        }
    };
    private int renderedTab = -1;
    private int scrollGen = 0;
    private int pendingRestoreY = -1;
    private int pendingRestoreTab = -1;
    private int lastOrientation = 0;
    private int lastDensityDpi = -1;
    private float lastFontScale = -1.0f;
    private final List<LinearLayout> navItems = new ArrayList();
    private final List<Ico> navIcons = new ArrayList();
    private final List<TextView> navLabels = new ArrayList();
    private boolean navPlaced = false;
    private boolean themeAgain = false;
    private int tab = 0;
    private boolean shizukuBusy = false;
    private boolean shizukuListeners = false;
    private boolean shizukuRequesting = false;
    private boolean awaitingA11y = false;
    private boolean awaitingShizuku = false;
    private boolean visitedShizukuApp = false;
    private boolean awaitingUsage = false;
    private boolean btPermAsked = false;
    private volatile int flowSeq = 0;
    private String activeFlow = "";
    private final Shizuku.OnRequestPermissionResultListener shizukuPermissionListener = new Shizuku.OnRequestPermissionResultListener() { // from class: com.keyflow.MainActivity.2
        @Override // rikka.shizuku.Shizuku.OnRequestPermissionResultListener
        public void onRequestPermissionResult(int i, final int i2) {
            if (i != 45) {
                return;
            }
            MainActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.MainActivity.2.1
                @Override // java.lang.Runnable
                public void run() {
                    MainActivity.this.shizukuRequesting = false;
                    if (i2 != 0) {
                        if (Cfg.ACT_SHIZUKU.equals(MainActivity.this.activeFlow)) {
                            MainActivity.this.handleShizukuDenied();
                        }
                    } else {
                        MapService.refreshInjectorBackend();
                        if (Cfg.ACT_SHIZUKU.equals(MainActivity.this.activeFlow)) {
                            Notif.toast(MainActivity.this, "Shizuku 已授权，正在开启无障碍服务…");
                            MainActivity.this.runShizukuEnable(true);
                        }
                    }
                    MainActivity.this.render();
                }
            });
        }
    };
    private final Shizuku.OnBinderReceivedListener shizukuReceivedListener = new Shizuku.OnBinderReceivedListener() { // from class: com.keyflow.MainActivity.3
        @Override // rikka.shizuku.Shizuku.OnBinderReceivedListener
        public void onBinderReceived() {
            MainActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.MainActivity.3.1
                @Override // java.lang.Runnable
                public void run() {
                    MapService.refreshInjectorBackend();
                    MainActivity.this.render();
                }
            });
        }
    };
    private final Shizuku.OnBinderDeadListener shizukuDeadListener = new Shizuku.OnBinderDeadListener() { // from class: com.keyflow.MainActivity.4
        @Override // rikka.shizuku.Shizuku.OnBinderDeadListener
        public void onBinderDead() {
            MainActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.MainActivity.4.1
                @Override // java.lang.Runnable
                public void run() {
                    MainActivity.this.render();
                }
            });
        }
    };
    private final List<Object[]> devRows = new ArrayList();
    private boolean devRowsDirty = false;
    private final Handler devTick = new Handler(Looper.getMainLooper());
    private final Runnable devTickRun = new Runnable() { // from class: com.keyflow.MainActivity.5
        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.devRows.isEmpty()) {
                return;
            }
            MainActivity.this.refreshDeviceBadges();
            MainActivity.this.devTick.postDelayed(this, 2000L);
        }
    };
    private boolean lastOv = false;
    private final Handler svcTick = new Handler(Looper.getMainLooper());
    private final Runnable svcTickRun = new Runnable() { // from class: com.keyflow.MainActivity.11
        @Override // java.lang.Runnable
        public void run() {
            MainActivity.this.checkSvcLost();
            MainActivity.this.svcTick.postDelayed(this, 2000L);
        }
    };
    private final Runnable ovRefresh = new Runnable() { // from class: com.keyflow.MainActivity.12
        @Override // java.lang.Runnable
        public void run() {
            MainActivity.this.render();
        }
    };
    private int navItemW = 0;
    private float navP = 0.0f;
    private boolean navDragging = false;
    private boolean navMoved = false;
    private boolean navKeepPress = false;
    private float navDownX = 0.0f;
    private float navStartP = 0.0f;
    private float navVelX = 0.0f;
    private float navLastX = 0.0f;
    private long navLastT = 0;

    interface IntCb {
        void on(int i);
    }

    static /* synthetic */ int access$5308(MainActivity mainActivity) {
        int i = mainActivity.flowSeq;
        mainActivity.flowSeq = i + 1;
        return i;
    }

    static void themeChangedElsewhere() {
        MainActivity mainActivity = live == null ? null : live.get();
        if (mainActivity == null || mainActivity.isFinishing()) {
            return;
        }
        mainActivity.rebuildForTheme();
    }

    private void rebuildForTheme() {
        if (themeBusy || this.pendingFresh != null) {
            return;
        }
        applyThemeInPlace();
        Ui.themeDirty = false;
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        this.tab = lastTab;
        super.onCreate(bundle);
        applySystemBars();
        if (bundle != null) {
            this.tab = bundle.getInt("tab", lastTab);
        }
        Configuration configuration = getResources().getConfiguration();
        this.lastOrientation = configuration.orientation;
        this.lastDensityDpi = configuration.densityDpi;
        this.lastFontScale = configuration.fontScale;
        setContentView(buildRoot());
        registerShizukuListeners();
        registerBatteryReceiver();
        render();
    }

    private void applySystemBars() {
        applySystemBars(true);
    }

    private void applySystemBars(boolean z) {
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        if (z) {
            applyBarIcons();
        }
    }

    private int sbInset() {
        int identifier = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return identifier > 0 ? getResources().getDimensionPixelSize(identifier) : Ui.dp(this, 28.0f);
    }

    private void applyBarIcons() {
        int i;
        if (Ui.dark) {
            i = 1792;
        } else {
            i = 10000;
        }
        getWindow().getDecorView().setSystemUiVisibility(i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean wantDark() {
        return Cfg.sp(this).getBoolean("dark_mode", Ui.dark);
    }

    private void swapThemeAll() {
        applyThemeInPlace();
    }

    private void applyThemeInPlace() {
        this.pendingRestoreY = -1;
        this.pendingRestoreTab = -1;
        for (int i = 0; i < heldScroll.length; i++) {
            heldScroll[i] = -1;
        }
        Ui.applyTheme(this);
        applySystemBars(true);
        if (this.pageHost != null) {
            this.pageHost.setBackground(Ui.bg(this));
        }
        if (this.stage != null) {
            this.stage.setBackground(Ui.bg(this));
        }
        navGlass();
        installLiquidNav();
        if (this.navThumb != null) {
            this.navThumb.removeAllViews();
            this.navThumb.setBackground(null);
            installThumbGlass(this.navThumb);
        }
        if (this.navScrim != null) {
            this.navScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Ui.BG & 16777215, Ui.BG}));
        }
        syncParticleLayer();
        invalidateNavGlassNow();
        render();
    }

    private void syncParticleLayer() {
        if (this.pageHost == null) {
            return;
        }
        if (ParticleView.enabled(this)) {
            if (this.particleLayer == null) {
                this.particleLayer = new ParticleView(this);
                this.particleLayer.setClickable(false);
                this.particleLayer.setFocusable(false);
                (this.stage != null ? this.stage : this.pageHost).addView(this.particleLayer, 0, new FrameLayout.LayoutParams(-1, -1));
            } else {
                this.particleLayer.reload();
            }
        } else if (this.particleLayer != null) {
            if (this.stage == null || this.particleLayer.getParent() != this.stage) {
                this.pageHost.removeView(this.particleLayer);
            } else {
                this.stage.removeView(this.particleLayer);
            }
            this.particleLayer = null;
        }
        invalidateNavGlassSoon();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyThemeLive(View view) {
        float f;
        float f2;
        this.themeOrigin = view;
        if (themeBusy) {
            this.themeAgain = true;
            return;
        }
        themeBusy = true;
        Ui.themeDirty = false;
        ViewGroup viewGroup = (ViewGroup) findViewById(R.id.content);
        if (viewGroup == null) {
            Ui.applyTheme(this);
            applySystemBars(true);
            setContentView(buildRoot());
            render();
            themeDone();
            return;
        }
        float width = viewGroup.getWidth() / 2.0f;
        float height = viewGroup.getHeight() / 2.0f;
        if (view != null && view.getWidth() > 0) {
            int[] locV = new int[2];
            int[] locG = new int[2];
            view.getLocationInWindow(locV);
            viewGroup.getLocationInWindow(locG);
            f2 = (locV[1] - locG[1]) + (view.getHeight() / 2.0f);
            f = (locV[0] - locG[0]) + (view.getWidth() / 2.0f);
        } else {
            f = width;
            f2 = height;
        }
        int scrollY = this.pageScroll != null ? this.pageScroll.getScrollY() : 0;
        this.pendingRestoreY = -1;
        this.pendingRestoreTab = -1;
        for (int i = 0; i < heldScroll.length; i++) {
            heldScroll[i] = -1;
        }
        Ui.applyTheme(this);
        applySystemBars(false);
        viewGroup.post(new AnonymousClass6(this.tab, viewGroup, scrollY, f, f2));
    }

    /* renamed from: com.keyflow.MainActivity$6, reason: invalid class name */
    class AnonymousClass6 implements Runnable {
        final /* synthetic */ float val$fx;
        final /* synthetic */ float val$fy;
        final /* synthetic */ ViewGroup val$host;
        final /* synthetic */ int val$keep;
        final /* synthetic */ int val$keepY;

        AnonymousClass6(int i, ViewGroup viewGroup, int i2, float f, float f2) {
            this.val$keep = i;
            this.val$host = viewGroup;
            this.val$keepY = i2;
            this.val$fx = f;
            this.val$fy = f2;
        }

        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.themeAnim != null) {
                Animator animator = MainActivity.this.themeAnim;
                MainActivity.this.themeAnim = null;
                animator.cancel();
            }
            if (MainActivity.this.pendingFresh != null) {
                View view = MainActivity.this.pendingFresh;
                MainActivity.this.pendingFresh = null;
                if (view.getParent() instanceof ViewGroup) {
                    ((ViewGroup) view.getParent()).removeView(view);
                }
                MainActivity.this.setContentView(view);
            }
            MainActivity.themeBusy = true;
            MainActivity.this.themeAgain = false;
            MainActivity.this.tab = this.val$keep;
            int unused = MainActivity.lastTab = this.val$keep;
            MainActivity.this.navItemW = 0;
            MainActivity.this.navP = this.val$keep;
            MainActivity.this.navItems.clear();
            MainActivity.this.navIcons.clear();
            MainActivity.this.navLabels.clear();
            if (MainActivity.this.navRevealAnim != null) {
                Animator animator2 = MainActivity.this.navRevealAnim;
                MainActivity.this.navRevealAnim = null;
                try {
                    animator2.cancel();
                } catch (Throwable th) {
                }
            }
            if (MainActivity.this.navBox != null) {
                MainActivity.this.navBox.endReveal();
            }
            final View buildRoot = MainActivity.this.buildRoot();
            this.val$host.addView(buildRoot, new FrameLayout.LayoutParams(-1, -1));
            MainActivity.this.pendingFresh = buildRoot;
            MainActivity.this.render();
            Ui.stickScroll(MainActivity.this.pageScroll, this.val$keepY);
            final boolean[] zArr = {false};
            final Runnable runnable = new Runnable() { // from class: com.keyflow.MainActivity.6.1
                @Override // java.lang.Runnable
                public void run() {
                    if (zArr[0]) {
                        return;
                    }
                    int width = buildRoot.getWidth();
                    int height = buildRoot.getHeight();
                    if (width <= 0 || height <= 0) {
                        return;
                    }
                    zArr[0] = true;
                    float f = width;
                    float f2 = height;
                    float max = Math.max(Math.max(Math.max(Math.max(0.0f, (float) Math.hypot(AnonymousClass6.this.val$fx, AnonymousClass6.this.val$fy)), (float) Math.hypot(f - AnonymousClass6.this.val$fx, AnonymousClass6.this.val$fy)), (float) Math.hypot(AnonymousClass6.this.val$fx, f2 - AnonymousClass6.this.val$fy)), (float) Math.hypot(f - AnonymousClass6.this.val$fx, f2 - AnonymousClass6.this.val$fy)) + Ui.dp(MainActivity.this, 20.0f);
                    try {
                        Animator createCircularReveal = ViewAnimationUtils.createCircularReveal(buildRoot, Math.round(AnonymousClass6.this.val$fx), Math.round(AnonymousClass6.this.val$fy), 1.0f, max);
                        createCircularReveal.setDuration(MainActivity.THEME_MS);
                        createCircularReveal.setInterpolator(MainActivity.this.themeEasing());
                        createCircularReveal.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.MainActivity.6.1.1
                            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                            public void onAnimationEnd(Animator animator3) {
                                if (MainActivity.this.themeAnim == animator3) {
                                    MainActivity.this.themeAnim = null;
                                }
                                MainActivity.this.finishThemeSwap(buildRoot);
                            }
                        });
                        MainActivity.this.themeAnim = createCircularReveal;
                        MainActivity.this.startNavRevealClip(AnonymousClass6.this.val$fx, AnonymousClass6.this.val$fy, max);
                        createCircularReveal.start();
                        if (MainActivity.this.navRevealAnim != null) {
                            MainActivity.this.navRevealAnim.start();
                        }
                    } catch (Throwable th2) {
                        MainActivity.this.finishThemeSwap(buildRoot);
                    }
                }
            };
            buildRoot.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: com.keyflow.MainActivity.6.2
                @Override // android.view.View.OnLayoutChangeListener
                public void onLayoutChange(View view2, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                    if (i3 - i > 0) {
                        runnable.run();
                    }
                }
            });
            buildRoot.post(runnable);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public Interpolator themeEasing() {
        final PathInterpolator pathInterpolator = new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f);
        return new Interpolator() { // from class: com.keyflow.MainActivity.7
            @Override // android.animation.TimeInterpolator
            public float getInterpolation(float f) {
                float interpolation = pathInterpolator.getInterpolation(f);
                if (f > 0.72f) {
                    interpolation += ((f - 0.72f) / 0.28f) * 0.03f;
                }
                return Math.min(1.03f, interpolation);
            }
        };
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void finishThemeSwap(View view) {
        if (this.pendingFresh == view) {
            this.pendingFresh = null;
        }
        ViewGroup viewGroup = (ViewGroup) findViewById(R.id.content);
        if (viewGroup != null && view.getParent() == viewGroup) {
            for (int childCount = viewGroup.getChildCount() - 1; childCount >= 0; childCount--) {
                if (viewGroup.getChildAt(childCount) != view) {
                    viewGroup.removeViewAt(childCount);
                }
            }
        } else {
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            setContentView(view);
        }
        view.setAlpha(1.0f);
        if (this.navRevealAnim != null) {
            Animator animator = this.navRevealAnim;
            this.navRevealAnim = null;
            try {
                animator.cancel();
            } catch (Throwable th) {
            }
        }
        if (this.navBox != null) {
            this.navBox.endReveal();
        }
        if (this.navBox != null) {
            navGlass();
            installLiquidNav();
            if (this.navThumb != null) {
                installThumbGlass(this.navThumb);
                this.navThumb.invalidate();
            }
            invalidateNavGlassNow();
        }
        applyBarIcons();
        themeDone();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startNavRevealClip(float f, float f2, final float f3) {
        final NavBar navBar = this.navBox;
        ViewGroup viewGroup = (ViewGroup) findViewById(R.id.content);
        if (navBar == null || viewGroup == null) {
            return;
        }
        int[] locG = new int[2];
        int[] locB = new int[2];
        viewGroup.getLocationInWindow(locG);
        navBar.getLocationInWindow(locB);
        navBar.revealCx = (locG[0] + f) - locB[0];
        navBar.revealCy = (locG[1] + f2) - locB[1];
        navBar.revealR = 1.0f;
        navBar.revealOn = true;
        navBar.invalidate();
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        ofFloat.setDuration(THEME_MS);
        ofFloat.setInterpolator(themeEasing());
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.MainActivity.8
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                float floatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                navBar.revealR = ((f3 - 1.0f) * floatValue) + 1.0f;
                navBar.invalidate();
            }
        });
        ofFloat.addListener(new AnimatorListenerAdapter() { // from class: com.keyflow.MainActivity.9
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (MainActivity.this.navRevealAnim == animator) {
                    MainActivity.this.navRevealAnim = null;
                }
                navBar.endReveal();
            }
        });
        this.navRevealAnim = ofFloat;
    }

    private void themeDone() {
        themeBusy = false;
        if (wantDark() != Ui.dark) {
            this.themeAgain = false;
            final View view = this.themeOrigin;
            getWindow().getDecorView().postDelayed(new Runnable() { // from class: com.keyflow.MainActivity.10
                @Override // java.lang.Runnable
                public void run() {
                    MainActivity.this.applyThemeLive(view);
                }
            }, 40L);
            return;
        }
        this.themeAgain = false;
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putInt("tab", this.tab);
    }

    @Override // android.app.Activity
    protected void onStart() {
        super.onStart();
        Life.onStart(this);
    }

    @Override // android.app.Activity
    protected void onStop() {
        super.onStop();
        if (this.themeAnim != null) {
            Animator animator = this.themeAnim;
            this.themeAnim = null;
            animator.removeAllListeners();
            animator.cancel();
            if (this.pendingFresh != null) {
                finishThemeSwap(this.pendingFresh);
            }
        }
        this.devTick.removeCallbacks(this.devTickRun);
        this.svcTick.removeCallbacks(this.svcTickRun);
        heldScroll[Math.max(0, Math.min(2, this.tab))] = this.pageScroll != null ? this.pageScroll.getScrollY() : 0;
        Life.onStop(this);
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.batReceiver != null) {
            try {
                unregisterReceiver(this.batReceiver);
            } catch (Throwable th) {
            }
            this.batReceiver = null;
        }
        if (this.shizukuListeners) {
            try {
                Shizuku.removeBinderReceivedListener(this.shizukuReceivedListener);
            } catch (Throwable th2) {
            }
            try {
                Shizuku.removeBinderDeadListener(this.shizukuDeadListener);
            } catch (Throwable th3) {
            }
            try {
                Shizuku.removeRequestPermissionResultListener(this.shizukuPermissionListener);
            } catch (Throwable th4) {
            }
            this.shizukuListeners = false;
        }
        if (live != null && live.get() == this) {
            live = null;
        }
        this.svcTick.removeCallbacks(this.svcTickRun);
        this.navGlassH.removeCallbacks(this.navGlassTick);
        if (HeroOverlay.isOpen()) {
            HeroOverlay.detach();
        }
        if (this.themeAnim != null) {
            this.themeAnim.removeAllListeners();
            this.themeAnim.cancel();
            this.themeAnim = null;
        }
        if (this.navRevealAnim != null) {
            try {
                this.navRevealAnim.cancel();
            } catch (Throwable th5) {
            }
            this.navRevealAnim = null;
        }
        if (this.navBox != null) {
            this.navBox.endReveal();
        }
        super.onDestroy();
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (HeroOverlay.isOpen()) {
            HeroOverlay.close();
        } else {
            super.onBackPressed();
        }
    }

    public void heroClosed() {
        if (this.particleLayer != null) {
            this.particleLayer.setVisibility(0);
            this.particleLayer.reload();
        }
        if (Ui.themeDirty || Ui.dark != wantDark()) {
            swapThemeAll();
        } else {
            render();
        }
        resetNavGlass();
    }

    @Override // android.app.Activity
    protected void onResume() {
        String str;
        super.onResume();
        live = new WeakReference<>(this);
        Zoom.maybeRestore(this);
        if (OverlayService.I == null && Cfg.overlayOn(this)) {
            Cfg.setBool(this, "overlay_on", false);
        }
        if (!(this.awaitingA11y || this.awaitingShizuku) && !a11yOn() && !Cfg.sp(this).getBoolean("svc_last_ok", false) && Cfg.sp(this).getBoolean("svc_warn", true) && !warnedOnce) {
            warnedOnce = true;
            if (Cfg.actShizuku(this)) {
                str = "Shizuku 尚未完成激活，键位不会生效";
            } else {
                str = "无障碍服务没开启，键位不会生效";
            }
            Notif.toast(this, str);
        }
        this.svcTick.removeCallbacks(this.svcTickRun);
        this.svcTick.postDelayed(this.svcTickRun, 1200L);
        if (HeroOverlay.isOpen()) {
            HeroOverlay.refresh();
        } else if (Ui.themeDirty || Ui.dark != wantDark()) {
            Ui.themeDirty = false;
            swapThemeAll();
        } else {
            render();
        }
        resetNavGlass();
        this.devTick.removeCallbacks(this.devTickRun);
        this.devTick.postDelayed(this.devTickRun, 2000L);
        MapService.refreshForeground("resume");
        MapService.refreshInjectorBackend();
        syncParticleLayer();
        Life.applyHideRecents(this);
        if (this.keepDialog != null && this.keepDialog.isShowing()) {
            this.keepDialog.dismiss();
            this.keepDialog = null;
            showKeepAliveGuide();
        }
        if (Build.VERSION.SDK_INT >= 33 && !notifOn() && !Cfg.sp(this).getBoolean("notif_asked", false)) {
            Cfg.setBool(this, "notif_asked", true);
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
        if (this.awaitingUsage) {
            this.awaitingUsage = false;
            MapService.refreshForeground("usage-access");
            Notif.toast(this, FgAccess.usageAccess(this) ? "使用情况访问已开启" : "使用情况访问未开启，继续用无障碍识别");
        }
        if (this.awaitingA11y) {
            this.awaitingA11y = false;
            onA11ySettingsReturn();
        }
        if (this.awaitingShizuku) {
            this.awaitingShizuku = false;
            continueShizukuFlow();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void checkSvcLost() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        boolean z = a11yOn() || (Cfg.actShizuku(this) && ShizukuActivation.state(this) == ShizukuActivation.State.READY);
        if (z == Cfg.sp(this).getBoolean("svc_last_ok", false)) {
            return;
        }
        Cfg.setBool(this, "svc_last_ok", z);
        if (z) {
            svcLostShown = false;
        } else {
            if (svcLostShown) {
                return;
            }
            svcLostShown = true;
            if (Cfg.sp(this).getBoolean("svc_warn", true)) {
                showSvcLostReminder();
            }
        }
    }

    private void showSvcLostReminder() {
        Notif.svcLost(getApplicationContext());
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            boolean z2 = OverlayService.I != null && Cfg.overlayOn(this);
            if (z2 != this.lastOv) {
                this.lastOv = z2;
                render();
            }
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        String stringExtra;
        super.onActivityResult(i, i2, intent);
        if (HeroOverlay.isOpen()) {
            HeroOverlay.refresh();
            return;
        }
        if (i2 == -1 && intent != null && (stringExtra = intent.getStringExtra(AppPickerActivity.EXTRA_PKGS)) != null && stringExtra.length() != 0 && i == REQ_APP_PICK) {
            startActivity(new Intent(this, (Class<?>) AppKeysActivity.class).putExtra("pkg", stringExtra));
        }
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        super.onRequestPermissionsResult(i, strArr, iArr);
        render();
    }

    private void navGlass() {
        if (this.navBox == null) {
            return;
        }
        this.navBox.setBackground(null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void drawNavBackdrop(Canvas canvas, NavBar navBar, View view, ScrollView scrollView) {
        if (navBar == null) {
            return;
        }
        int[] iArr = new int[2];
        int[] locBar = new int[2];
        navBar.getLocationInWindow(locBar);
        Drawable background = view != null ? view.getBackground() : null;
        if (background != null) {
            view.getLocationInWindow(iArr);
            int save = canvas.save();
            canvas.translate(iArr[0] - locBar[0], iArr[1] - locBar[1]);
            background.draw(canvas);
            canvas.restoreToCount(save);
        }
        if (scrollView != null && scrollView.getWidth() > 0 && scrollView.getHeight() > 0) {
            View childAt = scrollView.getChildCount() > 0 ? scrollView.getChildAt(0) : null;
            if (childAt != null) {
                scrollView.getLocationInWindow(iArr);
                int save2 = canvas.save();
                canvas.translate(((iArr[0] - locBar[0]) - scrollView.getScrollX()) + childAt.getLeft(), ((iArr[1] - locBar[1]) - scrollView.getScrollY()) + childAt.getTop());
                try {
                    childAt.draw(canvas);
                } catch (Throwable th) {
                }
                canvas.restoreToCount(save2);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void invalidateNavGlassNow() {
        try {
            if (this.navThumb != null) {
                this.navThumb.invalidate();
            }
        } catch (Throwable th) {
        }
        try {
            if (this.navGlassView != null) {
                this.navGlassView.invalidate();
            }
        } catch (Throwable th2) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void invalidateNavGlassBackdrop() {
        try {
            if (this.navThumb != null) {
                this.navThumb.invalidateBackdrop();
            }
        } catch (Throwable th) {
        }
        try {
            if (this.navGlassView != null) {
                this.navGlassView.invalidateBackdrop();
            }
        } catch (Throwable th2) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void resetNavGlass() {
        try {
            if (this.navThumb != null) {
                this.navThumb.resetGlass();
            }
        } catch (Throwable th) {
        }
        try {
            if (this.navGlassView != null) {
                this.navGlassView.resetGlass();
            }
        } catch (Throwable th2) {
        }
        invalidateNavGlassNow();
        invalidateNavGlassSoon();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void invalidateNavGlassSoon() {
        if (this.navGlassPending) {
            return;
        }
        this.navGlassPending = true;
        this.navGlassH.removeCallbacks(this.navGlassTick);
        this.navGlassH.postDelayed(this.navGlassTick, this.navGlassDelay);
    }

    private void installLiquidNav() {
        if (this.navBox == null) {
            return;
        }
        if (this.navGlassView != null) {
            if (this.navGlassView.getParent() instanceof ViewGroup) {
                ((ViewGroup) this.navGlassView.getParent()).removeView(this.navGlassView);
            }
            this.navGlassView = null;
        }
        try {
            final boolean themeDarkBake = themeDarkBake();
            final NavBar navBar = this.navBox;
            final FrameLayout frameLayout = this.stage;
            final ScrollView scrollView = this.pageScroll;
            GlassThumb glassThumb = new GlassThumb(this);
            glassThumb.setDark(themeDarkBake);
            glassThumb.setClickable(false);
            glassThumb.setFocusable(false);
            glassThumb.setImportantForAccessibility(2);
            glassThumb.setItemW(Math.max(1, this.navBox.getWidth() > 0 ? this.navBox.getWidth() : Ui.dp(this, 392.0f)));
            glassThumb.setRestOptics(0.55f, 0.0f);
            glassThumb.setStaticGlass(true);
            glassThumb.setSource(new GlassThumb.Source() { // from class: com.keyflow.MainActivity.13
                @Override // com.keyflow.GlassThumb.Source
                public void drawBackdrop(Canvas canvas) {
                    MainActivity.this.drawNavBackdrop(canvas, navBar, frameLayout, scrollView);
                }

                @Override // com.keyflow.GlassThumb.Source
                public void drawBar(Canvas canvas) {
                }

                @Override // com.keyflow.GlassThumb.Source
                public void drawBarStroke(Canvas canvas) {
                    Drawable navStroke;
                    if (navBar == null || navBar.getWidth() <= 0 || navBar.getHeight() <= 0 || (navStroke = MainActivity.this.navStroke(themeDarkBake)) == null) {
                        return;
                    }
                    int save = canvas.save();
                    navStroke.setBounds(0, 0, navBar.getWidth(), navBar.getHeight());
                    navStroke.draw(canvas);
                    canvas.restoreToCount(save);
                }

                @Override // com.keyflow.GlassThumb.Source
                public void drawRow(Canvas canvas) {
                }
            });
            glassThumb.jumpTo(0.0f);
            this.navBox.addView(glassThumb, 0, new FrameLayout.LayoutParams(-1, -1));
            this.navGlassView = glassThumb;
            navGlass();
            invalidateNavGlassNow();
        } catch (Throwable th) {
            this.navGlassView = null;
            navGlass();
        }
    }

    private void installThumbGlass(GlassThumb glassThumb) {
        if (glassThumb == null) {
            return;
        }
        final boolean themeDarkBake = themeDarkBake();
        final NavBar navBar = this.navBox;
        final FrameLayout frameLayout = this.stage;
        final ScrollView scrollView = this.pageScroll;
        final LinearLayout linearLayout = this.nav;
        glassThumb.setDark(themeDarkBake);
        glassThumb.setBackground(null);
        glassThumb.installRim();
        glassThumb.setSource(new GlassThumb.Source() { // from class: com.keyflow.MainActivity.14
            @Override // com.keyflow.GlassThumb.Source
            public void drawBackdrop(Canvas canvas) {
                MainActivity.this.drawNavBackdrop(canvas, navBar, frameLayout, scrollView);
            }

            @Override // com.keyflow.GlassThumb.Source
            public void drawBar(Canvas canvas) {
                Drawable navFill;
                if (navBar != null && (navFill = MainActivity.this.navFill(themeDarkBake)) != null && navBar.getWidth() > 0 && navBar.getHeight() > 0) {
                    int save = canvas.save();
                    navFill.setBounds(0, 0, navBar.getWidth(), navBar.getHeight());
                    navFill.draw(canvas);
                    canvas.restoreToCount(save);
                }
            }

            @Override // com.keyflow.GlassThumb.Source
            public void drawBarStroke(Canvas canvas) {
                Drawable navStroke;
                if (navBar != null && (navStroke = MainActivity.this.navStroke(themeDarkBake)) != null && navBar.getWidth() > 0 && navBar.getHeight() > 0) {
                    int save = canvas.save();
                    navStroke.setBounds(0, 0, navBar.getWidth(), navBar.getHeight());
                    navStroke.draw(canvas);
                    canvas.restoreToCount(save);
                }
            }

            @Override // com.keyflow.GlassThumb.Source
            public void drawRow(Canvas canvas) {
                if (linearLayout != null && linearLayout.getWidth() > 0 && linearLayout.getHeight() > 0) {
                    int save = canvas.save();
                    try {
                        linearLayout.draw(canvas);
                    } catch (Throwable th) {
                    }
                    canvas.restoreToCount(save);
                }
            }
        });
        glassThumb.setRestOptics(0.0f, 0.0f);
        glassThumb.invalidate();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public Drawable navStroke(boolean z) {
        Drawable drawable = z ? this.navStrokeDark : this.navStrokeLight;
        if (drawable != null) {
            return drawable;
        }
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setShape(0);
        gradientDrawable.setCornerRadius(Ui.dp(this, 24.0f));
        gradientDrawable.setColor(0);
        gradientDrawable.setStroke(Ui.dp(this, 1.4f) >= 1 ? Math.round(Ui.dp(this, 1.4f)) : 1, z ? 788529151 : -251658241);
        if (z) {
            this.navStrokeDark = gradientDrawable;
        } else {
            this.navStrokeLight = gradientDrawable;
        }
        return gradientDrawable;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public Drawable navFill(boolean z) {
        int[] iArr;
        Drawable drawable = z ? this.navFillDark : this.navFillLight;
        if (drawable != null) {
            return drawable;
        }
        float dp = Ui.dp(this, 24.0f);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setShape(0);
        gradientDrawable.setCornerRadius(dp);
        gradientDrawable.setColor(z ? -1508961252 : -1494026241);
        GradientDrawable.Orientation orientation = GradientDrawable.Orientation.TL_BR;
        if (z) {
            iArr = new int[]{536870911, -1978394074, 234881023};
        } else {
            iArr = new int[]{-1929379841, 787544319, 1996488703};
        }
        GradientDrawable gradientDrawable2 = new GradientDrawable(orientation, iArr);
        gradientDrawable2.setShape(0);
        gradientDrawable2.setCornerRadius(dp);
        LayerDrawable layerDrawable = new LayerDrawable(new Drawable[]{gradientDrawable, gradientDrawable2});
        if (z) {
            this.navFillDark = layerDrawable;
        } else {
            this.navFillLight = layerDrawable;
        }
        return layerDrawable;
    }

    private boolean themeDarkBake() {
        return Ui.dark;
    }

    private int navReserved() {
        return Ui.dp(this, 88.0f) + Ui.navBarH(this);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public View buildRoot() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackground(Ui.bg(this));
        this.navGlassDelay = Ui.lowEnd(this) ? 56 : 32;
        this.pageHost = frameLayout;
        this.navGlassView = null;
        this.particleLayer = null;
        this.stage = new FrameLayout(this);
        this.stage.setBackground(Ui.bg(this));
        this.stage.setClipChildren(true);
        frameLayout.addView(this.stage, new FrameLayout.LayoutParams(-1, -1));
        syncParticleLayer();
        ScrollView scroll = Ui.scroll(this);
        this.pageScroll = scroll;
        scroll.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.MainActivity.15
            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                if (motionEvent.getActionMasked() == 0) {
                    MainActivity.this.dropPendingScroll();
                    return false;
                }
                return false;
            }
        });
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() { // from class: com.keyflow.MainActivity.16
            @Override // android.view.View.OnScrollChangeListener
            public void onScrollChange(View view, int i, int i2, int i3, int i4) {
                if (i2 != i4) {
                    MainActivity.this.dropPendingScroll();
                    MainActivity.this.invalidateNavGlassBackdrop();
                }
            }
        });
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(2);
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: com.keyflow.MainActivity.17
            @Override // android.view.View.OnLayoutChangeListener
            public void onLayoutChange(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                MainActivity.this.invalidateNavGlassNow();
            }
        });
        this.content = Ui.col(this);
        this.content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: com.keyflow.MainActivity.18
            @Override // android.view.View.OnLayoutChangeListener
            public void onLayoutChange(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                MainActivity.this.invalidateNavGlassSoon();
            }
        });
        int sidePad = Ui.sidePad(this);
        this.content.setPadding(sidePad, Ui.dp(this, 8.0f) + sbInset(), sidePad, navReserved());
        scroll.addView(this.content, new FrameLayout.LayoutParams(-1, -2));
        this.stage.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        final NavBar navBar = new NavBar(this);
        this.navPlaced = false;
        this.navBox = navBar;
        navBar.setClipChildren(false);
        navBar.setClipToPadding(false);
        navBar.setElevation(Ui.dp(this, 3.0f));
        navBar.setOutlineProvider(new ViewOutlineProvider() { // from class: com.keyflow.MainActivity.19
            @Override // android.view.ViewOutlineProvider
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(MainActivity.this, 24.0f));
            }
        });
        navGlass();
        int min = Math.min(Ui.dp(this, 392.0f), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 110.0f));
        this.navItemW = min / 3;
        this.navP = this.tab;
        this.navThumb = new GlassThumb(this);
        this.navThumb.setItemW(this.navItemW);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(Math.max(1, this.navItemW - Ui.dp(this, 12.0f)), -1);
        layoutParams.setMargins(Ui.dp(this, 6.0f), Ui.dp(this, 4.0f), Ui.dp(this, 6.0f), Ui.dp(this, 4.0f));
        this.navThumb.jumpTo(this.tab * this.navItemW);
        this.navThumbLp = layoutParams;
        navBar.addView(this.navThumb, layoutParams);
        this.navThumb.setTravelLimits((-(Math.max(1, this.navItemW - Ui.dp(this, 12.0f)) / 2.0f)) - Ui.dp(this, 6.0f), this.navItemW * 2.0f);
        navBar.touch = new NavBar.Touch() { // from class: com.keyflow.MainActivity.20
            @Override // com.keyflow.MainActivity.NavBar.Touch
            public boolean on(MotionEvent motionEvent) {
                int actionMasked = motionEvent.getActionMasked();
                if (actionMasked == 0) {
                    navBar.animate().cancel();
                    navBar.animate().scaleX(0.93f).scaleY(0.93f).setDuration(170L).setInterpolator(new DecelerateInterpolator(1.1f)).start();
                } else if (actionMasked == 1 || actionMasked == 3) {
                    navBar.animate().cancel();
                    navBar.animate().scaleX(1.0f).scaleY(1.0f).setDuration(340L).setInterpolator(new OvershootInterpolator(2.8f)).start();
                }
                return MainActivity.this.navTouch(motionEvent);
            }
        };
        this.nav = Ui.row(this);
        String[] strArr = {"键位", "悬浮窗", "设置"};
        int[] iArr = {0, 9, 2};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout col = Ui.col(this);
            col.setGravity(17);
            col.setPadding(0, Ui.dp(this, 3.0f), 0, 0);
            Ico ico = new Ico(this, iArr[i]);
            col.addView(ico, new LinearLayout.LayoutParams(Ui.dp(this, 19.0f), Ui.dp(this, 19.0f)));
            TextView text = Ui.text(this, strArr[i], 9.5f, Ui.FAINT, false);
            text.setGravity(17);
            text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
            col.addView(text);
            col.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.21
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    Accordion.forget();
                    float unused = MainActivity.navSlideFromP = MainActivity.this.tab;
                    MainActivity.this.tab = idx;
                    int unused2 = MainActivity.lastTab = idx;
                    MainActivity.this.render();
                }
            });
            this.nav.addView(col, new LinearLayout.LayoutParams(0, -1, 1.0f));
            this.navItems.add(col);
            this.navIcons.add(ico);
            this.navLabels.add(text);
        }
        this.navBox.addView(this.nav, new FrameLayout.LayoutParams(-1, -1));
        installThumbGlass(this.navThumb);
        installLiquidNav();
        if (this.navThumb != null) {
            this.navBox.bringChildToFront(this.navThumb);
        }
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(min, Ui.dp(this, 48.0f), 81);
        layoutParams2.bottomMargin = Ui.dp(this, 16.0f) + Ui.navBarH(this);
        this.navScrim = null;
        new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Ui.BG & 16777215, Ui.BG});
        new FrameLayout.LayoutParams(-1, Ui.dp(this, 44.0f), 80);
        frameLayout.setClipChildren(false);
        frameLayout.addView(this.navBox, layoutParams2);
        Ui.noScrollbars(frameLayout);
        invalidateNavGlassSoon();
        return frameLayout;
    }

    private void updateNav() {
        int i = 0;
        while (i < this.navItems.size()) {
            boolean z = i == this.tab;
            int i2 = Ui.dark ? -2959132 : -11642256;
            this.navIcons.get(i).color(z ? Ui.ACCENT : i2);
            TextView textView = this.navLabels.get(i);
            if (z) {
                i2 = Ui.ACCENT;
            }
            textView.setTextColor(i2);
            this.navLabels.get(i).setTypeface(z ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            i++;
        }
        if (this.navThumb != null && this.nav != null) {
            if (this.navBox != null && !this.navPlaced) {
                this.navBox.laid = new NavBar.Laid() { // from class: com.keyflow.MainActivity.22
                    @Override // com.keyflow.MainActivity.NavBar.Laid
                    public void onLaid() {
                        if (MainActivity.this.navBox != null) {
                            MainActivity.this.navBox.laid = null;
                        }
                        if (!MainActivity.this.navPlaced) {
                            MainActivity.this.placeThumb(false);
                        }
                    }
                };
            }
            final boolean z2 = this.navPlaced;
            this.nav.post(new Runnable() { // from class: com.keyflow.MainActivity.23
                @Override // java.lang.Runnable
                public void run() {
                    MainActivity.this.placeThumb(z2);
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean navTouch(MotionEvent motionEvent) {
        int round;
        switch (motionEvent.getActionMasked()) {
            case 0:
                this.navDragging = false;
                this.navMoved = false;
                this.navDownX = motionEvent.getX();
                this.navStartP = this.navP;
                this.navThumb.press(true);
                shrinkUnderLens(true);
                this.navVelX = 0.0f;
                this.navLastX = motionEvent.getX();
                this.navLastT = motionEvent.getEventTime();
                if (this.navVt == null) {
                    this.navVt = VelocityTracker.obtain();
                } else {
                    this.navVt.clear();
                }
                this.navVt.addMovement(motionEvent);
                break;
            case 1:
            case 3:
                if (this.navDragging) {
                    round = this.navThumb.project(this.navItems.size());
                } else {
                    round = Math.round(Math.max(0.0f, Math.min(this.navItems.size() - 1, this.navItemW <= 0 ? 0.0f : (motionEvent.getX() - (this.navItemW / 2.0f)) / this.navItemW)));
                }
                boolean z = this.navDragging;
                this.navDragging = false;
                this.navMoved = false;
                if (this.navVt != null) {
                    this.navVt.recycle();
                    this.navVt = null;
                }
                int max = Math.max(0, Math.min(this.navItems.size() - 1, round));
                boolean z2 = max != this.tab;
                boolean z3 = !z && z2;
                if (z3) {
                    this.navThumb.deferRelease();
                } else {
                    this.navThumb.press(false);
                }
                shrinkUnderLens(false);
                navSlideFromP = this.navItemW <= 0 ? this.navP : this.navThumb.getTranslationX() / this.navItemW;
                this.tab = max;
                lastTab = max;
                if (z2) {
                    this.navKeepPress = z3;
                    Accordion.forget();
                    render();
                    break;
                } else {
                    settleThumb();
                    break;
                }
            case 2:
                if (!this.navMoved && Math.abs(motionEvent.getX() - this.navDownX) > Ui.dp(this, 6.0f)) {
                    this.navMoved = true;
                    this.navDragging = true;
                }
                if (this.navDragging) {
                    if (this.navVt == null) {
                        this.navVt = VelocityTracker.obtain();
                    }
                    this.navVt.addMovement(motionEvent);
                    this.navVt.computeCurrentVelocity(1000, 8000.0f);
                    this.navVelX = (this.navVelX * 0.35f) + (this.navVt.getXVelocity() * 0.65f);
                    this.navLastX = motionEvent.getX();
                    this.navLastT = motionEvent.getEventTime();
                    float max2 = Math.max(-0.12f, Math.min((this.navItems.size() - 1) + 0.12f, this.navStartP + ((motionEvent.getX() - this.navDownX) / this.navItemW)));
                    this.navP = max2;
                    this.navThumb.dragTo(max2 * this.navItemW, this.navVelX);
                    break;
                }
                break;
        }
        return true;
    }

    static class ThumbLayer extends FrameLayout {
        ThumbLayer(Context context) {
            super(context);
        }

        @Override // android.view.ViewGroup, android.view.View
        public boolean dispatchTouchEvent(MotionEvent motionEvent) {
            return false;
        }
    }

    static class NavBar extends FrameLayout {
        Laid laid;
        float revealCx;
        float revealCy;
        boolean revealOn;
        final Path revealPath;
        float revealR;
        Touch touch;

        interface Laid {
            void onLaid();
        }

        interface Touch {
            boolean on(MotionEvent motionEvent);
        }

        NavBar(Context context) {
            super(context);
            this.revealR = 1.0f;
            this.revealPath = new Path();
        }

        @Override // android.view.View
        public void draw(Canvas canvas) {
            if (this.revealOn) {
                int save = canvas.save();
                this.revealPath.reset();
                this.revealPath.addCircle(this.revealCx, this.revealCy, Math.max(1.0f, this.revealR), Path.Direction.CW);
                canvas.clipPath(this.revealPath);
                super.draw(canvas);
                canvas.restoreToCount(save);
                return;
            }
            super.draw(canvas);
        }

        void endReveal() {
            this.revealOn = false;
            invalidate();
        }

        @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
        protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
            super.onLayout(z, i, i2, i3, i4);
            if (this.laid != null) {
                this.laid.onLaid();
            }
        }

        @Override // android.view.ViewGroup, android.view.View
        public boolean dispatchTouchEvent(MotionEvent motionEvent) {
            return this.touch != null ? this.touch.on(motionEvent) : super.dispatchTouchEvent(motionEvent);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void placeThumb(boolean z) {
        int width;
        if (this.nav == null || this.navThumb == null || (width = this.nav.getWidth()) <= 0 || this.navItems.isEmpty()) {
            return;
        }
        this.navItemW = width / this.navItems.size();
        ViewGroup.LayoutParams layoutParams = this.navThumb.getLayoutParams();
        int max = Math.max(1, this.navItemW - Ui.dp(this, 12.0f));
        if (layoutParams != null && layoutParams.width != max) {
            layoutParams.width = max;
            this.navThumb.setLayoutParams(layoutParams);
        }
        this.navThumb.setItemW(this.navItemW);
        if (z && this.navKeepPress) {
            this.navKeepPress = false;
            this.navThumb.deferRelease();
        } else {
            this.navKeepPress = false;
            this.navThumb.press(false);
        }
        this.navP = this.tab;
        float f = this.tab * this.navItemW;
        if (z) {
            this.navThumb.springFrom(navSlideFromP * this.navItemW, this.navVelX);
            this.navThumb.springTo(f, Math.abs(this.navVelX) > 1200.0f);
            this.navVelX = 0.0f;
        } else {
            this.navThumb.jumpTo(f);
        }
        navSlideFromP = this.tab;
        this.navPlaced = true;
    }

    private void shrinkUnderLens(boolean z) {
        if (this.navItems.isEmpty()) {
            return;
        }
        LinearLayout linearLayout = this.navItems.get(Math.max(0, Math.min(this.navItems.size() - 1, this.tab)));
        if (linearLayout == null) {
            return;
        }
        linearLayout.animate().cancel();
        linearLayout.animate().scaleX(z ? 0.92f : 1.0f).scaleY(z ? 0.92f : 1.0f).setDuration(z ? 170L : 220L).setInterpolator(z ? new DecelerateInterpolator(1.4f) : new OvershootInterpolator(1.2f)).start();
    }

    private void settleThumb() {
        if (this.navThumb == null) {
            return;
        }
        this.navThumb.springTo(this.tab * this.navItemW, Math.abs(this.navVelX) > 1200.0f);
        this.navP = this.tab;
    }

    @Override // android.app.Activity, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        boolean z = !(this.lastOrientation == 0 || configuration.orientation == this.lastOrientation) || (this.lastDensityDpi > 0 && configuration.densityDpi != this.lastDensityDpi) || (this.lastFontScale > 0.0f && Math.abs(configuration.fontScale - this.lastFontScale) > 0.01f);
        this.lastOrientation = configuration.orientation;
        this.lastDensityDpi = configuration.densityDpi;
        this.lastFontScale = configuration.fontScale;
        if (z) {
            recreate();
            return;
        }
        Ui.applyTheme(this);
        applySystemBars();
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void render() {
        if (this.content == null) {
            return;
        }
        Ui.applyTheme(this);
        boolean z = false;
        boolean z2 = this.renderedTab == this.tab && this.pageScroll != null;
        int max = Math.max(0, Math.min(2, this.tab));
        int scrollY = this.pageScroll == null ? 0 : this.pageScroll.getScrollY();
        int i = z2 ? scrollY : 0;
        if (i == 0 && heldScroll[max] > 0) {
            i = heldScroll[max];
        }
        heldScroll[max] = -1;
        if (i == 0 && this.pendingRestoreTab == max && this.pendingRestoreY > 0) {
            i = this.pendingRestoreY;
        }
        if (i > 0) {
            this.pendingRestoreY = i;
            this.pendingRestoreTab = max;
        } else if (this.pendingRestoreTab != max) {
            this.pendingRestoreY = -1;
            this.pendingRestoreTab = -1;
        }
        this.rebuilding = true;
        this.content.removeAllViews();
        if (this.tab == 0) {
            pageKeys();
        } else if (this.tab == 1) {
            pageOverlay();
        } else {
            pageSettings();
        }
        this.rebuilding = false;
        updateNav();
        Ui.noScrollbars(this.content);
        if (OverlayService.I != null && Cfg.overlayOn(this)) {
            z = true;
        }
        this.lastOv = z;
        this.renderedTab = this.tab;
        this.scrollGen++;
        Diag.add("render tab=" + this.tab + " live=" + scrollY + " keep=" + i + " by=" + caller());
        if (i > 0) {
            restoreScrollSoon(this.pageScroll, i, this.scrollGen);
        }
        invalidateNavGlassNow();
        invalidateNavGlassSoon();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void dropPendingScroll() {
        this.pendingRestoreY = -1;
        this.pendingRestoreTab = -1;
    }

    private String caller() {
        try {
            for (StackTraceElement stackTraceElement : Thread.currentThread().getStackTrace()) {
                if (stackTraceElement.getClassName().endsWith("MainActivity") && !"render".equals(stackTraceElement.getMethodName()) && !"caller".equals(stackTraceElement.getMethodName())) {
                    return stackTraceElement.getMethodName() + ":" + stackTraceElement.getLineNumber();
                }
            }
            return "?";
        } catch (Throwable th) {
            return "?";
        }
    }

    private void restoreScrollSoon(final ScrollView scrollView, final int i, final int i2) {
        if (scrollView == null || i <= 0) {
            return;
        }
        final long uptimeMillis = SystemClock.uptimeMillis() + 800;
        final Runnable[] runnableArr = new Runnable[1];
        runnableArr[0] = new Runnable() { // from class: com.keyflow.MainActivity.24
            @Override // java.lang.Runnable
            public void run() {
                if (i2 == MainActivity.this.scrollGen && scrollView.getParent() != null) {
                    View childAt = scrollView.getChildCount() > 0 ? scrollView.getChildAt(0) : null;
                    int height = childAt == null ? 0 : childAt.getHeight();
                    int height2 = height - scrollView.getHeight();
                    if (height2 >= i) {
                        scrollView.scrollTo(0, i);
                        Diag.add("scroll back y=" + i + " h=" + height);
                        MainActivity.this.dropPendingScroll();
                        MainActivity.this.invalidateNavGlassSoon();
                        return;
                    }
                    if (SystemClock.uptimeMillis() < uptimeMillis) {
                        scrollView.postDelayed(runnableArr[0], 16L);
                        return;
                    }
                    scrollView.scrollTo(0, Math.max(0, Math.min(i, Math.max(0, height2))));
                    MainActivity.this.dropPendingScroll();
                    MainActivity.this.invalidateNavGlassSoon();
                }
            }
        };
        scrollView.post(runnableArr[0]);
    }

    /* JADX WARN: Multi-variable type inference failed */
    private void pageKeys() {
        pagePad(1400);
        boolean wide = Ui.wide(this);
        LinearLayout col = Ui.col(this);
        LinearLayout col2 = Ui.col(this);
        if (wide) {
            LinearLayout row = Ui.row(this);
            row.setGravity(48);
            ViewGroup.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
            layoutParams2.leftMargin = Ui.dp(this, 16.0f);
            row.addView(col, layoutParams);
            row.addView(col2, layoutParams2);
            this.content.addView(row, new LinearLayout.LayoutParams(-1, -2));
        } else {
            this.content.addView(col, new LinearLayout.LayoutParams(-1, -2));
        }
        if (!wide) {
            col2 = col;
        }
        header(col, "键位");
        boolean a11yOn = a11yOn();
        boolean z = a11yOn && (!Cfg.actShizuku(this) || ShizukuActivation.state(this) == ShizukuActivation.State.READY);
        boolean canDrawOverlays = Settings.canDrawOverlays(this);
        boolean notifOn = notifOn();
        int i = (!z ? 1 : 0) + (!canDrawOverlays ? 1 : 0) + (!notifOn ? 1 : 0);
        boolean z2 = i == 0;
        LinearLayout cardHero = Ui.cardHero(this, z2 ? -15681151 : -680437);
        cardHero.setPadding(Ui.dp(this, 18.0f), Ui.dp(this, 16.0f), Ui.dp(this, 18.0f), Ui.dp(this, 16.0f));
        LinearLayout row2 = Ui.row(this);
        View view = new View(this);
        view.setBackground(Ui.round(z2 ? Ui.GREEN : Ui.AMBER, 24.0f, this, 0, 0.0f));
        row2.addView(new FrameWrap(this, view, new Ico(this, z2 ? 3 : 13).color(-1)), new LinearLayout.LayoutParams(Ui.dp(this, 52.0f), Ui.dp(this, 52.0f)));
        LinearLayout col3 = Ui.col(this);
        col3.setPadding(Ui.dp(this, 14.0f), 0, 0, 0);
        View text = Ui.text(this, z2 ? "全部就绪" : "还差 " + i + " 项", 21.0f, Ui.INK, true);
        TextView text2 = Ui.text(this, z2 ? "激活方式、悬浮窗、通知都开好了" : "点下面的卡片逐项开启", 11.0f, z2 ? -13730482 : -7706081, false);
        text2.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col3.addView(text);
        col3.addView(text2);
        row2.addView(col3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        cardHero.addView(row2);
        col.addView(cardHero, new LinearLayout.LayoutParams(-1, -2));
        col.addView(permsCard(z, canDrawOverlays, notifOn));
        if (!Cfg.actShizuku(this)) {
            View conflictHintCard = conflictHintCard();
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
            layoutParams3.topMargin = Ui.dp(this, 12.0f);
            col.addView(conflictHintCard, layoutParams3);
        }
        if (!a11yOn && !Cfg.actShizuku(this)) {
            col.addView(restrictedHint());
        }
        col.addView(Ui.section(this, "悬浮窗"));
        col.addView(overlayQuickCard());
        List<MapItem> items = Cfg.items(this);
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        for (MapItem mapItem : items) {
            if (mapItem.kind != 1 && mapItem.kind != 3 && (mapItem.kind != 0 || mapItem.dir <= 0)) {
                if (mapItem.pkgs == null || mapItem.pkgs.trim().length() == 0) {
                    addGroup(linkedHashMap, "", mapItem);
                } else {
                    for (String str : mapItem.pkgs.split(",")) {
                        String trim = str.trim();
                        if (trim.length() > 0) {
                            addGroup(linkedHashMap, trim, mapItem);
                        }
                    }
                }
            }
        }
        for (String str2 : Cfg.knownPkgs(this)) {
            if (!str2.equals(getPackageName()) && !linkedHashMap.containsKey(str2)) {
                linkedHashMap.put(str2, new ArrayList<>());
            }
        }
        ArrayList<String> arrayList = new ArrayList(linkedHashMap.keySet());
        Collections.sort(arrayList, new Comparator<String>() { // from class: com.keyflow.MainActivity.25
            @Override // java.util.Comparator
            public int compare(String str3, String str4) {
                if (str3.length() == 0) {
                    return 1;
                }
                if (str4.length() == 0) {
                    return -1;
                }
                return MainActivity.this.appLabel(str3).compareToIgnoreCase(MainActivity.this.appLabel(str4));
            }
        });
        col2.addView(Ui.section(this, linkedHashMap.isEmpty() ? "应用" : "应用 · " + linkedHashMap.size()));
        if (linkedHashMap.isEmpty()) {
            LinearLayout card = Ui.card(this);
            card.setGravity(17);
            card.setPadding(0, Ui.dp(this, 26.0f), 0, Ui.dp(this, 26.0f));
            card.addView(new Ico(this, 12).color(-3553822), new LinearLayout.LayoutParams(Ui.dp(this, 34.0f), Ui.dp(this, 34.0f)));
            TextView text3 = Ui.text(this, "还没有键位", 15.0f, Ui.INK, true);
            text3.setGravity(17);
            text3.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
            TextView text4 = Ui.text(this, "在游戏里用悬浮球添加，或点下面选择一个应用", 11.0f, Ui.SUB, false);
            text4.setGravity(17);
            text4.setPadding(0, Ui.dp(this, 3.0f), 0, 0);
            card.addView(text3);
            card.addView(text4);
            col2.addView(card);
        } else {
            for (String str3 : arrayList) {
                col2.addView(appGroupCard(str3, (List<MapItem>) linkedHashMap.get(str3)));
            }
        }
        LinearLayout row3 = Ui.row(this);
        TextView button = Ui.button(this, "＋ 添加键位", true, 52);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.26
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                Zoom.startForResult(MainActivity.this, view2, new Intent(MainActivity.this, (Class<?>) AppPickerActivity.class).putExtra("single", true), MainActivity.REQ_APP_PICK);
            }
        });
        row3.addView(button, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52.0f)));
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.topMargin = Ui.dp(this, 14.0f);
        col2.addView(row3, layoutParams4);
        TextView text5 = Ui.text(this, "仅限单机或自用，联机竞技有封号风险", 10.5f, Ui.RED, false);
        text5.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        text5.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        col2.addView(text5);
    }

    private void addGroup(Map<String, List<MapItem>> map, String str, MapItem mapItem) {
        List<MapItem> list = map.get(str);
        if (list == null) {
            list = new ArrayList<>();
            map.put(str, list);
        }
        list.add(mapItem);
    }

    private View appGroupCard(final String str, List<MapItem> list) {
        ArrayList arrayList = new ArrayList();
        for (MapItem mapItem : list) {
            if (Cfg.active(mapItem, this, str)) {
                arrayList.add(mapItem);
            }
        }
        List<String> layouts = Cfg.layouts(this, str);
        String activeLayout = Cfg.activeLayout(this, str);
        final LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 8.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this);
        row.addView(appIcon(str), new LinearLayout.LayoutParams(Ui.dp(this, 46.0f), Ui.dp(this, 46.0f)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 6.0f), 0);
        TextView text = Ui.text(this, str.length() == 0 ? "全部应用" : appLabel(str), 15.0f, Ui.INK, true);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        TextView text2 = Ui.text(this, (arrayList.isEmpty() ? "「" + activeLayout + "」还是空的" : arrayList.size() + " 个键位") + (layouts.size() > 1 ? " · " + layouts.size() + " 套方案" : ""), 10.5f, Ui.SUB, false);
        text2.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        int min = Math.min(6, arrayList.size());
        for (int i = 0; i < min; i++) {
            String title = ((MapItem) arrayList.get(i)).title();
            if (title.length() > 3) {
                title = title.substring(0, 3);
            }
            TextView pill = Ui.pill(this, title, Ui.softInk(), 0);
            pill.setBackground(Ui.softSurface(this, 9.0f));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.rightMargin = Ui.dp(this, 5.0f);
            row2.addView(pill, layoutParams2);
        }
        if (arrayList.size() > min) {
            TextView pill2 = Ui.pill(this, "+" + (arrayList.size() - min), Ui.softInk(), 0);
            pill2.setBackground(Ui.softSurface(this, 9.0f));
            row2.addView(pill2);
        }
        col.addView(text);
        col.addView(text2);
        col.addView(row2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 15.0f), Ui.dp(this, 15.0f)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.27
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (HeroOverlay.open(MainActivity.this, card, str)) {
                    if (MainActivity.this.particleLayer != null) {
                        MainActivity.this.particleLayer.setVisibility(4);
                    }
                    MainActivity.this.navGlassH.removeCallbacks(MainActivity.this.navGlassTick);
                    MainActivity.this.navGlassPending = false;
                    return;
                }
                Zoom.start(MainActivity.this, view, new Intent(MainActivity.this, (Class<?>) AppKeysActivity.class).putExtra("pkg", str));
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.MainActivity.28
            @Override // android.view.View.OnLongClickListener
            public boolean onLongClick(View view) {
                KfDialog.message(MainActivity.this, false, "删除「" + (str.length() == 0 ? "全部应用" : MainActivity.this.appLabel(str)) + "」的所有键位？", "只删这个应用下的键位，其他应用不受影响。", "删除", new KfDialog.Action() { // from class: com.keyflow.MainActivity.28.1
                    @Override // com.keyflow.KfDialog.Action
                    public void run() {
                        List<MapItem> items = Cfg.items(MainActivity.this);
                        for (int size = items.size() - 1; size >= 0; size--) {
                            if (Cfg.inPkg(items.get(size), str)) {
                                items.remove(size);
                            }
                        }
                        Cfg.saveItems(MainActivity.this, items);
                        Cfg.removeKnown(MainActivity.this, str);
                        if (MapService.I != null) {
                            MapService.I.reload();
                        }
                        MainActivity.this.render();
                    }
                }, "取消", null);
                return true;
            }
        });
        return card;
    }

    private View appIcon(String str) {
        if (str.length() == 0) {
            TextView text = Ui.text(this, "全", 17.0f, Ui.onGlass(Ui.ACCENT), true);
            text.setGravity(17);
            text.setBackground(Ui.accentGlassBg(this, 12.0f));
            return text;
        }
        try {
            ImageView imageView = new ImageView(this);
            imageView.setImageDrawable(getPackageManager().getApplicationIcon(str));
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return imageView;
        } catch (Throwable th) {
            String appLabel = appLabel(str);
            TextView text2 = Ui.text(this, appLabel.length() > 0 ? appLabel.substring(0, 1) : "?", 17.0f, Ui.onGlass(Ui.ACCENT), true);
            text2.setGravity(17);
            text2.setBackground(Ui.accentGlassBg(this, 12.0f));
            return text2;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String appLabel(String str) {
        try {
            PackageManager packageManager = getPackageManager();
            return packageManager.getApplicationLabel(packageManager.getApplicationInfo(str, 0)).toString();
        } catch (Throwable th) {
            return str;
        }
    }

    private void pagePad(int i) {
        int sidePad;
        int i2 = getResources().getDisplayMetrics().widthPixels;
        if (Ui.wide(this)) {
            sidePad = Math.max(Ui.dp(this, 20.0f), (i2 - Ui.dp(this, i)) / 2);
        } else {
            sidePad = Ui.sidePad(this);
        }
        this.content.setPadding(sidePad, Ui.dp(this, 8.0f) + sbInset(), sidePad, navReserved());
    }

    private void header(LinearLayout linearLayout, String str) {
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        TextView text = Ui.text(this, str, 34.0f, Ui.INK, true);
        text.setTypeface(Typeface.create("sans-serif-black", 1));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        ThemeToggleView themeToggleView = new ThemeToggleView(this);
        themeToggleView.setOnToggleListener(new ThemeToggleView.OnToggleListener() { // from class: com.keyflow.MainActivity.29
            @Override // com.keyflow.ThemeToggleView.OnToggleListener
            public void onToggleConfirmed(ThemeToggleView themeToggleView2, float f, float f2, long j, float f3) {
                MainActivity.this.ttEnter = true;
                MainActivity.this.ttRot = f;
                MainActivity.this.ttRemainDeg = f2;
                MainActivity.this.ttRemainMs = j;
                MainActivity.this.ttProgress = f3;
                Cfg.setBool(MainActivity.this, "dark_mode", !MainActivity.this.wantDark());
                MainActivity.this.applyThemeLive(themeToggleView2);
            }
        });
        row.addView(themeToggleView, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        if (this.ttEnter) {
            this.ttEnter = false;
            themeToggleView.playEnterFromConfirm(this.ttRot, this.ttRemainDeg, this.ttRemainMs, this.ttProgress);
        }
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 18.0f);
        linearLayout.addView(row, layoutParams);
    }

    private LinearLayout conflictHintCard() {
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.round(-1814, 18.0f, this, -991300, 1.0f));
        TextView text = Ui.text(this, "关于按键冲突", 13.0f, -8758766, true);
        TextView text2 = Ui.text(this, "单键的按住/松开是精确的。两个键叠在一起时，Android 无障碍注入必须先取消手势再重按，先按住的键会有一次极短的中断——这是系统限制，不是键位的锅。", 10.5f, -7706081, false);
        text2.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        card.addView(text);
        card.addView(text2);
        return card;
    }

    private boolean hasBtConnect() {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        try {
            return checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == 0;
        } catch (Throwable th) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void askBtPermission() {
        this.btPermAsked = true;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 45);
            }
        } catch (Throwable th) {
        }
    }

    private String btName(BluetoothDevice bluetoothDevice) {
        String alias;
        if (bluetoothDevice == null) {
            return "";
        }
        try {
            if (Build.VERSION.SDK_INT >= 30 && (alias = bluetoothDevice.getAlias()) != null) {
                if (alias.length() > 0) {
                    return alias;
                }
            }
        } catch (Throwable th) {
        }
        try {
            String name = bluetoothDevice.getName();
            if (name != null) {
                if (name.length() > 0) {
                    return name;
                }
            }
        } catch (Throwable th2) {
        }
        try {
            return bluetoothDevice.getAddress();
        } catch (Throwable th3) {
            return "蓝牙设备";
        }
    }

    private boolean btConnected(BluetoothDevice bluetoothDevice, BluetoothManager bluetoothManager) {
        if (bluetoothDevice == null) {
            return false;
        }
        if (bluetoothManager != null) {
            int[] iArr = {7, 8, 2, 1, 19};
            for (int i = 0; i < 5; i++) {
                if (bluetoothManager.getConnectionState(bluetoothDevice, iArr[i]) == 2) {
                    return true;
                }
            }
        }
        try {
            Object invoke = bluetoothDevice.getClass().getMethod("isConnected", new Class[0]).invoke(bluetoothDevice, new Object[0]);
            if (invoke instanceof Boolean) {
                if (((Boolean) invoke).booleanValue()) {
                    return true;
                }
            }
        } catch (Throwable th) {
        }
        return false;
    }

    private View pairedDevicesCard() {
        boolean z;
        BluetoothAdapter bluetoothAdapter;
        boolean z2;
        boolean z3;
        this.devRows.clear();
        LinearLayout card = Ui.card(this);
        if (!hasBtConnect()) {
            try {
                z = shouldShowRequestPermissionRationale("android.permission.BLUETOOTH_CONNECT");
            } catch (Throwable th) {
                z = false;
            }
            if (!this.btPermAsked && !z) {
                askBtPermission();
            }
            TextView text = Ui.text(this, "需要蓝牙权限才能显示已配对设备。", 11.5f, Ui.SUB, false);
            text.setPadding(0, 0, 0, Ui.dp(this, 10.0f));
            card.addView(text);
            TextView button = Ui.button(this, "允许查看", true, REQ_APP_PICK);
            button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.30
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.askBtPermission();
                }
            });
            card.addView(button, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44.0f)));
            return card;
        }
        BluetoothManager bluetoothManager = (BluetoothManager) getSystemService("bluetooth");
        Set<BluetoothDevice> set = null;
        if (bluetoothManager == null) {
            bluetoothAdapter = null;
        } else {
            try {
                bluetoothAdapter = bluetoothManager.getAdapter();
            } catch (Throwable th2) {
                bluetoothAdapter = null;
            }
        }
        if (bluetoothAdapter == null) {
            card.addView(Ui.text(this, "本机没有蓝牙适配器", 12.0f, Ui.FAINT, false));
            return card;
        }
        try {
            z2 = bluetoothAdapter.isEnabled();
        } catch (Throwable th3) {
            z2 = false;
        }
        try {
            set = bluetoothAdapter.getBondedDevices();
            z3 = false;
        } catch (Throwable th4) {
            z3 = true;
        }
        if (!z2) {
            TextView text2 = Ui.text(this, "蓝牙未开启，已配对设备可能显示不全。", 10.5f, Ui.SUB, false);
            text2.setPadding(0, 0, 0, Ui.dp(this, 6.0f));
            card.addView(text2);
        }
        if (set == null || set.isEmpty()) {
            TextView text3 = Ui.text(this, z3 ? "无法读取已配对设备，请检查蓝牙权限" : "还没有已配对的设备", 12.0f, Ui.FAINT, false);
            text3.setPadding(0, Ui.dp(this, 2.0f), 0, Ui.dp(this, 2.0f));
            card.addView(text3);
            return card;
        }
        ArrayList<BluetoothDevice> arrayList = new ArrayList(set);
        final HashSet hashSet = new HashSet();
        for (BluetoothDevice bluetoothDevice : arrayList) {
            if (btConnected(bluetoothDevice, bluetoothManager)) {
                hashSet.add(bluetoothDevice);
            }
        }
        final HashMap hashMap = new HashMap();
        for (BluetoothDevice bluetoothDevice2 : arrayList) {
            hashMap.put(bluetoothDevice2, btName(bluetoothDevice2));
        }
        Collections.sort(arrayList, new Comparator<BluetoothDevice>() { // from class: com.keyflow.MainActivity.31
            @Override // java.util.Comparator
            public int compare(BluetoothDevice bluetoothDevice3, BluetoothDevice bluetoothDevice4) {
                boolean contains = hashSet.contains(bluetoothDevice3);
                if (contains != hashSet.contains(bluetoothDevice4)) {
                    return contains ? -1 : 1;
                }
                String str = (String) hashMap.get(bluetoothDevice3);
                String str2 = (String) hashMap.get(bluetoothDevice4);
                if (str == null) {
                    str = "";
                }
                if (str2 == null) {
                    str2 = "";
                }
                return str.compareToIgnoreCase(str2);
            }
        });
        boolean z4 = true;
        for (BluetoothDevice bluetoothDevice3 : arrayList) {
            if (!z4) {
                card.addView(divider());
            }
            boolean contains = hashSet.contains(bluetoothDevice3);
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 9.0f), 0, Ui.dp(this, 9.0f));
            row.setGravity(16);
            TextView text4 = Ui.text(this, (String) hashMap.get(bluetoothDevice3), 13.0f, Ui.INK, true);
            text4.setSingleLine(true);
            row.addView(text4, new LinearLayout.LayoutParams(0, -2, 1.0f));
            FrameLayout frameLayout = new FrameLayout(this);
            int btBattery = btBattery(bluetoothDevice3);
            frameLayout.setTag(contains + "/" + btBattery);
            frameLayout.addView(deviceBadge(contains, btBattery));
            row.addView(frameLayout, new LinearLayout.LayoutParams(-2, -2));
            this.devRows.add(new Object[]{bluetoothDevice3, frameLayout});
            card.addView(row);
            z4 = false;
        }
        return card;
    }

    private View deviceBadge(boolean z, int i) {
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        int dp = Ui.dp(this, 8.0f);
        int dp2 = Ui.dp(this, 3.0f);
        row.setPadding(dp, dp2, dp, dp2);
        if (!z) {
            row.setBackground(Ui.round(Ui.dark ? -13951712 : -267284, 9.0f, this, Ui.dark ? 1040153210 : -996916, 1.0f));
            addBadgeDot(row, Ui.dark ? -2068368 : -3450273);
            row.addView(Ui.text(this, "未连接", 10.0f, Ui.dark ? -2061686 : -4893093, true));
            return row;
        }
        if (i >= 0) {
            boolean z2 = i > 20;
            row.setBackground(Ui.round(z2 ? Ui.GREEN_BG : Ui.RED_BG, 9.0f, this, 0, 0.0f));
            addBadgeDot(row, z2 ? Ui.GREEN : Ui.RED);
            addBadgeIco(row, 18, z2 ? Ui.GREEN : Ui.RED);
            row.addView(Ui.text(this, i + "%", 10.0f, z2 ? Ui.GREEN : Ui.RED, true));
            return row;
        }
        int i2 = Ui.dark ? -1969381972 : -1972671622;
        row.setBackground(Ui.dashed(Ui.dark ? 371401513 : 218103808, 9.0f, this, Ui.dark ? 1302175148 : 1080781690, 1.0f));
        addBadgeDot(row, Ui.GREEN);
        addBadgeIco(row, 18, i2);
        row.addView(Ui.text(this, "电量未知", 10.0f, i2, false));
        return row;
    }

    private void addBadgeDot(LinearLayout linearLayout, int i) {
        View view = new View(this);
        view.setBackground(Ui.round(i, 3.0f, this, 0, 0.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 5.0f), Ui.dp(this, 5.0f));
        layoutParams.rightMargin = Ui.dp(this, 5.0f);
        linearLayout.addView(view, layoutParams);
    }

    private void addBadgeIco(LinearLayout linearLayout, int i, int i2) {
        View color = new Ico(this, i).color(i2);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 13.0f), Ui.dp(this, 13.0f));
        layoutParams.rightMargin = Ui.dp(this, 4.0f);
        linearLayout.addView(color, layoutParams);
    }

    private int btBattery(BluetoothDevice bluetoothDevice) {
        if (bluetoothDevice == null) {
            return -1;
        }
        try {
            Object invoke = bluetoothDevice.getClass().getMethod("getBatteryLevel", new Class[0]).invoke(bluetoothDevice, new Object[0]);
            if (invoke instanceof Integer) {
                int intValue = ((Integer) invoke).intValue();
                if (intValue >= 0 && intValue <= 100) {
                    return intValue;
                }
            }
        } catch (Throwable th) {
        }
        try {
            return Cfg.sp(this).getInt("bat_" + bluetoothDevice.getAddress(), -1);
        } catch (Throwable th2) {
            return -1;
        }
    }

    private void registerBatteryReceiver() {
        try {
            this.batReceiver = new BroadcastReceiver() { // from class: com.keyflow.MainActivity.32
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    try {
                        BluetoothDevice bluetoothDevice = (BluetoothDevice) intent.getParcelableExtra("android.bluetooth.device.extra.DEVICE");
                        int intExtra = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1);
                        if (bluetoothDevice == null) {
                            MainActivity.this.refreshDeviceBadges();
                            return;
                        }
                        if (intExtra >= 0 && intExtra <= 100) {
                            Cfg.sp(MainActivity.this).edit().putInt("bat_" + bluetoothDevice.getAddress(), intExtra).apply();
                        }
                        MainActivity.this.devRowsDirty = true;
                        MainActivity.this.refreshDeviceBadges();
                    } catch (Throwable th) {
                    }
                }
            };
            IntentFilter intentFilter = new IntentFilter("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
            intentFilter.addAction("android.bluetooth.device.action.ACL_CONNECTED");
            intentFilter.addAction("android.bluetooth.device.action.ACL_DISCONNECTED");
            intentFilter.addAction("android.bluetooth.device.action.BOND_STATE_CHANGED");
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(this.batReceiver, intentFilter, 2);
            } else {
                registerReceiver(this.batReceiver, intentFilter);
            }
        } catch (Throwable th) {
        }
    }

    private void rebuildDeviceCardInPlace() {
        if (this.devCardHost == null) {
            return;
        }
        int scrollY = this.pageScroll == null ? 0 : this.pageScroll.getScrollY();
        this.devRows.clear();
        View pairedDevicesCard = pairedDevicesCard();
        this.devCardHost.removeAllViews();
        this.devCardHost.addView(pairedDevicesCard);
        if (this.pageScroll != null && scrollY > 0) {
            Ui.stickScroll(this.pageScroll, scrollY);
        }
        this.devRowsDirty = false;
    }

    void refreshDeviceBadges() {
        BluetoothAdapter bluetoothAdapter;
        if (this.devRows.isEmpty()) {
            return;
        }
        BluetoothManager bluetoothManager = (BluetoothManager) getSystemService("bluetooth");
        Set<BluetoothDevice> set = null;
        if (bluetoothManager == null) {
            bluetoothAdapter = null;
        } else {
            try {
                bluetoothAdapter = bluetoothManager.getAdapter();
            } catch (Throwable th) {
                bluetoothAdapter = null;
            }
        }
        int i = -1;
        if (bluetoothAdapter != null) {
            try {
                set = bluetoothAdapter.getBondedDevices();
            } catch (Throwable th2) {
            }
        }
        if (set != null) {
            i = set.size();
        }
        if (i >= 0 && i != this.devRows.size()) {
            rebuildDeviceCardInPlace();
            return;
        }
        for (Object[] objArr : this.devRows) {
            BluetoothDevice bluetoothDevice = (BluetoothDevice) objArr[0];
            FrameLayout frameLayout = (FrameLayout) objArr[1];
            if (bluetoothDevice != null && frameLayout != null) {
                boolean btConnected = btConnected(bluetoothDevice, bluetoothManager);
                int btBattery = btBattery(bluetoothDevice);
                String str = btConnected + "/" + btBattery;
                if (!str.equals(frameLayout.getTag())) {
                    frameLayout.setTag(str);
                    frameLayout.removeAllViews();
                    frameLayout.addView(deviceBadge(btConnected, btBattery));
                }
            }
        }
        this.devRowsDirty = false;
    }

    private void registerShizukuListeners() {
        if (this.shizukuListeners) {
            return;
        }
        try {
            Shizuku.addBinderReceivedListenerSticky(this.shizukuReceivedListener);
            Shizuku.addBinderDeadListener(this.shizukuDeadListener);
            Shizuku.addRequestPermissionResultListener(this.shizukuPermissionListener);
            this.shizukuListeners = true;
        } catch (Throwable th) {
        }
    }

    private String activationSubtitle(boolean z) {
        boolean actShizuku = Cfg.actShizuku(this);
        if (z) {
            return actShizuku ? "Shizuku 激活 · 已就绪（Shizuku 注入）" : "无障碍激活 · 已就绪";
        }
        if (!actShizuku) {
            return "无障碍激活 · 未开启，点此选择/激活";
        }
        ShizukuActivation.State state = ShizukuActivation.state(this);
        return state == ShizukuActivation.State.NOT_INSTALLED ? "Shizuku 激活 · 未安装" : state == ShizukuActivation.State.NOT_RUNNING ? "Shizuku 激活 · 服务未启动" : state == ShizukuActivation.State.VERSION_TOO_LOW ? "Shizuku 激活 · 版本过低" : state == ShizukuActivation.State.NO_PERMISSION ? "Shizuku 激活 · 未授权" : this.shizukuBusy ? "Shizuku 激活中…" : "Shizuku 激活 · 待开启";
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void dismissActDialog() {
        if (this.actDialog != null) {
            try {
                this.actDialog.dismiss();
            } catch (Throwable th) {
            }
            this.actDialog = null;
        }
    }

    private Dialog showActDialog(View view) {
        dismissActDialog();
        final Dialog dialog = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        dialog.setContentView(view);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.keyflow.MainActivity.33
            @Override // android.content.DialogInterface.OnDismissListener
            public void onDismiss(DialogInterface dialogInterface) {
                if (MainActivity.this.actDialog == dialog) {
                    MainActivity.this.actDialog = null;
                }
            }
        });
        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() { // from class: com.keyflow.MainActivity.34
            @Override // android.content.DialogInterface.OnCancelListener
            public void onCancel(DialogInterface dialogInterface) {
                MainActivity.this.activeFlow = "";
                MainActivity.access$5308(MainActivity.this);
            }
        });
        dialog.show();
        try {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(0));
                window.setLayout(Math.min(Ui.dp(this, 430.0f), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 40.0f)), -2);
            }
        } catch (Throwable th) {
        }
        this.actDialog = dialog;
        return dialog;
    }

    private LinearLayout actCard() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.sheet(this, 26.0f));
        col.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 18.0f), Ui.dp(this, 20.0f), Ui.dp(this, 14.0f));
        return col;
    }

    private TextView actTitle(String str) {
        return Ui.text(this, str, 22.0f, Ui.INK, true);
    }

    private TextView actSub(String str) {
        TextView text = Ui.text(this, str, 11.5f, Ui.SUB, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        return text;
    }

    private void actGap(LinearLayout linearLayout, int i) {
        linearLayout.addView(Ui.gap(this, i));
    }

    private LinearLayout.LayoutParams actLp(int i, int i2) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, i);
        layoutParams.bottomMargin = Ui.dp(this, i2);
        return layoutParams;
    }

    private void actTap(View view, final Runnable runnable) {
        view.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.35
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                runnable.run();
            }
        });
    }

    private TextView actLink(String str, int i, Runnable runnable) {
        TextView text = Ui.text(this, str, 13.0f, i, true);
        text.setGravity(17);
        text.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 8.0f));
        actTap(text, runnable);
        return text;
    }

    private LinearLayout actOption(int i, String str, String str2, String str3, boolean z, Runnable runnable) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 13.0f), Ui.dp(this, 12.0f), Ui.dp(this, 13.0f));
        actTap(card, runnable);
        LinearLayout row = Ui.row(this);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setGravity(17);
        linearLayout.setBackground(Ui.round(Ui.LAV, 12.0f, this, 0, 0.0f));
        linearLayout.addView(new Ico(this, i).color(Ui.ACCENT), new LinearLayout.LayoutParams(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f)));
        row.addView(linearLayout, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 4.0f), 0);
        LinearLayout row2 = Ui.row(this);
        row2.addView(Ui.text(this, str, 15.0f, Ui.INK, true));
        if (z) {
            TextView pill = Ui.pill(this, "当前使用中", -13730482, Ui.GREEN_BG);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.leftMargin = Ui.dp(this, 8.0f);
            row2.addView(pill, layoutParams);
        }
        col.addView(row2);
        TextView text = Ui.text(this, str2, 10.0f, Ui.ACCENT, true);
        text.setPadding(0, Ui.dp(this, 3.0f), 0, 0);
        col.addView(text);
        TextView text2 = Ui.text(this, str3, 10.5f, Ui.SUB, false);
        text2.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text2.setPadding(0, Ui.dp(this, 4.0f), 0, 0);
        col.addView(text2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        card.addView(row);
        return card;
    }

    private void actFooter(LinearLayout linearLayout, boolean z) {
        LinearLayout row = Ui.row(this);
        if (z) {
            row.addView(actLink("返回选择", Ui.ACCENT, new Runnable() { // from class: com.keyflow.MainActivity.36
                @Override // java.lang.Runnable
                public void run() {
                    MainActivity.this.activeFlow = "";
                    MainActivity.access$5308(MainActivity.this);
                    MainActivity.this.dismissActDialog();
                    MainActivity.this.showActivationDialog();
                }
            }), new LinearLayout.LayoutParams(0, -2, 1.0f));
        }
        row.addView(actLink("取消", Ui.SUB, new Runnable() { // from class: com.keyflow.MainActivity.37
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.activeFlow = "";
                MainActivity.access$5308(MainActivity.this);
                MainActivity.this.dismissActDialog();
            }
        }), new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayout.addView(row, actLp(10, 0));
    }

    private void addActButton(LinearLayout linearLayout, TextView textView, int i) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48.0f));
        layoutParams.topMargin = Ui.dp(this, i);
        linearLayout.addView(textView, layoutParams);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showActivationDialog() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("选择激活方式"));
        actCard.addView(actSub("两种方式任选其一即可；Shizuku 为可选高级路径，不开也能使用基础映射功能。"), actLp(6, 14));
        boolean a11yOn = a11yOn();
        boolean z = a11yOn && Cfg.actShizuku(this);
        actCard.addView(actOption(8, "无障碍激活", "基础方案 · 无需额外安装", "跳转到系统无障碍设置，手动开启键流的无障碍服务。", a11yOn && !Cfg.actShizuku(this), new Runnable() { // from class: com.keyflow.MainActivity.38
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.startA11yFlow();
            }
        }));
        actGap(actCard, 10);
        actCard.addView(actOption(12, "Shizuku 激活", "高级方案 · 需安装 Shizuku 应用", "用 Shizuku 自动开启无障碍服务；需要先安装并启动 Shizuku。", z, new Runnable() { // from class: com.keyflow.MainActivity.39
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.startShizukuFlow();
            }
        }));
        actCard.addView(actLink("取消", Ui.SUB, new Runnable() { // from class: com.keyflow.MainActivity.40
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.activeFlow = "";
                MainActivity.access$5308(MainActivity.this);
                MainActivity.this.dismissActDialog();
            }
        }), actLp(10, 0));
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void markActivated(String str, String str2, String str3) {
        this.activeFlow = "";
        this.visitedShizukuApp = false;
        Cfg.setString(this, "act_mode", str);
        if (MapService.I != null) {
            MapService.I.onActivationChanged();
        }
        render();
        showActivationSuccess(str2, str3);
    }

    private void showActivationSuccess(String str, String str2) {
        LinearLayout actCard = actCard();
        View view = new View(this);
        view.setBackground(Ui.round(Ui.GREEN, 26.0f, this, 0, 0.0f));
        View frameWrap = new FrameWrap(this, view, new Ico(this, 3).color(-1));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 52.0f), Ui.dp(this, 52.0f));
        layoutParams.gravity = 1;
        layoutParams.bottomMargin = Ui.dp(this, 10.0f);
        actCard.addView(frameWrap, layoutParams);
        TextView actTitle = actTitle(str);
        actTitle.setGravity(17);
        actCard.addView(actTitle);
        TextView actSub = actSub(str2);
        actSub.setGravity(17);
        actCard.addView(actSub, actLp(6, 0));
        TextView button = Ui.button(this, "完成", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.41
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
            }
        });
        addActButton(actCard, button, 16);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startA11yFlow() {
        this.activeFlow = Cfg.ACT_A11Y;
        this.visitedShizukuApp = false;
        this.flowSeq++;
        dismissActDialog();
        if (a11yOn()) {
            markActivated(Cfg.ACT_A11Y, "无障碍激活已就绪", "键流的无障碍服务已开启，按键映射可以用了。");
        } else {
            showA11yGuide();
        }
    }

    private boolean openA11ySettings() {
        try {
            startActivity(new Intent("android.settings.ACCESSIBILITY_SETTINGS"));
            Notif.toast(this, "在列表里找到「键流」并打开");
            return true;
        } catch (Throwable th) {
            Notif.toast(this, "打不开系统无障碍设置");
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openA11ySettingsFlow() {
        dismissActDialog();
        this.awaitingA11y = true;
        if (!openA11ySettings()) {
            this.awaitingA11y = false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openAppDetails() {
        this.awaitingA11y = true;
        try {
            startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + getPackageName())));
        } catch (Throwable th) {
            this.awaitingA11y = false;
            Notif.toast(this, "打不开应用信息页");
        }
    }

    private void showA11yGuide() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("无障碍激活"));
        actCard.addView(actSub("无障碍激活需要开启本应用的无障碍服务。开启后键流才能拦截按键并注入触摸。"), actLp(6, 10));
        TextView actSub = actSub("下一步：点「去开启无障碍」，在系统列表里找到「键流」并打开开关。部分厂商路径是 设置 → 更多设置 → 无障碍。");
        actSub.setTextColor(Ui.AMBER);
        actCard.addView(actSub, actLp(0, 0));
        TextView button = Ui.button(this, "去开启无障碍", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.42
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openA11ySettingsFlow();
            }
        });
        addActButton(actCard, button, 14);
        TextView button2 = Ui.button(this, "查看图文说明", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.43
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.showA11yStepsDialog();
            }
        });
        addActButton(actCard, button2, 10);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showA11yStepsDialog() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("图文说明"));
        actCard.addView(actSub("1. 打开系统「设置」→「无障碍」。\n   不同厂商可能叫「辅助功能」「更多设置 → 无障碍」。\n2. 在「已下载的应用 / 已安装的服务」里找到「键流」。\n3. 打开键流右侧的开关，按系统提示确认。\n4. 返回键流，这里会自动重新检测状态。\n\n如果开关是灰的或一开就关，可能是 Android 13+ 的「受限设置」拦截了侧载应用。"), actLp(8, 0));
        TextView button = Ui.button(this, "去开启无障碍", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.44
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openA11ySettingsFlow();
            }
        });
        addActButton(actCard, button, 14);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    private void onA11ySettingsReturn() {
        render();
        if (a11yOn()) {
            markActivated(Cfg.ACT_A11Y, "无障碍激活已就绪", "键流的无障碍服务已开启，按键映射可以用了。");
            return;
        }
        int versionCode = versionCode();
        if (isLikelyRestricted() && Cfg.sp(this).getInt("restricted_tip_vc", -1) != versionCode) {
            Cfg.setInt(this, "restricted_tip_vc", versionCode);
            showRestrictedSettingsDialog();
        } else {
            showA11yNotEnabledDialog();
        }
    }

    private void showA11yNotEnabledDialog() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("无障碍还没开启"));
        actCard.addView(actSub("从系统设置返回后，检测到键流的无障碍服务仍未启用。可能还没在列表里打开「键流」，或者系统拦截了「受限设置」。"), actLp(6, 10));
        TextView button = Ui.button(this, "去开启无障碍", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.45
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openA11ySettingsFlow();
            }
        });
        addActButton(actCard, button, 6);
        TextView button2 = Ui.button(this, "去应用信息", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.46
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.openAppDetails();
            }
        });
        addActButton(actCard, button2, 10);
        TextView button3 = Ui.button(this, "改用 Shizuku 激活", false, REQ_APP_PICK);
        actTap(button3, new Runnable() { // from class: com.keyflow.MainActivity.47
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.startShizukuFlow();
            }
        });
        addActButton(actCard, button3, 10);
        actCard.addView(actLink("查看受限设置说明", Ui.ACCENT, new Runnable() { // from class: com.keyflow.MainActivity.48
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.showRestrictedSettingsDialog();
            }
        }), actLp(8, 0));
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showRestrictedSettingsDialog() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("可能是「受限设置」"));
        actCard.addView(actSub("Android 13+ 会限制从浏览器或文件管理安装的应用开启无障碍。\n\n可以这样处理：\n1. 打开键流的「应用信息」→ 右上角 ⋮ →「允许受限制的设置」，再回来开启无障碍；\n2. 或者改用 Shizuku 激活，让 Shizuku 帮你完成开启。\n\n如果应用信息里没有「允许受限制的设置」，通常说明不是这个限制。"), actLp(6, 10));
        TextView button = Ui.button(this, "去应用信息", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.49
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.openAppDetails();
            }
        });
        addActButton(actCard, button, 4);
        TextView button2 = Ui.button(this, "改用 Shizuku 激活", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.50
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.startShizukuFlow();
            }
        });
        addActButton(actCard, button2, 10);
        actCard.addView(actLink("查看详细说明", Ui.ACCENT, new Runnable() { // from class: com.keyflow.MainActivity.51
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.showRestrictedHelpDialog();
            }
        }), actLp(8, 0));
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showRestrictedHelpDialog() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("受限设置说明"));
        actCard.addView(actSub("原因：Android 13 起，系统会阻止「未经过应用商店安装」的应用被授予无障碍权限，即使你在无障碍列表里也能看到它。\n\n手动解除：\n1. 长按键流图标 →「应用信息」（或 设置 → 应用 → 键流）。\n2. 点右上角 ⋮，选择「允许受限制的设置」。\n3. 回到无障碍设置，再次打开键流。\n\n如果仍然不行，可以用 Shizuku 激活：授权后键流会通过 shell 权限写入系统设置。"), actLp(6, 0));
        TextView button = Ui.button(this, "去应用信息", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.52
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.openAppDetails();
            }
        });
        addActButton(actCard, button, 14);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startShizukuFlow() {
        this.activeFlow = Cfg.ACT_SHIZUKU;
        this.flowSeq++;
        dismissActDialog();
        continueShizukuFlow();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void continueShizukuFlow() {
        if (this.shizukuBusy || this.shizukuRequesting) {
            return;
        }
        ShizukuActivation.State state = ShizukuActivation.state(this);
        if (state == ShizukuActivation.State.READY) {
            if (a11yOn()) {
                markActivated(Cfg.ACT_SHIZUKU, "Shizuku 激活已就绪", "Shizuku 授权已通过，已切换到 Shizuku 输入注入。");
                return;
            } else {
                runShizukuEnable(true);
                return;
            }
        }
        if (state == ShizukuActivation.State.NOT_INSTALLED) {
            showShizukuInstallGuide();
            return;
        }
        if (state == ShizukuActivation.State.NOT_RUNNING) {
            showShizukuStartGuide();
        } else if (state == ShizukuActivation.State.VERSION_TOO_LOW) {
            showShizukuVersionGuide();
        } else {
            requestShizukuPermission();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void launchShizukuApp() {
        dismissActDialog();
        this.visitedShizukuApp = true;
        this.awaitingShizuku = true;
        if (!ShizukuActivation.openShizuku(this)) {
            this.visitedShizukuApp = false;
            this.awaitingShizuku = false;
            Notif.toast(this, "打不开 Shizuku 应用，请确认已安装");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void launchShizukuDownload() {
        dismissActDialog();
        this.awaitingShizuku = true;
        if (!ShizukuActivation.openDownload(this)) {
            this.awaitingShizuku = false;
            Notif.toast(this, "打不开下载页");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void launchShizukuHelp() {
        dismissActDialog();
        this.awaitingShizuku = true;
        try {
            startActivity(new Intent("android.intent.action.VIEW", Uri.parse("https://shizuku.rikka.app/guide/setup/")));
        } catch (Throwable th) {
            this.awaitingShizuku = false;
            Notif.toast(this, "打不开 Shizuku 教程");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showShizukuInstallGuide() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("需要安装 Shizuku"));
        actCard.addView(actSub("Shizuku 是一个独立的 Android 应用，用于在不 root 的情况下提供 ADB 级权限。安装并启动后，回到键流继续。"), actLp(6, 10));
        TextView button = Ui.button(this, "去下载 Shizuku", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.53
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuDownload();
            }
        });
        addActButton(actCard, button, 4);
        TextView button2 = Ui.button(this, "查看安装/启动教程", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.54
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuHelp();
            }
        });
        addActButton(actCard, button2, 10);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showShizukuStartGuide() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("Shizuku 服务尚未启动"));
        actCard.addView(actSub("请先启动 Shizuku 服务。Android 11+ 可以在 Shizuku 里用无线调试启动；也可以连接电脑用 ADB 启动。启动后回到键流，会自动重新检查。"), actLp(6, 10));
        TextView button = Ui.button(this, "打开 Shizuku 应用", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.55
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuApp();
            }
        });
        addActButton(actCard, button, 4);
        TextView button2 = Ui.button(this, "查看启动方法", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.56
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuHelp();
            }
        });
        addActButton(actCard, button2, 10);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showShizukuVersionGuide() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("Shizuku 版本过低"));
        actCard.addView(actSub("当前 Shizuku 版本低于 11，请更新到 Shizuku 11 或以上后再试。更新后回到键流会自动重新检查。"), actLp(6, 10));
        TextView button = Ui.button(this, "去更新 Shizuku", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.57
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuDownload();
            }
        });
        addActButton(actCard, button, 4);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    private void showShizukuPermissionGuide() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("请求 Shizuku 授权"));
        actCard.addView(actSub("Shizuku 已安装并已启动。下一步会弹出 Shizuku 授权框，请选择「始终允许」；授权后键流会自动开启无障碍服务。"), actLp(6, 10));
        TextView button = Ui.button(this, "请求授权", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.58
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.requestShizukuPermission();
            }
        });
        addActButton(actCard, button, 4);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void requestShizukuPermission() {
        if (this.shizukuRequesting) {
            return;
        }
        try {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                showShizukuDeniedPermanent();
                return;
            }
            this.shizukuRequesting = true;
            Shizuku.requestPermission(45);
            Notif.toast(this, "请在 Shizuku 弹窗里选择「始终允许」");
        } catch (Throwable th) {
            this.shizukuRequesting = false;
            Diag.add("Shizuku 请求授权失败: " + th);
            showShizukuActivationError("请求 Shizuku 授权失败：" + th.getClass().getSimpleName());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void handleShizukuDenied() {
        boolean z;
        if (ShizukuActivation.state(this) == ShizukuActivation.State.NOT_RUNNING) {
            showShizukuStartGuide();
            return;
        }
        try {
            z = Shizuku.shouldShowRequestPermissionRationale();
        } catch (Throwable th) {
            z = false;
        }
        if (!z) {
            showShizukuDeniedRetry();
        } else {
            showShizukuDeniedPermanent();
        }
    }

    private void showShizukuDeniedRetry() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("未获得 Shizuku 授权"));
        actCard.addView(actSub("需要授权后才能用 Shizuku 激活。可以重新请求授权；如果系统不再弹窗，请到 Shizuku 应用内手动开启。"), actLp(6, 10));
        TextView button = Ui.button(this, "重新请求授权", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.59
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.requestShizukuPermission();
            }
        });
        addActButton(actCard, button, 4);
        TextView button2 = Ui.button(this, "打开 Shizuku 应用", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.60
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuApp();
            }
        });
        addActButton(actCard, button2, 10);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    private void showShizukuDeniedPermanent() {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("Shizuku 授权已被永久拒绝"));
        actCard.addView(actSub("请打开 Shizuku 应用，在「应用管理」里找到键流并允许。如果列表里没有键流，请彻底停止并重新启动 Shizuku 服务后再看。"), actLp(6, 10));
        TextView button = Ui.button(this, "打开 Shizuku 应用", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.61
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuApp();
            }
        });
        addActButton(actCard, button, 4);
        TextView button2 = Ui.button(this, "重新检查授权", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.62
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.continueShizukuFlow();
            }
        });
        addActButton(actCard, button2, 10);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void runShizukuEnable(boolean z) {
        if (this.shizukuBusy) {
            return;
        }
        if (a11yOn()) {
            markActivated(Cfg.ACT_SHIZUKU, "Shizuku 激活已就绪", "Shizuku 授权已通过，已切换到 Shizuku 输入注入。");
            return;
        }
        this.shizukuBusy = true;
        int i = this.flowSeq;
        if (z) {
            Notif.toast(this, "Shizuku 已授权，正在开启无障碍服务…");
        }
        Thread thread = new Thread(new AnonymousClass63(i, getApplicationContext()), "kf-shizuku");
        thread.setDaemon(true);
        thread.start();
    }

    /* renamed from: com.keyflow.MainActivity$63, reason: invalid class name */
    class AnonymousClass63 implements Runnable {
        final /* synthetic */ Context val$app;
        final /* synthetic */ int val$seq;

        AnonymousClass63(int i, Context context) {
            this.val$seq = i;
            this.val$app = context;
        }

        @Override // java.lang.Runnable
        public void run() {
            String strResult;
            try {
                Thread.sleep(600L);
            } catch (InterruptedException e) {
            }
            if (this.val$seq != MainActivity.this.flowSeq) {
                MainActivity.this.finishShizukuBusy();
                return;
            }
            boolean z = false;
            int i = 0;
            while (true) {
                if (i >= 8) {
                    strResult = null;
                    break;
                }
                ShizukuActivation.State state = ShizukuActivation.state(this.val$app);
                if (state == ShizukuActivation.State.READY) {
                    strResult = ShizukuActivation.enableAccessibility(this.val$app);
                    z = true;
                    break;
                } else {
                    if (state == ShizukuActivation.State.NOT_INSTALLED) {
                        strResult = "Shizuku 未安装";
                        break;
                    }
                    if (state == ShizukuActivation.State.NOT_RUNNING) {
                        strResult = "Shizuku 服务未启动";
                        break;
                    } else if (state == ShizukuActivation.State.VERSION_TOO_LOW) {
                        strResult = "Shizuku 版本过低";
                        break;
                    } else {
                        try {
                            Thread.sleep(250L);
                        } catch (InterruptedException e2) {
                        }
                        i++;
                    }
                }
            }
            if (!z && strResult == null) {
                strResult = "等待 Shizuku 授权生效超时";
            }
            final String str = strResult;
            MainActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.MainActivity.63.1
                @Override // java.lang.Runnable
                public void run() {
                    if (AnonymousClass63.this.val$seq != MainActivity.this.flowSeq) {
                        MainActivity.this.finishShizukuBusy();
                        return;
                    }
                    if (str != null) {
                        MainActivity.this.shizukuBusy = false;
                        Diag.add("Shizuku 激活失败: " + str);
                        MainActivity.this.showShizukuActivationError(str);
                        MainActivity.this.render();
                        return;
                    }
                    if (MainActivity.this.content != null) {
                        MainActivity.this.content.postDelayed(new Runnable() { // from class: com.keyflow.MainActivity.63.1.1
                            @Override // java.lang.Runnable
                            public void run() {
                                if (AnonymousClass63.this.val$seq != MainActivity.this.flowSeq) {
                                    MainActivity.this.finishShizukuBusy();
                                    return;
                                }
                                MainActivity.this.shizukuBusy = false;
                                MainActivity.this.render();
                                if (MainActivity.this.a11yOn()) {
                                    Diag.add("Shizuku 激活成功");
                                    MainActivity.this.markActivated(Cfg.ACT_SHIZUKU, "Shizuku 激活已就绪", "已通过 Shizuku 开启无障碍服务，并切换到 Shizuku 输入注入。");
                                } else {
                                    Diag.add("Shizuku 命令已执行但无障碍未启用");
                                    MainActivity.this.showShizukuActivationError("命令已执行，但系统还没有启用无障碍服务。");
                                }
                            }
                        }, 700L);
                    }
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void finishShizukuBusy() {
        runOnUiThread(new Runnable() { // from class: com.keyflow.MainActivity.64
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.shizukuBusy = false;
                MainActivity.this.render();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showShizukuActivationError(String str) {
        LinearLayout actCard = actCard();
        actCard.addView(actTitle("Shizuku 激活没有完成"));
        actCard.addView(actSub("发生了什么：" + str + "\n\n你可以：\n• 重试，并确认 Shizuku 服务正在运行、键流已授权；\n• 打开 Shizuku 应用检查服务状态；\n• 改用无障碍激活。"), actLp(6, 10));
        TextView button = Ui.button(this, "重试", true, 48);
        actTap(button, new Runnable() { // from class: com.keyflow.MainActivity.65
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.dismissActDialog();
                MainActivity.this.continueShizukuFlow();
            }
        });
        addActButton(actCard, button, 4);
        TextView button2 = Ui.button(this, "打开 Shizuku 应用", false, REQ_APP_PICK);
        actTap(button2, new Runnable() { // from class: com.keyflow.MainActivity.66
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.launchShizukuApp();
            }
        });
        addActButton(actCard, button2, 10);
        TextView button3 = Ui.button(this, "改用无障碍激活", false, REQ_APP_PICK);
        actTap(button3, new Runnable() { // from class: com.keyflow.MainActivity.67
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.startA11yFlow();
            }
        });
        addActButton(actCard, button3, 10);
        actFooter(actCard, true);
        showActDialog(actCard);
    }

    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable th) {
            return 0;
        }
    }

    private boolean isLikelyRestricted() {
        String installerPackageName;
        if (Build.VERSION.SDK_INT < 33) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                installerPackageName = getPackageManager().getInstallSourceInfo(getPackageName()).getInstallingPackageName();
            } else {
                installerPackageName = getPackageManager().getInstallerPackageName(getPackageName());
            }
            if (installerPackageName == null) {
                return true;
            }
            String lowerCase = installerPackageName.toLowerCase();
            if (lowerCase.contains("vending") || lowerCase.contains("samsung") || lowerCase.contains("miui") || lowerCase.contains("huawei") || lowerCase.contains("oppo")) {
                return false;
            }
            return !lowerCase.contains("vivo");
        } catch (Throwable th) {
            return false;
        }
    }

    private View permsCard(boolean z, boolean z2, boolean z3) {
        LinearLayout card = Ui.card(this);
        card.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 12.0f);
        card.setLayoutParams(layoutParams);
        final Accordion[] accordionArr = new Accordion[1];
        Accordion accordion = new Accordion(this, this.pageScroll, "激活方式", "", injectItems(), a11yOn() ? Cfg.injectMode(this) : -1, new Accordion.OnPick() { // from class: com.keyflow.MainActivity.68
            @Override // com.keyflow.Accordion.OnPick
            public String onPick(int i) {
                Cfg.setInjectMode(MainActivity.this, i);
                MapService.refreshInjectorBackend();
                if (i == 0) {
                    if (!MainActivity.this.a11yOn()) {
                        MainActivity.this.startShizukuFlow();
                    } else {
                        Notif.toast(MainActivity.this, "已切换：" + MapService.backendName());
                    }
                } else if (!MainActivity.this.a11yOn()) {
                    MainActivity.this.startA11yFlow();
                } else {
                    Notif.toast(MainActivity.this, "已切换：" + MapService.backendName());
                }
                MainActivity.this.paintActPill(accordionArr[0]);
                if (MainActivity.this.a11yOn() && accordionArr[0] != null) {
                    accordionArr[0].setItems(MainActivity.this.injectItems());
                    accordionArr[0].setSelected(i);
                    return null;
                }
                return null;
            }
        });
        accordionArr[0] = accordion;
        accordion.setSelectOnPick(false);
        accordion.setRowsAsCards(true);
        accordion.setHeadIcon(8, -10791466);
        paintActPill(accordion);
        card.addView(accordion.view());
        card.addView(divider());
        card.addView(permRow(1, "悬浮窗", z2 ? "已授权" : "未授权", z2, new View.OnClickListener() { // from class: com.keyflow.MainActivity.69
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                try {
                    MainActivity.this.startActivity(Notif.overlayPermissionIntent(MainActivity.this));
                } catch (Throwable th) {
                    Notif.toast(MainActivity.this, "打不开授权页");
                }
            }
        }));
        card.addView(divider());
        card.addView(permRow(7, "通知", z3 ? "常驻通知" : "未开启", z3, new View.OnClickListener() { // from class: com.keyflow.MainActivity.70
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (Build.VERSION.SDK_INT >= 33 && !MainActivity.this.notifOn()) {
                    MainActivity.this.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, MainActivity.REQ_NOTIF);
                    return;
                }
                try {
                    MainActivity.this.startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", MainActivity.this.getPackageName()));
                } catch (Throwable th) {
                    Notif.guideA11y(MainActivity.this);
                }
            }
        }));
        return card;
    }

    private View permRow(int i, String str, String str2, boolean z, View.OnClickListener onClickListener) {
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        float f = 16.0f;
        row.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f));
        Ico color = new Ico(this, i).color(-10791466);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setGravity(17);
        linearLayout.setBackground(Ui.round(Ui.LAV, 11.0f, this, 0, 0.0f));
        linearLayout.addView(color, new LinearLayout.LayoutParams(Ui.dp(this, 19.0f), Ui.dp(this, 19.0f)));
        row.addView(linearLayout, new LinearLayout.LayoutParams(Ui.dp(this, 36.0f), Ui.dp(this, 36.0f)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 6.0f), 0);
        if (str2 != null && str2.length() > 0) {
            f = 13.5f;
        }
        col.addView(Ui.text(this, str, f, Ui.INK, true));
        if (str2 != null && str2.length() > 0) {
            TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
            text.setPadding(0, Ui.dp(this, 1.0f), 0, 0);
            col.addView(text);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(Ui.pill(this, z ? "就绪" : "去开启", z ? Ui.GREEN : Ui.AMBER, z ? Ui.GREEN_BG : Ui.AMBER_BG));
        View color2 = new Ico(this, 4).color(-3948330);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f));
        layoutParams.leftMargin = Ui.dp(this, 6.0f);
        row.addView(color2, layoutParams);
        row.setOnClickListener(onClickListener);
        return row;
    }

    private View restrictedHint() {
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.round(-1814, 16.0f, this, -991300, 1.0f));
        card.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 11.0f), Ui.dp(this, 14.0f), Ui.dp(this, 11.0f));
        TextView text = Ui.text(this, "无障碍开关打不开？", 12.5f, -8758766, true);
        TextView text2 = Ui.text(this, "Android 13+ 可能会拦侧载应用的「受限设置」。点这里看解除方法，也可以用 Shizuku 激活。", 10.5f, -7706081, false);
        text2.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text2.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        card.addView(text);
        card.addView(text2);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.71
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.showRestrictedSettingsDialog();
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        card.setLayoutParams(layoutParams);
        return card;
    }

    private View divider() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        View view = new View(this);
        view.setBackgroundColor(Ui.dark ? 788529151 : -3417876);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1.0f)));
        layoutParams.leftMargin = Ui.dp(this, 16.0f);
        layoutParams.rightMargin = Ui.dp(this, 16.0f);
        layoutParams.topMargin = Ui.dp(this, 3.0f);
        layoutParams.bottomMargin = Ui.dp(this, 3.0f);
        linearLayout.addView(view, layoutParams);
        linearLayout.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return linearLayout;
    }

    private View overlayQuickCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        boolean z = false;
        row.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
        row.addView(new BubbleDot(this, 46), new LinearLayout.LayoutParams(Ui.dp(this, 46.0f), Ui.dp(this, 46.0f)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 8.0f), 0);
        TextView text = Ui.text(this, "悬浮定位球", 14.5f, Ui.INK, true);
        TextView text2 = Ui.text(this, "跨应用定位", 10.5f, Ui.SUB, false);
        text2.setPadding(0, Ui.dp(this, 1.0f), 0, 0);
        col.addView(text);
        col.addView(text2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r2 = new Switch(this);
        Ui.tintSwitch(r2);
        if (Cfg.overlayOn(this) && Settings.canDrawOverlays(this)) {
            z = true;
        }
        r2.setChecked(z);
        r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.MainActivity.72
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z2) {
                if (z2) {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        compoundButton.setChecked(false);
                        Notif.toast(MainActivity.this, "先给悬浮窗权限");
                        try {
                            MainActivity.this.startActivity(Notif.overlayPermissionIntent(MainActivity.this));
                            return;
                        } catch (Throwable th) {
                            return;
                        }
                    }
                    OverlayService.start(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", true);
                } else {
                    OverlayService.stop(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", false);
                }
                MainActivity.this.content.postDelayed(new Runnable() { // from class: com.keyflow.MainActivity.72.1
                    @Override // java.lang.Runnable
                    public void run() {
                        MainActivity.this.render();
                    }
                }, MainActivity.THEME_MS);
            }
        });
        row.addView(r2);
        card.addView(row);
        return card;
    }

    private View mapCard(final MapItem mapItem) {
        View keyBadge;
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 8.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this);
        boolean z = mapItem.kind == 1;
        if (z) {
            keyBadge = Ui.keyBadge(this, "摇", Ui.ACCENT, REQ_APP_PICK, 16.0f);
        } else {
            keyBadge = Ui.keyBadge(this, mapItem.title(), modeColor(mapItem.mode), REQ_APP_PICK, mapItem.title().length() > 3 ? 12.0f : 16.0f);
        }
        row.addView(keyBadge);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 6.0f), 0);
        View text = Ui.text(this, z ? "触摸摇杆" : mapItem.title(), 15.0f, Ui.INK, true);
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 3.0f), 0, 0);
        if (z) {
            row2.addView(Ui.pill(this, "滑动", -12619808, -1380865));
        } else {
            row2.addView(Ui.pill(this, Keys.modeName(mapItem.mode), mapItem.mode != 1 ? mapItem.mode == 0 ? -15368131 : -6200825 : -12619808, mapItem.mode == 1 ? -1380865 : mapItem.mode == 0 ? Ui.GREEN_BG : Ui.AMBER_BG));
        }
        TextView text2 = Ui.text(this, "  " + (z ? new StringBuilder().append("半径 ").append(mapItem.radius).append(" · ") : new StringBuilder().append(mapItem.dir > 0 ? "方向·" + dirName(mapItem.dir) + " · " : "")).append(mapItem.positioned() ? mapItem.x + ", " + mapItem.y : "未定位").toString() + " · " + targetText(mapItem), 10.0f, mapItem.positioned() ? Ui.SUB : Ui.AMBER, false);
        text2.setSingleLine(true);
        row2.addView(text2);
        col.addView(text);
        col.addView(row2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 15.0f), Ui.dp(this, 15.0f)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.73
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Zoom.startForResult(MainActivity.this, view, new Intent(MainActivity.this, (Class<?>) EditActivity.class).putExtra("id", mapItem.id), MainActivity.REQ_EDIT);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() { // from class: com.keyflow.MainActivity.74
            @Override // android.view.View.OnLongClickListener
            public boolean onLongClick(View view) {
                MainActivity.this.askDelete(mapItem);
                return true;
            }
        });
        return card;
    }

    private String targetText(MapItem mapItem) {
        if (mapItem.pkgCount() == 0) {
            return "全部应用";
        }
        String appLabel = appLabel(mapItem.pkgs.split(",")[0].trim());
        return mapItem.pkgCount() > 1 ? appLabel + " 等 " + mapItem.pkgCount() + " 个" : appLabel;
    }

    private int modeColor(int i) {
        if (i == 0) {
            return Ui.GREEN;
        }
        if (i == 2) {
            return -680437;
        }
        return Ui.ACCENT;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void askDelete(final MapItem mapItem) {
        KfDialog.message(this, false, "删除「" + mapItem.title() + "」？", "删除后这个按键就不会再映射了。", "删除", new KfDialog.Action() { // from class: com.keyflow.MainActivity.75
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                Cfg.remove(MainActivity.this, mapItem.id);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                MainActivity.this.render();
            }
        }, "取消", null);
    }

    private void pageOverlay() {
        pagePad(900);
        header(this.content, "悬浮窗");
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(new BubbleDot(this, 62), new LinearLayout.LayoutParams(Ui.dp(this, 62.0f), Ui.dp(this, 62.0f)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 14.0f), 0, 0, 0);
        TextView text = Ui.text(this, "悬浮定位球", 17.0f, Ui.INK, true);
        TextView text2 = Ui.text(this, "跨应用定位", 10.5f, Ui.SUB, false);
        text2.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text);
        col.addView(text2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(row);
        Switch r2 = new Switch(this);
        Ui.tintSwitch(r2);
        r2.setChecked(Cfg.overlayOn(this) && OverlayService.I != null);
        row.addView(r2, new LinearLayout.LayoutParams(-2, -2));
        r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.MainActivity.76
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                if (z) {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        compoundButton.setChecked(false);
                        Notif.toast(MainActivity.this, "先给悬浮窗权限");
                        try {
                            MainActivity.this.startActivity(Notif.overlayPermissionIntent(MainActivity.this));
                            return;
                        } catch (Throwable th) {
                            return;
                        }
                    }
                    OverlayService.start(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", true);
                } else {
                    OverlayService.stop(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", false);
                }
                MainActivity.this.content.removeCallbacks(MainActivity.this.ovRefresh);
                MainActivity.this.content.postDelayed(MainActivity.this.ovRefresh, MainActivity.THEME_MS);
            }
        });
        this.content.addView(card);
        this.content.addView(Ui.section(this, "显示"));
        LinearLayout card2 = Ui.card(this);
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 11.0f), 0, Ui.dp(this, 11.0f));
        LinearLayout col2 = Ui.col(this);
        col2.addView(Ui.text(this, "游戏进入前台时自动开启", 14.0f, Ui.INK, true));
        row2.addView(col2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r4 = new Switch(this);
        Ui.tintSwitch(r4);
        r4.setChecked(Cfg.autoFgOverlay(this));
        r4.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.MainActivity.77
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(MainActivity.this, "auto_fg_overlay", z);
            }
        });
        row2.addView(r4);
        card2.addView(row2);
        card2.addView(divider());
        Switch r1 = new Switch(this);
        LinearLayout row3 = Ui.row(this);
        row3.setPadding(0, Ui.dp(this, 11.0f), 0, Ui.dp(this, 11.0f));
        LinearLayout col3 = Ui.col(this);
        col3.addView(Ui.text(this, "定位后自动隐藏键位点", 13.5f, Ui.INK, true));
        row3.addView(col3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Ui.tintSwitch(r1);
        r1.setChecked(Cfg.autoHideMarkers(this));
        r1.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.MainActivity.78
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(MainActivity.this, "auto_hide", z);
                Cfg.setBool(MainActivity.this, "markers", !z);
                Cfg.setBool(MainActivity.this, "marker_lock", !z);
                if (OverlayService.I != null) {
                    OverlayService.I.refreshMarkers();
                }
            }
        });
        row3.addView(r1);
        card2.addView(row3);
        card2.addView(divider());
        LinearLayout row4 = Ui.row(this);
        row4.setPadding(0, Ui.dp(this, 11.0f), 0, Ui.dp(this, 11.0f));
        LinearLayout col4 = Ui.col(this);
        col4.addView(Ui.text(this, "闲置自动降低透明度", 13.5f, Ui.INK, true));
        row4.addView(col4, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row4.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        row4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.79
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Zoom.start(MainActivity.this, view, new Intent(MainActivity.this, (Class<?>) IdleDimActivity.class));
            }
        });
        card2.addView(row4);
        this.content.addView(card2);
        this.content.addView(Ui.section(this, "怎么用"));
        LinearLayout card3 = Ui.card(this);
        card3.addView(stepRow("1", "打开目标游戏", "键流退到后台也没关系"));
        card3.addView(stepRow("2", "点一下悬浮球", "选中一个键位，或新增键位"));
        card3.addView(stepRow("3", "拖动准星对准按钮", "可点 ← ↑ ↓ → 做 1 像素微调"));
        card3.addView(stepRow("4", "保存位置", "以后按这个键就是按那个位置"));
        this.content.addView(card3);
    }

    private String idleDimSub() {
        return !Cfg.idleDimOn(this) ? "已关闭 · 悬浮球一直不透明" : "闲置 " + Cfg.idleDimSec(this) + " 秒后变淡到 " + Cfg.idleDimAlpha(this) + "% · 点这里调";
    }

    private View offsetCard() {
        LinearLayout card = Ui.card(this);
        card.addView(offsetRow("X 偏移", true));
        card.addView(divider());
        card.addView(offsetRow("Y 偏移", false));
        TextView text = Ui.text(this, "重置为 0", 11.0f, Ui.ACCENT, true);
        text.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.80
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Cfg.setInt(MainActivity.this, "off_x", 0);
                Cfg.setInt(MainActivity.this, "off_y", 0);
                MainActivity.this.render();
            }
        });
        card.addView(text);
        return card;
    }

    private View offsetRow(String str, final boolean z) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6.0f), 0, Ui.dp(this, 6.0f));
        row.addView(Ui.text(this, str, 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = Ui.text(this, (z ? Cfg.offsetX(this) : Cfg.offsetY(this)) + " px", 13.0f, Ui.SUB, true);
        text.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f), 0);
        TextView roundBtn = roundBtn("−");
        TextView roundBtn2 = roundBtn("＋");
        row.addView(roundBtn);
        row.addView(text);
        row.addView(roundBtn2);
        roundBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.81
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.bump(z, -1);
                MainActivity.this.render();
            }
        });
        roundBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.82
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.bump(z, 1);
                MainActivity.this.render();
            }
        });
        return row;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void bump(boolean z, int i) {
        String str = z ? "off_x" : "off_y";
        Cfg.setInt(this, str, Math.max(-120, Math.min(120, Cfg.sp(this).getInt(str, 0) + i)));
    }

    private TextView roundBtn(String str) {
        TextView text = Ui.text(this, str, 16.0f, Ui.ACCENT, true);
        text.setGravity(17);
        text.setBackground(Ui.round(Ui.LAV, 10.0f, this, 0, 0.0f));
        text.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34.0f), Ui.dp(this, 34.0f)));
        return text;
    }

    private View stepRow(String str, String str2, String str3) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6.0f), 0, Ui.dp(this, 6.0f));
        TextView text = Ui.text(this, str, 12.0f, Ui.ACCENT, true);
        text.setGravity(17);
        text.setBackground(Ui.round(-1380865, 12.0f, this, 0, 0.0f));
        row.addView(text, new LinearLayout.LayoutParams(Ui.dp(this, 26.0f), Ui.dp(this, 26.0f)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12.0f), 0, 0, 0);
        col.addView(Ui.text(this, str2, 13.0f, Ui.INK, true));
        TextView text2 = Ui.text(this, str3, 10.0f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 1.0f), 0, 0);
        col.addView(text2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        return row;
    }

    private void pageSettings() {
        int i;
        int i2;
        pagePad(900);
        header(this.content, "设置");
        this.content.addView(Ui.section(this, "外观"));
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 9.0f), 0, Ui.dp(this, 9.0f));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "主题色", 13.5f, Ui.INK, true));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        View view = new View(this);
        view.setBackground(Ui.round(Ui.ACCENT, 9.0f, this, 0, 0.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 18.0f), Ui.dp(this, 18.0f));
        layoutParams.rightMargin = Ui.dp(this, 8.0f);
        row.addView(view, layoutParams);
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.83
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                Zoom.start(MainActivity.this, view2, new Intent(MainActivity.this, (Class<?>) AccentActivity.class));
            }
        });
        card.addView(row);
        card.addView(divider());
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 9.0f), 0, Ui.dp(this, 9.0f));
        LinearLayout col2 = Ui.col(this);
        col2.addView(Ui.text(this, "背景粒子", 13.5f, Ui.INK, true));
        row2.addView(col2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        String str = ParticleView.enabled(this) ? "开" : "关";
        int i3 = ParticleView.enabled(this) ? -15368131 : Ui.FAINT;
        if (ParticleView.enabled(this)) {
            i = Ui.dark ? -15257569 : -1575189;
        } else {
            i = Ui.dark ? -14277074 : -921607;
        }
        TextView pill = Ui.pill(this, str, i3, i);
        pill.setTextSize(10.5f);
        pill.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 3.0f), Ui.dp(this, 8.0f), Ui.dp(this, 3.0f));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.rightMargin = Ui.dp(this, 8.0f);
        row2.addView(pill, layoutParams2);
        row2.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        row2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.84
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                Zoom.start(MainActivity.this, view2, new Intent(MainActivity.this, (Class<?>) ParticleActivity.class));
            }
        });
        card.addView(row2);
        this.content.addView(card);
        this.content.addView(Ui.section(this, "已配对的设备"));
        this.devCardHost = new FrameLayout(this);
        this.devCardHost.addView(pairedDevicesCard());
        this.content.addView(this.devCardHost);
        this.content.addView(Ui.section(this, "提醒"));
        LinearLayout card2 = Ui.card(this);
        LinearLayout row3 = Ui.row(this);
        LinearLayout col3 = Ui.col(this);
        col3.addView(Ui.text(this, "服务断开提醒", 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, "通知栏提醒", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col3.addView(text);
        row3.addView(col3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r2 = new Switch(this);
        Ui.tintSwitch(r2);
        r2.setChecked(Cfg.sp(this).getBoolean("svc_warn", true));
        r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.MainActivity.85
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(MainActivity.this, "svc_warn", z);
            }
        });
        row3.addView(r2);
        card2.addView(row3);
        this.content.addView(card2);
        this.content.addView(Ui.section(this, "更多"));
        LinearLayout card3 = Ui.card(this);
        card3.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
        card3.addView(moreRowR("检查更新", "v" + Updater.installed(this), new View.OnClickListener() { // from class: com.keyflow.MainActivity.86
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                Notif.toast(MainActivity.this, "正在检查…");
                Updater.check(MainActivity.this, new Updater.Cb() { // from class: com.keyflow.MainActivity.86.1
                    @Override // com.keyflow.Updater.Cb
                    public void onResult(Updater.Info info) {
                        if (info == null || info.tag == null || info.tag.length() == 0) {
                            Notif.toast(MainActivity.this, "检查失败，网络或 GitHub 不通");
                            return;
                        }
                        String installed = Updater.installed(MainActivity.this);
                        if (Updater.ver(info.tag) > Updater.ver(installed)) {
                            Updater.showDialog(MainActivity.this, info, installed);
                        } else {
                            Notif.toast(MainActivity.this, "已经是最新版 " + info.tag);
                        }
                    }
                });
            }
        }));
        card3.addView(divider());
        ArrayList arrayList = new ArrayList();
        int i4 = -1;
        if (releases == null) {
            arrayList.add(new Accordion.Item("正在取版本列表…", null));
            i2 = -1;
        } else {
            for (int i5 = 0; i5 < releases.size(); i5++) {
                Updater.Release release = releases.get(i5);
                boolean isCurrentRelease = isCurrentRelease(release.tag);
                if (isCurrentRelease) {
                    i4 = i5;
                }
                String str2 = release.tag;
                arrayList.add(isCurrentRelease ? Accordion.Item.row(str2, "当前") : Accordion.Item.row(str2));
            }
            i2 = i4;
        }
        this.logAcc = new Accordion(this, this.pageScroll, "更新日志", "", arrayList, i2, new Accordion.OnPick() { // from class: com.keyflow.MainActivity.87
            @Override // com.keyflow.Accordion.OnPick
            public String onPick(int i6) {
                if (MainActivity.releases == null || i6 < 0 || i6 >= MainActivity.releases.size()) {
                    return null;
                }
                MainActivity.this.showReleaseNote((Updater.Release) MainActivity.releases.get(i6));
                return null;
            }
        });
        this.logAcc.setAutoClose(false);
        this.logAcc.setColumns(2);
        this.logAcc.setOnOpen(new Runnable() { // from class: com.keyflow.MainActivity.88
            @Override // java.lang.Runnable
            public void run() {
                if (MainActivity.releases == null) {
                    MainActivity.this.loadReleases();
                }
            }
        });
        card3.addView(this.logAcc.view());
        card3.addView(divider());
        final ArrayList<Runnable> arrayList2 = new ArrayList<>();
        final Accordion[] accordionArr = new Accordion[1];
        Accordion accordion = new Accordion(this, this.pageScroll, "后台保活与前台识别", "", keepItems(arrayList2), -1, new Accordion.OnPick() { // from class: com.keyflow.MainActivity.89
            @Override // com.keyflow.Accordion.OnPick
            public String onPick(int i6) {
                Runnable runnable;
                if (i6 >= 0 && i6 < arrayList2.size() && (runnable = (Runnable) arrayList2.get(i6)) != null) {
                    runnable.run();
                }
                arrayList2.clear();
                accordionArr[0].setItems(MainActivity.this.keepItems(arrayList2));
                return null;
            }
        });
        accordionArr[0] = accordion;
        card3.addView(accordion.view());
        card3.addView(divider());
        card3.addView(moreRow("诊断", null, new View.OnClickListener() { // from class: com.keyflow.MainActivity.90
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                Zoom.start(MainActivity.this, view2, new Intent(MainActivity.this, (Class<?>) DiagActivity.class));
            }
        }));
        this.content.addView(card3);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean isCurrentRelease(String str) {
        if (str == null) {
            return false;
        }
        if (str.equalsIgnoreCase("v" + Updater.installed(this))) {
            return true;
        }
        return str.equalsIgnoreCase("v" + Updater.installed(this).replace("-mod", "") + "-mod");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public List<Accordion.Item> injectItems() {
        boolean a11yOn = a11yOn();
        int injectMode = Cfg.injectMode(this);
        ArrayList arrayList = new ArrayList();
        arrayList.add(Accordion.Item.tagged("Shizuku 激活", "按键不会冲突", (a11yOn && injectMode == 0) ? "当前" : null));
        arrayList.add(Accordion.Item.tagged("无障碍激活", "按键会冲突", (a11yOn && injectMode == 1) ? "当前" : null));
        return arrayList;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void paintActPill(Accordion accordion) {
        if (accordion == null) {
            return;
        }
        boolean a11yOn = a11yOn();
        accordion.setPillSummary(a11yOn ? "就绪" : "去开启", a11yOn ? Ui.GREEN : Ui.AMBER, a11yOn ? Ui.GREEN_BG : Ui.AMBER_BG);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public List<Accordion.Item> keepItems(ArrayList<Runnable> arrayList) {
        String str;
        ArrayList arrayList2 = new ArrayList();
        boolean batteryIgnoring = batteryIgnoring();
        arrayList2.add(Accordion.Item.toggle("电池优化", batteryIgnoring ? "已忽略电池优化" : "可能限制后台，点开设为无限制", batteryIgnoring));
        arrayList.add(new Runnable() { // from class: com.keyflow.MainActivity.91
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openBatterySettings();
            }
        });
        final boolean z = Cfg.sp(this).getBoolean("hide_recents", false);
        arrayList2.add(Accordion.Item.toggle("隐藏后台", z ? "已隐藏：系统后台/最近任务里看不到键流" : "点一下开启：最近任务里隐藏键流", z));
        arrayList.add(new Runnable() { // from class: com.keyflow.MainActivity.92
            @Override // java.lang.Runnable
            public void run() {
                Cfg.sp(MainActivity.this).edit().putBoolean("hide_recents", !z).apply();
                Life.applyHideRecents(MainActivity.this);
                Notif.toast(MainActivity.this, !z ? "已隐藏后台" : "已恢复显示");
            }
        });
        boolean usageAccess = FgAccess.usageAccess(this);
        arrayList2.add(Accordion.Item.toggle("使用情况访问", usageAccess ? "已开启（前台识别兜底）" : "未开启，点开去授权", usageAccess));
        arrayList.add(new Runnable() { // from class: com.keyflow.MainActivity.93
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openUsageAccessSettings();
            }
        });
        final boolean a11yOn = a11yOn();
        arrayList2.add(Accordion.Item.toggle("无障碍服务", a11yOn ? "已开启（窗口状态变化主通道）" : "未开启，按键映射无法工作", a11yOn));
        arrayList.add(new Runnable() { // from class: com.keyflow.MainActivity.94
            @Override // java.lang.Runnable
            public void run() {
                if (!a11yOn) {
                    Notif.guideA11y(MainActivity.this);
                } else {
                    Notif.toast(MainActivity.this, "无障碍已开启");
                }
            }
        });
        final ShizukuActivation.State state = ShizukuActivation.state(this);
        if (state == ShizukuActivation.State.READY) {
            str = "已授权（dumpsys window 高优先级可用）";
        } else if (state == ShizukuActivation.State.NO_PERMISSION) {
            str = "未授权，点一下申请";
        } else if (state == ShizukuActivation.State.NOT_RUNNING) {
            str = "Shizuku 服务未启动";
        } else {
            str = state == ShizukuActivation.State.NOT_INSTALLED ? "未安装（可选）" : "Shizuku 版本过低";
        }
        arrayList2.add(Accordion.Item.toggle("Shizuku 授权", str, state == ShizukuActivation.State.READY));
        arrayList.add(new Runnable() { // from class: com.keyflow.MainActivity.95
            @Override // java.lang.Runnable
            public void run() {
                if (state == ShizukuActivation.State.READY) {
                    Notif.toast(MainActivity.this, "Shizuku 已授权");
                    return;
                }
                if (state == ShizukuActivation.State.NOT_INSTALLED) {
                    MainActivity.this.showShizukuInstallGuide();
                    return;
                }
                if (state == ShizukuActivation.State.NOT_RUNNING) {
                    MainActivity.this.showShizukuStartGuide();
                } else if (state == ShizukuActivation.State.VERSION_TOO_LOW) {
                    MainActivity.this.showShizukuVersionGuide();
                } else {
                    MainActivity.this.requestShizukuPermission();
                }
            }
        });
        return arrayList2;
    }

    private String injectName() {
        if (Cfg.injectMode(this) == 1) {
            return "无障碍注入";
        }
        return Cfg.actShizuku(this) && ShizukuActivation.state(this) == ShizukuActivation.State.READY ? "Shizuku 注入" : "无障碍注入";
    }

    private String injectSummary(int i) {
        return (i == 1 ? "无障碍注入" : "Shizuku 注入") + " · " + MapService.backendName();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openUsageAccessSettings() {
        this.awaitingUsage = true;
        try {
            startActivity(FgAccess.usageSettingsIntent(this));
        } catch (Throwable th) {
            try {
                startActivity(new Intent("android.settings.USAGE_ACCESS_SETTINGS"));
            } catch (Throwable th2) {
                this.awaitingUsage = false;
                Notif.toast(this, "打不开使用情况访问设置");
            }
        }
    }

    private boolean batteryIgnoring() {
        try {
            PowerManager powerManager = (PowerManager) getSystemService("power");
            if (powerManager != null) {
                return powerManager.isIgnoringBatteryOptimizations(getPackageName());
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openBatterySettings() {
        if (batteryIgnoring()) {
            Notif.toast(this, "已经忽略电池优化，后台不受限制");
            return;
        }
        boolean z = true;
        boolean z2 = false;
        try {
            Intent intent = new Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", Uri.parse("package:" + getPackageName()));
            if (intent.resolveActivity(getPackageManager()) != null) {
                startActivity(intent);
                z2 = true;
            }
        } catch (Throwable th) {
        }
        if (!z2) {
            try {
                Intent intent2 = new Intent("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS");
                if (intent2.resolveActivity(getPackageManager()) != null) {
                    startActivity(intent2);
                    try {
                        Notif.toast(this, "在列表里把「键流」设为不限制");
                        z2 = true;
                    } catch (Throwable th2) {
                        z2 = true;
                    }
                }
            } catch (Throwable th3) {
            }
        }
        if (z2) {
            z = z2;
        } else {
            try {
                openAppDetailsSettings();
                try {
                    Notif.toast(this, "进「耗电/电池」里把键流设为不限制");
                } catch (Throwable th4) {
                }
            } catch (Throwable th5) {
                z = z2;
            }
        }
        if (!z) {
            Notif.toast(this, "这个系统没有电池优化入口");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openAppDetailsSettings() {
        try {
            startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + getPackageName())));
        } catch (Throwable th) {
            Notif.toast(this, "打不开应用详情");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openAutoStartSettings() {
        String[][] strArr = {new String[]{"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"}, new String[]{"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"}, new String[]{"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"}, new String[]{"com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"}, new String[]{"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"}, new String[]{"com.meizu.safe", "com.meizu.safe.permission.SmartBackgroundAppActivity"}, new String[]{"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"}};
        for (int i = 0; i < 7; i++) {
            String[] strArr2 = strArr[i];
            try {
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(strArr2[0], strArr2[1]));
                startActivity(intent);
                return;
            } catch (Throwable th) {
            }
        }
        openAppDetailsSettings();
    }

    private void showKeepAliveGuide() {
        String str;
        if (this.keepDialog != null && this.keepDialog.isShowing()) {
            try {
                this.keepDialog.dismiss();
            } catch (Throwable th) {
            }
            this.keepDialog = null;
        }
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.sheet(this, 26.0f));
        col.setPadding(Ui.dp(this, 18.0f), Ui.dp(this, 16.0f), Ui.dp(this, 18.0f), Ui.dp(this, 12.0f));
        col.addView(Ui.text(this, "后台保活与前台识别", 18.0f, Ui.INK, true));
        TextView text = Ui.text(this, "从最近任务删掉键流后，系统可能杀掉悬浮窗服务。\n当前设备：" + Build.MANUFACTURER + " " + Build.MODEL, 10.5f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 8.0f));
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        col.addView(text);
        addKeepSwitchRow(col, "电池优化", batteryIgnoring() ? "已忽略电池优化" : "可能限制后台，打开后设为无限制", batteryIgnoring(), new Runnable() { // from class: com.keyflow.MainActivity.96
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openBatterySettings();
            }
        });
        col.addView(divider());
        addKeepPrefSwitchRow(col, "隐藏后台", "开启后系统后台/最近任务中看不到键流应用", Cfg.sp(this).getBoolean("hide_recents", false), "hide_recents", new Runnable() { // from class: com.keyflow.MainActivity.97
            @Override // java.lang.Runnable
            public void run() {
                Life.applyHideRecents(MainActivity.this);
            }
        });
        col.addView(divider());
        addKeepSwitchRow(col, "使用情况访问", FgAccess.usageAccess(this) ? "已开启（前台识别兜底）" : "未开启", FgAccess.usageAccess(this), new Runnable() { // from class: com.keyflow.MainActivity.98
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openUsageAccessSettings();
            }
        });
        col.addView(divider());
        addKeepSwitchRow(col, "无障碍服务", a11yOn() ? "已开启（窗口状态变化主通道）" : "未开启，按键映射无法工作", a11yOn(), new Runnable() { // from class: com.keyflow.MainActivity.99
            @Override // java.lang.Runnable
            public void run() {
                Notif.guideA11y(MainActivity.this);
            }
        });
        col.addView(divider());
        final ShizukuActivation.State state = ShizukuActivation.state(this);
        if (state == ShizukuActivation.State.READY) {
            str = "已授权（dumpsys window 高优先级可用）";
        } else if (state == ShizukuActivation.State.NO_PERMISSION) {
            str = "未授权";
        } else if (state == ShizukuActivation.State.NOT_RUNNING) {
            str = "Shizuku 服务未启动";
        } else {
            str = state == ShizukuActivation.State.NOT_INSTALLED ? "未安装（可选）" : "Shizuku 版本过低";
        }
        addKeepSwitchRow(col, "Shizuku 授权", str, state == ShizukuActivation.State.READY, new Runnable() { // from class: com.keyflow.MainActivity.100
            @Override // java.lang.Runnable
            public void run() {
                if (MainActivity.this.keepDialog != null) {
                    try {
                        MainActivity.this.keepDialog.dismiss();
                    } catch (Throwable th2) {
                    }
                    MainActivity.this.keepDialog = null;
                }
                if (state == ShizukuActivation.State.READY) {
                    Notif.toast(MainActivity.this, "Shizuku 已授权");
                    return;
                }
                if (state == ShizukuActivation.State.NOT_INSTALLED) {
                    MainActivity.this.showShizukuInstallGuide();
                    return;
                }
                if (state == ShizukuActivation.State.NOT_RUNNING) {
                    MainActivity.this.showShizukuStartGuide();
                } else if (state == ShizukuActivation.State.VERSION_TOO_LOW) {
                    MainActivity.this.showShizukuVersionGuide();
                } else {
                    MainActivity.this.requestShizukuPermission();
                }
            }
        });
        col.addView(divider());
        addKeepLinkRow(col, "自启动 / 后台弹出 / 最近任务", "系统不提供读取接口；点这里去厂商设置手动允许，并锁定最近任务", new Runnable() { // from class: com.keyflow.MainActivity.101
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openAutoStartSettings();
            }
        });
        col.addView(divider());
        addKeepLinkRow(col, "应用详情", "最近任务白名单、自启动等系统设置入口", new Runnable() { // from class: com.keyflow.MainActivity.102
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.openAppDetailsSettings();
            }
        });
        col.addView(divider());
        addKeepLinkRow(col, "查看排查清单", "悬浮窗服务、权限、ROM 白名单排查步骤", new Runnable() { // from class: com.keyflow.MainActivity.103
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.showKeepAliveChecklist();
            }
        });
        TextView text2 = Ui.text(this, "关闭", 13.0f, Ui.ACCENT, true);
        text2.setGravity(8388613);
        text2.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.104
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (MainActivity.this.keepDialog != null) {
                    MainActivity.this.keepDialog.dismiss();
                }
            }
        });
        col.addView(text2);
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(1);
        LimitScrollView limitScrollView = new LimitScrollView(this);
        limitScrollView.maxHeight = Math.max(Ui.dp(this, 160.0f), Math.round(getResources().getDisplayMetrics().heightPixels * 0.75f));
        limitScrollView.setBackground(col.getBackground());
        limitScrollView.setClipToOutline(true);
        col.setBackground(null);
        limitScrollView.addView(col);
        dialog.setContentView(limitScrollView);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.keyflow.MainActivity.105
            @Override // android.content.DialogInterface.OnDismissListener
            public void onDismiss(DialogInterface dialogInterface) {
                if (MainActivity.this.keepDialog == dialog) {
                    MainActivity.this.keepDialog = null;
                }
            }
        });
        dialog.show();
        styleKeepDialog(dialog, 0.75f);
        this.keepDialog = dialog;
    }

    private void styleKeepDialog(Dialog dialog, float f) {
        try {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(0));
                int min = Math.min(Ui.dp(this, 430.0f), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 28.0f));
                if (f > 0.0f) {
                    window.setGravity(17);
                }
                window.setLayout(min, -2);
                window.setDimAmount(0.45f);
                window.addFlags(2);
            }
        } catch (Throwable th) {
        }
    }

    private void addKeepSwitchRow(LinearLayout linearLayout, String str, String str2, boolean z, final Runnable runnable) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, str, 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r9 = new Switch(this);
        Ui.tintSwitch(r9);
        r9.setChecked(z);
        r9.setClickable(false);
        r9.setFocusable(false);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.106
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        row.addView(r9, new LinearLayout.LayoutParams(-2, -2));
        linearLayout.addView(row);
    }

    private void addKeepPrefSwitchRow(LinearLayout linearLayout, String str, String str2, boolean z, final String str3, final Runnable runnable) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, str, 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final Switch r9 = new Switch(this);
        Ui.tintSwitch(r9);
        r9.setChecked(z);
        r9.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.MainActivity.107
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z2) {
                Cfg.setBool(MainActivity.this, str3, z2);
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.108
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                r9.setChecked(!r9.isChecked());
            }
        });
        row.addView(r9, new LinearLayout.LayoutParams(-2, -2));
        linearLayout.addView(row);
    }

    private void addKeepLinkRow(LinearLayout linearLayout, String str, String str2, final Runnable runnable) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, str, 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.109
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        linearLayout.addView(row);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showKeepAliveChecklist() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.sheet(this, 26.0f));
        col.setPadding(Ui.dp(this, 18.0f), Ui.dp(this, 16.0f), Ui.dp(this, 18.0f), Ui.dp(this, 12.0f));
        col.addView(Ui.text(this, "保活排查清单", 18.0f, Ui.INK, true));
        TextView text = Ui.text(this, "1. 确认悬浮窗服务存活：\n   设置 → 应用 → 键流 → 运行中，或 adb shell dumpsys activity services | grep com.keyflow\n\n2. 设置 → 更多 → 后台保活与前台识别：确认使用情况访问仍已开启（部分 ROM 杀进程后会回收）。\n\n3. Android 13+ 允许通知：常驻通知被禁用时前台服务更容易被系统回收。\n\n4. 国产 ROM 白名单：自启动、电池优化无限制、后台弹出界面、悬浮窗、最近任务锁定/清理白名单。\n\n5. 仍识别不到：在游戏里打开一次悬浮窗，或重新打开键流；仍不行可导出诊断。", 11.5f, Ui.SUB, false);
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 8.0f), 0, Ui.dp(this, 8.0f));
        col.addView(text);
        TextView button = Ui.button(this, "知道了", true, REQ_APP_PICK);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.110
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (MainActivity.this.checklistDialog != null) {
                    MainActivity.this.checklistDialog.dismiss();
                }
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44.0f));
        layoutParams.topMargin = Ui.dp(this, 6.0f);
        col.addView(button, layoutParams);
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(1);
        LimitScrollView limitScrollView = new LimitScrollView(this);
        limitScrollView.maxHeight = Math.max(Ui.dp(this, 160.0f), Math.round(getResources().getDisplayMetrics().heightPixels * 0.7f));
        limitScrollView.setBackground(col.getBackground());
        limitScrollView.setClipToOutline(true);
        col.setBackground(null);
        limitScrollView.addView(col);
        dialog.setContentView(limitScrollView);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.keyflow.MainActivity.111
            @Override // android.content.DialogInterface.OnDismissListener
            public void onDismiss(DialogInterface dialogInterface) {
                if (MainActivity.this.checklistDialog == dialog) {
                    MainActivity.this.checklistDialog = null;
                }
            }
        });
        dialog.show();
        styleKeepDialog(dialog, 0.7f);
        this.checklistDialog = dialog;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void loadReleases() {
        if (releasesLoading) {
            return;
        }
        releasesLoading = true;
        Updater.releases(this, new Updater.ListCb() { // from class: com.keyflow.MainActivity.112
            @Override // com.keyflow.Updater.ListCb
            public void onResult(List<Updater.Release> list) {
                boolean unused = MainActivity.releasesLoading = false;
                if (list != null && !list.isEmpty()) {
                    List unused2 = MainActivity.releases = list;
                    if (MainActivity.this.logAcc == null) {
                        return;
                    }
                    ArrayList arrayList = new ArrayList();
                    int i = -1;
                    for (int i2 = 0; i2 < list.size(); i2++) {
                        Updater.Release release = list.get(i2);
                        boolean isCurrentRelease = MainActivity.this.isCurrentRelease(release.tag);
                        if (isCurrentRelease) {
                            i = i2;
                        }
                        String str = release.tag;
                        arrayList.add(isCurrentRelease ? Accordion.Item.row(str, "当前") : Accordion.Item.row(str));
                    }
                    MainActivity.this.logAcc.setItems(arrayList);
                    MainActivity.this.logAcc.setSelected(i);
                    return;
                }
                Notif.toast(MainActivity.this, "取不到版本列表，网络或 GitHub 不通");
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showReleaseNote(final Updater.Release release) {
        String trim = release.body == null ? "" : release.body.trim();
        if (trim.length() == 0) {
            trim = "这一版没有写更新说明。";
        }
        KfDialog.message(this, false, release.tag, trim, "在 GitHub 打开", new KfDialog.Action() { // from class: com.keyflow.MainActivity.113
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                Updater.openUrl(MainActivity.this, release.url);
            }
        }, "关闭", null, 0.6f);
    }

    private void captureReset() {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
        } else {
            Notif.toast(this, "按一个键，设为复位热键");
            MapService.capture = new MapService.KeyCapture() { // from class: com.keyflow.MainActivity.114
                @Override // com.keyflow.MapService.KeyCapture
                public void onCaptured(final int i) {
                    MainActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.MainActivity.114.1
                        @Override // java.lang.Runnable
                        public void run() {
                            Cfg.setInt(MainActivity.this, "reset_key", i);
                            MainActivity.this.render();
                            Notif.toast(MainActivity.this, "复位热键：" + Keys.name(i));
                        }
                    });
                }
            };
        }
    }

    private View joyCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "W/A/S/D → 摇杆方向", 13.5f, Ui.INK, true));
        TextView text = Ui.text(this, "同一摇杆的方向共用一根手指；同时按两个方向会自动滑到斜向。也可以到单个键位里手动选方向。", 10.0f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        card.addView(text);
        TextView text2 = Ui.text(this, "自动识别已有的 WASD / 方向键", 12.5f, Ui.ACCENT, true);
        text2.setPadding(0, Ui.dp(this, 10.0f), 0, Ui.dp(this, 2.0f));
        text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.MainActivity.115
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.autoTagDirs();
            }
        });
        card.addView(text2);
        return card;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void autoTagDirs() {
        int dirForKey;
        List<MapItem> items = Cfg.items(this);
        int i = 0;
        for (MapItem mapItem : items) {
            if (mapItem.kind != 1 && (dirForKey = dirForKey(mapItem.keyCode)) > 0) {
                mapItem.dir = dirForKey;
                mapItem.mode = 1;
                i++;
            }
        }
        if (i == 0) {
            Notif.toast(this, "没有找到 W/A/S/D 或方向键");
            return;
        }
        Cfg.saveItems(this, items);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        Notif.toast(this, "已标记 " + i + " 个方向键");
        render();
    }

    private int dirForKey(int i) {
        if (i == 51 || i == 19) {
            return 1;
        }
        if (i == 47 || i == 20) {
            return 2;
        }
        if (i == 29 || i == 21) {
            return 3;
        }
        if (i == 32 || i == 22) {
            return 4;
        }
        return 0;
    }

    private String dirName(int i) {
        switch (i) {
            case 1:
                return "上";
            case 2:
                return "下";
            case 3:
                return "左";
            case 4:
                return "右";
            default:
                return "";
        }
    }

    private View moreRowR(String str, String str2, View.OnClickListener onClickListener) {
        LinearLayout row = Ui.row(this);
        row.setGravity(16);
        row.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 9.0f), Ui.dp(this, 12.0f), Ui.dp(this, 9.0f));
        row.addView(Ui.text(this, str, 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (str2 != null && str2.length() > 0) {
            TextView text = Ui.text(this, str2, 11.0f, Ui.FAINT, false);
            text.setPadding(0, 0, Ui.dp(this, 6.0f), 0);
            row.addView(text);
        }
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        row.setOnClickListener(onClickListener);
        return row;
    }

    private View moreRow(String str, String str2, View.OnClickListener onClickListener) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16.0f), (str2 == null || str2.length() <= 0) ? Ui.dp(this, 9.0f) : Ui.dp(this, 11.0f), Ui.dp(this, 12.0f), (str2 == null || str2.length() <= 0) ? Ui.dp(this, 9.0f) : Ui.dp(this, 11.0f));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, str, 13.5f, Ui.INK, true));
        if (str2 != null && str2.length() > 0) {
            TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
            text.setPadding(0, Ui.dp(this, 1.0f), 0, 0);
            col.addView(text);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(new Ico(this, 4).color(-3948330), new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f)));
        row.setOnClickListener(onClickListener);
        return row;
    }

    private TextView animChip(String str, boolean z) {
        TextView text = Ui.text(this, str, 12.0f, z ? Ui.ACCENT : Ui.SUB, true);
        text.setPadding(Ui.dp(this, 9.0f), Ui.dp(this, 4.0f), Ui.dp(this, 9.0f), Ui.dp(this, 4.0f));
        return text;
    }

    private void animChipColor(TextView textView, TextView textView2, TextView textView3, String str) {
        textView.setTextColor(Cfg.ANIM_FADE.equals(str) ? Ui.ACCENT : Ui.SUB);
        textView2.setTextColor(Cfg.ANIM_SLIDE.equals(str) ? Ui.ACCENT : Ui.SUB);
        textView3.setTextColor(Cfg.ANIM_CONTINUATION.equals(str) ? Ui.ACCENT : Ui.SUB);
    }

    private TextView styleChip(String str, boolean z) {
        TextView text = Ui.text(this, str, 12.5f, z ? Ui.onGlass(Ui.ACCENT) : Ui.SUB, true);
        text.setGravity(17);
        text.setBackground(z ? Ui.accentGlassBg(this, 12.0f) : Ui.round(Ui.LAV, 12.0f, this, 0, 0.0f));
        return text;
    }

    private View slider(String str, String str2, final int i, int i2, int i3, int i4, final String str3, final IntCb intCb) {
        LinearLayout col = Ui.col(this);
        col.setPadding(0, Ui.dp(this, 8.0f), 0, Ui.dp(this, 6.0f));
        LinearLayout row = Ui.row(this);
        LinearLayout col2 = Ui.col(this);
        col2.addView(Ui.text(this, str, 13.0f, Ui.INK, true));
        TextView text = Ui.text(this, str2, 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 1.0f), 0, 0);
        col2.addView(text);
        row.addView(col2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView text2 = Ui.text(this, i3 + " " + str3, 12.0f, Ui.ACCENT, true);
        row.addView(text2);
        col.addView(row);
        SeekBar slider = Ui.slider(this);
        int i5 = i2 - i;
        slider.setMax(i5);
        slider.setProgress(Math.max(0, Math.min(i5, i3 - i)));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.MainActivity.116
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i6, boolean z) {
                int i7 = i + i6;
                text2.setText(i7 + " " + str3);
                intCb.on(i7);
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        LinearLayout row2 = Ui.row(this);
        row2.addView(slider, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 30.0f), Ui.dp(this, 30.0f));
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        row2.addView(Ui.resetSeek(this, slider, i4 - i), layoutParams);
        col.addView(row2);
        return col;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean a11yOn() {
        String string = null;
        try {
            string = Settings.Secure.getString(getContentResolver(), "enabled_accessibility_services");
        } catch (Throwable th) {
        }
        if (string == null) {
            return false;
        }
        String str = getPackageName() + "/" + MapService.class.getName();
        for (String str2 : string.split(":")) {
            if (str2.equalsIgnoreCase(str)) {
                return true;
            }
        }
        try {
            AccessibilityManager accessibilityManager = (AccessibilityManager) getSystemService("accessibility");
            if (accessibilityManager != null) {
                for (AccessibilityServiceInfo accessibilityServiceInfo : accessibilityManager.getEnabledAccessibilityServiceList(-1)) {
                    if (accessibilityServiceInfo.getResolveInfo() != null && accessibilityServiceInfo.getResolveInfo().serviceInfo != null && getPackageName().equals(accessibilityServiceInfo.getResolveInfo().serviceInfo.packageName)) {
                        return true;
                    }
                }
            }
        } catch (Throwable th2) {
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean notifOn() {
        try {
            NotificationManager notificationManager = (NotificationManager) getSystemService("notification");
            if (notificationManager != null) {
                return notificationManager.areNotificationsEnabled();
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    static class FrameWrap extends FrameLayout {
        FrameWrap(Context context, View view, View view2) {
            super(context);
            addView(view, new FrameLayout.LayoutParams(-1, -1));
            addView(view2, new FrameLayout.LayoutParams(Ui.dp(context, 26.0f), Ui.dp(context, 26.0f), 17));
        }
    }

    static class BubbleDot extends View {
        private ValueAnimator anim;
        private float breathe;
        private float breatheFrom;
        private final float d;
        private boolean glow;
        private int glowAlpha;
        private float glowScale;
        private final Paint gp;
        private final Paint p;

        BubbleDot(Context context, int i) {
            super(context);
            this.p = new Paint(1);
            this.gp = new Paint(1);
            this.glow = false;
            this.glowScale = 1.8f;
            this.glowAlpha = 120;
            this.breathe = 1.0f;
            this.breatheFrom = 0.55f;
            this.d = context.getResources().getDisplayMetrics().density;
        }

        void glow(float f, int i) {
            this.glowScale = Math.max(1.05f, f);
            this.glowAlpha = Math.max(0, Math.min(255, i));
            invalidate();
        }

        void noGlow() {
            this.glow = false;
            stopBreathe();
            invalidate();
        }

        @Override // android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (this.glow) {
                startBreathe();
            }
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            stopBreathe();
            super.onDetachedFromWindow();
        }

        private void startBreathe() {
            if (this.anim != null) {
                return;
            }
            this.anim = ValueAnimator.ofFloat(1.0f, this.breatheFrom);
            this.anim.setDuration(2400L);
            this.anim.setRepeatCount(-1);
            this.anim.setRepeatMode(2);
            this.anim.setInterpolator(new AccelerateDecelerateInterpolator());
            this.anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.keyflow.MainActivity.BubbleDot.1
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    BubbleDot.this.breathe = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    BubbleDot.this.invalidate();
                }
            });
            this.anim.start();
        }

        private void stopBreathe() {
            if (this.anim != null) {
                this.anim.cancel();
                this.anim = null;
            }
            this.breathe = 1.0f;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            float f = width / 2.0f;
            float f2 = height / 2.0f;
            float min = Math.min(width, height) / 2.0f;
            if (this.glow && min > 1.0f) {
                float f3 = this.glowScale * min;
                this.gp.setShader(new RadialGradient(f, f2, f3, new int[]{(((int) (this.glowAlpha * this.breathe)) << 24) | (Ui.ACCENT & 16777215), 0}, new float[]{0.42f, 1.0f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(f, f2, f3, this.gp);
                this.gp.setShader(null);
            }
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(-430863361);
            canvas.drawCircle(f, f2, min, this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(this.d * 1.5f);
            this.p.setColor(1728053247);
            canvas.drawCircle(f, f2, min - 1.0f, this.p);
            this.p.setColor(-1);
            this.p.setStrokeWidth(this.d * 2.0f);
            canvas.drawCircle(f, f2, 0.34f * min, this.p);
            float f4 = min * 0.62f;
            float f5 = min * 0.42f;
            canvas.drawLine(f, f2 - f4, f, f2 - f5, this.p);
            canvas.drawLine(f, f2 + f5, f, f2 + f4, this.p);
            canvas.drawLine(f - f4, f2, f - f5, f2, this.p);
            canvas.drawLine(f + f5, f2, f + f4, f2, this.p);
        }
    }
}
