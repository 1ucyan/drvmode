package com.haval.modebar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The "Приложение" tab: the settings file, the reset of everything and the diagnostics screen. */
final class AppTab {
    static final String LOG_NAME = "DrvMode-F7-log.txt";
    private static final int STORAGE_REQUEST = 7;

    private final Activity activity;
    private final SharedPreferences prefs;
    /** What to do once the storage permission comes. */
    private Runnable afterPermission;

    AppTab(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        activity.findViewById(R.id.settings_export).setOnClickListener(view -> withStorage(this::export));
        activity.findViewById(R.id.settings_import).setOnClickListener(view -> withStorage(this::load));
        activity.findViewById(R.id.reset_all).setOnClickListener(view -> Dialogs.show(activity, Dialogs.builder(activity, activity.getString(R.string.reset_all_ask))
                .setMessage(R.string.reset_all_text)
                .setPositiveButton(R.string.reset_all_yes, (dialog, which) -> {
                    SettingsFile.resetAll(activity, prefs);
                    activity.recreate();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create(), Dialogs.MEDIUM));
        activity.findViewById(R.id.diag_open).setOnClickListener(view -> showDiagnostics());
        activity.findViewById(R.id.version).setOnLongClickListener(view -> {
            showDiagnostics();
            return true;
        });
    }

    void onPermissionResult(int requestCode, int[] results) {
        if (requestCode != STORAGE_REQUEST) {
            return;
        }
        Runnable then = afterPermission;
        afterPermission = null;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && then != null) {
            then.run();
        } else {
            toast(activity.getString(R.string.storage_denied));
        }
    }

    /** Android 9 asks for the right to write to "Загрузки"; the installer may have given it already. */
    private void withStorage(Runnable action) {
        if (activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            action.run();
        } else {
            afterPermission = action;
            activity.requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORAGE_REQUEST);
        }
    }

    private void export() {
        try {
            File file = SettingsFile.save(activity, prefs);
            DiagLog.add("Настройки сохранены в " + file);
            toast(activity.getString(R.string.settings_saved, file.getPath()));
        } catch (Exception e) {
            toast(activity.getString(R.string.settings_bad_file, e.getMessage()));
        }
    }

    private void load() {
        if (!SettingsFile.file().exists()) {
            toast(activity.getString(R.string.settings_no_file, SettingsFile.file().getPath()));
            return;
        }
        try {
            int count = SettingsFile.load(prefs);
            DiagLog.add("Настройки загружены из файла: " + count);
            toast(activity.getString(R.string.settings_loaded, count));
            activity.recreate();
        } catch (Exception e) {
            toast(activity.getString(R.string.settings_bad_file, e.getMessage()));
        }
    }

    /** Everything the app sees now, then the log, newest last. */
    static String diagnosticsText(Activity activity) {
        StringBuilder text = new StringBuilder();
        text.append("DrvMode F7 ").append(BuildInfo.version(activity)).append('\n');
        ModeBarService service = ModeBarService.running();
        text.append(service == null ? activity.getString(R.string.diag_service_off) + "\n" : service.diagnostics());
        text.append('\n').append(activity.getString(R.string.diag_log)).append(":\n");
        List<String> lines = DiagLog.lines();
        if (lines.isEmpty()) {
            text.append(activity.getString(R.string.diag_empty)).append('\n');
        }
        for (String line : lines) {
            text.append(line).append('\n');
        }
        return text.toString();
    }

    void showDiagnostics() {
        TextView text = new TextView(activity);
        text.setTextIsSelectable(true);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(13);
        text.setTextColor(activity.getColor(R.color.text));
        int pad = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        text.setPadding(pad, 0, pad, pad / 2);
        text.setText(diagnosticsText(activity));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(text);
        AlertDialog dialog = Dialogs.builder(activity, activity.getString(R.string.diag_title))
                .setView(scroll)
                .setPositiveButton(R.string.diag_save, null)
                .setNeutralButton(R.string.diag_clear, null)
                .setNegativeButton(R.string.diag_close, null)
                .create();
        dialog.setOnShowListener(shown -> {
            scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view ->
                    withStorage(() -> saveLog(text.getText().toString())));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                DiagLog.clear();
                text.setText(diagnosticsText(activity));
            });
        });
        Dialogs.show(activity, dialog, Dialogs.WIDE);
    }

    private void saveLog(String text) {
        File file = new File(SettingsFile.folder(), LOG_NAME);
        try {
            SettingsFile.folder().mkdirs();
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
            toast(activity.getString(R.string.settings_saved, file.getPath()));
        } catch (Exception e) {
            toast(activity.getString(R.string.settings_bad_file, e.getMessage()));
        }
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
