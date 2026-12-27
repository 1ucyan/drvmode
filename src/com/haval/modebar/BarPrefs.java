package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The settings of a row of buttons on the status bar: all rows have the same ones. */
enum BarPrefs {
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

        /** One button right of the seat buttons, if they are shown and stand at their own default place. */
        @Override
        int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth) {
            if (Prefs.flag(prefs, SEATS.visible) && !prefs.contains(SEATS.position)) {
                Layout seats = SEATS.measure(context, prefs, screenWidth);
                if (seats.shown > 0) {
                    return seats.left + seats.width + buttonWidth;
                }
            }
            return firstLeft(context, prefs, buttonWidth);
        }
    },
    /** Right behind the drive modes, a part of their row for the user: it has no settings of its own but which buttons. */
    STEER("") {
        @Override
        List<String> shownKeys() {
            return carKeys(this);
        }

        @Override
        IconSet pack(SharedPreferences prefs) {
            return new CarIcons(this);
        }

        @Override
        int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth) {
            return MODES.defaultLeft(context, prefs, screenWidth, buttonWidth);
        }

        @Override
        Layout measure(Context context, SharedPreferences prefs, int screenWidth) {
            Layout modes = MODES.measure(context, prefs, screenWidth);
            Layout layout = super.measure(context, prefs, screenWidth);
            // The name of the mode stands under the icon.
            layout.buttonWidth = layout.buttonWidth * 3 / 2;
            layout.width = layout.buttonWidth * layout.shown;
            layout.left = modes.left + (modes.shown == 0 ? 0 : modes.width + layout.gap);
            if (prefs.contains(SEATS.position) && Prefs.flag(prefs, SEATS.visible)) {
                // The user has put the seat right behind the modes.
                Layout seats = SEATS.measure(context, prefs, screenWidth);
                if (seats.left < layout.left + layout.width && layout.left < seats.left + seats.width) {
                    layout.left = seats.left + seats.width + layout.gap;
                }
            }
            if (layout.left + layout.width > screenWidth) {
                layout.left = Math.max(0, modes.left - layout.gap - layout.width);
            }
            return layout;
        }
    },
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

        /** First on the bar; right of the drive modes if the user has put those in the way. */
        @Override
        int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth) {
            int left = firstLeft(context, prefs, buttonWidth);
            if (prefs.contains(MODES.position)) {
                Layout modes = MODES.measure(context, prefs, screenWidth);
                Layout steer = STEER.measure(context, prefs, screenWidth);
                int start = steer.shown == 0 ? modes.left : Math.min(modes.left, steer.left);
                int end = Math.max(modes.left + modes.width, steer.shown == 0 ? 0 : steer.left + steer.width);
                int width = (buttonWidth + Prefs.number(prefs, gap)) * SeatSlot.values().length;
                if (start < left + width && left < end) {
                    return end + buttonWidth;
                }
            }
            return left;
        }
    },
    CLIMATE("climate_") {
        @Override
        List<String> shownKeys() {
            return carKeys(this);
        }

        @Override
        IconSet pack(SharedPreferences prefs) {
            return new CarIcons(this);
        }

        @Override
        int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth) {
            return afterOthers(this, context, prefs, screenWidth, buttonWidth);
        }
    },
    HEAT("heat_") {
        @Override
        List<String> shownKeys() {
            return carKeys(this);
        }

        @Override
        IconSet pack(SharedPreferences prefs) {
            return new CarIcons(this);
        }

        @Override
        int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth) {
            return afterOthers(this, context, prefs, screenWidth, buttonWidth);
        }
    },
    LIGHT("light_") {
        @Override
        List<String> shownKeys() {
            return carKeys(this);
        }

        @Override
        IconSet pack(SharedPreferences prefs) {
            return new CarIcons(this);
        }

        @Override
        int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth) {
            return afterOthers(this, context, prefs, screenWidth, buttonWidth);
        }
    };

    /** The rows of car functions with a section and settings of their own. */
    static final BarPrefs[] CAR_SECTIONS = {CLIMATE, HEAT, LIGHT};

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

    /** One for each cell: a temperature has three, and one setting for them. */
    private static List<String> carKeys(BarPrefs row) {
        List<String> keys = new ArrayList<>();
        for (CarButton button : CarButton.of(row)) {
            keys.addAll(Collections.nCopies(button.icons.length, button.shownKey()));
        }
        return keys;
    }

    /** One button after the last of the rows named before this one, or the first place if there are none. */
    private static int afterOthers(BarPrefs row, Context context, SharedPreferences prefs, int screenWidth,
            int buttonWidth) {
        int right = 0;
        for (BarPrefs other : values()) {
            if (other == row) {
                break;
            }
            Layout layout = Prefs.flag(prefs, other.visible) ? other.measure(context, prefs, screenWidth) : null;
            if (layout != null && layout.shown > 0) {
                right = Math.max(right, layout.left + layout.width);
            }
        }
        return right == 0 ? firstLeft(context, prefs, buttonWidth) : right + buttonWidth;
    }

    /** What the buttons look like and where they stand; worked out from the settings each time. */
    static final class Layout {
        int height;
        int buttonWidth;
        int iconSize;
        int gap;
        int shown;
        int left;
        int width;
    }

    /** The right end of all the buttons on the status bar, for what stands after them. */
    static final class End {
        /** The row that ends last, for the looks; of the drive modes when no buttons are shown. */
        Layout last;
        BarPrefs keys = MODES;
        /** Where the first button starts and the last one ends. */
        int first;
        int right;
        boolean empty = true;
    }

    final String visible;
    final String position;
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
        position = prefix + Prefs.POSITION;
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
        for (BarPrefs keys : values()) {
            Layout layout = keys.measure(context, prefs, screenWidth);
            if (!Prefs.flag(prefs, keys.visible) || layout.shown == 0) {
                continue;
            }
            end.empty = false;
            end.first = Math.min(end.first, layout.left);
            if (end.last == null || layout.left + layout.width > end.right) {
                end.last = layout;
                end.keys = keys;
                end.right = layout.left + layout.width;
            }
        }
        if (end.empty) {
            end.last = end.keys.measure(context, prefs, screenWidth);
            // One button less: what follows leaves a gap of its own.
            end.right = firstLeft(context, prefs, end.last.buttonWidth) - end.last.buttonWidth;
            end.first = end.right;
        }
        return end;
    }

    abstract List<String> shownKeys();

    abstract int defaultLeft(Context context, SharedPreferences prefs, int screenWidth, int buttonWidth);

    /** The first free place on the bar: one button after the corner button or the side menu. */
    static int firstLeft(Context context, SharedPreferences prefs, int buttonWidth) {
        return ModeBarService.defaultLeft(buttonWidth, ModeBarService.hasCornerButton(context, prefs));
    }

    /** The chosen set of icons. */
    abstract IconSet pack(SharedPreferences prefs);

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
        Layout layout = new Layout();
        layout.height = Prefs.number(prefs, height);
        if (layout.height == 0) {
            layout.height = ModeBarService.autoHeight(context);
        }
        layout.buttonWidth = layout.height * Prefs.number(prefs, buttonWidth) / 100;
        layout.iconSize = layout.height * Prefs.number(prefs, iconSize) / 100;
        layout.gap = Prefs.number(prefs, gap);
        for (String key : shownKeys()) {
            layout.shown += Prefs.flag(prefs, key) ? 1 : 0;
        }
        layout.width = layout.buttonWidth * layout.shown + layout.gap * Math.max(0, layout.shown - 1);
        layout.left = prefs.contains(position)
                ? Math.max(0, screenWidth - layout.width) * Prefs.number(prefs, position) / 1000
                : defaultLeft(context, prefs, screenWidth, layout.buttonWidth);
        // Many buttons may not fit in a row one after another: better over the car's own icons than off the screen.
        layout.left = Math.max(0, Math.min(layout.left, screenWidth - layout.width));
        return layout;
    }
}
