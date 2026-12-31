package com.haval.modebar;

import java.util.Arrays;
import java.util.List;

/**
 * Buttons of the side menu that can be given another app. The climate area is left out: it shows the
 * temperature and is the way to the climate panel.
 */
enum MenuButton {
    APPS(R.string.menu_apps, "task", "apps", "applist", "applist_close"),
    CAR(R.string.menu_car, "carsetting", "car", "vehichel"),
    PHONE(R.string.menu_phone, "unlink", "aaCp", "AACP_AA", "AACP_CP", "AACP_SETTING"),
    NAVIGATION(R.string.menu_navigation, "navigation", "navi", "navi"),
    MUSIC(R.string.menu_music, "media", "local_music", "local_music"),
    HOME(R.string.menu_home, "home", "home", "home");

    final int title;
    final String viewId;
    /** SystemUI's own drawing of the button, see SystemIcons. */
    final String factoryIcon;
    /** Names SystemUI gives the button when it reports a tap on it. */
    private final List<String> clicks;

    MenuButton(int title, String factoryIcon, String view, String... clicks) {
        this.title = title;
        this.factoryIcon = factoryIcon;
        this.viewId = SideMenuButtons.SYSTEM_UI + ":id/" + view;
        this.clicks = Arrays.asList(clicks);
    }

    static MenuButton fromClick(String click) {
        for (MenuButton button : values()) {
            if (button.clicks.contains(click)) {
                return button;
            }
        }
        return null;
    }

    /** Preference that holds the package to start; absent means the factory action. */
    String appKey() {
        return "menu_app_" + name();
    }

    /** What a long press starts until the user chooses: this app on the button "home", nothing on the others. */
    String usualLongApp() {
        return this == HOME ? MenuButton.class.getPackage().getName() : null;
    }

    /** Preference that holds the package a long press starts; absent means the usual one, "" none. */
    String longAppKey() {
        return "menu_long_app_" + name();
    }

    /** Preference that keeps the factory drawing on a button with another app. */
    String factoryIconKey() {
        return "menu_factory_icon_" + name();
    }

    /** Preference with a SystemUI drawing for a button with another app. */
    String iconKey() {
        return "menu_icon_" + name();
    }
}
