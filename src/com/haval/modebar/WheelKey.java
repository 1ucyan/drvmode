package com.haval.modebar;

import android.os.Handler;
import android.os.SystemClock;

/**
 * Tells a long and a double press of one steering wheel button from the adapter's key events.
 *
 * The adapter only reports the buttons, the car does its own work on a short press. How Mute is kept
 * from muting on a double press is in MuteKey.
 */
final class WheelKey {
    static final long HOLD_MS = 1000;
    /** From the end of the first press to the start of the second. */
    static final long DOUBLE_MS = 400;

    // The adapter's InputService: 0 down, 1 up, 2 long press, 3 up after a long press, 4 cancelled.
    // Its long press is used for the star only: how long it takes is up to the car.
    static final int DOWN = 0;
    static final int UP = 1;
    private static final int LONG_PRESS = 2;
    private static final int LONG_UP = 3;

    interface Listener {
        void onDown(WheelButton button);

        void onHold(WheelButton button);

        void onDouble(WheelButton button);

        void onShort(WheelButton button);
    }

    private final WheelButton button;
    private final Handler handler;
    private final Listener listener;
    private final Runnable hold = this::onHoldTime;
    private boolean down;
    private boolean held;
    /** The press now going on began soon after a short one. */
    private boolean second;
    /** End of the last short press, 0 when the next press cannot be the second of a pair. */
    private long shortUp;
    private long lastPress;

    WheelKey(WheelButton button, Handler handler, Listener listener) {
        this.button = button;
        this.handler = handler;
        this.listener = listener;
    }

    /** Wall clock time of the last press, 0 if there was none. */
    long lastPress() {
        return lastPress;
    }

    /** The button and what happened to it from a value like "[1006,0]", or null. */
    static int[] parse(String value) {
        String[] parts = value == null ? new String[0] : value.replaceAll("[\\[\\]\\s]", "").split(",");
        try {
            return parts.length < 2 ? null : new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    void onAction(int action) {
        DiagLog.add("Кнопка руля " + button.name + ": " + action);
        if (action == DOWN) {
            if (!down) {
                long now = SystemClock.uptimeMillis();
                down = true;
                held = false;
                second = shortUp != 0 && now - shortUp <= DOUBLE_MS;
                lastPress = System.currentTimeMillis();
                handler.postDelayed(hold, HOLD_MS);
                listener.onDown(button);
            }
        } else if (action == LONG_PRESS) {
            // The car opens its window for the star at this moment, so the star does not wait any longer.
            if (button == WheelButton.STAR && down && !held) {
                handler.removeCallbacks(hold);
                onHoldTime();
            }
        } else {
            boolean isShort = down && !held && (action == UP || action == LONG_UP);
            boolean isDouble = isShort && second;
            reset();
            if (isShort) {
                listener.onShort(button);
            }
            if (isDouble) {
                listener.onDouble(button);
            } else if (isShort) {
                shortUp = SystemClock.uptimeMillis();
            }
        }
    }

    /** The button is up, or its release may never be reported. */
    void reset() {
        handler.removeCallbacks(hold);
        down = false;
        second = false;
        shortUp = 0;
    }

    private void onHoldTime() {
        held = true;
        listener.onHold(button);
    }
}
