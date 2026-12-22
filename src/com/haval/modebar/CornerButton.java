package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.ImageView;

/** The button in the top left corner that hides the side menu and brings it back. */
final class CornerButton {
    /** As wide as the side menu: there both the menu and the status bar leave the corner empty. */
    static final int WIDTH = 128;

    private final Context context;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final ImageView button;
    private final LayoutParams params;

    CornerButton(Context context, WindowManager windows, SharedPreferences prefs, Runnable onClick) {
        this.context = context;
        this.windows = windows;
        this.prefs = prefs;
        button = new ImageView(context);
        button.setOnClickListener(view -> onClick.run());
        params = ModeBarService.overlay(WIDTH, 0);
        params.gravity = ModeBarService.FROM_RIGHT;
        params.setTitle("SideMenuButton");
        windows.addView(button, params);
    }

    void close() {
        windows.removeViewImmediate(button);
    }

    void update(int height, int iconSize, boolean menuHidden, boolean hidden, int frameRight) {
        // The menu itself is always dark.
        int color = menuHidden && Prefs.flag(prefs, Prefs.DARK_ICONS) ? Color.BLACK : Color.WHITE;
        int padX = Math.max(0, (WIDTH - iconSize) / 2);
        int padY = Math.max(0, (height - iconSize) / 2);
        button.setImageResource(menuHidden ? R.drawable.ic_menu_show : R.drawable.ic_menu_hide);
        button.setContentDescription(context.getString(menuHidden ? R.string.menu_show : R.string.menu_hide));
        button.setImageTintList(ColorStateList.valueOf(color));
        button.setPadding(padX, padY, padX, padY);
        if (!(button.getTag() instanceof String) || !button.getTag().equals(color + "/" + height)) {
            button.setTag(color + "/" + height);
            button.setBackground(ModeBarView.ripple(color, height));
        }
        params.x = ModeBarService.fromRight(ModeBarService.DOCK_WIDTH, WIDTH, frameRight);
        params.height = height;
        button.setVisibility(hidden ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(button, params);
    }
}
