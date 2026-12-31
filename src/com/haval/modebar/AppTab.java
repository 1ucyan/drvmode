package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The "Приложение" tab: updates, the settings file, the reset of everything and the diagnostics screen. */
final class AppTab {
    static final String LOG_NAME = "OneTap-log.txt";

    private final Activity activity;
    private final SharedPreferences prefs;
    /** The window that asks for the storage permission; null before the first time. */
    private PermissionDialog storage;
    private final Updater updater;
    private final TextView updateState;
    private final TextView updateNotes;
    private final Button checkMain;
    private final Button checkReserve;
    /** The user asked for the update: what is found is downloaded, and then the installer opens. */
    private boolean wanted;

    AppTab(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        updater = Updater.of(activity);
        updateState = activity.findViewById(R.id.update_state);
        updateNotes = activity.findViewById(R.id.update_notes);
        checkMain = activity.findViewById(R.id.update_check_main);
        checkMain.setOnClickListener(view -> check(Updater.Source.MAIN));
        checkReserve = activity.findViewById(R.id.update_check_reserve);
        checkReserve.setOnClickListener(view -> check(Updater.Source.RESERVE));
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
        activity.findViewById(R.id.android_settings_open)
                .setOnClickListener(view -> Apps.openAndroidSettings(activity));
        activity.findViewById(R.id.diag_open).setOnClickListener(view -> showDiagnostics());
        activity.findViewById(R.id.version).setOnLongClickListener(view -> {
            showDiagnostics();
            return true;
        });
    }

    /** Called every second while the settings are open. */
    void refresh() {
        if (wanted) {
            goOn();
        }
        Updater.State state = updater.state();
        Updater.Release release = updater.release();
        String own = BuildInfo.version(activity);
        String text;
        switch (state) {
            case CHECKING:
                text = activity.getString(R.string.update_checking);
                break;
            case LATEST:
                text = activity.getString(updater.heard() == null ? R.string.update_none
                        : updater.heard() == Updater.Source.MAIN ? R.string.update_none_main
                        : R.string.update_none_reserve, own);
                break;
            case AVAILABLE:
                text = activity.getString(R.string.update_available, release.name, own);
                break;
            case DOWNLOADING:
                text = activity.getString(R.string.update_downloading, updater.percent());
                break;
            case READY:
                text = activity.getString(R.string.update_ready, release.name);
                break;
            case FAILED:
                text = activity.getString(updater.error());
                break;
            default:
                text = activity.getString(R.string.update_unknown, own);
        }
        updateState.setText(text);
        boolean busy = state == Updater.State.CHECKING || state == Updater.State.DOWNLOADING;
        checkMain.setEnabled(!busy);
        checkReserve.setEnabled(!busy);
        updateNotes.setVisibility(release == null ? View.GONE : View.VISIBLE);
        updateNotes.setText(release == null ? "" : release.notes);
    }

    private void check(Updater.Source source) {
        // A file that is here already needs no look first.
        if (updater.state() != Updater.State.READY) {
            updater.check(source);
        }
        wanted = true;
        refresh();
    }

    /** From the look to the file, from the file to the installer. */
    private void goOn() {
        switch (updater.state()) {
            case CHECKING:
            case DOWNLOADING:
                break;
            case AVAILABLE:
                updater.download();
                break;
            case READY:
                wanted = false;
                install();
                break;
            default:
                wanted = false;
        }
    }

    /** The system asks the user once more and shows the result; it restarts the app's service by itself. */
    private void install() {
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            Dialogs.show(activity, Dialogs.builder(activity, activity.getString(R.string.update_right_title))
                    .setMessage(R.string.update_right_text)
                    .setPositiveButton(R.string.update_right_open, (dialog, which) -> openInstallRight())
                    .setNegativeButton(android.R.string.cancel, null)
                    .create(), Dialogs.MEDIUM);
            return;
        }
        DiagLog.add("Обновление: открываю установщик");
        if (!start(ApkProvider.install(Intent.ACTION_INSTALL_PACKAGE))
                && !start(ApkProvider.install(Intent.ACTION_VIEW))) {
            toast(activity.getString(R.string.update_no_installer));
        }
    }

    private void openInstallRight() {
        Intent own = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + activity.getPackageName()));
        if (!start(own) && !start(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))) {
            toast(activity.getString(R.string.toast_no_settings));
        }
    }

    private boolean start(Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    void onPermissionResult(int requestCode, int[] results) {
        if (requestCode == PermissionDialog.STORAGE_REQUEST && storage != null) {
            storage.onAndroidAnswer(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED);
        }
    }

    /** Android 9 asks for the right to write to "Загрузки"; the installer may have given it already. */
    private void withStorage(Runnable action) {
        if (PermissionDialog.Right.STORAGE.isGranted(activity)) {
            action.run();
        } else {
            storage = PermissionDialog.show(activity, PermissionDialog.Right.STORAGE, action);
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
        if (!SettingsFile.saved().exists()) {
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
        text.append("OneTap ").append(BuildInfo.version(activity)).append('\n');
        ModeBarService service = ModeBarService.running();
        text.append(service == null ? activity.getString(R.string.diag_service_off) + "\n" : service.diagnostics());
        text.append("Отладка (adb): ")
                .append(Settings.Global.getInt(activity.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1
                        ? "включена" : "выключена")
                .append(", порт сейчас ").append(PermissionDialog.systemNumber("service.adb.tcp.port"))
                .append(", постоянный ").append(PermissionDialog.systemNumber("persist.adb.tcp.port")).append('\n');
        text.append("Право на запись в «Загрузки»: ")
                .append(PermissionDialog.Right.STORAGE.isGranted(activity) ? "есть" : "нет").append('\n');
        text.append("Инженерное меню: ").append(EngineerMenu.describe(activity)).append('\n');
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
