package com.keyflow;

import android.app.Activity;
import android.os.Bundle;

/* loaded from: classes.dex */
public class ZoomActivity extends Activity {
    private boolean zoomingOut = false;

    @Override // android.app.Activity
    protected void onStart() {
        super.onStart();
        Life.onStart(this);
    }

    @Override // android.app.Activity
    protected void onStop() {
        super.onStop();
        Life.onStop(this);
    }

    @Override // android.app.Activity
    protected void onPostCreate(Bundle bundle) {
        super.onPostCreate(bundle);
        Zoom.enter(this);
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        Zoom.maybeRestore(this);
    }

    @Override // android.app.Activity
    public void finish() {
        if (this.zoomingOut) {
            super.finish();
        } else if (!Zoom.animateOut(this)) {
            super.finish();
            Nav.exit(this);
        } else {
            this.zoomingOut = true;
        }
    }

    void doFinish() {
        super.finish();
        Nav.exit(this);
    }
}
