package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Explains why WRITE_SECURE_SETTINGS is needed and gets it. Android has no prompt for this permission,
 * only "adb shell" may grant it, so the app asks the head unit's own adbd to do that.
 */
final class PermissionDialog {
    private static final String COMMAND =
            "pm grant com.haval.modebar android.permission.WRITE_SECURE_SETTINGS";
    private static final int USUAL_PORT = 5555;

    private final Activity activity;
    private final Runnable onGranted;
    private final AlertDialog dialog;
    private final TextView progress;
    private final Button grant;
    private volatile LocalAdb adb;
    private volatile boolean closed;

    static void show(Activity activity, Runnable onGranted) {
        new PermissionDialog(activity, onGranted);
    }

    private PermissionDialog(Activity activity, Runnable onGranted) {
        this.activity = activity;
        this.onGranted = onGranted;
        View view = activity.getLayoutInflater().inflate(R.layout.permission, null);
        progress = view.findViewById(R.id.permission_progress);
        dialog = Dialogs.builder(activity, activity.getString(R.string.permission_title))
                .setView(view)
                .setPositiveButton(R.string.permission_grant, null)
                .setNegativeButton(R.string.permission_cancel, null)
                .setNeutralButton(R.string.permission_engineer, null)
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            closed = true;
            disconnect();
        });
        Dialogs.show(activity, dialog, Dialogs.WIDE);
        // Set here and not in the builder, so that a tap does not close the window.
        grant = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        grant.setOnClickListener(button -> start());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(button -> {
            if (!EngineerMenu.open(activity)) {
                say(activity.getString(R.string.permission_no_engineer));
            }
        });
    }

    private void start() {
        grant.setEnabled(false);
        say(activity.getString(R.string.permission_connecting));
        new Thread(() -> {
            String problem = grant();
            activity.runOnUiThread(() -> finish(problem));
        }, "permission").start();
    }

    /** Null when the permission has been granted, otherwise what went wrong. */
    private String grant() {
        for (int port : ports()) {
            try (LocalAdb connection = new LocalAdb()) {
                adb = connection;
                if (closed) {
                    return "";
                }
                connection.connect(port, () -> activity.runOnUiThread(
                        () -> say(activity.getString(R.string.permission_question))));
                String output = connection.shell(COMMAND);
                return ServiceSwitch.isAllowed(activity)
                        ? null : activity.getString(R.string.permission_refused, output);
            } catch (LocalAdb.NotAllowedException e) {
                return activity.getString(R.string.permission_not_allowed);
            } catch (IOException e) {
                // Nothing that speaks adb on this port; try the next one.
            }
        }
        return ServiceSwitch.isAllowed(activity) ? null : activity.getString(R.string.permission_no_adb);
    }

    private static Set<Integer> ports() {
        Set<Integer> ports = new LinkedHashSet<>();
        for (String name : new String[] {"service.adb.tcp.port", "persist.adb.tcp.port"}) {
            int port = systemNumber(name);
            if (port > 0) {
                ports.add(port);
            }
        }
        ports.add(USUAL_PORT);
        return ports;
    }

    /** Zero when the property is not set or not open to apps. */
    static int systemNumber(String name) {
        try {
            return (int) Class.forName("android.os.SystemProperties")
                    .getMethod("getInt", String.class, int.class).invoke(null, name, 0);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    private void finish(String problem) {
        if (problem == null) {
            onGranted.run();
        }
        if (closed || activity.isDestroyed()) {
            return;
        }
        if (problem == null) {
            dialog.dismiss();
        } else {
            say(problem + "\n\n" + activity.getString(R.string.permission_by_hand, COMMAND));
            grant.setText(R.string.permission_retry);
            grant.setEnabled(true);
        }
    }

    private void say(String text) {
        progress.setText(text);
        progress.setVisibility(View.VISIBLE);
    }

    private void disconnect() {
        LocalAdb connection = adb;
        if (connection != null) {
            // Closing a socket counts as network use, which the main thread must not do.
            new Thread(() -> {
                try {
                    connection.close();
                } catch (IOException e) {
                    // It is going away anyway.
                }
            }, "permission-close").start();
        }
    }
}
