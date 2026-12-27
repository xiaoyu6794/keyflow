package com.keyflow;

import android.content.Intent;
import android.os.Bundle;

/**
 * 独立入口（兼容路径）：内容仍然由 {@link AppKeysPane} 提供，
 * 和 MainActivity 里的 overlay 共用同一套 UI，只是外面多了一层 Activity。
 * 主列表点击已经不走这里，走 {@link HeroOverlay}（同窗口，无窗口切换）。
 */
public class AppKeysActivity extends ZoomActivity {
    private AppKeysPane pane;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(b);
        Ui.sysBars(this);
        pane = new AppKeysPane(this, getIntent().getStringExtra("pkg"), new Runnable() {
            @Override public void run() { finish(); }
        });
        setContentView(pane.getView());
    }

    @Override protected void onResume() {
        super.onResume();
        if (pane != null) pane.refresh();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (pane != null) pane.refresh();
    }
}
