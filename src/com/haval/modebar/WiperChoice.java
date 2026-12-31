package com.haval.modebar;

import android.app.Activity;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

/**
 * How soon the wipers start after the washer: a setting of the car itself, so nothing is kept here and the choice
 * shown is the car's own word.
 */
final class WiperChoice {
    private static final CarButton[] CHOICES = {CarButton.WIPER_FAST, CarButton.WIPER_NORMAL, CarButton.WIPER_SLOW};
    private static final int[] NAMES = {R.string.wiper_fast, R.string.wiper_normal, R.string.wiper_slow};

    private final Activity activity;
    private final RadioGroup group;
    private final TextView state;

    WiperChoice(Activity activity) {
        this.activity = activity;
        group = activity.findViewById(R.id.wiper_choice);
        state = activity.findViewById(R.id.wiper_state);
        for (int i = 0; i < CHOICES.length; i++) {
            CarButton choice = CHOICES[i];
            RadioButton button = new RadioButton(activity);
            button.setId(View.generateViewId());
            button.setSaveEnabled(false);
            button.setText(NAMES[i]);
            button.setTextColor(activity.getColor(R.color.text));
            button.setTextSize(17);
            button.setOnClickListener(view -> choose(choice));
            group.addView(button, new RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.MATCH_PARENT, 1));
        }
    }

    private void choose(CarButton choice) {
        ModeBarService service = ModeBarService.running();
        if (service == null || !service.isLinked()) {
            Toast.makeText(activity, R.string.toast_no_link, Toast.LENGTH_LONG).show();
        } else {
            service.controls().tap(choice, 1);
        }
        refresh(service);
    }

    /** Called every second while the settings are open. */
    void refresh(ModeBarService service) {
        CarControls controls = service == null ? null : service.controls();
        String told = null;
        int chosen = -1;
        for (int i = 0; controls != null && i < CHOICES.length; i++) {
            if (controls.isBright(CHOICES[i])) {
                chosen = i;
            }
            if (CHOICES[i].on.equals(controls.told(CHOICES[i]))) {
                told = activity.getString(NAMES[i]);
            }
        }
        for (int i = 0; i < CHOICES.length; i++) {
            RadioButton button = (RadioButton) group.getChildAt(i);
            if (button.isChecked() != (i == chosen)) {
                if (i == chosen) {
                    group.check(button.getId());
                } else if (chosen < 0) {
                    group.clearCheck();
                }
            }
        }
        state.setText(told == null ? activity.getString(R.string.wiper_unknown)
                : activity.getString(R.string.wiper_now, told));
    }
}
