package com.haval.modebar;

import android.os.Handler;
import android.os.SystemClock;

/**
 * Tells a long and a double press of the steering wheel's Mute button from the adapter's key events.
 *
 * The adapter only reports the button: the car mutes the sound on its own and that cannot be stopped.
 * So a short press is left to the car. After a double press the sound is as it was before.
 */
final class WheelKey {
    static final long HOLD_MS = 1000;
    /** From the end of the first press to the start of the second. */
    static final long DOUBLE_MS = 400;

    private static final int MUTE = 1006;
    // The adapter's InputService: 0 down, 1 up, 2 long press, 3 up after a long press, 4 cancelled.
    // Its long press is not used: how long it takes is up to the car.
    private static final int DOWN = 0;
    private static final int UP = 1;
    private static final int LONG_PRESS = 2;
    private static final int LONG_UP = 3;

    interface Listener {
        void onHold();

        void onDouble();
    }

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

    WheelKey(Handler handler, Listener listener) {
        this.handler = handler;
        this.listener = listener;
    }

    /** Wall clock time of the last press, 0 if there was none. */
    long lastPress() {
        return lastPress;
    }

    /** The value looks like "[1006,0]": the button and what happened to it. */
    void onValue(String value) {
        String[] parts = value == null ? new String[0] : value.replaceAll("[\\[\\]\\s]", "").split(",");
        int action;
        try {
            if (parts.length < 2 || Integer.parseInt(parts[0]) != MUTE) {
                return;
            }
            action = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return;
        }
        DiagLog.add("Кнопка Mute: " + value);
        if (action == DOWN) {
            if (!down) {
                long now = SystemClock.uptimeMillis();
                down = true;
                held = false;
                second = shortUp != 0 && now - shortUp <= DOUBLE_MS;
                lastPress = System.currentTimeMillis();
                handler.postDelayed(hold, HOLD_MS);
            }
        } else if (action != LONG_PRESS) {
            boolean isShort = down && !held && (action == UP || action == LONG_UP);
            boolean isDouble = isShort && second;
            reset();
            if (isDouble) {
                listener.onDouble();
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
        listener.onHold();
    }
}
