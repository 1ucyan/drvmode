package com.haval.modebar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Explains why a permission is needed and gets it. Android has no prompt for WRITE_SECURE_SETTINGS, only
 * "adb shell" may grant it, so the app asks the head unit's own adbd to do that. For the storage Android
 * has one, but a head unit may not show it: then the same way through adbd is offered.
 */
final class PermissionDialog {
    enum Right {
        SETTINGS(Manifest.permission.WRITE_SECURE_SETTINGS, R.string.permission_title, R.string.permission_why,
                R.string.permission_effect, R.string.permission_steps),
        STORAGE(Manifest.permission.WRITE_EXTERNAL_STORAGE, R.string.storage_title, R.string.storage_why,
                R.string.storage_effect, R.string.storage_steps);

        final String permission;
        final int title;
        final int why;
        final int effect;
        final int steps;

        Right(String permission, int title, int why, int effect, int steps) {
            this.permission = permission;
            this.title = title;
            this.why = why;
            this.effect = effect;
            this.steps = steps;
        }

        boolean isGranted(Activity activity) {
            return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }

        String command() {
            return "pm grant com.haval.modebar " + permission;
        }
    }

    static final int STORAGE_REQUEST = 7;
    private static final int USUAL_PORT = 5555;

    private final Activity activity;
    private final Right right;
    private final Runnable onGranted;
    private final AlertDialog dialog;
    private final TextView progress;
    private final Button grant;
    private volatile LocalAdb adb;
    private volatile boolean closed;
    /** Android's own prompt has been tried. */
    private boolean asked;

    static PermissionDialog show(Activity activity, Right right, Runnable onGranted) {
        return new PermissionDialog(activity, right, onGranted);
    }

    private PermissionDialog(Activity activity, Right right, Runnable onGranted) {
        this.activity = activity;
        this.right = right;
        this.onGranted = onGranted;
        View view = activity.getLayoutInflater().inflate(R.layout.permission, null);
        ((TextView) view.findViewById(R.id.permission_why)).setText(right.why);
        ((TextView) view.findViewById(R.id.permission_effect)).setText(right.effect);
        ((TextView) view.findViewById(R.id.permission_steps)).setText(right.steps);
        progress = view.findViewById(R.id.permission_progress);
        dialog = Dialogs.builder(activity, activity.getString(right.title))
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
        grant.setOnClickListener(button -> {
            if (right == Right.STORAGE && !asked) {
                askAndroid();
            } else {
                start();
            }
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(button -> {
            if (!EngineerMenu.open(activity)) {
                say(activity.getString(R.string.permission_no_engineer));
            }
        });
    }

    private void askAndroid() {
        asked = true;
        try {
            activity.requestPermissions(new String[] {right.permission}, STORAGE_REQUEST);
        } catch (RuntimeException e) {
            // This head unit has no such window at all.
            DiagLog.add("Системный запрос права не открылся: " + e);
            onAndroidAnswer(false);
        }
    }

    /** What came of Android's own prompt; without one the refusal comes at once. */
    void onAndroidAnswer(boolean granted) {
        DiagLog.add("Право на запись, системный запрос: " + (granted ? "выдано" : "не выдано"));
        if (granted) {
            finish(null);
        } else if (!closed) {
            say(activity.getString(R.string.storage_no_prompt));
            grant.setText(R.string.storage_by_adb);
        }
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
                String output = connection.shell(right.command());
                return right.isGranted(activity)
                        ? null : activity.getString(R.string.permission_refused, output);
            } catch (LocalAdb.NotAllowedException e) {
                return activity.getString(R.string.permission_not_allowed);
            } catch (IOException e) {
                // Nothing that speaks adb on this port; try the next one.
            }
        }
        return right.isGranted(activity) ? null : activity.getString(R.string.permission_no_adb);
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
            say(problem + "\n\n" + activity.getString(R.string.permission_by_hand, right.command()));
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
