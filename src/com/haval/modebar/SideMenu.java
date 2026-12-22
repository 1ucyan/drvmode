package com.haval.modebar;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Decides where the factory menu on the left is hidden and tells the system.
 *
 * For Android the menu is the navigation bar, and Android 9 hides that bar in the apps named by the
 * global setting "policy_control". The system follows the app on screen by itself; a swipe from the
 * edge still brings the menu up for a few seconds. Writing needs WRITE_SECURE_SETTINGS.
 */
final class SideMenu {
    private static final String SETTING = "policy_control";
    private static final String NAVIGATION = "immersive.navigation=";
    /**
     * Windows of apps only. With "*" the rule also covers our own overlays: the system then lays the
     * strip that measures the status bar over that bar, as if the bar were gone.
     */
    private static final String ALL = "apps";

    /** What the corner button has asked for, on top of the lists in the settings. */
    private enum Manual { NONE, HIDE, SHOW }

    private final Context context;
    private final SharedPreferences prefs;
    private Manual manual = Manual.NONE;
    private String foreground;

    SideMenu(Context context, SharedPreferences prefs) {
        this.context = context;
        this.prefs = prefs;
        if (!prefs.contains(Prefs.MENU_HIDDEN_IN)) {
            adoptExistingRule();
        }
    }

    /**
     * "Вернуть меню везде": empties both lists and takes the rule out of the system setting, so that
     * nothing is left behind if the app is removed next. Works without the service too.
     */
    static void showEverywhere(Context context, SharedPreferences prefs) {
        prefs.edit()
                .putStringSet(Prefs.MENU_HIDDEN_IN, new TreeSet<>())
                .putBoolean(Prefs.MENU_HIDDEN_EVERYWHERE, false)
                .apply();
        ModeBarService service = ModeBarService.running();
        if (service != null) {
            service.showMenuEverywhere();
        } else {
            new SideMenu(context, prefs).write(new TreeSet<>());
        }
        DiagLog.add("Боковое меню возвращено во всех приложениях");
    }

    /** The system setting as it is now, for the diagnostics screen. */
    static String setting(Context context) {
        return Settings.Global.getString(context.getContentResolver(), SETTING);
    }

    String foreground() {
        return foreground;
    }

    boolean isHidden() {
        return manual == Manual.NONE ? isHiddenBySettings() : manual == Manual.HIDE;
    }

    void toggle() {
        boolean hide = !isHidden();
        manual = Manual.NONE;
        if (isHiddenBySettings() != hide) {
            manual = hide ? Manual.HIDE : Manual.SHOW;
        }
        apply();
    }

    /** A menu shown by the button in an app from the list is hidden there again next time. */
    void onForeground(String packageName) {
        if (packageName.equals(foreground)) {
            return;
        }
        foreground = packageName;
        if (manual == Manual.SHOW) {
            manual = Manual.NONE;
            apply();
        }
    }

    void forgetButton() {
        manual = Manual.NONE;
    }

    void showEverywhere() {
        manual = Manual.NONE;
        write(new TreeSet<>());
    }

    void apply() {
        Set<String> packages = new TreeSet<>();
        if (manual == Manual.HIDE || Prefs.isMenuHiddenEverywhere(prefs)) {
            packages.add(ALL);
        } else {
            packages.addAll(Prefs.menuHiddenIn(prefs));
        }
        if (manual == Manual.SHOW) {
            if (foreground == null) {
                packages.clear();
            } else if (!packages.remove(foreground)) {
                packages.add("-" + foreground);
            }
        }
        write(packages);
    }

    /** Without the service there is no corner button, so the menu stays hidden in the listed apps only. */
    void release() {
        manual = Manual.NONE;
        write(Prefs.menuHiddenIn(prefs));
    }

    private boolean isHiddenBySettings() {
        return Prefs.isMenuHiddenEverywhere(prefs)
                || (foreground != null && Prefs.menuHiddenIn(prefs).contains(foreground));
    }

    /** Takes over the apps that were set by hand over adb before the app had a list. */
    private void adoptExistingRule() {
        Set<String> packages = new TreeSet<>();
        for (String rule : rules()) {
            if (rule.startsWith(NAVIGATION)) {
                for (String name : rule.substring(NAVIGATION.length()).split(",")) {
                    if (name.contains(".") && !name.startsWith("-")) {
                        packages.add(name.trim());
                    }
                }
            }
        }
        prefs.edit().putStringSet(Prefs.MENU_HIDDEN_IN, packages).apply();
    }

    /** Rules for the other bars stay as they are. */
    private void write(Set<String> packages) {
        if (!ServiceSwitch.isAllowed(context)) {
            return;
        }
        List<String> rules = rules();
        rules.removeIf(rule -> rule.startsWith(NAVIGATION));
        if (!packages.isEmpty()) {
            rules.add(NAVIGATION + String.join(",", packages));
        }
        ContentResolver resolver = context.getContentResolver();
        String value = String.join(":", rules);
        if (!Objects.equals(value, Objects.toString(Settings.Global.getString(resolver, SETTING), ""))) {
            Settings.Global.putString(resolver, SETTING, value);
        }
    }

    private List<String> rules() {
        String value = Settings.Global.getString(context.getContentResolver(), SETTING);
        List<String> rules = new ArrayList<>();
        for (String rule : value == null ? new String[0] : value.split(":")) {
            if (!rule.isEmpty()) {
                rules.add(rule);
            }
        }
        return rules;
    }
}
