package com.dsh.keyflow;

import android.app.Activity;
import android.os.Bundle;

/** 支持「缩放」转场的二级页面基类。 */
public class ZoomActivity extends Activity {

    private boolean zoomingOut = false;

    @Override protected void onStart() {
        super.onStart();
        Life.onStart(this);
    }

    @Override protected void onStop() {
        super.onStop();
        Life.onStop(this);
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        Life.leaving(this);
    }

    @Override protected void onPostCreate(Bundle b) {
        super.onPostCreate(b);
        Zoom.enter(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Zoom.maybeRestore(this);
    }

    @Override public void finish() {
        if (zoomingOut) {
            super.finish();
            return;
        }
        if (!Zoom.animateOut(this)) {
            super.finish();
            Nav.exit(this);
            return;
        }
        zoomingOut = true;
    }

    /** 缩回动画播完后再真正关页面。 */
    void doFinish() {
        super.finish();
        Nav.exit(this);
    }
}
