package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.provider.Settings;
import android.widget.Toast;

/** Place 4 of the seat, the one of the car's I Space: its saving, and what has to be known of it after a restart. */
final class SeatFour {
    /** The seat has answered in 0.1 s. */
    static final long ANSWER_MS = 3000;

    /** Kept apart from the settings: this is about the seat now and does not belong in the settings file. */
    private static final String STATE = "seat";
    /** The start of the head unit, by its number, in which the seat was sent to place 4. */
    private static final String HELD = "held_in_boot";

    interface Car {
        void saveRest(Vehicle.SetCallback callback);
    }

    private final Context context;
    private final Car car;
    private final Handler handler;
    private final Runnable noAnswer = () -> onSaved(R.string.seat_four_no_answer);
    private boolean saving;

    SeatFour(Context context, Car car, Handler handler) {
        this.context = context;
        this.car = car;
        this.handler = handler;
    }

    void close() {
        handler.removeCallbacks(noAnswer);
    }

    /** After a restart of the head unit the car knows nothing of the rest mode any more. */
    static Vehicle.RestMemory restMemory(Context context) {
        SharedPreferences state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        int boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        return new Vehicle.RestMemory() {
            @Override
            public boolean isHeld() {
                return state.getInt(HELD, -1) == boot;
            }

            @Override
            public void setHeld(boolean held) {
                state.edit().putInt(HELD, held ? boot : -1).apply();
            }
        };
    }

    /** Writes the seat's present place over place 4. */
    void save() {
        saving = true;
        handler.removeCallbacks(noAnswer);
        car.saveRest(result -> {
            if (result == Vehicle.Result.ACCEPTED) {
                if (saving) {
                    handler.postDelayed(noAnswer, ANSWER_MS);
                }
            } else {
                onSaved(result == Vehicle.Result.NOT_PARKED ? R.string.seat_four_not_parked
                        : result == Vehicle.Result.IGNITION_OFF ? R.string.seat_four_ignition
                        : result == Vehicle.Result.NO_LINK ? R.string.toast_no_link : R.string.seat_four_failed);
            }
        });
    }

    /** The seat's word on a save: "1" done, "-1" not done, "0" nothing going on. The car's I Space saves too. */
    void onAnswer(String value) {
        if (value != null && !"0".equals(value)) {
            DiagLog.add("Положение 4, ответ кресла: " + value);
        }
        if (saving && ("1".equals(value) || "-1".equals(value))) {
            onSaved("1".equals(value) ? R.string.seat_four_saved : R.string.seat_four_failed);
        }
    }

    private void onSaved(int text) {
        saving = false;
        handler.removeCallbacks(noAnswer);
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
