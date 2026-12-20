package com.dsh.keyflow;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 卡键解决：四种策略，各自可以单独开关。 */
public class StuckActivity extends ZoomActivity {

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(build());
    }

    private View build() {
        LinearLayout root = Ui.col(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        back.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, "卡键解决", 20, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);

        ScrollView sc = new ScrollView(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, Ui.dp(this, 4), sp, Ui.dp(this, 26));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView intro = Ui.text(this,
                "按键在系统里是「按下 / 抬起」两条事件。连招很快时，抬起事件可能被吞掉，屏幕上那根手指就一直按着。下面四种策略可以叠着开，开了之后都会写进诊断日志。",
                10.5f, Ui.FAINT, false);
        intro.setLineSpacing(Ui.dp(this, 3), 1f);
        intro.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 12));
        content.addView(resetCard());

content.addView(intro);

        content.addView(cardOne());
        content.addView(cardTwo());
        content.addView(cardThree());
        content.addView(cardFour());
        content.addView(cardFive());
        content.addView(Ui.section(this, "时序"));
        content.addView(timingCard());
        content.addView(Ui.section(this, "按住保持"));
        content.addView(holdCard());

        return root;
    }

    private interface IntCb { void on(int v); }

    private View timingCard() {
        LinearLayout tim = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 10);
        tim.setLayoutParams(lp);
        tim.addView(slider("点击按住时长", "太短游戏不认，太长会变成长按", 8, 120, Cfg.tapMs(this), 28, "ms",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(StuckActivity.this, "tap_ms", v); } }));
        tim.addView(divider());
        tim.addView(slider("连点间隔", "连点模式下两次点击的间隔", 35, 300, Cfg.repeatMs(this), 90, "ms",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(StuckActivity.this, "rep_ms", v); } }));
        tim.addView(divider());
        tim.addView(slider("丢键看门狗", "这么久没收到按键就自动全部松开", 20, 300, Cfg.watchdogSec(this), 90, "s",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(StuckActivity.this, "dog_s", v); } }));
        tim.addView(divider());
        tim.addView(slider("多键重建间隔", "同时按多个键时先松再按的空隙；组合键失灵就调大，移动中按技能会停一下就调小", 0, 60, Cfg.rebuildMs(this), 0, "ms",
                new IntCb() { @Override public void on(int v) { Cfg.setInt(StuckActivity.this, "rebuild_ms", v); } }));
        return tim;
    }

    private View holdCard() {
        LinearLayout hold = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 10);
        hold.setLayoutParams(lp);
        hold.addView(Ui.text(this, "长按超过 60 秒时怎么续接", 13, Ui.INK, true));
        TextView hs = Ui.text(this, "续接式最稳；个别平板/鸿蒙设备如果松手不灵，再换 60 秒长笔画。", 10, Ui.FAINT, false);
        hs.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 10));
        hs.setLineSpacing(Ui.dp(this, 2), 1f);
        hold.addView(hs);
        LinearLayout chips = Ui.row(this);
        final TextView a = styleChip("续接（推荐）", Cfg.holdStyle(this) == 0);
        final TextView b = styleChip("60 秒长笔画（实验）", Cfg.holdStyle(this) == 1);
        b.setTextColor(Ui.FAINT);
        chips.addView(a, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1);
        blp.leftMargin = Ui.dp(this, 8);
        chips.addView(b, blp);
        a.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(StuckActivity.this, "hold_style", 0);
                a.setTextColor(Color.WHITE); a.setBackground(Ui.accentGrad(StuckActivity.this, 12));
                b.setTextColor(Ui.SUB); b.setBackground(Ui.round(Ui.LAV, 12, StuckActivity.this, 0, 0));
            }
        });
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Cfg.setInt(StuckActivity.this, "hold_style", 1);
                b.setTextColor(Color.WHITE); b.setBackground(Ui.accentGrad(StuckActivity.this, 12));
                a.setTextColor(Ui.SUB); a.setBackground(Ui.round(Ui.LAV, 12, StuckActivity.this, 0, 0));
            }
        });
        hold.addView(chips);
        return hold;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(Ui.dark ? 0x14FFFFFF : 0xFFF0EEF8);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    private TextView styleChip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12.5f, on ? Color.WHITE : Ui.SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(on ? Ui.accentGrad(this, 12) : Ui.round(Ui.LAV, 12, this, 0, 0));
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

    private LinearLayout base(int index, String title, String desc, Switch sw) {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(lp);

        LinearLayout head = Ui.row(this);
        head.addView(Ui.keyBadge(this, String.valueOf(index), Ui.ACCENT, 30, 14));
        TextView t = Ui.text(this, title, 15, Ui.INK, true);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (sw != null) head.addView(sw);
        card.addView(head);

        TextView d = Ui.text(this, desc, 10.5f, Ui.SUB, false);
        d.setLineSpacing(Ui.dp(this, 3), 1f);
        d.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(d);
        return card;
    }

    private Switch mkSwitch(boolean on) {
        Switch s = new Switch(this);
        s.setChecked(on);
        Ui.tintSwitch(s);
        return s;
    }

    private View cardOne() {
        final boolean on = Cfg.scanOn(this);
        Switch sw = mkSwitch(on);
        LinearLayout card = base(1, "状态快照与定期对账",
                "维护一份权威的按键状态表，定期和实际按住的键对账：状态说按着、实际已经抬起，就补一次松开。Ryujinx 用这个办法显著减少了卡键。", sw);

        final int[] ms = {Cfg.scanMs(this)};
        final TextView val = Ui.text(this, ms[0] + " ms", 13, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(Ui.text(this, "检测间隔", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ms[0] = Math.max(50, ms[0] - 50);
                Cfg.setInt(StuckActivity.this, "st_scan_ms", ms[0]);
                val.setText(ms[0] + " ms");
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ms[0] = Math.min(1000, ms[0] + 50);
                Cfg.setInt(StuckActivity.this, "st_scan_ms", ms[0]);
                val.setText(ms[0] + " ms");
            }
        });
        card.addView(row);

        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                Cfg.setBool(StuckActivity.this, "st_scan", v);
                Notif.toast(StuckActivity.this, v ? "已开启定期对账" : "已关闭定期对账");
            }
        });
        return card;
    }

    private View cardTwo() {
        Switch sw = mkSwitch(Cfg.timeoutOn(this));
        LinearLayout card = base(2, "兜底释放与失焦清理",
                "每个按下都有最长存活时间，超时就强制释放；熄屏、服务中断、切走时也会清空全部按键。适合手柄/键盘偶发丢抬手的情况。", sw);

        final int[] sec = {Cfg.timeoutMs(this) / 1000};
        final TextView val = Ui.text(this, sec[0] + " 秒", 13, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(Ui.text(this, "最长按住", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sec[0] = Math.max(1, sec[0] - 1);
                Cfg.setInt(StuckActivity.this, "st_timeout_ms", sec[0] * 1000);
                val.setText(sec[0] + " 秒");
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sec[0] = Math.min(30, sec[0] + 1);
                Cfg.setInt(StuckActivity.this, "st_timeout_ms", sec[0] * 1000);
                val.setText(sec[0] + " 秒");
            }
        });
        card.addView(row);

        TextView tip = Ui.text(this, "注意：有的键盘长按不发送重复事件，超时设置太短会把正常长按也松开。建议 5 秒以上。",
                9.5f, Ui.FAINT, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(tip);

        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                Cfg.setBool(StuckActivity.this, "st_timeout", v);
                Notif.toast(StuckActivity.this, v ? "已开启兜底释放" : "已关闭兜底释放");
            }
        });
        return card;
    }

    private View cardThree() {
        Switch sw = mkSwitch(Cfg.debounceOn(this));
        LinearLayout card = base(3, "事件串行化与防抖",
                "所有注入都排在主线程一条队列里，按下和抬起严格按顺序执行；连发产生的重复按下会被忽略，不会把状态机打乱。", sw);

        final int[] ms = {Cfg.debounceMs(this)};
        final TextView val = Ui.text(this, ms[0] + " ms", 13, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(Ui.text(this, "防抖间隔", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ms[0] = Math.max(0, ms[0] - 10);
                Cfg.setInt(StuckActivity.this, "st_db_ms", ms[0]);
                val.setText(ms[0] + " ms");
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ms[0] = Math.min(300, ms[0] + 10);
                Cfg.setInt(StuckActivity.this, "st_db_ms", ms[0]);
                val.setText(ms[0] + " ms");
            }
        });
        card.addView(row);

        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                Cfg.setBool(StuckActivity.this, "st_db", v);
                Notif.toast(StuckActivity.this, v ? "已开启防抖" : "已关闭防抖");
            }
        });
        return card;
    }

    private View cardFour() {
        LinearLayout card = base(4, "诊断日志与状态转储",
                "卡键的时候点下面的按钮，把内部按键状态表写进诊断日志：哪个键还标着「按下」、屏幕上有几根手指，一眼就能看出来。", null);

        TextView dump = Ui.button(this, "转储当前按键状态", false, 46);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        lp.topMargin = Ui.dp(this, 12);
        card.addView(dump, lp);
        dump.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                MapService s = MapService.I;
                if (s == null) {
                    Notif.toast(StuckActivity.this, "无障碍服务没开，读不到状态");
                    return;
                }
                String d = s.stateDump();
                Diag.add("状态转储\n" + d);
                Notif.toast(StuckActivity.this, "已写入日志，去诊断页复制");
            }
        });

        TextView go = Ui.text(this, "打开诊断页 →", 12, Ui.ACCENT, true);
        go.setPadding(0, Ui.dp(this, 12), 0, 0);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new android.content.Intent(StuckActivity.this, DiagActivity.class));
            }
        });
        card.addView(go);
        return card;
    }

    private View cardFive() {
        Switch sw = mkSwitch(Cfg.cleanOn(this));
        LinearLayout card = base(5, "干净重建（实验，兼容 Flash 游戏）",
                "加按键时先把所有手指正常抬起（发抬起事件，而不是取消），隔一帧再按下。Adobe AIR / Flash 游戏常常不处理「取消」，取消会让它以为键还按着。默认关闭，卡键依旧时可以打开试试；代价是按住中的技能会被打断一瞬。",
                sw);

        final int[] ms = {Cfg.cleanGapMs(this)};
        final TextView val = Ui.text(this, ms[0] + " ms", 13, Ui.ACCENT, true);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(Ui.text(this, "抬起后等待", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ms[0] = Math.max(8, ms[0] - 4);
                Cfg.setInt(StuckActivity.this, "st_clean_ms", ms[0]);
                val.setText(ms[0] + " ms");
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ms[0] = Math.min(80, ms[0] + 4);
                Cfg.setInt(StuckActivity.this, "st_clean_ms", ms[0]);
                val.setText(ms[0] + " ms");
            }
        });
        card.addView(row);

        TextView tip = Ui.text(this, "等待时间太短游戏可能来不及处理抬起，太长按住中的技能会被打断得更明显。24ms 左右一般够用。",
                9.5f, Ui.FAINT, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(tip);

        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                Cfg.setBool(StuckActivity.this, "st_clean", v);
                Notif.toast(StuckActivity.this, v ? "已开启干净重建" : "已关闭干净重建");
            }
        });
        return card;
    }

    private TextView smallBtn(String s) {
        TextView t = Ui.text(this, s, 16, Ui.ACCENT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.LAV, 10, this, 0, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        return t;
    }

    private View resetCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "复位热键", 15, Ui.INK, true));
        TextView sub = Ui.text(this, "卡键、松不开时按一下这个键，立刻松开屏幕上所有手指。", 10, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 10));
        sub.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(sub);
        TextView cfg = Ui.button(this, Cfg.resetKey(this) < 0 ? "配置复位热键" : "复位热键：" + Keys.name(Cfg.resetKey(this)), true, 46);
        cfg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MapService.I == null) {
                    Notif.toast(StuckActivity.this, "先开启无障碍服务");
                    return;
                }
                Notif.toast(StuckActivity.this, "按一个键设为复位热键");
                MapService.capture = new MapService.KeyCapture() {
                    @Override public void onCaptured(final int code) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                Cfg.setInt(StuckActivity.this, "reset_key", code);
                                Notif.toast(StuckActivity.this, "复位热键：" + Keys.name(code));
                                recreate();
                            }
                        });
                    }
                };
            }
        });
        card.addView(cfg, new LinearLayout.LayoutParams(-1, Ui.dp(this, 46)));
        return card;
    }

}
