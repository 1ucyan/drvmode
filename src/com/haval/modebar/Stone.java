package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * What a stone on the first page of the floating menu can be: a way to another page or a function of the car. The
 * handle shows one of them too, or the time.
 */
final class Stone {
    /** The places on the first page, see StonesSkin; the first is the large one. */
    static final int COUNT = 9;

    private static final List<Stone> PAGES = new ArrayList<>();
    private static final List<Stone> FUNCTIONS = new ArrayList<>();
    private static final List<Stone> SOUND = new ArrayList<>();
    /** Only for the handle. */
    static final Stone CLOCK = new Stone("clock", null, R.string.widget_clock, R.drawable.ic_car_clock);
    private static final Stone SIGN = new Stone("menu", null, R.string.widget_sign, R.drawable.ic_car_apps);
    private static final String DEFAULT = "TEMP_DRIVER,page_volume,page_radio,page_apps,VOLUME_MEDIA,page_modes,"
            + "AUTO,page_seats,HEAT_WHEEL";

    static {
        PAGES.add(new Stone("page_climate", FloatMenu.Page.CLIMATE, R.string.tab_climate, R.drawable.ic_car_fan));
        PAGES.add(new Stone("page_seats", FloatMenu.Page.SEATS, R.string.stone_seats, R.drawable.ic_car_seat));
        PAGES.add(new Stone("page_modes", FloatMenu.Page.MODES, R.string.tab_modes, R.drawable.ic_tab_modes));
        PAGES.add(new Stone("page_apps", FloatMenu.Page.APPS, R.string.stone_apps, R.drawable.ic_car_apps));
        PAGES.add(new Stone("page_volume", FloatMenu.Page.VOLUME, R.string.stone_volume, R.drawable.ic_car_sound));
        PAGES.add(new Stone("page_radio", FloatMenu.Page.RADIO, R.string.stone_radio, R.drawable.ic_car_radio));
        for (CarButton button : CarButton.values()) {
            if (button.row != null && button.row.isSection() && button.row != BarPrefs.SOUND) {
                FUNCTIONS.add(new Stone(button));
            }
        }
        FUNCTIONS.add(new Stone(CarButton.STEER));
        FUNCTIONS.add(new Stone(CarButton.BRAKE));
        for (CarButton button : CarButton.of(BarPrefs.SOUND)) {
            SOUND.add(new Stone(button));
        }
    }

    /** Goes into the settings. */
    final String id;
    /** One of these two is null, for the time and the plain sign both. */
    final FloatMenu.Page page;
    final CarButton button;
    final int title;
    final int icon;

    private Stone(String id, FloatMenu.Page page, int title, int icon) {
        this.id = id;
        this.page = page;
        this.button = null;
        this.title = title;
        this.icon = icon;
    }

    private Stone(CarButton button) {
        id = button.name();
        page = null;
        this.button = button;
        title = button.title;
        icon = button.icon();
    }

    static List<Stone> pages() {
        return Collections.unmodifiableList(PAGES);
    }

    static List<Stone> functions() {
        return Collections.unmodifiableList(FUNCTIONS);
    }

    /** The functions too, in a list of their own. */
    static List<Stone> sound() {
        return Collections.unmodifiableList(SOUND);
    }

    private static Stone byId(String id) {
        for (List<Stone> list : Arrays.asList(PAGES, FUNCTIONS, SOUND)) {
            for (Stone stone : list) {
                if (stone.id.equals(id)) {
                    return stone;
                }
            }
        }
        return null;
    }

    /** What the handle can show beside the functions. */
    static List<Stone> widgets() {
        return Arrays.asList(CLOCK, byId("page_modes"), byId("page_radio"), SIGN);
    }

    static Stone widget(SharedPreferences prefs) {
        String id = prefs.getString(Prefs.FLOAT_WIDGET, null);
        for (Stone stone : widgets()) {
            if (stone.id.equals(id)) {
                return stone;
            }
        }
        Stone function = byId(id);
        return function == null || function.button == null ? byId(CarButton.TEMP_DRIVER.name()) : function;
    }

    /** By the places; null where the user has left one free. */
    static Stone[] chosen(SharedPreferences prefs) {
        String[] ids = prefs.getString(Prefs.FLOAT_STONES, DEFAULT).split(",", -1);
        Stone[] stones = new Stone[COUNT];
        for (int i = 0; i < COUNT && i < ids.length; i++) {
            stones[i] = byId(ids[i]);
        }
        return stones;
    }

    /** What already has another place changes places with what was here. */
    static void choose(SharedPreferences prefs, int place, Stone stone) {
        Stone[] stones = chosen(prefs);
        String[] ids = new String[COUNT];
        for (int i = 0; i < COUNT; i++) {
            ids[i] = stones[i] == null ? "" : stones[i].id;
        }
        String id = stone == null ? "" : stone.id;
        for (int i = 0; i < COUNT; i++) {
            if (stone != null && ids[i].equals(id)) {
                ids[i] = ids[place];
            }
        }
        ids[place] = id;
        prefs.edit().putString(Prefs.FLOAT_STONES, String.join(",", ids)).apply();
    }

    /**
     * The packages on the page of apps in their order, only those installed. Until the user has changed anything these
     * are the ones chosen in an older version.
     */
    static List<String> apps(Context context, SharedPreferences prefs) {
        List<String> apps = new ArrayList<>();
        String saved = prefs.getString(Prefs.FLOAT_APP_PLACES, null);
        if (saved == null) {
            for (Apps.App app : Apps.named(context, prefs.getStringSet(Prefs.FLOAT_APPS, Collections.emptySet()))) {
                apps.add(app.packageName);
            }
            return apps;
        }
        // Older versions kept the free places too, as empty names.
        for (String name : saved.split(",")) {
            if (!name.isEmpty() && !apps.contains(name) && Apps.icon(context, name) != null) {
                apps.add(name);
            }
        }
        return apps;
    }

    /**
     * An app that has a stone already changes places with the one that was here.
     *
     * @param now the app whose stone it is, or null for the free one at the end
     * @param next what it is to be, or null to take the stone away
     */
    static void chooseApp(Context context, SharedPreferences prefs, String now, String next) {
        List<String> apps = apps(context, prefs);
        int place = apps.indexOf(now);
        int other = apps.indexOf(next);
        if (next == null) {
            apps.remove(now);
        } else if (place >= 0) {
            if (other >= 0) {
                apps.set(other, now);
            }
            apps.set(place, next);
        } else if (other < 0) {
            apps.add(next);
        }
        prefs.edit().putString(Prefs.FLOAT_APP_PLACES, String.join(",", apps)).apply();
    }
}
