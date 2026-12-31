package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.provider.Settings;
import android.widget.Toast;

/**
 * The app's own comfort entry.
 *
 * When the ignition goes off the seat goes to the one of the car's places 1 to 3 the user has set aside for
 * getting out (place 4 would be better, but the car does not take it with the ignition off). When it comes on the seat goes back to the driver's
 * place. The car's own comfort entry does the same with a distance nobody can set, so it is switched off for
 * as long as this one is on. The seat takes commands for a while after the ignition is off: it did 55 s later.
 *
 * These moves come without a tap, so they need P and a standing car whatever the user has chosen for the buttons.
 */
final class ComfortSeat {
    /** The ignition must stay off or on this long: a quick turn there and back moves nothing. */
    static final long SETTLE_MS = 1000;
    /** The place last chosen on the car's own screen: "4", "5" or "6". */
    static final String CAR_LAST_SLOT = "custom_car.comfort.setting.chair_mem_posn_set_swt_memory";

    /** Kept apart from the settings: this is about the seat now and does not belong in the settings file. */
    private static final String STATE = "seat";
    /** The seat was sent to the place for getting out and has to be brought back. */
    private static final String AWAY = "away";
    /** Number of the place, 1 to 3, last chosen by the driver. */
    private static final String LAST = "last";
    /** This comfort entry has taken over from the car's own one, which was on before. */
    private static final String TAKEN = "taken";
    private static final String FACTORY_WAS_ON = "factory_was_on";

    interface Car {
        void recallSeat(SeatSlot slot, boolean onlyParked, Vehicle.SetCallback callback);

        void set(String key, String value, Vehicle.SetCallback callback);
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final SharedPreferences state;
    private final Car car;
    private final Handler handler;
    private final Runnable leave = this::leave;
    private final Runnable comeBack = this::comeBack;
    /** The ignition has been on since the app started or since it last went off. */
    private boolean wasOn;
    /** The car's own comfort entry, "0" or "1"; null while it has not reported one. */
    private String factory;
    private boolean asking;

    ComfortSeat(Context context, SharedPreferences prefs, Car car, Handler handler) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        this.handler = handler;
        state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
    }

    void close() {
        handler.removeCallbacks(leave);
        handler.removeCallbacks(comeBack);
    }

    String factoryValue() {
        return factory;
    }

    boolean isAway() {
        return state.getBoolean(AWAY, false);
    }

    /** What the settings screen says about it. */
    int stateText() {
        return !Prefs.flag(prefs, Prefs.SEAT_COMFORT) ? R.string.comfort_off
                : awaySlot() == null ? R.string.comfort_choose
                : "1".equals(factory) ? R.string.comfort_factory_on
                : backSlot() == null && Prefs.number(prefs, Prefs.SEAT_BACK) != Prefs.SEAT_BACK_NONE
                ? R.string.comfort_no_back : R.string.comfort_on;
    }

    /** Switched on, and it is known where the seat should go. */
    private boolean isOn() {
        return Prefs.flag(prefs, Prefs.SEAT_COMFORT) && awaySlot() != null;
    }

    /** Where the seat goes when the ignition goes off; null while the user has not chosen. */
    SeatSlot awaySlot() {
        int chosen = Prefs.number(prefs, Prefs.SEAT_AWAY);
        return chosen >= 1 && chosen <= 3 ? SeatSlot.values()[chosen - 1] : null;
    }

    // ----- which place is the driver's -----

    /** The driver has moved the seat to a place with a button of this app. */
    void onRecalled(SeatSlot slot) {
        if (slot != SeatSlot.FOUR && slot != awaySlot()) {
            state.edit().putInt(LAST, slot.ordinal() + 1).putBoolean(AWAY, false).apply();
            handler.removeCallbacks(comeBack);
        }
    }

    /** The driver has chosen or saved a place on the car's own screen. */
    void onCarSlot() {
        SeatSlot slot = carSlot();
        if (slot != null && slot != awaySlot()) {
            state.edit().putInt(LAST, slot.ordinal() + 1).apply();
        }
    }

    private SeatSlot carSlot() {
        return SeatSlot.byCarCode(Settings.Global.getString(context.getContentResolver(), CAR_LAST_SLOT));
    }

    /** Where the seat goes when the ignition comes on; null: nowhere. */
    SeatSlot backSlot() {
        SeatSlot slot = chosenBack();
        return slot == awaySlot() ? null : slot;
    }

    private SeatSlot chosenBack() {
        int chosen = Prefs.number(prefs, Prefs.SEAT_BACK);
        if (chosen == Prefs.SEAT_BACK_NONE) {
            return null;
        }
        if (chosen >= 1 && chosen <= 3) {
            return SeatSlot.values()[chosen - 1];
        }
        chosen = state.getInt(LAST, 0);
        SeatSlot slot = chosen >= 1 && chosen <= 3 ? SeatSlot.values()[chosen - 1] : null;
        // The last place may have been made the one for getting out since.
        return slot == null || slot == awaySlot() ? carSlot() : slot;
    }

    // ----- leaving and coming back -----

    void onPower(String value) {
        if ("0".equals(value)) {
            handler.removeCallbacks(comeBack);
            if (wasOn) {
                wasOn = false;
                handler.removeCallbacks(leave);
                handler.postDelayed(leave, SETTLE_MS);
            }
        } else if ("2".equals(value) || "3".equals(value)) {
            wasOn = true;
            handler.removeCallbacks(leave);
            handler.removeCallbacks(comeBack);
            // Not while the engine is being started: the battery is busy then.
            if ("2".equals(value) && isAway()) {
                handler.postDelayed(comeBack, SETTLE_MS);
            }
        }
    }

    private void leave() {
        if (!isOn()) {
            return;
        }
        if ("1".equals(factory)) {
            DiagLog.add("Своя комфортная посадка: включена заводская, кресло не трогаю");
            return;
        }
        SeatSlot slot = awaySlot();
        car.recallSeat(slot, true, result -> {
            DiagLog.add("Своя комфортная посадка, выход в " + context.getString(slot.title) + ": " + result);
            if (result == Vehicle.Result.ACCEPTED) {
                state.edit().putBoolean(AWAY, true).apply();
            }
        });
    }

    private void comeBack() {
        SeatSlot slot = backSlot();
        // One try only: later the driver may already be on the way.
        state.edit().putBoolean(AWAY, false).apply();
        if (slot == null || !isOn()) {
            return;
        }
        car.recallSeat(slot, true, result -> {
            DiagLog.add("Своя комфортная посадка, возврат в " + context.getString(slot.title) + ": " + result);
            if (result != Vehicle.Result.ACCEPTED) {
                toast(R.string.comfort_not_back);
            }
        });
    }

    // ----- the car's own comfort entry -----

    void onFactory(String value) {
        factory = value;
        if (value == null) {
            return;
        }
        DiagLog.add("Заводская комфортная посадка: " + value);
        apply();
    }

    void onLinkLost() {
        factory = null;
        wasOn = false;
        handler.removeCallbacks(leave);
        handler.removeCallbacks(comeBack);
    }

    /** Hands over between the car's comfort entry and this one when the switch has been turned. */
    void apply() {
        boolean on = isOn();
        if (factory == null || asking || on == state.getBoolean(TAKEN, false)) {
            return;
        }
        boolean factoryOn = "1".equals(factory);
        if (on && !factoryOn || !on && (factoryOn || !state.getBoolean(FACTORY_WAS_ON, false))) {
            state.edit().putBoolean(TAKEN, on).putBoolean(FACTORY_WAS_ON, false).apply();
            return;
        }
        asking = true;
        car.set(Vehicle.KEY_COMFORT, on ? "0" : "1", result -> {
            asking = false;
            // Whatever the answer, it is asked once: otherwise every change of a setting would ask again.
            state.edit().putBoolean(TAKEN, on)
                    .putBoolean(FACTORY_WAS_ON, on && result == Vehicle.Result.ACCEPTED).apply();
            if (result != Vehicle.Result.ACCEPTED) {
                toast(on ? R.string.comfort_factory_refused_off : R.string.comfort_factory_refused_on);
            }
        });
    }

    private void toast(int text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
