package com.haval.modebar;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** An empty screen on the way to the car's home screen, so that the app under CarPlay changes, see CarHome. */
public final class HomeActivity extends Activity {
    /** Long enough for the system to tell others about it. */
    static final long STAY_MS = 250;

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        handler.postDelayed(() -> {
            Apps.openCarHome(this);
            finish();
        }, STAY_MS);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
