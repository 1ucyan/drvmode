package com.haval.modebar;

import android.app.Activity;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The car's automatic emergency braking. It is a setting of the car itself: nothing is kept here, nothing is sent by
 * itself and what the switch shows is the car's own word. Switching it off takes a "yes" to a question.
 */
final class BrakeSwitch {
    private final Activity activity;
    private final Switch toggle;
    private final TextView state;
    /** What the car says is being shown: not the driver's hand. */
    private boolean showing;

    BrakeSwitch(Activity activity) {
        this.activity = activity;
        toggle = activity.findViewById(R.id.brake_switch);
        state = activity.findViewById(R.id.brake_state);
        toggle.setSaveEnabled(false);
        // Not a click listener: the thumb can be dragged too.
        toggle.setOnCheckedChangeListener((view, on) -> {
            if (!showing) {
                onTurned();
            }
        });
    }

    private void onTurned() {
        ModeBarService service = ModeBarService.running();
        // The view has turned already; it goes back until the car has.
        refresh(service);
        if (service == null || !service.isLinked()) {
            Toast.makeText(activity, R.string.toast_no_link, Toast.LENGTH_LONG).show();
        } else if (service.controls().isBright(CarButton.BRAKE)) {
            Dialogs.show(activity, Dialogs.builder(activity, activity.getString(R.string.brake_ask))
                    .setMessage(R.string.brake_ask_text)
                    .setPositiveButton(R.string.brake_ask_yes, (dialog, which) -> switchOff())
                    .setNegativeButton(android.R.string.cancel, null)
                    .create(), Dialogs.MEDIUM);
        } else {
            service.controls().tap(CarButton.BRAKE, 0);
        }
    }

    /** The answer may come late: a tap would switch it on if it has gone off meanwhile. */
    private void switchOff() {
        ModeBarService service = ModeBarService.running();
        if (service != null && service.controls().isBright(CarButton.BRAKE)) {
            service.controls().tap(CarButton.BRAKE, 0);
        }
    }

    /** Called every second while the settings are open. */
    void refresh(ModeBarService service) {
        CarControls controls = service == null ? null : service.controls();
        boolean known = controls != null && CarButton.BRAKE.has(controls.value(CarButton.BRAKE));
        boolean on = known && controls.isBright(CarButton.BRAKE);
        // A switch slides at every setChecked, even to where it is.
        if (toggle.isChecked() != on) {
            showing = true;
            toggle.setChecked(on);
            showing = false;
        }
        state.setText(!known ? R.string.wiper_unknown : on ? R.string.brake_on : R.string.brake_off);
        state.setTextColor(activity.getColor(known && !on ? R.color.warning : R.color.accent));
    }
}
