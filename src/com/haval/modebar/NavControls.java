package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

/**
 * The back/home buttons and the gesture handle on screen, each in its own window, both off by default.
 * The windows count x from the right edge, as the top panel's do: the side menu on the left comes and
 * goes, and with it the left edge the system counts from, but the right edge stays.
 */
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
    private final Handler main = new Handler(Looper.getMainLooper());
    private Point screen = new Point();
    private int frameRight;
    private boolean hidden;
    private boolean fullscreen;
    private String foreground;
    /** Where the bar was when the finger picked it up, from the screen's left and top edges. */
    private int dragLeft;
    private int dragTop;

    NavControls(AccessibilityService service, WindowManager windows, SharedPreferences prefs) {
        this.service = service;
        this.windows = windows;
        this.prefs = prefs;
    }

    /**
     * Lays both out again; hidden ones lose their windows, so they cannot take touches.
     *
     * @param hidden the camera or the shade is on screen
     * @param fullscreen the app on screen has hidden the status bar
     * @param foreground package of the app on screen, or null
     */
    void update(boolean hidden, boolean fullscreen, String foreground, int frameRight) {
        this.hidden = hidden;
        this.fullscreen = fullscreen;
        this.foreground = foreground;
        windows.getDefaultDisplay().getRealSize(screen);
        this.frameRight = frameRight;
        // A bar being carried keeps its place until the finger lets go; then end() lays it out.
        if (bar == null || !bar.isDragging()) {
            updateBar(!hidden && Prefs.flag(prefs, Prefs.NAV_BUTTONS)
                    && !(fullscreen && Prefs.flag(prefs, Prefs.NAV_HIDE_FULLSCREEN)));
        }
        updateStrip(!hidden && Prefs.flag(prefs, Prefs.GESTURES)
                && (foreground == null || !Prefs.gesturesHiddenIn(prefs).contains(foreground)));
    }

    void close() {
        main.removeCallbacksAndMessages(null);
        updateBar(false);
        updateStrip(false);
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

    private void updateBar(boolean show) {
        if (show) {
            if (bar == null) {
                bar = new NavBarView(service);
                bar.setOnItemClick(this::act);
                bar.setOnDrag(new BarDrag());
                barParams = ModeBarService.overlay(0, 0);
                barParams.gravity = ModeBarService.FROM_RIGHT;
                barParams.setTitle("NavButtons");
            }
            bar.set(NavDesign.byNumber(prefs.getString(Prefs.NAV_DESIGN, null)), NavItem.shown(prefs),
                    Prefs.number(prefs, Prefs.NAV_SIZE), Prefs.flag(prefs, Prefs.NAV_BASE));
            bar.setAlpha(Prefs.number(prefs, Prefs.NAV_OPACITY) / 100f);
            barParams.width = Math.max(1, bar.wantedWidth());
            barParams.height = Math.max(1, bar.wantedHeight());
            barParams.x = ModeBarService.fromRight(
                    place(screen.x, barParams.width, Prefs.number(prefs, Prefs.NAV_X)), barParams.width, frameRight);
            barParams.y = place(screen.y, barParams.height, Prefs.number(prefs, Prefs.NAV_Y));
            bar.setVisibility(bar.items().isEmpty() ? View.GONE : View.VISIBLE);
            attach(bar, barParams);
        } else if (bar != null) {
            windows.removeViewImmediate(bar);
            bar = null;
        }
    }

    private void updateStrip(boolean show) {
        if (show) {
            if (strip == null) {
                strip = new GestureStrip(service, this::act);
                stripParams = ModeBarService.overlay(0, 0);
                stripParams.gravity = ModeBarService.FROM_RIGHT;
                stripParams.setTitle("NavGestures");
            }
            strip.set(Prefs.number(prefs, Prefs.GESTURE_LENGTH), Prefs.number(prefs, Prefs.GESTURE_THICKNESS),
                    Prefs.number(prefs, Prefs.GESTURE_BOTTOM), Prefs.number(prefs, Prefs.GESTURE_ZONE),
                    Prefs.flag(prefs, Prefs.GESTURE_VISIBLE), Prefs.number(prefs, Prefs.GESTURE_OPACITY));
            stripParams.width = strip.wantedWidth();
            stripParams.height = strip.wantedHeight();
            stripParams.x = ModeBarService.fromRight(
                    place(screen.x, stripParams.width, Prefs.number(prefs, Prefs.GESTURE_X)), stripParams.width,
                    frameRight);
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

    /** The other way round, for a place the finger chose; rounded, so that place() gives it back. */
    private static int perMille(int screen, int size, int position) {
        int room = screen - size - 2 * MARGIN;
        if (room <= 0) {
            return 500;
        }
        int clamped = Math.max(0, Math.min(room, position - MARGIN));
        return (int) Math.ceil(clamped * 1000.0 / room);
    }

    private final class BarDrag implements NavBarView.Drag {
        @Override
        public void start() {
            dragLeft = frameRight - barParams.x - barParams.width;
            dragTop = barParams.y;
        }

        @Override
        public void move(float dx, float dy) {
            int left = clamp(dragLeft + Math.round(dx), screen.x - barParams.width);
            int top = clamp(dragTop + Math.round(dy), screen.y - barParams.height);
            barParams.x = ModeBarService.fromRight(left, barParams.width, frameRight);
            barParams.y = top;
            windows.updateViewLayout(bar, barParams);
        }

        @Override
        public void end() {
            int left = frameRight - barParams.x - barParams.width;
            NavBarView carried = bar;
            // Saving lays the bar out again through the service, from the numbers the sliders show.
            prefs.edit()
                    .putInt(Prefs.NAV_X, perMille(screen.x, barParams.width, left))
                    .putInt(Prefs.NAV_Y, perMille(screen.y, barParams.height, barParams.y))
                    .apply();
            // The place may not have changed, and then nothing is saved and nothing laid out; the camera
            // may have come on meanwhile, so the bar is laid out here in any case.
            main.post(() -> update(hidden, fullscreen, foreground, frameRight));
            if (carried != null) {
                carried.invalidate();
            }
        }

        private int clamp(int value, int max) {
            return Math.max(MARGIN, Math.min(Math.max(MARGIN, max - MARGIN), value));
        }
    }

    private void attach(View view, LayoutParams params) {
        if (view.getParent() == null) {
            windows.addView(view, params);
        } else {
            windows.updateViewLayout(view, params);
        }
    }
}
