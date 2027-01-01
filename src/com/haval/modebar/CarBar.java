package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.WindowManager;

import java.util.List;

/** One row of car functions on the status bar: the braking, the steering effort, the climate, the heaters, the lights or the sound. */
final class CarBar {
    private final SharedPreferences prefs;
    private final BarPrefs keys;
    private final CarControls controls;
    private final List<CarButton> buttons;
    private final ButtonRow row;
    private final BarWindow window;

    CarBar(Context context, WindowManager windows, SharedPreferences prefs, BarPrefs keys, CarControls controls) {
        this.prefs = prefs;
        this.keys = keys;
        this.controls = controls;
        buttons = CarButton.of(keys);
        row = new ButtonRow(context);
        for (CarButton button : buttons) {
            String title = context.getString(button.title);
            if (button.kind == CarButton.Kind.STEP) {
                row.addButton(new CarButtonView(context), context.getString(R.string.car_less, title),
                        () -> controls.tap(button, -1));
                CarButtonView number = new CarButtonView(context);
                number.setNumber("–");
                number.setMark(button.mark() == 0 ? null : context.getString(button.mark()));
                number.setContentDescription(title);
                row.addView(number);
                row.addButton(new CarButtonView(context), context.getString(R.string.car_more, title),
                        () -> controls.tap(button, 1));
            } else {
                row.addButton(new CarButtonView(context), title, () -> controls.touch(button, 0));
                if (button == CarButton.BRAKE) {
                    row.button(row.getChildCount() - 1).setOnLongClickListener(view -> {
                        controls.holdBrake();
                        return true;
                    });
                }
            }
        }
        window = new BarWindow(windows, prefs, keys, row, keys.name() + "Bar");
        paint();
    }

    void close() {
        window.close();
    }

    void update(BarPrefs.Layout layout, boolean hidden, int frameRight) {
        window.update(layout, i -> keys.pack(prefs).icons()[i], hidden, frameRight);
        for (int i = 0; i < row.getChildCount(); i++) {
            ((CarButtonView) row.button(i)).fitWord(layout.buttonWidth);
        }
        int cell = 0;
        for (CarButton button : buttons) {
            if (button.kind == CarButton.Kind.STEP) {
                // Their touch areas stay as wide as they were and reach over the number, which takes no touches.
                row.pull(cell, 0, layout.nearer);
                row.pull(cell + 2, layout.nearer, 0);
            }
            cell += button.icons.length;
        }
        paint();
    }

    void paint() {
        int cell = 0;
        for (CarButton button : buttons) {
            boolean bright = controls.isBright(button);
            for (int i = 0; i < button.icons.length; i++) {
                row.setBright(cell + i, bright);
            }
            CarButtonView last = (CarButtonView) row.button(cell + button.icons.length / 2);
            if (button.kind == CarButton.Kind.STEP) {
                last.setNumber(controls.text(button));
            } else if (button.kind == CarButton.Kind.LEVEL) {
                last.setLevel(controls.level(button));
            } else if (button.kind == CarButton.Kind.ROUND) {
                String word = controls.word(button);
                boolean dots = Prefs.flag(prefs, Prefs.STEER_DOTS);
                last.setLetter(dots ? null : LetterIcon.first(word));
                last.setLevel(dots ? controls.level(button) : -1);
                String title = row.getContext().getString(button.title);
                last.setContentDescription(word == null ? title : title + ": " + word);
            }
            if (button == CarButton.BRAKE) {
                boolean off = controls.isBrakeOff();
                boolean dark = Prefs.flag(prefs, keys.dark);
                row.setBright(cell, bright || off);
                row.setColour(cell, off ? row.getContext().getColor(dark ? R.color.warning_dark : R.color.warning)
                        : dark ? Color.BLACK : Color.WHITE);
            }
            cell += button.icons.length;
        }
    }
}
