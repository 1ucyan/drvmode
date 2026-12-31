package com.haval.modebar;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.SystemClock;

/**
 * Sets the driver's choice again after the car has changed it: the steering effort, if the user wants it kept
 * ("Сохранять выбранный вручную режим усилия руля"), and the wipers after the washer and the DTS sound effect, always. The car changes the
 * steering effort together with the drive mode (sport to sport, eco to light), and both when it starts.
 *
 * A choice is a tap on our button or one on the car's own screen. The car does not say who changed the value, but its
 * own change comes with a change of the drive mode, from 0.1 to 0.9 s before the car reports the new mode. So a change
 * that no new mode follows is taken for a choice.
 */
final class ChoiceKeeper {
    enum What {
        STEER(CarButton.STEER, Prefs.STEER_KEEP, Prefs.STEER_KEPT, 3000, "Усилие руля"),
        /** When the car sets its own value is not known, so more time for it. */
        WIPER(CarButton.WIPER_FAST, null, Prefs.WIPER_KEPT, 25000, "Дворники после омывателя"),
        DTS(CarButton.DTS, null, Prefs.DTS_KEPT, 25000, "DTS");

        /** Any of the buttons with its key. */
        final CarButton button;
        /** The setting that turns it on, or null when it is always on. */
        private final String flag;
        private final String kept;
        /** After START_MS: what the car changes meanwhile is no choice. */
        private final long startupMs;
        private final String title;

        What(CarButton button, String flag, String kept, long startupMs, String title) {
            this.button = button;
            this.flag = flag;
            this.kept = kept;
            this.startupMs = startupMs;
            this.title = title;
        }

        private boolean isWanted(SharedPreferences prefs) {
            return flag == null || Prefs.flag(prefs, flag);
        }

        /** The value that is kept, or null when there is none or the setting is off. */
        String kept(SharedPreferences prefs) {
            return isWanted(prefs) ? prefs.getString(kept, null) : null;
        }
    }

    /** From the new drive mode to our command: the car is still at its own changes. */
    static final long SETTLE_MS = 700;
    /** A change this long without a new drive mode is the driver's. */
    static final long CHOICE_MS = 2000;
    /** After a new mode the car may still change the effort for this long. */
    private static final long MODE_MS = 3000;
    /** As in ModeMemory: the car sets its own values while it starts. */
    static final long START_MS = 5000;
    /** The commands in a row, if the car goes on telling another value. */
    private static final int TRIES = 3;

    private final What what;
    private final SharedPreferences prefs;
    private final CarControls controls;
    private final Handler handler;
    private final Runnable restore = this::restore;
    private final Runnable check = this::check;
    private final Runnable choose = this::choose;
    private String power;
    private String mode;
    /** The car says it has no such thing, as with the ignition off. */
    private boolean absent;
    private long restoreFrom;
    private long startupUntil;
    private long modeUntil;
    private int tries;

    ChoiceKeeper(What what, SharedPreferences prefs, CarControls controls, Handler handler) {
        this.what = what;
        this.prefs = prefs;
        this.controls = controls;
        this.handler = handler;
    }

    void close() {
        handler.removeCallbacks(restore);
        handler.removeCallbacks(check);
        handler.removeCallbacks(choose);
    }

    /** The setting was turned: what is on now is kept. */
    void onSwitch() {
        close();
        if (what.isWanted(prefs)) {
            keep(controls.value(what.button), "включено сохранение");
        }
    }

    /** A tap on our button that the car has taken. */
    void onTap(String value) {
        close();
        if (what.isWanted(prefs)) {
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
        boolean wasOff = isOff();
        power = value;
        if (wasOff && ("2".equals(value) || "3".equals(value))) {
            onStart();
        } else if (isOff()) {
            // What has just changed was the car going to sleep.
            handler.removeCallbacks(choose);
        }
    }

    private boolean isOff() {
        return "0".equals(power) || "1".equals(power);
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
        if (!what.button.has(value)) {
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
        if (!what.isWanted(prefs) || controls.isAsked(what.button)) {
            return;
        }
        handler.removeCallbacks(choose);
        if (value.equals(what.kept(prefs))) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now < startupUntil || now < modeUntil) {
            restoreIn(SETTLE_MS);
        } else if (!isOff()) {
            handler.postDelayed(choose, CHOICE_MS);
        }
    }

    private void onStart() {
        close();
        long now = SystemClock.uptimeMillis();
        restoreFrom = now + START_MS;
        startupUntil = now + START_MS + what.startupMs;
        tries = 0;
        restoreIn(0);
    }

    private void restoreIn(long delay) {
        handler.removeCallbacks(restore);
        handler.removeCallbacks(check);
        if (what.kept(prefs) != null) {
            handler.postDelayed(restore, Math.max(delay, restoreFrom - SystemClock.uptimeMillis()));
        }
    }

    private void restore() {
        String kept = what.kept(prefs);
        // Nothing told: the ignition is off or this car has no such setting.
        if (kept == null || tries >= TRIES || !what.button.has(controls.told(what.button))) {
            return;
        }
        if (what.flag == null && kept.equals(controls.told(what.button))) {
            // The word on the steering effort may be an old one, this one not.
            return;
        }
        tries++;
        DiagLog.add(what.title + ": у машины " + controls.told(what.button) + ", возвращаю " + kept);
        controls.restore(what.button, kept);
        handler.postDelayed(check, CarControls.CONFIRM_MS + 500);
    }

    private void check() {
        String kept = what.kept(prefs);
        if (kept != null && !kept.equals(controls.told(what.button))) {
            restore();
        }
    }

    private void choose() {
        keep(controls.told(what.button), "экран машины");
    }

    private void keep(String value, String why) {
        if (what.button.has(value)) {
            DiagLog.add(what.title + ": сохраняю " + value + ", " + why);
            prefs.edit().putString(what.kept, value).apply();
        }
    }
}
