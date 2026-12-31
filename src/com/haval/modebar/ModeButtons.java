package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.List;

/**
 * The window with the drive mode buttons on the status bar, and what a tap on one of them does:
 * the button lights at once and goes back if the car does not confirm the mode.
 */
final class ModeButtons {
    /** How long the car has to confirm a mode before the button goes back. */
    static final long CONFIRM_MS = 4000;

    interface Car {
        void setMode(DriveMode mode, Vehicle.SetCallback callback);

        String currentCode();
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Car car;
    private final Handler handler;
    private final Runnable confirmTimeout = this::onConfirmTimeout;
    private final ModeBarView bar;
    private final BarWindow window;
    /** The mode that was tapped and is not confirmed by the car yet. */
    private DriveMode pending;
    private Toast nextToast;
    private Runnable onChange = () -> {};

    ModeButtons(Context context, WindowManager windows, SharedPreferences prefs, Car car, Handler handler) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        this.handler = handler;
        bar = new ModeBarView(context, this::choose);
        window = new BarWindow(windows, prefs, BarPrefs.MODES, bar, "ModeBar");
    }

    /** Called when another mode lights up. */
    void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** The mode whose button is lit: the one asked for, else the car's; null if there is none. */
    DriveMode shown() {
        return pending != null ? pending : DriveMode.fromCode(car.currentCode());
    }

    private void light(DriveMode mode) {
        bar.setActive(mode);
        onChange.run();
    }

    void close() {
        handler.removeCallbacks(confirmTimeout);
        window.close();
    }

    void update(BarPrefs.Layout layout, boolean hidden, int frameRight) {
        window.update(layout, i -> BarPrefs.MODES.pack(prefs).icons()[i], hidden, frameRight);
    }

    /** The car reported a mode, or none (null) when the link is gone. */
    void onMode(String code) {
        if (pending != null && pending.code.equals(code)) {
            pending = null;
            handler.removeCallbacks(confirmTimeout);
        }
        if (pending == null) {
            light(DriveMode.fromCode(code));
        }
    }

    /** Turns on the mode after the current one, of those chosen for the steering wheel button. */
    void next() {
        DriveMode from = pending != null ? pending : DriveMode.fromCode(car.currentCode());
        if (car.currentCode() == null) {
            showNext(context.getString(R.string.toast_no_link));
            return;
        }
        List<DriveMode> all = CarModel.current().modes;
        int start = from == null ? all.size() - 1 : all.indexOf(from);
        for (int i = 1; i <= all.size(); i++) {
            DriveMode mode = all.get((start + i) % all.size());
            if (Prefs.flag(prefs, mode.wheelKey())) {
                showNext(context.getString(R.string.wheel_mode_toast, context.getString(mode.title)));
                if (mode != from) {
                    choose(mode);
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

    void choose(DriveMode mode) {
        pending = mode;
        light(mode);
        handler.removeCallbacks(confirmTimeout);
        DiagLog.add("Нажат режим " + mode);
        car.setMode(mode, result -> {
            if (pending != mode) {
                return;
            }
            if (result != Vehicle.Result.ACCEPTED) {
                pending = null;
                light(DriveMode.fromCode(car.currentCode()));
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
        light(DriveMode.fromCode(car.currentCode()));
        toast(context.getString(R.string.toast_not_applied, title));
    }

    private void toast(String text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
