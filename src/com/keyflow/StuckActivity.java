package com.keyflow;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.MapService;

/* loaded from: classes.dex */
public class StuckActivity extends ZoomActivity {

    private interface IntCb {
        void on(int i);
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        setContentView(build());
    }

    private View build() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.bg(this));
        col.setFitsSystemWindows(true);
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 16.0f), Ui.dp(this, 8.0f));
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                StuckActivity.this.finish();
            }
        });
        row.addView(ico);
        row.addView(Ui.text(this, "卡键解决", 20.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        col.addView(row);
        ScrollView scroll = Ui.scroll(this);
        LinearLayout col2 = Ui.col(this);
        int sidePad = Ui.sidePad(this);
        col2.setPadding(sidePad, Ui.dp(this, 4.0f), sidePad, Ui.dp(this, 26.0f));
        scroll.addView(col2, new FrameLayout.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        TextView text = Ui.text(this, "按键在系统里是「按下 / 抬起」两条事件。连招很快时，抬起事件可能被吞掉，屏幕上那根手指就一直按着。下面四种策略可以叠着开，开了之后都会写进诊断日志。", 10.5f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, Ui.dp(this, 12.0f));
        col2.addView(resetCard());
        col2.addView(text);
        col2.addView(cardOne());
        col2.addView(cardTwo());
        col2.addView(cardThree());
        col2.addView(cardFour());
        col2.addView(cardFive());
        col2.addView(Ui.section(this, "时序"));
        col2.addView(timingCard());
        col2.addView(Ui.section(this, "按住保持"));
        col2.addView(holdCard());
        return col;
    }

    private View timingCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 10.0f);
        card.setLayoutParams(layoutParams);
        card.addView(slider("点击按住时长", "太短游戏不认，太长会变成长按", 8, 120, Cfg.tapMs(this), 28, "ms", new IntCb() { // from class: com.keyflow.StuckActivity.2
            @Override // com.keyflow.StuckActivity.IntCb
            public void on(int i) {
                Cfg.setInt(StuckActivity.this, "tap_ms", i);
            }
        }));
        card.addView(divider());
        card.addView(slider("连点间隔", "连点模式下两次点击的间隔", 35, 300, Cfg.repeatMs(this), 90, "ms", new IntCb() { // from class: com.keyflow.StuckActivity.3
            @Override // com.keyflow.StuckActivity.IntCb
            public void on(int i) {
                Cfg.setInt(StuckActivity.this, "rep_ms", i);
            }
        }));
        card.addView(divider());
        card.addView(slider("丢键看门狗", "这么久没收到按键就自动全部松开", 20, 300, Cfg.watchdogSec(this), 90, "s", new IntCb() { // from class: com.keyflow.StuckActivity.4
            @Override // com.keyflow.StuckActivity.IntCb
            public void on(int i) {
                Cfg.setInt(StuckActivity.this, "dog_s", i);
            }
        }));
        card.addView(divider());
        card.addView(slider("多键重建间隔", "同时按多个键时先松再按的空隙；组合键失灵就调大，移动中按技能会停一下就调小", 0, 60, Cfg.rebuildMs(this), 0, "ms", new IntCb() { // from class: com.keyflow.StuckActivity.5
            @Override // com.keyflow.StuckActivity.IntCb
            public void on(int i) {
                Cfg.setInt(StuckActivity.this, "rebuild_ms", i);
            }
        }));
        return card;
    }

    private View holdCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 10.0f);
        card.setLayoutParams(layoutParams);
        card.addView(Ui.text(this, "长按超过 60 秒时怎么续接", 13.0f, Ui.INK, true));
        TextView text = Ui.text(this, "续接式最稳；个别平板/鸿蒙设备如果松手不灵，再换 60 秒长笔画。", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 3.0f), 0, Ui.dp(this, 10.0f));
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        card.addView(text);
        LinearLayout row = Ui.row(this);
        final TextView styleChip = styleChip("续接（推荐）", Cfg.holdStyle(this) == 0);
        final TextView styleChip2 = styleChip("60 秒长笔画（实验）", Cfg.holdStyle(this) == 1);
        styleChip2.setTextColor(Ui.FAINT);
        row.addView(styleChip, new LinearLayout.LayoutParams(0, Ui.dp(this, 42.0f), 1.0f));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 42.0f), 1.0f);
        layoutParams2.leftMargin = Ui.dp(this, 8.0f);
        row.addView(styleChip2, layoutParams2);
        styleChip.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Cfg.setInt(StuckActivity.this, "hold_style", 0);
                styleChip.setTextColor(Ui.onGlass(Ui.ACCENT));
                styleChip.setBackground(Ui.accentGlassBg(StuckActivity.this, 12.0f));
                styleChip2.setTextColor(Ui.SUB);
                styleChip2.setBackground(Ui.round(Ui.LAV, 12.0f, StuckActivity.this, 0, 0.0f));
            }
        });
        styleChip2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Cfg.setInt(StuckActivity.this, "hold_style", 1);
                styleChip2.setTextColor(Ui.onGlass(Ui.ACCENT));
                styleChip2.setBackground(Ui.accentGlassBg(StuckActivity.this, 12.0f));
                styleChip.setTextColor(Ui.SUB);
                styleChip.setBackground(Ui.round(Ui.LAV, 12.0f, StuckActivity.this, 0, 0.0f));
            }
        });
        card.addView(row);
        return card;
    }

    private View divider() {
        View view = new View(this);
        view.setBackgroundColor(Ui.dark ? 352321535 : -987400);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return view;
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
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.StuckActivity.8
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

    private LinearLayout base(int i, String str, String str2, Switch r11) {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 10.0f);
        card.setLayoutParams(layoutParams);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.keyBadge(this, String.valueOf(i), Ui.ACCENT, 30, 14.0f));
        TextView text = Ui.text(this, str, 15.0f, Ui.INK, true);
        text.setPadding(Ui.dp(this, 10.0f), 0, 0, 0);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (r11 != null) {
            row.addView(r11);
        }
        card.addView(row);
        TextView text2 = Ui.text(this, str2, 10.5f, Ui.SUB, false);
        text2.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text2.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        card.addView(text2);
        return card;
    }

    private Switch mkSwitch(boolean z) {
        Switch r0 = new Switch(this);
        r0.setChecked(z);
        Ui.tintSwitch(r0);
        return r0;
    }

    private View cardOne() {
        Switch mkSwitch = mkSwitch(Cfg.scanOn(this));
        LinearLayout base = base(1, "状态快照与定期对账", "维护一份权威的按键状态表，定期和实际按住的键对账：状态说按着、实际已经抬起，就补一次松开。Ryujinx 用这个办法显著减少了卡键。", mkSwitch);
        final int[] iArr = {Cfg.scanMs(this)};
        final TextView text = Ui.text(this, iArr[0] + " ms", 13.0f, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row.addView(Ui.text(this, "检测间隔", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(text);
        row.addView(smallBtn2);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.max(50, iArr[0] - 50);
                Cfg.setInt(StuckActivity.this, "st_scan_ms", iArr[0]);
                text.setText(iArr[0] + " ms");
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.min(1000, iArr[0] + 50);
                Cfg.setInt(StuckActivity.this, "st_scan_ms", iArr[0]);
                text.setText(iArr[0] + " ms");
            }
        });
        base.addView(row);
        mkSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.StuckActivity.11
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(StuckActivity.this, "st_scan", z);
                Notif.toast(StuckActivity.this, z ? "已开启定期对账" : "已关闭定期对账");
            }
        });
        return base;
    }

    private View cardTwo() {
        Switch mkSwitch = mkSwitch(Cfg.timeoutOn(this));
        LinearLayout base = base(2, "兜底释放与失焦清理", "每个按下都有最长存活时间，超时就强制释放；熄屏、服务中断、切走时也会清空全部按键。适合手柄/键盘偶发丢抬手的情况。", mkSwitch);
        final int[] iArr = {Cfg.timeoutMs(this) / 1000};
        final TextView text = Ui.text(this, iArr[0] + " 秒", 13.0f, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row.addView(Ui.text(this, "最长按住", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(text);
        row.addView(smallBtn2);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.12
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.max(1, iArr[0] - 1);
                Cfg.setInt(StuckActivity.this, "st_timeout_ms", iArr[0] * 1000);
                text.setText(iArr[0] + " 秒");
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.13
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.min(30, iArr[0] + 1);
                Cfg.setInt(StuckActivity.this, "st_timeout_ms", iArr[0] * 1000);
                text.setText(iArr[0] + " 秒");
            }
        });
        base.addView(row);
        TextView text2 = Ui.text(this, "注意：有的键盘长按不发送重复事件，超时设置太短会把正常长按也松开。建议 5 秒以上。", 9.5f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        base.addView(text2);
        mkSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.StuckActivity.14
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(StuckActivity.this, "st_timeout", z);
                Notif.toast(StuckActivity.this, z ? "已开启兜底释放" : "已关闭兜底释放");
            }
        });
        return base;
    }

    private View cardThree() {
        Switch mkSwitch = mkSwitch(Cfg.debounceOn(this));
        LinearLayout base = base(3, "事件串行化与防抖", "所有注入都排在主线程一条队列里，按下和抬起严格按顺序执行；连发产生的重复按下会被忽略，不会把状态机打乱。", mkSwitch);
        final int[] iArr = {Cfg.debounceMs(this)};
        final TextView text = Ui.text(this, iArr[0] + " ms", 13.0f, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row.addView(Ui.text(this, "防抖间隔", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(text);
        row.addView(smallBtn2);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.15
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.max(0, iArr[0] - 10);
                Cfg.setInt(StuckActivity.this, "st_db_ms", iArr[0]);
                text.setText(iArr[0] + " ms");
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.16
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.min(300, iArr[0] + 10);
                Cfg.setInt(StuckActivity.this, "st_db_ms", iArr[0]);
                text.setText(iArr[0] + " ms");
            }
        });
        base.addView(row);
        mkSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.StuckActivity.17
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(StuckActivity.this, "st_db", z);
                Notif.toast(StuckActivity.this, z ? "已开启防抖" : "已关闭防抖");
            }
        });
        return base;
    }

    private View cardFour() {
        LinearLayout base = base(4, "诊断日志与状态转储", "卡键的时候点下面的按钮，把内部按键状态表写进诊断日志：哪个键还标着「按下」、屏幕上有几根手指，一眼就能看出来。", null);
        TextView button = Ui.button(this, "转储当前按键状态", false, 46);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f));
        layoutParams.topMargin = Ui.dp(this, 12.0f);
        base.addView(button, layoutParams);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.18
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MapService mapService = MapService.I;
                if (mapService == null) {
                    Notif.toast(StuckActivity.this, "无障碍服务没开，读不到状态");
                    return;
                }
                Diag.add("状态转储\n" + mapService.stateDump());
                Notif.toast(StuckActivity.this, "已写入日志，去诊断页复制");
            }
        });
        TextView text = Ui.text(this, "打开诊断页 →", 12.0f, Ui.ACCENT, true);
        text.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.19
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                StuckActivity.this.startActivity(new Intent(StuckActivity.this, (Class<?>) DiagActivity.class));
            }
        });
        base.addView(text);
        return base;
    }

    private View cardFive() {
        Switch mkSwitch = mkSwitch(Cfg.cleanOn(this));
        LinearLayout base = base(5, "干净重建（实验，兼容 Flash 游戏）", "加按键时先把所有手指正常抬起（发抬起事件，而不是取消），隔一帧再按下。Adobe AIR / Flash 游戏常常不处理「取消」，取消会让它以为键还按着。默认关闭，卡键依旧时可以打开试试；代价是按住中的技能会被打断一瞬。", mkSwitch);
        final int[] iArr = {Cfg.cleanGapMs(this)};
        final TextView text = Ui.text(this, iArr[0] + " ms", 13.0f, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row.addView(Ui.text(this, "抬起后等待", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(text);
        row.addView(smallBtn2);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.20
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.max(8, iArr[0] - 4);
                Cfg.setInt(StuckActivity.this, "st_clean_ms", iArr[0]);
                text.setText(iArr[0] + " ms");
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.StuckActivity.21
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                iArr[0] = Math.min(80, iArr[0] + 4);
                Cfg.setInt(StuckActivity.this, "st_clean_ms", iArr[0]);
                text.setText(iArr[0] + " ms");
            }
        });
        base.addView(row);
        TextView text2 = Ui.text(this, "等待时间太短游戏可能来不及处理抬起，太长按住中的技能会被打断得更明显。24ms 左右一般够用。", 9.5f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        base.addView(text2);
        mkSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.StuckActivity.22
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Cfg.setBool(StuckActivity.this, "st_clean", z);
                Notif.toast(StuckActivity.this, z ? "已开启干净重建" : "已关闭干净重建");
            }
        });
        return base;
    }

    private TextView smallBtn(String str) {
        TextView text = Ui.text(this, str, 16.0f, Ui.ACCENT, true);
        text.setGravity(17);
        text.setBackground(Ui.round(Ui.LAV, 10.0f, this, 0, 0.0f));
        text.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34.0f), Ui.dp(this, 34.0f)));
        return text;
    }

    private View resetCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "复位热键", 15.0f, Ui.INK, true));
        TextView text = Ui.text(this, "卡键、松不开时按一下这个键，立刻松开屏幕上所有手指。", 10.0f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 3.0f), 0, Ui.dp(this, 10.0f));
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        card.addView(text);
        TextView button = Ui.button(this, Cfg.resetKey(this) < 0 ? "配置复位热键" : "复位热键：" + Keys.name(Cfg.resetKey(this)), true, 46);
        button.setOnClickListener(new AnonymousClass23());
        card.addView(button, new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f)));
        return card;
    }

    /* renamed from: com.keyflow.StuckActivity$23, reason: invalid class name */
    class AnonymousClass23 implements View.OnClickListener {
        AnonymousClass23() {
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            if (MapService.I == null) {
                Notif.toast(StuckActivity.this, "先开启无障碍服务");
            } else {
                Notif.toast(StuckActivity.this, "按一个键设为复位热键");
                MapService.capture = new MapService.KeyCapture() { // from class: com.keyflow.StuckActivity.23.1
                    @Override // com.keyflow.MapService.KeyCapture
                    public void onCaptured(final int i) {
                        StuckActivity.this.runOnUiThread(new Runnable() { // from class: com.keyflow.StuckActivity.23.1.1
                            @Override // java.lang.Runnable
                            public void run() {
                                Cfg.setInt(StuckActivity.this, "reset_key", i);
                                Notif.toast(StuckActivity.this, "复位热键：" + Keys.name(i));
                                StuckActivity.this.recreate();
                            }
                        });
                    }
                };
            }
        }
    }
}
