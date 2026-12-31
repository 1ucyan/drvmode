package com.haval.modebar;

import android.content.Context;
import android.os.Handler;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * What the car functions on the status bar are at, and what a tap does. The new value shows at once and goes back
 * if the car does not confirm it, as with the drive modes.
 */
final class CarControls {
    /** How long the car has to confirm. It has answered in 0.1 to 0.3 s. */
    static final long CONFIRM_MS = 4000;
    /** Between two commands of one wheel; the car's own settings send one every half a second. */
    static final long SLIDE_MS = 150;
    /** What the adapter says about a thing the car does not have. */
    static final String ABSENT = "-1";
    static final String OFF = "off";

    interface Car {
        void set(String key, String value, Vehicle.SetCallback callback);
    }

    private final Context context;
    private final Car car;
    private final Handler handler;
    private final Runnable onChange;
    private final Map<String, String> values = new HashMap<>();
    /** What has been asked for and is not confirmed yet. */
    private final Map<String, Pending> pending = new HashMap<>();
    /**
     * What a ROUND was last set to. The next one is counted from here and not from the car's word: if the car obeys
     * but goes on telling the old value, every tap would send the same command.
     */
    private final Map<String, String> sent = new HashMap<>();
    /** Under a finger on a wheel: shown at once, sent every SLIDE_MS. */
    private final Map<String, String> slid = new HashMap<>();
    private Toast toast;
    private BiConsumer<CarButton, String> onTaken = (button, value) -> {};

    private static final class Pending {
        String value;
        /** Holds for the whole time of the answer, whatever the car tells meanwhile. */
        boolean round;
        /** The car has told this value since: what it tells next is a new change. */
        boolean told;
        /** Not a tap: a failure is only noted. */
        boolean quiet;
        Runnable timeout;
    }

    CarControls(Context context, Car car, Handler handler, Runnable onChange) {
        this.context = context;
        this.car = car;
        this.handler = handler;
        this.onChange = onChange;
    }

    /** Hears of every tap the car has taken. */
    void setOnTaken(BiConsumer<CarButton, String> onTaken) {
        this.onTaken = onTaken;
    }

    void close() {
        for (Pending asked : pending.values()) {
            handler.removeCallbacks(asked.timeout);
        }
        pending.clear();
        // What is still to be sent finds nothing then.
        slid.clear();
    }

    void onValue(String key, String value) {
        String before = values.put(key, value);
        Pending asked = pending.get(key);
        if (ABSENT.equals(value)) {
            // As with the ignition off: there is nothing to wait for.
            forget(key);
            sent.remove(key);
        } else if (asked == null) {
            if (!same(value, before)) {
                // Not an answer to a tap: it was changed elsewhere.
                sent.remove(key);
            }
        } else if (same(asked.value, value)) {
            asked.told = true;
            if (!asked.round) {
                forget(key);
            }
        } else if (asked.told && !same(value, before)) {
            // Taken, and then changed elsewhere.
            forget(key);
        }
        onChange.run();
    }

    /** The car changes a ROUND of its own with the drive mode: from here on its word counts again. */
    void onDriveMode() {
        sent.clear();
        onChange.run();
    }

    void onLinkLost() {
        close();
        values.clear();
        sent.clear();
        onChange.run();
    }

    /** The value to show, null while the car has told none. */
    String value(CarButton button) {
        if (button == CarButton.BRAKE) {
            // Never what is only asked for.
            return values.get(button.key);
        }
        if (slid.containsKey(button.key)) {
            return slid.get(button.key);
        }
        Pending asked = pending.get(button.key);
        return asked != null ? asked.value : sent.containsKey(button.key) ? sent.get(button.key) : values.get(button.key);
    }

    boolean isAbsent(CarButton button) {
        return ABSENT.equals(value(button));
    }

    /** The car's own last word, null if there was none. */
    String told(CarButton button) {
        return values.get(button.key);
    }

    boolean isAsked(CarButton button) {
        return pending.containsKey(button.key);
    }

    boolean isBright(CarButton button) {
        String value = value(button);
        switch (button.kind) {
            case STEP:
                return !Float.isNaN(number(value)) && !ABSENT.equals(value);
            case LEVEL:
            case ROUND:
                return level(button) > 0;
            default:
                return same(button.on, value);
        }
    }

    /** Lit dots under the button, 0 to 3. */
    int level(CarButton button) {
        if (button.kind == CarButton.Kind.ROUND) {
            int place = 0;
            for (int i = 0; i < button.round.length; i++) {
                place = same(button.round[i], value(button)) ? i + 1 : place;
            }
            return place;
        }
        float level = number(value(button));
        return level > 0 ? Math.round(level) : 0;
    }

    /** Which of its values a ROUND is at, or null. */
    String word(CarButton button) {
        int place = level(button);
        return place == 0 ? null : context.getString(button.names[place - 1]);
    }

    /** A temperature while the climate is off: the car tells 32.5 then, which means nothing. */
    boolean isOff(CarButton button) {
        return (button == CarButton.TEMP_DRIVER || button == CarButton.TEMP_PASSENGER)
                && same("0", value(CarButton.CLIMATE_POWER));
    }

    /** "21", "21.5", "off" or a dash. */
    String text(CarButton button) {
        float number = number(value(button));
        return Float.isNaN(number) || isAbsent(button) ? "–" : isOff(button) ? OFF : number == Math.rint(number) ? String.valueOf(Math.round(number))
                : String.format(Locale.ROOT, "%.1f", number);
    }

    /** The car has said that the emergency braking is off. */
    boolean isBrakeOff() {
        return CarButton.BRAKE.has(value(CarButton.BRAKE)) && !isBright(CarButton.BRAKE);
    }

    /**
     * A tap on a button or a stone. The emergency braking takes a finger held on it: always to switch it off, and to
     * switch it on unless the user wants a tap for that.
     */
    void touch(CarButton button, int direction) {
        boolean brake = button == CarButton.BRAKE && !isAbsent(button);
        if (brake && isBright(button)) {
            toast(context.getString(R.string.brake_hold));
        } else if (brake && !Prefs.flag(Prefs.of(context), Prefs.BRAKE_TAP)) {
            toast(context.getString(R.string.brake_hold_on));
        } else {
            tap(button, direction);
        }
    }

    /** A finger held on the emergency braking: the other way than the car says it is. */
    void holdBrake() {
        tap(CarButton.BRAKE, 0);
    }

    /** A tap; the direction is -1 for a minus, 1 for a plus and does not matter for the others. */
    void tap(CarButton button, int direction) {
        String now = value(button);
        String title = context.getString(button.title);
        if (ABSENT.equals(now)) {
            toast(context.getString(R.string.car_absent, title));
            return;
        }
        switch (button.kind) {
            case CHOICE:
                if (button == CarButton.AUTO && same(button.on, now)) {
                    // The climate screen never switches it off either: the car does when the air is changed by hand.
                    toast(context.getString(R.string.climate_auto_on));
                    return;
                }
                ask(button, button.on);
                break;
            case SWITCH:
                ask(button, same(button.on, now) ? button.off() : button.on);
                break;
            case LEVEL:
                int level = level(button);
                ask(button, level >= Integer.parseInt(button.on) ? "0" : String.valueOf(level + 1));
                break;
            case ROUND:
                int next = level(button) % button.round.length;
                // Before the command: a refusal takes the place of the name.
                toast(title + ": " + context.getString(button.names[next]));
                ask(button, button.round[next]);
                break;
            default:
                if (isOff(button)) {
                    // One less than 32.5 would be 32.
                    toast(context.getString(R.string.climate_is_off));
                    return;
                }
                step(button, number(now), direction);
                break;
        }
    }

    private void step(CarButton button, float now, int direction) {
        if (Float.isNaN(now)) {
            // Nothing to count from.
            toast(context.getString(R.string.toast_no_link));
            return;
        }
        float next = Math.max(end(button, 0), Math.min(end(button, 1), now + direction * button.step));
        // Past the end already, as with the climate off: a step back into the range, none further out.
        if (direction > 0 ? next > now : next < now) {
            ask(button, button.step < 1 ? String.format(Locale.ROOT, "%.1f", next) : String.valueOf(Math.round(next)));
        }
    }

    /** The least (0) or the most (1) a STEP can be: the car's own word where it gives one. */
    private float end(CarButton button, int which) {
        String range = button.rangeKey() == null ? null : values.get(button.rangeKey());
        String[] ends = range == null ? new String[0] : range.replaceAll("[\\[\\] ]", "").split(",");
        float end = ends.length == 2 ? number(ends[which]) : Float.NaN;
        boolean told = !Float.isNaN(end) && number(ends[0]) < number(ends[1]);
        return told ? end : which == 0 ? button.min : button.max;
    }

    int least(CarButton button) {
        return Math.round(end(button, 0));
    }

    int most(CarButton button) {
        return Math.round(end(button, 1));
    }

    /** What a STEP of whole numbers is at; its least while the car has told nothing. */
    int whole(CarButton button) {
        float number = number(value(button));
        return Float.isNaN(number) ? least(button) : Math.max(least(button), Math.min(most(button), Math.round(number)));
    }

    /** A wheel under a finger, or one that is still rolling. */
    void roll(CarButton button, int to) {
        if (Float.isNaN(number(value(button))) || isAbsent(button)) {
            toast(ABSENT.equals(value(button)) ? context.getString(R.string.car_absent, context.getString(button.title))
                    : context.getString(R.string.toast_no_link));
            return;
        }
        String next = String.valueOf(Math.max(least(button), Math.min(most(button), to)));
        if (same(next, value(button))) {
            return;
        }
        if (slid.put(button.key, next) == null) {
            handler.postDelayed(() -> {
                String last = slid.remove(button.key);
                if (last != null) {
                    ask(button, last);
                }
            }, SLIDE_MS);
        }
        onChange.run();
    }

    /** Sets a ROUND without a tap. */
    void restore(CarButton button, String value) {
        ask(button, value, true);
    }

    private void ask(CarButton button, String value) {
        ask(button, value, false);
    }

    private void ask(CarButton button, String value, boolean quiet) {
        forget(button.key);
        Pending asked = new Pending();
        asked.value = value;
        asked.quiet = quiet;
        asked.round = button.kind == CarButton.Kind.ROUND;
        asked.timeout = asked.round ? () -> keep(button, asked)
                : () -> giveUp(button, asked, R.string.car_not_applied);
        pending.put(button.key, asked);
        onChange.run();
        car.set(button.writeKey, value, result -> {
            if (result == Vehicle.Result.ACCEPTED && !quiet) {
                onTaken.accept(button, value);
            }
            if (pending.get(button.key) != asked) {
                return;
            }
            if (result != Vehicle.Result.ACCEPTED) {
                giveUp(button, asked, result == Vehicle.Result.NO_LINK ? R.string.toast_no_link : R.string.toast_refused);
            } else if (!asked.round && same(value, values.get(button.key))) {
                forget(button.key);
            } else {
                handler.postDelayed(asked.timeout, CONFIRM_MS);
            }
        });
    }

    /** The car has taken the command; what it tells about it may be late or never come. */
    private void keep(CarButton button, Pending asked) {
        if (pending.get(button.key) != asked) {
            return;
        }
        forget(button.key);
        sent.remove(button.key);
        if (!same(asked.value, values.get(button.key))) {
            sent.put(button.key, asked.value);
            DiagLog.add(button + " = " + asked.value + " принято, но машина сообщает " + values.get(button.key));
        }
        onChange.run();
    }

    private void giveUp(CarButton button, Pending asked, int text) {
        if (pending.get(button.key) != asked) {
            return;
        }
        DiagLog.add(button + " = " + asked.value + " не вышло, у машины " + values.get(button.key));
        forget(button.key);
        onChange.run();
        if (!asked.quiet) {
            toast(context.getString(text, context.getString(button.title)));
        }
    }

    private void forget(String key) {
        Pending asked = pending.remove(key);
        if (asked != null) {
            handler.removeCallbacks(asked.timeout);
        }
    }

    /** For the diagnostics: only what has a button. */
    String describe(CarButton button) {
        return button.key + " = " + values.get(button.key);
    }

    private static boolean same(String one, String other) {
        float a = number(one);
        return Float.isNaN(a) ? one != null && one.equals(other) : a == number(other);
    }

    private static float number(String value) {
        try {
            return value == null ? Float.NaN : Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    /** Quick taps: each word takes the place of the last. */
    void toast(String text) {
        if (toast != null) {
            toast.cancel();
        }
        toast = Toast.makeText(context, text, Toast.LENGTH_LONG);
        toast.show();
    }
}
