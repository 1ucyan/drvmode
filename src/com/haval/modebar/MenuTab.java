package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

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
        AppPicker.onText(activity.findViewById(R.id.apps_search), apps::setQuery);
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
        AppPicker.load(activity, false, loaded -> {
            apps.setApps(loaded);
            activity.findViewById(R.id.apps_loading).setVisibility(View.GONE);
        });

        factory = activity.findViewById(R.id.menu_factory);
        factory.setOnClickListener(view -> {
            for (MenuButton button : MenuButton.values()) {
                reset(button);
            }
        });
        ViewGroup rows = activity.findViewById(R.id.menu_buttons);
        for (MenuButton button : MenuButton.values()) {
            View row = activity.getLayoutInflater().inflate(R.layout.menu_button_row, rows, false);
            ((TextView) row.findViewById(R.id.button_name)).setText(button.title);
            row.findViewById(R.id.cell_app).setOnClickListener(view -> pickApp(button, false));
            row.findViewById(R.id.cell_long).setOnClickListener(view -> pickApp(button, true));
            row.findViewById(R.id.button_pick_icon).setOnClickListener(view -> pickIcon(button));
            View reset = row.findViewById(R.id.button_reset);
            reset.setContentDescription(activity.getString(R.string.button_reset, activity.getString(button.title)));
            reset.setOnClickListener(view -> reset(button));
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
        PermissionDialog.show(activity, PermissionDialog.Right.SETTINGS, () -> {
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

    /** The button does and shows what the factory made it to. */
    private void reset(MenuButton button) {
        SharedPreferences.Editor editor = prefs.edit()
                .remove(button.appKey())
                .remove(button.factoryIconKey())
                .remove(button.iconKey());
        Prefs.putMenuLongApp(editor, button, null);
        editor.apply();
        showApp(button);
        updateFactory();
    }

    private void showApp(MenuButton button) {
        View row = buttonRows.get(button);
        String app = Prefs.menuApp(prefs, button);
        String held = Prefs.menuLongApp(prefs, button);
        showCell(row, R.id.button_app_icon, R.id.button_app, app, R.string.menu_factory);
        showCell(row, R.id.button_long_icon, R.id.button_long, held, R.string.menu_long_clear);
        ((ImageView) row.findViewById(R.id.button_icon)).setImageDrawable(app == null
                ? SystemIcons.get(activity, button.factoryIcon) : shownIcon(button, app));
        // The factory drawing changes only together with the app.
        View icon = row.findViewById(R.id.button_pick_icon);
        icon.setEnabled(app != null);
        icon.setContentDescription(activity.getString(R.string.icon_picker_title, activity.getString(button.title)));
        row.findViewById(R.id.button_icon_more).setVisibility(app == null ? View.GONE : View.VISIBLE);
        row.findViewById(R.id.button_reset).setVisibility(
                app == null && held == null ? View.INVISIBLE : View.VISIBLE);
    }

    private void showCell(View row, int iconId, int textId, String app, int none) {
        Drawable picture = app == null ? null : Apps.icon(activity, app);
        ImageView icon = row.findViewById(iconId);
        icon.setImageDrawable(picture);
        icon.setVisibility(picture == null ? View.GONE : View.VISIBLE);
        TextView text = row.findViewById(textId);
        text.setText(app == null ? activity.getString(none) : Apps.label(activity, app));
        text.setTextColor(activity.getColor(app == null ? R.color.text_dim : R.color.text));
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

    /** The app's own icon, the factory one of the button or any drawing of the side menu. */
    private void pickIcon(MenuButton button) {
        float density = activity.getResources().getDisplayMetrics().density;
        GridLayout grid = new GridLayout(activity);
        grid.setColumnCount(4);
        int side = Math.round(20 * density);
        grid.setPadding(side, 0, side, 0);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(grid);
        AlertDialog dialog = Dialogs.builder(activity,
                        activity.getString(R.string.icon_picker_title, activity.getString(button.title)))
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        String app = Prefs.menuApp(prefs, button);
        String current = Prefs.hasFactoryIcon(prefs, button) ? null : Prefs.menuIcon(prefs, button);
        grid.addView(iconChoice(Apps.icon(activity, app), activity.getString(R.string.icon_app),
                current == null && !Prefs.hasFactoryIcon(prefs, button), () -> {
                    chooseIcon(button, false, null);
                    dialog.dismiss();
                }));
        grid.addView(iconChoice(SystemIcons.get(activity, button.factoryIcon),
                activity.getString(R.string.menu_factory_icon), Prefs.hasFactoryIcon(prefs, button), () -> {
                    chooseIcon(button, true, null);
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
                        chooseIcon(button, false, name);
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
        Dialogs.show(activity, dialog, Dialogs.ICONS);
    }

    private View iconChoice(Drawable icon, String title, boolean chosen, Runnable onClick) {
        float density = activity.getResources().getDisplayMetrics().density;
        TextView choice = new TextView(activity);
        int size = Math.round(84 * density);
        if (icon != null) {
            // A copy: the table behind the window may be showing the same drawing in another size.
            if (icon.getConstantState() != null) {
                icon = icon.getConstantState().newDrawable(activity.getResources());
            }
            icon.setBounds(0, 0, size, size);
        }
        choice.setCompoundDrawablesRelative(null, icon, null, null);
        choice.setText(title);
        choice.setGravity(Gravity.CENTER);
        choice.setTextColor(activity.getColor(R.color.text));
        choice.setTextSize(14);
        int pad = Math.round(8 * density);
        choice.setPadding(pad, pad, pad, pad);
        choice.setBackgroundResource(R.drawable.choice);
        choice.setSelected(chosen);
        choice.setOnClickListener(view -> onClick.run());
        GridLayout.LayoutParams cell = new GridLayout.LayoutParams();
        cell.width = Math.round(150 * density);
        cell.setMargins(pad / 2, pad / 2, pad / 2, pad / 2);
        choice.setLayoutParams(cell);
        return choice;
    }

    /** The app's own icon when both are absent. */
    private void chooseIcon(MenuButton button, boolean factoryIcon, String name) {
        SharedPreferences.Editor editor = prefs.edit().putBoolean(button.factoryIconKey(), factoryIcon);
        if (name == null) {
            editor.remove(button.iconKey());
        } else {
            editor.putString(button.iconKey(), name);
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
        AppPicker.onText(view.findViewById(R.id.picker_search), choice::setQuery);
        AppPicker.load(activity, true, choice::setApps);

        String name = activity.getString(button.title);
        AlertDialog dialog = Dialogs.builder(activity,
                        activity.getString(held ? R.string.long_picker_title : R.string.picker_title, name))
                .setView(view)
                .setNeutralButton(held ? R.string.menu_long_clear : R.string.menu_factory,
                        (d, which) -> assign(button, null, held))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        list.setOnItemClickListener((parent, row, position, id) -> {
            assign(button, choice.getItem(position).packageName, held);
            dialog.dismiss();
        });
        Dialogs.show(activity, dialog, Dialogs.MEDIUM);
    }

    private void assign(MenuButton button, String packageName, boolean held) {
        SharedPreferences.Editor editor = prefs.edit();
        if (held) {
            Prefs.putMenuLongApp(editor, button, packageName);
        } else {
            editor.putString(button.appKey(), packageName);
        }
        editor.apply();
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
            AppPicker.onText(view.findViewById(R.id.picker_search), choice::setQuery);
            AppPicker.load(activity, true, choice::setApps);
            list.setOnItemClickListener((parent, row, position, id) -> {
                String app = choice.getItem(position).packageName;
                if (!chosen.remove(app)) {
                    chosen.add(app);
                }
                prefs.edit().putStringSet(key, new TreeSet<>(chosen)).apply();
                choice.notifyDataSetChanged();
                show.run();
            });
            Dialogs.show(activity, Dialogs.builder(activity, activity.getString(title))
                    .setView(view)
                    .setPositiveButton(android.R.string.ok, null)
                    .create(), Dialogs.MEDIUM);
        });
    }
}
