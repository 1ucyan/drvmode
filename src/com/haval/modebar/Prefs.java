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
    /** Pixels left of the row of buttons; absent means a part of a button, see BarPrefs.indent. */
    static final String INDENT = "indent";
    /** Names of the BarPrefs that have a section, comma separated, from left to right. */
    static final String BAR_ORDER = "bar_order";
    /** The spaces between the rows are those of 2.28, see BarPrefs.migrate. */
    static final String BAR_CLOSER = "bar_closer";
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

    /** The app's own comfort entry; off by default. See ComfortSeat. */
    static final String SEAT_COMFORT = "seat_comfort";
    /** The place the seat leaves for: 1, 2 or 3; 0 while none is chosen, and then the comfort entry does nothing. */
    static final String SEAT_AWAY = "seat_away";
    /** The place the seat comes back to when the ignition comes on: 1, 2, 3 or one of those below. */
    static final String SEAT_BACK = "seat_back";
    /** The place the driver chose last. */
    static final int SEAT_BACK_LAST = 0;
    static final int SEAT_BACK_NONE = 4;

    /** The cruise control right of the buttons on the status bar; off by default. */
    static final String CRUISE_SHOW = "cruise_show";

    /** The floating menu; off by default. */
    static final String FLOAT_MENU = "float_menu";
    /** Number of its look, see MenuTheme. */
    static final String FLOAT_THEME = "float_theme";
    /** It stands at the right edge of the screen instead of the left one. */
    static final String FLOAT_RIGHT = "float_right";
    /** Thousandths of the free height. */
    static final String FLOAT_Y = "float_y";
    /** The handle stands away from the edges, at FLOAT_X thousandths of the way from the left one. */
    static final String FLOAT_FREE = "float_free";
    static final String FLOAT_X = "float_x";
    /** What the handle shows, a Stone.widgets() id. */
    static final String FLOAT_WIDGET = "float_widget";
    /** Percent of its own size. */
    static final String FLOAT_SIZE = "float_size";
    /** Seconds without a touch after which it closes. */
    static final String FLOAT_CLOSE = "float_close";
    /** What its stones do, see Stone.chosen. */
    static final String FLOAT_STONES = "float_stones";
    /** The names of the sections on their stones and of the climate on AUTO; on by default. */
    static final String FLOAT_NAMES = "float_names";
    /** Packages by the places of its page of apps, comma separated, see Stone.apps. */
    static final String FLOAT_APP_PLACES = "float_app_places";
    /** Up to 2.20: the packages on that page, sorted by name. */
    static final String FLOAT_APPS = "float_apps";
    /** The stations of its radio page by the places, a JSON array, see Radio.places. */
    static final String RADIO_STATIONS = "radio_stations";
    /** Packages in which it is not there. */
    static final String FLOAT_HIDDEN_IN = "float_hidden_in";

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
    /** The steering effort in dots under the icon, as the step of a seat heater, and not as a letter on it. */
    static final String STEER_DOTS = "steer_dots";
    /** "Сохранять выбранный вручную режим усилия руля"; off by default. */
    static final String STEER_KEEP = "steer_keep";
    /**
     * A tap switches the emergency braking off; without it that takes a hold. Not the "brake_tap" of 2.27 to 3.0: that
     * one allowed a tap to switch it on and says nothing about off.
     */
    static final String BRAKE_TAP = "brake_tap_off";
    /** The value of CarButton.STEER that is kept. */
    static final String STEER_KEPT = "steer_kept";
    /** The last choice of the pause between the washer and the wipers. */
    static final String WIPER_KEPT = "wiper_kept";
    /** The last choice of the DTS sound effect. */
    static final String DTS_KEPT = "dts_kept";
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
                || SEAT_COMFORT.equals(key) || CRUISE_SHOW.equals(key) || FLOAT_MENU.equals(key) || FLOAT_RIGHT.equals(key) || FLOAT_FREE.equals(key) || NAV_BUTTONS.equals(key) || GESTURES.equals(key)
                || MODE_MEMORY.equals(key) || STEER_KEEP.equals(key) || STEER_DOTS.equals(key) || BRAKE_TAP.equals(key) || NAV_HIDE_FULLSCREEN.equals(key)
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
        String app = prefs.getString(button.longAppKey(), button.usualLongApp());
        return app == null || app.isEmpty() ? null : app;
    }

    /** @param app null for nothing, also where the button has an app until the user takes it away */
    static void putMenuLongApp(SharedPreferences.Editor editor, MenuButton button, String app) {
        editor.putString(button.longAppKey(), app == null && button.usualLongApp() != null ? "" : app);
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
            case FLOAT_SIZE:
            case NAV_OPACITY:
                return 100;
            case NAV_X:
            case GESTURE_X:
            case FLOAT_X:
            case FLOAT_Y:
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
            case FLOAT_CLOSE:
                return 10;
            case GESTURE_ZONE:
                return 26;
            default:
                return 0;
        }
    }
}
