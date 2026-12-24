package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** The settings of a row of buttons on the status bar: the drive modes and the seat have the same ones. */
enum BarPrefs {
    MODES("") {
        @Override
        List<String> shownKeys() {
            List<String> keys = new ArrayList<>();
            for (DriveMode mode : DriveMode.values()) {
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
                int width = (buttonWidth + Prefs.number(prefs, gap)) * SeatSlot.values().length;
                if (modes.left < left + width && left < modes.left + modes.width) {
                    return modes.left + modes.width + buttonWidth;
                }
            }
            return left;
        }
    };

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
        editor.putString(iconPack, from.pack(prefs).number()).apply();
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
        return layout;
    }
}
