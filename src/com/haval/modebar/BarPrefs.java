package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The settings of a row of buttons on the status bar: all rows have the same ones. */
enum BarPrefs {
    /**
     * The emergency braking, right before the drive modes and a part of their row for the user, as the steering effort
     * behind them: no settings of its own but whether it is shown.
     */
    BRAKE(""),
    MODES("") {
        @Override
        List<String> shownKeys() {
            List<String> keys = new ArrayList<>();
            for (DriveMode mode : CarModel.current().modes) {
                keys.add(mode.shownKey());
            }
            return keys;
        }

        @Override
        IconSet pack(SharedPreferences prefs) {
            return IconPack.byNumber(prefs.getString(iconPack, null));
        }
    },
    /** The steering effort, right behind the drive modes. */
    STEER(""),
    SEATS(Prefs.SEAT_PREFIX) {
        @Override
        List<String> shownKeys() {
            List<String> keys = new ArrayList<>();
            for (SeatSlot slot : SeatSlot.values()) {
                keys.add(slot.shownKey());
            }
            return keys;
        }

        @Override
        IconSet pack(SharedPreferences prefs) {
            return SeatPack.byNumber(prefs.getString(iconPack, null));
        }
    },
    CLIMATE("climate_"),
    HEAT("heat_"),
    LIGHT("light_"),
    SOUND("sound_");

    /** The largest space the user can set. */
    static final int MOST_INDENT = 1500;

    /** The rows of car functions with a section and settings of their own. */
    static final BarPrefs[] CAR_SECTIONS = {CLIMATE, HEAT, LIGHT, SOUND};

    /** The sections of the settings in the order they and their buttons have until the user changes it. */
    private static final BarPrefs[] SECTIONS = {SEATS, MODES, CLIMATE, HEAT, LIGHT, SOUND};

    /** The one set of icons the car functions have. */
    private static final class CarIcons implements IconSet {
        private final BarPrefs row;

        CarIcons(BarPrefs row) {
            this.row = row;
        }

        @Override
        public String number() {
            return "car";
        }

        @Override
        public int title() {
            return R.string.packs_title;
        }

        @Override
        public int[] icons() {
            return CarButton.of(row).stream().flatMapToInt(button -> Arrays.stream(button.icons)).toArray();
        }

        /** The same for every one of them, so that the panel does not load the icons again and again. */
        @Override
        public boolean equals(Object other) {
            return other instanceof CarIcons && ((CarIcons) other).row == row;
        }

        @Override
        public int hashCode() {
            return row.ordinal();
        }
    }

    /** The sections from left to right; names saved by other versions are skipped. */
    static List<BarPrefs> order(SharedPreferences prefs) {
        List<BarPrefs> order = new ArrayList<>();
        for (String name : prefs.getString(Prefs.BAR_ORDER, "").split(",")) {
            for (BarPrefs row : SECTIONS) {
                if (row.name().equals(name) && !order.contains(row)) {
                    order.add(row);
                }
            }
        }
        for (BarPrefs row : SECTIONS) {
            if (!order.contains(row)) {
                order.add(row);
            }
        }
        return order;
    }

    static void saveOrder(SharedPreferences prefs, List<BarPrefs> order) {
        prefs.edit().putString(Prefs.BAR_ORDER, names(order)).apply();
    }

    private static String names(List<BarPrefs> order) {
        return order.stream().map(BarPrefs::name).collect(Collectors.joining(","));
    }

    /** Every row, one after another from the side menu or the button that hides it. */
    private static Map<BarPrefs, Layout> measureAll(Context context, SharedPreferences prefs, int screenWidth) {
        Map<BarPrefs, Layout> all = new EnumMap<>(BarPrefs.class);
        List<BarPrefs> rows = order(prefs);
        rows.add(rows.indexOf(MODES) + 1, STEER);
        rows.add(rows.indexOf(MODES), BRAKE);
        int start = barStart(context, prefs);
        int spaces = 0;
        int right = start;
        boolean first = true;
        // Of the braking, the modes and the steering: whether one of them is shown already, and what stood before them.
        boolean begun = false;
        boolean leads = true;
        for (BarPrefs row : rows) {
            Layout layout = row.size(context, prefs);
            all.put(row, layout);
            layout.joined = begun && row.isWithModes();
            leads = layout.joined ? leads : first;
            layout.indent = row.indent(prefs, layout.buttonWidth, leads);
            layout.space = layout.joined ? 0 : layout.indent;
            begun = row.isWithModes() && (begun || layout.shown > 0);
            if (Prefs.flag(prefs, row.visible) && layout.shown > 0) {
                if (first && Updater.of(context).hasNewer()) {
                    // The sign of an update stands there. It fits into the usual space, so nothing moves for it.
                    start += layout.buttonWidth;
                    right = start;
                    layout.space = Math.max(0, layout.space - layout.buttonWidth);
                }
                first = false;
                spaces += layout.space;
                right += layout.space + (layout.joined ? layout.gap : 0) + layout.width;
            }
        }
        // Many buttons: first the spaces between the rows get smaller.
        float squeeze = right <= screenWidth || spaces == 0 ? 1
                : Math.max(0, 1 - (right - screenWidth) / (float) spaces);
        right = start;
        for (BarPrefs row : rows) {
            Layout layout = all.get(row);
            int left = right + Math.round(layout.space * squeeze) + (layout.joined ? layout.gap : 0);
            // Better over the car's own icons than off the screen.
            layout.left = Math.max(0, Math.min(left, screenWidth - layout.width));
            if (Prefs.flag(prefs, row.visible) && layout.shown > 0) {
                right = left + layout.width;
            }
        }
        return all;
    }

    private boolean isWithModes() {
        return this == BRAKE || this == MODES || this == STEER;
    }

    /** Whether it has a section in the settings, with sliders. */
    boolean isSection() {
        return this != BRAKE && this != STEER;
    }

    /**
     * Pixels between this row and what is left of it. Until the user sets it: two thirds of a button between two rows,
     * a whole one between the side menu and the first of them.
     */
    private int indent(SharedPreferences prefs, int buttonWidth, boolean first) {
        return prefs.contains(indent) ? Prefs.number(prefs, indent) : first ? buttonWidth : closer(buttonWidth);
    }

    private static int closer(int space) {
        return Math.round(space * 2 / 3f);
    }

    /**
     * Brings the settings of older versions to this one. All in one go: the service hears of every write at once and
     * comes here again.
     */
    static void migrate(Context context, SharedPreferences prefs, int screenWidth) {
        SharedPreferences.Editor editor = prefs.edit();
        boolean placed = migratePlaces(context, prefs, editor, screenWidth);
        boolean closer = prefs.getBoolean(Prefs.BAR_CLOSER, false);
        if (!closer) {
            editor.putBoolean(Prefs.BAR_CLOSER, true);
            if (BuildInfo.isUpdated(context) && !prefs.contains(Prefs.CRUISE_SHOW)) {
                // Up to 2.19 the cruise sign was there until the user switched it off: it must not vanish by itself.
                editor.putBoolean(Prefs.CRUISE_SHOW, true);
            }
            if (!placed) {
                migrateSpaces(context, prefs, editor);
            }
        }
        if (placed || !closer) {
            editor.apply();
        }
    }

    /** Up to 2.27 the rows stood further apart: once, the spaces the user has set get closer by a third too. */
    private static void migrateSpaces(Context context, SharedPreferences prefs, SharedPreferences.Editor editor) {
        boolean first = true;
        for (BarPrefs row : order(prefs)) {
            if (!first && prefs.contains(row.indent)) {
                editor.putInt(row.indent, closer(Prefs.number(prefs, row.indent)));
            }
            first &= !Prefs.flag(prefs, row.visible) || row.size(context, prefs).shown == 0;
        }
    }

    /**
     * Up to 2.20 a row had a place of its own on the bar. Turns such places into the order and the spaces that put
     * the rows where they were.
     *
     * @return whether there were any
     */
    private static boolean migratePlaces(Context context, SharedPreferences prefs, SharedPreferences.Editor editor,
            int screenWidth) {
        List<BarPrefs> placed = new ArrayList<>();
        for (BarPrefs row : SECTIONS) {
            if (prefs.contains(row.oldPosition)) {
                placed.add(row);
            }
        }
        if (placed.isEmpty()) {
            return false;
        }
        Map<BarPrefs, Integer> lefts = new EnumMap<>(BarPrefs.class);
        Map<BarPrefs, Layout> layouts = new EnumMap<>(BarPrefs.class);
        int right = barStart(context, prefs);
        for (BarPrefs row : order(prefs)) {
            Layout layout = row.size(context, prefs);
            layouts.put(row, layout);
            if (placed.contains(row)) {
                lefts.put(row, Math.max(0, screenWidth - layout.width) * prefs.getInt(row.oldPosition, 0) / 1000);
            } else {
                lefts.put(row, right + layout.buttonWidth);
                right += Prefs.flag(prefs, row.visible) && layout.shown > 0 ? layout.buttonWidth + layout.width : 0;
            }
        }
        List<BarPrefs> order = order(prefs);
        order.sort(Comparator.comparing(lefts::get));
        right = barStart(context, prefs);
        boolean first = true;
        for (BarPrefs row : order) {
            Layout layout = layouts.get(row);
            if (Prefs.flag(prefs, row.visible) && layout.shown > 0) {
                int space = row.indent(prefs, layout.buttonWidth, first);
                if (placed.contains(row)) {
                    space = Math.max(0, Math.min(MOST_INDENT, lefts.get(row) - right));
                    editor.putInt(row.indent, space);
                }
                right += space + layout.width;
                first = false;
            }
            Layout steer = row == MODES ? STEER.size(context, prefs) : null;
            if (steer != null && steer.shown > 0 && Prefs.flag(prefs, STEER.visible)) {
                right += steer.gap + steer.width;
            }
            editor.remove(row.oldPosition);
        }
        editor.putString(Prefs.BAR_ORDER, names(order));
        return true;
    }

    /** What the buttons look like and where they stand; worked out from the settings each time. */
    static final class Layout {
        int height;
        int buttonWidth;
        int iconSize;
        int gap;
        /**
         * How much nearer to its number a minus or a plus stands than two buttons to each other: a third of the space
         * that is seen between them. More, and the minus reads as a part of the number.
         */
        int nearer;
        int shown;
        int left;
        int width;
        /** Stands a button's gap behind another part of the modes' row. */
        boolean joined;
        /** What is asked for between this row and the one before. */
        int indent;
        /** The same without the sign of an update, which takes its place out of the first one. */
        int space;
    }

    /** Both ends of all the buttons on the status bar, for what stands before and after them. */
    static final class End {
        /** The row that ends last, for the looks; of the drive modes when no buttons are shown. */
        Layout last;
        BarPrefs keys = MODES;
        /** The row that begins first, for the looks of the sign before it. */
        Layout begin;
        BarPrefs beginKeys = MODES;
        /** Where the bar is free from. */
        int start;
        /** Where the first button starts and the last one ends. */
        int first;
        int right;
        boolean empty = true;
    }

    final String visible;
    /** Pixels, see indent(). */
    final String indent;
    private final String oldPosition;
    final String gap;
    final String buttonWidth;
    final String iconSize;
    final String height;
    final String iconPack;
    final String dark;
    final String hideFullscreen;
    final String hideCamera;

    BarPrefs(String prefix) {
        visible = prefix + Prefs.VISIBLE;
        indent = prefix + Prefs.INDENT;
        oldPosition = prefix + "position";
        gap = prefix + Prefs.GAP;
        buttonWidth = prefix + Prefs.BUTTON_WIDTH;
        iconSize = prefix + Prefs.ICON_SIZE;
        height = prefix + Prefs.HEIGHT;
        iconPack = prefix + Prefs.ICON_PACK;
        dark = prefix + Prefs.DARK_ICONS;
        hideFullscreen = prefix + Prefs.HIDE_FULLSCREEN;
        hideCamera = prefix + Prefs.HIDE_CAMERA;
    }

    static End end(Context context, SharedPreferences prefs, int screenWidth) {
        End end = new End();
        end.first = screenWidth;
        end.start = barStart(context, prefs);
        Map<BarPrefs, Layout> all = measureAll(context, prefs, screenWidth);
        for (BarPrefs keys : values()) {
            Layout layout = all.get(keys);
            if (!Prefs.flag(prefs, keys.visible) || layout.shown == 0) {
                continue;
            }
            end.empty = false;
            if (end.begin == null || layout.left < end.first) {
                end.begin = layout;
                end.beginKeys = keys;
                end.first = layout.left;
            }
            if (end.last == null || layout.left + layout.width > end.right) {
                end.last = layout;
                end.keys = keys;
                end.right = layout.left + layout.width;
            }
        }
        if (end.empty) {
            end.last = all.get(end.keys);
            end.begin = end.last;
            // What follows leaves a gap of its own.
            end.right = end.start;
            end.first = end.right;
        }
        return end;
    }

    /** One for each cell: a temperature has three, and one setting for them. */
    List<String> shownKeys() {
        List<String> keys = new ArrayList<>();
        for (CarButton button : CarButton.of(this)) {
            keys.addAll(Collections.nCopies(button.icons.length, button.shownKey()));
        }
        return keys;
    }

    /** Where the bar is free from: the right edge of the side menu or, where it is shown, of the button that hides it. */
    static int barStart(Context context, SharedPreferences prefs) {
        return ModeBarService.barStart(ModeBarService.hasCornerButton(context, prefs));
    }

    /** The chosen set of icons. */
    IconSet pack(SharedPreferences prefs) {
        return new CarIcons(this);
    }

    /** Gives this row the looks of the other one: everything but the place and which buttons there are. */
    void copyLook(SharedPreferences prefs, BarPrefs from) {
        SharedPreferences.Editor editor = prefs.edit();
        for (String[] pair : new String[][] {{from.gap, gap}, {from.buttonWidth, buttonWidth},
                {from.iconSize, iconSize}, {from.height, height}}) {
            editor.putInt(pair[1], Prefs.number(prefs, pair[0]));
        }
        for (String[] pair : new String[][] {{from.dark, dark}, {from.hideFullscreen, hideFullscreen},
                {from.hideCamera, hideCamera}}) {
            editor.putBoolean(pair[1], Prefs.flag(prefs, pair[0]));
        }
        if (this == SEATS) {
            editor.putString(iconPack, from.pack(prefs).number());
        }
        editor.apply();
    }

    Layout measure(Context context, SharedPreferences prefs, int screenWidth) {
        return measureAll(context, prefs, screenWidth).get(this);
    }

    /** All but the place. */
    private Layout size(Context context, SharedPreferences prefs) {
        Layout layout = new Layout();
        layout.height = Prefs.number(prefs, height);
        if (layout.height == 0) {
            layout.height = ModeBarService.autoHeight(context);
        }
        layout.buttonWidth = layout.height * Prefs.number(prefs, buttonWidth) / 100;
        layout.iconSize = layout.height * Prefs.number(prefs, iconSize) / 100;
        layout.gap = Prefs.number(prefs, gap);
        layout.nearer = Math.round((layout.buttonWidth + layout.gap) / 6f);
        for (String key : shownKeys()) {
            layout.shown += Prefs.flag(prefs, key) ? 1 : 0;
        }
        layout.width = layout.buttonWidth * layout.shown + layout.gap * Math.max(0, layout.shown - 1);
        for (CarButton button : CarButton.of(this)) {
            if (button.kind == CarButton.Kind.STEP && Prefs.flag(prefs, button.shownKey())) {
                layout.width -= 2 * layout.nearer;
            }
        }
        return layout;
    }
}
