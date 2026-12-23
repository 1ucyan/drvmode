package com.haval.modebar;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

/** "Кнопка Mute": what a long and a double press of the steering wheel button do. */
final class WheelTab {
    private final Activity activity;
    private final SharedPreferences prefs;

    WheelTab(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        bind(R.id.wheel_hold, R.string.wheel_hold, Prefs.WHEEL_HOLD, Prefs.WHEEL_HOLD_APP);
        bind(R.id.wheel_double, R.string.wheel_double, Prefs.WHEEL_DOUBLE, Prefs.WHEEL_DOUBLE_APP);
    }

    void refresh(ModeBarService service) {
        long last = service == null ? 0 : service.lastWheelPress();
        ((TextView) activity.findViewById(R.id.wheel_last)).setText(service == null
                ? activity.getString(R.string.wheel_no_service)
                : last == 0 ? activity.getString(R.string.wheel_never)
                : activity.getString(R.string.wheel_last,
                        DateFormat.getTimeInstance(DateFormat.MEDIUM).format(new Date(last))));
    }

    private void bind(int id, int title, String key, String appKey) {
        View row = activity.findViewById(id);
        ((TextView) row.findViewById(R.id.wheel_row_name)).setText(title);
        row.setOnClickListener(view -> pick(row, title, key, appKey));
        show(row, key, appKey);
    }

    private void show(View row, String key, String appKey) {
        WheelAction action = Prefs.wheelAction(prefs, key);
        String app = prefs.getString(appKey, null);
        ((TextView) row.findViewById(R.id.wheel_row_action)).setText(action == WheelAction.APP && app != null
                ? activity.getString(R.string.wheel_app_named, Apps.label(activity, app))
                : activity.getString(action.title));
        boolean modes = Prefs.wheelAction(prefs, Prefs.WHEEL_HOLD) == WheelAction.NEXT_MODE
                || Prefs.wheelAction(prefs, Prefs.WHEEL_DOUBLE) == WheelAction.NEXT_MODE;
        activity.findViewById(R.id.wheel_modes_card).setVisibility(modes ? View.VISIBLE : View.GONE);
    }

    private void pick(View row, int title, String key, String appKey) {
        WheelAction[] actions = WheelAction.values();
        String[] names = new String[actions.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = activity.getString(actions[i].title);
        }
        ArrayAdapter<String> rows = new ArrayAdapter<>(activity, R.layout.choice_row, android.R.id.text1, names);
        Dialogs.show(activity, Dialogs.builder(activity, activity.getString(title))
                .setSingleChoiceItems(rows, Prefs.wheelAction(prefs, key).ordinal(), (dialog, which) -> {
                    dialog.dismiss();
                    if (actions[which] == WheelAction.APP) {
                        // Nothing changes until an app is chosen.
                        MenuTab.pickOne(activity, title, app -> {
                            prefs.edit().putString(appKey, app).putString(key, WheelAction.APP.name()).apply();
                            show(row, key, appKey);
                        });
                        return;
                    }
                    prefs.edit().putString(key, actions[which].name()).apply();
                    show(row, key, appKey);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create(), Dialogs.NARROW);
    }
}
