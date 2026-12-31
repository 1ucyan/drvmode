package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager.LayoutParams;
import android.widget.EditText;
import android.widget.ListView;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** The window with the installed apps to choose one from: over the settings, or by the service over any app. */
final class AppPicker {
    private AppPicker() {}

    static void open(Activity activity, int title, Consumer<String> then) {
        open(activity, title, Collections.emptyList(), then, 0, null);
    }

    /**
     * @param without apps that are not offered
     * @param noneText the button that takes the app away, with what it does; 0 and null for no such button
     */
    static void open(Activity activity, int title, Collection<String> without, Consumer<String> then, int noneText,
            Runnable none) {
        View view = LayoutInflater.from(activity).inflate(R.layout.app_picker, null);
        AlertDialog dialog = create(activity, view, title, without, then, noneText, none);
        Dialogs.show(activity, dialog, Dialogs.MEDIUM);
    }

    /** The same over Android Auto and CarPlay; without the search, whose keyboard would stay under them. */
    static AlertDialog openOver(Context service, int title, Collection<String> without, Consumer<String> then) {
        // Keeps the window manager of the service, which lets its windows on top.
        ContextThemeWrapper context = new ContextThemeWrapper(service, R.style.AppTheme);
        Configuration larger = new Configuration();
        larger.densityDpi = Math.round(service.getResources().getConfiguration().densityDpi
                * CarModel.current().settingsScale);
        context.applyOverrideConfiguration(larger);
        View view = LayoutInflater.from(context).inflate(R.layout.app_picker, null);
        view.findViewById(R.id.picker_search).setVisibility(View.GONE);
        AlertDialog dialog = create(context, view, title, without, then, 0, null);
        Window window = dialog.getWindow();
        window.setType(LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        LayoutParams params = window.getAttributes();
        FloatMenu.aboveCarPlay(params);
        window.setAttributes(params);
        Dialogs.show(context, dialog, Dialogs.MEDIUM);
        return dialog;
    }

    private static AlertDialog create(Context context, View view, int title, Collection<String> without,
            Consumer<String> then, int noneText, Runnable none) {
        AppListAdapter choice = new AppListAdapter(context, null);
        ListView list = view.findViewById(R.id.picker_list);
        list.setAdapter(choice);
        onText(view.findViewById(R.id.picker_search), choice::setQuery);
        AlertDialog.Builder builder = Dialogs.builder(context, context.getString(title))
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null);
        if (none != null) {
            builder.setNeutralButton(noneText, (d, which) -> none.run());
        }
        AlertDialog dialog = builder.create();
        list.setOnItemClickListener((parent, row, position, id) -> {
            dialog.dismiss();
            then.accept(choice.getItem(position).packageName);
        });
        load(context, true, apps -> {
            apps.removeIf(app -> without.contains(app.packageName));
            choice.setApps(apps);
        });
        return dialog;
    }

    static void load(Context context, boolean onlyWithScreen, Consumer<List<Apps.App>> then) {
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            List<Apps.App> loaded = Apps.load(context.getApplicationContext(), onlyWithScreen);
            main.post(() -> {
                if (!(context instanceof Activity) || !((Activity) context).isDestroyed()) {
                    then.accept(loaded);
                }
            });
        }, "apps").start();
    }

    static void onText(EditText field, Consumer<String> then) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                then.accept(text.toString());
            }
        });
    }
}
