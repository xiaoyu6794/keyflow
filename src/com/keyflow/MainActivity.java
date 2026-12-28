package com.keyflow;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.ComponentName;
import android.content.res.Configuration;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import rikka.shizuku.Shizuku;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private LinearLayout content;
    private ScrollView pageScroll;
    private FrameLayout pageHost;          // 页面根，粒子层夹在底色和内容之间
    private ParticleView particleLayer;
    /**
     * 主题揭示期间的「配色覆盖」：圆形揭示没盖到滑块时，新页滑块已经按新主题重绘了，
     * 玻璃层又不受揭示裁剪，看起来就是「圆还没到它先变色」。用旧主题配色建新页，
     * 揭示结束（finishThemeSwap）再换回新配色。
     */
    private Boolean swapDark;
    /** 背景舞台：粒子 + 滚动内容。液态玻璃把它当采样源，导航条自己不在里面，不会递归采样。 */
    private FrameLayout stage;
    /** 液态玻璃底；null = 回退到 res/drawable/nav_glass_* 的毛玻璃。 */
    private View navGlassView;
    private static boolean liquidDead = false;   // 库初始化失败过一次就不再尝试
    /** 上一次 render 画的是哪个页签：相同就保住滚动位置，不同才回到顶部。 */
    private int renderedTab = -1;
    /** 滚动恢复的代际号：每次重绘自增，旧的恢复任务看到号变了就退出。 */
    private int scrollGen = 0;
    /**
     * 进后台（比如弹系统配对框）时记住的滚动位置，按页签存。
     * 回来重建时如果现场 scrollY 已经是 0（被布局夹掉了），就用它兜底；用一次即作废。
     */
    private static final int[] heldScroll = new int[]{-1, -1, -1};
    /**
     * 连续重绘（同一处操作会连着触发好几次 render）时，第一次已经把内容清空，
     * 后面的 render 再也读不到 scrollY，所以把要还原的目标记在这里，1.5 秒内复用。
     */
    private int pendingRestoreY = -1;
    private int pendingRestoreTab = -1;
    private boolean rebuilding;      // render() 重建内容期间滚动会被系统夹到 0，那不是用户行为
    private int lastOrientation = Configuration.ORIENTATION_UNDEFINED;
    private int lastDensityDpi = -1;
    private float lastFontScale = -1f;
    private LinearLayout nav;
    private final List<LinearLayout> navItems = new ArrayList<>();
    private final List<Ico> navIcons = new ArrayList<>();
    private final List<TextView> navLabels = new ArrayList<>();
    private boolean navPlaced = false;
    private View pendingFresh;
    private android.animation.Animator themeAnim;
    /** 换主题正在进行中：连点时合并成一次，不然会把主线程排满（表现为点不动/卡死）。 */
    static boolean themeBusy = false;
    private static final long THEME_MS = 450L;
    private boolean themeAgain = false;
    private View themeOrigin;
    private int tab = 0;
    private static final int REQ_NOTIF = 41;
    private static final int REQ_APP = 42;
    private static final int REQ_EDIT = 43;
    private static final int REQ_APP_PICK = 44;
    private static final int REQ_BT = 45;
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
    private Dialog actDialog;
    private Dialog keepDialog;
    private Dialog checklistDialog;

    private final Shizuku.OnRequestPermissionResultListener shizukuPermissionListener =
            new Shizuku.OnRequestPermissionResultListener() {
                @Override public void onRequestPermissionResult(final int requestCode, final int grantResult) {
                    if (requestCode != ShizukuActivation.REQUEST_CODE) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            shizukuRequesting = false;
                            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                                MapService.refreshInjectorBackend();   // 授权到手就切回 Shizuku 注入
                                if (Cfg.ACT_SHIZUKU.equals(activeFlow)) {
                                    Notif.toast(MainActivity.this, "Shizuku 已授权，正在开启无障碍服务…");
                                    runShizukuEnable(true);
                                }
                            } else {
                                if (Cfg.ACT_SHIZUKU.equals(activeFlow)) handleShizukuDenied();
                            }
                            render();
                        }
                    });
                }
            };

    private final Shizuku.OnBinderReceivedListener shizukuReceivedListener =
            new Shizuku.OnBinderReceivedListener() {
                @Override public void onBinderReceived() {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            MapService.refreshInjectorBackend();   // Shizuku 服务起来了，切回 Shizuku 注入
                            render();
                        }
                    });
                }
            };

    private final Shizuku.OnBinderDeadListener shizukuDeadListener =
            new Shizuku.OnBinderDeadListener() {
                @Override public void onBinderDead() {
                    runOnUiThread(new Runnable() {
                        @Override public void run() { render(); }
                    });
                }
            };

    private BroadcastReceiver batReceiver;
    /** 已配对设备行的槽位：只在原位换徽标，不整页重建（重建会闪一下并跳回顶部）。 */
    private final java.util.List<Object[]> devRows = new java.util.ArrayList<>();
    /** 已配对设备卡片的宿主：配对列表变了就只换这一张卡，不动整页（滑到哪儿就还在哪儿）。 */
    private FrameLayout devCardHost;
    private boolean devRowsDirty = false;
    private final android.os.Handler devTick = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable devTickRun = new Runnable() {
        @Override public void run() {
            if (devRows.isEmpty()) return;
            refreshDeviceBadges();
            devTick.postDelayed(this, 2000);
        }
    };

    /** 当前活着的实例：别的页面（设置-背景粒子）换主题时，趁主界面看不见就先把它重建好。 */
    private static java.lang.ref.WeakReference<MainActivity> live;

    /**
     * 从别的页面换了主题。主界面此刻被它盖住、看不见，
     * 所以整页重建放在这里做，用户返回时看到的第一帧就已经是新配色 + 摆好的导航滑块，
     * 不会出现「回来那一瞬间滑块先画窄再撑开」。
     */
    static void themeChangedElsewhere() {
        MainActivity a = live == null ? null : live.get();
        if (a == null || a.isFinishing()) return;
        a.rebuildForTheme();
    }

    private void rebuildForTheme() {
        if (themeBusy || pendingFresh != null) return;   // 正在扩散：交给 onResume 兜底
        applyThemeInPlace();
        Ui.themeDirty = false;
    }

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        
        tab = lastTab;
        super.onCreate(b);
        applySystemBars();
        if (b != null) tab = b.getInt("tab", lastTab);
        Configuration c0 = getResources().getConfiguration();
        lastOrientation = c0.orientation;
        lastDensityDpi = c0.densityDpi;
        lastFontScale = c0.fontScale;
        setContentView(buildRoot());
        registerShizukuListeners();
        registerBatteryReceiver();
        render();
    }

    private void applySystemBars() {
        applySystemBars(true);
    }

    /** iconsNow=false 时只切底色，状态栏/导航栏的亮暗图标留到扩散动画结束再切。 */
    private void applySystemBars(boolean iconsNow) {
        // 状态栏不做底色：置透明，露出页面自己的背景（深浅色都自动跟），内容从它下面穿过
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);   // 底部也不铺底色，跟页面背景连成一片
        if (iconsNow) applyBarIcons();
    }

    /** 状态栏高度：状态栏透明后内容要自己让出这一段。 */
    private int sbInset() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int h = id > 0 ? getResources().getDimensionPixelSize(id) : Ui.dp(this, 28);
        return h;
    }

    private void applyBarIcons() {
        // LAYOUT_FULLSCREEN：窗口延伸到状态栏下面，配合透明状态栏才有「页面背景透上去」的效果
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!Ui.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    /**
     * 就地换主题：不 recreate，避免重建时把当前页签丢掉、导航滑块乱跳。
     * 过渡用「新界面从图标处圆形展开」：新视图叠在旧界面上层，
     * 半径 0 → 覆盖全屏，旧界面在圆外一直可见，所以看到的是新配色从图标向外扩散。
     * 新视图挂到 android.R.id.content 里（和真正的 content 同一容器），
     * 避免直接挂 DecorView 时被 insets/padding 错位——那是「整页先上移再弹回」的根因。
     */
    /** 用户想要的亮暗状态（写进配置的那个），换主题以它为准。 */
    private boolean wantDark() {
        return Cfg.sp(this).getBoolean("dark_mode", Ui.dark);
    }

    /**
     * 主题在别的页面（如设置-背景粒子）里被改过：整页按新主题重建一次。
     * 不能只 applyTheme + render —— 那样卡片换成新调色板、底色还是旧的，会花掉。
     */
    private void swapThemeAll() {
        applyThemeInPlace();
    }

    /**
     * 就地换主题：只重刷「颜色」，一个 View 都不重建。
     * 之前整页 setContentView(buildRoot()) 会连导航条和滑块一起造新的，
     * 新滑块第一帧的宽度/位置只要有一点算偏，看到的就是「滑块变形」。
     * 根布局里带颜色的只有 4 处：页面底色、粒子层、导航胶囊、滑块、胶囊底下的渐隐；
     * 其余内容由 render() 重画（它只动 ScrollView 里的内容，碰不到导航条）。
     */
    private void applyThemeInPlace() {
        pendingRestoreY = -1;
        pendingRestoreTab = -1;
        for (int i = 0; i < heldScroll.length; i++) heldScroll[i] = -1;
        Ui.applyTheme(this);
        applySystemBars(true);
        if (pageHost != null) pageHost.setBackground(Ui.bg(this));
        if (stage != null) stage.setBackground(Ui.bg(this));   // 滑块采样源的页面底也要跟着换
        navGlass();
        if (navThumb != null) {              // 玻璃层的 tint 要跟着主题换：整体重装一次
            navThumb.removeAllViews();
            navThumb.setBackground(null);
            installThumbGlass(navThumb);
        }
        if (navScrim != null) navScrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG & 0x00FFFFFF, Ui.BG}));
        syncParticleLayer();
        render();
    }

    /** 背景粒子层：开着就垫在最底下，关掉就摘掉；开关变了不用重建整页。 */
    private void syncParticleLayer() {
        if (pageHost == null) return;
        boolean on = ParticleView.enabled(this);
        if (on) {
            if (particleLayer == null) {
                particleLayer = new ParticleView(this);
                particleLayer.setClickable(false);
                particleLayer.setFocusable(false);
                // 垫在内容之下：卡片半透明，粒子能透出一点轮廓
                ViewGroup host = stage != null ? stage : pageHost;
                host.addView(particleLayer, 0, new FrameLayout.LayoutParams(-1, -1));
            } else {
                particleLayer.reload();
            }
        } else if (particleLayer != null) {
            if (stage != null && particleLayer.getParent() == stage) stage.removeView(particleLayer);
            else pageHost.removeView(particleLayer);
            particleLayer = null;
        }
    }

    private void applyThemeLive(View origin) {
        themeOrigin = origin;
        if (themeBusy) {
            themeAgain = true;      // 连点：等这一轮演完再补一次，不叠层也不排长队
            return;
        }
        themeBusy = true;
        Ui.themeDirty = false;          // 这次自己就把整页换掉了，别再让 onResume 重复重建
        final ViewGroup host = findViewById(android.R.id.content);
        if (host == null) {
            Ui.applyTheme(this);
            applySystemBars(true);
            setContentView(buildRoot());
            render();
            themeDone();
            return;
        }
        // 圆心换算到 host 坐标系，避开 decor 的 insets padding / 状态栏偏移
        float cx = host.getWidth() / 2f, cy = host.getHeight() / 2f;
        if (origin != null && origin.getWidth() > 0) {
            int[] o = new int[2];
            int[] h = new int[2];
            origin.getLocationInWindow(o);
            host.getLocationInWindow(h);
            cx = o[0] - h[0] + origin.getWidth() / 2f;
            cy = o[1] - h[1] + origin.getHeight() / 2f;
        }
        final float fx = cx, fy = cy;
        // 换主题会重建视图树，先把当前滚动位置记住，重建完再放回去。
        // 顺手把「待还原的旧目标」作废：那是上一次重绘留下的老 scrollY，
        // 不清掉的话（用户已经手动滑回顶部了）会把它当成恢复目标，看起来就是「闪到底部」。
        final int keepY = pageScroll != null ? pageScroll.getScrollY() : 0;
        pendingRestoreY = -1;
        pendingRestoreTab = -1;
        for (int i = 0; i < heldScroll.length; i++) heldScroll[i] = -1;
        // 底色（stage / pageHost 的柔光场）在建树时就把亮暗烘焙进去了（见 Ui.Field），
        // 换主题不会让旧页面提前变色，所以揭示圆之外一直是旧配色，不需要截屏垫层。
        final boolean oldDark = Ui.dark;   // 揭示期间新页要用旧配色建（滑块/导航条）
        Ui.applyTheme(this);
        applySystemBars(false);          // 底色先切，状态栏图标等扩散完再切，免得提前闪
        final int keep = tab;
        // 下一帧再换视图树：别在开关/按钮自己的触摸回调里把它们拆掉
        host.post(new Runnable() {
            @Override public void run() {
                // 上一轮还没演完（连点）：先接管——取消旧动画再收编，避免叠层
                if (themeAnim != null) {
                    android.animation.Animator old = themeAnim;
                    themeAnim = null;
                    old.cancel();
                }
                if (pendingFresh != null) {
                    View p = pendingFresh;
                    pendingFresh = null;
                    if (p.getParent() instanceof ViewGroup) ((ViewGroup) p.getParent()).removeView(p);
                    setContentView(p);
                }
                themeBusy = true;       // 收编旧叠层时的那次 finish 会把它清掉，这里重新占住
                themeAgain = false;
                tab = keep;
                lastTab = keep;
                navItemW = 0;
                navP = keep;
                navItems.clear();
                navIcons.clear();
                navLabels.clear();
                swapDark = oldDark;        // buildRoot 里滑块/导航条按旧配色建
                final View fresh = buildRoot();
                host.addView(fresh, new FrameLayout.LayoutParams(-1, -1));
                pendingFresh = fresh;
                render();                       // 新内容先填满，再开始揭示
                // 精确回到切换前的滚动位置（用户滑到顶就是 0，别再往回拽）
                Ui.stickScroll(pageScroll, keepY);   // 第一帧就摆回原位，不做「跳顶再弹回」
                final boolean[] started = {false};
                final Runnable fire = new Runnable() {
                    @Override public void run() {
                        if (started[0]) return;
                        int w = fresh.getWidth(), h = fresh.getHeight();
                        if (w <= 0 || h <= 0) return;   // 还没量完，等布局回调再来
                        started[0] = true;
                        // 最大半径：圆心到最远屏角 + 20dp 余量，圆角屏/导航栏也不会露出旧色
                        float r = 0f;
                        r = Math.max(r, (float) Math.hypot(fx, fy));
                        r = Math.max(r, (float) Math.hypot(w - fx, fy));
                        r = Math.max(r, (float) Math.hypot(fx, h - fy));
                        r = Math.max(r, (float) Math.hypot(w - fx, h - fy));
                        r += Ui.dp(MainActivity.this, 20);
                        android.animation.Animator anim;
                        try {
                            anim = android.view.ViewAnimationUtils
                                    .createCircularReveal(fresh, Math.round(fx), Math.round(fy), 1f, r);
                        } catch (Throwable t) {
                            finishThemeSwap(fresh);   // 不支持圆形揭示：直接收编，别留白屏
                            return;
                        }
                        anim.setDuration(THEME_MS);
                        anim.setInterpolator(themeEasing());
                        anim.addListener(new android.animation.AnimatorListenerAdapter() {
                            @Override public void onAnimationEnd(android.animation.Animator a) {
                                if (themeAnim == a) themeAnim = null;
                                finishThemeSwap(fresh);
                            }
                        });
                        themeAnim = anim;
                        anim.start();
                    }
                };
                fresh.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                         int ol, int ot, int or, int ob) {
                        if (r - l > 0) fire.run();   // 在 draw 之前套上裁剪，避免先闪一帧
                    }
                });
                fresh.post(fire);
            }
        });
    }

    /**
     * Material 标准缓动 cubic-bezier(0.4, 0, 0.2, 1)，末段再叠 3% 的极轻过冲。
     * 半径本身留了 20dp 余量，过冲不会露出屏幕边缘。（b352 的行为）
     */
    private android.view.animation.Interpolator themeEasing() {
        final android.view.animation.Interpolator base =
                new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f);
        return new android.view.animation.Interpolator() {
            @Override public float getInterpolation(float t) {
                float v = base.getInterpolation(t);
                if (t > 0.72f) v += (t - 0.72f) / 0.28f * 0.03f;
                return Math.min(1.03f, v);
            }
        };
    }

    /** 揭示结束后把临时叠层收编成真正的 content，同一帧内完成，视觉上无跳变。 */
    private void finishThemeSwap(View fresh) {
        if (pendingFresh == fresh) pendingFresh = null;
        ViewGroup holder = findViewById(android.R.id.content);
        if (holder != null && fresh.getParent() == holder) {
            // fresh 一直挂在 content 里：只把旧页摘掉。
            // 以前这里 setContentView(fresh) 会把整棵树 detach/attach 一遍，
            // 粒子层跟着重挂，那一帧没有内容 —— 看起来就是"切换时粒子闪一下"。
            for (int i = holder.getChildCount() - 1; i >= 0; i--) {
                if (holder.getChildAt(i) != fresh) holder.removeViewAt(i);
            }
        } else {
            if (fresh.getParent() instanceof ViewGroup) {
                ((ViewGroup) fresh.getParent()).removeView(fresh);
            }
            setContentView(fresh);
        }
        fresh.setAlpha(1f);
        if (swapDark != null) {          // 揭示结束：滑块/导航条换回新主题配色
            swapDark = null;
            navGlass();
            if (navBox != null && navGlassView != null) {   // 导航条玻璃按新配色重装
                navBox.removeView(navGlassView);
                navGlassView = null;
            }
            installLiquidNav();
            if (navThumb != null) {
                navThumb.removeAllViews();
                navThumb.setBackground(null);
                installThumbGlass(navThumb);
                navThumb.invalidate();      // 换完主题立刻按新配色重绘（sDarkBake 已更新）
            }
        }
        applyBarIcons();                 // 扩散完了再切状态栏/导航栏图标
        themeDone();
    }

    /** 一轮换主题收尾：解除占用；连点期间攒下的意图在这里补一次（最多一次）。 */
    private void themeDone() {
        themeBusy = false;
        if (wantDark() != Ui.dark) {       // 连点期间意图变了才补一轮，没变就不白折腾
            themeAgain = false;
            final View origin = themeOrigin;
            getWindow().getDecorView().postDelayed(new Runnable() {
                @Override public void run() { applyThemeLive(origin); }
            }, 40);
        } else {
            themeAgain = false;
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override protected void onStart() {
        super.onStart();
        Life.onStart(this);
    }

    @Override protected void onStop() {
        super.onStop();
        // 页面要走：停掉扩散动画，把还没收编的新页直接顶上，别留半张叠层
        if (themeAnim != null) {
            android.animation.Animator a = themeAnim;
            themeAnim = null;
            a.removeAllListeners();
            a.cancel();
            if (pendingFresh != null) finishThemeSwap(pendingFresh);
        }
        devTick.removeCallbacks(devTickRun);
        svcTick.removeCallbacks(svcTickRun);
        // 被系统配对框之类顶到后台时，先把当前滚动位置存下来，回来重建要还原
        int stopIdx = Math.max(0, Math.min(2, tab));
        heldScroll[stopIdx] = pageScroll == null ? 0 : pageScroll.getScrollY();
        Life.onStop(this);
    }

    @Override protected void onDestroy() {
        if (batReceiver != null) {
            try { unregisterReceiver(batReceiver); } catch (Throwable ignored) {}
            batReceiver = null;
        }
        if (shizukuListeners) {
            try { Shizuku.removeBinderReceivedListener(shizukuReceivedListener); } catch (Throwable ignored) {}
            try { Shizuku.removeBinderDeadListener(shizukuDeadListener); } catch (Throwable ignored) {}
            try { Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener); } catch (Throwable ignored) {}
            shizukuListeners = false;
        }
        if (live != null && live.get() == this) live = null;
        svcTick.removeCallbacks(svcTickRun);
        if (HeroOverlay.isOpen()) HeroOverlay.detach();   // 页面被销毁：把 overlay 一起清掉
        if (themeAnim != null) {                          // 扩散还没演完：取消，别留回调
            themeAnim.removeAllListeners();
            themeAnim.cancel();
            themeAnim = null;
        }
        super.onDestroy();
    }


    @Override public void onBackPressed() {
        if (HeroOverlay.isOpen()) { HeroOverlay.close(); return; }
        super.onBackPressed();
    }

    /** overlay 关掉之后回到列表：数据可能被改过，重排一次（此时 overlay 已经摘掉）。 */
    public void heroClosed() {
        if (Ui.themeDirty || Ui.dark != wantDark()) swapThemeAll();
        else render();
    }

    @Override protected void onResume() {
        super.onResume();
        live = new java.lang.ref.WeakReference<MainActivity>(this);
        Zoom.maybeRestore(this);
        if (OverlayService.I == null && Cfg.overlayOn(this)) {
            Cfg.setBool(this, "overlay_on", false);
        }
        final boolean returning = awaitingA11y || awaitingShizuku;
        // 「断开」由 svcTick 统一负责（一次性卡片）；这里只兜"从来没开过"的新用户，别重复打扰
        if (!returning && !a11yOn() && !Cfg.sp(this).getBoolean("svc_last_ok", false)
                && Cfg.sp(this).getBoolean("svc_warn", true) && !warnedOnce) {
            warnedOnce = true;
            Notif.toast(this, Cfg.actShizuku(this)
                    ? "Shizuku 尚未完成激活，键位不会生效"
                    : "无障碍服务没开启，键位不会生效");
        }
        svcTick.removeCallbacks(svcTickRun);
        svcTick.postDelayed(svcTickRun, 1200);
        if (HeroOverlay.isOpen()) {
            // 详情 overlay 盖在上面：只刷它。这里绝不能 setContentView / 重建列表页，
            // 否则会连 overlay 一起换掉（列表重排留到 close 之后的 heroClosed()）
            HeroOverlay.refresh();
        } else if (Ui.themeDirty || Ui.dark != wantDark()) {
            Ui.themeDirty = false;
            swapThemeAll();          // 主题在别的页面被改过：整页按新主题重建（保住滚动位置）
        } else {
            render();
        }
        devTick.removeCallbacks(devTickRun);
        devTick.postDelayed(devTickRun, 2000);
        MapService.refreshForeground("resume");
        MapService.refreshInjectorBackend();   // 回到应用时对一次注入后端，Shizuku 好了就切回去
        syncParticleLayer();                   // 背景粒子刚在设置里改过，回到页面立即生效
        Life.applyHideRecents(this);
        if (keepDialog != null && keepDialog.isShowing()) {
            keepDialog.dismiss();
            keepDialog = null;
            showKeepAliveGuide();
        }
        if (Build.VERSION.SDK_INT >= 33 && !notifOn()
                && !Cfg.sp(this).getBoolean("notif_asked", false)) {
            Cfg.setBool(this, "notif_asked", true);
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
        if (awaitingUsage) {
            awaitingUsage = false;
            MapService.refreshForeground("usage-access");
            Notif.toast(this, FgAccess.usageAccess(this)
                    ? "使用情况访问已开启" : "使用情况访问未开启，继续用无障碍识别");
        }
        if (awaitingA11y) {
            awaitingA11y = false;
            onA11ySettingsReturn();
        }
        if (awaitingShizuku) {
            awaitingShizuku = false;
            continueShizukuFlow();
        }
    }

    private boolean lastOv = false;
    private static boolean warnedOnce = false;
    /** 本次进程里「断开」的卡片是否已经弹过（重新开启后复位，下次再断还能再提醒一次）。 */
    private static boolean svcLostShown = false;

    private final android.os.Handler svcTick = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable svcTickRun = new Runnable() {
        @Override public void run() {
            checkSvcLost();
            svcTick.postDelayed(this, 2000);
        }
    };

    /**
     * 服务断开提醒：只在「上次还活着 → 这次被系统关掉」的那一刻提醒一次，
     * 提醒走系统通知（应用外也能看到）；状态用 svc_last_ok 落盘，
     * 服务侧 MapService.onDestroy 也会发同一条通知，两处靠 svc_last_ok + 时间窗去重。
     */
    private void checkSvcLost() {
        if (isFinishing() || isDestroyed()) return;
        boolean a11y = a11yOn();
        boolean shz = Cfg.actShizuku(this)
                && ShizukuActivation.state(this) == ShizukuActivation.State.READY;
        boolean ok = a11y || shz;
        boolean last = Cfg.sp(this).getBoolean("svc_last_ok", false);
        if (ok == last) return;
        Cfg.setBool(this, "svc_last_ok", ok);          // 只在状态翻转时写一次
        if (ok) { svcLostShown = false; return; }      // 重新开起来了：下一次断开还能再提醒
        if (svcLostShown) return;                      // 一次断开只提醒一次
        svcLostShown = true;
        if (!Cfg.sp(this).getBoolean("svc_warn", true)) return;
        showSvcLostReminder();
    }

    private void showSvcLostReminder() {
        // 应用外提醒：系统通知（点进去直开无障碍设置页），不再在应用里弹卡片
        Notif.svcLost(getApplicationContext());
    }

    private final Runnable ovRefresh = new Runnable() {
        @Override public void run() { render(); }
    };

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has) return;
        boolean on = OverlayService.I != null && Cfg.overlayOn(this);
        if (on != lastOv) {
            lastOv = on;
            render();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (HeroOverlay.isOpen()) { HeroOverlay.refresh(); return; }
        if (res != RESULT_OK || data == null) return;
        final String p = data.getStringExtra(AppPickerActivity.EXTRA_PKGS);
        if (p == null || p.length() == 0) return;
        if (req == REQ_APP_PICK) {
            startActivity(new Intent(this, AppKeysActivity.class).putExtra("pkg", p));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        render();
    }

    private NavBar navBox;
    private GlassThumb navThumb;
    private FrameLayout.LayoutParams navThumbLp;
    private View navScrim;
    /** 纯 XML 仿毛玻璃胶囊底（res/drawable/nav_glass_*.xml），不再抓屏做实时模糊。 */
    private void navGlass() {
        if (navBox == null) return;
        // 工程没有 R（aapt2 只链接、不生成 R.java），按资源名取 id
        int id = getResources().getIdentifier(
                themeDarkBake() ? "nav_glass_dark" : "nav_glass_light", "drawable", getPackageName());
        if (id == 0) { navBox.setBackground(Ui.glass(this, 24)); return; }
        navBox.setBackgroundResource(id);
    }
    /**
     * 底部导航的液态玻璃底（QWEA0/Liquid-Glass-Android，:liquidglass AAR 的 classes.jar 已并进 libs/）。
     * 玻璃自己采样「舞台」（粒子 + 滚动内容），所以必须垫在导航子项之下、且不在采样源里，否则会递归。
     * API 33 以下、或库初始化抛异常，一律回退 nav_glass_* 的 XML 毛玻璃，保证不崩不白屏。
     */
    private void installLiquidNav() {
        if (navBox == null) return;
        if (liquidDead || Build.VERSION.SDK_INT < 33) { navGlass(); return; }
        // 揭示期（swapDark != null）：不装 LiquidGlassView，只留 XML 静态玻璃。
        // 库玻璃走 RenderEffect/硬件模糊，是独立 RenderNode，圆形揭示的裁剪裁不到它，
        // 圆还没扩到导航条时它就已经按新底色重画 → 导航条看起来「提前变色」。
        // 静态玻璃是普通 drawable，老老实实被 reveal 裁，圆到了才露出。
        // 揭示结束 finishThemeSwap 会统一重装真玻璃（那时 swapDark 已清空）。
        if (swapDark != null) { navGlassView = null; navGlass(); return; }
        try {
            com.example.liquidglass.LiquidGlassView g = new com.example.liquidglass.LiquidGlassView(this);
            g.setCornerRadius(Ui.dp(this, 24));
            final boolean darkGlass = themeDarkBake();   // 揭示期沿用旧配色
            // 材质决定模糊强度：CLEAR 的 blurScale 只有 0.35，浅色用它等于把模糊砍到 1/3，
            // 背后文字就透出来了。两种主题统一用 REGULAR（blurScale 1.0），浅色只靠 tint 提亮。
            g.setMaterial(com.example.liquidglass.GlassMaterial.REGULAR);
            g.setEnableBackdropBlur(true);               // 背景模糊显式打开，不吃默认值
            g.setHighQualityBlur(true);
            g.setUseHardwareBlurWhenPossible(true);
            g.setBlurMethod(com.example.liquidglass.BlurMethod.SMART);
            g.setSaturation(140f);
            // 全分辨率采样：降采样会把 9.5sp 的导航文字直接糊成一团，只剩图标看得见
            g.setGlobalDownsampleFactor(1f);
            g.setAberrationDownsample(1f);
            g.setDispersionDownsample(1f);                       // 与库默认一致，两主题同值
            // 物理参数（弯折/厚度/衰减/色散）两主题完全相同，浅色不再单独降档
            g.setRefractionHeight(Ui.dp(this, 14));      // 边缘弯折幅度（12~16dp）
            g.setBevelWidth(Ui.dp(this, 34));            // 玻璃「厚度」带（36~44dp 量级，边缘才有真实折射）
            g.setRefractionFalloff(2f);
            g.setDispersionStrength(0.42f);              // 边缘 RGB 色散：看得见棱镜边但不至于整圈彩虹
            g.setEnableSensorHighlight(themeDarkBake());  // 浅色不要跟重力跑的高光，只留顶部渐亮            // 高光跟重力走
            g.setEnableAdaptiveTint(darkGlass);          // 浅色不做自适应染色，否则会越染越暗
            g.setEnableShadow(false);
            g.setEnablePressEffect(false);               // 导航条自己已有按压缩放
            g.setCollectFrameStats(false);
            // 浅色：高透亮白偏冰蓝；深色：才用深色玻璃
            g.setGlassTint(darkGlass ? 0x33101820 : 0x66F4FAFF);
            g.setEdgeHighlightBorderWidth(Ui.dp(this, 1));
            g.setEdgeHighlightOpacity(darkGlass ? 90f : 70f);
            g.setEnableDynamicBackground(true);          // 背景会动：必须开，否则玻璃冻结
            if (stage != null) g.setBackdropSource(stage);
            g.setClickable(false);
            g.setFocusable(false);
            g.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            navBox.addView(g, 0, new FrameLayout.LayoutParams(-1, -1));
            // 底下那层 nav_glass_* 保留：万一玻璃在某个 ROM 上采不到背景，
            // 至少还是原来的毛玻璃胶囊，不会变成一段没底的文字
            navGlassView = g;
        } catch (Throwable t) {
            liquidDead = true;
            navGlassView = null;
            navGlass();                                  // 回退 XML 毛玻璃
        }
    }

    /**
     * 滑块本体：纯自绘的液态玻璃胶囊（GlassThumb + AGSL）。
     * 采样源 = 页面柔光底 + 导航条胶囊底 + 导航行图标文字（不含滑块自身 → 不递归、无重影）。
     */
    private void installThumbGlass(final GlassThumb t) {
        if (t == null) return;
        GlassThumb.sDarkBake = themeDarkBake();
        t.setBackground(null);
        t.installRim();
        t.setSource(new GlassThumb.Source() {
            /**
             * 背景层：画布已被滑块裁成“当前滑块窗口”并映射到 window 坐标（1px = 1 屏幕像素）。
             * 这里严格按视图在 window 中的真实位置 + scrollY 精确 translate，只画这一块窗口。
             * 重建中 / 新页未完成 layout 一律返回 false → 滑块回退干净玻璃，绝不采旧帧。
             */
            @Override public boolean drawBackdrop(android.graphics.Canvas c) {
                if (rebuilding || navBox == null || navBox.getWidth() <= 0) return false;
                if (stage == null || content == null || pageScroll == null) return false;
                if (renderedTab != tab) return false;                     // 正在换页：旧页还没被替掉
                if (content.isLayoutRequested() || pageScroll.isLayoutRequested()) return false;
                if (pageScroll.getWidth() <= 0 || pageScroll.getHeight() <= 0) return false;
                if (content.getWidth() <= 0 || content.getHeight() <= 0) return false;
                int[] loc = new int[2];
                // ① 页面底（柔光场）：按 stage 在 window 里的真实位置画
                android.graphics.drawable.Drawable bg = stage.getBackground();
                if (bg != null) {
                    stage.getLocationInWindow(loc);
                    int s = c.save();
                    c.translate(loc[0], loc[1]);
                    bg.draw(c);
                    c.restoreToCount(s);
                }
                // ② 滚动内容：pageScroll 在 window 的位置 + content 相对 pageScroll 的偏移
                //    − 当前 scrollX/scrollY，逐帧实时；只画滑块窗口覆盖的那一块（画布已 clipRect）
                pageScroll.getLocationInWindow(loc);
                float cx0 = loc[0] + content.getLeft() - pageScroll.getScrollX();
                float cy0 = loc[1] + content.getTop() - pageScroll.getScrollY();
                int s = c.save();
                c.clipRect(cx0, cy0, cx0 + content.getWidth(), cy0 + content.getHeight());
                c.translate(cx0, cy0);
                boolean ok = true;
                try { content.draw(c); } catch (Throwable t) { ok = false; }
                c.restoreToCount(s);
                return ok;
            }
            /** 导航条胶囊填充底（无描边）：window 坐标 1:1 高清捕获，原位叠加，不折射不色散。 */
            @Override public void drawBar(android.graphics.Canvas c) {
                if (navBox == null || navBox.getWidth() <= 0 || navBox.getHeight() <= 0) return;
                android.graphics.drawable.Drawable fill = navFill();
                if (fill == null) return;
                int[] loc = new int[2];
                navBox.getLocationInWindow(loc);
                int s = c.save();
                c.translate(loc[0], loc[1]);
                fill.setBounds(0, 0, navBox.getWidth(), navBox.getHeight());
                fill.draw(c);
                c.restoreToCount(s);
            }
            /** 导航条白色描边：不进折射/色散采样，由滑块裁在胶囊内 1:1 高清盖在玻璃上（window 坐标）。 */
            @Override public void drawBarStroke(android.graphics.Canvas c) {
                if (navBox == null || navBox.getWidth() <= 0 || navBox.getHeight() <= 0) return;
                android.graphics.drawable.Drawable st = navStroke();
                if (st == null) return;
                int[] loc = new int[2];
                navBox.getLocationInWindow(loc);
                int s = c.save();
                c.translate(loc[0], loc[1]);
                st.setBounds(0, 0, navBox.getWidth(), navBox.getHeight());
                st.draw(c);
                c.restoreToCount(s);
            }
            /** 前景层：导航图标/文字（window 坐标，透明底 1:1 原件，不拆通道不模糊不位移）。 */
            @Override public void drawRow(android.graphics.Canvas c) {
                if (nav == null || nav.getWidth() <= 0 || nav.getHeight() <= 0) return;
                int[] loc = new int[2];
                nav.getLocationInWindow(loc);
                int s = c.save();
                c.translate(loc[0], loc[1]);
                try { nav.draw(c); } catch (Throwable ignored) {}
                c.restoreToCount(s);
            }
        });
        t.invalidate();
    }

    private android.graphics.drawable.Drawable navStrokeDark, navStrokeLight;

    /** 导航条描边单独一张：只画 1.4dp 边框（透明填充），1:1 高清叠在滑块玻璃上，避免被拆成 RGB 横条。 */
    private android.graphics.drawable.Drawable navStroke() {
        boolean dark = themeDarkBake();
        android.graphics.drawable.Drawable cached = dark ? navStrokeDark : navStrokeLight;
        if (cached != null) return cached;
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(Ui.dp(this, 24));
        g.setColor(0x00000000);
        g.setStroke(Ui.dp(this, 1.4f) < 1 ? 1 : Math.round(Ui.dp(this, 1.4f)), dark ? 0x2EFFFFFF : 0xF0FFFFFF);
        if (dark) navStrokeDark = g; else navStrokeLight = g;
        return g;
    }

    private android.graphics.drawable.Drawable navFillDark, navFillLight;

    /**
     * 滑块玻璃采样用的导航条胶囊底：只有填充/渐变，不带 1.4dp 描边。
     * 描边留在真实导航条上（在滑块之下）；样层里若带描边，鼓出后白线横穿滑块会被当成横向色带。
     */
    private android.graphics.drawable.Drawable navFill() {
        boolean dark = themeDarkBake();
        android.graphics.drawable.Drawable cached = dark ? navFillDark : navFillLight;
        if (cached != null) return cached;
        float r = Ui.dp(this, 24);
        GradientDrawable base = new GradientDrawable();
        base.setShape(GradientDrawable.RECTANGLE);
        base.setCornerRadius(r);
        base.setColor(dark ? 0xA60F141C : 0xA6F2F7FF);
        GradientDrawable grad = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0x1FFFFFFF, 0x8A141A26, 0x0DFFFFFF}
                     : new int[]{0x8CFFFFFF, 0x2EF0F8FF, 0x76FFFFFF});
        grad.setShape(GradientDrawable.RECTANGLE);
        grad.setCornerRadius(r);
        android.graphics.drawable.Drawable d = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{base, grad});
        if (dark) navFillDark = d; else navFillLight = d;
        return d;
    }

    private boolean themeDarkBake() { return swapDark != null ? swapDark : Ui.dark; }

    /** 底部导航实际占的高度：胶囊 48 + 下间距 16 + 系统导航栏安全区 + 24 余量。 */
    private int navReserved() {
        return Ui.dp(this, 48 + 16 + 24) + Ui.navBarH(this);
    }

    private int navItemW = 0;
    private float navP = 0f;          // 滑块的连续位置，0..2
    private boolean navDragging = false;
    private boolean navMoved = false;
    private boolean navKeepPress = false;    // 点击换页滑行中保持放大，落位后再释放
    private float navDownX = 0f;
    private float navStartP = 0f;
    private float navVelX = 0f;              // 拖动即时速度（px/s）
    private float navLastX = 0f;
    private long navLastT = 0L;
    private android.view.VelocityTracker navVt;
    /** 重建后滑块从哪一格起步（格为单位），让弹簧能把动量接过去。 */
    private static float navSlideFromP = 0f;
    /** 切暗色模式会重建页面，用它把当前标签留住。 */
    private static int lastTab = 0;

    private View buildRoot() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.bg(this));
        pageHost = root;
        particleLayer = null;
        stage = new FrameLayout(this);
        // 采样源要有实底（透明像素会被当成黑色）。底用页面同款四极柔光场：
        // 纯色底会把柔光整块盖死，屏幕上就只剩「一片死色」。
        stage.setBackground(Ui.bg(this));
        stage.setClipChildren(true);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        syncParticleLayer();

        ScrollView sc = Ui.scroll(this);
        pageScroll = sc;
        sc.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) dropPendingScroll();
                return false;                    // 不拦截，正常滚动
            }
        });
        // 手指从卡片上开始拖时上面那个 DOWN 收不到，补一层：只要用户自己滚过，目标就作废
        sc.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int x, int y, int ox, int oy) {
                if (y != oy) dropPendingScroll();
            }
        });
        sc.setFillViewport(true);
        sc.setClipToPadding(false);
        // 滚到顶/底继续拉时，系统的边缘回弹光晕会在状态栏那块画一条实色，
        // 看起来就是「透明状态栏又变不透明了」；直接关掉回弹效果。
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = Ui.col(this);
        int pad = Ui.sidePad(this);
        content.setPadding(pad, Ui.dp(this, 8) + sbInset(), pad, navReserved());
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        stage.addView(sc, new FrameLayout.LayoutParams(-1, -1));

        NavBar bar = new NavBar(this);
        navPlaced = false;               // 新的导航条还没量过，第一次对齐不打动画
        navBox = bar;
        bar.setClipChildren(false);      // 滑块按下会放大，超出部分要能画出来
        bar.setClipToPadding(false);
        bar.setElevation(Ui.dp(this, 3));
        bar.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(MainActivity.this, 24));
            }
        });
        navGlass();
        // 导航条宽度是算出来的（不依赖布局），滑块的宽度/位置建的时候就能摆准，
        // 这样整页重建后第一帧就是最终形状，不会出现「先窄再撑开」的变形。
        int screenW0 = getResources().getDisplayMetrics().widthPixels;
        int navW0 = Math.min(Ui.dp(this, 392), screenW0 - Ui.dp(this, 110));
        navItemW = navW0 / 3;
        navP = tab;
        navThumb = new GlassThumb(this);
        navThumb.setItemW(navItemW);
        installThumbGlass(navThumb);         // 真玻璃采样 + 色散；不行就退回半透明胶囊
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                Math.max(1, navItemW - Ui.dp(this, 12)), -1);
        tlp.setMargins(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        navThumb.jumpTo(tab * (float) navItemW);
        navThumbLp = tlp;
        bar.addView(navThumb, tlp);               // 先进导航条；导航行建好后再拎到最上层（见下）
        {
            // 左边极限：胶囊左沿可以滑出导航条半个滑块；右边极限：贴着条边不出去
            int pillW = Math.max(1, navItemW - Ui.dp(this, 12));
            navThumb.setTravelLimits(-(pillW / 2f) - Ui.dp(this, 6), 2f * navItemW);
        }
        // 整条导航自己接管触摸：子项不抢，按住才能拖着走
        bar.touch = new NavBar.Touch() {
            @Override public boolean on(android.view.MotionEvent e) {
                int a = e.getActionMasked();
                if (a == android.view.MotionEvent.ACTION_DOWN) {
                    bar.animate().cancel();
                    bar.animate().scaleX(0.93f).scaleY(0.93f).setDuration(170)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.1f)).start();
                } else if (a == android.view.MotionEvent.ACTION_UP
                        || a == android.view.MotionEvent.ACTION_CANCEL) {
                    bar.animate().cancel();
                    bar.animate().scaleX(1f).scaleY(1f).setDuration(340)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(2.8f)).start();
                }
                return navTouch(e);
            }
        };

        nav = Ui.row(this);
        String[] names = {"键位", "悬浮窗", "设置"};
        int[] icons = {Ico.GRID, Ico.TARGET, Ico.SLIDERS};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Ui.dp(this, 3), 0, 0);
            Ico ic = new Ico(this, icons[i]);
            item.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19)));
            TextView tv = Ui.text(this, names[i], 9.5f, Ui.FAINT, false);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, Ui.dp(this, 2), 0, 0);
            item.addView(tv);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Accordion.forget();          // 换大页：回来时子项收起
                    navSlideFromP = tab;         // 滑块从原位置弹过去
                    tab = idx; lastTab = idx; render();
                }
            });

            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
            navItems.add(item);
            navIcons.add(ic);
            navLabels.add(tv);
        }
        navBox.addView(nav, new FrameLayout.LayoutParams(-1, -1));
        // 滑块玻璃在导航行之上：它自己采样「页面底 + 导航条底 + 图标文字」后一次性画出，
        // 色散/折射直接作用在图标文字上；画出来是不透明的采样结果，盖住下面未折射的行，不重影。
        if (navThumb != null) navBox.bringChildToFront(navThumb);
        installLiquidNav();
        int navW = navW0;
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(navW, Ui.dp(this, 48),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        nlp.bottomMargin = Ui.dp(this, 16) + Ui.navBarH(this);
        // 只在胶囊底下留一点点渐隐
        View scrim = null;      // 柔光场是连续渐变的，铺一层死色渐隐反而会切出一条边：去掉
        navScrim = scrim;
        android.graphics.drawable.GradientDrawable sg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG & 0x00FFFFFF, Ui.BG});
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, Ui.dp(this, 44), Gravity.BOTTOM);
        root.setClipChildren(false);
        root.addView(navBox, nlp);



        Ui.noScrollbars(root);          // 主页面：页面/方案条/输入框都不显示滚动条
        return root;
    }

    private void updateNav() {
        for (int i = 0; i < navItems.size(); i++) {
            boolean on = i == tab;
            int idle = Ui.dark ? 0xFFD2D8E4 : 0xFF4E5A70;   // 玻璃上未选中项也要看得清
            navIcons.get(i).color(on ? Ui.ACCENT : idle);
            navLabels.get(i).setTextColor(on ? Ui.ACCENT : idle);
            navLabels.get(i).setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (navThumb != null && nav != null) {
            // 只在"还没对齐过"的时候靠布局兜底一次；之后一律走动画，
            // 否则每次重建内容引起的 layout 都会把滑动动画打断成瞬移。
            if (navBox != null && !navPlaced) {
                navBox.laid = new NavBar.Laid() {
                    @Override public void onLaid() {
                        if (navBox != null) navBox.laid = null;
                        if (!navPlaced) placeThumb(false);
                    }
                };
            }
            if (navKeepPress) {
                // 点击换页：等 render 后的布局/滚动归位完成，再由 scheduleClickSlide 启动滑行
            } else {
                final boolean animate = navPlaced;
                nav.post(new Runnable() {
                    @Override public void run() { placeThumb(animate); }
                });
            }
        }
    }

    /** 底部导航的触摸：按下只放大，拖动才跟手，松手才挪到目标格子。 */
    private boolean navTouch(android.view.MotionEvent e) {
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                navDragging = false;
                navMoved = false;
                navDownX = e.getX();
                navStartP = navP;
                navThumb.press(true);            // 一碰就原地鼓出栏外，零延时；长按只保持放大，不滑向手指
                shrinkUnderLens(true);           // 透镜压住的那一项：图标/文字一起缩一点
                navVelX = 0f;
                navLastX = e.getX();
                navLastT = e.getEventTime();
                if (navVt == null) navVt = android.view.VelocityTracker.obtain();
                else navVt.clear();
                navVt.addMovement(e);
                return true;
            case android.view.MotionEvent.ACTION_MOVE:
                if (!navMoved && Math.abs(e.getX() - navDownX) > Ui.dp(this, 6)) {
                    navMoved = true;
                    navDragging = true;
                }
                if (navDragging) {
                    // VelocityTracker 测手速：拉伸/色散/惯性都由它驱动
                    if (navVt == null) navVt = android.view.VelocityTracker.obtain();
                    navVt.addMovement(e);
                    navVt.computeCurrentVelocity(1000, 8000f);
                    float v = navVt.getXVelocity();
                    navVelX = navVelX * 0.35f + v * 0.65f;   // 轻度平滑，避免抖动成锯齿
                    navLastX = e.getX();
                    navLastT = e.getEventTime();
                    // 相对位移：从按下时的位置跟着手指走，不会瞬移
                    float p = navStartP + (e.getX() - navDownX) / navItemW;
                    // 两头允许拖出一点点（越界挤压），松手再由弹簧拉回格子
                    p = Math.max(-0.12f, Math.min(navItems.size() - 1 + 0.12f, p));
                    navP = p;
                    navThumb.dragTo(p * navItemW, navVelX);
                }
                return true;
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL: {
                int t;
                if (navDragging) {
                    // 惯性吸附：target = round(position + velocity * 0.22s)
                    t = navThumb.project(navItems.size());
                } else {
                    float p = navItemW <= 0 ? 0f : (e.getX() - navItemW / 2f) / navItemW;
                    t = Math.round(Math.max(0f, Math.min(navItems.size() - 1, p)));
                }
                boolean wasDrag = navDragging;
                navDragging = false;
                navMoved = false;
                if (navVt != null) { navVt.recycle(); navVt = null; }
                t = Math.max(0, Math.min(navItems.size() - 1, t));
                boolean changed = t != tab;
                boolean keepPress = !wasDrag && changed;   // 点击换页：先完成切页布局，滑行期间保持放大+色散，落位再回落
                if (!keepPress) navThumb.press(false);
                shrinkUnderLens(false);
                // 滑块实际位置会有滞后，取它当前的真实位置当重启点，动量才接得上
                navSlideFromP = navItemW <= 0 ? navP : navThumb.getTranslationX() / navItemW;
                tab = t;
                lastTab = t;
                if (changed) {
                    navKeepPress = keepPress;
                    Accordion.forget();
                    render();                               // 先 render/布局/滚动归位；
                    if (keepPress) scheduleClickSlide();    // 布局完成后再开始滑向目标 tab
                } else {
                    settleThumb();                          // 轻点当前 tab：原地放大回落
                }
                return true;
            }
            default:
                return true;
        }
    }

    /**
     * 底部导航容器：所有触摸都归自己，不派发给子项（否则子项一吃 DOWN 就没法拖动了）。
     */
    /**
     * 只用来放滑块的一层：完全不吃触摸。不然滑块挡在上面会把 DOWN 拦下来，
     * 导航条收不到按下事件，滑块就不会鼓起来（只有没被挡住的边缘能按）。
     */
    static class ThumbLayer extends FrameLayout {
        ThumbLayer(Context c) { super(c); }
        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) { return false; }
    }

    static class NavBar extends FrameLayout {
        interface Touch { boolean on(android.view.MotionEvent e); }
        interface Laid { void onLaid(); }
        Touch touch;
        Laid laid;

        NavBar(Context c) { super(c); }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (laid != null) laid.onLaid();
        }
        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            if (touch != null) return touch.on(e);
            return super.dispatchTouchEvent(e);
        }
    }

    /**
     * 导航胶囊的磨砂底：把胶囊正下方那块内容抓下来、降采样 1/8 再拉回原尺寸
     * （等于一次低成本高斯模糊），垫在玻璃色层下面。
     * 内容从胶囊底下滚过时，就不再是「蓝按钮和胶囊糊在一起」而是被磨成一片柔和色块。
     */
    /**
     * 点击换页滑行：等目标 tab 的 render / 布局 / 滚动归位都完成后再启动弹簧滑行，
     * 避免新页还没量完就滑、或者重建打断后状态卡死（超时兜底）。
     * 滑行期间保持放大 + 色散，到格由 GlassThumb.deferRelease 自动回落 1.0 并淡出色散。
     */
    private void scheduleClickSlide() {
        if (nav == null || navThumb == null) { navKeepPress = false; return; }
        final long t0 = android.os.SystemClock.uptimeMillis();
        nav.postOnAnimation(new Runnable() {
            @Override public void run() {
                if (nav == null || navThumb == null || navItems.isEmpty()) { navKeepPress = false; return; }
                boolean laid = nav.getWidth() > 0
                        && (content == null || (!content.isLayoutRequested() && content.getHeight() > 0))
                        && (pageScroll == null || (!pageScroll.isLayoutRequested()
                            && pageScroll.getWidth() > 0 && pageScroll.getHeight() > 0
                            && pageScroll.getChildCount() > 0 && pageScroll.getChildAt(0).getHeight() > 0));
                boolean timeout = android.os.SystemClock.uptimeMillis() - t0 > 600;
                if (!laid && !timeout) {
                    nav.postOnAnimation(this);
                    return;
                }
                if (!navKeepPress) return;
                navKeepPress = false;
                navThumb.deferRelease();      // 保持放大+色散直到落位
                placeThumb(true);             // 从当前实际位置起步 → 弹簧滑到目标 tab
            }
        });
    }

    /** 把滑块摆到当前页签；animate=false 用于重建/首次布局，直接归位不滑动。 */
    private void placeThumb(boolean animate) {
        if (nav == null || navThumb == null) return;
        int total = nav.getWidth();
        if (total <= 0 || navItems.isEmpty()) return;
        navItemW = total / navItems.size();
        ViewGroup.LayoutParams lp = navThumb.getLayoutParams();
        int want = Math.max(1, navItemW - Ui.dp(this, 12));
        if (lp != null && lp.width != want) {
            lp.width = want;
            navThumb.setLayoutParams(lp);
        }
        navThumb.setItemW(navItemW);
        navKeepPress = false;
        if (animate) {
            navThumb.deferRelease();         // 滑行结束后再回落 1.0 + 色散淡出（拖拽落位由 press(false) 立刻回落）
        } else {
            navThumb.press(false);           // 重建/首次布局：直接归位到常态
        }
        navP = tab;
        float target = tab * (float) navItemW;
        if (animate) {
            // 液态感：从滑块当前真实位置起步，弹簧一路甩过去（落位后 deferRelease 回落）
            float fromX = navThumb.getTranslationX();   // 当前真实位置（每帧随滑块走）
            navThumb.springFrom(fromX, navVelX);
            navThumb.springTo(target, Math.abs(navVelX) > 1200f);
            navVelX = 0f;
            navP = tab;
        } else {
            navThumb.jumpTo(target);         // 重建第一帧直接归位，不滑动
        }
        navSlideFromP = tab;
        navPlaced = true;
    }

    /**
     * 滑块放大时，它底下的导航内容要跟着「被透镜压小」一点：
     * 把当前项（图标+文字整块）缩到 0.92，松手回 1.0。只动 scale，不改布局。
     */
    private void shrinkUnderLens(boolean in) {
        if (navItems.isEmpty()) return;
        int i = Math.max(0, Math.min(navItems.size() - 1, tab));
        View item = navItems.get(i);
        if (item == null) return;
        item.animate().cancel();
        item.animate()
                .scaleX(in ? 0.92f : 1f)
                .scaleY(in ? 0.92f : 1f)
                .setDuration(in ? 170 : 220)
                .setInterpolator(in ? new android.view.animation.DecelerateInterpolator(1.4f)
                        : new android.view.animation.OvershootInterpolator(1.2f))
                .start();
    }

    /** 手指位置换成滑块的 translationX；两端夹住，滑块不会越出导航条。 */
    private float thumbX(float x) {
        if (navItemW <= 0) return 0f;
        float p = (x - navItemW / 2f) / navItemW;
        p = Math.max(0f, Math.min(navItems.size() - 1, p));
        navP = p;
        return p * navItemW;
    }

    /** 松手后回到当前标签，顺便把放大的滑块收回去。 */
    private void settleThumb() {
        if (navThumb == null) return;
        // 位置不变时也让弹簧自己收：残留速度继续形变，急停能看到短暂过冲/压缩
        navThumb.springTo(tab * (float) navItemW, Math.abs(navVelX) > 1200f);
        navP = tab;
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        // 以前这里无条件 recreate()：系统配对框返回、深浅色/字体/窗口尺寸等任意配置抖动
        // 都会把整个 Activity 拆了重建 —— 新实例的 ScrollView 从 0 开始，页面就跳回顶部。
        // 只有「旋转 / 改显示大小 / 改字体大小」真的需要重建，其余就地重绘，滚动位置保住。
        boolean layoutChanged =
                (lastOrientation != Configuration.ORIENTATION_UNDEFINED
                        && cfg.orientation != lastOrientation)
                        || (lastDensityDpi > 0 && cfg.densityDpi != lastDensityDpi)
                        || (lastFontScale > 0f && Math.abs(cfg.fontScale - lastFontScale) > 0.01f);
        lastOrientation = cfg.orientation;
        lastDensityDpi = cfg.densityDpi;
        lastFontScale = cfg.fontScale;
        if (layoutChanged) {
            recreate();
            return;
        }
        Ui.applyTheme(this);
        applySystemBars();
        render();
    }

    private void render() {
        if (content == null) return;
        Ui.applyTheme(this);   // 从「按键颜色」回来时立刻换色
        // 同一个页签重绘（回前台、配对变化、权限返回…）要守住滚动位置：
        // content 清空时 ScrollView 会把 scrollY 夹成 0，所以先记住再放回去。
        // 换页签才从顶部开始。
        final boolean samePage = renderedTab == tab && pageScroll != null;
        final int idx = Math.max(0, Math.min(2, tab));
        final int liveY = pageScroll == null ? 0 : pageScroll.getScrollY();
        int kept = samePage ? liveY : 0;
        if (kept == 0 && heldScroll[idx] > 0) {
            kept = heldScroll[idx];                 // 现场已被夹成 0，用进后台时记的数
        }
        heldScroll[idx] = -1;                       // 只用一次
        if (kept == 0 && pendingRestoreTab == idx && pendingRestoreY > 0) {
            kept = pendingRestoreY;                 // 同一页签的连环重绘，沿用上一轮目标
        }
        if (kept > 0) {
            pendingRestoreY = kept;
            pendingRestoreTab = idx;
        } else if (pendingRestoreTab != idx) {
            pendingRestoreY = -1;
            pendingRestoreTab = -1;
        }
        final int keepY = kept;
        rebuilding = true;
        content.removeAllViews();
        if (tab == 0) pageKeys();
        else if (tab == 1) pageOverlay();
        else pageSettings();
        rebuilding = false;
        updateNav();
        Ui.noScrollbars(content);
        lastOv = OverlayService.I != null && Cfg.overlayOn(this);
        renderedTab = tab;
        if (navThumb != null) navThumb.invalidate();   // tab 变了：立刻作废旧帧，等新页布局好再折射
        scrollGen++;
        Diag.add("render tab=" + tab + " live=" + liveY + " keep=" + keepY
                + " by=" + caller());
        if (keepY > 0) restoreScrollSoon(pageScroll, keepY, scrollGen);
    }

    /** 用户自己动了页面：作废待还原的目标，之后的重绘不再把它拉回去。 */
    private void dropPendingScroll() {
        pendingRestoreY = -1;
        pendingRestoreTab = -1;
    }

    /** 找出调用 render 的那个方法，诊断日志用。 */
    private String caller() {
        try {
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            for (StackTraceElement e : st) {
                String cn = e.getClassName();
                if (cn.endsWith("MainActivity") && !"render".equals(e.getMethodName())
                        && !"caller".equals(e.getMethodName())) {
                    return e.getMethodName() + ":" + e.getLineNumber();
                }
            }
        } catch (Throwable ignored) {}
        return "?";
    }

    /**
     * 重建后把滚动位置放回去。不能只 scrollTo 一次：重建那一帧内容还没量完，
     * ScrollView 会把 scrollY 夹回 0，所以按帧重试到内容够高为止（最多 800ms）。
     */
    private void restoreScrollSoon(final ScrollView ns, final int y, final int gen) {
        if (ns == null || y <= 0) return;
        final long deadline = SystemClock.uptimeMillis() + 800;
        final Runnable[] task = new Runnable[1];
        task[0] = new Runnable() {
            @Override public void run() {
                if (gen != scrollGen) return;                 // 期间换了页签/又重绘，放弃
                if (ns.getParent() == null) return;
                View child = ns.getChildCount() > 0 ? ns.getChildAt(0) : null;
                int h = child == null ? 0 : child.getHeight();
                int viewport = ns.getHeight();
                if (h - viewport >= y) {
                    ns.scrollTo(0, y);
                    Diag.add("scroll back y=" + y + " h=" + h);
                    dropPendingScroll();          // 已归位：目标只用一次
                    return;
                }
                if (SystemClock.uptimeMillis() < deadline) {
                    ns.postDelayed(task[0], 16);
                } else {
                    ns.scrollTo(0, Math.max(0, Math.min(y, Math.max(0, h - viewport))));
                    dropPendingScroll();
                }
            }
        };
        ns.post(task[0]);
    }

    // ---------------- 键位页 ----------------

    private void pageKeys() {
        pagePad(1400);
        boolean wide = Ui.wide(this);
        LinearLayout left = Ui.col(this);
        LinearLayout right = Ui.col(this);
        if (wide) {
            LinearLayout wrap = Ui.row(this);
            wrap.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1f);
            l2.leftMargin = Ui.dp(this, 16);
            wrap.addView(left, l1);
            wrap.addView(right, l2);
            content.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        } else {
            content.addView(left, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout a = left;
        LinearLayout b = wide ? right : left;

        header(a, "键位");
        boolean a11y = a11yOn();
        boolean active = a11y && (!Cfg.actShizuku(this)
                || ShizukuActivation.state(this) == ShizukuActivation.State.READY);
        boolean ov = Settings.canDrawOverlays(this);
        boolean no = notifOn();
        int missing = (active ? 0 : 1) + (ov ? 0 : 1) + (no ? 0 : 1);

        boolean ready = missing == 0;
        // 全屏只留这一块「主角卡」：玻璃内部透一层翡翠/琥珀柔光（二八法则的那 20%）
        LinearLayout banner = Ui.cardHero(this, ready ? 0xFF10B981 : 0xFFF59E0B);
        banner.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        LinearLayout brow = Ui.row(this);
        View badge = new View(this);
        badge.setBackground(Ui.round(ready ? Ui.GREEN : Ui.AMBER, 24, this, 0, 0));
        FrameWrap badgeWrap = new FrameWrap(this, badge, new Ico(this, ready ? Ico.CHECK : Ico.INFO).color(Color.WHITE));
        brow.addView(badgeWrap, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout bcol = Ui.col(this);
        bcol.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView bt = Ui.text(this, ready ? "全部就绪" : "还差 " + missing + " 项", 21, Ui.INK, true);
        TextView bs = Ui.text(this, ready ? "激活方式、悬浮窗、通知都开好了" : "点下面的卡片逐项开启", 11, ready ? 0xFF2E7D4E : 0xFF8A6A1F, false);
        bs.setPadding(0, Ui.dp(this, 2), 0, 0);
        bcol.addView(bt);
        bcol.addView(bs);
        brow.addView(bcol, new LinearLayout.LayoutParams(0, -2, 1));
        banner.addView(brow);
        a.addView(banner, new LinearLayout.LayoutParams(-1, -2));

        a.addView(permsCard(active, ov, no));
        if (!Cfg.actShizuku(this)) {
            LinearLayout conflict = conflictHintCard();
            LinearLayout.LayoutParams conflictLp = new LinearLayout.LayoutParams(-1, -2);
            conflictLp.topMargin = Ui.dp(this, 12);
            a.addView(conflict, conflictLp);
        }
        if (!a11y && !Cfg.actShizuku(this)) a.addView(restrictedHint());

        a.addView(Ui.section(this, "悬浮窗"));
        a.addView(overlayQuickCard());

        List<MapItem> all = Cfg.items(this);
        Map<String, List<MapItem>> groups = new LinkedHashMap<>();
        for (MapItem m : all) {
            if (m.kind == MapItem.KIND_JOY || m.kind == MapItem.KIND_VIEW) continue;
            if (m.kind == MapItem.KIND_KEY && m.dir > 0) continue;
            if (m.pkgs == null || m.pkgs.trim().length() == 0) {
                addGroup(groups, "", m);
            } else {
                for (String s : m.pkgs.split(",")) {
                    String p = s.trim();
                    if (p.length() > 0) addGroup(groups, p, m);
                }
            }
        }
        for (String k : Cfg.knownPkgs(this)) {
            if (k.equals(getPackageName())) continue;
            if (!groups.containsKey(k)) groups.put(k, new ArrayList<MapItem>());
        }
        final List<String> order = new ArrayList<>(groups.keySet());
        Collections.sort(order, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                if (a.length() == 0) return 1;
                if (b.length() == 0) return -1;
                return appLabel(a).compareToIgnoreCase(appLabel(b));
            }
        });
        b.addView(Ui.section(this, groups.isEmpty() ? "应用" : "应用 · " + groups.size()));
        if (groups.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 26));
            empty.addView(new Ico(this, Ico.KEY).color(0xFFC9C5E2),
                    new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
            TextView t = Ui.text(this, "还没有键位", 15, Ui.INK, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 10), 0, 0);
            TextView s = Ui.text(this, "在游戏里用悬浮球添加，或点下面选择一个应用", 11, Ui.SUB, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, Ui.dp(this, 3), 0, 0);
            empty.addView(t);
            empty.addView(s);
            b.addView(empty);
        } else {
            for (String p : order) b.addView(appGroupCard(p, groups.get(p)));
        }

        LinearLayout addRow = Ui.row(this);
        TextView addApp = Ui.button(this, "＋ 添加键位", true, 52);
        addApp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(MainActivity.this, v,
                        new Intent(MainActivity.this, AppPickerActivity.class).putExtra("single", true),
                        REQ_APP_PICK);
            }
        });
        addRow.addView(addApp, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = Ui.dp(this, 14);
        b.addView(addRow, alp);

        TextView tip = Ui.text(this, "仅限单机或自用，联机竞技有封号风险", 10.5f, Ui.RED, false);
        tip.setPadding(0, Ui.dp(this, 14), 0, 0);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        b.addView(tip);
    }


    private void addGroup(Map<String, List<MapItem>> g, String pkg, MapItem m) {
        List<MapItem> list = g.get(pkg);
        if (list == null) {
            list = new ArrayList<>();
            g.put(pkg, list);
        }
        list.add(m);
    }

    private View appGroupCard(final String pkg, final List<MapItem> all) {
        List<MapItem> list = new ArrayList<>();
        for (MapItem m : all) if (Cfg.active(m, this, pkg)) list.add(m);
        List<String> layers = Cfg.layouts(this, pkg);
        String actLayout = Cfg.activeLayout(this, pkg);
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        row.addView(appIcon(pkg), new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, pkg.length() == 0 ? "全部应用" : appLabel(pkg), 15, Ui.INK, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        TextView s = Ui.text(this, (list.isEmpty() ? "「" + actLayout + "」还是空的"
                : list.size() + " 个键位") + (layers.size() > 1 ? " · " + layers.size() + " 套方案" : ""),
                10.5f, Ui.SUB, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        LinearLayout chips = Ui.row(this);
        chips.setPadding(0, Ui.dp(this, 6), 0, 0);
        int max = Math.min(6, list.size());
        for (int i = 0; i < max; i++) {
            String label = list.get(i).title();
            if (label.length() > 3) label = label.substring(0, 3);
            TextView chip = Ui.pill(this, label, Ui.softInk(), 0x00000000);
            chip.setBackground(Ui.softSurface(this, 9));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.rightMargin = Ui.dp(this, 5);
            chips.addView(chip, clp);
        }
        if (list.size() > max) {
            TextView more = Ui.pill(this, "+" + (list.size() - max), Ui.softInk(), 0x00000000);
            more.setBackground(Ui.softSurface(this, 9));
            chips.addView(more);
        }
        col.addView(t);
        col.addView(s);
        col.addView(chips);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // 续接：同一个窗口里把详情页铺成 overlay，列表卡直接变成详情头卡飞过去。
                // 没有窗口切换，所以不会有黑屏/两张卡/落点偏；用不了再退回缩放转场。
                if (HeroOverlay.open(MainActivity.this, card, pkg)) return;
                Intent keysIntent = new Intent(MainActivity.this, AppKeysActivity.class)
                        .putExtra("pkg", pkg);
                Zoom.start(MainActivity.this, v, keysIntent);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                KfDialog.message(MainActivity.this, false,
                        "删除「" + (pkg.length() == 0 ? "全部应用" : appLabel(pkg)) + "」的所有键位？",
                        "只删这个应用下的键位，其他应用不受影响。",
                        "删除", new KfDialog.Action() {
                            @Override public void run() {
                                List<MapItem> all = Cfg.items(MainActivity.this);
                                for (int i = all.size() - 1; i >= 0; i--) {
                                    if (Cfg.inPkg(all.get(i), pkg)) all.remove(i);
                                }
                                Cfg.saveItems(MainActivity.this, all);
                                Cfg.removeKnown(MainActivity.this, pkg);
                                if (MapService.I != null) MapService.I.reload();
                                render();
                            }
                        }, "取消", null);
                return true;
            }
        });
        return card;
    }

    private View appIcon(String pkg) {
        if (pkg.length() == 0) {
            TextView tv = Ui.text(this, "全", 17, Ui.onGlass(Ui.ACCENT), true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGlassBg(this, 12));
            return tv;
        }
        try {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return iv;
        } catch (Throwable t) {
            String s = appLabel(pkg);
            TextView tv = Ui.text(this, s.length() > 0 ? s.substring(0, 1) : "?", 17, Ui.onGlass(Ui.ACCENT), true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.accentGlassBg(this, 12));
            return tv;
        }
    }
    private String appLabel(String pkg) {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    /** 大屏时按最大宽度留白，手机沿用原来的居中列。 */
    private void pagePad(int maxDp) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int pad;
        if (Ui.wide(this)) {
            pad = Math.max(Ui.dp(this, 20), (sw - Ui.dp(this, maxDp)) / 2);
        } else {
            pad = Ui.sidePad(this);
        }
        content.setPadding(pad, Ui.dp(this, 8) + sbInset(), pad, navReserved());
    }

    // 主题开关角度接力：切完主题重建视图后，新开关接着把没转完的角度转完
    private boolean ttEnter;
    private float ttRot, ttRemainDeg, ttProgress;
    private long ttRemainMs;

    private void header(LinearLayout into, String title) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(this, title, 34, Ui.INK, true);
        t.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        final ThemeToggleView tt = new ThemeToggleView(this);
        tt.setOnToggleListener(new ThemeToggleView.OnToggleListener() {
            @Override public void onToggleConfirmed(ThemeToggleView v, float rot, float remainDeg,
                                                    long remainMs, float progress) {
                ttEnter = true;
                ttRot = rot;
                ttRemainDeg = remainDeg;
                ttRemainMs = remainMs;
                ttProgress = progress;
                Cfg.setBool(MainActivity.this, "dark_mode", !wantDark());   // 以配置里的意图为准，连点才不会被吃掉
                applyThemeLive(v);
            }
        });
        row.addView(tt, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        if (ttEnter) {
            // 同步接管旋转：挂上去就设好角度，避免第一帧画在 0° 再跳过去
            ttEnter = false;
            tt.playEnterFromConfirm(ttRot, ttRemainDeg, ttRemainMs, ttProgress);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 18);
        into.addView(row, lp);
    }

    private LinearLayout conflictHintCard() {
        LinearLayout note = Ui.card(this);
        note.setBackground(Ui.round(0xFFFFF8EA, 18, this, 0xFFF0DFBC, 1));
        TextView nt = Ui.text(this, "关于按键冲突", 13, 0xFF7A5A12, true);
        TextView ns = Ui.text(this, "单键的按住/松开是精确的。两个键叠在一起时，Android 无障碍注入必须先取消手势再重按，先按住的键会有一次极短的中断——这是系统限制，不是键位的锅。",
                10.5f, 0xFF8A6A1F, false);
        ns.setLineSpacing(Ui.dp(this, 3), 1f);
        note.addView(nt);
        note.addView(ns);
        return note;
    }

    private boolean hasBtConnect() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        try {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void askBtPermission() {
        btPermAsked = true;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            }
        } catch (Throwable ignored) {}
    }

    private String btName(BluetoothDevice d) {
        if (d == null) return "";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                String a = d.getAlias();
                if (a != null && a.length() > 0) return a;
            }
        } catch (Throwable ignored) {}
        try {
            String n = d.getName();
            if (n != null && n.length() > 0) return n;
        } catch (Throwable ignored) {}
        try { return d.getAddress(); } catch (Throwable t) { return "蓝牙设备"; }
    }

    private boolean btConnected(BluetoothDevice d, BluetoothManager bm) {
        if (d == null) return false;
        if (bm != null) {
            int[] profiles = {
                    BluetoothProfile.GATT, BluetoothProfile.GATT_SERVER,
                    BluetoothProfile.A2DP, BluetoothProfile.HEADSET,
                    BluetoothProfile.HID_DEVICE
            };
            for (int p : profiles) {
                try {
                    if (bm.getConnectionState(d, p) == BluetoothProfile.STATE_CONNECTED) return true;
                } catch (Throwable ignored) {}
            }
        }
        try {
            java.lang.reflect.Method m = d.getClass().getMethod("isConnected");
            Object r = m.invoke(d);
            if (r instanceof Boolean && (Boolean) r) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    private View pairedDevicesCard() {
        devRows.clear();                 // 每次重建都重新登记行槽位
        LinearLayout card = Ui.card(this);
        if (!hasBtConnect()) {
            boolean rationale = false;
            try {
                rationale = shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT);
            } catch (Throwable ignored) {}
            if (!btPermAsked && !rationale) askBtPermission();
            TextView s = Ui.text(this, "需要蓝牙权限才能显示已配对设备。", 11.5f, Ui.SUB, false);
            s.setPadding(0, 0, 0, Ui.dp(this, 10));
            card.addView(s);
            TextView btn = Ui.button(this, "允许查看", true, 44);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { askBtPermission(); }
            });
            card.addView(btn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
            return card;
        }
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = null;
        try { adapter = bm == null ? null : bm.getAdapter(); } catch (Throwable ignored) {}
        if (adapter == null) {
            card.addView(Ui.text(this, "本机没有蓝牙适配器", 12, Ui.FAINT, false));
            return card;
        }
        boolean enabled = false;
        try { enabled = adapter.isEnabled(); } catch (Throwable ignored) {}
        Set<BluetoothDevice> bonded = null;
        boolean readFailed = false;
        try {
            bonded = adapter.getBondedDevices();
        } catch (Throwable t) {
            readFailed = true;
        }
        if (!enabled) {
            TextView tip = Ui.text(this, "蓝牙未开启，已配对设备可能显示不全。", 10.5f, Ui.SUB, false);
            tip.setPadding(0, 0, 0, Ui.dp(this, 6));
            card.addView(tip);
        }
        if (bonded == null || bonded.isEmpty()) {
            TextView empty = Ui.text(this, readFailed ? "无法读取已配对设备，请检查蓝牙权限" : "还没有已配对的设备",
                    12, Ui.FAINT, false);
            empty.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
            card.addView(empty);
            return card;
        }
        List<BluetoothDevice> list = new ArrayList<>(bonded);
        final Set<BluetoothDevice> connected = new HashSet<>();
        for (BluetoothDevice d : list) if (btConnected(d, bm)) connected.add(d);
        final java.util.HashMap<BluetoothDevice, String> names = new java.util.HashMap<>();
        for (BluetoothDevice d : list) names.put(d, btName(d));
        Collections.sort(list, new Comparator<BluetoothDevice>() {
            @Override public int compare(BluetoothDevice a, BluetoothDevice b) {
                boolean ca = connected.contains(a), cb = connected.contains(b);
                if (ca != cb) return ca ? -1 : 1;
                String na = names.get(a), nb = names.get(b);
                if (na == null) na = "";
                if (nb == null) nb = "";
                return na.compareToIgnoreCase(nb);
            }
        });
        boolean first = true;
        for (BluetoothDevice d : list) {
            if (!first) card.addView(divider());
            first = false;
            boolean on = connected.contains(d);
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = Ui.text(this, names.get(d), 13, Ui.INK, true);
            name.setSingleLine(true);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            FrameLayout slot = new FrameLayout(this);
            int lv0 = btBattery(d);
            slot.setTag(on + "/" + lv0);
            slot.addView(deviceBadge(on, lv0));
            row.addView(slot, new LinearLayout.LayoutParams(-2, -2));
            devRows.add(new Object[]{d, slot});
            card.addView(row);
        }
        return card;
    }

    /**
     * 每台设备只给一个状态徽标，避免「电量未知 + 未连接」两个胶囊并排糊成一团：
     * 未连接 → 暖红胶囊 + 断连圆点；已连接 → 绿/红电量；已连接但读不到电量 → 虚线弱化的「电量未知」。
     */
    private View deviceBadge(boolean on, int lv) {
        LinearLayout b = Ui.row(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        int px = Ui.dp(this, 8), py = Ui.dp(this, 3);
        b.setPadding(px, py, px, py);
        if (!on) {
            b.setBackground(Ui.round(Ui.dark ? 0xFF2B1D20 : 0xFFFBEBEC, 9, this,
                    Ui.dark ? 0x3DFF7A7A : 0xFFF0C9CC, 1));
            addBadgeDot(b, Ui.dark ? 0xFFE07070 : 0xFFCB5A5F);
            b.addView(Ui.text(this, "未连接", 10, Ui.dark ? 0xFFE08A8A : 0xFFB5565B, true));
            return b;
        }
        if (lv >= 0) {
            boolean good = lv > 20;
            b.setBackground(Ui.round(good ? Ui.GREEN_BG : Ui.RED_BG, 9, this, 0, 0));
            addBadgeDot(b, good ? Ui.GREEN : Ui.RED);       // 已连接：电量左侧的小圆点
            addBadgeIco(b, Ico.BATTERY, good ? Ui.GREEN : Ui.RED);
            b.addView(Ui.text(this, lv + "%", 10, good ? Ui.GREEN : Ui.RED, true));
            return b;
        }
        // 已连接但拿不到电量：绿点表示连接状态，虚线电池+半透明灰字表示电量信息
        int weak = Ui.dark ? 0x8A9D9DAC : 0x8A6B6B7A;
        b.setBackground(Ui.dashed(Ui.dark ? 0x16232329 : 0x0D000000, 9, this,
                Ui.dark ? 0x4D9D9DAC : 0x406B6B7A, 1));
        addBadgeDot(b, Ui.GREEN);
        addBadgeIco(b, Ico.BATTERY, weak);
        b.addView(Ui.text(this, "电量未知", 10, weak, false));
        return b;
    }

    private void addBadgeDot(LinearLayout into, int color) {
        View dot = new View(this);
        dot.setBackground(Ui.round(color, 3, this, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 5), Ui.dp(this, 5));
        lp.rightMargin = Ui.dp(this, 5);
        into.addView(dot, lp);
    }

    private void addBadgeIco(LinearLayout into, int type, int color) {
        Ico ic = new Ico(this, type).color(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 13), Ui.dp(this, 13));
        lp.rightMargin = Ui.dp(this, 4);
        into.addView(ic, lp);
    }

    /** 蓝牙设备电量：能拿到返回 0~100，拿不到返回 -1。 */
    private int btBattery(BluetoothDevice d) {
        if (d == null) return -1;
        try {
            // 系统隐藏接口，能取到就用（多数 ROM 需要 BLUETOOTH_CONNECT）
            java.lang.reflect.Method m = d.getClass().getMethod("getBatteryLevel");
            Object v = m.invoke(d);
            if (v instanceof Integer) {
                int lv = (Integer) v;
                if (lv >= 0 && lv <= 100) return lv;
            }
        } catch (Throwable ignored) {}
        // 取不到就查系统广播缓存过的值
        try {
            return Cfg.sp(this).getInt("bat_" + d.getAddress(), -1);
        } catch (Throwable ignored) {}
        return -1;
    }

    /** 监听系统的蓝牙电量广播，收到就缓存并刷新列表。 */
    private void registerBatteryReceiver() {
        try {
            batReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, android.content.Intent it) {
                    try {
                        BluetoothDevice dev = it.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                        int lv = it.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1);
                        if (dev == null) { refreshDeviceBadges(); return; }
                        if (lv >= 0 && lv <= 100) {
                            Cfg.sp(MainActivity.this).edit()
                                    .putInt("bat_" + dev.getAddress(), lv).apply();
                        }
                        devRowsDirty = true;
                        refreshDeviceBadges();
                    } catch (Throwable ignored) {}
                }
            };
            android.content.IntentFilter f =
                    new android.content.IntentFilter("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
            f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(batReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(batReceiver, f);
            }
        } catch (Throwable ignored) {}
    }

    /** 配对新设备 / 删掉设备时，只把这张卡片换掉，页面滚动位置保持不动。 */
    private void rebuildDeviceCardInPlace() {
        if (devCardHost == null) return;
        final int keep = pageScroll == null ? 0 : pageScroll.getScrollY();
        devRows.clear();
        View card = pairedDevicesCard();
        devCardHost.removeAllViews();
        devCardHost.addView(card);
        if (pageScroll != null && keep > 0) Ui.stickScroll(pageScroll, keep);
        devRowsDirty = false;
    }

    /** 只重算每台设备的连接状态和电量，原地替换徽标——不闪、不跳滚动位置。 */
    void refreshDeviceBadges() {
        if (devRows.isEmpty()) return;
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = null;
        try { adapter = bm == null ? null : bm.getAdapter(); } catch (Throwable ignored) {}
        // 新配对 / 删掉设备时行数会变，这时才需要整页重建
        int bondedCount = -1;
        try {
            Set<BluetoothDevice> bonded = adapter == null ? null : adapter.getBondedDevices();
            if (bonded != null) bondedCount = bonded.size();
        } catch (Throwable ignored) {}
        if (bondedCount >= 0 && bondedCount != devRows.size()) {
            rebuildDeviceCardInPlace();
            return;
        }
        for (Object[] pair : devRows) {
            BluetoothDevice d = (BluetoothDevice) pair[0];
            FrameLayout slot = (FrameLayout) pair[1];
            if (d == null || slot == null) continue;
            boolean on = btConnected(d, bm);
            int lv = btBattery(d);
            String sig = on + "/" + lv;
            if (sig.equals(slot.getTag())) continue;      // 没变就不动，省得一直重绘
            slot.setTag(sig);
            slot.removeAllViews();
            slot.addView(deviceBadge(on, lv));
        }
        devRowsDirty = false;
    }

    private void registerShizukuListeners() {
        if (shizukuListeners) return;
        try {
            Shizuku.addBinderReceivedListenerSticky(shizukuReceivedListener);
            Shizuku.addBinderDeadListener(shizukuDeadListener);
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener);
            shizukuListeners = true;
        } catch (Throwable ignored) {}
    }

    private String activationSubtitle(boolean a11y) {
        boolean shizuku = Cfg.actShizuku(this);
        if (a11y) return shizuku ? "Shizuku 激活 · 已就绪（Shizuku 注入）" : "无障碍激活 · 已就绪";
        if (!shizuku) return "无障碍激活 · 未开启，点此选择/激活";
        ShizukuActivation.State st = ShizukuActivation.state(this);
        if (st == ShizukuActivation.State.NOT_INSTALLED) return "Shizuku 激活 · 未安装";
        if (st == ShizukuActivation.State.NOT_RUNNING) return "Shizuku 激活 · 服务未启动";
        if (st == ShizukuActivation.State.VERSION_TOO_LOW) return "Shizuku 激活 · 版本过低";
        if (st == ShizukuActivation.State.NO_PERMISSION) return "Shizuku 激活 · 未授权";
        return shizukuBusy ? "Shizuku 激活中…" : "Shizuku 激活 · 待开启";
    }

    private void dismissActDialog() {
        if (actDialog != null) {
            try { actDialog.dismiss(); } catch (Throwable ignored) {}
            actDialog = null;
        }
    }

    private Dialog showActDialog(View content) {
        dismissActDialog();
        final Dialog d = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        d.setContentView(content);
        d.setCanceledOnTouchOutside(true);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface dialog) {
                if (actDialog == d) actDialog = null;
            }
        });
        d.setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
            @Override public void onCancel(android.content.DialogInterface dialog) {
                activeFlow = "";
                flowSeq++;
            }
        });
        d.show();
        try {
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                int max = Ui.dp(this, 430);
                int width = Math.min(max, getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 40));
                w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            }
        } catch (Throwable ignored) {}
        actDialog = d;
        return d;
    }

    private LinearLayout actCard() {
        LinearLayout c = Ui.col(this);
        c.setBackground(Ui.sheet(this, 26));
        c.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 14));
        return c;
    }

    private TextView actTitle(String s) { return Ui.text(this, s, 22, Ui.INK, true); }

    private TextView actSub(String s) {
        TextView t = Ui.text(this, s, 11.5f, Ui.SUB, false);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        return t;
    }

    private void actGap(LinearLayout c, int dp) { c.addView(Ui.gap(this, dp)); }

    private LinearLayout.LayoutParams actLp(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, top);
        lp.bottomMargin = Ui.dp(this, bottom);
        return lp;
    }

    private void actTap(View v, final Runnable r) {
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { r.run(); }
        });
    }

    private TextView actLink(String label, int color, final Runnable r) {
        TextView t = Ui.text(this, label, 13, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 8));
        actTap(t, r);
        return t;
    }

    private LinearLayout actOption(int icon, String title, String badge, String desc,
                                   boolean current, final Runnable tap) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13));
        actTap(card, tap);
        LinearLayout row = Ui.row(this);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.round(Ui.LAV, 12, this, 0, 0));
        box.addView(new Ico(this, icon).color(Ui.ACCENT),
                new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        row.addView(box, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);
        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(Ui.text(this, title, 15, Ui.INK, true));
        if (current) {
            TextView cur = Ui.pill(this, "当前使用中", 0xFF2E7D4E, Ui.GREEN_BG);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.leftMargin = Ui.dp(this, 8);
            titleRow.addView(cur, clp);
        }
        col.addView(titleRow);
        TextView b = Ui.text(this, badge, 10, Ui.ACCENT, true);
        b.setPadding(0, Ui.dp(this, 3), 0, 0);
        col.addView(b);
        TextView d = Ui.text(this, desc, 10.5f, Ui.SUB, false);
        d.setLineSpacing(Ui.dp(this, 2), 1f);
        d.setPadding(0, Ui.dp(this, 4), 0, 0);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        card.addView(row);
        return card;
    }

    private void actFooter(LinearLayout c, final boolean allowBack) {
        LinearLayout row = Ui.row(this);
        if (allowBack) {
            TextView back = actLink("返回选择", Ui.ACCENT, new Runnable() {
                @Override public void run() {
                    activeFlow = "";
                    flowSeq++;
                    dismissActDialog();
                    showActivationDialog();
                }
            });
            row.addView(back, new LinearLayout.LayoutParams(0, -2, 1));
        }
        TextView cancel = actLink("取消", Ui.SUB, new Runnable() {
            @Override public void run() {
                activeFlow = "";
                flowSeq++;
                dismissActDialog();
            }
        });
        row.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(row, actLp(10, 0));
    }

    private void addActButton(LinearLayout c, TextView b, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        lp.topMargin = Ui.dp(this, top);
        c.addView(b, lp);
    }

    private void showActivationDialog() {
        LinearLayout c = actCard();
        c.addView(actTitle("选择激活方式"));
        TextView sub = actSub("两种方式任选其一即可；Shizuku 为可选高级路径，不开也能使用基础映射功能。");
        c.addView(sub, actLp(6, 14));
        final boolean a11y = a11yOn();
        boolean curShizuku = a11y && Cfg.actShizuku(this);
        boolean curA11y = a11y && !Cfg.actShizuku(this);
        LinearLayout a = actOption(Ico.SHIELD, "无障碍激活", "基础方案 · 无需额外安装",
                "跳转到系统无障碍设置，手动开启键流的无障碍服务。", curA11y,
                new Runnable() { @Override public void run() { startA11yFlow(); } });
        c.addView(a);
        actGap(c, 10);
        LinearLayout s = actOption(Ico.KEY, "Shizuku 激活", "高级方案 · 需安装 Shizuku 应用",
                "用 Shizuku 自动开启无障碍服务；需要先安装并启动 Shizuku。", curShizuku,
                new Runnable() { @Override public void run() { startShizukuFlow(); } });
        c.addView(s);
        TextView cancel = actLink("取消", Ui.SUB, new Runnable() {
            @Override public void run() {
                activeFlow = "";
                flowSeq++;
                dismissActDialog();
            }
        });
        c.addView(cancel, actLp(10, 0));
        showActDialog(c);
    }

    private void markActivated(String mode, String title, String message) {
        activeFlow = "";
        visitedShizukuApp = false;
        Cfg.setString(this, "act_mode", mode);
        if (MapService.I != null) MapService.I.onActivationChanged();
        render();
        showActivationSuccess(title, message);
    }

    private void showActivationSuccess(String title, String message) {
        LinearLayout c = actCard();
        View badge = new View(this);
        badge.setBackground(Ui.round(Ui.GREEN, 26, this, 0, 0));
        FrameWrap fw = new FrameWrap(this, badge, new Ico(this, Ico.CHECK).color(Color.WHITE));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52));
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        blp.bottomMargin = Ui.dp(this, 10);
        c.addView(fw, blp);
        TextView t = actTitle(title);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView s = actSub(message);
        s.setGravity(Gravity.CENTER);
        c.addView(s, actLp(6, 0));
        TextView done = Ui.button(this, "完成", true, 48);
        actTap(done, new Runnable() { @Override public void run() { dismissActDialog(); } });
        addActButton(c, done, 16);
        showActDialog(c);
    }

    private void startA11yFlow() {
        activeFlow = Cfg.ACT_A11Y;
        visitedShizukuApp = false;
        flowSeq++;
        dismissActDialog();
        if (a11yOn()) {
            markActivated(Cfg.ACT_A11Y, "无障碍激活已就绪", "键流的无障碍服务已开启，按键映射可以用了。");
            return;
        }
        showA11yGuide();
    }

    private boolean openA11ySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Notif.toast(this, "在列表里找到「键流」并打开");
            return true;
        } catch (Throwable t) {
            Notif.toast(this, "打不开系统无障碍设置");
            return false;
        }
    }

    private void openA11ySettingsFlow() {
        dismissActDialog();
        awaitingA11y = true;
        if (!openA11ySettings()) awaitingA11y = false;
    }

    private void openAppDetails() {
        awaitingA11y = true;
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            awaitingA11y = false;
            Notif.toast(this, "打不开应用信息页");
        }
    }

    private void showA11yGuide() {
        LinearLayout c = actCard();
        c.addView(actTitle("无障碍激活"));
        TextView s = actSub("无障碍激活需要开启本应用的无障碍服务。开启后键流才能拦截按键并注入触摸。");
        c.addView(s, actLp(6, 10));
        TextView next = actSub("下一步：点「去开启无障碍」，在系统列表里找到「键流」并打开开关。部分厂商路径是 设置 → 更多设置 → 无障碍。");
        next.setTextColor(Ui.AMBER);
        c.addView(next, actLp(0, 0));
        TextView go = Ui.button(this, "去开启无障碍", true, 48);
        actTap(go, new Runnable() { @Override public void run() { openA11ySettingsFlow(); } });
        addActButton(c, go, 14);
        TextView steps = Ui.button(this, "查看图文说明", false, 44);
        actTap(steps, new Runnable() { @Override public void run() { showA11yStepsDialog(); } });
        addActButton(c, steps, 10);
        actFooter(c, true);
        showActDialog(c);
    }

    private void showA11yStepsDialog() {
        LinearLayout c = actCard();
        c.addView(actTitle("图文说明"));
        String text = "1. 打开系统「设置」→「无障碍」。\n"
                + "   不同厂商可能叫「辅助功能」「更多设置 → 无障碍」。\n"
                + "2. 在「已下载的应用 / 已安装的服务」里找到「键流」。\n"
                + "3. 打开键流右侧的开关，按系统提示确认。\n"
                + "4. 返回键流，这里会自动重新检测状态。\n\n"
                + "如果开关是灰的或一开就关，可能是 Android 13+ 的「受限设置」拦截了侧载应用。";
        c.addView(actSub(text), actLp(8, 0));
        TextView go = Ui.button(this, "去开启无障碍", true, 48);
        actTap(go, new Runnable() { @Override public void run() { openA11ySettingsFlow(); } });
        addActButton(c, go, 14);
        actFooter(c, true);
        showActDialog(c);
    }

    private void onA11ySettingsReturn() {
        render();
        if (a11yOn()) {
            markActivated(Cfg.ACT_A11Y, "无障碍激活已就绪", "键流的无障碍服务已开启，按键映射可以用了。");
            return;
        }
        int vc = versionCode();
        if (isLikelyRestricted() && Cfg.sp(this).getInt("restricted_tip_vc", -1) != vc) {
            Cfg.setInt(this, "restricted_tip_vc", vc);
            showRestrictedSettingsDialog();
        } else {
            showA11yNotEnabledDialog();
        }
    }

    private void showA11yNotEnabledDialog() {
        LinearLayout c = actCard();
        c.addView(actTitle("无障碍还没开启"));
        c.addView(actSub("从系统设置返回后，检测到键流的无障碍服务仍未启用。可能还没在列表里打开「键流」，或者系统拦截了「受限设置」。"), actLp(6, 10));
        TextView go = Ui.button(this, "去开启无障碍", true, 48);
        actTap(go, new Runnable() { @Override public void run() { openA11ySettingsFlow(); } });
        addActButton(c, go, 6);
        TextView info = Ui.button(this, "去应用信息", false, 44);
        actTap(info, new Runnable() { @Override public void run() { dismissActDialog(); openAppDetails(); } });
        addActButton(c, info, 10);
        TextView sh = Ui.button(this, "改用 Shizuku 激活", false, 44);
        actTap(sh, new Runnable() { @Override public void run() { startShizukuFlow(); } });
        addActButton(c, sh, 10);
        TextView help = actLink("查看受限设置说明", Ui.ACCENT, new Runnable() {
            @Override public void run() { showRestrictedSettingsDialog(); }
        });
        c.addView(help, actLp(8, 0));
        actFooter(c, true);
        showActDialog(c);
    }

    private void showRestrictedSettingsDialog() {
        LinearLayout c = actCard();
        c.addView(actTitle("可能是「受限设置」"));
        String msg = "Android 13+ 会限制从浏览器或文件管理安装的应用开启无障碍。\n\n"
                + "可以这样处理：\n"
                + "1. 打开键流的「应用信息」→ 右上角 ⋮ →「允许受限制的设置」，再回来开启无障碍；\n"
                + "2. 或者改用 Shizuku 激活，让 Shizuku 帮你完成开启。\n\n"
                + "如果应用信息里没有「允许受限制的设置」，通常说明不是这个限制。";
        c.addView(actSub(msg), actLp(6, 10));
        TextView info = Ui.button(this, "去应用信息", true, 48);
        actTap(info, new Runnable() { @Override public void run() { dismissActDialog(); openAppDetails(); } });
        addActButton(c, info, 4);
        TextView sh = Ui.button(this, "改用 Shizuku 激活", false, 44);
        actTap(sh, new Runnable() { @Override public void run() { startShizukuFlow(); } });
        addActButton(c, sh, 10);
        TextView help = actLink("查看详细说明", Ui.ACCENT, new Runnable() {
            @Override public void run() { showRestrictedHelpDialog(); }
        });
        c.addView(help, actLp(8, 0));
        actFooter(c, true);
        showActDialog(c);
    }

    private void showRestrictedHelpDialog() {
        LinearLayout c = actCard();
        c.addView(actTitle("受限设置说明"));
        String msg = "原因：Android 13 起，系统会阻止「未经过应用商店安装」的应用被授予无障碍权限，即使你在无障碍列表里也能看到它。\n\n"
                + "手动解除：\n"
                + "1. 长按键流图标 →「应用信息」（或 设置 → 应用 → 键流）。\n"
                + "2. 点右上角 ⋮，选择「允许受限制的设置」。\n"
                + "3. 回到无障碍设置，再次打开键流。\n\n"
                + "如果仍然不行，可以用 Shizuku 激活：授权后键流会通过 shell 权限写入系统设置。";
        c.addView(actSub(msg), actLp(6, 0));
        TextView info = Ui.button(this, "去应用信息", true, 48);
        actTap(info, new Runnable() { @Override public void run() { dismissActDialog(); openAppDetails(); } });
        addActButton(c, info, 14);
        actFooter(c, true);
        showActDialog(c);
    }

    private void startShizukuFlow() {
        activeFlow = Cfg.ACT_SHIZUKU;
        flowSeq++;
        dismissActDialog();
        // 点了就直接申请授权，不再先跳到 Shizuku 应用里绕一圈
        continueShizukuFlow();
    }

    private void continueShizukuFlow() {
        if (shizukuBusy || shizukuRequesting) return;
        ShizukuActivation.State st = ShizukuActivation.state(this);
        if (st == ShizukuActivation.State.READY) {
            if (a11yOn()) {
                markActivated(Cfg.ACT_SHIZUKU, "Shizuku 激活已就绪", "Shizuku 授权已通过，已切换到 Shizuku 输入注入。");
            } else {
                runShizukuEnable(true);
            }
        } else if (st == ShizukuActivation.State.NOT_INSTALLED) {
            showShizukuInstallGuide();
        } else if (st == ShizukuActivation.State.NOT_RUNNING) {
            showShizukuStartGuide();
        } else if (st == ShizukuActivation.State.VERSION_TOO_LOW) {
            showShizukuVersionGuide();
        } else {
            // 已经装好、服务也在跑，只差授权：直接弹 Shizuku 的系统授权框
            requestShizukuPermission();
        }
    }

    private void launchShizukuApp() {
        dismissActDialog();
        visitedShizukuApp = true;
        awaitingShizuku = true;
        if (!ShizukuActivation.openShizuku(this)) {
            visitedShizukuApp = false;
            awaitingShizuku = false;
            Notif.toast(this, "打不开 Shizuku 应用，请确认已安装");
        }
    }

    private void launchShizukuDownload() {
        dismissActDialog();
        awaitingShizuku = true;
        if (!ShizukuActivation.openDownload(this)) {
            awaitingShizuku = false;
            Notif.toast(this, "打不开下载页");
        }
    }

    private void launchShizukuHelp() {
        dismissActDialog();
        awaitingShizuku = true;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://shizuku.rikka.app/guide/setup/")));
        } catch (Throwable t) {
            awaitingShizuku = false;
            Notif.toast(this, "打不开 Shizuku 教程");
        }
    }

    private void showShizukuInstallGuide() {
        LinearLayout c = actCard();
        c.addView(actTitle("需要安装 Shizuku"));
        c.addView(actSub("Shizuku 是一个独立的 Android 应用，用于在不 root 的情况下提供 ADB 级权限。安装并启动后，回到键流继续。"), actLp(6, 10));
        TextView dl = Ui.button(this, "去下载 Shizuku", true, 48);
        actTap(dl, new Runnable() { @Override public void run() { launchShizukuDownload(); } });
        addActButton(c, dl, 4);
        TextView help = Ui.button(this, "查看安装/启动教程", false, 44);
        actTap(help, new Runnable() { @Override public void run() { launchShizukuHelp(); } });
        addActButton(c, help, 10);
        actFooter(c, true);
        showActDialog(c);
    }

    private void showShizukuStartGuide() {
        LinearLayout c = actCard();
        c.addView(actTitle("Shizuku 服务尚未启动"));
        c.addView(actSub("请先启动 Shizuku 服务。Android 11+ 可以在 Shizuku 里用无线调试启动；也可以连接电脑用 ADB 启动。启动后回到键流，会自动重新检查。"), actLp(6, 10));
        TextView open = Ui.button(this, "打开 Shizuku 应用", true, 48);
        actTap(open, new Runnable() { @Override public void run() { launchShizukuApp(); } });
        addActButton(c, open, 4);
        TextView help = Ui.button(this, "查看启动方法", false, 44);
        actTap(help, new Runnable() { @Override public void run() { launchShizukuHelp(); } });
        addActButton(c, help, 10);
        actFooter(c, true);
        showActDialog(c);
    }

    private void showShizukuVersionGuide() {
        LinearLayout c = actCard();
        c.addView(actTitle("Shizuku 版本过低"));
        c.addView(actSub("当前 Shizuku 版本低于 11，请更新到 Shizuku 11 或以上后再试。更新后回到键流会自动重新检查。"), actLp(6, 10));
        TextView dl = Ui.button(this, "去更新 Shizuku", true, 48);
        actTap(dl, new Runnable() { @Override public void run() { launchShizukuDownload(); } });
        addActButton(c, dl, 4);
        actFooter(c, true);
        showActDialog(c);
    }

    private void showShizukuPermissionGuide() {
        LinearLayout c = actCard();
        c.addView(actTitle("请求 Shizuku 授权"));
        c.addView(actSub("Shizuku 已安装并已启动。下一步会弹出 Shizuku 授权框，请选择「始终允许」；授权后键流会自动开启无障碍服务。"), actLp(6, 10));
        TextView req = Ui.button(this, "请求授权", true, 48);
        actTap(req, new Runnable() { @Override public void run() { dismissActDialog(); requestShizukuPermission(); } });
        addActButton(c, req, 4);
        actFooter(c, true);
        showActDialog(c);
    }

    private void requestShizukuPermission() {
        if (shizukuRequesting) return;
        try {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                showShizukuDeniedPermanent();
                return;
            }
            shizukuRequesting = true;
            Shizuku.requestPermission(ShizukuActivation.REQUEST_CODE);
            Notif.toast(this, "请在 Shizuku 弹窗里选择「始终允许」");
        } catch (Throwable t) {
            shizukuRequesting = false;
            Diag.add("Shizuku 请求授权失败: " + t);
            showShizukuActivationError("请求 Shizuku 授权失败：" + t.getClass().getSimpleName());
        }
    }

    private void handleShizukuDenied() {
        if (ShizukuActivation.state(this) == ShizukuActivation.State.NOT_RUNNING) {
            showShizukuStartGuide();
            return;
        }
        boolean permanent;
        try {
            permanent = Shizuku.shouldShowRequestPermissionRationale();
        } catch (Throwable t) {
            permanent = false;
        }
        if (permanent) showShizukuDeniedPermanent();
        else showShizukuDeniedRetry();
    }

    private void showShizukuDeniedRetry() {
        LinearLayout c = actCard();
        c.addView(actTitle("未获得 Shizuku 授权"));
        c.addView(actSub("需要授权后才能用 Shizuku 激活。可以重新请求授权；如果系统不再弹窗，请到 Shizuku 应用内手动开启。"), actLp(6, 10));
        TextView retry = Ui.button(this, "重新请求授权", true, 48);
        actTap(retry, new Runnable() { @Override public void run() { dismissActDialog(); requestShizukuPermission(); } });
        addActButton(c, retry, 4);
        TextView open = Ui.button(this, "打开 Shizuku 应用", false, 44);
        actTap(open, new Runnable() { @Override public void run() { launchShizukuApp(); } });
        addActButton(c, open, 10);
        actFooter(c, true);
        showActDialog(c);
    }

    private void showShizukuDeniedPermanent() {
        LinearLayout c = actCard();
        c.addView(actTitle("Shizuku 授权已被永久拒绝"));
        c.addView(actSub("请打开 Shizuku 应用，在「应用管理」里找到键流并允许。如果列表里没有键流，请彻底停止并重新启动 Shizuku 服务后再看。"), actLp(6, 10));
        TextView open = Ui.button(this, "打开 Shizuku 应用", true, 48);
        actTap(open, new Runnable() { @Override public void run() { launchShizukuApp(); } });
        addActButton(c, open, 4);
        TextView check = Ui.button(this, "重新检查授权", false, 44);
        actTap(check, new Runnable() { @Override public void run() { dismissActDialog(); continueShizukuFlow(); } });
        addActButton(c, check, 10);
        actFooter(c, true);
        showActDialog(c);
    }

    private void runShizukuEnable(final boolean userInitiated) {
        if (shizukuBusy) return;
        if (a11yOn()) {
            markActivated(Cfg.ACT_SHIZUKU, "Shizuku 激活已就绪", "Shizuku 授权已通过，已切换到 Shizuku 输入注入。");
            return;
        }
        shizukuBusy = true;
        final int seq = flowSeq;
        if (userInitiated) Notif.toast(this, "Shizuku 已授权，正在开启无障碍服务…");
        final Context app = getApplicationContext();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { Thread.sleep(600); } catch (InterruptedException ignored) {}
                if (seq != flowSeq) { finishShizukuBusy(); return; }
                String err = null;
                boolean attempted = false;
                for (int i = 0; i < 8; i++) {
                    ShizukuActivation.State st = ShizukuActivation.state(app);
                    if (st == ShizukuActivation.State.READY) {
                        attempted = true;
                        err = ShizukuActivation.enableAccessibility(app);
                        break;
                    }
                    if (st == ShizukuActivation.State.NOT_INSTALLED) { err = "Shizuku 未安装"; break; }
                    if (st == ShizukuActivation.State.NOT_RUNNING) { err = "Shizuku 服务未启动"; break; }
                    if (st == ShizukuActivation.State.VERSION_TOO_LOW) { err = "Shizuku 版本过低"; break; }
                    try { Thread.sleep(250); } catch (InterruptedException ignored) {}
                }
                if (!attempted && err == null) err = "等待 Shizuku 授权生效超时";
                final String ferr = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (seq != flowSeq) { finishShizukuBusy(); return; }
                        if (ferr != null) {
                            shizukuBusy = false;
                            Diag.add("Shizuku 激活失败: " + ferr);
                            showShizukuActivationError(ferr);
                            render();
                            return;
                        }
                        if (content != null) {
                            content.postDelayed(new Runnable() {
                                @Override public void run() {
                                    if (seq != flowSeq) { finishShizukuBusy(); return; }
                                    shizukuBusy = false;
                                    render();
                                    if (a11yOn()) {
                                        Diag.add("Shizuku 激活成功");
                                        markActivated(Cfg.ACT_SHIZUKU, "Shizuku 激活已就绪",
                                                "已通过 Shizuku 开启无障碍服务，并切换到 Shizuku 输入注入。");
                                    } else {
                                        Diag.add("Shizuku 命令已执行但无障碍未启用");
                                        showShizukuActivationError("命令已执行，但系统还没有启用无障碍服务。");
                                    }
                                }
                            }, 700);
                        }
                    }
                });
            }
        }, "kf-shizuku");
        t.setDaemon(true);
        t.start();
    }

    private void finishShizukuBusy() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                shizukuBusy = false;
                render();
            }
        });
    }

    private void showShizukuActivationError(String err) {
        LinearLayout c = actCard();
        c.addView(actTitle("Shizuku 激活没有完成"));
        c.addView(actSub("发生了什么：" + err + "\n\n你可以：\n• 重试，并确认 Shizuku 服务正在运行、键流已授权；\n• 打开 Shizuku 应用检查服务状态；\n• 改用无障碍激活。"), actLp(6, 10));
        TextView retry = Ui.button(this, "重试", true, 48);
        actTap(retry, new Runnable() { @Override public void run() { dismissActDialog(); continueShizukuFlow(); } });
        addActButton(c, retry, 4);
        TextView open = Ui.button(this, "打开 Shizuku 应用", false, 44);
        actTap(open, new Runnable() { @Override public void run() { launchShizukuApp(); } });
        addActButton(c, open, 10);
        TextView a11y = Ui.button(this, "改用无障碍激活", false, 44);
        actTap(a11y, new Runnable() { @Override public void run() { startA11yFlow(); } });
        addActButton(c, a11y, 10);
        actFooter(c, true);
        showActDialog(c);
    }

    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    private boolean isLikelyRestricted() {
        if (Build.VERSION.SDK_INT < 33) return false;
        try {
            String installer;
            if (Build.VERSION.SDK_INT >= 30) {
                installer = getPackageManager().getInstallSourceInfo(getPackageName())
                        .getInstallingPackageName();
            } else {
                installer = getPackageManager().getInstallerPackageName(getPackageName());
            }
            if (installer == null) return true;
            String s = installer.toLowerCase();
            return !(s.contains("vending") || s.contains("samsung") || s.contains("miui")
                    || s.contains("huawei") || s.contains("oppo") || s.contains("vivo"));
        } catch (Throwable t) {
            return false;
        }
    }

    private View permsCard(boolean a11y, boolean ov, boolean no) {
        LinearLayout card = Ui.card(this);
        card.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 12);
        card.setLayoutParams(lp);
        final Accordion[] actRef = new Accordion[1];
        Accordion actAcc = new Accordion(this, pageScroll, "激活方式", "",
                injectItems(), a11yOn() ? Cfg.injectMode(this) : -1, new Accordion.OnPick() {
                    @Override public String onPick(int i) {
                        Cfg.setInjectMode(MainActivity.this, i);
                        MapService.refreshInjectorBackend();
                        if (i == 0) {
                            // 选 Shizuku 注入：无障碍没开就先申请 Shizuku 授权，
                            // 授权通过后由 Shizuku 直接把无障碍服务打开（老版「Shizuku 激活」的行为）
                            if (!a11yOn()) startShizukuFlow();
                            else Notif.toast(MainActivity.this, "已切换：" + MapService.backendName());
                        } else {
                            // 选无障碍注入：无障碍没开就引导去系统里打开
                            if (!a11yOn()) startA11yFlow();
                            else Notif.toast(MainActivity.this, "已切换：" + MapService.backendName());
                        }
                        paintActPill(actRef[0]);
                        if (a11yOn() && actRef[0] != null) {
                            actRef[0].setItems(injectItems());   // 「当前」跟着 inject_mode 走
                            actRef[0].setSelected(i);            // 蓝框立刻换到刚选的那一项
                        }
                        return null;
                    }
                });
        actRef[0] = actAcc;
        actAcc.setSelectOnPick(false);      // 无障碍还没开时，点完也别在子项上留蓝框
        actAcc.setRowsAsCards(true);        // 两个激活方式自己也做成卡片
        actAcc.setHeadIcon(Ico.SHIELD, 0xFF5B55D6);
        paintActPill(actAcc);
        card.addView(actAcc.view());
        card.addView(divider());
        card.addView(permRow(Ico.LAYERS, "悬浮窗", ov ? "已授权" : "未授权",
                ov, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { startActivity(Notif.overlayPermissionIntent(MainActivity.this)); }
                        catch (Throwable t) { Notif.toast(MainActivity.this, "打不开授权页"); }
                    }
                }));
        card.addView(divider());
        card.addView(permRow(Ico.BELL, "通知", no ? "常驻通知" : "未开启",
                no, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (Build.VERSION.SDK_INT >= 33 && !notifOn()) {
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                        } else {
                            try {
                                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                                startActivity(i);
                            } catch (Throwable t) {
                                Notif.guideA11y(MainActivity.this);
                            }
                        }
                    }
                }));
        return card;
    }

    private View permRow(int icon, String title, String sub, boolean ok, View.OnClickListener click) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        Ico ic = new Ico(this, icon).color(0xFF5B55D6);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.round(Ui.LAV, 11, this, 0, 0));
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19)));
        row.addView(box, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, title, sub != null && sub.length() > 0 ? 13.5f : 16f, Ui.INK, true);
        col.addView(t);
        if (sub != null && sub.length() > 0) {
            TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
            s.setPadding(0, Ui.dp(this, 1), 0, 0);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(Ui.pill(this, ok ? "就绪" : "去开启", ok ? Ui.GREEN : Ui.AMBER,
                ok ? Ui.GREEN_BG : Ui.AMBER_BG));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14));
        alp.leftMargin = Ui.dp(this, 6);
        row.addView(arrow, alp);
        row.setOnClickListener(click);
        return row;
    }

    private View restrictedHint() {
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.round(0xFFFFF8EA, 16, this, 0xFFF0DFBC, 1));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 11), Ui.dp(this, 14), Ui.dp(this, 11));
        TextView t = Ui.text(this, "无障碍开关打不开？", 12.5f, 0xFF7A5A12, true);
        TextView s = Ui.text(this, "Android 13+ 可能会拦侧载应用的「受限设置」。点这里看解除方法，也可以用 Shizuku 激活。", 10.5f, 0xFF8A6A1F, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        card.addView(t);
        card.addView(s);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showRestrictedSettingsDialog();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(lp);
        return card;
    }

    /** 行分隔：左右各留 16dp、上下留一点空气，颜色比卡片底色明显一档，堆叠的多行不再糊成一块。 */
    private View divider() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        View v = new View(this);
        // 暗色保持原来的 0x2EFFFFFF；亮色卡片是近乎白的玻璃，原来的 #E3E0F0 太浅，
        // 换成明显一档的冷灰蓝，多行才看得出是分开的
        v.setBackgroundColor(Ui.dark ? 0x2EFFFFFF : 0xFFCBD8EC);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1)));
        lp.leftMargin = Ui.dp(this, 16);
        lp.rightMargin = Ui.dp(this, 16);
        lp.topMargin = Ui.dp(this, 3);
        lp.bottomMargin = Ui.dp(this, 3);
        box.addView(v, lp);
        box.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    private View overlayQuickCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        BubbleDot dot = new BubbleDot(this, 46);
        row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        TextView t = Ui.text(this, "悬浮定位球", 14.5f, Ui.INK, true);
        TextView qs = Ui.text(this, "跨应用定位", 10.5f, Ui.SUB, false);
        qs.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(t);
        col.addView(qs);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(Cfg.overlayOn(this) && Settings.canDrawOverlays(this));
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                if (checked) {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        b.setChecked(false);
                        Notif.toast(MainActivity.this, "先给悬浮窗权限");
                        try { startActivity(Notif.overlayPermissionIntent(MainActivity.this)); } catch (Throwable ignored) {}
                        return;
                    }
                    OverlayService.start(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", true);
                } else {
                    OverlayService.stop(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", false);
                }
                content.postDelayed(new Runnable() {
                    @Override public void run() { render(); }
                }, 450);
            }
        });
        row.addView(sw);
        card.addView(row);
        return card;
    }

    private View mapCard(final MapItem m) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        LinearLayout row = Ui.row(this);
        boolean joy = m.kind == MapItem.KIND_JOY;
        TextView key = joy ? Ui.keyBadge(this, "摇", Ui.ACCENT, 44, 16)
                : Ui.keyBadge(this, m.title(), modeColor(m.mode), 44, m.title().length() > 3 ? 12 : 16);
        row.addView(key);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView t = Ui.text(this, joy ? "触摸摇杆" : m.title(), 15, Ui.INK, true);
        LinearLayout subRow = Ui.row(this);
        subRow.setPadding(0, Ui.dp(this, 3), 0, 0);
        if (joy) {
            subRow.addView(Ui.pill(this, "滑动", 0xFF3F6FE0, 0xFFEAEDFF));
        } else {
            subRow.addView(Ui.pill(this, Keys.modeName(m.mode),
                    m.mode == MapItem.MODE_HOLD ? 0xFF3F6FE0 : (m.mode == MapItem.MODE_TAP ? 0xFF15803D : 0xFFA16207),
                    m.mode == MapItem.MODE_HOLD ? 0xFFEAEDFF : (m.mode == MapItem.MODE_TAP ? Ui.GREEN_BG : Ui.AMBER_BG)));
        }
        String where = m.positioned() ? m.x + ", " + m.y : "未定位";
        String dirTag = m.dir > 0 ? "方向·" + dirName(m.dir) + " · " : "";
        String info = joy ? ("半径 " + m.radius + " · " + where) : (dirTag + where);
        TextView s = Ui.text(this, "  " + info + " · " + targetText(m), 10, m.positioned() ? Ui.SUB : Ui.AMBER, false);
        s.setSingleLine(true);
        subRow.addView(s);
        col.addView(t);
        col.addView(subRow);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        Ico arrow = new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6);
        row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        card.addView(row);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(MainActivity.this, v, new Intent(MainActivity.this, EditActivity.class)
                        .putExtra("id", m.id), REQ_EDIT);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                askDelete(m);
                return true;
            }
        });
        return card;
    }

    private String targetText(MapItem m) {
        if (m.pkgCount() == 0) return "全部应用";
        String first = m.pkgs.split(",")[0].trim();
        String name = appLabel(first);
        return m.pkgCount() > 1 ? name + " 等 " + m.pkgCount() + " 个" : name;
    }

    private int modeColor(int mode) {
        if (mode == MapItem.MODE_TAP) return Ui.GREEN;
        if (mode == MapItem.MODE_REPEAT) return 0xFFF59E0B;
        return Ui.ACCENT;
    }

    private void askDelete(final MapItem m) {
        KfDialog.message(this, false, "删除「" + m.title() + "」？",
                "删除后这个按键就不会再映射了。",
                "删除", new KfDialog.Action() {
                    @Override public void run() {
                        Cfg.remove(MainActivity.this, m.id);
                        if (MapService.I != null) MapService.I.reload();
                        render();
                    }
                }, "取消", null);
    }

    // ---------------- 悬浮窗页 ----------------

    private void pageOverlay() {
        pagePad(900);
        header(content, "悬浮窗");

        LinearLayout hero = Ui.card(this);
        LinearLayout top = Ui.row(this);
        BubbleDot dot = new BubbleDot(this, 62);
        top.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 62)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView t = Ui.text(this, "悬浮定位球", 17, Ui.INK, true);
        TextView qs = Ui.text(this, "跨应用定位", 10.5f, Ui.SUB, false);
        qs.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(t);
        col.addView(qs);
        top.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        hero.addView(top);

        final android.widget.Switch ovSw = new android.widget.Switch(this);
        Ui.tintSwitch(ovSw);
        ovSw.setChecked(Cfg.overlayOn(this) && OverlayService.I != null);
        top.addView(ovSw, new LinearLayout.LayoutParams(-2, -2));
        ovSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (on) {
                    if (!Settings.canDrawOverlays(MainActivity.this)) {
                        b.setChecked(false);
                        Notif.toast(MainActivity.this, "先给悬浮窗权限");
                        try { startActivity(Notif.overlayPermissionIntent(MainActivity.this)); } catch (Throwable ignored) {}
                        return;
                    }
                    OverlayService.start(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", true);
                } else {
                    OverlayService.stop(MainActivity.this);
                    Cfg.setBool(MainActivity.this, "overlay_on", false);
                }
                content.removeCallbacks(ovRefresh);
                content.postDelayed(ovRefresh, 450);
            }
        });
        content.addView(hero);


        content.addView(Ui.section(this, "显示"));
        LinearLayout show = Ui.card(this);
        // 第一行换成「游戏进入前台时自动开启」（原来的「显示键位点」总开关拿掉了，
        // 键位点的显示与否由下面这行「定位后自动隐藏键位点」间接控制）
        LinearLayout bgRow = Ui.row(this);
        bgRow.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        LinearLayout bgCol = Ui.col(this);
        bgCol.addView(Ui.text(this, "游戏进入前台时自动开启", 14, Ui.INK, true));
        bgRow.addView(bgCol, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch bgSw = new Switch(this);
        Ui.tintSwitch(bgSw);
        bgSw.setChecked(Cfg.autoFgOverlay(this));
        bgSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(MainActivity.this, "auto_fg_overlay", on);
            }
        });
        bgRow.addView(bgSw);
        show.addView(bgRow);
        show.addView(divider());
        final Switch asw = new Switch(this);
        LinearLayout arow = Ui.row(this);
        arow.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        LinearLayout acol = Ui.col(this);
        acol.addView(Ui.text(this, "定位后自动隐藏键位点", 13.5f, Ui.INK, true));
        arow.addView(acol, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.tintSwitch(asw);
        asw.setChecked(Cfg.autoHideMarkers(this));
        asw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                // 自动隐藏 = 开 -> 键位点不显示；自动隐藏 = 关 -> 键位点显示出来
                Cfg.setBool(MainActivity.this, "auto_hide", checked);
                Cfg.setBool(MainActivity.this, "markers", !checked);
                Cfg.setBool(MainActivity.this, "marker_lock", !checked);
                if (OverlayService.I != null) OverlayService.I.refreshMarkers();
            }
        });
        arow.addView(asw);
        show.addView(arow);
        show.addView(divider());
        LinearLayout irow = Ui.row(this);
        irow.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        LinearLayout icol = Ui.col(this);
        icol.addView(Ui.text(this, "闲置自动降低透明度", 13.5f, Ui.INK, true));
        irow.addView(icol, new LinearLayout.LayoutParams(0, -2, 1));
        irow.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        irow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, IdleDimActivity.class));
            }
        });
        show.addView(irow);
        content.addView(show);

        content.addView(Ui.section(this, "怎么用"));
        LinearLayout steps = Ui.card(this);
        steps.addView(stepRow("1", "打开目标游戏", "键流退到后台也没关系"));
        steps.addView(stepRow("2", "点一下悬浮球", "选中一个键位，或新增键位"));
        steps.addView(stepRow("3", "拖动准星对准按钮", "可点 ← ↑ ↓ → 做 1 像素微调"));
        steps.addView(stepRow("4", "保存位置", "以后按这个键就是按那个位置"));
        content.addView(steps);
    }

    /** 悬浮窗页那一行的小字：当前闲置变淡参数。 */
    private String idleDimSub() {
        if (!Cfg.idleDimOn(this)) return "已关闭 · 悬浮球一直不透明";
        return "闲置 " + Cfg.idleDimSec(this) + " 秒后变淡到 " + Cfg.idleDimAlpha(this)
                + "% · 点这里调";
    }

    private View offsetCard() {
        LinearLayout card = Ui.card(this);
        card.addView(offsetRow("X 偏移", true));
        card.addView(divider());
        card.addView(offsetRow("Y 偏移", false));
        TextView reset = Ui.text(this, "重置为 0", 11, Ui.ACCENT, true);
        reset.setPadding(0, Ui.dp(this, 10), 0, 0);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(MainActivity.this, "off_x", 0);
                Cfg.setInt(MainActivity.this, "off_y", 0);
                render();
            }
        });
        card.addView(reset);
        return card;
    }

    private View offsetRow(String name, final boolean isX) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        row.addView(Ui.text(this, name, 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = Ui.text(this, (isX ? Cfg.offsetX(this) : Cfg.offsetY(this)) + " px", 13, Ui.SUB, true);
        val.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        TextView minus = roundBtn("−");
        TextView plus = roundBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { bump(isX, -1); render(); }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { bump(isX, 1); render(); }
        });
        return row;
    }

    private void bump(boolean isX, int d) {
        String k = isX ? "off_x" : "off_y";
        int v = Cfg.sp(this).getInt(k, 0) + d;
        v = Math.max(-120, Math.min(120, v));
        Cfg.setInt(this, k, v);
    }

    private TextView roundBtn(String s) {
        TextView t = Ui.text(this, s, 16, Ui.ACCENT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.LAV, 10, this, 0, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        return t;
    }

    private View stepRow(String n, String title, String sub) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        TextView num = Ui.text(this, n, 12, Ui.ACCENT, true);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(0xFFEAEDFF, 12, this, 0, 0));
        row.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 12), 0, 0, 0);
        col.addView(Ui.text(this, title, 13, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    // ---------------- 设置页 ----------------

    private void pageSettings() {
        pagePad(900);
        header(content, "设置");

        content.addView(Ui.section(this, "外观"));
        LinearLayout look = Ui.card(this);
        LinearLayout crow = Ui.row(this);
        crow.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        LinearLayout ccol = Ui.col(this);
        ccol.addView(Ui.text(this, "主题色", 13.5f, Ui.INK, true));
        crow.addView(ccol, new LinearLayout.LayoutParams(0, -2, 1));
        View dot = new View(this);
        dot.setBackground(Ui.round(Ui.ACCENT, 9, this, 0, 0));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        dlp.rightMargin = Ui.dp(this, 8);
        crow.addView(dot, dlp);
        crow.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        crow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, AccentActivity.class));
            }
        });
        look.addView(crow);
        look.addView(divider());
        LinearLayout prow = Ui.row(this);
        prow.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        LinearLayout pcol = Ui.col(this);
        pcol.addView(Ui.text(this, "背景粒子", 13.5f, Ui.INK, true));
        prow.addView(pcol, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView pState = Ui.pill(this, ParticleView.enabled(this) ? "开" : "关",
                ParticleView.enabled(this) ? 0xFF15803D : Ui.FAINT,
                ParticleView.enabled(this) ? (Ui.dark ? 0xFF17301F : 0xFFE7F6EB)
                        : (Ui.dark ? 0xFF26262E : 0xFFF1EFF9));
        pState.setTextSize(10.5f);
        pState.setPadding(Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3));
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(-2, -2);
        pslp.rightMargin = Ui.dp(this, 8);
        prow.addView(pState, pslp);
        prow.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        prow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, ParticleActivity.class));
            }
        });
        look.addView(prow);
content.addView(look);

        content.addView(Ui.section(this, "已配对的设备"));
        devCardHost = new FrameLayout(this);
        devCardHost.addView(pairedDevicesCard());
        content.addView(devCardHost);

        content.addView(Ui.section(this, "提醒"));
        LinearLayout warn = Ui.card(this);
        LinearLayout wr = Ui.row(this);
        LinearLayout wc = Ui.col(this);
        wc.addView(Ui.text(this, "服务断开提醒", 13.5f, Ui.INK, true));
        TextView wtag = Ui.text(this, "通知栏提醒", 10, Ui.FAINT, false);
        wtag.setPadding(0, Ui.dp(this, 2), 0, 0);
        wc.addView(wtag);
        wr.addView(wc, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Switch wsw = new android.widget.Switch(this);
        Ui.tintSwitch(wsw);
        wsw.setChecked(Cfg.sp(this).getBoolean("svc_warn", true));
        wsw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(MainActivity.this, "svc_warn", on);
            }
        });
        wr.addView(wsw);
        warn.addView(wr);
        content.addView(warn);

        content.addView(Ui.section(this, "更多"));
        LinearLayout more = Ui.card(this);
        more.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        more.addView(moreRowR("检查更新", "v" + Updater.installed(this),
                new View.OnClickListener() {
            @Override public void onClick(View v) {
                Notif.toast(MainActivity.this, "正在检查…");
                Updater.check(MainActivity.this, new Updater.Cb() {
                    @Override public void onResult(Updater.Info info) {
                        if (info == null || info.tag == null || info.tag.length() == 0) {
                            Notif.toast(MainActivity.this, "检查失败，网络或 GitHub 不通");
                            return;
                        }
                        String cur = Updater.installed(MainActivity.this);
                        if (Updater.ver(info.tag) > Updater.ver(cur)) {
                            Updater.showDialog(MainActivity.this, info, cur);
                        } else {
                            Notif.toast(MainActivity.this, "已经是最新版 " + info.tag);
                        }
                    }
                });
            }
        }));
        more.addView(divider());
        java.util.ArrayList<Accordion.Item> logItems = new java.util.ArrayList<Accordion.Item>();
        int curIdx = -1;
        if (releases == null) {
            logItems.add(new Accordion.Item("正在取版本列表…", null));
        } else {
            for (int k = 0; k < releases.size(); k++) {
                Updater.Release r = releases.get(k);
                boolean cur = isCurrentRelease(r.tag);
                if (cur) curIdx = k;
                logItems.add(cur ? Accordion.Item.row(r.tag, "当前") : Accordion.Item.row(r.tag));
            }
        }
        logAcc = new Accordion(this, pageScroll, "更新日志", "",
                logItems, curIdx, new Accordion.OnPick() {
                    @Override public String onPick(int i) {
                        if (releases == null || i < 0 || i >= releases.size()) return null;
                        showReleaseNote(releases.get(i));
                        return null;   // 父项不显示摘要，只看不改
                    }
                });
        logAcc.setAutoClose(false);
        logAcc.setColumns(2);              // 版本号改成两列：左→右、上→下依次变小
        logAcc.setOnOpen(new Runnable() {
            @Override public void run() { if (releases == null) loadReleases(); }
        });
        more.addView(logAcc.view());
        more.addView(divider());
        final java.util.ArrayList<Runnable> keepActs = new java.util.ArrayList<Runnable>();
        final Accordion[] keepRef = new Accordion[1];
        final Accordion keepAcc = new Accordion(this, pageScroll, "后台保活与前台识别",
                "", keepItems(keepActs), -1, new Accordion.OnPick() {
                    @Override public String onPick(int i) {
                        if (i >= 0 && i < keepActs.size()) {
                            Runnable r = keepActs.get(i);
                            if (r != null) r.run();
                        }
                        keepActs.clear();
                        keepRef[0].setItems(keepItems(keepActs));
                        return null;             // 父项不显示摘要
                    }
                });
        keepRef[0] = keepAcc;
        more.addView(keepAcc.view());
        more.addView(divider());
        more.addView(moreRow("诊断", null, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.start(MainActivity.this, v, new Intent(MainActivity.this, DiagActivity.class));
            }
        }));
        content.addView(more);
    }

    /** 这一条是不是「当前装着的这个版本」（tag 形如 v2.5.5-mod）。 */
    private boolean isCurrentRelease(String tag) {
        if (tag == null) return false;
        String cur = "v" + Updater.installed(this);
        if (tag.equalsIgnoreCase(cur)) return true;
        return tag.equalsIgnoreCase("v" + Updater.installed(this).replace("-mod", "") + "-mod");
    }

    /** 注入方式的可选项：设置页的「按键输入注入方式」和键位页的「激活方式」共用这一份。 */
    private java.util.List<Accordion.Item> injectItems() {
        boolean ok = a11yOn();                       // 无障碍没开时两个子项都不要蓝框
        int mode = Cfg.injectMode(this);
        java.util.ArrayList<Accordion.Item> list = new java.util.ArrayList<Accordion.Item>();
        list.add(Accordion.Item.tagged("Shizuku 激活", "按键不会冲突",
                ok && mode == 0 ? "当前" : null));
        list.add(Accordion.Item.tagged("无障碍激活", "按键会冲突",
                ok && mode == 1 ? "当前" : null));
        return list;
    }

    /** 「激活方式」父项右侧的胶囊：和「悬浮窗」那一行同一套判断（无障碍开没开）。 */
    private void paintActPill(Accordion acc) {
        if (acc == null) return;
        boolean ok = a11yOn();
        acc.setPillSummary(ok ? "就绪" : "去开启",
                ok ? Ui.GREEN : Ui.AMBER, ok ? Ui.GREEN_BG : Ui.AMBER_BG);
    }

    /** 后台保活与前台识别：只留 5 项，每项右侧带一个只看状态的开关，点整行去做对应的事。 */
    private java.util.List<Accordion.Item> keepItems(java.util.ArrayList<Runnable> acts) {
        java.util.ArrayList<Accordion.Item> list = new java.util.ArrayList<Accordion.Item>();

        final boolean bat = batteryIgnoring();
        list.add(Accordion.Item.toggle("电池优化",
                bat ? "已忽略电池优化" : "可能限制后台，点开设为无限制", bat));
        acts.add(new Runnable() { @Override public void run() { openBatterySettings(); } });

        final boolean hide = Cfg.sp(this).getBoolean("hide_recents", false);
        list.add(Accordion.Item.toggle("隐藏后台",
                hide ? "已隐藏：系统后台/最近任务里看不到键流" : "点一下开启：最近任务里隐藏键流", hide));
        acts.add(new Runnable() {
            @Override public void run() {
                Cfg.sp(MainActivity.this).edit().putBoolean("hide_recents", !hide).apply();
                Life.applyHideRecents(MainActivity.this);
                Notif.toast(MainActivity.this, !hide ? "已隐藏后台" : "已恢复显示");
            }
        });

        final boolean ua = FgAccess.usageAccess(this);
        list.add(Accordion.Item.toggle("使用情况访问",
                ua ? "已开启（前台识别兜底）" : "未开启，点开去授权", ua));
        acts.add(new Runnable() { @Override public void run() { openUsageAccessSettings(); } });

        final boolean ay = a11yOn();
        list.add(Accordion.Item.toggle("无障碍服务",
                ay ? "已开启（窗口状态变化主通道）" : "未开启，按键映射无法工作", ay));
        acts.add(new Runnable() {
            @Override public void run() {
                if (ay) Notif.toast(MainActivity.this, "无障碍已开启");
                else Notif.guideA11y(MainActivity.this);
            }
        });

        final ShizukuActivation.State st = ShizukuActivation.state(this);
        String sz;
        if (st == ShizukuActivation.State.READY) sz = "已授权（dumpsys window 高优先级可用）";
        else if (st == ShizukuActivation.State.NO_PERMISSION) sz = "未授权，点一下申请";
        else if (st == ShizukuActivation.State.NOT_RUNNING) sz = "Shizuku 服务未启动";
        else if (st == ShizukuActivation.State.NOT_INSTALLED) sz = "未安装（可选）";
        else sz = "Shizuku 版本过低";
        list.add(Accordion.Item.toggle("Shizuku 授权", sz, st == ShizukuActivation.State.READY));
        acts.add(new Runnable() {
            @Override public void run() {
                if (st == ShizukuActivation.State.READY) {
                    Notif.toast(MainActivity.this, "Shizuku 已授权");
                } else if (st == ShizukuActivation.State.NOT_INSTALLED) {
                    showShizukuInstallGuide();
                } else if (st == ShizukuActivation.State.NOT_RUNNING) {
                    showShizukuStartGuide();
                } else if (st == ShizukuActivation.State.VERSION_TOO_LOW) {
                    showShizukuVersionGuide();
                } else {
                    requestShizukuPermission();
                }
            }
        });

        return list;
    }

    /** 键位页「激活方式」那一行的关键词：就写现在实际在用的注入方式，不写整句。 */
    private String injectName() {
        if (Cfg.injectMode(this) == 1) return "无障碍注入";
        boolean shz = Cfg.actShizuku(this)
                && ShizukuActivation.state(this) == ShizukuActivation.State.READY;
        return shz ? "Shizuku 注入" : "无障碍注入";
    }

    /** 父项折叠时那行摘要：当前用的是哪种注入 + 实际生效的后端。 */
    private String injectSummary(int mode) {
        String name = mode == 1 ? "无障碍注入" : "Shizuku 注入";
        return name + " · " + MapService.backendName();
    }

    private void openUsageAccessSettings() {
        awaitingUsage = true;
        try {
            startActivity(FgAccess.usageSettingsIntent(this));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Throwable t2) {
                awaitingUsage = false;
                Notif.toast(this, "打不开使用情况访问设置");
            }
        }
    }

    private boolean batteryIgnoring() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 申请「忽略电池优化」。先走系统的直接申请框（多数 ROM 会弹「是否允许」），
     * 该 action 被裁掉/没入口时退回整页列表，再退回应用详情页；全失败给提示，别静默什么都不发生。
     */
    private void openBatterySettings() {
        if (batteryIgnoring()) {                 // 已经在白名单：系统不会再弹申请框，直接说清楚
            Notif.toast(this, "已经忽略电池优化，后台不受限制");
            return;
        }
        boolean opened = false;
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            if (i.resolveActivity(getPackageManager()) != null) {
                startActivity(i);
                opened = true;
            }
        } catch (Throwable ignored) {}
        if (!opened) {
            try {
                Intent i = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                if (i.resolveActivity(getPackageManager()) != null) {
                    startActivity(i);
                    opened = true;
                    Notif.toast(this, "在列表里把「键流」设为不限制");
                }
            } catch (Throwable ignored) {}
        }
        if (!opened) {
            try {
                openAppDetailsSettings();
                opened = true;
                Notif.toast(this, "进「耗电/电池」里把键流设为不限制");
            } catch (Throwable ignored) {}
        }
        if (!opened) Notif.toast(this, "这个系统没有电池优化入口");
    }

    private void openAppDetailsSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            Notif.toast(this, "打不开应用详情");
        }
    }

    private void openAutoStartSettings() {
        String[][] list = {
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
                {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
                {"com.meizu.safe", "com.meizu.safe.permission.SmartBackgroundAppActivity"},
                {"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"}
        };
        for (String[] p : list) {
            try {
                Intent i = new Intent();
                i.setComponent(new ComponentName(p[0], p[1]));
                startActivity(i);
                return;
            } catch (Throwable ignored) {}
        }
        openAppDetailsSettings();
    }

    private void showKeepAliveGuide() {
        if (keepDialog != null && keepDialog.isShowing()) {
            try { keepDialog.dismiss(); } catch (Throwable ignored) {}
            keepDialog = null;
        }
        LinearLayout card = Ui.col(this);
        // 不再是一整块纯白：取页面卡片的色（不透明，压倒暗背景上的字要清楚）
        card.setBackground(Ui.sheet(this, 26));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 12));
        card.addView(Ui.text(this, "后台保活与前台识别", 18, Ui.INK, true));
        TextView sub = Ui.text(this, "从最近任务删掉键流后，系统可能杀掉悬浮窗服务。\n当前设备：" + Build.MANUFACTURER + " " + Build.MODEL, 10.5f, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        sub.setLineSpacing(Ui.dp(this, 2), 1f);
        card.addView(sub);

        addKeepSwitchRow(card, "电池优化", batteryIgnoring() ? "已忽略电池优化" : "可能限制后台，打开后设为无限制",
                batteryIgnoring(), new Runnable() {
                    @Override public void run() { openBatterySettings(); }
                });
        card.addView(divider());
        addKeepPrefSwitchRow(card, "隐藏后台",
                "开启后系统后台/最近任务中看不到键流应用",
                Cfg.sp(this).getBoolean("hide_recents", false), "hide_recents", new Runnable() {
                    @Override public void run() { Life.applyHideRecents(MainActivity.this); }
                });
        card.addView(divider());
        addKeepSwitchRow(card, "使用情况访问",
                FgAccess.usageAccess(this) ? "已开启（前台识别兜底）" : "未开启",
                FgAccess.usageAccess(this), new Runnable() {
                    @Override public void run() { openUsageAccessSettings(); }
                });
        card.addView(divider());
        addKeepSwitchRow(card, "无障碍服务",
                a11yOn() ? "已开启（窗口状态变化主通道）" : "未开启，按键映射无法工作",
                a11yOn(), new Runnable() {
                    @Override public void run() { Notif.guideA11y(MainActivity.this); }
                });
        card.addView(divider());
        ShizukuActivation.State st = ShizukuActivation.state(this);
        String shizukuSub;
        if (st == ShizukuActivation.State.READY) shizukuSub = "已授权（dumpsys window 高优先级可用）";
        else if (st == ShizukuActivation.State.NO_PERMISSION) shizukuSub = "未授权";
        else if (st == ShizukuActivation.State.NOT_RUNNING) shizukuSub = "Shizuku 服务未启动";
        else if (st == ShizukuActivation.State.NOT_INSTALLED) shizukuSub = "未安装（可选）";
        else shizukuSub = "Shizuku 版本过低";
        final ShizukuActivation.State stRow = st;
        addKeepSwitchRow(card, "Shizuku 授权", shizukuSub,
                st == ShizukuActivation.State.READY, new Runnable() {
                    @Override public void run() {
                        if (keepDialog != null) {
                            try { keepDialog.dismiss(); } catch (Throwable ignored) {}
                            keepDialog = null;
                        }
                        // 点这一行就是「申请 Shizuku 权限」，不再绕到激活方式选择里
                        if (stRow == ShizukuActivation.State.READY) {
                            Notif.toast(MainActivity.this, "Shizuku 已授权");
                            return;
                        }
                        if (stRow == ShizukuActivation.State.NOT_INSTALLED) {
                            showShizukuInstallGuide();
                            return;
                        }
                        if (stRow == ShizukuActivation.State.NOT_RUNNING) {
                            showShizukuStartGuide();
                            return;
                        }
                        if (stRow == ShizukuActivation.State.VERSION_TOO_LOW) {
                            showShizukuVersionGuide();
                            return;
                        }
                        requestShizukuPermission();
                    }
                });
        card.addView(divider());

        addKeepLinkRow(card, "自启动 / 后台弹出 / 最近任务",
                "系统不提供读取接口；点这里去厂商设置手动允许，并锁定最近任务", new Runnable() {
                    @Override public void run() { openAutoStartSettings(); }
                });
        card.addView(divider());
        addKeepLinkRow(card, "应用详情", "最近任务白名单、自启动等系统设置入口", new Runnable() {
            @Override public void run() { openAppDetailsSettings(); }
        });
        card.addView(divider());
        addKeepLinkRow(card, "查看排查清单", "悬浮窗服务、权限、ROM 白名单排查步骤", new Runnable() {
            @Override public void run() { showKeepAliveChecklist(); }
        });

        TextView close = Ui.text(this, "关闭", 13, Ui.ACCENT, true);
        close.setGravity(Gravity.END);
        close.setPadding(0, Ui.dp(this, 12), 0, 0);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (keepDialog != null) keepDialog.dismiss();
            }
        });
        card.addView(close);

        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LimitScrollView sv = new LimitScrollView(this);
        sv.maxHeight = Math.max(Ui.dp(this, 160), Math.round(getResources().getDisplayMetrics().heightPixels * 0.75f));
        sv.setBackground(card.getBackground());
        sv.setClipToOutline(true);
        card.setBackground(null);
        sv.addView(card);
        d.setContentView(sv);
        d.setCanceledOnTouchOutside(true);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface dialog) {
                if (keepDialog == d) keepDialog = null;
            }
        });
        d.show();
        styleKeepDialog(d, 0.75f);
        keepDialog = d;
    }

    private void styleKeepDialog(Dialog d, float hRatio) {
        try {
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                int max = Ui.dp(this, 430);
                int width = Math.min(max, getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 28));
                if (hRatio > 0f) w.setGravity(Gravity.CENTER);
                w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
                w.setDimAmount(0.45f);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            }
        } catch (Throwable ignored) {}
    }

    private void addKeepSwitchRow(LinearLayout card, String title, String sub, boolean checked,
                                  final Runnable open) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(checked);
        // 开关只反映系统里的真实状态；点击整行去系统设置，未改变系统设置时返回仍是原状态。
        sw.setClickable(false);
        sw.setFocusable(false);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (open != null) open.run(); }
        });
        row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
        card.addView(row);
    }

    private void addKeepPrefSwitchRow(LinearLayout card, String title, String sub,
                                      boolean checked, final String prefKey, final Runnable onChange) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch sw = new Switch(this);
        Ui.tintSwitch(sw);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(MainActivity.this, prefKey, on);
                if (onChange != null) onChange.run();
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sw.setChecked(!sw.isChecked()); }
        });
        row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
        card.addView(row);
    }

    private void addKeepLinkRow(LinearLayout card, String title, String sub, final Runnable open) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (open != null) open.run(); }
        });
        card.addView(row);
    }

    private void showKeepAliveChecklist() {
        String msg = "1. 确认悬浮窗服务存活：\n"
                + "   设置 → 应用 → 键流 → 运行中，或 adb shell dumpsys activity services | grep com.keyflow\n\n"
                + "2. 设置 → 更多 → 后台保活与前台识别：确认使用情况访问仍已开启（部分 ROM 杀进程后会回收）。\n\n"
                + "3. Android 13+ 允许通知：常驻通知被禁用时前台服务更容易被系统回收。\n\n"
                + "4. 国产 ROM 白名单：自启动、电池优化无限制、后台弹出界面、悬浮窗、最近任务锁定/清理白名单。\n\n"
                + "5. 仍识别不到：在游戏里打开一次悬浮窗，或重新打开键流；仍不行可导出诊断。";
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.sheet(this, 26));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 12));
        card.addView(Ui.text(this, "保活排查清单", 18, Ui.INK, true));
        TextView tv = Ui.text(this, msg, 11.5f, Ui.SUB, false);
        tv.setLineSpacing(Ui.dp(this, 2), 1f);
        tv.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        card.addView(tv);
        TextView ok = Ui.button(this, "知道了", true, 44);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (checklistDialog != null) checklistDialog.dismiss();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44));
        blp.topMargin = Ui.dp(this, 6);
        card.addView(ok, blp);
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LimitScrollView sv = new LimitScrollView(this);
        sv.maxHeight = Math.max(Ui.dp(this, 160), Math.round(getResources().getDisplayMetrics().heightPixels * 0.7f));
        sv.setBackground(card.getBackground());
        sv.setClipToOutline(true);
        card.setBackground(null);
        sv.addView(card);
        d.setContentView(sv);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface dialog) {
                if (checklistDialog == d) checklistDialog = null;
            }
        });
        d.show();
        styleKeepDialog(d, 0.7f);
        checklistDialog = d;
    }

    /** GitHub 上的历代版本：缓存一次，之后在「更多-更新日志」原地展开就是这份列表。 */
    private static java.util.List<Updater.Release> releases;
    private static boolean releasesLoading;
    private Accordion logAcc;

    private void loadReleases() {
        if (releasesLoading) return;
        releasesLoading = true;
        Updater.releases(this, new Updater.ListCb() {
            @Override public void onResult(final java.util.List<Updater.Release> list) {
                releasesLoading = false;
                if (list == null || list.isEmpty()) {
                    Notif.toast(MainActivity.this, "取不到版本列表，网络或 GitHub 不通");
                    return;
                }
                releases = list;
                if (logAcc == null) return;
                java.util.ArrayList<Accordion.Item> items = new java.util.ArrayList<Accordion.Item>();
                int ci = -1;
                for (int k = 0; k < list.size(); k++) {
                    Updater.Release r = list.get(k);
                    boolean cur = isCurrentRelease(r.tag);
                    if (cur) ci = k;
                    items.add(cur ? Accordion.Item.row(r.tag, "当前") : Accordion.Item.row(r.tag));
                }
                logAcc.setItems(items);
                logAcc.setSelected(ci);
            }
        });
    }

    private void showReleaseNote(final Updater.Release r) {
        String body = r.body == null ? "" : r.body.trim();
        if (body.length() == 0) body = "这一版没有写更新说明。";
        KfDialog.message(this, false, r.tag, body,
                "在 GitHub 打开", new KfDialog.Action() {
                    @Override public void run() { Updater.openUrl(MainActivity.this, r.url); }
                }, "关闭", null, 0.6f);
    }

    private void captureReset() {
        if (MapService.I == null) {
            Notif.toast(this, "先开启无障碍服务");
            return;
        }
        Notif.toast(this, "按一个键，设为复位热键");
        MapService.capture = new MapService.KeyCapture() {
            @Override public void onCaptured(final int code) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        Cfg.setInt(MainActivity.this, "reset_key", code);
                        render();
                        Notif.toast(MainActivity.this, "复位热键：" + Keys.name(code));
                    }
                });
            }
        };
    }

    private View joyCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "W/A/S/D → 摇杆方向", 13.5f, Ui.INK, true));
        TextView s = Ui.text(this, "同一摇杆的方向共用一根手指；同时按两个方向会自动滑到斜向。也可以到单个键位里手动选方向。", 10, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        card.addView(s);
        TextView auto = Ui.text(this, "自动识别已有的 WASD / 方向键", 12.5f, Ui.ACCENT, true);
        auto.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        auto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { autoTagDirs(); }
        });
        card.addView(auto);
        return card;
    }

    private void autoTagDirs() {
        List<MapItem> items = Cfg.items(this);
        int n = 0;
        for (MapItem m : items) {
            if (m.kind == MapItem.KIND_JOY) continue;
            int d = dirForKey(m.keyCode);
            if (d > 0) {
                m.dir = d;
                m.mode = MapItem.MODE_HOLD;
                n++;
            }
        }
        if (n == 0) {
            Notif.toast(this, "没有找到 W/A/S/D 或方向键");
            return;
        }
        Cfg.saveItems(this, items);
        if (MapService.I != null) MapService.I.reload();
        Notif.toast(this, "已标记 " + n + " 个方向键");
        render();
    }

    private int dirForKey(int code) {
        if (code == KeyEvent.KEYCODE_W || code == KeyEvent.KEYCODE_DPAD_UP) return 1;
        if (code == KeyEvent.KEYCODE_S || code == KeyEvent.KEYCODE_DPAD_DOWN) return 2;
        if (code == KeyEvent.KEYCODE_A || code == KeyEvent.KEYCODE_DPAD_LEFT) return 3;
        if (code == KeyEvent.KEYCODE_D || code == KeyEvent.KEYCODE_DPAD_RIGHT) return 4;
        return 0;
    }

    private String dirName(int d) {
        switch (d) {
            case 1: return "上";
            case 2: return "下";
            case 3: return "左";
            case 4: return "右";
            default: return "";
        }
    }

    /** 一行 + 右侧小字（版本号之类），右箭头仍在最后。 */
    private View moreRowR(String title, String right, View.OnClickListener l) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        row.addView(Ui.text(this, title, 13.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (right != null && right.length() > 0) {
            TextView v = Ui.text(this, right, 11, Ui.FAINT, false);
            v.setPadding(0, 0, Ui.dp(this, 6), 0);
            row.addView(v);
        }
        row.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        row.setOnClickListener(l);
        return row;
    }

    private View moreRow(String title, String sub, View.OnClickListener l) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), sub != null && sub.length() > 0 ? Ui.dp(this, 11) : Ui.dp(this, 9),
                Ui.dp(this, 12), sub != null && sub.length() > 0 ? Ui.dp(this, 11) : Ui.dp(this, 9));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13.5f, Ui.INK, true));
        if (sub != null && sub.length() > 0) {
            TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
            s.setPadding(0, Ui.dp(this, 1), 0, 0);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(new Ico(this, Ico.CHEVRON).color(0xFFC3C0D6),
                new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        row.setOnClickListener(l);
        return row;
    }

    private TextView animChip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12, on ? Ui.ACCENT : Ui.SUB, true);
        t.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
        return t;
    }

    /** 页面动画三个选项的选中态：只改文字颜色，和原来两个 chip 的表现一致。 */
    private void animChipColor(TextView fade, TextView slide, TextView cont, String mode) {
        fade.setTextColor(Cfg.ANIM_FADE.equals(mode) ? Ui.ACCENT : Ui.SUB);
        slide.setTextColor(Cfg.ANIM_SLIDE.equals(mode) ? Ui.ACCENT : Ui.SUB);
        cont.setTextColor(Cfg.ANIM_CONTINUATION.equals(mode) ? Ui.ACCENT : Ui.SUB);
    }

    private TextView styleChip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12.5f, on ? Ui.onGlass(Ui.ACCENT) : Ui.SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(on ? Ui.accentGlassBg(this, 12) : Ui.round(Ui.LAV, 12, this, 0, 0));
        return t;
    }

    private View slider(String title, String sub, final int min, final int max, int value,
                        final int def, final String unit, final IntCb cb) {
        LinearLayout box = Ui.col(this);
        box.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
        LinearLayout head = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, title, 13, Ui.INK, true));
        TextView s = Ui.text(this, sub, 10, Ui.FAINT, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        col.addView(s);
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = Ui.text(this, value + " " + unit, 12, Ui.ACCENT, true);
        head.addView(val);
        box.addView(head);
        SeekBar sb = Ui.slider(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, value - min)));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                val.setText(v + " " + unit);
                cb.on(v);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.addView(sb, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        barRow.addView(Ui.resetSeek(this, sb, def - min), rlp);
        box.addView(barRow);
        return box;
    }

    private boolean a11yOn() {
        try {
            String s = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (s == null) return false;
            String me = getPackageName() + "/" + MapService.class.getName();
            for (String one : s.split(":")) {
                if (one.equalsIgnoreCase(me)) return true;
            }
        } catch (Throwable ignored) {}
        try {
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            if (am != null) {
                for (android.accessibilityservice.AccessibilityServiceInfo info :
                        am.getEnabledAccessibilityServiceList(
                                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                    if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null
                            && getPackageName().equals(info.getResolveInfo().serviceInfo.packageName)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean notifOn() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.areNotificationsEnabled();
        } catch (Throwable t) { return false; }
    }

    interface IntCb { void on(int v); }

    /** 两个 View 叠在一起的小工具（圆形底 + 图标）。 */
    static class FrameWrap extends android.widget.FrameLayout {
        FrameWrap(Context c, View bg, View fg) {
            super(c);
            addView(bg, new LayoutParams(-1, -1));
            LayoutParams lp = new LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER);
            addView(fg, lp);
        }
    }

    static class BubbleDot extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        /** 外围光晕：半径 = 球半径 × glowScale；glowAlpha 是最深处的透明度（0~255）。默认关。 */
        private boolean glow = false;
        private float glowScale = 1.8f;
        private int glowAlpha = 120;
        /** 呼吸系数，在 breatheFrom ~ 1 之间来回。 */
        private float breathe = 1f;
        private float breatheFrom = 0.55f;
        private android.animation.ValueAnimator anim;

        BubbleDot(Context c, int sizeDp) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
        }

        /** 调光晕：外扩倍数（1.4~2.4 比较自然）和最深透明度（0~255）。 */
        void glow(float scale, int alpha) {
            glowScale = Math.max(1.05f, scale);
            glowAlpha = Math.max(0, Math.min(255, alpha));
            invalidate();
        }

        /** 不要光晕（比如缩略图里）。 */
        void noGlow() {
            glow = false;
            stopBreathe();
            invalidate();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (glow) startBreathe();
        }

        @Override protected void onDetachedFromWindow() {
            stopBreathe();
            super.onDetachedFromWindow();
        }

        private void startBreathe() {
            if (anim != null) return;
            anim = android.animation.ValueAnimator.ofFloat(1f, breatheFrom);
            anim.setDuration(2400);
            anim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            anim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            anim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    breathe = (float) (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            anim.start();
        }

        private void stopBreathe() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            breathe = 1f;
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2;
            if (glow && r > 1) {
                float R = r * glowScale;
                int core = ((int) (glowAlpha * breathe) << 24) | (Ui.ACCENT & 0x00FFFFFF);
                gp.setShader(new android.graphics.RadialGradient(cx, cy, R,
                        new int[]{core, 0x00000000},
                        new float[]{0.42f, 1f},
                        android.graphics.Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, R, gp);
                gp.setShader(null);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xE6518BFF);
            canvas.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0x66FFFFFF);
            canvas.drawCircle(cx, cy, r - 1, p);
            p.setColor(Color.WHITE);
            p.setStrokeWidth(2f * d);
            canvas.drawCircle(cx, cy, r * 0.34f, p);
            canvas.drawLine(cx, cy - r * 0.62f, cx, cy - r * 0.42f, p);
            canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.62f, p);
            canvas.drawLine(cx - r * 0.62f, cy, cx - r * 0.42f, cy, p);
            canvas.drawLine(cx + r * 0.42f, cy, cx + r * 0.62f, cy, p);
        }
    }
}
