package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Back and home of the standard Android navigation bar, done through the accessibility service.
 * Recents is left out: GWM's head unit does nothing on it (seen on the car with 2.0).
 */
enum NavItem {
    BACK(AccessibilityService.GLOBAL_ACTION_BACK, R.string.nav_back),
    HOME(AccessibilityService.GLOBAL_ACTION_HOME, R.string.nav_home);

    final int action;
    final int title;

    NavItem(int action, int title) {
        this.action = action;
        this.title = title;
    }

    String shownKey() {
        return "nav_show_" + name();
    }

    /** All of them, in the order the user put them; names saved by older versions are skipped. */
    static List<NavItem> order(SharedPreferences prefs) {
        List<NavItem> order = new ArrayList<>();
        String saved = prefs.getString(Prefs.NAV_ORDER, "");
        for (String name : saved.split(",")) {
            for (NavItem item : values()) {
                if (item.name().equals(name) && !order.contains(item)) {
                    order.add(item);
                }
            }
        }
        for (NavItem item : values()) {
            if (!order.contains(item)) {
                order.add(item);
            }
        }
        return order;
    }

    static void saveOrder(SharedPreferences prefs, List<NavItem> order) {
        StringBuilder value = new StringBuilder();
        for (NavItem item : order) {
            value.append(value.length() == 0 ? "" : ",").append(item.name());
        }
        prefs.edit().putString(Prefs.NAV_ORDER, value.toString()).apply();
    }

    /** The ones to show, in order. */
    static List<NavItem> shown(SharedPreferences prefs) {
        List<NavItem> shown = new ArrayList<>();
        for (NavItem item : order(prefs)) {
            if (Prefs.flag(prefs, item.shownKey())) {
                shown.add(item);
            }
        }
        return shown;
    }
}
