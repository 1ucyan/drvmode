package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.Set;

/** What the settings screen stores and the panel reads. */
final class Prefs {
    static final String VISIBLE = "visible";
    static final String HIDE_FULLSCREEN = "hide_fullscreen";
    static final String HIDE_CAMERA = "hide_camera";
    /** The button in the top left corner that hides the side menu. */
    static final String MENU_BUTTON = "menu_button";
    /** Packages in which the side menu is hidden. */
    static final String MENU_HIDDEN_IN = "menu_hidden_in";
    static final String MENU_HIDDEN_EVERYWHERE = "menu_hidden_everywhere";
    /** Number of the set of mode icons. */
    static final String ICON_PACK = "icon_pack";
    static final String DARK_ICONS = "dark_icons";
    /** Thousandths of the free width, from the left edge; absent means next to the corner button. */
    static final String POSITION = "position";
    /** Pixels added between the buttons. */
    static final String GAP = "gap";
    /** Percent of the panel height. */
    static final String BUTTON_WIDTH = "button_width";
    /** Percent of the panel height. */
    static final String ICON_SIZE = "icon_size";
    /** Pixels; 0 means "as high as the status bar". */
    static final String HEIGHT = "height";

    /** Before the names above, for the buttons of the seat memory. */
    static final String SEAT_PREFIX = "seat_";
    /** The seat moves only in P while the car stands; on by default. Off: the head unit's own rule. */
    static final String SEAT_ONLY_PARKED = "seat_only_parked";

    /** The cruise control right of the buttons on the status bar; on by default. */
    static final String CRUISE_SHOW = "cruise_show";

    /** The three navigation buttons on screen; off by default. */
    static final String NAV_BUTTONS = "nav_buttons";
    /** Number of the set of navigation buttons. */
    static final String NAV_DESIGN = "nav_design";
    /** Names of NavItem, comma separated. */
    static final String NAV_ORDER = "nav_order";
    static final String NAV_BASE = "nav_base";
    /** Percent of the set's own size. */
    static final String NAV_SIZE = "nav_size";
    /** Thousandths of the free width and height. */
    static final String NAV_X = "nav_x";
    static final String NAV_Y = "nav_y";
    static final String NAV_OPACITY = "nav_opacity";
    /** The gesture handle at the bottom; off by default. */
    static final String GESTURES = "gestures";
    static final String GESTURE_VISIBLE = "gesture_visible";
    /** Pixels. */
    static final String GESTURE_LENGTH = "gesture_length";
    static final String GESTURE_THICKNESS = "gesture_thickness";
    static final String GESTURE_BOTTOM = "gesture_bottom";
    /** Thousandths of the free width. */
    static final String GESTURE_X = "gesture_x";
    static final String GESTURE_OPACITY = "gesture_opacity";

    /** "Сохранять режим вождения"; off by default. */
    static final String MODE_MEMORY = "mode_memory";
    /** Code of the mode the car last reported while driving, for the mode memory. */
    static final String LAST_MODE = "last_mode";
    /** "Сохранять выбранный вручную режим усилия руля"; off by default. */
    static final String STEER_KEEP = "steer_keep";
    /** The value of CarButton.STEER that is kept. */
    static final String STEER_KEPT = "steer_kept";
    /** The back/home buttons go away where the status bar does; off by default. */
    static final String NAV_HIDE_FULLSCREEN = "nav_hide_fullscreen";
    /** Pixels of the gesture handle's touch area above the line. */
    static final String GESTURE_ZONE = "gesture_zone";
    /** Packages in which the gesture handle is not there. */
    static final String GESTURES_HIDDEN_IN = "gestures_hidden_in";

    /**
     * Names of WheelAction for a long and a double press of the steering wheel's Mute button; absent means
     * nothing. Those of the other buttons are in WheelButton.
     */
    static final String WHEEL_HOLD = "wheel_hold";
    static final String WHEEL_DOUBLE = "wheel_double";
    /** Packages for WheelAction.APP. */
    static final String WHEEL_HOLD_APP = "wheel_hold_app";
    static final String WHEEL_DOUBLE_APP = "wheel_double_app";

    /** The look for a new version every three hours; on by default. */
    static final String UPDATE_CHECK = "update_check";

    private Prefs() {}

    static SharedPreferences of(Context context) {
        return context.getSharedPreferences("bar", Context.MODE_PRIVATE);
    }

    static boolean flag(SharedPreferences prefs, String key) {
        boolean off = key.endsWith(DARK_ICONS) || MENU_BUTTON.equals(key)
                || (SEAT_PREFIX + VISIBLE).equals(key) || key.startsWith(CarButton.SHOWN)
                || NAV_BUTTONS.equals(key) || GESTURES.equals(key)
                || MODE_MEMORY.equals(key) || STEER_KEEP.equals(key) || NAV_HIDE_FULLSCREEN.equals(key)
                // The slippery road modes come into the wheel button's round only when asked for.
                || DriveMode.SNOW.wheelKey().equals(key) || DriveMode.SAND.wheelKey().equals(key)
                || DriveMode.OFF_ROAD.wheelKey().equals(key) || DriveMode.MUD.wheelKey().equals(key);
        return prefs.getBoolean(key, !off);
    }

    static WheelAction wheelAction(SharedPreferences prefs, String key) {
        return WheelAction.byName(prefs.getString(key, null));
    }

    static Set<String> menuHiddenIn(SharedPreferences prefs) {
        return prefs.getStringSet(MENU_HIDDEN_IN, Collections.emptySet());
    }

    static boolean isMenuHiddenEverywhere(SharedPreferences prefs) {
        return prefs.getBoolean(MENU_HIDDEN_EVERYWHERE, false);
    }

    static Set<String> gesturesHiddenIn(SharedPreferences prefs) {
        return prefs.getStringSet(GESTURES_HIDDEN_IN, Collections.emptySet());
    }

    /** Package a long press on the button starts, or null. */
    static String menuLongApp(SharedPreferences prefs, MenuButton button) {
        return prefs.getString(button.longAppKey(), null);
    }

    /** Package the button starts instead of the factory app, or null. */
    static String menuApp(SharedPreferences prefs, MenuButton button) {
        return prefs.getString(button.appKey(), null);
    }

    static boolean hasFactoryIcon(SharedPreferences prefs, MenuButton button) {
        return prefs.getBoolean(button.factoryIconKey(), false);
    }

    /** Name of the SystemUI drawing chosen for the button, or null. */
    static String menuIcon(SharedPreferences prefs, MenuButton button) {
        return prefs.getString(button.iconKey(), null);
    }

    static int number(SharedPreferences prefs, String key) {
        for (BarPrefs row : BarPrefs.CAR_SECTIONS) {
            if (key.equals(row.buttonWidth) || key.equals(row.iconSize)) {
                return prefs.getInt(key, defaultNumber(key.equals(row.iconSize) ? ICON_SIZE : BUTTON_WIDTH));
            }
        }
        return prefs.getInt(key, defaultNumber(key));
    }

    /**
     * Taken from the head unit's SystemUI. Its panel is 60 px high, the icons stand 52 px apart and
     * their drawings are 26-27 px high, which these vectors reach at 30 px. With every factory icon on,
     * the right half of the panel is taken from about x = 960 of 1920, and the left part is empty.
     */
    private static int defaultNumber(String key) {
        switch (key) {
            case BUTTON_WIDTH:
            case SEAT_PREFIX + BUTTON_WIDTH:
                return 87;
            case ICON_SIZE:
            case SEAT_PREFIX + ICON_SIZE:
                return 50;
            case NAV_SIZE:
            case NAV_OPACITY:
                return 100;
            case NAV_X:
            case GESTURE_X:
                return 500;
            case NAV_Y:
                return 1000;
            // Android's own handle: 108 x 4 dp, a little above the edge; dp are px on this head unit.
            case GESTURE_LENGTH:
                return 108;
            case GESTURE_THICKNESS:
                return 4;
            case GESTURE_BOTTOM:
                return 8;
            case GESTURE_OPACITY:
                return 90;
            case GESTURE_ZONE:
                return 26;
            default:
                return 0;
        }
    }
}
