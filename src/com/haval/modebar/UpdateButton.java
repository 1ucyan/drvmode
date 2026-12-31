package com.haval.modebar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

import java.util.Arrays;

/**
 * The sign on the status bar that a new version is out. It stands left of all the other buttons, next to the side
 * menu (BarPrefs keeps the place free), and looks and hides like its neighbour.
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

    /** Returns whether the sign is there to be seen. */
    boolean update(BarPrefs.End end, int frameRight, boolean shade, boolean fullscreen, boolean camera) {
        BarPrefs.Layout next = end.begin;
        BarPrefs nextKeys = end.beginKeys;
        boolean dark = Prefs.flag(prefs, nextKeys.dark);
        Object[] wanted = {next.buttonWidth, next.height, next.iconSize, dark};
        if (!Arrays.equals(wanted, look)) {
            look = wanted;
            row.configure(next.buttonWidth, next.height, next.iconSize, 0, dark);
            row.button(0).setImageResource(dark ? R.drawable.ic_update_mono : R.drawable.ic_update);
            if (!dark) {
                // The dot has a colour of its own.
                row.button(0).setImageTintList(null);
            }
        }
        params.width = next.buttonWidth;
        params.height = next.height;
        params.x = ModeBarService.fromRight(end.start, params.width, frameRight);
        boolean hidden = shade || !Updater.of(context).hasNewer()
                || (fullscreen && Prefs.flag(prefs, nextKeys.hideFullscreen))
                || (camera && Prefs.flag(prefs, nextKeys.hideCamera));
        row.setVisibility(hidden ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(row, params);
        return !hidden;
    }

    private void open() {
        context.startActivity(new Intent(context, MainActivity.class)
                .putExtra(MainActivity.OPEN_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
