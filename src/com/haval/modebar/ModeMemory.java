package com.haval.modebar;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.SystemClock;

/**
 * "Сохранять режим вождения": the car keeps the drive mode from one trip to the next.
 *
 * The car may do it by itself: its adapter knows a "drive mode memory" setting, and the switch then
 * mirrors it: the car's own value is the truth, a turn of the switch is written to the car. Where the car does not report it, the app does the work: it remembers the
 * mode the car last reported while driving and sets it again soon after the ignition comes on. What the
 * car reports in the first seconds after that is its own reset, not a choice, and is not remembered.
 */
final class ModeMemory {
    /** The car resets the mode while it starts; ours comes after that. */
    static final long RESTORE_MS = 5000;
    /** Modes reported this long after the start are the car's reset or our own restore. */
    static final long STARTUP_MS = RESTORE_MS + 3000;

    /** Who keeps the mode at the moment, for the settings screen. */
    enum Keeper { OFF, CAR, APP, NO_LINK }

    interface Car {
        boolean isLinked();

        String currentCode();

        void setMode(DriveMode mode, Vehicle.SetCallback callback);

        void set(String key, String value, Vehicle.SetCallback callback);
    }

    private final SharedPreferences prefs;
    private final Car car;
    private final Handler handler;
    private final Runnable restore = this::restore;
    /** The car's own memory setting, "0" or "1"; null while it has not reported one. */
    private String factory;
    private String factoryKey;
    /** The car turned down a change of its own setting: from then on the app does the work. */
    private boolean factoryRefused;
    private String power;
    private long startupUntil;

    ModeMemory(SharedPreferences prefs, Car car, Handler handler) {
        this.prefs = prefs;
        this.car = car;
        this.handler = handler;
    }

    Keeper keeper() {
        if (!Prefs.flag(prefs, Prefs.MODE_MEMORY)) {
            return Keeper.OFF;
        }
        if (!car.isLinked()) {
            return Keeper.NO_LINK;
        }
        return factory != null ? Keeper.CAR : Keeper.APP;
    }

    String factoryValue() {
        return factory;
    }

    String power() {
        return power;
    }

    void close() {
        handler.removeCallbacks(restore);
    }

    /** The first link after the head unit starts counts as a start of the car too. */
    void onLinkChanged(boolean linked, boolean first) {
        if (linked && first) {
            onStart("связь с машиной после запуска ГУ");
        }
    }

    void onValue(String key, String value) {
        if (Vehicle.KEY_POWER.equals(key)) {
            boolean wasOff = power == null || "0".equals(power) || "1".equals(power);
            power = value;
            if (wasOff && ("2".equals(value) || "3".equals(value))) {
                onStart("зажигание включено (" + value + ")");
            }
        } else if (Vehicle.KEY_MODE_MEMORY.equals(key) || Vehicle.KEY_MODE_MEMORY_OTHER.equals(key)) {
            if (!factoryRefused && ("0".equals(value) || "1".equals(value))) {
                factory = value;
                factoryKey = key;
                DiagLog.add("Заводская память режима: " + value + " (" + key + ")");
                boolean on = "1".equals(value);
                if (Prefs.flag(prefs, Prefs.MODE_MEMORY) != on) {
                    prefs.edit().putBoolean(Prefs.MODE_MEMORY, on).apply();
                }
            }
        } else if (Vehicle.KEY_DRIVE_MODE.equals(key)) {
            onMode(value);
        }
    }

    /** The switch in the settings was turned. */
    void onSwitch() {
        boolean on = Prefs.flag(prefs, Prefs.MODE_MEMORY);
        if (on) {
            String code = car.currentCode();
            if (DriveMode.fromCode(code) != null) {
                prefs.edit().putString(Prefs.LAST_MODE, code).apply();
            }
        }
        if (factory != null && !factory.equals(on ? "1" : "0")) {
            String key = factoryKey;
            car.set(key, on ? "1" : "0", result -> {
                if (result == Vehicle.Result.ACCEPTED) {
                    factory = on ? "1" : "0";
                } else {
                    // The car keeps its own setting to itself: the app does the work then.
                    DiagLog.add("Машина не дала изменить свою память режима, режим будет возвращать приложение");
                    factory = null;
                    factoryRefused = true;
                }
            });
        }
    }

    private void onMode(String code) {
        DriveMode mode = DriveMode.fromCode(code);
        if (mode == null || SystemClock.uptimeMillis() < startupUntil) {
            return;
        }
        if (Prefs.flag(prefs, Prefs.MODE_MEMORY)) {
            prefs.edit().putString(Prefs.LAST_MODE, code).apply();
        }
    }

    private void onStart(String why) {
        startupUntil = SystemClock.uptimeMillis() + STARTUP_MS;
        handler.removeCallbacks(restore);
        if (Prefs.flag(prefs, Prefs.MODE_MEMORY)) {
            DiagLog.add("Запуск: " + why);
            handler.postDelayed(restore, RESTORE_MS);
        }
    }

    private void restore() {
        if (keeper() != Keeper.APP) {
            return;
        }
        DriveMode wanted = DriveMode.fromCode(prefs.getString(Prefs.LAST_MODE, null));
        String code = car.currentCode();
        if (wanted == null || wanted.code.equals(code)) {
            return;
        }
        DiagLog.add("Память режима: было " + code + ", ставлю " + wanted);
        car.setMode(wanted, result -> DiagLog.add("Память режима: " + wanted + " — " + result));
    }
}
