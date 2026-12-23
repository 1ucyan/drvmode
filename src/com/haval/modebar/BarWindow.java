package com.haval.modebar;

import android.content.SharedPreferences;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Keeps a row of buttons on the status bar as its settings say. */
final class BarWindow {
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final BarPrefs keys;
    private final ButtonRow row;
    final LayoutParams params;
    /** The look last given to the buttons: icons and ripples are made again only when it changes. */
    private Object[] look;

    BarWindow(WindowManager windows, SharedPreferences prefs, BarPrefs keys, ButtonRow row, String title) {
        this.windows = windows;
        this.prefs = prefs;
        this.keys = keys;
        this.row = row;
        params = ModeBarService.overlay(0, 0);
        params.gravity = ModeBarService.FROM_RIGHT;
        params.setTitle(title);
        row.setVisibility(View.GONE);
        windows.addView(row, params);
    }

    void close() {
        windows.removeViewImmediate(row);
    }

    /** The icons come by the button's number in the row. */
    void update(BarPrefs.Layout layout, IntUnaryOperator icon, boolean hidden, int frameRight) {
        boolean dark = Prefs.flag(prefs, keys.dark);
        Object[] wanted = {keys.pack(prefs), layout.buttonWidth, layout.height, layout.iconSize, layout.gap, dark};
        if (!Arrays.equals(wanted, look)) {
            look = wanted;
            for (int i = 0; i < row.getChildCount(); i++) {
                row.button(i).setImageResource(icon.applyAsInt(i));
            }
            row.configure(layout.buttonWidth, layout.height, layout.iconSize, layout.gap, dark);
        }
        List<String> shown = keys.shownKeys();
        for (int i = 0; i < shown.size(); i++) {
            row.setShown(i, Prefs.flag(prefs, shown.get(i)));
        }
        params.width = layout.width;
        params.height = layout.height;
        params.x = ModeBarService.fromRight(layout.left, params.width, frameRight);
        row.setVisibility(hidden || layout.shown == 0 ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(row, params);
    }

    static boolean shouldHide(SharedPreferences prefs, BarPrefs keys, boolean fullscreen, boolean camera) {
        return !Prefs.flag(prefs, keys.visible) || (fullscreen && Prefs.flag(prefs, keys.hideFullscreen))
                || (camera && Prefs.flag(prefs, keys.hideCamera));
    }
}
