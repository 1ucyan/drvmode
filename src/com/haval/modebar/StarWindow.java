package com.haval.modebar;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Handler;

/**
 * On a long press of the star the car opens its own settings with the choice of what the star does.
 * That cannot be refused, so while the star has an action of the user's own the window is closed at its
 * first sign, and the action comes after it. The system is told to open windows slowly just before that
 * and to close them at once, so that there is next to nothing to see.
 */
final class StarWindow {
    /** After most short presses are over and before the car's long press. */
    static final long SLOW_MS = 300;
    /** How long to wait for the car's window after a long press. */
    static final long WAIT_MS = 700;
    /** The window must be the active one to get "back": it is looked at again until it is. */
    static final long LOOK_MS = 30;
    private static final int LOOKS = 15;
    static final long AFTER_MS = 200;
    private static final long GUARD_MS = 3000;
    private static final String SETTINGS = "com.gwm.settings.SETTINGS";

    interface Screen {
        /** The package whose window is active, or null. */
        String activePackage();

        void back();
    }

    private final Handler handler;
    private final Screen screen;
    private final Transitions transitions;
    private final String settings;
    private final Runnable slow = this::slowDown;
    private final Runnable look = this::closeWindow;
    private final Runnable end = this::end;
    private boolean armed;
    private boolean shown;
    private int looks;
    private Runnable action;

    StarWindow(Context context, Handler handler, Screen screen) {
        this.handler = handler;
        this.screen = screen;
        transitions = new Transitions(context);
        ResolveInfo found = context.getPackageManager().resolveActivity(new Intent(SETTINGS), 0);
        settings = found == null ? null : found.activityInfo.packageName;
    }

    /** The service stops. */
    void close() {
        action = null;
        disarm();
    }

    /** The star went down and its long press has an action. */
    void onDown() {
        action = null;
        disarm();
        // Settings the user has open are left alone.
        armed = settings != null && !settings.equals(screen.activePackage());
        if (armed) {
            handler.postDelayed(slow, SLOW_MS);
            handler.postDelayed(end, WheelKey.HOLD_MS + GUARD_MS);
        }
    }

    void onShort() {
        action = null;
        disarm();
    }

    /** Comes with the car's own long press, or after WheelKey.HOLD_MS if that is sooner. */
    void onHold(Runnable then) {
        if (!armed) {
            then.run();
            return;
        }
        action = then;
        if (!shown) {
            handler.removeCallbacks(end);
            handler.postDelayed(end, WAIT_MS);
        }
    }

    void onWindow(String packageName) {
        if (armed && !shown && packageName.equals(settings)) {
            shown = true;
            looks = 0;
            handler.removeCallbacks(end);
            closeWindow();
        }
    }

    private void slowDown() {
        transitions.set(Transitions.SLOW);
    }

    private void closeWindow() {
        if (settings.equals(screen.activePackage())) {
            transitions.set(Transitions.INSTANT);
            screen.back();
            DiagLog.add("Окно настройки звёздочки закрыто");
            handler.postDelayed(end, AFTER_MS);
        } else if (++looks < LOOKS) {
            handler.postDelayed(look, LOOK_MS);
        } else {
            DiagLog.add("Окно настройки звёздочки не на переднем плане, не закрыто");
            end();
        }
    }

    /** The window is gone or has not come: now the user's action. */
    private void end() {
        Runnable now = action;
        action = null;
        disarm();
        if (now != null) {
            now.run();
        }
    }

    private void disarm() {
        handler.removeCallbacks(slow);
        handler.removeCallbacks(look);
        handler.removeCallbacks(end);
        armed = false;
        shown = false;
        transitions.restore();
    }
}
