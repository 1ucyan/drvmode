package com.haval.modebar;

import android.os.Handler;

import java.util.function.Consumer;

/**
 * What the adaptive cruise control is doing, from the car's state number, and the speed it holds.
 *
 * The car does not tell the set speed, so it is worked out: the cruise takes the speed shown on the dashboard
 * when it is switched on, but at least 30, and each press of "+" or "−" goes to the next multiple of 5. On
 * the drive of 24.12.2026 this agreed with the speed really held; it has not been compared with the dashboard.
 */
final class Cruise {
    /** Codes of the steering wheel buttons "+" and "−". */
    static final int PLUS = 4000;
    static final int MINUS = 4001;
    /** The dashboard shows more than the car's speed value by this much. */
    private static final float DASHBOARD = 1.064f;
    private static final int SLOWEST = 30;
    private static final int STEP = 5;
    /** In town each touch of the brake makes the cruise unavailable for a moment; the sign does not blink with it. */
    static final long HIDE_MS = 2000;

    /** What to show. */
    enum Look { NOTHING, READY, HOLDS, GAS }

    interface Car {
        /** The car's speed value at this moment, NaN if there is none. */
        void readSpeed(Consumer<Float> callback);
    }

    private final Car car;
    private final Handler handler;
    private final Runnable onChange;
    private final Runnable hide = this::hide;
    /** "1" not possible, "2" ready, "3" holds the speed, "5" the driver goes faster; null: not known. */
    private String code;
    private Look look = Look.NOTHING;
    /** km/h as on the dashboard, 0 when not known. */
    private int speed;
    /** Tells an answer about the speed for this switching on from a late one for an earlier. */
    private int turn;

    Cruise(Car car, Handler handler, Runnable onChange) {
        this.car = car;
        this.handler = handler;
        this.onChange = onChange;
    }

    void close() {
        handler.removeCallbacks(hide);
    }

    Look look() {
        return look;
    }

    int speed() {
        return speed;
    }

    String code() {
        return code;
    }

    /** null when the link to the car is gone. */
    void onState(String value) {
        String before = code;
        code = value;
        boolean active = isActive(value);
        if (active && !isActive(before)) {
            speed = 0;
            int now = ++turn;
            // First seen when already working, as after a restart of the app: the set speed is anybody's guess.
            if (before != null) {
                car.readSpeed(measured -> {
                    if (now == turn && isActive(code) && !measured.isNaN()) {
                        speed = Math.max(SLOWEST, Math.round(measured * DASHBOARD));
                        DiagLog.add("Круиз включён, датчик " + measured + ", показываю " + speed);
                        onChange.run();
                    }
                });
            }
        } else if (!active && isActive(before)) {
            DiagLog.add("Круиз выключен (" + value + "), была заданная " + speed);
            speed = 0;
            turn++;
        }
        handler.removeCallbacks(hide);
        if (active) {
            look = "3".equals(value) ? Look.HOLDS : Look.GAS;
        } else if ("2".equals(value)) {
            look = Look.READY;
        } else if ("1".equals(value) && look != Look.NOTHING) {
            look = Look.READY;
            handler.postDelayed(hide, HIDE_MS);
        } else {
            look = Look.NOTHING;
        }
        onChange.run();
    }

    void onWheel(int button, int action) {
        if (button != PLUS && button != MINUS) {
            return;
        }
        if (action == WheelKey.DOWN && isActive(code) && speed > 0) {
            speed = Math.max(SLOWEST, next(speed, button == PLUS));
            onChange.run();
        }
        if (isActive(code)) {
            DiagLog.add("Круиз, кнопка " + (button == PLUS ? "+" : "−") + ", событие " + action
                    + ", показываю " + speed);
        }
    }

    private static int next(int speed, boolean up) {
        return up ? (speed / STEP + 1) * STEP : (speed - 1) / STEP * STEP;
    }

    private static boolean isActive(String code) {
        return "3".equals(code) || "5".equals(code);
    }

    private void hide() {
        look = Look.NOTHING;
        onChange.run();
    }
}
