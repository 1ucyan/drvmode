package com.haval.modebar;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.SystemClock;

/**
 * "Сохранять выбранный вручную режим усилия руля". The car changes the steering effort together with the drive mode
 * (sport to sport, eco to light) and when it starts; this sets the driver's choice again after that.
 *
 * A choice is a tap on our button or one on the car's own screen. The car does not say who changed the value, but its
 * own change comes with a change of the drive mode, from 0.1 to 0.9 s before the car reports the new mode. So a change
 * that no new mode follows is taken for a choice.
 */
final class SteerKeeper {
    /** From the new drive mode to our command: the car is still at its own changes. */
    static final long SETTLE_MS = 700;
    /** A change this long without a new drive mode is the driver's. */
    static final long CHOICE_MS = 2000;
    /** After a new mode the car may still change the effort for this long. */
    private static final long MODE_MS = 3000;
    /** As in ModeMemory: the car sets its own values while it starts. */
    static final long START_MS = 5000;
    private static final long STARTUP_MS = START_MS + 3000;
    /** The commands in a row, if the car goes on telling another value. */
    private static final int TRIES = 3;

    private final SharedPreferences prefs;
    private final CarControls controls;
    private final Handler handler;
    private final Runnable restore = this::restore;
    private final Runnable check = this::check;
    private final Runnable choose = this::choose;
    private String power;
    private String mode;
    /** The car tells no effort, as with the ignition off. */
    private boolean absent;
    private long restoreFrom;
    private long startupUntil;
    private long modeUntil;
    private int tries;

    SteerKeeper(SharedPreferences prefs, CarControls controls, Handler handler) {
        this.prefs = prefs;
        this.controls = controls;
        this.handler = handler;
    }

    void close() {
        handler.removeCallbacks(restore);
        handler.removeCallbacks(check);
        handler.removeCallbacks(choose);
    }

    /** The value that is kept, or null when there is none or the setting is off. */
    static String kept(SharedPreferences prefs) {
        return Prefs.flag(prefs, Prefs.STEER_KEEP) ? prefs.getString(Prefs.STEER_KEPT, null) : null;
    }

    /** The setting was turned: what is on now is kept. */
    void onSwitch() {
        close();
        if (Prefs.flag(prefs, Prefs.STEER_KEEP)) {
            keep(controls.value(CarButton.STEER), "включено сохранение");
        }
    }

    /** A tap on our button that the car has taken. */
    void onTap(String value) {
        close();
        if (Prefs.flag(prefs, Prefs.STEER_KEEP)) {
            keep(value, "кнопка");
        }
    }

    void onLink(boolean linked) {
        close();
        mode = null;
        absent = false;
        if (linked) {
            onStart();
        }
    }

    void onPower(String value) {
        boolean wasOff = "0".equals(power) || "1".equals(power);
        power = value;
        if (wasOff && ("2".equals(value) || "3".equals(value))) {
            onStart();
        }
    }

    void onMode(String value) {
        boolean first = mode == null;
        if (value == null || value.equals(mode)) {
            return;
        }
        mode = value;
        // The change of the effort just before was the car's.
        handler.removeCallbacks(choose);
        if (first) {
            // Read at the start, not changed.
            return;
        }
        long now = SystemClock.uptimeMillis();
        modeUntil = now + MODE_MS;
        tries = 0;
        restoreIn(SETTLE_MS);
    }

    /** The car's word on the effort; the controls have heard it already. */
    void onValue(String value) {
        if (!CarButton.STEER.has(value)) {
            if (CarControls.ABSENT.equals(value)) {
                close();
                absent = true;
            }
            return;
        }
        if (absent) {
            absent = false;
            onStart();
            return;
        }
        if (!Prefs.flag(prefs, Prefs.STEER_KEEP) || controls.isAsked(CarButton.STEER)) {
            return;
        }
        handler.removeCallbacks(choose);
        if (value.equals(kept(prefs))) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now < startupUntil || now < modeUntil) {
            restoreIn(SETTLE_MS);
        } else {
            handler.postDelayed(choose, CHOICE_MS);
        }
    }

    private void onStart() {
        close();
        long now = SystemClock.uptimeMillis();
        restoreFrom = now + START_MS;
        startupUntil = now + STARTUP_MS;
        tries = 0;
        restoreIn(0);
    }

    private void restoreIn(long delay) {
        handler.removeCallbacks(restore);
        handler.removeCallbacks(check);
        if (kept(prefs) != null) {
            handler.postDelayed(restore, Math.max(delay, restoreFrom - SystemClock.uptimeMillis()));
        }
    }

    private void restore() {
        String kept = kept(prefs);
        // Nothing told: the ignition is off or this car has no such setting.
        if (kept == null || tries >= TRIES || !CarButton.STEER.has(controls.told(CarButton.STEER))) {
            return;
        }
        tries++;
        DiagLog.add("Усилие руля: у машины " + controls.told(CarButton.STEER) + ", возвращаю " + kept);
        controls.restore(CarButton.STEER, kept);
        handler.postDelayed(check, CarControls.CONFIRM_MS + 500);
    }

    private void check() {
        String kept = kept(prefs);
        if (kept != null && !kept.equals(controls.told(CarButton.STEER))) {
            restore();
        }
    }

    private void choose() {
        keep(controls.told(CarButton.STEER), "экран машины");
    }

    private void keep(String value, String why) {
        if (CarButton.STEER.has(value)) {
            DiagLog.add("Усилие руля: сохраняю " + value + ", " + why);
            prefs.edit().putString(Prefs.STEER_KEPT, value).apply();
        }
    }
}
