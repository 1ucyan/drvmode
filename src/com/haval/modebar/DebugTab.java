package com.haval.modebar;

import android.app.Activity;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

/**
 * "Отладка": one button that does what "settings --user 0 put global adb_wifi_enabled 1" does over adb. The app
 * writes the setting itself, by the right it has for the side menu, so debugging need not be on for that.
 *
 * Nothing in the firmware read so far looks at this setting (it came with Android 11); the engineering menu opens a
 * port instead. So the section also shows what really came of it.
 */
final class DebugTab {
    static final String KEY = "adb_wifi_enabled";

    private final Activity activity;
    private final TextView state;

    DebugTab(Activity activity) {
        this.activity = activity;
        state = activity.findViewById(R.id.debug_state);
        activity.findViewById(R.id.debug_enable).setOnClickListener(view -> {
            if (ServiceSwitch.isAllowed(activity)) {
                enable();
            } else {
                PermissionDialog.show(activity, PermissionDialog.Right.SETTINGS, () -> {
                    ServiceSwitch.start(activity);
                    enable();
                });
            }
        });
    }

    /** Called every second while the settings are open. */
    void refresh() {
        String value = Settings.Global.getString(activity.getContentResolver(), KEY);
        boolean adb = Settings.Global.getInt(activity.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
        int port = PermissionDialog.systemNumber("service.adb.tcp.port");
        state.setText(activity.getString(R.string.debug_state,
                value == null ? activity.getString(R.string.debug_not_set) : value,
                activity.getString(adb ? R.string.debug_on : R.string.debug_off),
                port > 0 ? String.valueOf(port) : activity.getString(R.string.debug_no_port)));
    }

    private void enable() {
        boolean written;
        try {
            written = Settings.Global.putString(activity.getContentResolver(), KEY, "1")
                    && "1".equals(Settings.Global.getString(activity.getContentResolver(), KEY));
        } catch (SecurityException e) {
            DiagLog.add("Отладка: " + e);
            written = false;
        }
        DiagLog.add("Отладка: " + KEY + " = 1 " + (written ? "записано" : "не записано"));
        Toast.makeText(activity, written ? R.string.debug_written : R.string.debug_failed, Toast.LENGTH_LONG).show();
        refresh();
    }
}
