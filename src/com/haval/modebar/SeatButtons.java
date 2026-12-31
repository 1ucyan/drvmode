package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * The window with the buttons of the car's seat memory. They are bright while the seat may be moved:
 * in P or, if the user has allowed more, in any gear; the speed is asked at the very tap (see
 * Vehicle.recallSeat).
 * After that the seat is the car's business: nothing is waited for.
 */
final class SeatButtons {
    interface Car {
        void recallSeat(SeatSlot slot, boolean onlyParked, Vehicle.SetCallback callback);

        /** The seat has been sent to a place by a button. */
        void onSeatRecalled(SeatSlot slot);

        void saveSeatFour();
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Car car;
    private final ButtonRow bar;
    private final BarWindow window;
    private String gear;
    private Toast toast;

    SeatButtons(Context context, WindowManager windows, SharedPreferences prefs, Car car) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        bar = new ButtonRow(context);
        for (SeatSlot slot : SeatSlot.values()) {
            bar.addButton(slot.title, () -> recall(slot));
        }
        // As on the car's own screen: a tap moves the seat, a long press saves its place.
        bar.button(SeatSlot.FOUR.ordinal()).setOnLongClickListener(view -> {
            car.saveSeatFour();
            return true;
        });
        window = new BarWindow(windows, prefs, BarPrefs.SEATS, bar, "SeatBar");
        paint();
    }

    void close() {
        window.close();
    }

    void update(BarPrefs.Layout layout, boolean hidden, int frameRight) {
        window.update(layout, i -> BarPrefs.SEATS.pack(prefs).icons()[i], hidden, frameRight);
        paint();
    }

    /** The gear the car reported, or null when the link is gone. */
    void onGear(String gear) {
        this.gear = gear;
        paint();
    }

    void recall(SeatSlot slot) {
        String title = context.getString(slot.title);
        DiagLog.add("Кресло: " + title);
        if (slot == SeatSlot.FOUR) {
            // Else people tap again: nothing is to be seen until the seat moves.
            toast(context.getString(R.string.seat_four_wait));
        }
        car.recallSeat(slot, Prefs.flag(prefs, Prefs.SEAT_ONLY_PARKED), result -> {
            if (result == Vehicle.Result.ACCEPTED) {
                car.onSeatRecalled(slot);
            } else {
                toast(result == Vehicle.Result.NOT_PARKED ? context.getString(R.string.seat_not_parked)
                        : result == Vehicle.Result.IGNITION_OFF ? context.getString(R.string.seat_four_ignition)
                        : result == Vehicle.Result.TOO_FAST ? context.getString(R.string.seat_too_fast)
                        : result == Vehicle.Result.NO_LINK ? context.getString(R.string.toast_no_link)
                        : context.getString(R.string.toast_refused, title));
            }
        });
    }

    /** The seat may be moved now, as far as the gear goes. */
    boolean isReady() {
        return Prefs.flag(prefs, Prefs.SEAT_ONLY_PARKED) ? Vehicle.GEAR_PARK.equals(gear) : gear != null;
    }

    private void paint() {
        for (SeatSlot slot : SeatSlot.values()) {
            bar.setBright(slot.ordinal(), isReady());
        }
    }

    private void toast(String text) {
        // The word that the seat will move must not hold up the word that it will not.
        if (toast != null) {
            toast.cancel();
        }
        toast = Toast.makeText(context, text, Toast.LENGTH_LONG);
        toast.show();
    }
}
