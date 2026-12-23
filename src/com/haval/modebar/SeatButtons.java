package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * The window with the buttons of the car's seat memory. They are bright while the seat may be moved,
 * that is in P; whether the car stands is asked again at the very tap (see Vehicle.recallSeat).
 * After that the seat is the car's business: nothing is waited for.
 */
final class SeatButtons {
    interface Car {
        void recallSeat(SeatSlot slot, Vehicle.SetCallback callback);
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Car car;
    private final ButtonRow bar;
    private final BarWindow window;
    private boolean parked;

    SeatButtons(Context context, WindowManager windows, SharedPreferences prefs, Car car) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        bar = new ButtonRow(context);
        for (SeatSlot slot : SeatSlot.values()) {
            bar.addButton(slot.title, () -> onClick(slot));
        }
        window = new BarWindow(windows, prefs, BarPrefs.SEATS, bar, "SeatBar");
        paint();
    }

    void close() {
        window.close();
    }

    void update(BarPrefs.Layout layout, boolean hidden, int frameRight) {
        IconPack pack = BarPrefs.SEATS.pack(prefs);
        window.update(layout, i -> pack.icon(SeatSlot.values()[i]), hidden, frameRight);
    }

    /** The gear the car reported, or null when the link is gone. */
    void onGear(String gear) {
        parked = Vehicle.GEAR_PARK.equals(gear);
        paint();
    }

    private void onClick(SeatSlot slot) {
        String title = context.getString(slot.title);
        DiagLog.add("Кресло: " + title);
        car.recallSeat(slot, result -> {
            if (result != Vehicle.Result.ACCEPTED) {
                toast(result == Vehicle.Result.NOT_PARKED ? context.getString(R.string.seat_not_parked)
                        : result == Vehicle.Result.NO_LINK ? context.getString(R.string.toast_no_link)
                        : context.getString(R.string.toast_refused, title));
            }
        });
    }

    private void paint() {
        for (SeatSlot slot : SeatSlot.values()) {
            bar.setBright(slot.ordinal(), parked);
        }
    }

    private void toast(String text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
