package com.keyflow;

import android.content.Intent;
import android.os.Bundle;

/* loaded from: classes.dex */
public class AppKeysActivity extends ZoomActivity {
    private AppKeysPane pane;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        Ui.applyTheme(this);
        Nav.enter(this);
        super.onCreate(bundle);
        Ui.sysBars(this);
        this.pane = new AppKeysPane(this, getIntent().getStringExtra("pkg"), new Runnable() { // from class: com.keyflow.AppKeysActivity.1
            @Override // java.lang.Runnable
            public void run() {
                AppKeysActivity.this.finish();
            }
        });
        setContentView(this.pane.getView());
    }

    @Override // com.keyflow.ZoomActivity, android.app.Activity
    protected void onResume() {
        super.onResume();
        if (this.pane != null) {
            this.pane.refresh();
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (this.pane != null) {
            this.pane.refresh();
        }
    }
}
