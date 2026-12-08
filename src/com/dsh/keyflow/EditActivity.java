package com.dsh.keyflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class EditActivity extends ZoomActivity {
    private static final int REQ_APP = 51;

    private MapItem item;
    private boolean isNew;
    private int mode;
    private final TextView[] chips = new TextView[4];
    private TextView keyText;
    private TextView posText;
    private TextView targetText;
    private TextView repeatValue;
    private LinearLayout repeatBox;
    private TextView dragValue;
    private LinearLayout dragBox;
    private View dirSection;
    private View dirCardBox;
    private int repeatMs;
    private int ox, oy;
    private int dir;
    private int kind;
    private int radius;
    private TextView radiusValue;
    private Switch dirSwitch;
    private LinearLayout dirChipsRow;
    private final TextView[] dirChips = new TextView[4];
    private final TextView[] dirStatus = new TextView[5];
    private android.widget.CompoundButton.OnCheckedChangeListener dirListener;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        int id = getIntent().getIntExtra("id", -1);
        isNew = id < 0;
        item = isNew ? new MapItem() : Cfg.find(this, id);
        if (item == null) {
            item = new MapItem();
            isNew = true;
        }
        if (item.id == 0) item.id = Cfg.nextId(this);
        if (isNew) {
            String p = getIntent().getStringExtra("pkgs");
            if (p != null) item.pkgs = p;
            if (getIntent().getBooleanExtra("swipe", false)) {
                item.sx = -2;   // 标记：滑动按键，起终点去悬浮球面板里设置
                item.sy = -2;
            }
        }
        int extraKind = getIntent().getIntExtra("kind", 0);
        if (isNew) {
            item.kind = extraKind;
            if (item.kind == MapItem.KIND_JOY) {
                item.keyCode = -1;
                item.radius = 120;
                item.padR = 90;
                item.mode = MapItem.MODE_HOLD;
            } else if (item.kind == MapItem.KIND_WHEEL) {
                item.keyCode = -1;
                item.mode = MapItem.MODE_HOLD;
            } else if (item.kind == MapItem.KIND_VIEW) {
                item.keyCode = -1;
                item.mode = MapItem.MODE_HOLD;
                item.vdist = 260;
            }
        }
        kind = item.kind;
        radius = item.radius > 0 ? item.radius : 120;
        mode = item.mode;
        dir = item.dir;
        repeatMs = item.repeatMs > 0 ? item.repeatMs : Cfg.repeatMs(this);
        ox = item.ox;
        oy = item.oy;
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(build());
        updateAll();
        if (isNew && kind == MapItem.KIND_KEY && item.keyCode == -1) {
            keyText.postDelayed(new Runnable() {
                @Override public void run() { captureKey(); }
            }, 300);
        }
    }

    private View build() {
        LinearLayout root = Ui.col(this);
        root.setBackground(Ui.bg(this));
        root.setFitsSystemWindows(true);
        root.addView(topBar());

        ScrollView sc = new ScrollView(this);
        LinearLayout content = Ui.col(this);
        int sp = Ui.sidePad(this);
        content.setPadding(sp, Ui.dp(this, 4), sp, Ui.dp(this, 24));
        sc.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));

        if (kind == MapItem.KIND_WHEEL) {
            content.addView(wheelCard());
        } else if (kind == MapItem.KIND_VIEW) {
            content.addView(viewCard());
        } else if (kind == MapItem.KIND_JOY) {
            content.addView(joyCard());
        } else {
            content.addView(keyCard());
            content.addView(comboCard());
            content.addView(Ui.section(this, "模式"));
            content.addView(modeCard());
            dirSection = Ui.section(this, "摇杆方向");
            content.addView(dirSection);
            dirCardBox = dirCard();
            content.addView(dirCardBox);

        }

        content.addView(Ui.section(this, "范围"));
        content.addView(targetCard());

        TextView hint = Ui.text(this, "定位用屏幕像素，不做比例换算；换设备或改分辨率后要重新定位。", 10.5f, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 14), 0, 0);
        hint.setLineSpacing(Ui.dp(this, 3), 1f);

        if (kind != MapItem.KIND_VIEW && kind != MapItem.KIND_WHEEL) {
            content.addView(Ui.section(this, "位置"));
            content.addView(positionCard());
            content.addView(Ui.section(this, "微调"));
            content.addView(fineCard());
            content.addView(hint);
        } else if (kind == MapItem.KIND_WHEEL) {
            content.addView(Ui.section(this, "位置"));
            content.addView(positionCard());
            content.addView(hint);
        } else if (item.vinput == 0) {
            content.addView(Ui.section(this, "位置"));
            content.addView(positionCard());
            content.addView(hint);
        }

        root.addView(bottomBar());
        return root;
    }

    private View topBar() {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        Ico back = new Ico(this, Ico.BACK);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        back.setLayoutParams(blp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        String head;
        if (kind == MapItem.KIND_WHEEL) head = isNew ? "添加摇杆" : "编辑摇杆";
        else if (kind == MapItem.KIND_VIEW) head = isNew ? "添加视野滑动" : "编辑视野滑动";
        else if (kind == MapItem.KIND_JOY) head = isNew ? "添加触摸摇杆" : "编辑触摸摇杆";
        else head = isNew ? "添加键位" : "编辑键位";
        TextView t = Ui.text(this, head, 20, Ui.INK, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.leftMargin = Ui.dp(this, 4);
        bar.addView(t, tlp);
        if (!isNew) {
            Ico del = new Ico(this, Ico.TRASH).color(0xFFB0ADC2);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38));
            del.setLayoutParams(dlp);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { askDelete(); }
            });
            bar.addView(del);
        }
        return bar;
    }

    private View keyCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        keyText = Ui.keyBadge(this, "—", Ui.ACCENT, 76, 24);
        row.addView(keyText);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 16), 0, 0, 0);
        col.addView(Ui.text(this, "按键", 11, Ui.FAINT, false));
        TextView big = Ui.text(this, "点击录制 / 更换", 16, Ui.INK, true);
        big.setPadding(0, Ui.dp(this, 3), 0, 0);
        TextView sub = Ui.text(this, "支持键盘、手柄按键，可连续录多个键", 10.5f, Ui.FAINT, false);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(big);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(row);
        comboLine = Ui.text(this, "", 10.5f, Ui.ACCENT, true);
        comboLine.setPadding(0, Ui.dp(this, 8), 0, 0);
        comboLine.setVisibility(View.GONE);
        card.addView(comboLine);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { captureKey(); }
        });
        return card;
    }

    private View modeCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        String[] names = {"点击", "按住", "连点", "拖动"};
        for (int i = 0; i < 4; i++) {
            final int m = i;
            TextView c = Ui.text(this, names[i], 13, Ui.SUB, true);
            c.setGravity(Gravity.CENTER);
            c.setBackground(Ui.round(Ui.LAV, 12, this, 0, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1);
            if (i > 0) p.leftMargin = Ui.dp(this, 8);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (dir > 0 && m != MapItem.MODE_HOLD) {
                        Notif.toast(EditActivity.this, "方向键固定为按住");
                        return;
                    }
                    mode = m;
                    updateMode();
                }
            });
            chips[i] = c;
            row.addView(c, p);
        }
        card.addView(row);
        TextView desc = Ui.text(this, "", 10.5f, Ui.FAINT, false);
        desc.setId(android.R.id.text1);
        desc.setPadding(0, Ui.dp(this, 10), 0, 0);
        desc.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(desc);

        // 模式相关的附加设置都放同一张卡里（自动偏移 / 连点间隔 / 点击后延迟）
        jitterBox = Ui.col(this);
        jitterBox.setPadding(0, Ui.dp(this, 14), 0, 0);
        jitterBox.addView(sepLine());
        LinearLayout jRow = Ui.row(this);
        jRow.setPadding(0, Ui.dp(this, 12), 0, 0);
        LinearLayout jCol = Ui.col(this);
        jCol.addView(Ui.text(this, "自动偏移", 13, Ui.INK, true));
        TextView js = Ui.text(this, "每次按下时在设定范围内随机落点", 10, Ui.FAINT, false);
        js.setLineSpacing(Ui.dp(this, 2), 1f);
        js.setPadding(0, Ui.dp(this, 2), 0, 0);
        jCol.addView(js);
        jRow.addView(jCol, new LinearLayout.LayoutParams(0, -2, 1));
        jitterSwitch = new Switch(this);
        Ui.tintSwitch(jitterSwitch);
        jitterSwitch.setChecked(item.jitter > 0);
        jitterSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                item.jitter = on ? (item.jitter > 0 ? item.jitter : 60) : 0;
                updateJitter();
            }
        });
        jRow.addView(jitterSwitch);
        jitterBox.addView(jRow);

        jitterRange = Ui.row(this);
        jitterRange.setPadding(0, Ui.dp(this, 10), 0, 0);
        jitterRange.addView(Ui.text(this, "偏移范围", 12.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView jMinus = smallBtn("−");
        jitterValue = Ui.text(this, "", 12.5f, Ui.SUB, true);
        jitterValue.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        TextView jPlus = smallBtn("＋");
        jitterRange.addView(jMinus);
        jitterRange.addView(jitterValue);
        jitterRange.addView(jPlus);
        jMinus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.jitter = Math.max(10, item.jitter - 10);
                updateJitter();
            }
        });
        jPlus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.jitter = Math.min(300, item.jitter + 10);
                updateJitter();
            }
        });
        jitterBox.addView(jitterRange);
        card.addView(jitterBox);

        repeatBox = repeatBlock();
        dragBox = dragBlock();
        card.addView(repeatBox);
        card.addView(dragBox);
        return card;
    }

    private LinearLayout jitterBox, jitterRange;
    private TextView jitterValue;
    private Switch jitterSwitch;

    private View sepLine() {
        View v = new View(this);
        v.setBackgroundColor(0x14000000);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    private View dirCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "作为摇杆方向", 13, Ui.INK, true));
        TextView s = Ui.text(this, "同一摇杆的 W/A/S/D 只占一根手指；两个方向同时按会自动滑到斜向", 10, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 2), 1f);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        dirSwitch = new Switch(this);
        Ui.tintSwitch(dirSwitch);
        dirSwitch.setOnCheckedChangeListener(null);
        dirSwitch.setChecked(dir > 0);
        dirListener = new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                if (checked) {
                    if (dir == 0) dir = 1;
                    mode = MapItem.MODE_HOLD;
                    item.comboKeys = null;   // 组合键不能当摇杆方向
                    item.combo = 0;
                    updateKey();
                } else {
                    dir = 0;
                }
                updateDir();
                updateMode();
            }
        };
        dirSwitch.setOnCheckedChangeListener(dirListener);
        row.addView(dirSwitch);
        card.addView(row);

        dirChipsRow = Ui.row(this);
        dirChipsRow.setPadding(0, Ui.dp(this, 10), 0, 0);
        String[] names = {"上", "下", "左", "右"};
        for (int i = 0; i < 4; i++) {
            final int d = i + 1;
            TextView c = Ui.text(this, names[i], 12.5f, Ui.SUB, true);
            c.setGravity(Gravity.CENTER);
            c.setBackground(Ui.round(Ui.LAV, 10, this, 0, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
            if (i > 0) p.leftMargin = Ui.dp(this, 6);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dir = d;
                    mode = MapItem.MODE_HOLD;
                    updateDir();
                    updateMode();
                }
            });
            dirChips[i] = c;
            dirChipsRow.addView(c, p);
        }
        card.addView(dirChipsRow);
        return card;
    }

    private void updateDir() {
        if (dirChips[0] == null) return;
        if (dirSwitch != null) {
            dirSwitch.setOnCheckedChangeListener(null);
            dirSwitch.setChecked(dir > 0);
            dirSwitch.setOnCheckedChangeListener(dirListener);
        }
        if (dirChipsRow != null) {
            dirChipsRow.setVisibility(dir > 0 ? View.VISIBLE : View.GONE);
        }
        for (int i = 0; i < 4; i++) {
            boolean on = dir == i + 1;
            dirChips[i].setTextColor(on ? Color.WHITE : Ui.SUB);
            dirChips[i].setBackground(on ? Ui.accentGrad(this, 10) : Ui.round(Ui.LAV, 10, this, 0, 0));
        }
    }

    private View viewCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout vhead = Ui.row(this);
        vhead.addView(Ui.text(this, "视野滑动", 17, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        viewModeBar = Ui.text(this, "", 12.5f, Color.WHITE, true);
        viewModeBar.setGravity(Gravity.CENTER);
        viewModeBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        viewModeBar.setBackground(Ui.ripple(this, Ui.accentGrad(this, 10)));
        viewModeBar.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vinput = item.vinput == 1 ? 0 : 1;
                Cfg.upsert(EditActivity.this, item);
                if (MapService.I != null) MapService.I.reload();
                updateViewRows();
                Notif.toast(EditActivity.this, item.vinput == 1 ? "当前为鼠标滑动模式" : "当前为键盘滑动模式");
            }
        });
        TextView switchTip = Ui.text(this, "点击可切换滑动模式", 9.5f, Ui.FAINT, false);
        switchTip.setPadding(0, 0, Ui.dp(this, 6), 0);
        vhead.addView(switchTip);
        vhead.addView(viewModeBar);
        card.addView(vhead);
        TextView s = Ui.text(this, "用方向键模拟一根手指从视野中心往外移。平滑：按住越久滑得越远；间隔：点一下滑固定一段，长按也只算一次。方向键不用定位。", 10.5f, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 10));
        card.addView(s);

        final TextView m0 = Ui.text(this, "平滑移动", 13, Color.WHITE, true);
        final TextView m1 = Ui.text(this, "间隔移动", 13, Ui.SUB, true);
        m0.setGravity(Gravity.CENTER);
        m1.setGravity(Gravity.CENTER);
        m0.setBackground(Ui.accentGrad(this, 12));
        m1.setBackground(Ui.round(Ui.LAV, 12, this, 0, 0));
        LinearLayout modes = Ui.row(this);
        LinearLayout.LayoutParams p0 = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1);
        p1.leftMargin = Ui.dp(this, 8);
        modes.addView(m0, p0);
        modes.addView(m1, p1);
        vModeBox = modes;
        card.addView(modes);
        m0.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.viewMode = 0;
                m0.setTextColor(Color.WHITE);
                m0.setBackground(Ui.accentGrad(EditActivity.this, 12));
                m1.setTextColor(Ui.SUB);
                m1.setBackground(Ui.round(Ui.LAV, 12, EditActivity.this, 0, 0));
                updateViewRows();
            }
        });
        m1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.viewMode = 1;
                m1.setTextColor(Color.WHITE);
                m1.setBackground(Ui.accentGrad(EditActivity.this, 12));
                m0.setTextColor(Ui.SUB);
                m0.setBackground(Ui.round(Ui.LAV, 12, EditActivity.this, 0, 0));
                updateViewRows();
            }
        });
        if (item.viewMode == 1) {
            m0.setTextColor(Ui.SUB);
            m0.setBackground(Ui.round(Ui.LAV, 12, this, 0, 0));
            m1.setTextColor(Color.WHITE);
            m1.setBackground(Ui.accentGrad(this, 12));
        }

        final TextView dv = Ui.text(this, item.vdist + " px", 13, Ui.ACCENT, true);
        LinearLayout drow = Ui.row(this);
        drow.setPadding(0, Ui.dp(this, 14), 0, 0);
        drow.addView(Ui.text(this, "间隔距离", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        TextView plus = smallBtn("＋");
        drow.addView(minus);
        drow.addView(dv);
        drow.addView(plus);
        card.addView(drow);
        vDistRow = drow;
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vdist = Math.max(80, item.vdist - 20);
                dv.setText(item.vdist + " px");
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vdist = Math.min(1200, item.vdist + 20);
                dv.setText(item.vdist + " px");
            }
        });

        final TextView sv = Ui.text(this, item.vspeed + " px/s", 13, Ui.ACCENT, true);
        LinearLayout srow = Ui.row(this);
        srow.setPadding(0, Ui.dp(this, 14), 0, 0);
        srow.addView(Ui.text(this, "滑动速度", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView sminus = smallBtn("−");
        TextView splus = smallBtn("＋");
        srow.addView(sminus);
        srow.addView(sv);
        srow.addView(splus);
        card.addView(srow);
        vSpeedRow = srow;
        sminus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vspeed = Math.max(200, item.vspeed - 100);
                sv.setText(item.vspeed + " px/s");
            }
        });
        splus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vspeed = Math.min(2400, item.vspeed + 100);
                sv.setText(item.vspeed + " px/s");
            }
        });

        TextView dt = Ui.text(this, "方向键", 13, Ui.INK, true);
        dt.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 2));
        LinearLayout dirBox = Ui.col(this);
        dirBox.addView(dt);
        card.addView(dirBox);
        for (int d = 1; d <= 4; d++) {
            final int dd = d;
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            row.addView(Ui.text(this, dirName(d), 13, Ui.INK, true), new LinearLayout.LayoutParams(Ui.dp(this, 36), -2));
            dirStatus[d] = Ui.text(this, "", 12, Ui.ACCENT, true);
            row.addView(dirStatus[d], new LinearLayout.LayoutParams(0, -2, 1));
            TextView pick = Ui.text(this, "选择", 12, Ui.ACCENT, true);
            pick.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6));
            row.addView(pick);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { captureDir(dd); }
            });
            dirBox.addView(row);
        }

        TextView auto = Ui.button(this, "自动识别 ↑↓←→", false, 44);
        auto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { autoDirs(true); }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44));
        alp.topMargin = Ui.dp(this, 10);
        dirBox.addView(auto, alp);

        TextView hint = Ui.text(this, "点方向行按一个键就能设置，可以重复点替换；方向键不用定位，只需要在游戏里定视野中心。", 10, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        dirBox.addView(hint);

        LinearLayout antiRow = Ui.row(this);
        antiRow.setPadding(0, Ui.dp(this, 12), 0, 0);
        LinearLayout antiCol = Ui.col(this);
        antiCol.addView(Ui.text(this, "防干扰", 13, Ui.INK, true));
        TextView antiSub = Ui.text(this, "摇杆和视野滑动同时按时，只响应后按的那套，直到它松开", 10, Ui.FAINT, false);
        antiSub.setLineSpacing(Ui.dp(this, 2), 1f);
        antiCol.addView(antiSub);
        antiRow.addView(antiCol, new LinearLayout.LayoutParams(0, -2, 1));
        final android.widget.Switch antiSw = new android.widget.Switch(this);
        Ui.tintSwitch(antiSw);
        antiSw.setChecked(Cfg.antiOn(this));
        antiSw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setBool(EditActivity.this, "anti_dir", on);
            }
        });
        antiRow.addView(antiSw);
        dirBox.addView(antiRow);

        final TextView sensVal = Ui.text(this, item.vsens + " %", 13, Ui.ACCENT, true);
        LinearLayout sensRow = Ui.row(this);
        sensRow.setPadding(0, Ui.dp(this, 16), 0, 0);
        sensRow.addView(Ui.text(this, "灵敏度", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView sm = smallBtn("−");
        TextView sp2 = smallBtn("＋");
        sensRow.addView(sm);
        sensRow.addView(sensVal);
        sensRow.addView(sp2);
        card.addView(sensRow);
        vSensRow = sensRow;
        final TextView sensHint = Ui.text(this, "鼠标移动同样距离时，屏幕滑动的多少；数值越大转得越快。\n移动期间手指一直按住，停手约 0.1 秒才松开。", 10, Ui.FAINT, false);
        sensHint.setLineSpacing(Ui.dp(this, 2), 1f);
        sensHint.setPadding(0, Ui.dp(this, 8), 0, 0);
        card.addView(sensHint);
        vSensHint = sensHint;

        sm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vsens = Math.max(20, item.vsens - 10);
                sensVal.setText(item.vsens + " %");
            }
        });
        sp2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.vsens = Math.min(400, item.vsens + 10);
                sensVal.setText(item.vsens + " %");
            }
        });
        vDirBox = dirBox;
        updateViewRows();
        return card;
    }

    private LinearLayout vDistRow, vSpeedRow;

    /** 键盘滑动 / 鼠标滑动 二选一。 */
    private void showInputSheet() {
        final Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = Ui.col(this);
        root.setGravity(Gravity.CENTER);
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 12));
        card.addView(Ui.text(this, "模式切换", 16, Ui.INK, true));
        final int[] choice = {item.vinput};
        String[] names = {"键盘滑动", "鼠标滑动"};
        String[] desc = {"用方向键模拟手指滑动视角", "按鼠标移动方向转视角（鼠标需 Android 14+）"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout row = Ui.col(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            row.setBackground(Ui.round(item.vinput == i ? 0x1A518BFF : 0x0A000000, 12, this, 0, 0));
            row.addView(Ui.text(this, names[i], 14, Ui.INK, true));
            row.addView(Ui.text(this, desc[i], 10, Ui.FAINT, false));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    item.vinput = idx;
                    Cfg.upsert(EditActivity.this, item);
                    if (MapService.I != null) MapService.I.reload();
                    d.dismiss();
                    Notif.toast(EditActivity.this, idx == 1 ? "已切到鼠标滑动" : "已切到键盘滑动");
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(this, 8);
            card.addView(row, lp);
        }
        TextView cancel = Ui.text(this, "取消", 13, Ui.SUB, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        card.addView(cancel);
        root.addView(card, new LinearLayout.LayoutParams(Ui.dp(this, 300), -2));
        d.setContentView(root);
        d.show();
    }

    private LinearLayout vDirBox, vSensRow, vModeBox;
    private TextView viewModeBar;
    private TextView vSensHint;

    private void updateViewRows() {
        boolean mouse = item.vinput == 1;
        if (viewModeBar != null) viewModeBar.setText(mouse ? "鼠标滑动" : "键盘滑动");
        if (vModeBox != null) vModeBox.setVisibility(mouse ? View.GONE : View.VISIBLE);
        if (vDirBox != null) vDirBox.setVisibility(mouse ? View.GONE : View.VISIBLE);
        if (vSensRow != null) vSensRow.setVisibility(mouse ? View.VISIBLE : View.GONE);
        if (vSensHint != null) vSensHint.setVisibility(mouse ? View.VISIBLE : View.GONE);
        if (vDistRow != null) vDistRow.setVisibility(!mouse && item.viewMode == 1 ? View.VISIBLE : View.GONE);
        if (vSpeedRow != null) vSpeedRow.setVisibility(!mouse && item.viewMode == 0 ? View.VISIBLE : View.GONE);
    }

    private View wheelCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "摇杆", 17, Ui.INK, true));
        TextView s = Ui.text(this, "第一次按方向键时，触点从圆心滑到按键；之后两个键取夹角，松开先按的键就回到后按的键。", 10.5f, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 10));
        card.addView(s);

        for (int d = 1; d <= 4; d++) {
            final int dd = d;
            LinearLayout row = Ui.row(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            TextView name = Ui.text(this, dirName(d), 13, Ui.INK, true);
            row.addView(name, new LinearLayout.LayoutParams(Ui.dp(this, 36), -2));
            dirStatus[d] = Ui.text(this, "", 12, Ui.ACCENT, true);
            row.addView(dirStatus[d], new LinearLayout.LayoutParams(0, -2, 1));
            TextView pick = Ui.text(this, "选择", 12, Ui.ACCENT, true);
            pick.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6));
            row.addView(pick);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { captureDir(dd); }
            });
            card.addView(row);
        }

        TextView auto = Ui.button(this, "自动识别 W/A/S/D", false, 44);
        auto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { autoDirs(false); }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44));
        alp.topMargin = Ui.dp(this, 10);
        card.addView(auto, alp);

        TextView hint = Ui.text(this, "点任意一行可以手动指定用哪个键；自动识别只认 W/A/S/D 和方向键。没有键位先去键位页添加。", 10, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(hint);
        return card;
    }

    /** 手动指定某个方向用哪个键。 */
    private void pickDir(final int d) {
        final List<MapItem> keys = new ArrayList<>();
        String p = item.pkgs == null ? "" : item.pkgs.trim();
        for (MapItem m : Cfg.items(this)) {
            if (m.kind != MapItem.KIND_KEY) continue;
            boolean inScope = p.length() == 0
                    ? (m.pkgs == null || m.pkgs.trim().length() == 0)
                    : m.matches(p);
            if (inScope) keys.add(m);
        }
        if (keys.isEmpty()) {
            Notif.toast(this, "先去键位页添加要用的按键");
            return;
        }
        String[] names = new String[keys.size() + 1];
        names[0] = "不使用（清空）";
        for (int i = 0; i < keys.size(); i++) {
            MapItem m = keys.get(i);
            names[i + 1] = m.title() + "   " + (m.positioned() ? m.x + ", " + m.y : "未定位");
        }
        new AlertDialog.Builder(this)
                .setTitle("「" + dirName(d) + "」用哪个键")
                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dlg, int which) {
                        assignDir(d, which == 0 ? null : keys.get(which - 1));
                    }
                })
                .show();
    }

    private void assignDir(int d, MapItem key) {
        List<MapItem> all = Cfg.items(this);
        String p = item.pkgs == null ? "" : item.pkgs.trim();
        for (MapItem m : all) {
            if (m.kind != MapItem.KIND_KEY) continue;
            boolean inScope = p.length() == 0
                    ? (m.pkgs == null || m.pkgs.trim().length() == 0)
                    : m.matches(p);
            if (!inScope || m.id == item.id) continue;
            if (m.dir == d && (key == null || m.id != key.id)) m.dir = 0;
            if (key != null && m.id == key.id) {
                m.dir = d;
                m.mode = MapItem.MODE_HOLD;
            }
        }
        Cfg.saveItems(this, all);
        if (MapService.I != null) MapService.I.reload();
        refreshDirStatus();
        Notif.toast(this, key == null ? "已清空「" + dirName(d) + "」" : dirName(d) + " → " + key.title());
    }

    private void refreshDirStatus() {
        for (int d = 1; d <= 4; d++) {
            TextView t = dirStatus[d];
            if (t == null) continue;
            int code = item.dirKey(d);
            if (code >= 0) {
                t.setText(Keys.name(code));
                t.setTextColor(Ui.ACCENT);
                continue;
            }
            MapItem m = dirKey(d);
            t.setText(m == null ? "未设置" : m.title());
            t.setTextColor(m == null ? Ui.AMBER : Ui.ACCENT);
        }
    }

    /** 直接按一个键来设置方向，不用先去键位里建。 */
    private void captureDir(final int d) {
        final KeyDialog dlg = new KeyDialog(this);
        dlg.l = new KeyDialog.Listener() {
            @Override public void onKeys(int[] keys, int combo, int md, int th) {
                if (keys == null || keys.length == 0) return;
                int code = keys[0];
                item.setDirKey(d, code);
                Cfg.upsert(EditActivity.this, item);
                if (MapService.I != null) MapService.I.reload();
                refreshDirStatus();
                Notif.toast(EditActivity.this, dirName(d) + " → " + Keys.name(code));
            }
        };
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.45f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
    }

    private void autoDirs(boolean arrows) {
        int[] c = arrows
                ? new int[]{KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT}
                : new int[]{KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_S,
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_D};
        item.ku = c[0];
        item.kd = c[1];
        item.kl = c[2];
        item.kr = c[3];
        Cfg.upsert(this, item);
        // 同时把已经建好的 W/A/S/D（或方向键）键位标成摇杆方向，
        // 这样键位页那个「自动识别方向」和这里效果一致，页面里也能立刻看到结果。
        List<MapItem> all = Cfg.items(this);
        int n = 0;
        for (MapItem m : all) {
            if (m.kind != MapItem.KIND_KEY) continue;
            int d = dirForKey(m.keyCode);
            if (d == 0) continue;
            boolean arrowKey = m.keyCode == KeyEvent.KEYCODE_DPAD_UP
                    || m.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    || m.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || m.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
            if (arrowKey != arrows) continue;
            m.dir = d;
            m.mode = MapItem.MODE_HOLD;
            n++;
        }
        if (n > 0) Cfg.saveItems(this, all);
        if (MapService.I != null) MapService.I.reload();
        refreshDirStatus();
        if (n == 0) {
            Notif.toast(this, arrows ? "已指定方向键；没有找到现成的方向键位"
                    : "已指定 W/A/S/D；先把 W/A/S/D 键位建到键位页");
        } else {
            Notif.toast(this, arrows ? "已识别 " + n + " 个方向键位" : "已识别 " + n + " 个 W/A/S/D 键位");
        }
    }

    private MapItem dirKey(int d) {
        String p = item.pkgs == null ? "" : item.pkgs.trim();
        for (MapItem m : Cfg.items(this)) {
            if (m.kind != MapItem.KIND_KEY || m.dir != d) continue;
            if (p.length() == 0) {
                if (m.pkgs == null || m.pkgs.trim().length() == 0) return m;
            } else if (m.matches(p)) {
                return m;
            }
        }
        return null;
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

    private int dirForKey(int code) {
        if (code == KeyEvent.KEYCODE_W || code == KeyEvent.KEYCODE_DPAD_UP) return 1;
        if (code == KeyEvent.KEYCODE_S || code == KeyEvent.KEYCODE_DPAD_DOWN) return 2;
        if (code == KeyEvent.KEYCODE_A || code == KeyEvent.KEYCODE_DPAD_LEFT) return 3;
        if (code == KeyEvent.KEYCODE_D || code == KeyEvent.KEYCODE_DPAD_RIGHT) return 4;
        return 0;
    }

    private void autoTagDirs() {
        List<MapItem> all = Cfg.items(this);
        int n = 0;
        for (MapItem m : all) {
            if (m.kind != MapItem.KIND_KEY) continue;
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
        Cfg.saveItems(this, all);
        if (MapService.I != null) MapService.I.reload();
        Notif.toast(this, "已标记 " + n + " 个方向键");
        refreshDirStatus();
    }

    private View joyCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "触摸摇杆", 17, Ui.INK, true));
        TextView s = Ui.text(this, "把圆圈盖在游戏的摇杆上。手指在圆圈里拖动，游戏里就是连续的方向；键盘按键仍然能用。", 10.5f, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 12));
        card.addView(s);

        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, "游戏摇杆半径", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        radiusValue = Ui.text(this, radius + " px", 12, Ui.ACCENT, true);
        row.addView(radiusValue);
        card.addView(row);

        android.widget.SeekBar sb = Ui.slider(this);
        sb.setMax(200);
        sb.setProgress(Math.max(0, Math.min(200, radius - 60)));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                radius = 60 + progress;
                if (radiusValue != null) radiusValue.setText(radius + " px");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {}
        });
        LinearLayout barRow = Ui.row(this);
        barRow.addView(sb, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        rlp.leftMargin = Ui.dp(this, 8);
        barRow.addView(Ui.resetSeek(this, sb, 120 - 60), rlp);
        card.addView(barRow);

        TextView hint = Ui.text(this, "手柄默认在游戏摇杆右侧；进游戏后拖手柄右上角的小点可以移动。半径按游戏摇杆的实际大小调。", 10, Ui.FAINT, false);
        hint.setPadding(0, Ui.dp(this, 4), 0, 0);
        card.addView(hint);
        return card;
    }

    /** 拖动：按下后多久才开始滑到终点（放在模式卡片里）。 */
    private LinearLayout dragBlock() {
        LinearLayout dragBox = Ui.col(this);
        dragBox.setVisibility(mode == MapItem.MODE_DRAG ? View.VISIBLE : View.GONE);
        dragBox.setPadding(0, Ui.dp(this, 14), 0, 0);
        dragBox.addView(sepLine());
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(Ui.text(this, "点击后延迟", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        dragValue = Ui.text(this, "", 13, Ui.SUB, true);
        dragValue.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(dragValue);
        row.addView(plus);
        dragBox.addView(row);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.dragDelay = Math.max(0, item.dragDelay - 20);
                updateDrag();
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.dragDelay = Math.min(2000, item.dragDelay + 20);
                updateDrag();
            }
        });
        TextView s = Ui.text(this, "按下这个键后，先等这么久，再从起点滑到终点（起点/终点在下面「位置」里定）。", 10, Ui.FAINT, false);
        s.setLineSpacing(Ui.dp(this, 3), 1f);
        s.setPadding(0, Ui.dp(this, 6), 0, 0);
        dragBox.addView(s);
        return dragBox;
    }

    private void updateDrag() {
        if (dragValue != null) dragValue.setText(item.dragDelay + " ms");
    }

    /** 连点间隔（放在模式卡片里）。 */
    private LinearLayout repeatBlock() {
        LinearLayout repeatBox = Ui.col(this);
        repeatBox.setVisibility(View.GONE);
        repeatBox.setPadding(0, Ui.dp(this, 14), 0, 0);
        repeatBox.addView(sepLine());
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        row.addView(Ui.text(this, "连点间隔", 13, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView minus = smallBtn("−");
        repeatValue = Ui.text(this, "", 13, Ui.SUB, true);
        repeatValue.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(repeatValue);
        row.addView(plus);
        repeatBox.addView(row);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                repeatMs = Math.max(35, repeatMs - 5);
                updateRepeat();
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                repeatMs = Math.min(300, repeatMs + 5);
                updateRepeat();
            }
        });
        return repeatBox;
    }

    private TextView smallBtn(String s) {
        TextView t = Ui.text(this, s, 16, Ui.ACCENT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.LAV, 10, this, 0, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        return t;
    }

    private View targetCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "目标应用", 13, Ui.INK, true));
        targetText = Ui.text(this, "", 10.5f, Ui.SUB, false);
        targetText.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(targetText);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView pick = Ui.text(this, "选择", 12.5f, Ui.ACCENT, true);
        pick.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        row.addView(pick);
        card.addView(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Zoom.startForResult(EditActivity.this, v,
                        new Intent(EditActivity.this, AppPickerActivity.class)
                                .putExtra(AppPickerActivity.EXTRA_PKGS, item.pkgs),
                        REQ_APP);
            }
        });
        return card;
    }

    private View positionCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        final boolean drag = mode == MapItem.MODE_DRAG;
        String posTitle = kind == MapItem.KIND_WHEEL ? "摇杆中心"
                : (kind == MapItem.KIND_VIEW ? "视野中心"
                : (kind == MapItem.KIND_JOY ? "圆心位置" : (drag ? "起点 / 终点" : "屏幕位置")));
        col.addView(Ui.text(this, posTitle, 13, Ui.INK, true));
        posText = Ui.text(this, "", 10.5f, Ui.SUB, false);
        posText.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(posText);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView go = Ui.text(this, drag ? "定位起点" : "去定位", 12.5f, Color.WHITE, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.ripple(this, Ui.accentGrad(this, 11)));
        go.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9));
        row.addView(go);
        card.addView(row);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goPosition(); }
        });
        return card;
    }

    private View fineCard() {
        LinearLayout card = Ui.card(this);
        card.addView(fineRow("X 微调", true));
        card.addView(fineRow("Y 微调", false));
        TextView reset = Ui.text(this, "重置", 11, Ui.ACCENT, true);
        reset.setPadding(0, Ui.dp(this, 6), 0, 0);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ox = 0;
                oy = 0;
                updateFine();
            }
        });
        card.addView(reset);
        return card;
    }

    private View fineRow(String name, final boolean isX) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        row.addView(Ui.text(this, name, 12.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView val = Ui.text(this, "", 12.5f, Ui.SUB, true);
        val.setId(isX ? 1001 : 1002);
        val.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        TextView minus = smallBtn("−");
        TextView plus = smallBtn("＋");
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (isX) ox = Math.max(-120, ox - 1); else oy = Math.max(-120, oy - 1);
                updateFine();
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (isX) ox = Math.min(120, ox + 1); else oy = Math.min(120, oy + 1);
                updateFine();
            }
        });
        return row;
    }

    private View bottomBar() {
        android.widget.FrameLayout bar = new android.widget.FrameLayout(this);
        bar.setBackgroundColor(Color.TRANSPARENT);
        bar.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), Ui.dp(this, 16));
        TextView save = Ui.button(this, "保存", true, 54);
        save.setBackground(Ui.ripple(this, Ui.accentGrad(this, 27)));
        save.setElevation(Ui.dp(this, 8));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (kind == MapItem.KIND_KEY && item.keyCode == -1) {
                    Notif.toast(EditActivity.this, "先按一个键");
                    captureKey();
                    return;
                }
                persist();
                finish();
            }
        });
        int sw2 = getResources().getDisplayMetrics().widthPixels;
        int w2 = Math.min(Ui.dp(this, 420), sw2 - Ui.dp(this, 48));
        android.widget.FrameLayout.LayoutParams slp2 = new android.widget.FrameLayout.LayoutParams(
                w2, Ui.dp(this, 54), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bar.addView(save, slp2);
        return bar;
    }

    private void updateAll() {
        updateKey();
        updateMode();
        updateDir();
        updateRepeat();
        updateDrag();
        updateTarget();
        updatePos();
        updateFine();
        refreshDirStatus();
    }

    private TextView comboLine;

    private void updateKey() {
        if (keyText != null) {
            String txt = item.keyCode == -1 ? "—" : Keys.name(item.keyCode);
            keyText.setText(txt);
            keyText.setTextSize(txt.length() > 3 ? 12 : 20);
        }
        if (comboLine != null) {
            if (item.hasCombo()) {
                comboLine.setVisibility(View.VISIBLE);
                comboLine.setText("组合：" + item.comboText(" → ") + " · " + item.comboModeName());
            } else {
                comboLine.setVisibility(View.GONE);
            }
        }
        updateCombo();
    }

    private LinearLayout comboCardBox;
    private final TextView[] comboChips = new TextView[2];
    private TextView comboHint;

    private View comboCard() {
        comboCardBox = Ui.card(this);
        comboCardBox.addView(Ui.text(this, "组合触发", 13, Ui.INK, true));
        comboHint = Ui.text(this, "", 10.5f, Ui.FAINT, false);
        comboHint.setLineSpacing(Ui.dp(this, 3), 1f);
        comboHint.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        comboCardBox.addView(comboHint);
        LinearLayout row = Ui.row(this);
        String[] names = {"同时按", "顺序按"};
        for (int i = 0; i < 2; i++) {
            final int c = i;
            TextView t = Ui.text(this, names[i], 13, Ui.SUB, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.round(Ui.LAV, 12, this, 0, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1);
            if (i > 0) p.leftMargin = Ui.dp(this, 8);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    item.combo = c;
                    updateCombo();
                }
            });
            comboChips[i] = t;
            row.addView(t, p);
        }
        comboCardBox.addView(row);
        TextView tip = Ui.text(this, "长按 / 短按由下面的「模式」决定：按住 = 长按，点击 = 短按。", 10, Ui.FAINT, false);
        tip.setPadding(0, Ui.dp(this, 8), 0, 0);
        comboCardBox.addView(tip);
        return comboCardBox;
    }

    private void updateCombo() {
        if (comboCardBox == null) return;
        boolean on = item.hasCombo();
        comboCardBox.setVisibility(on ? View.VISIBLE : View.GONE);
        if (!on) return;
        if (comboHint != null) {
            comboHint.setText(item.comboText(" → ") + " · 共 " + item.comboKeys.length + " 个键");
        }
        for (int i = 0; i < comboChips.length; i++) {
            boolean sel = i == item.combo;
            comboChips[i].setTextColor(sel ? Color.WHITE : Ui.SUB);
            comboChips[i].setBackground(sel ? Ui.accentGrad(this, 12) : Ui.round(Ui.LAV, 12, this, 0, 0));
        }
    }

    private void updateMode() {
        if (chips[0] == null) return;
        if (dir > 0) mode = MapItem.MODE_HOLD;
        for (int i = 0; i < chips.length; i++) {
            boolean on = i == mode;
            chips[i].setTextColor(on ? Color.WHITE : Ui.SUB);
            chips[i].setBackground(on ? Ui.accentGrad(this, 12) : Ui.round(Ui.LAV, 12, this, 0, 0));
        }
        TextView desc = findViewById(android.R.id.text1);
        if (desc != null) {
            if (mode == MapItem.MODE_TAP) desc.setText("点击：按下时发一次短按（" + Cfg.tapMs(this) + "ms），松开不再动作。适合开火、跳。");
            else if (mode == MapItem.MODE_REPEAT) desc.setText("连点：按住期间按固定间隔连续点击，松开立刻停。适合连续射击。");
            else if (mode == MapItem.MODE_DRAG) desc.setText("拖动：按一下，等设定的延迟后从起点滑到终点再抬起。适合拖技能、翻页、滑动视角。");
            else desc.setText("按住：按下 = 手指按住屏幕，松开 = 立刻抬起。适合移动、瞄准、技能蓄力。");
        }
        if (repeatBox != null) repeatBox.setVisibility(mode == MapItem.MODE_REPEAT ? View.VISIBLE : View.GONE);
        if (dragBox != null) dragBox.setVisibility(mode == MapItem.MODE_DRAG ? View.VISIBLE : View.GONE);
        updateJitter();
        // 「拖动」是整段滑动，没有"按住方向"这回事
        if (dirSection != null) {
            int vis = mode == MapItem.MODE_DRAG ? View.GONE : View.VISIBLE;
            dirSection.setVisibility(vis);
            if (dirCardBox != null) dirCardBox.setVisibility(vis);
        }
    }

    private void updateRepeat() {
        if (repeatValue != null) repeatValue.setText(repeatMs + " ms");
    }

    private void updateJitter() {
        boolean on = item.jitter > 0;
        if (jitterSwitch != null && jitterSwitch.isChecked() != on) jitterSwitch.setChecked(on);
        if (jitterRange != null) jitterRange.setVisibility(on ? View.VISIBLE : View.GONE);
        if (jitterValue != null) jitterValue.setText("±" + item.jitter + " px");
        if (jitterBox != null) {
            jitterBox.setVisibility(mode == MapItem.MODE_DRAG ? View.GONE : View.VISIBLE);
        }
    }

    private void updateTarget() {
        if (targetText == null) return;
        if (item.pkgCount() == 0) targetText.setText("全部应用");
        else {
            String[] ps = item.pkgs.split(",");
            String first = ps[0].trim();
            String name = first;
            try {
                android.content.pm.PackageManager pm = getPackageManager();
                name = pm.getApplicationLabel(pm.getApplicationInfo(first, 0)).toString();
            } catch (Throwable ignored) {}
            targetText.setText(item.pkgCount() == 1 ? name : name + " 等 " + item.pkgCount() + " 个应用");
        }
    }

    private void updatePos() {
        if (posText == null) return;
        if (mode == MapItem.MODE_DRAG) {
            boolean hasS = item.sx >= 0 && item.sy >= 0;
            boolean hasE = item.positioned();
            if (hasS && hasE) {
                posText.setText("起 " + item.sx + "," + item.sy + "  →  终 " + item.x + "," + item.y);
                posText.setTextColor(Ui.SUB);
            } else if (hasS) {
                posText.setText("起点 " + item.sx + "," + item.sy + " · 还差终点");
                posText.setTextColor(Ui.AMBER);
            } else if (hasE) {
                posText.setText("终点 " + item.x + "," + item.y + " · 还差起点");
                posText.setTextColor(Ui.AMBER);
            } else {
                posText.setText("还没定位：先定起点（起），再定终点（终）");
                posText.setTextColor(Ui.AMBER);
            }
            return;
        }
        if (item.positioned()) {
            posText.setText(item.x + ", " + item.y + " px");
            posText.setTextColor(Ui.SUB);
        } else {
            posText.setText("还没定位，点右边去游戏里定位");
            posText.setTextColor(Ui.AMBER);
        }
    }

    private void updateFine() {
        TextView x = findViewById(1001);
        TextView y = findViewById(1002);
        if (x != null) x.setText(ox + " px");
        if (y != null) y.setText(oy + " px");
    }

    private void captureKey() {
        final KeyDialog d = new KeyDialog(this);
        d.l = new KeyDialog.Listener() {
            @Override public void onKeys(int[] keys, int combo, int md, int th) {
                if (keys == null || keys.length == 0) return;
                item.keyCode = keys[0];
                mode = md;
                item.trigHold = th;
                if (keys.length >= 2) {
                    item.comboKeys = keys;
                    item.combo = combo;
                    item.dir = 0;      // 组合键不做摇杆方向
                    dir = 0;
                    updateDir();
                } else {
                    item.comboKeys = null;
                    item.combo = 0;
                }
                item.mode = mode;
                updateKey();
                updateMode();
            }
        };
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.45f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
    }

    private void goPosition() {
        if (kind == MapItem.KIND_KEY && item.keyCode == -1) {
            Notif.toast(this, "先按一个键");
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Notif.toast(this, "先给悬浮窗权限");
            try { startActivity(Notif.overlayPermissionIntent(this)); } catch (Throwable ignored) {}
            return;
        }
        persist();
        String pkg = firstPkg();
        if (pkg != null) {
            try {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    if (!Cfg.overlayOn(this)) {
                        OverlayService.start(this);
                        Cfg.setBool(this, "overlay_on", true);
                    }
                    OverlayService.position(this, item.id, 1600,
                            mode == MapItem.MODE_DRAG ? 1 : 0);
                    startActivity(launch);
                    finish();
                    return;
                }
            } catch (Throwable ignored) {}
        }
        OverlayService.start(this);
        Notif.toast(this, "已保存。切到游戏后点悬浮球，选这个键位定位");
        finish();
    }

    private String firstPkg() {
        if (item.pkgs == null || item.pkgs.trim().length() == 0) return null;
        for (String s : item.pkgs.split(",")) {
            if (s.trim().length() > 0) return s.trim();
        }
        return null;
    }

    private void persist() {
        item.kind = kind;
        item.radius = radius;
        if (kind == MapItem.KIND_WHEEL) {
            item.keyCode = -1;
            item.dir = 0;
            item.mode = MapItem.MODE_HOLD;
        } else if (kind == MapItem.KIND_VIEW) {
            item.keyCode = -1;
            item.dir = 0;
            item.mode = MapItem.MODE_HOLD;
        } else if (kind == MapItem.KIND_JOY) {
            item.keyCode = -1;
            item.dir = 0;
            item.mode = MapItem.MODE_HOLD;
        } else {
            item.mode = mode;
            item.dir = dir;
        }
        if (kind != MapItem.KIND_KEY) {
            item.comboKeys = null;
            item.combo = 0;
        }
        if (dir > 0) {
            item.comboKeys = null;
            item.combo = 0;
        }
        item.repeatMs = repeatMs;
        item.ox = ox;
        item.oy = oy;
        String bucket = item.pkgs == null ? "" : item.pkgs.trim();
        if (isNew || item.layout == null || item.layout.length() == 0) {
            item.layout = Cfg.activeLayout(this, bucket);
        }
        Cfg.upsert(this, item);
        if (MapService.I != null) MapService.I.reload();
        if (OverlayService.I != null) OverlayService.I.refreshAll();
    }

    private void askDelete() {
        new AlertDialog.Builder(this)
                .setTitle("删除「" + item.title() + "」？")
                .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Cfg.remove(EditActivity.this, item.id);
                        if (MapService.I != null) MapService.I.reload();
                        finish();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_APP && res == RESULT_OK && data != null) {
            item.pkgs = data.getStringExtra(AppPickerActivity.EXTRA_PKGS);
            if (isNew) {
                String bucket = item.pkgs == null ? "" : item.pkgs.trim();
                item.layout = Cfg.activeLayout(this, bucket);
            }
            updateTarget();
        }
    }

    /** 录制物理按键的对话框：可一次录多个键，点「确定」才结束。 */
    static class KeyDialog extends Dialog {
        interface Listener {
            /** keys 按录制顺序；combo 0 同时按 / 1 顺序按（只有一个键时忽略）；mode 短按 / 长按。 */
            void onKeys(int[] keys, int combo, int mode, int trigHold);
        }
        Listener l;

        private final ArrayList<Integer> rec = new ArrayList<>();
        private int combo = 0;
        private int mode = MapItem.MODE_HOLD;
        /** 0 = 短按（按下即触发）；350 = 长按。和屏幕模式互不影响。 */
        private int trigHold = 0;
        private LinearLayout trigBox;
        private TextView trigValue;
        private android.widget.SeekBar trigBar;
        private TextView listText;
        private TextView hintText;
        private LinearLayout comboRow;
        private TextView arrowView;
        private final TextView[] comboChips = new TextView[2];
        private final TextView[] modeChips = new TextView[2];
        private TextView ok;

        KeyDialog(Activity a) {
            super(a);
            LinearLayout box = Ui.col(a);
            box.setBackground(Ui.round(0xFFFFFFFF, 24, a, 0, 0));
            box.setPadding(Ui.dp(a, 24), Ui.dp(a, 24), Ui.dp(a, 24), Ui.dp(a, 18));

            TextView t = Ui.text(a, "按下键盘上的按键", 18, Ui.INK, true);
            t.setGravity(Gravity.CENTER);
            TextView s = Ui.text(a, "可以连续按多个键，不点「确定」就一直录", 11, Ui.FAINT, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12));

            listText = Ui.text(a, "等待输入…", 22, Ui.ACCENT, true);
            listText.setGravity(Gravity.CENTER);
            TextView mouseTip = Ui.text(a, "（鼠标可点击此区域进行配置）", 10.5f, Ui.FAINT, false);
            mouseTip.setGravity(Gravity.CENTER);
            mouseTip.setPadding(0, Ui.dp(a, 6), 0, 0);
            final LinearLayout keyBox = Ui.col(a);
            keyBox.setGravity(Gravity.CENTER);
            keyBox.setBackground(Ui.round(Ui.LAV, 14, a, 0, 0));
            keyBox.setPadding(Ui.dp(a, 16), Ui.dp(a, 28), Ui.dp(a, 16), Ui.dp(a, 26));
            keyBox.addView(listText);
            keyBox.addView(mouseTip);

            hintText = Ui.text(a, "", 10, Ui.FAINT, false);
            hintText.setGravity(Gravity.CENTER);
            hintText.setLineSpacing(Ui.dp(a, 2), 1f);
            hintText.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 2));

            TextView trigLabel = Ui.text(a, "按键触发方式", 10, Ui.FAINT, false);
            trigLabel.setPadding(0, Ui.dp(a, 14), 0, 0);

            // 长按 / 短按 和 同时按 / 顺序按 是两回事，可以同时选
            LinearLayout modeRow = Ui.row(a);
            modeRow.setPadding(0, Ui.dp(a, 8), 0, 0);
            String[] mn = {"短按", "长按"};
            for (int i = 0; i < 2; i++) {
                final int mi = i;
                TextView chip = Ui.text(a, mn[i], 13, Ui.SUB, true);
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(Ui.round(Ui.LAV, 12, a, 0, 0));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(a, 40), 1);
                if (i > 0) p.leftMargin = Ui.dp(a, 8);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        trigHold = mi == 0 ? 0 : Cfg.trigHoldMs(a);
                        refresh();
                    }
                });
                modeChips[i] = chip;
                modeRow.addView(chip, p);
            }

            trigBox = Ui.col(a);
            trigBox.setPadding(0, Ui.dp(a, 6), 0, 0);
            trigBox.setVisibility(View.GONE);
            LinearLayout trigHead = Ui.row(a);
            trigHead.addView(Ui.text(a, "长按要按住多久", 10.5f, Ui.SUB, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
            trigValue = Ui.text(a, "", 10.5f, Ui.ACCENT, true);
            trigHead.addView(trigValue);
            trigBox.addView(trigHead);
            trigBar = Ui.slider(a);
            trigBar.setMax(22);
            trigBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            trigBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            trigBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    trigHold = 100 + progress * 50;
                    Cfg.setInt(a, "trig_hold_ms", trigHold);   // 记住，下次长按默认用这个
                    refresh();
                }
                @Override public void onStartTrackingTouch(android.widget.SeekBar bar) {}
                @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {}
            });
            trigBox.addView(trigBar);

            comboRow = Ui.row(a);
            comboRow.setPadding(0, Ui.dp(a, 6), 0, 0);
            String[] cn = {"同时按", "顺序按"};
            for (int i = 0; i < 2; i++) {
                final int c = i;
                TextView chip = Ui.text(a, cn[i], 13, Ui.SUB, true);
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(Ui.round(Ui.LAV, 12, a, 0, 0));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(a, 40), 1);
                if (i > 0) p.leftMargin = Ui.dp(a, 8);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        combo = c;
                        refresh();
                    }
                });
                comboChips[i] = chip;
                comboRow.addView(chip, p);
            }

            LinearLayout btns = Ui.row(a);
            TextView again = Ui.text(a, "重录", 12, Ui.SUB, true);
            again.setGravity(Gravity.CENTER);
            again.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    rec.clear();
                    combo = 0;
                    mode = MapItem.MODE_HOLD;
                    refresh();
                }
            });
            TextView cancel = Ui.text(a, "取消", 12, Ui.SUB, true);
            cancel.setGravity(Gravity.CENTER);
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { dismiss(); }
            });
            ok = Ui.text(a, "确定", 14, Color.WHITE, true);
            ok.setGravity(Gravity.CENTER);
            ok.setBackground(Ui.accentGrad(a, 13));
            ok.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { submit(); }
            });
            LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, Ui.dp(a, 46), 1);
            LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, Ui.dp(a, 46), 1);
            LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, Ui.dp(a, 46), 2);
            p2.leftMargin = Ui.dp(a, 6);
            p3.leftMargin = Ui.dp(a, 8);
            btns.addView(again, p1);
            btns.addView(cancel, p2);
            btns.addView(ok, p3);

            box.addView(t);
            box.addView(s);
            // 用鼠标点一下输入框就能识别鼠标键，和键盘按键一个感觉
            keyBox.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View v, MotionEvent e) {
                    if (e.getActionMasked() != MotionEvent.ACTION_DOWN) return true;
                    int code = Keys.codeOfEvent(e);
                    if (code != 0 && !rec.contains(code)) {
                        rec.add(code);
                        refresh();
                    }
                    return true;
                }
            });

            arrowView = Ui.text(a, "↓", 13, Ui.FAINT, true);
            arrowView.setGravity(Gravity.CENTER);
            arrowView.setPadding(0, Ui.dp(a, 4), 0, 0);

            box.addView(keyBox);
            box.addView(hintText);
            box.addView(trigLabel);
            box.addView(modeRow);
            box.addView(trigBox);
            box.addView(arrowView);
            box.addView(comboRow);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
            bp.topMargin = Ui.dp(a, 14);
            box.addView(btns, bp);
            setContentView(box);
            setCanceledOnTouchOutside(true);
        }

        private void refresh() {
            if (rec.isEmpty()) {
                listText.setText("等待输入…");
                listText.setTextSize(22);
                hintText.setText("单键 = 普通键位；按两个以上就能当组合键\n长按：按住 350ms 才会触发");
            } else {
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < rec.size(); i++) {
                    if (i > 0) b.append(" + ");
                    b.append(Keys.name(rec.get(i)));
                }
                listText.setText(b.toString());
                listText.setTextSize(rec.size() > 3 ? 12 : (rec.size() > 1 ? 16 : 22));
                hintText.setText(rec.size() >= 2
                        ? "同时按：几个键一起按住才生效\n顺序按：按这个先后依次按下（1.5 秒内）"
                        : "只有一个键：普通键位，不用选组合");
            }
            boolean multi = rec.size() >= 2;
            comboRow.setVisibility(multi ? View.VISIBLE : View.GONE);
            if (arrowView != null) arrowView.setVisibility(multi ? View.VISIBLE : View.GONE);
            for (int i = 0; i < comboChips.length; i++) {
                boolean sel = multi && i == combo;
                comboChips[i].setTextColor(sel ? Color.WHITE : Ui.SUB);
                comboChips[i].setBackground(sel ? Ui.accentGrad(getContext(), 12)
                        : Ui.round(Ui.LAV, 12, getContext(), 0, 0));
            }
            if (trigBox != null) trigBox.setVisibility(trigHold > 0 ? View.VISIBLE : View.GONE);
            if (trigValue != null) trigValue.setText(trigHold + " ms");
            if (trigBar != null && trigHold > 0) {
                int p = (trigHold - 100) / 50;
                if (trigBar.getProgress() != p) trigBar.setProgress(p);
            }
            for (int i = 0; i < modeChips.length; i++) {
                if (modeChips[i] == null) continue;
                boolean sel = (i == 0) == (trigHold == 0);
                modeChips[i].setTextColor(sel ? Color.WHITE : Ui.SUB);
                modeChips[i].setBackground(sel ? Ui.accentGrad(getContext(), 12)
                        : Ui.round(Ui.LAV, 12, getContext(), 0, 0));
            }
            ok.setAlpha(rec.isEmpty() ? 0.4f : 1f);
        }

        private void submit() {
            if (rec.isEmpty()) {
                Notif.toast(getContext(), "先按一个键");
                return;
            }
            int[] keys = new int[rec.size()];
            for (int i = 0; i < keys.length; i++) keys[i] = rec.get(i);
            Listener ll = l;
            int md = mode;
            int th = trigHold;
            dismiss();
            if (ll != null) ll.onKeys(keys, combo, md, th);
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                int code = e.getKeyCode();
                if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
                    dismiss();
                    return true;
                }
                if (!rec.contains(code)) {
                    rec.add(code);
                    refresh();
                }
                return true;
            }
            return true;
        }

        @Override public void onBackPressed() { dismiss(); }
    }

}
