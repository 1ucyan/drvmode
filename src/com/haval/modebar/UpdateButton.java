package com.haval.modebar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

import java.util.Arrays;

/**
 * The sign on the status bar that a new version is out. It stands right of all the other buttons, one
 * button away as the seat buttons are from the drive modes, and looks and hides like its neighbour.
 */
final class UpdateButton {
    private final Context context;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final ButtonRow row;
    private final LayoutParams params = ModeBarService.overlay(0, 0);
    private Object[] look;

    UpdateButton(Context context, WindowManager windows, SharedPreferences prefs) {
        this.context = context;
        this.windows = windows;
        this.prefs = prefs;
        row = new ButtonRow(context);
        row.addButton(R.string.update_button_title, this::open);
        params.gravity = ModeBarService.FROM_RIGHT;
        params.setTitle("UpdateBar");
        row.setVisibility(View.GONE);
        windows.addView(row, params);
    }

    void close() {
        windows.removeViewImmediate(row);
    }

    void update(int screenWidth, int frameRight, boolean shade, boolean fullscreen, boolean camera) {
        BarPrefs.Layout last = null;
        BarPrefs lastKeys = BarPrefs.MODES;
        int first = screenWidth;
        for (BarPrefs keys : BarPrefs.values()) {
            BarPrefs.Layout layout = keys.measure(context, prefs, screenWidth);
            if (!Prefs.flag(prefs, keys.visible) || layout.shown == 0) {
                continue;
            }
            first = Math.min(first, layout.left);
            if (last == null || layout.left + layout.width > last.left + last.width) {
                last = layout;
                lastKeys = keys;
            }
        }
        int left;
        if (last == null) {
            last = lastKeys.measure(context, prefs, screenWidth);
            left = BarPrefs.firstLeft(context, prefs, last.buttonWidth);
        } else {
            left = last.left + last.width + last.buttonWidth;
            if (left + last.buttonWidth > screenWidth) {
                left = Math.max(0, first - 2 * last.buttonWidth);
            }
        }
        boolean dark = Prefs.flag(prefs, lastKeys.dark);
        Object[] wanted = {last.buttonWidth, last.height, last.iconSize, dark};
        if (!Arrays.equals(wanted, look)) {
            look = wanted;
            row.configure(last.buttonWidth, last.height, last.iconSize, 0, dark);
            row.button(0).setImageResource(dark ? R.drawable.ic_update_mono : R.drawable.ic_update);
            if (!dark) {
                // The dot has a colour of its own.
                row.button(0).setImageTintList(null);
            }
        }
        params.width = last.buttonWidth;
        params.height = last.height;
        params.x = ModeBarService.fromRight(left, params.width, frameRight);
        boolean hidden = shade || !Updater.of(context).hasNewer()
                || (fullscreen && Prefs.flag(prefs, lastKeys.hideFullscreen))
                || (camera && Prefs.flag(prefs, lastKeys.hideCamera));
        row.setVisibility(hidden ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(row, params);
    }

    private void open() {
        context.startActivity(new Intent(context, MainActivity.class)
                .putExtra(MainActivity.OPEN_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
