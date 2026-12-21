package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

/** The three buttons and the gesture handle on screen, each in its own window, both off by default. */
final class NavControls {
    /** Gap between the buttons and the screen's edges at the extreme positions, in px. */
    private static final int MARGIN = 8;

    private final AccessibilityService service;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private NavBarView bar;
    private LayoutParams barParams;
    private GestureStrip strip;
    private LayoutParams stripParams;

    NavControls(AccessibilityService service, WindowManager windows, SharedPreferences prefs) {
        this.service = service;
        this.windows = windows;
        this.prefs = prefs;
    }

    /** Lays both out again; hidden ones lose their windows, so they cannot take touches. */
    void update(boolean hidden, int frameLeft) {
        Point screen = new Point();
        windows.getDefaultDisplay().getRealSize(screen);
        updateBar(!hidden && Prefs.flag(prefs, Prefs.NAV_BUTTONS), screen, frameLeft);
        updateStrip(!hidden && Prefs.flag(prefs, Prefs.GESTURES), screen, frameLeft);
    }

    void close() {
        updateBar(false, null, 0);
        updateStrip(false, null, 0);
    }

    NavBarView bar() {
        return bar;
    }

    GestureStrip strip() {
        return strip;
    }

    private void act(NavItem item) {
        service.performGlobalAction(item.action);
    }

    private void updateBar(boolean show, Point screen, int frameLeft) {
        if (show) {
            if (bar == null) {
                bar = new NavBarView(service);
                bar.setOnItemClick(this::act);
                barParams = ModeBarService.overlay(0, 0);
                barParams.setTitle("NavButtons");
            }
            bar.set(NavDesign.byNumber(prefs.getString(Prefs.NAV_DESIGN, null)), NavItem.shown(prefs),
                    Prefs.number(prefs, Prefs.NAV_SIZE), Prefs.flag(prefs, Prefs.NAV_BASE));
            bar.setAlpha(Prefs.number(prefs, Prefs.NAV_OPACITY) / 100f);
            barParams.width = Math.max(1, bar.wantedWidth());
            barParams.height = Math.max(1, bar.wantedHeight());
            barParams.x = place(screen.x, barParams.width, Prefs.number(prefs, Prefs.NAV_X)) - frameLeft;
            barParams.y = place(screen.y, barParams.height, Prefs.number(prefs, Prefs.NAV_Y));
            bar.setVisibility(bar.items().isEmpty() ? View.GONE : View.VISIBLE);
            attach(bar, barParams);
        } else if (bar != null) {
            windows.removeViewImmediate(bar);
            bar = null;
        }
    }

    private void updateStrip(boolean show, Point screen, int frameLeft) {
        if (show) {
            if (strip == null) {
                strip = new GestureStrip(service, this::act);
                stripParams = ModeBarService.overlay(0, 0);
                stripParams.setTitle("NavGestures");
            }
            strip.set(Prefs.number(prefs, Prefs.GESTURE_LENGTH), Prefs.number(prefs, Prefs.GESTURE_THICKNESS),
                    Prefs.number(prefs, Prefs.GESTURE_BOTTOM), Prefs.flag(prefs, Prefs.GESTURE_VISIBLE),
                    Prefs.number(prefs, Prefs.GESTURE_OPACITY));
            stripParams.width = strip.wantedWidth();
            stripParams.height = strip.wantedHeight();
            stripParams.x = place(screen.x, stripParams.width, Prefs.number(prefs, Prefs.GESTURE_X))
                    - frameLeft;
            stripParams.y = screen.y - stripParams.height;
            attach(strip, stripParams);
        } else if (strip != null) {
            windows.removeViewImmediate(strip);
            strip = null;
        }
    }

    /** Position in tenths of a percent of the free room, keeping a small gap to the edges. */
    private static int place(int screen, int size, int perMille) {
        int room = Math.max(0, screen - size - 2 * MARGIN);
        return MARGIN + room * perMille / 1000;
    }

    private void attach(View view, LayoutParams params) {
        if (view.getParent() == null) {
            windows.addView(view, params);
        } else {
            windows.updateViewLayout(view, params);
        }
    }
}
