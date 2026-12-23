package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.Toast;

import java.util.Arrays;

/**
 * The window with the six drive mode buttons on the status bar, and what a tap on one of them does:
 * the button lights at once and goes back if the car does not confirm the mode.
 */
final class ModeButtons {
    /** How long the car has to confirm a mode before the button goes back. */
    static final long CONFIRM_MS = 4000;

    /** What the buttons look like and where they stand; worked out from the settings each time. */
    static final class Layout {
        int height;
        int buttonWidth;
        int iconSize;
        int gap;
        int shown;
        int left;
    }

    interface Car {
        void setMode(DriveMode mode, Vehicle.SetCallback callback);

        String currentCode();
    }

    private final Context context;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final Car car;
    private final Handler handler;
    private final Runnable confirmTimeout = this::onConfirmTimeout;
    private final ModeBarView bar;
    private final LayoutParams barParams;
    /** The look last given to the buttons: icons and ripples are made again only when it changes. */
    private Object[] look;
    /** The mode that was tapped and is not confirmed by the car yet. */
    private DriveMode pending;
    private Toast nextToast;

    ModeButtons(Context context, WindowManager windows, SharedPreferences prefs, Car car, Handler handler) {
        this.context = context;
        this.windows = windows;
        this.prefs = prefs;
        this.car = car;
        this.handler = handler;
        bar = new ModeBarView(context, this::onModeClick);
        barParams = ModeBarService.overlay(0, 0);
        barParams.gravity = ModeBarService.FROM_RIGHT;
        barParams.setTitle("ModeBar");
        windows.addView(bar, barParams);
    }

    void close() {
        handler.removeCallbacks(confirmTimeout);
        windows.removeViewImmediate(bar);
    }

    static Layout measure(Context context, SharedPreferences prefs, int screenWidth) {
        Layout layout = new Layout();
        layout.height = Prefs.number(prefs, Prefs.HEIGHT);
        if (layout.height == 0) {
            layout.height = ModeBarService.autoHeight(context);
        }
        layout.buttonWidth = layout.height * Prefs.number(prefs, Prefs.BUTTON_WIDTH) / 100;
        layout.iconSize = layout.height * Prefs.number(prefs, Prefs.ICON_SIZE) / 100;
        layout.gap = Prefs.number(prefs, Prefs.GAP);
        for (DriveMode mode : DriveMode.values()) {
            layout.shown += Prefs.flag(prefs, mode.shownKey()) ? 1 : 0;
        }
        int width = layout.buttonWidth * layout.shown + layout.gap * Math.max(0, layout.shown - 1);
        layout.left = prefs.contains(Prefs.POSITION)
                ? Math.max(0, screenWidth - width) * Prefs.number(prefs, Prefs.POSITION) / 1000
                : ModeBarService.defaultLeft(layout.buttonWidth, ModeBarService.hasCornerButton(context, prefs));
        return layout;
    }

    void update(Layout layout, boolean hidden, int frameRight) {
        boolean dark = Prefs.flag(prefs, Prefs.DARK_ICONS);
        IconPack pack = Prefs.iconPack(prefs);
        Object[] wanted = {pack, layout.buttonWidth, layout.height, layout.iconSize, layout.gap, dark};
        if (!Arrays.equals(wanted, look)) {
            look = wanted;
            bar.setIcons(pack);
            bar.configure(layout.buttonWidth, layout.height, layout.iconSize, layout.gap, dark);
        }
        for (DriveMode mode : DriveMode.values()) {
            bar.setShown(mode, Prefs.flag(prefs, mode.shownKey()));
        }
        barParams.width = layout.buttonWidth * layout.shown + layout.gap * Math.max(0, layout.shown - 1);
        barParams.height = layout.height;
        barParams.x = ModeBarService.fromRight(layout.left, barParams.width, frameRight);
        bar.setVisibility(hidden || layout.shown == 0 ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(bar, barParams);
    }

    /** The car reported a mode, or none (null) when the link is gone. */
    void onMode(String code) {
        if (pending != null && pending.code.equals(code)) {
            pending = null;
            handler.removeCallbacks(confirmTimeout);
        }
        if (pending == null) {
            bar.setActive(DriveMode.fromCode(code));
        }
    }

    /** Turns on the mode after the current one, of those chosen for the steering wheel button. */
    void next() {
        DriveMode from = pending != null ? pending : DriveMode.fromCode(car.currentCode());
        if (car.currentCode() == null) {
            showNext(context.getString(R.string.toast_no_link));
            return;
        }
        DriveMode[] all = DriveMode.values();
        int start = from == null ? all.length - 1 : from.ordinal();
        for (int i = 1; i <= all.length; i++) {
            DriveMode mode = all[(start + i) % all.length];
            if (Prefs.flag(prefs, mode.wheelKey())) {
                showNext(context.getString(R.string.wheel_mode_toast, context.getString(mode.title)));
                if (mode != from) {
                    onModeClick(mode);
                }
                return;
            }
        }
        showNext(context.getString(R.string.wheel_no_modes));
    }

    /** The names must keep up with quick presses, so each one takes the place of the last. */
    private void showNext(String text) {
        if (nextToast != null) {
            nextToast.cancel();
        }
        nextToast = Toast.makeText(context, text, Toast.LENGTH_SHORT);
        nextToast.show();
    }

    private void onModeClick(DriveMode mode) {
        pending = mode;
        bar.setActive(mode);
        handler.removeCallbacks(confirmTimeout);
        DiagLog.add("Нажат режим " + mode);
        car.setMode(mode, result -> {
            if (pending != mode) {
                return;
            }
            if (result != Vehicle.Result.ACCEPTED) {
                pending = null;
                bar.setActive(DriveMode.fromCode(car.currentCode()));
                toast(context.getString(result == Vehicle.Result.NO_LINK
                        ? R.string.toast_no_link : R.string.toast_refused, context.getString(mode.title)));
            } else if (mode.code.equals(car.currentCode())) {
                pending = null;
            } else {
                handler.postDelayed(confirmTimeout, CONFIRM_MS);
            }
        });
    }

    private void onConfirmTimeout() {
        if (pending == null) {
            return;
        }
        String title = context.getString(pending.title);
        DiagLog.add("Машина не подтвердила режим " + pending + " за " + CONFIRM_MS / 1000 + " с");
        pending = null;
        bar.setActive(DriveMode.fromCode(car.currentCode()));
        toast(context.getString(R.string.toast_not_applied, title));
    }

    private void toast(String text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
