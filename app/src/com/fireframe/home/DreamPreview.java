package com.fireframe.home;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;

// Settings > Background > Preview screensaver: the screensaver in a window of its own. Any key ends it.
public class DreamPreview extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(new Dream.Saver(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        HomeService.hideOverlay(); // the home screen's overlay sits above every app: step aside
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_UP) finish();
        return true;
    }
}
