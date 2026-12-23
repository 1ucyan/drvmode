package com.haval.modebar;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Handler;

/**
 * On a long press of the star the car opens its own settings with the choice of what the star does.
 * That cannot be refused, so while the star has an action of the user's own the window is closed as
 * soon as it shows, and the action comes after it.
 */
final class StarWindow {
    /** The car's window may open before or after our long press. */
    static final long WAIT_MS = 700;
    /** From the window's first sign to closing it: it must be the one that gets "back". */
    static final long CLOSE_MS = 150;
    static final long AFTER_MS = 300;
    private static final long GUARD_MS = 3000;
    private static final String SETTINGS = "com.gwm.settings.SETTINGS";

    interface Screen {
        /** The package whose window is active, or null. */
        String activePackage();

        void back();
    }

    private final Handler handler;
    private final Screen screen;
    private final String settings;
    private final Runnable run = this::run;
    private final Runnable close = this::closeWindow;
    private final Runnable disarm = this::disarm;
    private boolean armed;
    private boolean shown;
    private boolean held;
    private Runnable action;

    StarWindow(Context context, Handler handler, Screen screen) {
        this.handler = handler;
        this.screen = screen;
        ResolveInfo found = context.getPackageManager().resolveActivity(new Intent(SETTINGS), 0);
        settings = found == null ? null : found.activityInfo.packageName;
    }

    /** The star went down and its long press has an action. */
    void onDown() {
        disarm();
        // Settings the user has open are left alone.
        armed = settings != null && !settings.equals(screen.activePackage());
        handler.postDelayed(disarm, WheelKey.HOLD_MS + GUARD_MS);
    }

    void onShort() {
        disarm();
    }

    void onHold(Runnable then) {
        if (!armed) {
            then.run();
            return;
        }
        held = true;
        action = then;
        if (shown) {
            handler.postDelayed(close, CLOSE_MS);
        } else {
            handler.postDelayed(run, WAIT_MS);
        }
    }

    void onWindow(String packageName) {
        if (!armed || shown || !packageName.equals(settings)) {
            return;
        }
        shown = true;
        if (held) {
            handler.removeCallbacks(run);
            handler.postDelayed(close, CLOSE_MS);
        }
    }

    private void closeWindow() {
        if (settings.equals(screen.activePackage())) {
            DiagLog.add("Окно настройки звёздочки закрыто");
            screen.back();
        } else {
            DiagLog.add("Окно настройки звёздочки не на переднем плане, не закрыто");
        }
        handler.postDelayed(run, AFTER_MS);
    }

    private void run() {
        Runnable now = action;
        action = null;
        if (shown) {
            armed = false;
        }
        if (now != null) {
            now.run();
        }
    }

    private void disarm() {
        handler.removeCallbacks(disarm);
        handler.removeCallbacks(run);
        handler.removeCallbacks(close);
        armed = false;
        shown = false;
        held = false;
        action = null;
    }
}
