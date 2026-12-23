package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * The window with the buttons of the car's seat memory. They are bright while the seat may be moved,
 * that is in P; whether the car stands is asked again at the very tap (see Vehicle.recallSeat).
 */
final class SeatButtons {
    /** How long the car has to answer that it moves the seat. */
    static final long CONFIRM_MS = 5000;

    interface Car {
        void recallSeat(SeatSlot slot, Vehicle.SetCallback callback);
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Car car;
    private final Handler handler;
    private final Runnable confirmTimeout = this::onConfirmTimeout;
    private final ButtonRow bar;
    private final BarWindow window;
    private boolean parked;
    /** The place that was tapped and is not confirmed by the car yet. */
    private SeatSlot pending;

    SeatButtons(Context context, WindowManager windows, SharedPreferences prefs, Car car, Handler handler) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        this.handler = handler;
        bar = new ButtonRow(context);
        for (SeatSlot slot : SeatSlot.values()) {
            bar.addButton(slot.title, () -> onClick(slot));
        }
        window = new BarWindow(windows, prefs, BarPrefs.SEATS, bar, "SeatBar");
        paint();
    }

    void close() {
        handler.removeCallbacks(confirmTimeout);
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

    /** The car's answer to a request to the seat memory: the request's own code, then "0". */
    void onAnswer(String code) {
        if (!"0".equals(code)) {
            DiagLog.add("Ответ памяти кресла: " + code);
        }
        if (pending != null && pending.recallCode.equals(code)) {
            finish();
        }
    }

    private void onClick(SeatSlot slot) {
        if (slot == pending) {
            return;
        }
        String title = context.getString(slot.title);
        DiagLog.add("Кресло: " + title);
        pending = slot;
        handler.removeCallbacks(confirmTimeout);
        car.recallSeat(slot, result -> {
            if (pending != slot) {
                return;
            }
            if (result == Vehicle.Result.ACCEPTED) {
                handler.postDelayed(confirmTimeout, CONFIRM_MS);
                toast(context.getString(R.string.seat_toast, title));
                return;
            }
            finish();
            toast(result == Vehicle.Result.NOT_PARKED ? context.getString(R.string.seat_not_parked)
                    : result == Vehicle.Result.NO_LINK ? context.getString(R.string.toast_no_link)
                    : context.getString(R.string.toast_refused, title));
        });
    }

    private void onConfirmTimeout() {
        if (pending != null) {
            DiagLog.add("Кресло не ответило за " + CONFIRM_MS / 1000 + " с");
            toast(context.getString(R.string.seat_no_answer, context.getString(pending.title)));
            finish();
        }
    }

    private void finish() {
        handler.removeCallbacks(confirmTimeout);
        pending = null;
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
