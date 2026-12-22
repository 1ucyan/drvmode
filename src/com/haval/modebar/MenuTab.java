package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.view.Gravity;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/** The side menu tabs: where the menu is hidden and what its buttons start on a tap and a long press. */
final class MenuTab {
    private final Activity activity;
    private final SharedPreferences prefs;
    private final Set<String> hiddenIn;
    private final AppListAdapter apps;
    private final TextView summary;
    private final Button everywhere;
    private final View factory;
    private final Map<MenuButton, View> buttonRows = new EnumMap<>(MenuButton.class);

    MenuTab(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        hiddenIn = new TreeSet<>(Prefs.menuHiddenIn(prefs));
        summary = activity.findViewById(R.id.apps_summary);
        everywhere = activity.findViewById(R.id.apps_everywhere);

        apps = new AppListAdapter(activity, hiddenIn);
        ListView list = activity.findViewById(R.id.apps_list);
        list.setAdapter(apps);
        list.setOnItemClickListener((parent, view, position, id) -> toggle(apps.getItem(position)));
        onText(activity.findViewById(R.id.apps_search), apps::setQuery);
        ToggleButton system = activity.findViewById(R.id.apps_system);
        ToggleButton user = activity.findViewById(R.id.apps_user);
        system.setOnCheckedChangeListener((view, on) -> apps.setOrigin(on, user.isChecked()));
        user.setOnCheckedChangeListener((view, on) -> apps.setOrigin(system.isChecked(), on));
        everywhere.setOnClickListener(view -> {
            prefs.edit()
                    .putBoolean(Prefs.MENU_HIDDEN_EVERYWHERE, !Prefs.isMenuHiddenEverywhere(prefs))
                    .apply();
            showSummary();
        });
        activity.findViewById(R.id.apps_show_everywhere).setOnClickListener(view -> {
            SideMenu.showEverywhere(activity, prefs);
            hiddenIn.clear();
            apps.notifyDataSetChanged();
            showSummary();
            Toast.makeText(activity, R.string.apps_show_everywhere_done, Toast.LENGTH_LONG).show();
        });
        showSummary();
        load(activity, false, loaded -> {
            apps.setApps(loaded);
            activity.findViewById(R.id.apps_loading).setVisibility(View.GONE);
        });

        factory = activity.findViewById(R.id.menu_factory);
        factory.setOnClickListener(view -> {
            for (MenuButton button : MenuButton.values()) {
                prefs.edit().remove(button.longAppKey()).apply();
                assign(button, null);
                ((ToggleButton) buttonRows.get(button).findViewById(R.id.button_factory_icon))
                        .setChecked(false);
                prefs.edit().remove(button.iconKey()).apply();
                showApp(button);
            }
        });
        ViewGroup rows = activity.findViewById(R.id.menu_buttons);
        for (MenuButton button : MenuButton.values()) {
            View row = activity.getLayoutInflater().inflate(R.layout.menu_button_row, rows, false);
            row.setOnClickListener(view -> pickApp(button, false));
            ToggleButton factoryIcon = row.findViewById(R.id.button_factory_icon);
            factoryIcon.setChecked(Prefs.hasFactoryIcon(prefs, button));
            factoryIcon.setOnCheckedChangeListener((view, on) -> {
                SharedPreferences.Editor editor = prefs.edit().putBoolean(button.factoryIconKey(), on);
                if (on) {
                    editor.remove(button.iconKey());
                }
                editor.apply();
                showApp(button);
            });
            row.findViewById(R.id.button_pick_icon).setOnClickListener(view -> pickIcon(button));
            row.findViewById(R.id.button_long).setOnClickListener(view -> pickApp(button, true));
            ((TextView) row.findViewById(R.id.button_name)).setText(button.title);
            rows.addView(row);
            buttonRows.put(button, row);
            showApp(button);
        }
        updateFactory();

        // Hiding the menu is the system's work and needs the permission; replacing buttons does not.
        activity.findViewById(R.id.lock_menu_button).setOnClickListener(view -> askPermission(true));
        activity.findViewById(R.id.lock_apps).setOnClickListener(view -> askPermission(false));
        showLocks();
    }

    private void askPermission(boolean thenCornerButton) {
        PermissionDialog.show(activity, () -> {
            ServiceSwitch.start(activity);
            showLocks();
            if (thenCornerButton) {
                ((Switch) activity.findViewById(R.id.switch_menu)).setChecked(true);
            }
            Toast.makeText(activity, R.string.permission_done, Toast.LENGTH_LONG).show();
        });
    }

    /** Without the permission the cards that hide the menu are dimmed and a tap explains why. */
    private void showLocks() {
        boolean locked = !ServiceSwitch.isAllowed(activity);
        for (int[] ids : new int[][] {
                {R.id.card_menu_button, R.id.lock_menu_button, R.id.badge_menu_button},
                {R.id.card_apps, R.id.lock_apps, R.id.badge_apps}}) {
            activity.findViewById(ids[0]).setAlpha(locked ? 0.35f : 1f);
            activity.findViewById(ids[0]).setImportantForAccessibility(locked
                    ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            activity.findViewById(ids[1]).setVisibility(locked ? View.VISIBLE : View.GONE);
            activity.findViewById(ids[2]).setVisibility(locked ? View.VISIBLE : View.GONE);
        }
    }

    /** Nothing to return while every button is as the factory made it. */
    private void updateFactory() {
        boolean replaced = false;
        for (MenuButton button : MenuButton.values()) {
            replaced |= Prefs.menuApp(prefs, button) != null || Prefs.menuLongApp(prefs, button) != null;
        }
        factory.setEnabled(replaced);
        factory.setAlpha(replaced ? 1f : 0.4f);
    }

    /** Leaves only the buttons this head unit has. */
    void refresh(ModeBarService service) {
        showLocks();
        for (Map.Entry<MenuButton, View> row : buttonRows.entrySet()) {
            boolean exists = service == null || service.menuHas(row.getKey());
            row.getValue().setVisibility(exists ? View.VISIBLE : View.GONE);
        }
    }

    private void toggle(Apps.App app) {
        if (!hiddenIn.remove(app.packageName)) {
            hiddenIn.add(app.packageName);
        }
        prefs.edit().putStringSet(Prefs.MENU_HIDDEN_IN, new TreeSet<>(hiddenIn)).apply();
        apps.notifyDataSetChanged();
        showSummary();
    }

    private void showSummary() {
        boolean all = Prefs.isMenuHiddenEverywhere(prefs);
        everywhere.setText(all ? R.string.apps_only_chosen : R.string.apps_everywhere);
        summary.setText(all ? activity.getString(R.string.apps_summary_all)
                : activity.getString(R.string.apps_summary, hiddenIn.size()));
        apps.setEnabled(!all);
    }

    private void showApp(MenuButton button) {
        View row = buttonRows.get(button);
        String app = Prefs.menuApp(prefs, button);
        ((TextView) row.findViewById(R.id.button_app)).setText(
                app == null ? activity.getString(R.string.menu_factory) : Apps.label(activity, app));
        ((ImageView) row.findViewById(R.id.button_icon)).setImageDrawable(
                app == null ? null : shownIcon(button, app));
        row.findViewById(R.id.button_factory_icon).setVisibility(app == null ? View.GONE : View.VISIBLE);
        row.findViewById(R.id.button_pick_icon).setVisibility(app == null ? View.GONE : View.VISIBLE);
        String held = Prefs.menuLongApp(prefs, button);
        ((TextView) row.findViewById(R.id.button_long)).setText(held == null
                ? activity.getString(R.string.menu_long_none)
                : activity.getString(R.string.menu_long, Apps.label(activity, held)));
    }

    /** What the menu shows on the button: the factory drawing, a chosen one of the menu, or the app's. */
    private Drawable shownIcon(MenuButton button, String app) {
        Drawable drawing = null;
        if (Prefs.hasFactoryIcon(prefs, button)) {
            drawing = SystemIcons.get(activity, button.factoryIcon);
        } else if (Prefs.menuIcon(prefs, button) != null) {
            drawing = SystemIcons.get(activity, Prefs.menuIcon(prefs, button));
        }
        return drawing != null ? drawing : Apps.icon(activity, app);
    }

    /** The app's own icon or any drawing of the side menu. */
    private void pickIcon(MenuButton button) {
        float density = activity.getResources().getDisplayMetrics().density;
        GridLayout grid = new GridLayout(activity);
        grid.setColumnCount(4);
        int pad = Math.round(16 * density);
        grid.setPadding(pad, pad, pad, 0);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(grid);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.icon_picker_title, activity.getString(button.title)))
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        String app = Prefs.menuApp(prefs, button);
        String current = Prefs.hasFactoryIcon(prefs, button) ? null : Prefs.menuIcon(prefs, button);
        grid.addView(iconChoice(Apps.icon(activity, app), activity.getString(R.string.icon_app),
                current == null && !Prefs.hasFactoryIcon(prefs, button), () -> {
                    chooseIcon(button, null);
                    dialog.dismiss();
                }));
        int found = 0;
        for (int i = 0; i < SystemIcons.NAMES.length; i++) {
            String name = SystemIcons.NAMES[i];
            Drawable drawing = SystemIcons.get(activity, name);
            if (drawing == null) {
                continue;
            }
            found++;
            grid.addView(iconChoice(drawing, activity.getString(SystemIcons.TITLES[i]), name.equals(current),
                    () -> {
                        chooseIcon(button, name);
                        dialog.dismiss();
                    }));
        }
        if (found == 0) {
            TextView none = new TextView(activity);
            none.setText(R.string.icon_none);
            none.setTextColor(activity.getColor(R.color.text_dim));
            GridLayout.LayoutParams wide = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(0, 4));
            grid.addView(none, wide);
        }
        dialog.show();
    }

    private View iconChoice(Drawable icon, String title, boolean chosen, Runnable onClick) {
        float density = activity.getResources().getDisplayMetrics().density;
        TextView choice = new TextView(activity);
        int size = Math.round(84 * density);
        if (icon != null) {
            icon.setBounds(0, 0, size, size);
        }
        choice.setCompoundDrawablesRelative(null, icon, null, null);
        choice.setText(title);
        choice.setGravity(Gravity.CENTER);
        choice.setTextColor(activity.getColor(R.color.text));
        choice.setTextSize(14);
        int pad = Math.round(8 * density);
        choice.setPadding(pad, pad, pad, pad);
        choice.setBackgroundResource(R.drawable.tab);
        choice.setSelected(chosen);
        choice.setOnClickListener(view -> onClick.run());
        GridLayout.LayoutParams cell = new GridLayout.LayoutParams();
        cell.width = Math.round(150 * density);
        cell.setMargins(pad / 2, pad / 2, pad / 2, pad / 2);
        choice.setLayoutParams(cell);
        return choice;
    }

    private void chooseIcon(MenuButton button, String name) {
        SharedPreferences.Editor editor = prefs.edit();
        if (name == null) {
            editor.remove(button.iconKey());
        } else {
            editor.putString(button.iconKey(), name).putBoolean(button.factoryIconKey(), false);
            ((ToggleButton) buttonRows.get(button).findViewById(R.id.button_factory_icon)).setChecked(false);
        }
        editor.apply();
        showApp(button);
    }

    /** The app for a tap or, with held, for a long press. */
    private void pickApp(MenuButton button, boolean held) {
        View view = activity.getLayoutInflater().inflate(R.layout.app_picker, null);
        AppListAdapter choice = new AppListAdapter(activity, null);
        ListView list = view.findViewById(R.id.picker_list);
        list.setAdapter(choice);
        onText(view.findViewById(R.id.picker_search), choice::setQuery);
        load(activity, true, choice::setApps);

        String name = activity.getString(button.title);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(held ? R.string.long_picker_title : R.string.picker_title, name))
                .setView(view)
                .setNeutralButton(held ? R.string.menu_long_clear : R.string.menu_factory,
                        (d, which) -> assign(button, null, held))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        list.setOnItemClickListener((parent, row, position, id) -> {
            assign(button, choice.getItem(position).packageName, held);
            dialog.dismiss();
        });
        dialog.show();
    }

    private void assign(MenuButton button, String packageName) {
        assign(button, packageName, false);
    }

    private void assign(MenuButton button, String packageName, boolean held) {
        prefs.edit().putString(held ? button.longAppKey() : button.appKey(), packageName).apply();
        showApp(button);
        updateFactory();
    }

    /**
     * A list of apps with check boxes, for a set of packages kept under key. The button gets the count.
     */
    static void bindAppSet(Activity activity, SharedPreferences prefs, Button button, String key,
            int title, int countText, int noneText) {
        Runnable show = () -> {
            int count = prefs.getStringSet(key, java.util.Collections.emptySet()).size();
            button.setText(count == 0 ? activity.getString(noneText) : activity.getString(countText, count));
        };
        show.run();
        button.setOnClickListener(click -> {
            Set<String> chosen = new TreeSet<>(prefs.getStringSet(key, java.util.Collections.emptySet()));
            View view = activity.getLayoutInflater().inflate(R.layout.app_picker, null);
            AppListAdapter choice = new AppListAdapter(activity, chosen);
            ListView list = view.findViewById(R.id.picker_list);
            list.setAdapter(choice);
            onText(view.findViewById(R.id.picker_search), choice::setQuery);
            load(activity, true, choice::setApps);
            list.setOnItemClickListener((parent, row, position, id) -> {
                String app = choice.getItem(position).packageName;
                if (!chosen.remove(app)) {
                    chosen.add(app);
                }
                prefs.edit().putStringSet(key, new TreeSet<>(chosen)).apply();
                choice.notifyDataSetChanged();
                show.run();
            });
            new AlertDialog.Builder(activity)
                    .setTitle(title)
                    .setView(view)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        });
    }

    private static void load(Activity activity, boolean onlyWithScreen, Consumer<List<Apps.App>> then) {
        new Thread(() -> {
            List<Apps.App> loaded = Apps.load(activity.getApplicationContext(), onlyWithScreen);
            activity.runOnUiThread(() -> {
                if (!activity.isDestroyed()) {
                    then.accept(loaded);
                }
            });
        }, "apps").start();
    }

    private static void onText(EditText field, Consumer<String> then) {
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
