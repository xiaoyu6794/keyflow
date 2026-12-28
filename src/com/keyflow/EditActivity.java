package com.keyflow;

import android.R;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.keyflow.KfDialog;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public class EditActivity extends ZoomActivity {
    private static final int REQ_APP = 51;
    private LinearLayout comboCardBox;
    private TextView comboHint;
    private TextView comboLine;
    private int dir;
    private View dirCardBox;
    private LinearLayout dirChipsRow;
    private CompoundButton.OnCheckedChangeListener dirListener;
    private View dirSection;
    private Switch dirSwitch;
    private LinearLayout dragBox;
    private TextView dragValue;
    private boolean isNew;
    private MapItem item;
    private LinearLayout jitterBox;
    private LinearLayout jitterRange;
    private Switch jitterSwitch;
    private TextView jitterValue;
    private TextView keyText;
    private int kind;
    private int mode;
    private int ox;
    private int oy;
    private TextView posText;
    private int radius;
    private TextView radiusValue;
    private LinearLayout repeatBox;
    private int repeatMs;
    private TextView repeatValue;
    private TextView targetText;
    private LinearLayout vDirBox;
    private TextView vSensHint;
    private LinearLayout vSensRow;
    private LinearLayout vSpeedRow;
    private TextView viewModeBar;
    private final TextView[] chips = new TextView[4];
    private final TextView[] dirChips = new TextView[4];
    private final TextView[] dirStatus = new TextView[5];
    private final TextView[] comboChips = new TextView[2];

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        int intExtra = getIntent().getIntExtra("id", -1);
        this.isNew = intExtra < 0;
        this.item = this.isNew ? new MapItem() : Cfg.find(this, intExtra);
        if (this.item == null) {
            this.item = new MapItem();
            this.isNew = true;
        }
        if (this.item.id == 0) {
            this.item.id = Cfg.nextId(this);
        }
        if (this.isNew) {
            String stringExtra = getIntent().getStringExtra(AppPickerActivity.EXTRA_PKGS);
            if (stringExtra != null) {
                this.item.pkgs = stringExtra;
            }
            this.item.layout = Cfg.activeLayout(this, this.item.pkgs == null ? "" : this.item.pkgs.trim());
            if (getIntent().getBooleanExtra("swipe", false)) {
                this.item.sx = -2;
                this.item.sy = -2;
            }
        }
        int intExtra2 = getIntent().getIntExtra("kind", 0);
        if (this.isNew) {
            this.item.kind = intExtra2;
            if (this.item.kind == 1) {
                this.item.keyCode = -1;
                this.item.radius = 120;
                this.item.padR = 90;
                this.item.mode = 1;
            } else if (this.item.kind == 2) {
                this.item.keyCode = -1;
                this.item.mode = 1;
            } else if (this.item.kind == 3) {
                this.item.keyCode = -1;
                this.item.mode = 1;
                this.item.vdist = 260;
            }
        }
        this.kind = this.item.kind;
        this.radius = this.item.radius > 0 ? this.item.radius : 120;
        this.mode = this.item.mode;
        this.dir = this.item.dir;
        this.repeatMs = this.item.repeatMs > 0 ? this.item.repeatMs : Cfg.repeatMs(this);
        this.ox = this.item.ox;
        this.oy = this.item.oy;
        Ui.sysBars(this);
        setContentView(build());
        updateAll();
        if (this.isNew && this.kind == 0 && this.item.keyCode == -1) {
            this.keyText.postDelayed(new Runnable() { // from class: com.keyflow.EditActivity.1
                @Override // java.lang.Runnable
                public void run() {
                    EditActivity.this.captureKey();
                }
            }, 300L);
        }
    }

    private View build() {
        LinearLayout col = Ui.col(this);
        col.setBackground(Ui.bg(this));
        col.setFitsSystemWindows(true);
        col.addView(topBar());
        ScrollView scroll = Ui.scroll(this);
        scroll.setClipChildren(true);
        scroll.setClipToPadding(true);
        LinearLayout col2 = Ui.col(this);
        int sidePad = Ui.sidePad(this);
        col2.setPadding(sidePad, Ui.dp(this, 4.0f), sidePad, Ui.dp(this, 24.0f));
        scroll.addView(col2, new FrameLayout.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        if (this.kind == 2) {
            col2.addView(wheelCard());
        } else if (this.kind != 3) {
            if (this.kind == 1) {
                col2.addView(joyCard());
            } else {
                col2.addView(keyCard());
                col2.addView(comboCard());
                col2.addView(Ui.section(this, "模式"));
                col2.addView(modeCard());
            }
        } else {
            col2.addView(viewCard());
        }
        if (this.kind != 0) {
            col2.addView(Ui.section(this, "范围"));
            col2.addView(targetCard());
        }
        TextView text = Ui.text(this, "定位用屏幕像素，不做比例换算；换设备或改分辨率后要重新定位。", 10.5f, Ui.FAINT, false);
        text.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        if (this.kind == 1 || this.kind == 2 || this.kind == 3) {
            col2.addView(Ui.section(this, "位置"));
            col2.addView(positionCard());
            col2.addView(text);
        }
        col.addView(bottomBar());
        return col;
    }

    private View topBar() {
        String str;
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 10.0f), Ui.dp(this, 8.0f));
        row.setBackground(Ui.bg(this));
        row.setElevation(Ui.dp(this, 2.0f));
        Ico ico = new Ico(this, 10);
        ico.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        ico.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.finish();
            }
        });
        row.addView(ico);
        if (this.kind == 2) {
            str = this.isNew ? "添加摇杆" : "编辑摇杆";
        } else if (this.kind == 3) {
            str = this.isNew ? "添加视野滑动" : "编辑视野滑动";
        } else if (this.kind == 1) {
            str = this.isNew ? "添加触摸摇杆" : "编辑触摸摇杆";
        } else {
            str = this.isNew ? "添加键位" : "编辑键位";
        }
        TextView text = Ui.text(this, str, 20.0f, Ui.INK, true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = Ui.dp(this, 4.0f);
        row.addView(text, layoutParams);
        if (!this.isNew) {
            Ico color = new Ico(this, 11).color(-5198398);
            color.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 38.0f), Ui.dp(this, 38.0f)));
            color.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.3
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    EditActivity.this.askDelete();
                }
            });
            row.addView(color);
        }
        return row;
    }

    private View keyCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        this.keyText = Ui.keyBadge(this, "—", Ui.ACCENT, 76, 24.0f);
        row.addView(this.keyText);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 16.0f), 0, 0, 0);
        col.addView(Ui.text(this, "按键", 11.0f, Ui.FAINT, false));
        TextView text = Ui.text(this, "点击录制 / 更换", 16.0f, Ui.INK, true);
        text.setPadding(0, Ui.dp(this, 3.0f), 0, 0);
        TextView text2 = Ui.text(this, "支持键盘、手柄按键，可连续录多个键", 10.5f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text);
        col.addView(text2);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(row);
        this.comboLine = Ui.text(this, "", 10.5f, Ui.ACCENT, true);
        this.comboLine.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        this.comboLine.setVisibility(8);
        card.addView(this.comboLine);
        card.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.captureKey();
            }
        });
        return card;
    }

    private View modeCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        String[] strArr = {"点击", "按住", "连点", "拖动"};
        for (int i = 0; i < 4; i++) {
            final int idxM = i;
            TextView text = Ui.text(this, strArr[i], 13.0f, Ui.SUB, true);
            text.setGravity(17);
            text.setBackground(Ui.round(Ui.LAV, 12.0f, this, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 46.0f), 1.0f);
            if (i > 0) {
                layoutParams.leftMargin = Ui.dp(this, 8.0f);
            }
            text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.5
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    if (EditActivity.this.dir > 0 && idxM != 1) {
                        Notif.toast(EditActivity.this, "方向键固定为按住");
                        return;
                    }
                    EditActivity.this.mode = idxM;
                    EditActivity.this.updateMode();
                }
            });
            this.chips[i] = text;
            row.addView(text, layoutParams);
        }
        card.addView(row);
        TextView text2 = Ui.text(this, "", 10.5f, Ui.FAINT, false);
        text2.setId(R.id.text1);
        text2.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        text2.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        card.addView(text2);
        this.jitterBox = Ui.col(this);
        this.jitterBox.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        this.jitterBox.addView(sepLine());
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "自动偏移", 13.0f, Ui.INK, true));
        TextView text3 = Ui.text(this, "每次按下时在设定范围内随机落点", 10.0f, Ui.FAINT, false);
        text3.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text3.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text3);
        row2.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.jitterSwitch = new Switch(this);
        Ui.tintSwitch(this.jitterSwitch);
        this.jitterSwitch.setChecked(this.item.jitter > 0);
        this.jitterSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.EditActivity.6
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                int i2;
                MapItem mapItem = EditActivity.this.item;
                if (z) {
                    i2 = EditActivity.this.item.jitter > 0 ? EditActivity.this.item.jitter : 60;
                } else {
                    i2 = 0;
                }
                mapItem.jitter = i2;
                EditActivity.this.updateJitter();
            }
        });
        row2.addView(this.jitterSwitch);
        this.jitterBox.addView(row2);
        this.jitterRange = Ui.row(this);
        this.jitterRange.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        this.jitterRange.addView(Ui.text(this, "偏移范围", 12.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        this.jitterValue = Ui.text(this, "", 12.5f, Ui.SUB, true);
        this.jitterValue.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 12.0f), 0);
        TextView smallBtn2 = smallBtn("＋");
        this.jitterRange.addView(smallBtn);
        this.jitterRange.addView(this.jitterValue);
        this.jitterRange.addView(smallBtn2);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.jitter = Math.max(10, EditActivity.this.item.jitter - 10);
                EditActivity.this.updateJitter();
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.jitter = Math.min(300, EditActivity.this.item.jitter + 10);
                EditActivity.this.updateJitter();
            }
        });
        this.jitterBox.addView(this.jitterRange);
        card.addView(this.jitterBox);
        this.repeatBox = repeatBlock();
        this.dragBox = dragBlock();
        card.addView(this.repeatBox);
        card.addView(this.dragBox);
        return card;
    }

    private View sepLine() {
        View view = new View(this);
        view.setBackgroundColor(335544320);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return view;
    }

    private View dirCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "作为摇杆方向", 13.0f, Ui.INK, true));
        TextView text = Ui.text(this, "同一摇杆的 W/A/S/D 只占一根手指；两个方向同时按会自动滑到斜向", 10.0f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(text);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.dirSwitch = new Switch(this);
        Ui.tintSwitch(this.dirSwitch);
        this.dirSwitch.setOnCheckedChangeListener(null);
        this.dirSwitch.setChecked(this.dir > 0);
        this.dirListener = new CompoundButton.OnCheckedChangeListener() { // from class: com.keyflow.EditActivity.9
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                if (z) {
                    if (EditActivity.this.dir == 0) {
                        EditActivity.this.dir = 1;
                    }
                    EditActivity.this.mode = 1;
                    EditActivity.this.item.comboKeys = null;
                    EditActivity.this.item.combo = 0;
                    EditActivity.this.updateKey();
                } else {
                    EditActivity.this.dir = 0;
                }
                EditActivity.this.updateDir();
                EditActivity.this.updateMode();
            }
        };
        this.dirSwitch.setOnCheckedChangeListener(this.dirListener);
        row.addView(this.dirSwitch);
        card.addView(row);
        this.dirChipsRow = Ui.row(this);
        this.dirChipsRow.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        String[] strArr = {"上", "下", "左", "右"};
        int i = 0;
        while (i < 4) {
            final int i2 = i + 1;
            TextView text2 = Ui.text(this, strArr[i], 12.5f, Ui.SUB, true);
            text2.setGravity(17);
            text2.setBackground(Ui.round(Ui.LAV, 10.0f, this, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 40.0f), 1.0f);
            if (i > 0) {
                layoutParams.leftMargin = Ui.dp(this, 6.0f);
            }
            text2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.10
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    EditActivity.this.dir = i2;
                    EditActivity.this.mode = 1;
                    EditActivity.this.updateDir();
                    EditActivity.this.updateMode();
                }
            });
            this.dirChips[i] = text2;
            this.dirChipsRow.addView(text2, layoutParams);
            i = i2;
        }
        card.addView(this.dirChipsRow);
        return card;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateDir() {
        if (this.dirChips[0] == null) {
            return;
        }
        if (this.dirSwitch != null) {
            this.dirSwitch.setOnCheckedChangeListener(null);
            this.dirSwitch.setChecked(this.dir > 0);
            this.dirSwitch.setOnCheckedChangeListener(this.dirListener);
        }
        if (this.dirChipsRow != null) {
            this.dirChipsRow.setVisibility(this.dir > 0 ? 0 : 8);
        }
        int i = 0;
        while (i < 4) {
            int i2 = i + 1;
            boolean z = this.dir == i2;
            this.dirChips[i].setTextColor(z ? Ui.onGlass(Ui.ACCENT) : Ui.SUB);
            this.dirChips[i].setBackground(z ? Ui.accentGlassBg(this, 10.0f) : Ui.round(Ui.LAV, 10.0f, this, 0, 0.0f));
            i = i2;
        }
    }

    private View viewCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        boolean z = true;
        int i = -2;
        float f = 1.0f;
        row.addView(Ui.text(this, "视野滑动", 17.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.viewModeBar = Ui.text(this, "", 12.5f, Ui.onGlass(Ui.ACCENT), true);
        this.viewModeBar.setGravity(17);
        this.viewModeBar.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 7.0f), Ui.dp(this, 14.0f), Ui.dp(this, 7.0f));
        this.viewModeBar.setBackground(Ui.ripple(this, Ui.accentGlassBg(this, 10.0f)));
        this.viewModeBar.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.vinput = EditActivity.this.item.vinput == 1 ? 0 : 1;
                Cfg.upsert(EditActivity.this, EditActivity.this.item);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                EditActivity.this.updateViewRows();
                Notif.toast(EditActivity.this, EditActivity.this.item.vinput == 1 ? "当前为鼠标滑动模式" : "当前为键盘滑动模式");
            }
        });
        TextView text = Ui.text(this, "点击可切换滑动模式", 9.5f, Ui.FAINT, false);
        text.setPadding(0, 0, Ui.dp(this, 6.0f), 0);
        row.addView(text);
        row.addView(this.viewModeBar);
        card.addView(row);
        TextView text2 = Ui.text(this, "按住方向键，手指从键盘滑动的圆心往外移，按住越久滑得越远。方向键不用定位，圆心在悬浮球面板的「键盘滑动范围」里定。", 10.5f, Ui.FAINT, false);
        text2.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        float f2 = 4.0f;
        text2.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 10.0f));
        card.addView(text2);
        final TextView text3 = Ui.text(this, this.item.vspeed + " px/s", 13.0f, Ui.ACCENT, true);
        LinearLayout row2 = Ui.row(this);
        row2.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        row2.addView(Ui.text(this, "滑动速度", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        TextView smallBtn2 = smallBtn("＋");
        row2.addView(smallBtn);
        row2.addView(text3);
        row2.addView(smallBtn2);
        card.addView(row2);
        this.vSpeedRow = row2;
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.12
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.vspeed = Math.max(200, EditActivity.this.item.vspeed - 100);
                text3.setText(EditActivity.this.item.vspeed + " px/s");
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.13
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.vspeed = Math.min(2400, EditActivity.this.item.vspeed + 100);
                text3.setText(EditActivity.this.item.vspeed + " px/s");
            }
        });
        TextView text4 = Ui.text(this, "方向键", 13.0f, Ui.INK, true);
        text4.setPadding(0, Ui.dp(this, 16.0f), 0, Ui.dp(this, 2.0f));
        LinearLayout col = Ui.col(this);
        col.addView(text4);
        card.addView(col);
        int i2 = 1;
        while (i2 <= 4) {
            final int idxD = i2;
            LinearLayout row3 = Ui.row(this);
            row3.setPadding(0, Ui.dp(this, f2), 0, Ui.dp(this, f2));
            row3.addView(Ui.text(this, dirName(i2), 13.0f, Ui.INK, z), new LinearLayout.LayoutParams(Ui.dp(this, 36.0f), i));
            this.dirStatus[i2] = Ui.text(this, "", 12.0f, Ui.ACCENT, z);
            row3.addView(this.dirStatus[i2], new LinearLayout.LayoutParams(0, i, f));
            TextView text5 = Ui.text(this, "选择", 12.0f, Ui.ACCENT, z);
            text5.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 6.0f), Ui.dp(this, 2.0f), Ui.dp(this, 6.0f));
            row3.addView(text5);
            row3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.14
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    EditActivity.this.captureDir(idxD);
                }
            });
            col.addView(row3);
            i2++;
            f2 = 4.0f;
            z = true;
            i = -2;
            f = 1.0f;
        }
        TextView button = Ui.button(this, "自动识别 ↑↓←→", false, 44);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.15
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.autoDirs(true);
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44.0f));
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        col.addView(button, layoutParams);
        TextView text6 = Ui.text(this, "点方向行按一个键就能设置，可以重复点替换；方向键不用定位。", 10.0f, Ui.FAINT, false);
        text6.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        col.addView(text6);
        final TextView text7 = Ui.text(this, this.item.vsens + " %", 13.0f, Ui.ACCENT, true);
        LinearLayout row4 = Ui.row(this);
        row4.setPadding(0, Ui.dp(this, 16.0f), 0, 0);
        row4.addView(Ui.text(this, "灵敏度", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn3 = smallBtn("−");
        TextView smallBtn4 = smallBtn("＋");
        row4.addView(smallBtn3);
        row4.addView(text7);
        row4.addView(smallBtn4);
        card.addView(row4);
        this.vSensRow = row4;
        TextView text8 = Ui.text(this, "鼠标移动同样距离时，屏幕滑动的多少；数值越大转得越快。\n移动期间手指一直按住，停手约 0.1 秒才松开。", 10.0f, Ui.FAINT, false);
        text8.setLineSpacing(Ui.dp(this, 2.0f), 1.0f);
        text8.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        card.addView(text8);
        this.vSensHint = text8;
        smallBtn3.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.16
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.vsens = Math.max(20, EditActivity.this.item.vsens - 10);
                text7.setText(EditActivity.this.item.vsens + " %");
            }
        });
        smallBtn4.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.17
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.vsens = Math.min(400, EditActivity.this.item.vsens + 10);
                text7.setText(EditActivity.this.item.vsens + " %");
            }
        });
        this.vDirBox = col;
        updateViewRows();
        return card;
    }

    private void showInputSheet() {
        final Dialog dialog = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout col = Ui.col(this);
        col.setGravity(17);
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 18.0f), Ui.dp(this, 16.0f), Ui.dp(this, 18.0f), Ui.dp(this, 12.0f));
        card.addView(Ui.text(this, "模式切换", 16.0f, Ui.INK, true));
        int i = this.item.vinput;
        String[] strArr = {"键盘滑动", "鼠标滑动"};
        String[] strArr2 = {"用方向键模拟手指滑动视角", "按鼠标移动方向转视角（鼠标需 Android 14+）"};
        int i2 = 0;
        while (i2 < 2) {
            final int idxV = i2;
            LinearLayout col2 = Ui.col(this);
            col2.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f));
            col2.setBackground(Ui.round(this.item.vinput == i2 ? 441551871 : 167772160, 12.0f, this, 0, 0.0f));
            col2.addView(Ui.text(this, strArr[i2], 14.0f, Ui.INK, true));
            col2.addView(Ui.text(this, strArr2[i2], 10.0f, Ui.FAINT, false));
            col2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.18
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    EditActivity.this.item.vinput = idxV;
                    Cfg.upsert(EditActivity.this, EditActivity.this.item);
                    if (MapService.I != null) {
                        MapService.I.reload();
                    }
                    dialog.dismiss();
                    Notif.toast(EditActivity.this, idxV == 1 ? "已切到鼠标滑动" : "已切到键盘滑动");
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = Ui.dp(this, 8.0f);
            card.addView(col2, layoutParams);
            i2++;
        }
        TextView text = Ui.text(this, "取消", 13.0f, Ui.SUB, true);
        text.setGravity(17);
        text.setPadding(0, Ui.dp(this, 12.0f), 0, Ui.dp(this, 4.0f));
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.19
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialog.dismiss();
            }
        });
        card.addView(text);
        col.addView(card, new LinearLayout.LayoutParams(Ui.dp(this, 300.0f), -2));
        dialog.setContentView(col);
        dialog.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateViewRows() {
        boolean z = this.item.vinput == 1;
        if (this.viewModeBar != null) {
            this.viewModeBar.setText(z ? "鼠标滑动" : "键盘滑动");
        }
        if (this.vSpeedRow != null) {
            this.vSpeedRow.setVisibility(z ? 8 : 0);
        }
        if (this.vDirBox != null) {
            this.vDirBox.setVisibility(z ? 8 : 0);
        }
        if (this.vSensRow != null) {
            this.vSensRow.setVisibility(z ? 0 : 8);
        }
        if (this.vSensHint != null) {
            this.vSensHint.setVisibility(z ? 0 : 8);
        }
    }

    private View wheelCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "摇杆", 17.0f, Ui.INK, true));
        TextView text = Ui.text(this, "第一次按方向键时，触点从圆心滑到按键；之后两个键取夹角，松开先按的键就回到后按的键。", 10.5f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 10.0f));
        card.addView(text);
        for (int i = 1; i <= 4; i++) {
            final int idxR = i;
            LinearLayout row = Ui.row(this);
            row.setGravity(16);
            row.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
            row.addView(Ui.text(this, dirName(i), 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(Ui.dp(this, 36.0f), -2));
            this.dirStatus[i] = Ui.text(this, "", 12.0f, Ui.ACCENT, true);
            row.addView(this.dirStatus[i], new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView text2 = Ui.text(this, "选择", 12.0f, Ui.ACCENT, true);
            text2.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 6.0f), Ui.dp(this, 2.0f), Ui.dp(this, 6.0f));
            row.addView(text2);
            row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.20
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    EditActivity.this.captureDir(idxR);
                }
            });
            card.addView(row);
        }
        TextView button = Ui.button(this, "自动识别 W/A/S/D", false, 44);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.21
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.autoDirs(false);
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44.0f));
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        card.addView(button, layoutParams);
        TextView text3 = Ui.text(this, "点任意一行可以手动指定用哪个键；自动识别只认 W/A/S/D 和方向键。方向键会自动补到配置里，不会显示在键位列表。", 10.0f, Ui.FAINT, false);
        text3.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        card.addView(text3);
        return card;
    }

    private void pickDir(final int i) {
        int i2;
        final ArrayList arrayList = new ArrayList();
        String trim = this.item.pkgs == null ? "" : this.item.pkgs.trim();
        Iterator<MapItem> it = Cfg.items(this).iterator();
        while (true) {
            i2 = 0;
            boolean matches = false;
            if (!it.hasNext()) {
                break;
            }
            MapItem next = it.next();
            if (next.kind == 0) {
                if (trim.length() == 0) {
                    if (next.pkgs == null || next.pkgs.trim().length() == 0) {
                        matches = true;
                    }
                } else {
                    matches = next.matches(trim);
                }
                if (matches) {
                    arrayList.add(next);
                }
            }
        }
        if (arrayList.isEmpty()) {
            Notif.toast(this, "先去键位页添加要用的按键");
            return;
        }
        String[] strArr = new String[arrayList.size() + 1];
        strArr[0] = "不使用（清空）";
        while (i2 < arrayList.size()) {
            MapItem mapItem = (MapItem) arrayList.get(i2);
            i2++;
            strArr[i2] = mapItem.title() + "   " + (mapItem.positioned() ? mapItem.x + ", " + mapItem.y : "未定位");
        }
        KfDialog.items(this, false, "「" + dirName(i) + "」用哪个键", strArr, new KfDialog.OnItem() { // from class: com.keyflow.EditActivity.22
            @Override // com.keyflow.KfDialog.OnItem
            public void onItem(int i3) {
                EditActivity.this.assignDir(i, i3 == 0 ? null : (MapItem) arrayList.get(i3 - 1));
            }
        }, "取消", 0.6f);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void assignDir(int i, MapItem mapItem) {
        StringBuilder append;
        String title;
        boolean matches;
        List<MapItem> items = Cfg.items(this);
        String trim = this.item.pkgs == null ? "" : this.item.pkgs.trim();
        for (MapItem mapItem2 : items) {
            if (mapItem2.kind == 0) {
                if (trim.length() == 0) {
                    matches = mapItem2.pkgs == null || mapItem2.pkgs.trim().length() == 0;
                } else {
                    matches = mapItem2.matches(trim);
                }
                if (matches && mapItem2.id != this.item.id) {
                    if (mapItem2.dir == i && (mapItem == null || mapItem2.id != mapItem.id)) {
                        mapItem2.dir = 0;
                    }
                    if (mapItem != null && mapItem2.id == mapItem.id) {
                        mapItem2.dir = i;
                        mapItem2.mode = 1;
                    }
                }
            }
        }
        Cfg.saveItems(this, items);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        refreshDirStatus();
        if (mapItem == null) {
            append = new StringBuilder().append("已清空「").append(dirName(i));
            title = "」";
        } else {
            append = new StringBuilder().append(dirName(i)).append(" → ");
            title = mapItem.title();
        }
        Notif.toast(this, append.append(title).toString());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshDirStatus() {
        for (int i = 1; i <= 4; i++) {
            TextView textView = this.dirStatus[i];
            if (textView != null) {
                int dirKey = this.item.dirKey(i);
                if (dirKey >= 0) {
                    textView.setText(Keys.name(dirKey));
                    textView.setTextColor(Ui.ACCENT);
                } else {
                    MapItem dirKey2 = dirKey(i);
                    textView.setText(dirKey2 == null ? "未设置" : dirKey2.title());
                    textView.setTextColor(dirKey2 == null ? Ui.AMBER : Ui.ACCENT);
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void captureDir(final int i) {
        KeyDialog keyDialog = new KeyDialog(this);
        keyDialog.l = new KeyDialog.Listener() { // from class: com.keyflow.EditActivity.23
            @Override // com.keyflow.EditActivity.KeyDialog.Listener
            public void onKeys(int[] iArr, int i2, int i3, int i4) {
                if (iArr == null || iArr.length == 0) {
                    return;
                }
                int i5 = iArr[0];
                EditActivity.this.item.setDirKey(i, i5);
                EditActivity.this.ensureLayout();
                Cfg.upsert(EditActivity.this, EditActivity.this.item);
                int ensureDirKeys = Cfg.ensureDirKeys(EditActivity.this, EditActivity.this.item, EditActivity.this.item.pkgs, EditActivity.this.item.layout);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                EditActivity.this.refreshDirStatus();
                Notif.toast(EditActivity.this, EditActivity.this.dirName(i) + " → " + Keys.name(i5) + (ensureDirKeys > 0 ? "（已加入键位）" : ""));
            }
        };
        keyDialog.show();
        Window window = keyDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setLayout(-1, -2);
            window.setDimAmount(0.45f);
            window.addFlags(2);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void autoDirs(boolean z) {
        int[] iArr;
        if (z) {
            iArr = new int[]{19, 20, 21, 22};
        } else {
            iArr = new int[]{REQ_APP, 47, 29, 32};
        }
        this.item.ku = iArr[0];
        this.item.kd = iArr[1];
        this.item.kl = iArr[2];
        this.item.kr = iArr[3];
        ensureLayout();
        Cfg.upsert(this, this.item);
        int ensureDirKeys = Cfg.ensureDirKeys(this, this.item, this.item.pkgs, this.item.layout);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        refreshDirStatus();
        Notif.toast(this, (z ? "已识别方向键" : "已识别 W/A/S/D") + (ensureDirKeys > 0 ? "（已补 " + ensureDirKeys + " 个键位）" : ""));
    }

    private MapItem dirKey(int i) {
        String trim = this.item.pkgs == null ? "" : this.item.pkgs.trim();
        for (MapItem mapItem : Cfg.items(this)) {
            if (mapItem.kind == 0 && mapItem.dir == i) {
                if (trim.length() == 0) {
                    if (mapItem.pkgs == null || mapItem.pkgs.trim().length() == 0) {
                        return mapItem;
                    }
                } else if (mapItem.matches(trim)) {
                    return mapItem;
                }
            }
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String dirName(int i) {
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

    private int dirForKey(int i) {
        if (i == REQ_APP || i == 19) {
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

    private void autoTagDirs() {
        int dirForKey;
        List<MapItem> items = Cfg.items(this);
        int i = 0;
        for (MapItem mapItem : items) {
            if (mapItem.kind == 0 && (dirForKey = dirForKey(mapItem.keyCode)) > 0) {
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
        refreshDirStatus();
    }

    private View joyCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "触摸摇杆", 17.0f, Ui.INK, true));
        TextView text = Ui.text(this, "把圆圈盖在游戏的摇杆上。手指在圆圈里拖动，游戏里就是连续的方向；键盘按键仍然能用。", 10.5f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 12.0f));
        card.addView(text);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, "游戏摇杆半径", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.radiusValue = Ui.text(this, this.radius + " px", 12.0f, Ui.ACCENT, true);
        row.addView(this.radiusValue);
        card.addView(row);
        SeekBar slider = Ui.slider(this);
        slider.setMax(200);
        slider.setProgress(Math.max(0, Math.min(200, this.radius - 60)));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.EditActivity.24
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
                EditActivity.this.radius = i + 60;
                if (EditActivity.this.radiusValue != null) {
                    EditActivity.this.radiusValue.setText(EditActivity.this.radius + " px");
                }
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
        row2.addView(Ui.resetSeek(this, slider, 60), layoutParams);
        card.addView(row2);
        TextView text2 = Ui.text(this, "手柄默认在游戏摇杆右侧；进游戏后拖手柄右上角的小点可以移动。半径按游戏摇杆的实际大小调。", 10.0f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 4.0f), 0, 0);
        card.addView(text2);
        return card;
    }

    private LinearLayout dragBlock() {
        LinearLayout col = Ui.col(this);
        col.setVisibility(this.mode == 3 ? 0 : 8);
        col.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        col.addView(sepLine());
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row.addView(Ui.text(this, "点击后延迟", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        this.dragValue = Ui.text(this, "", 13.0f, Ui.SUB, true);
        this.dragValue.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 12.0f), 0);
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(this.dragValue);
        row.addView(smallBtn2);
        col.addView(row);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.25
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.dragDelay = Math.max(0, EditActivity.this.item.dragDelay - 20);
                EditActivity.this.updateDrag();
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.26
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.item.dragDelay = Math.min(2000, EditActivity.this.item.dragDelay + 20);
                EditActivity.this.updateDrag();
            }
        });
        TextView text = Ui.text(this, "按下这个键后，先等这么久，再从起点滑到终点（起点/终点在下面「位置」里定）。", 10.0f, Ui.FAINT, false);
        text.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        text.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        col.addView(text);
        return col;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateDrag() {
        if (this.dragValue != null) {
            this.dragValue.setText(this.item.dragDelay + " ms");
        }
    }

    private LinearLayout repeatBlock() {
        LinearLayout col = Ui.col(this);
        col.setVisibility(8);
        col.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        col.addView(sepLine());
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        row.addView(Ui.text(this, "连点间隔", 13.0f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView smallBtn = smallBtn("−");
        this.repeatValue = Ui.text(this, "", 13.0f, Ui.SUB, true);
        this.repeatValue.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 12.0f), 0);
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(this.repeatValue);
        row.addView(smallBtn2);
        col.addView(row);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.27
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.repeatMs = Math.max(35, EditActivity.this.repeatMs - 5);
                EditActivity.this.updateRepeat();
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.28
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.repeatMs = Math.min(300, EditActivity.this.repeatMs + 5);
                EditActivity.this.updateRepeat();
            }
        });
        return col;
    }

    private TextView smallBtn(String str) {
        TextView text = Ui.text(this, str, 16.0f, Ui.ACCENT, true);
        text.setGravity(17);
        text.setBackground(Ui.round(Ui.LAV, 10.0f, this, 0, 0.0f));
        text.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 34.0f), Ui.dp(this, 34.0f)));
        return text;
    }

    private View targetCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "目标应用", 13.0f, Ui.INK, true));
        this.targetText = Ui.text(this, "", 10.5f, Ui.SUB, false);
        this.targetText.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(this.targetText);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = Ui.text(this, "选择", 12.5f, Ui.ACCENT, true);
        text.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 8.0f), Ui.dp(this, 4.0f), Ui.dp(this, 8.0f));
        row.addView(text);
        card.addView(row);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.29
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Zoom.startForResult(EditActivity.this, view, new Intent(EditActivity.this, (Class<?>) AppPickerActivity.class).putExtra(AppPickerActivity.EXTRA_PKGS, EditActivity.this.item.pkgs), EditActivity.REQ_APP);
            }
        });
        return card;
    }

    private View positionCard() {
        String str;
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout col = Ui.col(this);
        boolean z = this.mode == 3;
        if (this.kind == 2) {
            str = "摇杆位置";
        } else if (this.kind == 3) {
            str = "视野中心";
        } else {
            str = this.kind == 1 ? "圆心位置" : z ? "起点 / 终点" : "屏幕位置";
        }
        col.addView(Ui.text(this, str, 13.0f, Ui.INK, true));
        this.posText = Ui.text(this, "", 10.5f, Ui.SUB, false);
        this.posText.setPadding(0, Ui.dp(this, 2.0f), 0, 0);
        col.addView(this.posText);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = Ui.text(this, z ? "定位起点" : "去定位", 12.5f, Ui.onGlass(Ui.ACCENT), true);
        text.setGravity(17);
        text.setBackground(Ui.ripple(this, Ui.accentGlassBg(this, 11.0f)));
        text.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 9.0f), Ui.dp(this, 14.0f), Ui.dp(this, 9.0f));
        row.addView(text);
        card.addView(row);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.30
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.goPosition();
            }
        });
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.31
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.goPosition();
            }
        });
        return card;
    }

    private View fineCard() {
        LinearLayout card = Ui.card(this);
        card.addView(fineRow("X 微调", true));
        card.addView(fineRow("Y 微调", false));
        TextView text = Ui.text(this, "重置", 11.0f, Ui.ACCENT, true);
        text.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.32
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                EditActivity.this.ox = 0;
                EditActivity.this.oy = 0;
                EditActivity.this.updateFine();
            }
        });
        card.addView(text);
        return card;
    }

    private View fineRow(String str, final boolean z) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
        row.addView(Ui.text(this, str, 12.5f, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = Ui.text(this, "", 12.5f, Ui.SUB, true);
        text.setId(z ? 1001 : 1002);
        text.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f), 0);
        TextView smallBtn = smallBtn("−");
        TextView smallBtn2 = smallBtn("＋");
        row.addView(smallBtn);
        row.addView(text);
        row.addView(smallBtn2);
        smallBtn.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.33
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (z) {
                    EditActivity.this.ox = Math.max(-120, EditActivity.this.ox - 1);
                } else {
                    EditActivity.this.oy = Math.max(-120, EditActivity.this.oy - 1);
                }
                EditActivity.this.updateFine();
            }
        });
        smallBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.34
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (z) {
                    EditActivity.this.ox = Math.min(120, EditActivity.this.ox + 1);
                } else {
                    EditActivity.this.oy = Math.min(120, EditActivity.this.oy + 1);
                }
                EditActivity.this.updateFine();
            }
        });
        return row;
    }

    private View bottomBar() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(0);
        frameLayout.setPadding(Ui.dp(this, 24.0f), 0, Ui.dp(this, 24.0f), Ui.dp(this, 16.0f));
        TextView button = Ui.button(this, "保存", true, 54);
        button.setTextColor(Ui.ACCENT_DEEP);
        button.setBackground(Ui.ripple(this, Ui.dockBg(this, 27.0f)));
        Ui.caustic(button, Ui.dark ? -16040597 : 1430031359, 7.0f);
        button.setElevation(Ui.dp(this, 8.0f));
        button.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.35
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (EditActivity.this.kind != 0 || EditActivity.this.item.keyCode != -1) {
                    EditActivity.this.persist();
                    EditActivity.this.finish();
                } else {
                    Notif.toast(EditActivity.this, "先按一个键");
                    EditActivity.this.captureKey();
                }
            }
        });
        frameLayout.addView(button, new FrameLayout.LayoutParams(Math.min(Ui.dp(this, 420.0f), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 48.0f)), Ui.dp(this, 54.0f), 81));
        return frameLayout;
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

    /* JADX INFO: Access modifiers changed from: private */
    public void updateKey() {
        if (this.keyText != null) {
            String name = this.item.keyCode == -1 ? "—" : Keys.name(this.item.keyCode);
            this.keyText.setText(name);
            this.keyText.setTextSize(name.length() > 3 ? 12.0f : 20.0f);
        }
        if (this.comboLine != null) {
            if (this.item.hasCombo()) {
                this.comboLine.setVisibility(0);
                this.comboLine.setText("组合：" + this.item.comboText(" → ") + " · " + this.item.comboModeName());
            } else {
                this.comboLine.setVisibility(8);
            }
        }
        updateCombo();
    }

    private View comboCard() {
        this.comboCardBox = Ui.card(this);
        this.comboCardBox.addView(Ui.text(this, "组合触发", 13.0f, Ui.INK, true));
        this.comboHint = Ui.text(this, "", 10.5f, Ui.FAINT, false);
        this.comboHint.setLineSpacing(Ui.dp(this, 3.0f), 1.0f);
        this.comboHint.setPadding(0, Ui.dp(this, 2.0f), 0, Ui.dp(this, 10.0f));
        this.comboCardBox.addView(this.comboHint);
        LinearLayout row = Ui.row(this);
        String[] strArr = {"同时按", "顺序按"};
        for (int i = 0; i < 2; i++) {
            final int idxC = i;
            TextView text = Ui.text(this, strArr[i], 13.0f, Ui.SUB, true);
            text.setGravity(17);
            text.setBackground(Ui.round(Ui.LAV, 12.0f, this, 0, 0.0f));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 42.0f), 1.0f);
            if (i > 0) {
                layoutParams.leftMargin = Ui.dp(this, 8.0f);
            }
            text.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.36
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    EditActivity.this.item.combo = idxC;
                    EditActivity.this.updateCombo();
                }
            });
            this.comboChips[i] = text;
            row.addView(text, layoutParams);
        }
        this.comboCardBox.addView(row);
        TextView text2 = Ui.text(this, "长按 / 短按由下面的「模式」决定：按住 = 长按，点击 = 短按。", 10.0f, Ui.FAINT, false);
        text2.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        this.comboCardBox.addView(text2);
        return this.comboCardBox;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateCombo() {
        if (this.comboCardBox == null) {
            return;
        }
        boolean hasCombo = this.item.hasCombo();
        this.comboCardBox.setVisibility(hasCombo ? 0 : 8);
        if (hasCombo) {
            if (this.comboHint != null) {
                this.comboHint.setText(this.item.comboText(" → ") + " · 共 " + this.item.comboKeys.length + " 个键");
            }
            int i = 0;
            while (i < this.comboChips.length) {
                boolean z = i == this.item.combo;
                this.comboChips[i].setTextColor(z ? Ui.onGlass(Ui.ACCENT) : Ui.SUB);
                this.comboChips[i].setBackground(z ? Ui.accentGlassBg(this, 12.0f) : Ui.round(Ui.LAV, 12.0f, this, 0, 0.0f));
                i++;
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateMode() {
        if (this.chips[0] == null) {
            return;
        }
        if (this.dir > 0) {
            this.mode = 1;
        }
        int i = 0;
        while (i < this.chips.length) {
            boolean z = i == this.mode;
            this.chips[i].setTextColor(z ? Ui.onGlass(Ui.ACCENT) : Ui.SUB);
            this.chips[i].setBackground(z ? Ui.accentGlassBg(this, 12.0f) : Ui.round(Ui.LAV, 12.0f, this, 0, 0.0f));
            i++;
        }
        TextView textView = (TextView) findViewById(R.id.text1);
        if (textView != null) {
            if (this.mode == 0) {
                textView.setText("点击：按下时发一次短按（" + Cfg.tapMs(this) + "ms），松开不再动作。适合开火、跳。");
            } else if (this.mode == 2) {
                textView.setText("连点：按住期间按固定间隔连续点击，松开立刻停。适合连续射击。");
            } else if (this.mode == 3) {
                textView.setText("拖动：按一下，等设定的延迟后从起点滑到终点再抬起。适合拖技能、翻页、滑动视角。");
            } else {
                textView.setText("按住：按下 = 手指按住屏幕，松开 = 立刻抬起。适合移动、瞄准、技能蓄力。");
            }
        }
        if (this.repeatBox != null) {
            this.repeatBox.setVisibility(this.mode == 2 ? 0 : 8);
        }
        if (this.dragBox != null) {
            this.dragBox.setVisibility(this.mode == 3 ? 0 : 8);
        }
        updateJitter();
        if (this.dirSection != null) {
            int i2 = this.mode == 3 ? 8 : 0;
            this.dirSection.setVisibility(i2);
            if (this.dirCardBox != null) {
                this.dirCardBox.setVisibility(i2);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateRepeat() {
        if (this.repeatValue != null) {
            this.repeatValue.setText(this.repeatMs + " ms");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateJitter() {
        boolean z = this.item.jitter > 0;
        if (this.jitterSwitch != null && this.jitterSwitch.isChecked() != z) {
            this.jitterSwitch.setChecked(z);
        }
        if (this.jitterRange != null) {
            this.jitterRange.setVisibility(z ? 0 : 8);
        }
        if (this.jitterValue != null) {
            this.jitterValue.setText("±" + this.item.jitter + " px");
        }
        if (this.jitterBox != null) {
            this.jitterBox.setVisibility(this.mode == 3 ? 8 : 0);
        }
    }

    private void updateTarget() {
        if (this.targetText == null) {
            return;
        }
        if (this.item.pkgCount() != 0) {
            String trim = this.item.pkgs.split(",")[0].trim();
            try {
                PackageManager packageManager = getPackageManager();
                trim = packageManager.getApplicationLabel(packageManager.getApplicationInfo(trim, 0)).toString();
            } catch (Throwable th) {
            }
            TextView textView = this.targetText;
            if (this.item.pkgCount() != 1) {
                trim = trim + " 等 " + this.item.pkgCount() + " 个应用";
            }
            textView.setText(trim);
            return;
        }
        this.targetText.setText("全部应用");
    }

    private void updatePos() {
        if (this.posText == null) {
            return;
        }
        if (this.mode == 3) {
            boolean z = this.item.sx >= 0 && this.item.sy >= 0;
            boolean positioned = this.item.positioned();
            if (z && positioned) {
                this.posText.setText("起 " + this.item.sx + "," + this.item.sy + "  →  终 " + this.item.x + "," + this.item.y);
                this.posText.setTextColor(Ui.SUB);
                return;
            } else if (z) {
                this.posText.setText("起点 " + this.item.sx + "," + this.item.sy + " · 还差终点");
                this.posText.setTextColor(Ui.AMBER);
                return;
            } else if (positioned) {
                this.posText.setText("终点 " + this.item.x + "," + this.item.y + " · 还差起点");
                this.posText.setTextColor(Ui.AMBER);
                return;
            } else {
                this.posText.setText("还没定位：先定起点（起），再定终点（终）");
                this.posText.setTextColor(Ui.AMBER);
                return;
            }
        }
        if (this.item.positioned()) {
            this.posText.setText(this.item.x + ", " + this.item.y + " px");
            this.posText.setTextColor(Ui.SUB);
        } else {
            this.posText.setText("还没定位，点右边去游戏里定位");
            this.posText.setTextColor(Ui.AMBER);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateFine() {
        TextView textView = (TextView) findViewById(1001);
        TextView textView2 = (TextView) findViewById(1002);
        if (textView != null) {
            textView.setText(this.ox + " px");
        }
        if (textView2 != null) {
            textView2.setText(this.oy + " px");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void captureKey() {
        KeyDialog keyDialog = new KeyDialog(this);
        keyDialog.l = new KeyDialog.Listener() { // from class: com.keyflow.EditActivity.37
            @Override // com.keyflow.EditActivity.KeyDialog.Listener
            public void onKeys(int[] iArr, int i, int i2, int i3) {
                if (iArr != null && iArr.length != 0) {
                    EditActivity.this.item.keyCode = iArr[0];
                    EditActivity.this.item.deviceId = MapService.lastKeyDeviceId;
                    EditActivity.this.item.deviceName = MapService.lastKeyDeviceName;
                    EditActivity.this.item.deviceIsMouse = MapService.lastKeyDeviceIsMouse;
                    EditActivity.this.mode = i2;
                    EditActivity.this.item.trigHold = i3;
                    if (iArr.length >= 2) {
                        EditActivity.this.item.comboKeys = iArr;
                        EditActivity.this.item.combo = i;
                        EditActivity.this.item.dir = 0;
                        EditActivity.this.dir = 0;
                        EditActivity.this.updateDir();
                    } else {
                        EditActivity.this.item.comboKeys = null;
                        EditActivity.this.item.combo = 0;
                    }
                    EditActivity.this.item.mode = EditActivity.this.mode;
                    EditActivity.this.updateKey();
                    EditActivity.this.updateMode();
                }
            }
        };
        keyDialog.show();
        Window window = keyDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setLayout(-1, -2);
            window.setDimAmount(0.45f);
            window.addFlags(2);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void goPosition() {
        if (this.kind == 0 && this.item.keyCode == -1) {
            Notif.toast(this, "先按一个键");
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Notif.toast(this, "先给悬浮窗权限");
            try {
                startActivity(Notif.overlayPermissionIntent(this));
                return;
            } catch (Throwable th) {
                return;
            }
        }
        persist();
        String firstPkg = firstPkg();
        if (firstPkg != null) {
            try {
                Intent launchIntentForPackage = getPackageManager().getLaunchIntentForPackage(firstPkg);
                if (launchIntentForPackage != null) {
                    launchIntentForPackage.addFlags(270532608);
                    int i = 1;
                    if (!Cfg.overlayOn(this)) {
                        OverlayService.start(this);
                        Cfg.setBool(this, "overlay_on", true);
                    }
                    int i2 = this.item.id;
                    if (this.mode != 3) {
                        i = 0;
                    }
                    OverlayService.position(this, i2, 1600L, i);
                    startActivity(launchIntentForPackage);
                    finish();
                    return;
                }
            } catch (Throwable th2) {
            }
        }
        OverlayService.start(this);
        Notif.toast(this, "已保存。切到游戏后点悬浮球，选这个键位定位");
        finish();
    }

    private String firstPkg() {
        if (this.item.pkgs == null || this.item.pkgs.trim().length() == 0) {
            return null;
        }
        for (String str : this.item.pkgs.split(",")) {
            if (str.trim().length() > 0) {
                return str.trim();
            }
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void persist() {
        this.item.kind = this.kind;
        this.item.radius = this.radius;
        if (this.kind == 2) {
            this.item.keyCode = -1;
            this.item.dir = 0;
            this.item.mode = 1;
        } else if (this.kind == 3) {
            this.item.keyCode = -1;
            this.item.dir = 0;
            this.item.mode = 1;
            this.item.viewMode = 0;
        } else if (this.kind == 1) {
            this.item.keyCode = -1;
            this.item.dir = 0;
            this.item.mode = 1;
        } else {
            this.item.mode = this.mode;
            this.item.dir = this.dir;
        }
        if (this.kind != 0) {
            this.item.comboKeys = null;
            this.item.combo = 0;
        }
        if (this.dir > 0) {
            this.item.comboKeys = null;
            this.item.combo = 0;
        }
        this.item.repeatMs = this.repeatMs;
        this.item.ox = this.ox;
        this.item.oy = this.oy;
        ensureLayout();
        Cfg.upsert(this, this.item);
        if (MapService.I != null) {
            MapService.I.reload();
        }
        if (OverlayService.I != null) {
            OverlayService.I.refreshAll();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void ensureLayout() {
        if (this.isNew || this.item.layout == null || this.item.layout.length() == 0) {
            this.item.layout = Cfg.activeLayout(this, this.item.pkgs == null ? "" : this.item.pkgs.trim());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void askDelete() {
        KfDialog.message(this, false, "删除「" + this.item.title() + "」？", null, "删除", new KfDialog.Action() { // from class: com.keyflow.EditActivity.38
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                Cfg.remove(EditActivity.this, EditActivity.this.item.id);
                if (MapService.I != null) {
                    MapService.I.reload();
                }
                EditActivity.this.finish();
            }
        }, "取消", null);
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i == REQ_APP && i2 == -1 && intent != null) {
            this.item.pkgs = intent.getStringExtra(AppPickerActivity.EXTRA_PKGS);
            if (this.isNew) {
                this.item.layout = Cfg.activeLayout(this, this.item.pkgs == null ? "" : this.item.pkgs.trim());
            }
            updateTarget();
        }
    }

    static class KeyDialog extends Dialog {
        private TextView arrowView;
        private int combo;
        private final TextView[] comboChips;
        private LinearLayout comboRow;
        private TextView hintText;
        Listener l;
        private TextView listText;
        private int mode;
        private final TextView[] modeChips;
        private TextView ok;
        private final ArrayList<Integer> rec;
        private SeekBar trigBar;
        private LinearLayout trigBox;
        private int trigHold;
        private TextView trigValue;

        interface Listener {
            void onKeys(int[] iArr, int i, int i2, int i3);
        }

        KeyDialog(final Activity activity) {
            super(activity);
            this.rec = new ArrayList<>();
            this.combo = 0;
            this.mode = 1;
            this.trigHold = 0;
            this.comboChips = new TextView[2];
            this.modeChips = new TextView[2];
            LinearLayout col = Ui.col(activity);
            col.setBackground(Ui.sheet(activity, 24.0f));
            col.setPadding(Ui.dp(activity, 24.0f), Ui.dp(activity, 24.0f), Ui.dp(activity, 24.0f), Ui.dp(activity, 18.0f));
            TextView text = Ui.text(activity, "按下键盘上的按键", 18.0f, Ui.INK, true);
            text.setGravity(17);
            TextView text2 = Ui.text(activity, "可以连续按多个键，不点「确定」就一直录", 11.0f, Ui.FAINT, false);
            text2.setGravity(17);
            text2.setPadding(0, Ui.dp(activity, 6.0f), 0, Ui.dp(activity, 12.0f));
            this.listText = Ui.text(activity, "等待输入…", 22.0f, Ui.ACCENT, true);
            this.listText.setGravity(17);
            TextView text3 = Ui.text(activity, "（鼠标可点击此区域进行配置）", 10.5f, Ui.FAINT, false);
            text3.setGravity(17);
            text3.setPadding(0, Ui.dp(activity, 6.0f), 0, 0);
            LinearLayout col2 = Ui.col(activity);
            col2.setGravity(17);
            col2.setBackground(Ui.chip(activity, 14.0f));
            col2.setPadding(Ui.dp(activity, 16.0f), Ui.dp(activity, 28.0f), Ui.dp(activity, 16.0f), Ui.dp(activity, 26.0f));
            col2.addView(this.listText);
            col2.addView(text3);
            this.hintText = Ui.text(activity, "", 10.0f, Ui.FAINT, false);
            this.hintText.setGravity(17);
            this.hintText.setLineSpacing(Ui.dp(activity, 2.0f), 1.0f);
            this.hintText.setPadding(0, Ui.dp(activity, 8.0f), 0, Ui.dp(activity, 2.0f));
            TextView text4 = Ui.text(activity, "按键触发方式", 10.0f, Ui.FAINT, false);
            text4.setPadding(0, Ui.dp(activity, 14.0f), 0, 0);
            LinearLayout row = Ui.row(activity);
            row.setPadding(0, Ui.dp(activity, 8.0f), 0, 0);
            String[] strArr = {"短按", "长按"};
            for (int i = 0; i < 2; i++) {
                final int idxT = i;
                TextView text5 = Ui.text(activity, strArr[i], 13.0f, Ui.SUB, true);
                text5.setGravity(17);
                text5.setBackground(Ui.chip(activity, 12.0f));
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, Ui.dp(activity, 40.0f), 1.0f);
                if (i > 0) {
                    layoutParams.leftMargin = Ui.dp(activity, 8.0f);
                }
                text5.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.KeyDialog.1
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        KeyDialog.this.trigHold = idxT == 0 ? 0 : Cfg.trigHoldMs(activity);
                        KeyDialog.this.refresh();
                    }
                });
                this.modeChips[i] = text5;
                row.addView(text5, layoutParams);
                i++;
            }
            this.trigBox = Ui.col(activity);
            this.trigBox.setPadding(0, Ui.dp(activity, 6.0f), 0, 0);
            this.trigBox.setVisibility(8);
            LinearLayout row2 = Ui.row(activity);
            row2.addView(Ui.text(activity, "长按要按住多久", 10.5f, Ui.SUB, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
            this.trigValue = Ui.text(activity, "", 10.5f, Ui.ACCENT, true);
            row2.addView(this.trigValue);
            this.trigBox.addView(row2);
            this.trigBar = Ui.slider(activity);
            this.trigBar.setMax(22);
            this.trigBar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
            this.trigBar.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
            this.trigBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.keyflow.EditActivity.KeyDialog.2
                @Override // android.widget.SeekBar.OnSeekBarChangeListener
                public void onProgressChanged(SeekBar seekBar, int i3, boolean z) {
                    if (z) {
                        KeyDialog.this.trigHold = (i3 * 50) + 100;
                        Cfg.setInt(activity, "trig_hold_ms", KeyDialog.this.trigHold);
                        KeyDialog.this.refresh();
                    }
                }

                @Override // android.widget.SeekBar.OnSeekBarChangeListener
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override // android.widget.SeekBar.OnSeekBarChangeListener
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
            this.trigBox.addView(this.trigBar);
            this.comboRow = Ui.row(activity);
            this.comboRow.setPadding(0, Ui.dp(activity, 6.0f), 0, 0);
            String[] strArr2 = {"同时按", "顺序按"};
            for (int i3 = 0; i3 < 2; i3++) {
                final int idxK = i3;
                TextView text6 = Ui.text(activity, strArr2[i3], 13.0f, Ui.SUB, true);
                text6.setGravity(17);
                text6.setBackground(Ui.chip(activity, 12.0f));
                LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, Ui.dp(activity, 40.0f), 1.0f);
                if (i3 > 0) {
                    layoutParams2.leftMargin = Ui.dp(activity, 8.0f);
                }
                text6.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.KeyDialog.3
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        KeyDialog.this.combo = idxK;
                        KeyDialog.this.refresh();
                    }
                });
                this.comboChips[i3] = text6;
                this.comboRow.addView(text6, layoutParams2);
            }
            LinearLayout row3 = Ui.row(activity);
            TextView text7 = Ui.text(activity, "重录", 12.0f, Ui.SUB, true);
            text7.setGravity(17);
            text7.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.KeyDialog.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyDialog.this.rec.clear();
                    KeyDialog.this.combo = 0;
                    KeyDialog.this.mode = 1;
                    KeyDialog.this.refresh();
                }
            });
            TextView text8 = Ui.text(activity, "取消", 12.0f, Ui.SUB, true);
            text8.setGravity(17);
            text8.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.KeyDialog.5
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyDialog.this.dismiss();
                }
            });
            this.ok = Ui.text(activity, "确定", 14.0f, Ui.onGlass(Ui.ACCENT), true);
            this.ok.setGravity(17);
            this.ok.setBackground(Ui.accentGlassBg(activity, 13.0f));
            this.ok.setOnClickListener(new View.OnClickListener() { // from class: com.keyflow.EditActivity.KeyDialog.6
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyDialog.this.submit();
                }
            });
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, Ui.dp(activity, 46.0f), 1.0f);
            LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(0, Ui.dp(activity, 46.0f), 1.0f);
            LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(0, Ui.dp(activity, 46.0f), 2.0f);
            layoutParams4.leftMargin = Ui.dp(activity, 6.0f);
            layoutParams5.leftMargin = Ui.dp(activity, 8.0f);
            row3.addView(text7, layoutParams3);
            row3.addView(text8, layoutParams4);
            row3.addView(this.ok, layoutParams5);
            col.addView(text);
            col.addView(text2);
            col2.setOnTouchListener(new View.OnTouchListener() { // from class: com.keyflow.EditActivity.KeyDialog.7
                @Override // android.view.View.OnTouchListener
                public boolean onTouch(View view, MotionEvent motionEvent) {
                    int codeOfEvent;
                    if (motionEvent.getActionMasked() == 0 && (codeOfEvent = Keys.codeOfEvent(motionEvent)) != 0 && !KeyDialog.this.rec.contains(Integer.valueOf(codeOfEvent))) {
                        KeyDialog.this.rec.add(Integer.valueOf(codeOfEvent));
                        KeyDialog.this.refresh();
                    }
                    return true;
                }
            });
            this.arrowView = Ui.text(activity, "↓", 13.0f, Ui.FAINT, true);
            this.arrowView.setGravity(17);
            this.arrowView.setPadding(0, Ui.dp(activity, 4.0f), 0, 0);
            col.addView(col2);
            col.addView(this.hintText);
            col.addView(text4);
            col.addView(row);
            col.addView(this.trigBox);
            col.addView(this.arrowView);
            col.addView(this.comboRow);
            LinearLayout.LayoutParams layoutParams6 = new LinearLayout.LayoutParams(-1, -2);
            layoutParams6.topMargin = Ui.dp(activity, 14.0f);
            col.addView(row3, layoutParams6);
            setContentView(col);
            setCanceledOnTouchOutside(true);
        }

        @Override // android.app.Dialog
        protected void onStart() {
            super.onStart();
            Window window = getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(0));
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void refresh() {
            String str;
            int i;
            if (this.rec.isEmpty()) {
                this.listText.setText("等待输入…");
                this.listText.setTextSize(22.0f);
                this.hintText.setText("单键 = 普通键位；按两个以上就能当组合键\n长按：按住 350ms 才会触发");
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i2 = 0; i2 < this.rec.size(); i2++) {
                    if (i2 > 0) {
                        sb.append(" + ");
                    }
                    sb.append(Keys.name(this.rec.get(i2).intValue()));
                }
                this.listText.setText(sb.toString());
                this.listText.setTextSize(this.rec.size() > 3 ? 12.0f : this.rec.size() > 1 ? 16 : 22);
                TextView textView = this.hintText;
                if (this.rec.size() >= 2) {
                    str = "同时按：几个键一起按住才生效\n顺序按：按这个先后依次按下（1.5 秒内）";
                } else {
                    str = "只有一个键：普通键位，不用选组合";
                }
                textView.setText(str);
            }
            boolean z = this.rec.size() >= 2;
            this.comboRow.setVisibility(z ? 0 : 8);
            if (this.arrowView != null) {
                this.arrowView.setVisibility(z ? 0 : 8);
            }
            int i3 = 0;
            while (i3 < this.comboChips.length) {
                boolean z2 = z && i3 == this.combo;
                this.comboChips[i3].setTextColor(z2 ? Ui.onGlass(Ui.ACCENT) : Ui.SUB);
                this.comboChips[i3].setBackground(z2 ? Ui.accentGlassBg(getContext(), 12.0f) : Ui.chip(getContext(), 12.0f));
                i3++;
            }
            if (this.trigBox != null) {
                this.trigBox.setVisibility(this.trigHold > 0 ? 0 : 8);
            }
            if (this.trigValue != null) {
                this.trigValue.setText(this.trigHold + " ms");
            }
            if (this.trigBar != null && this.trigHold > 0 && this.trigBar.getProgress() != (i = (this.trigHold - 100) / 50)) {
                this.trigBar.setProgress(i);
            }
            int i4 = 0;
            while (i4 < this.modeChips.length) {
                if (this.modeChips[i4] != null) {
                    boolean z3 = (i4 == 0) == (this.trigHold == 0);
                    this.modeChips[i4].setTextColor(z3 ? Ui.onGlass(Ui.ACCENT) : Ui.SUB);
                    this.modeChips[i4].setBackground(z3 ? Ui.accentGlassBg(getContext(), 12.0f) : Ui.chip(getContext(), 12.0f));
                }
                i4++;
            }
            this.ok.setAlpha(this.rec.isEmpty() ? 0.4f : 1.0f);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void submit() {
            if (this.rec.isEmpty()) {
                Notif.toast(getContext(), "先按一个键");
                return;
            }
            int size = this.rec.size();
            int[] iArr = new int[size];
            for (int i = 0; i < size; i++) {
                iArr[i] = this.rec.get(i).intValue();
            }
            Listener listener = this.l;
            int i2 = this.mode;
            int i3 = this.trigHold;
            dismiss();
            if (listener != null) {
                listener.onKeys(iArr, this.combo, i2, i3);
            }
        }

        @Override // android.app.Dialog, android.view.Window.Callback
        public boolean dispatchKeyEvent(KeyEvent keyEvent) {
            if (keyEvent.getAction() != 0 || keyEvent.getRepeatCount() != 0) {
                return true;
            }
            MapService.noteKeyDevice(keyEvent);
            int keyCode = keyEvent.getKeyCode();
            if (keyCode == 4 || keyCode == 111) {
                dismiss();
                return true;
            }
            if (!this.rec.contains(Integer.valueOf(keyCode))) {
                this.rec.add(Integer.valueOf(keyCode));
                refresh();
            }
            return true;
        }

        @Override // android.app.Dialog
        public void onBackPressed() {
            dismiss();
        }
    }
}
